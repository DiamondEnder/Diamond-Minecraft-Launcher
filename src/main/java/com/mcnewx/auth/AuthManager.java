package com.mcnewx.auth;

import com.mcnewx.util.DmclPaths;

import com.mcnewx.util.TextUtil;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 账号管理：多账号列表 + 当前账号 + 持久化。
 *
 * <p>三种登录：
 * <ul>
 *   <li><b>离线登录</b> —— 用户名 → 离线 UUID（v3，与官方离线行为一致）+ 随机 accessToken。</li>
 *   <li><b>微软正版登录</b> —— 走 {@link MicrosoftAuth}，保存 refreshToken 供下次静默续期。</li>
 *   <li>{@code authlib}（统一通行证 / 皮肤站）—— 只是预留的 userType。</li>
 * </ul>
 *
 * <p>账号数据落在 {@code launcher_data/accounts.txt}：第一行 {@code current=<uuid>}，
 * 之后每行一个账号的 JSON。老版本的单账号文件 {@code account.json} 会在首次启动时自动迁进来。
 */
public class AuthManager {

    private static final String DATA_DIR =
            new File(DmclPaths.home(), "launcher_data").getAbsolutePath();
    private static final String ACCOUNTS_FILE = DATA_DIR + File.separator + "accounts.txt";
    private static final String LEGACY_FILE = DATA_DIR + File.separator + "account.json";

    private final List<AccountSession> accounts = new ArrayList<>();
    private String currentUuid;

    // ---------------- 登录 ----------------

    /** 离线登录：加入账号列表并设为当前。 */
    public AccountSession loginOffline(String username) {
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("昵称不能为空");
        }
        username = username.trim();
        String uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8)).toString();
        String token = UUID.randomUUID().toString();
        AccountSession s = new AccountSession(username, uuid, token, "legacy");
        upsert(s);
        return s;
    }

    /** 微软正版登录成功后写入列表并设为当前。 */
    public void loginMicrosoft(AccountSession session) {
        upsert(session);
    }

    /** 新增或替换同 uuid 的账号，并设为当前。 */
    private void upsert(AccountSession s) {
        for (int i = 0; i < accounts.size(); i++) {
            if (accounts.get(i).getUuid().equalsIgnoreCase(s.getUuid())) {
                accounts.set(i, s);
                currentUuid = s.getUuid();
                save();
                return;
            }
        }
        accounts.add(s);
        currentUuid = s.getUuid();
        save();
    }

    // ---------------- 列表操作 ----------------

    /** 全部账号（副本）。 */
    public List<AccountSession> list() {
        return new ArrayList<>(accounts);
    }

    public int size() {
        return accounts.size();
    }

    /** 当前使用的账号；没有则 null。 */
    public AccountSession getCurrent() {
        if (currentUuid == null || currentUuid.isEmpty()) {
            return null;
        }
        for (AccountSession s : accounts) {
            if (s.getUuid().equalsIgnoreCase(currentUuid)) {
                return s;
            }
        }
        return null;
    }

    /** 切换当前账号。 */
    public boolean setCurrent(String uuid) {
        for (AccountSession s : accounts) {
            if (s.getUuid().equalsIgnoreCase(uuid)) {
                currentUuid = s.getUuid();
                save();
                return true;
            }
        }
        return false;
    }

    /** 移除账号（当前账号被删时自动切到剩下的第一个）。 */
    public boolean remove(String uuid) {
        for (int i = 0; i < accounts.size(); i++) {
            if (accounts.get(i).getUuid().equalsIgnoreCase(uuid)) {
                accounts.remove(i);
                if (currentUuid != null && currentUuid.equalsIgnoreCase(uuid)) {
                    currentUuid = accounts.isEmpty() ? null : accounts.get(0).getUuid();
                }
                save();
                return true;
            }
        }
        return false;
    }

    /**
     * 静默续期当前正版账号的令牌（启动时跑一次，失败不影响离线使用）。
     *
     * @return true 表示拿到了新的有效令牌
     */
    public boolean refreshMicrosoft() {
        AccountSession s = getCurrent();
        if (s == null || !s.isMicrosoft() || s.getRefreshToken() == null) {
            return false;
        }
        try {
            MicrosoftAuth.TokenPair ms = MicrosoftAuth.refreshAny(s.getRefreshToken());
            AccountSession fresh = MicrosoftAuth.finish(ms, s.getRefreshToken());
            upsert(fresh);
            return true;
        } catch (Exception e) {
            return false; // 网络问题或令牌被吊销：保持原会话，下次登录再说
        }
    }

    /** 退出当前账号（账号本身留在列表里，可以随时切回来）。 */
    public void logout() {
        currentUuid = null;
        save();
    }

    // ---------------- 持久化 ----------------

    private void save() {
        try {
            new File(DATA_DIR).mkdirs();
            StringBuilder sb = new StringBuilder();
            sb.append("current=").append(currentUuid == null ? "" : currentUuid).append('\n');
            for (AccountSession s : accounts) {
                sb.append(toJson(s)).append('\n');
            }
            Files.writeString(new File(ACCOUNTS_FILE).toPath(), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // 持久化失败不阻塞登录
        }
    }

    private void load() {
        File f = new File(ACCOUNTS_FILE);
        if (!f.exists()) {
            migrateLegacy();
            return;
        }
        try {
            for (String raw : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.startsWith("current=")) {
                    currentUuid = line.substring("current=".length()).trim();
                    continue;
                }
                AccountSession s = parse(line);
                if (s != null) {
                    accounts.add(s);
                }
            }
        } catch (IOException ignored) {
            accounts.clear();
        }
    }

    /** 老版本只有 account.json 一个账号，直接迁进列表。 */
    private void migrateLegacy() {
        File f = new File(LEGACY_FILE);
        if (!f.exists()) {
            return;
        }
        try {
            String json = Files.readString(f.toPath(), StandardCharsets.UTF_8).trim();
            AccountSession s = json.isEmpty() ? null : parse(json);
            if (s != null) {
                accounts.add(s);
                currentUuid = s.getUuid();
                save();
            }
        } catch (IOException ignored) {
            accounts.clear();
        }
    }

    private static AccountSession parse(String json) {
        String name = TextUtil.grep(json, "\"username\"\\s*:\\s*\"([^\"]*)\"");
        String uuid = TextUtil.grep(json, "\"uuid\"\\s*:\\s*\"([^\"]*)\"");
        if (name == null || name.isEmpty() || uuid == null || uuid.isEmpty()) {
            return null;
        }
        return new AccountSession(name, uuid,
                TextUtil.grep(json, "\"accessToken\"\\s*:\\s*\"([^\"]*)\""),
                TextUtil.grep(json, "\"userType\"\\s*:\\s*\"([^\"]*)\""),
                TextUtil.grep(json, "\"refreshToken\"\\s*:\\s*\"([^\"]*)\""));
    }

    private static String toJson(AccountSession s) {
        return String.format(
                "{\"username\":\"%s\",\"uuid\":\"%s\",\"accessToken\":\"%s\",\"userType\":\"%s\",\"refreshToken\":\"%s\"}",
                esc(s.getUsername()), s.getUuid(), esc(s.getAccessToken()),
                s.getUserType() == null ? "legacy" : s.getUserType(), esc(s.getRefreshToken()));
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** 单例。 */
    public static final AuthManager INSTANCE = new AuthManager();

    private AuthManager() {
        load();
    }
}
