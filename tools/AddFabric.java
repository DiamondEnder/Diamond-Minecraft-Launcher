import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 命令行工具：给指定原版实例生成 Fabric profile（扁平化，不依赖 inheritsFrom），
 * 并把 Iris + Sodium + 一套光影包装好。
 *
 * 用法：java -cp "build\classes\java\main;tools" AddFabric <gameDir> <baseVersion>
 */
public class AddFabric {

    static final String META = "https://meta.fabricmc.net/v2";
    static final String MAVEN = "https://maven.fabricmc.net/";
    static final String MODRINTH = "https://api.modrinth.com/v2";

    public static void main(String[] args) throws Exception {
        File game = new File(args.length > 0 ? args[0] : ".minecraft").getAbsoluteFile();
        String base = args.length > 1 ? args[1] : "1.21.11";
        String target = base + "-fabric";

        System.out.println("gameDir=" + game);
        System.out.println("base=" + base + " target=" + target);

        // 1) 找 Fabric Loader 的最新稳定版
        String loaderList = get(META + "/versions/loader/" + base);
        String loader = firstMatch(loaderList, "\"version\"\\s*:\\s*\"([^\"]+)\"");
        if (loader == null) {
            throw new IOException("Fabric 没有支持 " + base + " 的加载器");
        }
        System.out.println("fabric_loader=" + loader);

        // 2) 取 profile json（自带 mainClass 与 libraries）
        String profile = get(META + "/versions/loader/" + base + "/" + loader + "/profile/json");
        String fabricMain = firstMatch(profile, "\"mainClass\"\\s*:\\s*\"([^\"]+)\"");
        System.out.println("fabric_main=" + fabricMain);

        // 3) 原版 json 作为骨架（arguments / assetIndex / javaVersion 全继承）
        File baseDir = new File(new File(game, "versions"), base);
        File baseJson = new File(baseDir, base + ".json");
        File baseJar = new File(baseDir, base + ".jar");
        if (!baseJson.isFile() || !baseJar.isFile()) {
            throw new IOException("原版实例不完整：" + baseDir);
        }
        String orig = read(baseJson);

        String origLibs = arrayText(orig, "libraries");
        List<String> fabricEntries = new ArrayList<>();
        List<String> fabricPaths = new ArrayList<>();
        List<String> fabricUrls = new ArrayList<>();
        buildFabricLibs(profile, fabricEntries, fabricPaths, fabricUrls);

        String merged = orig;
        // 只替换 mainClass；顶层 "id" 不能动——原版 json 里 assetIndex 的 id 排在顶层 id 之前，
        // 改错会让 --assetIndex 指向不存在的索引。版本名由目录名/文件名决定。
        merged = merged.replaceFirst("\"mainClass\"\\s*:\\s*\"[^\"]*\"",
                "\"mainClass\": \"" + fabricMain + "\"");
        int at = merged.indexOf("\"libraries\"");
        int open = merged.indexOf('[', at);
        int close = matching(merged, open);
        String inner = origLibs.substring(1, origLibs.length() - 1).trim();
        StringBuilder sb = new StringBuilder();
        sb.append(inner);
        if (sb.length() > 0) {
            sb.append(",\n");
        }
        for (int i = 0; i < fabricEntries.size(); i++) {
            sb.append(fabricEntries.get(i));
            if (i < fabricEntries.size() - 1) {
                sb.append(",\n");
            }
        }
        merged = merged.substring(0, open + 1) + "\n" + sb + "\n" + merged.substring(close);

        File tDir = new File(new File(game, "versions"), target);
        tDir.mkdirs();
        Files.write(new File(tDir, target + ".json").toPath(),
                merged.getBytes(StandardCharsets.UTF_8));
        Files.copy(baseJar.toPath(), new File(tDir, target + ".jar").toPath(),
                StandardCopyOption.REPLACE_EXISTING);
        System.out.println("profile_written=" + new File(tDir, target + ".json").length() + "B");

        // 4) 下载 Fabric 依赖库到 libraries/
        File libs = new File(game, "libraries");
        int ok = 0, skipped = 0;
        for (int i = 0; i < fabricPaths.size(); i++) {
            File f = new File(libs, fabricPaths.get(i));
            if (f.isFile() && f.length() > 0) {
                skipped++;
                continue;
            }
            download(fabricUrls.get(i), f);
            ok++;
            System.out.println("lib " + (i + 1) + "/" + fabricPaths.size() + " " + f.getName());
        }
        System.out.println("fabric_libs_downloaded=" + ok + " existed=" + skipped);

        // 5) Iris + Sodium 进 mods/
        File mods = new File(game, "mods");
        mods.mkdirs();
        installProject("iris", base, "fabric", mods);
        installProject("sodium", base, "fabric", mods);

        // 6) 光影包进 shaderpacks/
        File shaders = new File(game, "shaderpacks");
        shaders.mkdirs();
        installProject("complementary-reimagined", base, "iris", shaders);

        System.out.println("DONE");
    }

    /** 把 profile 里的 fabric 库改写成带 downloads.artifact 的条目（本启动器靠它找 jar）。 */
    static void buildFabricLibs(String profile, List<String> entries,
                                List<String> paths, List<String> urls) {
        String libs = arrayText(profile, "libraries");
        if (libs == null) {
            return;
        }
        Matcher m = Pattern.compile("\\{[^{}]*\"name\"\\s*:\\s*\"([^\"]+)\"[^{}]*\\}")
                .matcher(libs);
        while (m.find()) {
            String obj = m.group();
            String name = m.group(1);
            String base = firstMatch(obj, "\"url\"\\s*:\\s*\"([^\"]+)\"");
            if (base == null || base.isEmpty()) {
                base = MAVEN;
            }
            if (!base.endsWith("/")) {
                base = base + "/";
            }
            String[] parts = name.split(":");
            if (parts.length < 3) {
                continue;
            }
            String group = parts[0];
            String artifact = parts[1];
            String version = parts[2];
            String classifier = parts.length > 3 ? parts[3] : null;
            String path = group.replace('.', '/') + "/" + artifact + "/" + version + "/"
                    + artifact + "-" + version
                    + (classifier == null ? "" : "-" + classifier) + ".jar";
            String url = base + path;
            paths.add(path);
            urls.add(url);
            entries.add("{\"name\":\"" + name + "\",\"downloads\":{\"artifact\":{"
                    + "\"path\":\"" + path + "\",\"url\":\"" + url
                    + "\",\"size\":0,\"sha1\":\"\"}}}");
        }
    }

    /** 从 Modrinth 取最新匹配文件装进目标目录。 */
    static void installProject(String slug, String game, String loader, File dir)
            throws IOException {
        String url = MODRINTH + "/project/" + slug + "/version?game_versions="
                + enc("[\"" + game + "\"]") + "&loaders=" + enc("[\"" + loader + "\"]");
        String json = get(url);
        String fileUrl = firstMatch(json, "\"url\"\\s*:\\s*\"(https://cdn\\.modrinth\\.com/[^\"]+)\"");
        String fileName = firstMatch(json, "\"filename\"\\s*:\\s*\"([^\"]+)\"");
        if (fileUrl == null || fileName == null) {
            System.out.println("skip " + slug + "（没有匹配 " + game + "/" + loader + " 的文件）");
            return;
        }
        File out = new File(dir, fileName);
        if (out.isFile() && out.length() > 0) {
            System.out.println("exist " + slug + " -> " + fileName);
            return;
        }
        download(fileUrl, out);
        System.out.println("installed " + slug + " -> " + fileName + " (" + out.length() + "B)");
    }

    static String enc(String s) {
        StringBuilder sb = new StringBuilder();
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            char c = (char) (b & 0xFF);
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' || c == '~') {
                sb.append(c);
            } else {
                sb.append('%').append(String.format("%02X", b & 0xFF));
            }
        }
        return sb.toString();
    }

    static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "DiamondMinecraftLauncher/1.0 (personal project)");
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        int code = c.getResponseCode();
        if (code != 200) {
            throw new IOException("HTTP " + code + " " + url);
        }
        try (InputStream in = c.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static void download(String url, File out) throws IOException {
        File parent = out.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory()) {
            parent.mkdirs();
        }
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "DiamondMinecraftLauncher/1.0 (personal project)");
        c.setConnectTimeout(20000);
        c.setReadTimeout(180000);
        int code = c.getResponseCode();
        if (code != 200) {
            throw new IOException("HTTP " + code + " " + url);
        }
        File tmp = new File(out.getAbsolutePath() + ".part");
        try (InputStream in = c.getInputStream()) {
            Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    static String read(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    static String firstMatch(String s, String regex) {
        Matcher m = Pattern.compile(regex).matcher(s);
        return m.find() ? m.group(1) : null;
    }

    static String arrayText(String json, String key) {
        int i = json.indexOf("\"" + key + "\"");
        if (i < 0) {
            return null;
        }
        int open = json.indexOf('[', i);
        if (open < 0) {
            return null;
        }
        int close = matching(json, open);
        if (close < 0) {
            return null;
        }
        return json.substring(open, close + 1);
    }

    static int matching(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') {
                i = skipString(s, i);
                continue;
            }
            if (c == '[' || c == '{') {
                depth++;
            } else if (c == ']' || c == '}') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    static int skipString(String s, int i) {
        for (int j = i + 1; j < s.length(); j++) {
            if (s.charAt(j) == '\\') {
                j++;
                continue;
            }
            if (s.charAt(j) == '"') {
                return j;
            }
        }
        return s.length() - 1;
    }
}
