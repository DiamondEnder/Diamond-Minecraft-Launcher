import com.mcnewx.auth.AuthManager;
import com.mcnewx.auth.AccountSession;
import com.mcnewx.game.GameInstaller;
import com.mcnewx.game.GameLauncher;
import com.mcnewx.game.InstallResult;
import com.mcnewx.runtime.JavaManager;
import com.mcnewx.runtime.JavaRuntime;

import java.io.File;
import java.util.List;

/** 命令行启动一个已安装实例（用于截图取素材，不经过 UI）。 */
public class LaunchGame {
    public static void main(String[] args) throws Exception {
        File gameDir = new File(args.length > 0 ? args[0] : ".minecraft").getAbsoluteFile();
        String id = args.length > 1 ? args[1] : "1.21.11";

        InstallResult res = new GameInstaller(gameDir).resultOf(id);
        if (res == null) {
            System.out.println("NO_RESULT " + id);
            return;
        }
        int required = res.requiredJavaMajor == null ? 8 : res.requiredJavaMajor;
        List<JavaRuntime> javas = JavaManager.INSTANCE.detect();
        JavaRuntime rt = JavaManager.pickFor(javas, required);
        if (rt == null) {
            System.out.println("NO_JAVA need=" + required);
            return;
        }
        AccountSession session = AuthManager.INSTANCE.getCurrent();
        if (session == null) {
            session = AuthManager.INSTANCE.loginOffline("Steve");
        }
        System.out.println("java=" + rt.getHome().getAbsolutePath() + " major=" + rt.getMajor()
                + " user=" + session.getUsername());
        Process p = new GameLauncher().launch(gameDir, res, session, rt.getHome(),
                args.length > 2 && "isolate".equalsIgnoreCase(args[2]));
        System.out.println("GAME_PID=" + p.pid());
    }
}
