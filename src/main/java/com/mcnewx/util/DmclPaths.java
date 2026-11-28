package com.mcnewx.util;

import java.io.File;
import java.io.IOException;

/**
 * 数据目录解析：所有 launcher_data / .minecraft 的根。
 *
 * <p>优先级：</p>
 * <ol>
 *   <li>启动参数 {@code -Ddmcl.home=...}（调试用）；</li>
 *   <li>jpackage 打包运行时的 exe 所在目录（{@code jpackage.app-path}）；</li>
 *   <li>两者都没有时用当前工作目录（开发期 {@code java -cp ...} 的工程根）。</li>
 * </ol>
 *
 * <p>若选中的目录不可写（例如被放进了 Program Files），回退到
 * {@code %APPDATA%/DiamondMinecraftLauncher}，避免首次运行就写不进去。</p>
 */
public final class DmclPaths {

    private static final File HOME = resolveHome();

    private DmclPaths() {
    }

    /** 程序根目录：launcher_data 与 .minecraft 都放它下面。 */
    public static File home() {
        return HOME;
    }

    /** {@code <home>/launcher_data}，必要时会创建。 */
    public static File data() {
        File dir = new File(HOME, "launcher_data");
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return dir;
    }

    /** launcher_data 下的某个文件。 */
    public static File dataFile(String name) {
        return new File(data(), name);
    }

    /** 默认游戏目录 {@code <home>/.minecraft}。 */
    public static File defaultGameDir() {
        return new File(HOME, ".minecraft").getAbsoluteFile();
    }

    private static File resolveHome() {
        String override = System.getProperty("dmcl.home");
        if (override != null && !override.trim().isEmpty()) {
            return new File(override).getAbsoluteFile();
        }

        String appPath = System.getProperty("jpackage.app-path");
        File base = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();
        if (appPath != null && !appPath.trim().isEmpty()) {
            File exe = new File(appPath).getAbsoluteFile();
            File parent = exe.getParentFile();
            if (parent != null) {
                base = parent;
            }
        }

        if (isWritable(base)) {
            return base;
        }

        String appData = System.getenv("APPDATA");
        if (appData == null || appData.trim().isEmpty()) {
            appData = System.getProperty("user.home");
        }
        File fallback = new File(appData, "DiamondMinecraftLauncher").getAbsoluteFile();
        fallback.mkdirs();
        return fallback;
    }

    /** 用探针文件判断能不能写，避免"装到 Program Files 就炸"。 */
    private static boolean isWritable(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        File probe = new File(dir, ".dmcl-write-probe");
        try {
            if (probe.createNewFile() || probe.isFile()) {
                probe.delete();
                return true;
            }
            return false;
        } catch (IOException e) {
            return false;
        }
    }
}
