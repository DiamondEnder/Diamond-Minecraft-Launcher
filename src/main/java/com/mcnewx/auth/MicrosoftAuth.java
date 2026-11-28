package com.mcnewx.auth;

import com.mcnewx.util.TextUtil;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 微软正版登录（Minecraft: Java 版）。
 *
 * <p>完整链路：OAuth 设备码 → 用户浏览器授权 → Microsoft access token →
 * Xbox Live 认证 → XSTS 授权 → Minecraft 登录 → 拉档案（拿到真正的 uuid 与昵称）。
 *
 * <p>零第三方依赖，全部走 {@link HttpURLConnection}；JSON 只用正则取字段
 * （这些接口返回的都是固定字段的简单对象，不值得引入 JSON 库）。
 *
 * <p>需要调用方提供 Microsoft 应用 ID（client id）：在 Azure 门户注册一个
 * 「移动和桌面应用程序」并开启"允许公共客户端流"，把 id 写进
 * {@code launcher_data/msa-client.txt}（由 {@link MsConfig} 负责读写）。
 */
public final class MicrosoftAuth {

    public static final String DEVICE_CODE_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    public static final String TOKEN_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    public static final String XBL_URL = "https://user.auth.xboxlive.com/user/authenticate";
    public static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    public static final String MC_LOGIN_URL =
            "https://api.minecraftservices.com/authentication/login_with_xbox";
    public static final String MC_PROFILE_URL =
            "https://api.minecraftservices.com/minecraft/profile";

    private static final String SCOPE = "XboxLive.signin offline_access";
    private static final int TIMEOUT_MS = 15000;
    private static final String UA = "DiamondMinecraftLauncher/1.0.0";

    private MicrosoftAuth() {
    }

    /** 设备码授权会话：拿到 userCode 之后要展示给用户去浏览器里输。 */
    public static final class DeviceCode {
        public String deviceCode;
        public String userCode;
        public String verificationUri;
        public String message;
        public int expiresIn = 900;
        public int interval = 5;
    }

    /** 让对话框关掉时能中止轮询。 */
    public interface Canceller {
        boolean cancelled();
    }

    /** 一次 OAuth 的两个令牌。 */
    public static final class TokenPair {
        public final String accessToken;
        public final String refreshToken;

        TokenPair(String accessToken, String refreshToken) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
        }
    }

    // ---------------- 第一步：设备码 ----------------

    public static DeviceCode requestDeviceCode(String clientId) throws IOException {
        String form = "client_id=" + enc(clientId) + "&scope=" + enc(SCOPE);
        String body = postForm(DEVICE_CODE_URL, form);
        DeviceCode dc = new DeviceCode();
        dc.deviceCode = TextUtil.grep(body, "\"device_code\"\\s*:\\s*\"([^\"]+)\"");
        dc.userCode = TextUtil.grep(body, "\"user_code\"\\s*:\\s*\"([^\"]+)\"");
        dc.verificationUri = TextUtil.grep(body, "\"verification_uri\"\\s*:\\s*\"([^\"]+)\"");
        dc.message = TextUtil.grep(body, "\"message\"\\s*:\\s*\"([^\"]+)\"");
        String exp = TextUtil.grep(body, "\"expires_in\"\\s*:\\s*(\\d+)");
        String itv = TextUtil.grep(body, "\"interval\"\\s*:\\s*(\\d+)");
        if (exp != null) {
            dc.expiresIn = Integer.parseInt(exp);
        }
        if (itv != null) {
            dc.interval = Integer.parseInt(itv);
        }
        if (dc.deviceCode == null || dc.userCode == null) {
            throw new IOException("获取验证码失败：" + shortMsg(body));
        }
        return dc;
    }

    // ---------------- 第二步：轮询授权 ----------------

    /**
     * 阻塞轮询，直到用户授权成功。等待期间每 {@code interval} 秒查一次。
     *
     * @throws InterruptedException 调用方取消
     */
    public static TokenPair poll(String clientId, DeviceCode dc, Canceller canceller)
            throws IOException, InterruptedException {
        long end = System.currentTimeMillis() + dc.expiresIn * 1000L;
        int interval = Math.max(2, dc.interval);
        while (System.currentTimeMillis() < end) {
            if (canceller != null && canceller.cancelled()) {
                throw new InterruptedException("已取消");
            }
            Thread.sleep(interval * 1000L);
            if (canceller != null && canceller.cancelled()) {
                throw new InterruptedException("已取消");
            }
            String form = "grant_type=" + enc("urn:ietf:params:oauth:grant-type:device_code")
                    + "&client_id=" + enc(clientId)
                    + "&device_code=" + enc(dc.deviceCode);
            String body = postForm(TOKEN_URL, form);
            String token = TextUtil.grep(body, "\"access_token\"\\s*:\\s*\"([^\"]+)\"");
            if (token != null) {
                return new TokenPair(token, TextUtil.grep(body, "\"refresh_token\"\\s*:\\s*\"([^\"]+)\""));
            }
            String err = TextUtil.grep(body, "\"error\"\\s*:\\s*\"([^\"]+)\"");
            if ("slow_down".equals(err)) {
                interval += 5; // 微软要求降频
                continue;
            }
            if ("authorization_pending".equals(err)) {
                continue;
            }
            if ("expired_token".equals(err)) {
                throw new IOException("验证码已过期，请重新开始登录");
            }
            if ("authorization_declined".equals(err)) {
                throw new IOException("授权被拒绝");
            }
            if ("bad_verification_code".equals(err)) {
                throw new IOException("验证码无效，请重新开始登录");
            }
            throw new IOException("登录失败：" + shortMsg(body));
        }
        throw new IOException("等待授权超时，请重新开始登录");
    }

    /** 用 refresh_token 换新的 Microsoft access token（启动时静默续期用）。 */
    public static TokenPair refresh(String clientId, String refreshToken) throws IOException {
        String form = "grant_type=" + enc("refresh_token")
                + "&client_id=" + enc(clientId)
                + "&refresh_token=" + enc(refreshToken)
                + "&scope=" + enc(SCOPE);
        String body = postForm(TOKEN_URL, form);
        String token = TextUtil.grep(body, "\"access_token\"\\s*:\\s*\"([^\"]+)\"");
        if (token == null) {
            throw new IOException("续期失败：" + shortMsg(body));
        }
        String newRefresh = TextUtil.grep(body, "\"refresh_token\"\\s*:\\s*\"([^\"]+)\"");
        return new TokenPair(token, newRefresh == null ? refreshToken : newRefresh);
    }

    // ---------------- 零配置入口：微软账号官方授权码流程 ----------------
    // 走 login.live.com 的桌面版授权页（官方启动器同款公共客户端），
    // 用户不需要去 Azure 注册应用就能登录正版；授权完成后把回调链接粘回来即可。

    public static final String MSA_CLIENT_ID = "00000000402b5328";
    public static final String MSA_AUTH_URL = "https://login.live.com/oauth20_authorize.srf";
    public static final String MSA_TOKEN_URL = "https://login.live.com/oauth20_token.srf";
    public static final String MSA_REDIRECT = "https://login.live.com/oauth20_desktop.srf";
    private static final String MSA_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";

    /** 浏览器里要打开的授权地址。 */
    public static String msaAuthorizeUrl() {
        return MSA_AUTH_URL
                + "?client_id=" + MSA_CLIENT_ID
                + "&response_type=code"
                + "&redirect_uri=" + enc(MSA_REDIRECT)
                + "&scope=" + enc(MSA_SCOPE)
                + "&prompt=select_account";
    }

    /** 从用户粘回来的东西里捞出授权码：整条回调链接、只含 code 的链接、或光秃秃的 code 都认。 */
    public static String extractCode(String pasted) {
        if (pasted == null) {
            return null;
        }
        String t = pasted.trim();
        if (t.isEmpty()) {
            return null;
        }
        String code = TextUtil.grep(t, "[?&]code=([^&\\s]+)");
        if (code != null) {
            try {
                return java.net.URLDecoder.decode(code, StandardCharsets.UTF_8);
            } catch (Exception e) {
                return code;
            }
        }
        if (t.matches("[A-Za-z0-9._~-]{8,}")) {
            return t; // 用户只复制了 code 本体
        }
        return null;
    }

    /** 授权码 → MSA 令牌（不需要 Azure 应用注册）。 */
    public static TokenPair exchangeCode(String code) throws IOException {
        String form = "grant_type=authorization_code"
                + "&client_id=" + enc(MSA_CLIENT_ID)
                + "&code=" + enc(code)
                + "&redirect_uri=" + enc(MSA_REDIRECT);
        String body = postForm(MSA_TOKEN_URL, form);
        String token = TextUtil.grep(body, "\"access_token\"\\s*:\\s*\"([^\"]+)\"");
        if (token == null) {
            throw new IOException("微软授权失败：" + shortMsg(body));
        }
        String refresh = TextUtil.grep(body, "\"refresh_token\"\\s*:\\s*\"([^\"]+)\"");
        return new TokenPair(token, refresh);
    }

    /** 用 MSA 的 refresh_token 续期。 */
    public static TokenPair msaRefresh(String refreshToken) throws IOException {
        String form = "grant_type=refresh_token"
                + "&client_id=" + enc(MSA_CLIENT_ID)
                + "&refresh_token=" + enc(refreshToken)
                + "&scope=" + enc(MSA_SCOPE);
        String body = postForm(MSA_TOKEN_URL, form);
        String token = TextUtil.grep(body, "\"access_token\"\\s*:\\s*\"([^\"]+)\"");
        if (token == null) {
            throw new IOException("续期失败：" + shortMsg(body));
        }
        String newRefresh = TextUtil.grep(body, "\"refresh_token\"\\s*:\\s*\"([^\"]+)\"");
        return new TokenPair(token, newRefresh == null ? refreshToken : newRefresh);
    }

    /** 先按零配置流程续期，不行再用用户自己填的 Azure 应用。 */
    public static TokenPair refreshAny(String refreshToken) throws IOException {
        IOException last;
        try {
            return msaRefresh(refreshToken);
        } catch (IOException e) {
            last = e;
        }
        String clientId = MsConfig.clientId();
        if (!clientId.isEmpty()) {
            try {
                return refresh(clientId, refreshToken);
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    // ---------------- 第三步：Xbox Live → XSTS → Minecraft ----------------

    public static AccountSession finish(TokenPair ms, String refreshToken) throws IOException {
        // 1) Xbox Live
        String xblBody = "{\"Properties\":{\"AuthMethod\":\"RPS\","
                + "\"SiteName\":\"user.auth.xboxlive.com\","
                + "\"RpsTicket\":\"" + jsonEsc("d=" + ms.accessToken) + "\"},"
                + "\"RelyingParty\":\"http://auth.xboxlive.com\",\"TokenType\":\"JWT\"}";
        String xbl = postJson(XBL_URL, xblBody, null);
        String xblToken = TextUtil.grep(xbl, "\"Token\"\\s*:\\s*\"([^\"]+)\"");
        String uhs = TextUtil.grep(xbl, "\"uhs\"\\s*:\\s*\"([^\"]+)\"");
        if (xblToken == null || uhs == null) {
            throw new IOException("Xbox Live 认证失败：" + shortMsg(xbl));
        }

        // 2) XSTS
        String xstsBody = "{\"Properties\":{\"SandboxId\":\"RETAIL\","
                + "\"UserTokens\":[\"" + jsonEsc(xblToken) + "\"]},"
                + "\"RelyingParty\":\"rp://api.minecraftservices.com/\",\"TokenType\":\"JWT\"}";
        String xsts = postJson(XSTS_URL, xstsBody, null);
        String xstsToken = TextUtil.grep(xsts, "\"Token\"\\s*:\\s*\"([^\"]+)\"");
        if (xstsToken == null) {
            String xerr = TextUtil.grep(xsts, "\"XErr\"\\s*:\\s*(\\d+)");
            throw new IOException(xstsMessage(xerr));
        }

        // 3) Minecraft
        String mcBody = "{\"identityToken\":\"XBL3.0 x=" + jsonEsc(uhs) + ";"
                + jsonEsc(xstsToken) + "\"}";
        String mc = postJson(MC_LOGIN_URL, mcBody, null);
        String mcToken = TextUtil.grep(mc, "\"access_token\"\\s*:\\s*\"([^\"]+)\"");
        if (mcToken == null) {
            throw new IOException("Minecraft 登录失败：" + shortMsg(mc));
        }

        // 4) 档案
        String prof = get(MC_PROFILE_URL, mcToken);
        String name = TextUtil.grep(prof, "\"name\"\\s*:\\s*\"([^\"]+)\"");
        String id = TextUtil.grep(prof, "\"id\"\\s*:\\s*\"([^\"]+)\"");
        if (name == null || id == null) {
            throw new IOException("这个微软账号没有 Minecraft: Java 版（未购买或档案未迁移）");
        }
        return new AccountSession(name, dashed(id), mcToken, "msa",
                refreshToken == null ? ms.refreshToken : refreshToken);
    }

    /** XSTS 的常见错误码翻译成人话（码值超过 int 上限，按字符串比）。 */
    private static String xstsMessage(String xerr) {
        if (xerr == null) {
            return "XSTS 授权失败";
        }
        switch (xerr) {
            case "2148916233":
                return "这个微软账号还没有 Xbox 档案，请先在 xbox.com 创建一次";
            case "2148916235":
                return "当前账号所在地区不支持 Xbox Live";
            case "2148916236":
            case "2148916237":
                return "账号需要完成年龄验证后才能登录";
            case "2148916238":
                return "未成年账号需要家长账号同意后才能登录";
            default:
                return "XSTS 授权失败（错误码 " + xerr + "）";
        }
    }

    // ---------------- HTTP / 文本小工具 ----------------

    private static String postForm(String url, String form) throws IOException {
        return post(url, "application/x-www-form-urlencoded", form, null);
    }

    private static String postJson(String url, String json, String bearer) throws IOException {
        return post(url, "application/json", json, bearer);
    }

    private static String post(String url, String contentType, String body, String bearer)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", contentType);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", UA);
            if (bearer != null) {
                conn.setRequestProperty("Authorization", "Bearer " + bearer);
            }
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            return readAll(in);
        } finally {
            conn.disconnect();
        }
    }

    private static String get(String url, String bearer) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", UA);
            if (bearer != null) {
                conn.setRequestProperty("Authorization", "Bearer " + bearer);
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            return readAll(in);
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try (InputStream is = in) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toString(StandardCharsets.UTF_8);
        }
    }

    /** 错误原文太长，界面上只显示一段。 */
    private static String shortMsg(String body) {
        if (body == null || body.isEmpty()) {
            return "无响应内容";
        }
        String desc = TextUtil.grep(body, "\"error_description\"\\s*:\\s*\"([^\"]+)\"");
        if (desc != null) {
            return desc;
        }
        String msg = TextUtil.grep(body, "\"message\"\\s*:\\s*\"([^\"]+)\"");
        if (msg != null) {
            return msg;
        }
        return body.length() > 120 ? body.substring(0, 120) + "…" : body;
    }

    /** 32 位无横线 uuid → 8-4-4-4-12，和官方启动器写法一致。 */
    private static String dashed(String id) {
        String h = id.replace("-", "");
        if (h.length() != 32) {
            return id;
        }
        return h.substring(0, 8) + "-" + h.substring(8, 12) + "-" + h.substring(12, 16)
                + "-" + h.substring(16, 20) + "-" + h.substring(20);
    }

    private static String jsonEsc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }
}
