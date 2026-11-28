package com.mcnewx.auth;

import com.mcnewx.util.DmclPaths;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 微软应用 ID（client id）的本地存储。
 *
 * <p>正版登录需要一个在 Azure 门户注册的公共客户端 id（属于使用者自己），
 * 所以不写死在代码里：存在 {@code launcher_data/msa-client.txt}，登录界面里可以直接填。
 */
public final class MsConfig {

    private static final String DATA_DIR =
            new File(DmclPaths.home(), "launcher_data").getAbsolutePath();
    private static final String FILE_NAME = DATA_DIR + File.separator + "msa-client.txt";

    private MsConfig() {
    }

    /** 当前配置的 client id；没配过返回空串。 */
    public static String clientId() {
        File f = new File(FILE_NAME);
        if (!f.exists()) {
            return "";
        }
        try {
            return Files.readString(f.toPath(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return "";
        }
    }

    public static void saveClientId(String id) {
        try {
            new File(DATA_DIR).mkdirs();
            Files.writeString(new File(FILE_NAME).toPath(),
                    id == null ? "" : id.trim(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // 写不进去不影响当前会话使用
        }
    }
}
