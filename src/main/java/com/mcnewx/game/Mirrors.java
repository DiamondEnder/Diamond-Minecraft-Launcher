package com.mcnewx.game;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 下载镜像与容灾下载工具。
 *
 * <p>落实 MCLA "三源容灾自动切换"理念的第一版落地：<b>官方源 + 公共镜像源（BMCLAPI）</b>，
 * 官方源失败自动切镜像；文件已存在且非空则跳过（断点续传友好的幂等下载）。
 */
public final class Mirrors {

    /** 公共镜像源。 */
    public static final String BMCLAPI = "https://bmclapi2.bangbang93.com";

    /** 官方版本清单。 */
    public static final String VERSION_MANIFEST =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    /** 下载源模式：官方优先 / 公共镜像优先 / 自建镜像优先。 */
    public static final int SOURCE_OFFICIAL = 0;
    public static final int SOURCE_MIRROR = 1;
    public static final int SOURCE_SELF = 2;

    /** 当前下载源模式（三源之一）。 */
    public static volatile int SOURCE = SOURCE_OFFICIAL;

    /** 自建镜像基址（BMCLAPI 兼容的私有部署）；空串表示还没配。 */
    public static volatile String SELF_BASE = "";

    private Mirrors() {
    }

    /** 下载进度回调。 */
    public interface Progress {
        void onProgress(long bytes, long total);
    }

    /** 将 Mojang 官方 URL 映射到公共镜像；无匹配则原样返回。 */
    public static String mirror(String url) {
        return mapBase(url, BMCLAPI);
    }

    /** 把官方 URL 映射到任意 BMCLAPI 兼容基址；映射不到则原样返回。 */
    private static String mapBase(String url, String base) {
        String b = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String[][] rules = {
                {"https://piston-meta.mojang.com", b},
                {"https://piston-data.mojang.com", b},
                {"https://launcher.mojang.com", b},
                {"https://resources.download.minecraft.net", b + "/assets"},
                {"https://libraries.minecraft.net", b + "/maven"},
                {"http://libraries.minecraft.net", b + "/maven"},
        };
        for (String[] r : rules) {
            if (url.startsWith(r[0])) {
                return r[1] + url.substring(r[0].length());
            }
        }
        return url;
    }

    /** 自建镜像上的对应地址；没配自建、或这条链接映射不到，返回 null。 */
    private static String selfUrl(String url) {
        String base = SELF_BASE == null ? "" : SELF_BASE.trim();
        if (base.isEmpty()) {
            return null;
        }
        String mapped = mapBase(url, base);
        return mapped.equals(url) ? null : mapped;
    }

    /** 获取文本内容：先官方源，失败切镜像。 */
    public static String fetchText(String url) throws IOException {
        return fetchText(url, 10000, 20000);
    }

    /** 获取文本内容（可指定超时）。 */
    public static String fetchText(String url, int connectMs, int readMs) throws IOException {
        IOException last = null;
        for (String u : candidates(url)) {
            try {
                byte[] bytes = readBytes(u, connectMs, readMs);
                return new String(bytes, StandardCharsets.UTF_8);
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    /** 下载文件：已存在且非空则跳过；先官方源，失败切镜像。 */
    public static void download(String url, File target, Progress progress) throws IOException {
        if (target.exists() && target.length() > 0) {
            return;
        }
        File parent = target.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        IOException last = null;
        for (String u : candidates(url)) {
            try {
                downloadOne(u, target, progress);
                return;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    /**
     * 下载文件并自动校验 SHA-1。
     *
     * <p>已存在的文件先验哈希，通过就跳过、不通过就删掉重下；每个候选源下完立即校验，
     * 不符则丢弃换下一个源，最多重试 3 轮，仍不符抛异常（绝不把坏文件留在磁盘上）。
     * {@code sha1} 为空时退化为普通 {@link #download(String, File, Progress)}。
     */
    public static void download(String url, File target, String sha1, Progress progress)
            throws IOException {
        if (sha1 == null || sha1.isEmpty()) {
            download(url, target, progress);
            return;
        }
        if (target.isFile() && target.length() > 0) {
            if (sha1(target).equalsIgnoreCase(sha1)) {
                return;
            }
            target.delete();
        }
        File parent = target.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            for (String u : candidates(url)) {
                try {
                    downloadOne(u, target, progress);
                    if (sha1(target).equalsIgnoreCase(sha1)) {
                        return;
                    }
                    last = new IOException("哈希校验不通过：" + target.getName()
                            + "（应为 " + sha1 + "，实际 " + sha1(target) + "）");
                    target.delete();
                } catch (IOException e) {
                    last = e;
                    target.delete();
                }
            }
        }
        throw last != null ? last : new IOException("下载失败：" + url);
    }

    /** 计算文件 SHA-1（小写十六进制）。 */
    public static String sha1(File f) throws IOException {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
            try (InputStream in = new java.io.FileInputStream(f)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                }
            }
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) {
                sb.append(Character.forDigit((b >> 4) & 0xf, 16))
                        .append(Character.forDigit(b & 0xf, 16));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-1 不可用", e);
        }
    }

    /**
     * 尝试顺序。三源：官方 / 公共镜像（BMCLAPI）/ 自建镜像。
     * 选中的源排第一，其余按"公共镜像 → 官方"的顺序兜底；自建没配地址时自动退到官方。
     */
    private static String[] candidates(String url) {
        String mirror = mirror(url);
        String self = selfUrl(url);
        boolean hasMirror = !mirror.equals(url);
        boolean hasSelf = self != null;
        switch (SOURCE) {
            case SOURCE_SELF:
                if (hasSelf) {
                    return hasMirror ? new String[]{self, mirror, url} : new String[]{self, url};
                }
                break;
            case SOURCE_MIRROR:
                if (hasMirror) {
                    return new String[]{mirror, url};
                }
                break;
            default:
                if (hasMirror) {
                    return new String[]{url, mirror};
                }
                break;
        }
        return new String[]{url};
    }

    private static byte[] readBytes(String url, int connectMs, int readMs) throws IOException {
        HttpURLConnection conn = open(url);
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        try {
            checkCode(conn);
            try (InputStream in = conn.getInputStream()) {
                return in.readAllBytes();
            }
        } finally {
            conn.disconnect();
        }
    }

    private static void downloadOne(String url, File target, Progress progress) throws IOException {
        HttpURLConnection conn = open(url);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        try {
            checkCode(conn);
            long total = conn.getContentLengthLong();
            try (InputStream in = conn.getInputStream();
                 OutputStream out = new FileOutputStream(target)) {
                byte[] buf = new byte[32768];
                int n;
                long done = 0;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    if (progress != null) {
                        progress.onProgress(done, total);
                    }
                }
            }
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "DiamondMinecraftLauncher/0.1.0");
        return conn;
    }

    private static void checkCode(HttpURLConnection conn) throws IOException {
        int code = conn.getResponseCode();
        if (code >= 400) {
            throw new IOException("HTTP " + code + " : " + conn.getURL());
        }
    }
}
