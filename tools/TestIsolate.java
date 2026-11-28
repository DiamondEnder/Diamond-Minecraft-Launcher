import com.mcnewx.game.InstanceSettings;

import java.io.File;

/** 验证「按实例隔离」的读写：标记文件、默认值回退、真实实例。 */
public class TestIsolate {
    public static void main(String[] args) throws Exception {
        File gd = new File(".minecraft").getAbsoluteFile();
        String probe = "__iso_probe";
        File dir = new File(new File(gd, "versions"), probe);
        dir.mkdirs();
        System.out.println("probe_dir_exists=" + dir.isDirectory());
        System.out.println("before_any_mark=" + InstanceSettings.isIsolated(gd, probe, false));
        InstanceSettings.setIsolated(gd, probe, true);
        System.out.println("after_set_true=" + InstanceSettings.isIsolated(gd, probe, false));
        InstanceSettings.setIsolated(gd, probe, false);
        System.out.println("after_set_false(fallback=true)=" + InstanceSettings.isIsolated(gd, probe, true));
        System.out.println("isMarked_false=" + InstanceSettings.isMarked(dir));

        InstanceSettings.setIsolated(gd, "1.21.11-fabric", true);
        System.out.println("fabric_isolated=" + InstanceSettings.isIsolated(gd, "1.21.11-fabric", false));
        System.out.println("fabric_isMarked=" + InstanceSettings.isMarked(
                new File(new File(gd, "versions"), "1.21.11-fabric")));
        System.out.println("vanilla_no_mark_follows_default=" + InstanceSettings.isIsolated(gd, "1.21.11", false));
    }
}
