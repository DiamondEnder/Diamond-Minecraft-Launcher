package com.mcnewx.runtime;

import com.mcnewx.util.DmclPaths;

import com.mcnewx.util.TextUtil;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Java 运行时管理（Java 切换核心）。
 *
 * <p>能力：
 * <ul>
 *   <li><b>自动探测</b>：JAVA_HOME / PATH / 常见安装目录（Program Files 下各家 JDK、
 *       LOCALAPPDATA\Programs、~/.jdks 等，深度 3 递归）；</li>
 *   <li><b>手动添加</b>：用户指定 java.exe 或 JDK 目录，持久化到 {@code launcher_data/javas.json}；</li>
 *   <li><b>自动选择</b>：按版本所需 Java 主版本取"最小可用"（最贴近要求、兼容风险最低）。</li>
 * </ul>
 */
public class JavaManager {

    private static final String CUSTOM_FILE =
            new File(new File(DmclPaths.home(), "launcher_data"), "javas.json").getAbsolutePath();

    private final List<JavaRuntime> cache = new ArrayList<>();
    private final Set<File> customHomes = new LinkedHashSet<>();

    /** 单例。 */
    public static final JavaManager INSTANCE = new JavaManager();

    private JavaManager() {
        loadCustom();
    }

    static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    /** 探测全部可用运行时（探测一次并缓存）。 */
    public synchronized List<JavaRuntime> detect() {
        if (!cache.isEmpty()) {
            return new ArrayList<>(cache);
        }
        Set<File> homes = new LinkedHashSet<>();

        // 1. JAVA_HOME
        String jh = System.getenv("JAVA_HOME");
        if (jh != null && !jh.trim().isEmpty()) {
            homes.add(new File(jh.trim()));
        }
        // 2. PATH 中的 java
        String path = System.getenv("PATH");
        if (path != null) {
            for (String entry : path.split(Pattern.quote(File.pathSeparator))) {
                if (entry == null || entry.trim().isEmpty()) {
                    continue;
                }
                File javaExe = new File(entry.trim(), isWindows() ? "java.exe" : "java");
                if (javaExe.isFile() && javaExe.getParentFile() != null
                        && javaExe.getParentFile().getParentFile() != null) {
                    homes.add(javaExe.getParentFile().getParentFile());
                }
            }
        }
        // 3. 常见安装目录（深度 3 递归）
        String pf = System.getenv("ProgramFiles");
        String pfx = System.getenv("ProgramFiles(x86)");
        String lp = System.getenv("LOCALAPPDATA");
        String up = System.getProperty("user.home");
        String ap = System.getenv("APPDATA");
        List<String> roots = new ArrayList<>();
        addRoot(roots, pf, "Java");
        addRoot(roots, pf, "Eclipse Adoptium");
        addRoot(roots, pf, "Microsoft");
        addRoot(roots, pf, "Amazon Corretto");
        addRoot(roots, pf, "Zulu");
        addRoot(roots, pf, "BellSoft");
        addRoot(roots, pfx, "Java");
        if (lp != null) {
            roots.add(lp + File.separator + "Programs");
        }
        if (up != null) {
            roots.add(up + File.separator + ".jdks");
        }
        // 单文件 exe 首次启动时自动下载安装的 JRE（放在本地应用数据里）
        if (lp != null) {
            File autoJre = new File(lp + File.separator + "DiamondMinecraftLauncher" + File.separator + "jre");
            if (new File(new File(autoJre, "bin"), "java.exe").isFile()) {
                homes.add(autoJre);
            }
        }
        // 用户自己放在 exe 旁边的 jre 目录
        File localJre = new File(DmclPaths.home(), "jre");
        if (new File(new File(localJre, "bin"), "java.exe").isFile()) {
            homes.add(localJre);
        }
        // HMCL 等启动器托管的 Java（如 mojang-java-runtime-epsilon / mojang-jre-legacy）
        if (ap != null) {
            roots.add(ap + File.separator + ".hmcl" + File.separator + "java");
        }
        for (String root : roots) {
            scanRoot(new File(root), homes, 3);
        }
        // 4. 用户手动添加的路径
        homes.addAll(customHomes);

        // 过滤：含 bin/java 的才是运行时
        for (File home : homes) {
            File javaExe = new File(new File(home, "bin"), isWindows() ? "java.exe" : "java");
            if (javaExe.isFile()) {
                cache.add(build(home));
            }
        }
        return new ArrayList<>(cache);
    }

    /** 添加用户指定的运行时（java.exe 文件或 JDK 目录），持久化后重新探测。 */
    public synchronized JavaRuntime addJava(File path) {
        File home;
        String name = path.getName();
        if (name.equalsIgnoreCase("java.exe") || name.equalsIgnoreCase("java")) {
            File bin = path.getParentFile();
            home = (bin != null) ? bin.getParentFile() : null;
        } else {
            home = path;
        }
        if (home == null || !new File(new File(home, "bin"), isWindows() ? "java.exe" : "java").isFile()) {
            return null;
        }
        customHomes.add(home);
        saveCustom();
        cache.clear(); // 下次 detect 重建
        return build(home);
    }

    /** 移除全部自定义运行时（重置探测）。 */
    public void resetCustom() {
        customHomes.clear();
        saveCustom();
        cache.clear();
    }

    /** 从运行时列表中为所需 Java 主版本选择最合适的一个（最小可用）。 */
    public static JavaRuntime pickFor(List<JavaRuntime> runtimes, int requiredMajor) {
        JavaRuntime best = null;
        for (JavaRuntime rt : runtimes) {
            if (rt.getMajor() <= 0) {
                continue; // 版本未知不参与自动选择
            }
            if (rt.getMajor() >= requiredMajor) {
                if (best == null || rt.getMajor() < best.getMajor()) {
                    best = rt;
                }
            }
        }
        return best;
    }

    /** 解析 home/release 文件得到主版本号（如 21.0.8 → 21，1.8.0 → 8）。 */
    static int readMajor(File home) {
        File release = new File(home, "release");
        if (!release.isFile()) {
            return 0;
        }
        try {
            String text = Files.readString(release.toPath(), StandardCharsets.UTF_8);
            String v = TextUtil.grep(text, "JAVA_VERSION=\"([^\"]+)\"");
            if (v == null || v.isEmpty()) {
                return 0;
            }
            String[] parts = v.split("\\.");
            if (parts.length == 0 || parts[0].isEmpty()) {
                return 0;
            }
            if ("1".equals(parts[0]) && parts.length > 1) {
                return Integer.parseInt(parts[1]); // 1.8 → 8
            }
            return Integer.parseInt(parts[0]);
        } catch (Exception e) {
            return 0;
        }
    }

    private JavaRuntime build(File home) {
        File release = new File(home, "release");
        String version = "";
        if (release.isFile()) {
            try {
                String text = Files.readString(release.toPath(), StandardCharsets.UTF_8);
                String v = TextUtil.grep(text, "JAVA_VERSION=\"([^\"]+)\"");
                version = v == null ? "" : v;
            } catch (IOException ignored) {
            }
        }
        return new JavaRuntime(home, readMajor(home), version);
    }

    private static void addRoot(List<String> roots, String base, String sub) {
        if (base != null && !base.trim().isEmpty()) {
            roots.add(base + File.separator + sub);
        }
    }

    /** 深度受限递归扫描：目录含 bin/java 即为 JDK 主目录。 */
    private static void scanRoot(File root, Set<File> homes, int maxDepth) {
        if (root == null || !root.isDirectory() || maxDepth <= 0) {
            return;
        }
        File[] children = root.listFiles();
        if (children == null) {
            return;
        }
        for (File c : children) {
            if (!c.isDirectory() || c.isHidden()) {
                continue;
            }
            File javaExe = new File(new File(c, "bin"), isWindows() ? "java.exe" : "java");
            if (javaExe.isFile()) {
                homes.add(c);
            } else if (maxDepth > 1) {
                scanRoot(c, homes, maxDepth - 1);
            }
        }
    }

    // ---------------- 自定义路径持久化 ----------------

    private void loadCustom() {
        File f = new File(CUSTOM_FILE);
        if (!f.isFile()) {
            return;
        }
        try {
            for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                String p = line.trim();
                if (!p.isEmpty()) {
                    customHomes.add(new File(p));
                }
            }
        } catch (IOException ignored) {
        }
    }

    private void saveCustom() {
        try {
            new File(CUSTOM_FILE).getParentFile().mkdirs();
            List<String> lines = new ArrayList<>();
            for (File f : customHomes) {
                lines.add(f.getAbsolutePath());
            }
            Files.write(new File(CUSTOM_FILE).toPath(), lines, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }
}
