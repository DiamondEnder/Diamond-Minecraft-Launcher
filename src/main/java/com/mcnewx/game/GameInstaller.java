package com.mcnewx.game;

import com.mcnewx.util.TextUtil;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 游戏安装器：下载并安装指定版本。
 *
 * <p>步骤：version JSON → client jar → libraries（含 natives 解压）→ asset index → 资源包（可选）。
 * 所有下载走 {@link Mirrors}（官方源 + BMCLAPI 镜像容灾），已下载文件自动跳过。
 */
public class GameInstaller {

    /** 安装进度回调（在工作线程调用，UI 需自行切回 EDT）。 */
    public interface Progress {
        void onUpdate(String message);
    }

    private final File gameDir;

    public GameInstaller(File gameDir) {
        this.gameDir = gameDir;
    }

    public InstallResult install(VersionManifest.Version version, boolean withAssets, Progress progress)
            throws IOException {
        return install(version, version.id, withAssets, progress);
    }

    /**
     * 安装到指定实例名目录（多实例：同一版本改个名字就可以再装一份）。
     *
     * @param instanceName 实例目录名；为空时使用版本 id。目录名为
     *                     {@code versions/<instanceName>}，元数据与客户端 jar 同名，
     *                     启动时 {@code --version} 也使用该名字。
     */
    public InstallResult install(VersionManifest.Version version, String instanceName,
                                 boolean withAssets, Progress progress) throws IOException {
        String dirName = instanceName == null || instanceName.trim().isEmpty()
                ? version.id : instanceName.trim();
        validateInstanceName(dirName);

        File vDir = new File(new File(gameDir, "versions"), dirName);
        vDir.mkdirs();

        // 1. version json（文件名跟随实例名）
        progress.onUpdate("下载版本元数据 " + dirName);
        File vJson = new File(vDir, dirName + ".json");
        Mirrors.download(version.url, vJson, null);
        String text = readFile(vJson);

        // 0. 读取该版本所需 Java 主版本（启动时据此选择运行时）
        Integer requiredJavaMajor = VersionManifest.javaMajor(text);

        // 2. client jar
        String clientUrl = jsonField(text, "client", "url");
        if (clientUrl == null) {
            throw new IOException("版本 JSON 缺少 client 下载地址");
        }
        File clientJar = new File(vDir, dirName + ".jar");
        progress.onUpdate("下载客户端 " + dirName);
        Mirrors.download(clientUrl, clientJar, jsonField(text, "client", "sha1"), null);

        // 3. libraries + natives
        String mainClass = TextUtil.grep(text, "\"mainClass\"\\s*:\\s*\"([^\"]+)\"");
        File libsDir = new File(gameDir, "libraries");
        File nativesDir = new File(gameDir, "natives");
        nativesDir.mkdirs();
        List<File> classpath = new ArrayList<>();
        classpath.add(clientJar);
        downloadLibraries(text, libsDir, nativesDir, classpath, progress);

        // 4. asset index
        String indexId = jsonField(text, "assetIndex", "id");
        String indexUrl = jsonField(text, "assetIndex", "url");
        if (indexId == null || indexUrl == null) {
            throw new IOException("版本 JSON 缺少 assetIndex");
        }
        File idxFile = new File(new File(gameDir, "assets/indexes"), indexId + ".json");
        progress.onUpdate("下载资源索引 " + indexId);
        Mirrors.download(indexUrl, idxFile, jsonField(text, "assetIndex", "sha1"), null);

        // 5. 资源包（可选）
        if (withAssets) {
            downloadAssets(idxFile, progress);
        }

        progress.onUpdate("哈希校验通过：客户端 / 依赖库 / 资源索引 / 资源文件");
        progress.onUpdate("安装完成：" + dirName);
        return new InstallResult(dirName, mainClass, indexId, classpath, nativesDir,
                requiredJavaMajor);
    }

    /** 校验实例名：不允许路径分隔符与 Windows 非法字符，防止越权写目录。 */
    private static void validateInstanceName(String name) throws IOException {
        if (name.length() > 64) {
            throw new IOException("实例名过长（最多 64 个字符）");
        }
        if (name.contains("/") || name.contains("\\")) {
            throw new IOException("实例名不能包含路径分隔符");
        }
        for (char c : name.toCharArray()) {
            if ("*?\"<>|:".indexOf(c) >= 0) {
                throw new IOException("实例名包含非法字符：" + c);
            }
        }
        if (name.startsWith(".")) {
            throw new IOException("实例名不能以 . 开头");
        }
    }

    /**
     * 从本地已安装实例组装启动产物（不下载任何文件；缺失的依赖库跳过）。
     * 供"首页直接启动已装实例"使用。
     */
    public InstallResult resultOf(String dirName) throws IOException {
        File vDir = new File(new File(gameDir, "versions"), dirName);
        File vJson = new File(vDir, dirName + ".json");
        if (!vJson.isFile()) {
            throw new IOException("实例不存在：" + dirName);
        }
        String text = readFile(vJson);
        String mainClass = TextUtil.grep(text, "\"mainClass\"\\s*:\\s*\"([^\"]+)\"");
        String indexId = jsonField(text, "assetIndex", "id");
        if (indexId == null) {
            throw new IOException("实例元数据缺少 assetIndex");
        }
        Integer requiredJavaMajor = VersionManifest.javaMajor(text);
        File clientJar = new File(vDir, dirName + ".jar");
        if (!clientJar.isFile()) {
            throw new IOException("实例缺少客户端 jar：" + clientJar);
        }
        List<File> classpath = new ArrayList<>();
        classpath.add(clientJar);
        collectLocalLibraries(text, new File(gameDir, "libraries"), classpath);
        return new InstallResult(dirName, mainClass, indexId, classpath,
                new File(gameDir, "natives"), requiredJavaMajor);
    }

    /** 只收集本地已存在的依赖库（不触发下载），用于启动已装实例。 */
    private static void collectLocalLibraries(String versionJson, File libsDir, List<File> classpath) {
        int li = versionJson.indexOf("\"libraries\"");
        if (li < 0) {
            return;
        }
        int open = versionJson.indexOf("[", li);
        if (open < 0) {
            return;
        }
        int close = matchingBracket(versionJson, open);
        if (close < 0) {
            return;
        }
        List<String> libs = extractObjects(versionJson.substring(open + 1, close));
        for (String lib : libs) {
            String[] art = pathUrl(lib, "artifact");
            if (art != null) {
                File f = new File(libsDir, art[0]);
                if (f.isFile()) {
                    classpath.add(f);
                }
            }
        }
    }

    // ---------------- 依赖库 ----------------

    private void downloadLibraries(String versionJson, File libsDir, File nativesDir,
                                   List<File> classpath, Progress progress) throws IOException {
        int li = versionJson.indexOf("\"libraries\"");
        if (li < 0) {
            return;
        }
        int open = versionJson.indexOf("[", li);
        int close = matchingBracket(versionJson, open);
        if (open < 0 || close < 0) {
            return;
        }
        List<String> libs = extractObjects(versionJson.substring(open + 1, close));
        int total = libs.size();
        for (int i = 0; i < total; i++) {
            String lib = libs.get(i);
            progress.onUpdate("下载依赖库 " + (i + 1) + "/" + total);

            // 常规 artifact
            String[] art = pathUrl(lib, "artifact");
            if (art != null) {
                File f = new File(libsDir, art[0]);
                Mirrors.download(art[1], f, art[2], null);
                classpath.add(f);
            }
            // natives-windows 分类器：下载 + 解压
            String[] nat = pathUrl(lib, "natives-windows");
            if (nat != null) {
                File nf = new File(libsDir, nat[0]);
                Mirrors.download(nat[1], nf, nat[2], null);
                extractZip(nf, nativesDir);
            }
        }
    }

    // ---------------- 资源包 ----------------

    private void downloadAssets(File idxFile, Progress progress) throws IOException {
        String text = readFile(idxFile);
        int o = text.indexOf("\"objects\"");
        if (o < 0) {
            return;
        }
        int open = text.indexOf("{", o);
        int close = matchingBrace(text, open);
        if (close < 0) {
            return;
        }
        String objects = text.substring(open + 1, close);
        Matcher m = Pattern.compile(
                        "\"([^\"]+)\"\\s*:\\s*\\{\\s*\"hash\"\\s*:\\s*\"([0-9a-fA-F]{40})\"")
                .matcher(objects);
        List<String[]> items = new ArrayList<>();
        while (m.find()) {
            items.add(new String[]{m.group(1), m.group(2)});
        }
        File base = new File(gameDir, "assets/objects");
        int total = items.size();
        java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<IOException> firstError =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(16);
        for (String[] it : items) {
            pool.submit(() -> {
                try {
                    String hash = it[1];
                    String url = "https://resources.download.minecraft.net/"
                            + hash.substring(0, 2) + "/" + hash;
                    File target = new File(new File(base, hash.substring(0, 2)), hash);
                    Mirrors.download(url, target, hash, null);
                    int d = done.incrementAndGet();
                    if (d % 25 == 0 || d == total) {
                        progress.onUpdate("下载资源包 " + d + "/" + total);
                    }
                } catch (IOException e) {
                    firstError.compareAndSet(null, e);
                }
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(30, java.util.concurrent.TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("资源包下载被中断");
        }
        IOException err = firstError.get();
        if (err != null) {
            throw err;
        }
    }

    // ---------------- 工具 ----------------

    /** 提取嵌套字段，如 downloads.client.url / assetIndex.id。 */
    static String jsonField(String text, String outer, String inner) {
        int o = text.indexOf("\"" + outer + "\"");
        if (o < 0) {
            return null;
        }
        int brace = text.indexOf("{", o);
        if (brace < 0) {
            return null;
        }
        int end = text.indexOf("}", brace);
        if (end < 0) {
            return null;
        }
        String obj = text.substring(brace, end + 1);
        if (inner == null) {
            return TextUtil.grep(obj, "\"" + outer + "\"\\s*:\\s*\"([^\"]+)\"");
        }
        return TextUtil.grep(obj, "\"" + inner + "\"\\s*:\\s*\"([^\"]+)\"");
    }

    /** 从库对象中提取 key 对应的 {path,url,sha1}（sha1 可能为 null）。 */
    static String[] pathUrl(String json, String key) {
        int k = json.indexOf("\"" + key + "\"");
        if (k < 0) {
            return null;
        }
        int brace = json.indexOf("{", k);
        if (brace < 0) {
            return null;
        }
        int end = json.indexOf("}", brace);
        if (end < 0) {
            return null;
        }
        String obj = json.substring(brace, end + 1);
        String path = TextUtil.grep(obj, "\"path\"\\s*:\\s*\"([^\"]+)\"");
        String url = TextUtil.grep(obj, "\"url\"\\s*:\\s*\"([^\"]+)\"");
        String sha1 = TextUtil.grep(obj, "\"sha1\"\\s*:\\s*\"([0-9a-fA-F]{40})\"");
        return (path != null && url != null) ? new String[]{path, url, sha1} : null;
    }

    /** 解压原生库 jar 到目录（仅取文件基础名，防路径穿越）。 */
    static void extractZip(File jar, File outDir) throws IOException {
        outDir.mkdirs();
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(jar))) {
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) {
                    continue;
                }
                String name = new File(e.getName()).getName();
                if (name.isEmpty()) {
                    continue;
                }
                File out = new File(outDir, name);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    int n;
                    while ((n = zis.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                    }
                }
            }
        }
    }

    static int matchingBrace(String text, int open) {
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** 找到与 open 处的 '[' 匹配的 ']'（正确处理嵌套数组）。 */
    static int matchingBracket(String text, int open) {
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** 提取数组文本中所有顶层 JSON 对象（完整保留嵌套结构）。 */
    static List<String> extractObjects(String arrayText) {
        List<String> objs = new ArrayList<>();
        int i = 0;
        while (i < arrayText.length()) {
            if (arrayText.charAt(i) == '{') {
                int close = matchingBrace(arrayText, i);
                if (close < 0) {
                    break;
                }
                objs.add(arrayText.substring(i, close + 1));
                i = close + 1;
            } else {
                i++;
            }
        }
        return objs;
    }

    static String readFile(File f) throws IOException {
        return Files.readString(f.toPath(), StandardCharsets.UTF_8);
    }
}
