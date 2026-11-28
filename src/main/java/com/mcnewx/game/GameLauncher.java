package com.mcnewx.game;

import com.mcnewx.auth.AccountSession;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 游戏启动器：根据安装产物与登录会话构建 JVM 命令行并拉起游戏进程。
 *
 * <p>输出重定向到 {@code <gameDir>/logs/launcher-output.log}（启动失败时可查）。
 */
public class GameLauncher {

    /** 版本隔离下与根目录共享的目录（用硬链接，不额外占空间）。 */
    private static final String[] SHARED_DIRS = {"mods", "resourcepacks", "shaderpacks"};

    /**
     * 使用指定 Java 运行时启动游戏（Java 切换入口）。
     *
     * @param javaHome 所选 JDK/JRE 主目录（含 bin/java.exe）
     * @param isolate  版本隔离：每个实例用自己的游戏目录（mods/config/saves 独立）
     */
    public Process launch(File gameDir, InstallResult res, AccountSession session, File javaHome,
                          boolean isolate) throws IOException {
        // Windows 下用 javaw 启动游戏：不弹出命令行控制台黑窗（输出仍重定向到日志文件）
        File java = new File(new File(javaHome, "bin"), isWindows() ? "javaw.exe" : "java");
        if (!java.exists()) {
            throw new IOException("所选 Java 运行时无效：" + java);
        }

        File runDir = gameDir;
        if (isolate) {
            runDir = new File(new File(gameDir, "versions"), res.versionId);
            runDir.mkdirs();
            prepareIsolatedLayout(gameDir, runDir);
        }

        List<String> cmd = new ArrayList<>();
        cmd.add(java.getAbsolutePath());
        cmd.add("-Xmx" + LauncherConfig.memoryMb() + "M");
        cmd.add("-Djava.library.path=" + res.nativesDir.getAbsolutePath());
        cmd.add("-cp");
        cmd.add(buildClasspath(res.classpath));
        cmd.add(res.mainClass == null ? "net.minecraft.client.main.Main" : res.mainClass);

        cmd.add("--username");
        cmd.add(session.getUsername());
        cmd.add("--version");
        cmd.add(res.versionId);
        cmd.add("--gameDir");
        cmd.add(runDir.getAbsolutePath());
        cmd.add("--assetsDir");
        cmd.add(new File(gameDir, "assets").getAbsolutePath());
        cmd.add("--assetIndex");
        cmd.add(res.assetIndexId);
        cmd.add("--uuid");
        cmd.add(session.getUuid());
        cmd.add("--accessToken");
        cmd.add(session.getAccessToken());
        cmd.add("--userType");
        cmd.add(session.getUserType());
        cmd.add("--userProperties");
        cmd.add("{}");
        cmd.add("--versionType");
        cmd.add("release");
        int[] window = LauncherConfig.windowSize();
        cmd.add("--width");
        cmd.add(String.valueOf(window[0]));
        cmd.add("--height");
        cmd.add(String.valueOf(window[1]));

        File logsDir = new File(gameDir, "logs");
        logsDir.mkdirs();
        File out = new File(logsDir, "launcher-output.log");

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(runDir); // 工作目录跟随实际 gameDir：logs / 相对路径资源都落在实例里
        pb.redirectErrorStream(true);
        pb.redirectOutput(out);
        return pb.start();
    }

    /**
     * 版本隔离布局：实例目录作为 gameDir。
     * <ul>
     *   <li>mods / resourcepacks / shaderpacks：把根目录的现有文件硬链接过来（全局可用，不占额外空间）</li>
     *   <li>saves：实例第一次隔离时从根目录复制一份，之后各自独立</li>
     *   <li>config / logs / crash-reports：交给游戏自己建，天然独立</li>
     * </ul>
     */
    private static void prepareIsolatedLayout(File gameDir, File runDir) throws IOException {
        for (String name : SHARED_DIRS) {
            File src = new File(gameDir, name);
            File dst = new File(runDir, name);
            dst.mkdirs();
            linkSharedFiles(src, dst);
        }
        File rootSaves = new File(gameDir, "saves");
        File instSaves = new File(runDir, "saves");
        File[] instFiles = instSaves.listFiles();
        if ((instFiles == null || instFiles.length == 0) && rootSaves.isDirectory()) {
            copyTree(rootSaves, instSaves); // 保住已有存档，之后两边各自演进
        }
    }

    /** 把源目录里的文件硬链接到目标目录（同名已存在则跳过；不支持硬链接就放弃该文件）。 */
    private static void linkSharedFiles(File srcDir, File dstDir) {
        File[] files = srcDir.listFiles(File::isFile);
        if (files == null) {
            return;
        }
        for (File f : files) {
            File target = new File(dstDir, f.getName());
            if (target.exists()) {
                continue;
            }
            try {
                java.nio.file.Files.createLink(target.toPath(), f.toPath());
            } catch (Exception ignored) {
                // 跨卷/权限不支持硬链接时跳过，不影响启动
            }
        }
    }

    private static void copyTree(File src, File dst) throws IOException {
        dst.mkdirs();
        File[] files = src.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            File target = new File(dst, f.getName());
            if (f.isDirectory()) {
                copyTree(f, target);
            } else {
                java.nio.file.Files.copy(f.toPath(), target.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static String buildClasspath(List<File> jars) {
        StringBuilder sb = new StringBuilder();
        for (File f : jars) {
            if (sb.length() > 0) {
                sb.append(File.pathSeparator);
            }
            sb.append(f.getAbsolutePath());
        }
        return sb.toString();
    }

    static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }
}
