package com.mcnewx.game;

import com.mcnewx.util.DmclPaths;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 启动器设置项的持久化（{@code launcher_data} 下的小文本文件，一行一个值）。
 *
 * <p>只放"游戏怎么跑"这一类设置：用哪个 Java、分配多少内存、游戏窗口多大、下载走哪个源、
 * 启动后启动器怎么办。游戏目录与版本隔离由 {@code MainContentPanel} 自己管，避免两套。
 */
public final class LauncherConfig {

    /** 表示"自动"的取值。 */
    public static final String AUTO = "auto";

    private static final File DIR = new File(DmclPaths.home(), "launcher_data");

    private LauncherConfig() {
    }

    // ============ 游戏 Java ============

    /** 指定的 Java 主目录；{@link #AUTO} 表示按实例所需版本自动挑。 */
    public static String java() {
        return read("game-java.txt", AUTO);
    }

    public static void setJava(String home) {
        write("game-java.txt", home == null || home.trim().isEmpty() ? AUTO : home.trim());
    }

    // ============ 内存 ============

    /** 分配内存；{@link #AUTO} 表示按物理内存自动算。 */
    public static String memory() {
        return read("memory.txt", AUTO);
    }

    public static void setMemory(String value) {
        write("memory.txt", value);
    }

    /** 实际传给 -Xmx 的兆数。 */
    public static int memoryMb() {
        String v = memory();
        if (!AUTO.equalsIgnoreCase(v)) {
            try {
                return Math.max(512, Integer.parseInt(v.trim()));
            } catch (NumberFormatException ignored) {
                // 值坏了就按自动处理
            }
        }
        long totalMb = physicalMemoryMb();
        int mb = totalMb > 0 ? (int) (totalMb * 0.4) : 2048;
        mb = Math.max(1024, Math.min(8192, mb));
        return (mb / 256) * 256;
    }

    /** 物理内存（兆）；拿不到返回 0。 */
    private static long physicalMemoryMb() {
        try {
            Object bean = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            Object v = bean.getClass().getMethod("getTotalMemorySize").invoke(bean);
            if (v instanceof Long) {
                return ((Long) v) / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
            // 非 HotSpot / 方法名不同都走这里
        }
        return 0;
    }

    // ============ 游戏窗口 ============

    /** 窗口尺寸，形如 {@code 854x480}。 */
    public static String window() {
        return read("window.txt", "854x480");
    }

    public static void setWindow(String value) {
        write("window.txt", value);
    }

    /** 解析窗口尺寸，返回 {宽, 高}；解析失败回退 854x480。 */
    public static int[] windowSize() {
        String v = window().toLowerCase().replace("×", "x").replace(" ", "");
        int x = v.indexOf('x');
        try {
            int w = Integer.parseInt(v.substring(0, x));
            int h = Integer.parseInt(v.substring(x + 1));
            if (w >= 320 && h >= 240 && w <= 7680 && h <= 4320) {
                return new int[]{w, h};
            }
        } catch (RuntimeException ignored) {
            // 配置坏了就用默认
        }
        return new int[]{854, 480};
    }

    // ============ 下载源 ============

    /** {@code auto}=官方优先，{@code mirror}=公共镜像优先，{@code self}=自建镜像优先。 */
    public static String mirror() {
        return read("mirror.txt", AUTO);
    }

    public static void setMirror(String value) {
        write("mirror.txt", value);
        applyMirror();
    }

    /** 自建镜像基址（BMCLAPI 兼容）；空串表示还没配。 */
    public static String selfMirror() {
        return read("mirror-self.txt", "");
    }

    public static void setSelfMirror(String url) {
        write("mirror-self.txt", url == null ? "" : url.trim());
        applyMirror();
    }

    /** 把下载源设置同步给 {@link Mirrors}（三源：官方 / 公共镜像 / 自建镜像）。 */
    public static void applyMirror() {
        String v = mirror();
        if ("mirror".equalsIgnoreCase(v)) {
            Mirrors.SOURCE = Mirrors.SOURCE_MIRROR;
        } else if ("self".equalsIgnoreCase(v)) {
            Mirrors.SOURCE = Mirrors.SOURCE_SELF;
        } else {
            Mirrors.SOURCE = Mirrors.SOURCE_OFFICIAL;
        }
        Mirrors.SELF_BASE = selfMirror();
    }

    // ============ 启动后启动器行为 ============

    /** {@code keep}=保持可见，{@code minimize}=最小化到任务栏。 */
    public static String visibility() {
        return read("visibility.txt", "keep");
    }

    public static void setVisibility(String value) {
        write("visibility.txt", value);
    }

    /** 游戏启动后是否把启动器窗口最小化。 */
    public static boolean minimizeAfterLaunch() {
        return "minimize".equalsIgnoreCase(visibility());
    }

    // ============ 读写 ============

    private static String read(String fileName, String fallback) {
        try {
            File f = new File(DIR, fileName);
            if (f.isFile()) {
                String v = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
                if (!v.isEmpty()) {
                    return v;
                }
            }
        } catch (Exception ignored) {
            // 读不出来用默认值
        }
        return fallback;
    }

    private static void write(String fileName, String value) {
        try {
            if (!DIR.isDirectory()) {
                DIR.mkdirs();
            }
            Files.write(new File(DIR, fileName).toPath(),
                    (value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // 写不进去就只在本次运行生效
        }
    }
}
