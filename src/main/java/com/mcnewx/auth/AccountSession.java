package com.mcnewx.auth;

/**
 * 登录会话：当前使用的游戏账号信息。
 *
 * <p>userType 取值：{@code legacy}（离线）、{@code msa}（微软正版）、
 * {@code authlib}（统一通行证/皮肤站，预留）。
 *
 * <p>正版账号额外带 {@code refreshToken}：启动器下次启动时用它静默换新的
 * Minecraft access token，不用重复扫码/输码。
 */
public class AccountSession {

    private final String username;
    private final String uuid;
    private final String accessToken;
    private final String userType;
    private final String refreshToken;

    public AccountSession(String username, String uuid, String accessToken, String userType) {
        this(username, uuid, accessToken, userType, null);
    }

    public AccountSession(String username, String uuid, String accessToken, String userType,
                          String refreshToken) {
        this.username = username;
        this.uuid = uuid;
        this.accessToken = accessToken;
        this.userType = userType;
        this.refreshToken = refreshToken;
    }

    public String getUsername() {
        return username;
    }

    public String getUuid() {
        return uuid;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public String getUserType() {
        return userType;
    }

    /** 微软账号的长期刷新令牌；离线账号为 null。 */
    public String getRefreshToken() {
        return refreshToken;
    }

    /** 是否正版账号。 */
    public boolean isMicrosoft() {
        return "msa".equals(userType);
    }

    @Override
    public String toString() {
        return username + "（" + userType + "）";
    }
}
