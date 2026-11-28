import com.mcnewx.game.Mirrors;
import com.mcnewx.ui.FlatTheme;

import javax.swing.UIManager;
import java.lang.reflect.Method;

/** 自检：三源尝试顺序 + 全局滚动条是否真的被替换。 */
public class TestSources {

    public static void main(String[] args) throws Exception {
        FlatTheme.install();
        System.out.println("ScrollBarUI=" + UIManager.get("ScrollBarUI"));
        System.out.println("SplitPane.dividerSize=" + UIManager.get("SplitPane.dividerSize"));

        String url = "https://piston-data.mojang.com/v1/objects/abc/server.jar";
        String assets = "https://resources.download.minecraft.net/ab/abcdef";
        Method m = Mirrors.class.getDeclaredMethod("candidates", String.class);
        m.setAccessible(true);

        Mirrors.SELF_BASE = "https://mc.example.com";
        for (int mode : new int[]{Mirrors.SOURCE_OFFICIAL, Mirrors.SOURCE_MIRROR, Mirrors.SOURCE_SELF}) {
            Mirrors.SOURCE = mode;
            String[] c = (String[]) m.invoke(null, url);
            System.out.println("mode " + mode + " -> " + String.join(" | ", c));
        }
        Mirrors.SOURCE = Mirrors.SOURCE_SELF;
        String[] a = (String[]) m.invoke(null, assets);
        System.out.println("assets(self) -> " + String.join(" | ", a));

        Mirrors.SELF_BASE = "";
        String[] e = (String[]) m.invoke(null, url);
        System.out.println("self-empty -> " + String.join(" | ", e));

        // 非 Mojang 链接（Modrinth）不该被改写
        String modrinth = "https://api.modrinth.com/v2/search";
        Mirrors.SELF_BASE = "https://mc.example.com";
        String[] mr = (String[]) m.invoke(null, modrinth);
        System.out.println("modrinth -> " + String.join(" | ", mr));
    }
}
