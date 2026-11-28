package com.mcnewx.game;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 单个实例的独立设置。
 *
 * <p>目前只有「版本隔离」：标记文件写在实例目录里（{@code versions/<实例名>/.isolate}），
 * 内容是 {@code true} / {@code false}。没有标记的实例跟随启动器全局默认值，
 * 所以老实例不需要迁移、也不会因为改默认值被动改变行为。
 */
public final class InstanceSettings {

    /** 实例目录里的隔离标记文件名（游戏不会读它，纯粹启动器自己用）。 */
    public static final String ISOLATE_MARK = ".isolate";

    private InstanceSettings() {
    }

    private static File instanceDir(File gameDir, String versionId) {
        return new File(new File(gameDir, "versions"), versionId);
    }

    private static File markFile(File gameDir, String versionId) {
        return new File(instanceDir(gameDir, versionId), ISOLATE_MARK);
    }

    /** 该实例是否隔离；没有标记时返回 {@code fallback}（调用方传全局默认）。 */
    public static boolean isIsolated(File gameDir, String versionId, boolean fallback) {
        File mark = markFile(gameDir, versionId);
        if (!mark.isFile()) {
            return fallback;
        }
        return readMark(mark, fallback);
    }

    /** 直接按实例目录判断是否带隔离标记（≥ 无标记返回 false，供列表展示用）。 */
    public static boolean isMarked(File instanceDir) {
        File mark = new File(instanceDir, ISOLATE_MARK);
        return mark.isFile() && readMark(mark, false);
    }

    private static boolean readMark(File mark, boolean fallback) {
        try {
            String text = Files.readString(mark.toPath(), StandardCharsets.UTF_8).trim();
            return "true".equalsIgnoreCase(text) || "1".equals(text);
        } catch (IOException | RuntimeException e) {
            return fallback;
        }
    }

    /** 写入该实例的隔离标记（实例目录不存在则忽略）。 */
    public static void setIsolated(File gameDir, String versionId, boolean on) {
        File dir = instanceDir(gameDir, versionId);
        if (!dir.isDirectory()) {
            return;
        }
        try {
            Files.writeString(markFile(gameDir, versionId).toPath(),
                    on ? "true" : "false", StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // 写不进去就退化为跟随全局默认，不影响启动
        }
    }
}
