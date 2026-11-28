package com.mcnewx.dev;

import com.mcnewx.auth.AuthManager;
import com.mcnewx.game.GameInstaller;
import com.mcnewx.game.GameLauncher;
import com.mcnewx.game.InstallResult;
import com.mcnewx.game.VersionManifest;
import com.mcnewx.runtime.JavaManager;
import com.mcnewx.runtime.JavaRuntime;

import java.io.File;
import java.util.List;

/**
 * 开发自检（命令行）。
 * <ul>
 *   <li>{@code probe}：只探测本机 Java 运行时并列出；</li>
 *   <li>{@code <版本id>}：安装并启动指定版本（默认最新正式版）。</li>
 * </ul>
 * 用法：java -cp build/classes/java/main;build/resources/main com.mcnewx.dev.SmokeTest [probe|版本id]
 */
public class SmokeTest {

    public static void main(String[] args) throws Exception {
        List<JavaRuntime> javas = JavaManager.INSTANCE.detect();
        System.out.println("=== 探测到的 Java 运行时 (" + javas.size() + ") ===");
        for (JavaRuntime rt : javas) {
            System.out.println("  " + rt);
        }
        if (args.length > 0 && "probe".equals(args[0])) {
            return;
        }

        AuthManager.INSTANCE.loginOffline("Steve");
        System.out.println("账号=" + AuthManager.INSTANCE.getCurrent());

        List<VersionManifest.Version> releases = VersionManifest.fetchReleases();
        VersionManifest.Version target = releases.get(0);
        if (args.length > 0) {
            for (VersionManifest.Version v : releases) {
                if (v.id.equals(args[0])) {
                    target = v;
                    break;
                }
            }
        }
        System.out.println("正式版数量=" + releases.size() + "，目标=" + target.id);

        // 先按 Java 需求选择运行时（避免为跑不了的版本白下资源）
        int required = 8;
        String vJson = com.mcnewx.game.Mirrors.fetchText(target.url);
        Integer need = VersionManifest.javaMajor(vJson);
        if (need != null) {
            required = need;
        }
        JavaRuntime chosen = JavaManager.pickFor(javas, required);
        if (chosen == null) {
            System.out.println("失败：该版本需要 Java " + required + "，未找到兼容运行时——"
                    + "请先在 UI 里「＋添加 Java 路径」或把新 JDK 路径告诉豆包");
            return;
        }
        System.out.println("选用 Java " + chosen.getMajor() + "：" + chosen.getHome());

        File gameDir = new File("minecraft").getAbsoluteFile();
        GameInstaller installer = new GameInstaller(gameDir);
        InstallResult res = installer.install(target, true,
                msg -> System.out.println("[install] " + msg));
        System.out.println("classpath 元素=" + res.classpath.size());

        GameLauncher launcher = new GameLauncher();
        Process p = launcher.launch(gameDir, res, AuthManager.INSTANCE.getCurrent(),
                chosen.getHome(), false);
        System.out.println("游戏进程 PID=" + p.pid());
        System.out.println("输出日志=" + new File(gameDir, "logs/launcher-output.log").getAbsolutePath());
    }
}
