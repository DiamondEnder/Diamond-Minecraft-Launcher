package com.mcnewx.runtime;

import java.io.File;

/** 一个可用的 Java 运行时（JDK/JRE）。 */
public class JavaRuntime {

    /** JDK 主目录（含 bin/java.exe）。 */
    private final File home;
    /** Java 主版本号；未知为 0。 */
    private final int major;
    /** 版本字符串（如 21.0.8）；未知为空。 */
    private final String version;

    public JavaRuntime(File home, int major, String version) {
        this.home = home;
        this.major = major;
        this.version = version;
    }

    public File getHome() {
        return home;
    }

    public File getJavaExe() {
        return new File(new File(home, "bin"), JavaManager.isWindows() ? "java.exe" : "java");
    }

    public int getMajor() {
        return major;
    }

    public String getVersion() {
        return version;
    }

    @Override
    public String toString() {
        String v = (version == null || version.isEmpty()) ? "版本未知" : version;
        return "Java " + (major > 0 ? major + "  (" + v + ")" : "(" + v + ")") + "  " + home;
    }
}
