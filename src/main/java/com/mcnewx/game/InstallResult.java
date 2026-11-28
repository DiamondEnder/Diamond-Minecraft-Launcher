package com.mcnewx.game;

import java.io.File;
import java.util.List;

/** 安装产物：供启动器构建 JVM 命令行。 */
public class InstallResult {

    public final String versionId;
    public final String mainClass;
    public final String assetIndexId;
    /** client jar + 全部依赖库（绝对路径，按 classpath 顺序）。 */
    public final List<File> classpath;
    /** 原生库解压目录。 */
    public final File nativesDir;
    /** 该版本所需 Java 主版本；旧版本无要求为 null。 */
    public final Integer requiredJavaMajor;

    public InstallResult(String versionId, String mainClass, String assetIndexId,
                         List<File> classpath, File nativesDir, Integer requiredJavaMajor) {
        this.versionId = versionId;
        this.mainClass = mainClass;
        this.assetIndexId = assetIndexId;
        this.classpath = classpath;
        this.nativesDir = nativesDir;
        this.requiredJavaMajor = requiredJavaMajor;
    }
}
