package com.mcnewx.game;

import com.mcnewx.util.TextUtil;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 版本清单：拉取并解析 version_manifest_v2.json（官方源 + 镜像容灾）。 */
public class VersionManifest {

    /** 单个版本条目。 */
    public static class Version {
        public final String id;
        public final String type;
        public final String url;

        public Version(String id, String type, String url) {
            this.id = id;
            this.type = type;
            this.url = url;
        }

        @Override
        public String toString() {
            return id;
        }
    }

    /** 拉取全部版本（清单按时间倒序，最新在前）。 */
    public static List<Version> fetchAll() throws IOException {
        String text = Mirrors.fetchText(Mirrors.VERSION_MANIFEST);
        int vs = text.indexOf("\"versions\"");
        if (vs < 0) {
            throw new IOException("版本清单格式异常（缺少 versions）");
        }
        int open = text.indexOf("[", vs);
        int close = text.indexOf("]", open);
        if (open < 0 || close < 0) {
            throw new IOException("版本清单格式异常（数组不完整）");
        }
        String arr = text.substring(open + 1, close);
        List<Version> out = new ArrayList<>();
        Matcher m = Pattern.compile("\\{([^{}]*)\\}").matcher(arr);
        while (m.find()) {
            String entry = m.group(1);
            String id = TextUtil.grep(entry, "\"id\"\\s*:\\s*\"([^\"]+)\"");
            String type = TextUtil.grep(entry, "\"type\"\\s*:\\s*\"([^\"]+)\"");
            String url = TextUtil.grep(entry, "\"url\"\\s*:\\s*\"([^\"]+)\"");
            if (id != null && url != null) {
                out.add(new Version(id, type == null ? "" : type, url));
            }
        }
        return out;
    }

    /** 只取正式版（type == release）。 */
    public static List<Version> fetchReleases() throws IOException {
        List<Version> all = fetchAll();
        List<Version> releases = new ArrayList<>();
        for (Version v : all) {
            if ("release".equals(v.type)) {
                releases.add(v);
            }
        }
        return releases;
    }

    /** 解析版本 JSON 的 javaVersion.majorVersion；旧版本无该字段时返回 null（视为兼容）。 */
    public static Integer javaMajor(String versionJsonText) {
        String s = TextUtil.grep(versionJsonText,
                "\"javaVersion\"\\s*:\\s*\\{[^}]*?\"majorVersion\"\\s*:\\s*(\\d+)");
        return s == null ? null : Integer.parseInt(s);
    }

    /**
     * 拉取与当前 Java 主版本兼容的正式版（新→旧）。
     * 最多返回 maxResults 个，最多检查 maxChecks 个（避免慢版本检查拖慢启动）。
     */
    public static List<Version> fetchCompatibleReleases(int maxJavaMajor, int maxChecks, int maxResults)
            throws IOException {
        List<Version> all = fetchAll();
        List<Version> out = new ArrayList<>();
        int checks = 0;
        for (Version v : all) {
            if (!"release".equals(v.type)) {
                continue;
            }
            if (checks >= maxChecks) {
                break;
            }
            checks++;
            Integer major = javaMajor(Mirrors.fetchText(v.url));
            if (major == null || major <= maxJavaMajor) {
                out.add(v);
                if (out.size() >= maxResults) {
                    break;
                }
            }
        }
        return out;
    }
}
