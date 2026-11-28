import com.mcnewx.util.DmclPaths;

/** 校验数据目录解析：开发模式 / exe 模式 / 自定义 home / 不可写回退。 */
public class PathsProbe {
    public static void main(String[] args) {
        System.out.println("home  = " + DmclPaths.home());
        System.out.println("data  = " + DmclPaths.data());
        System.out.println("mc    = " + DmclPaths.defaultGameDir());
        System.out.println("probe = " + new java.io.File(DmclPaths.home(), ".dmcl-write-probe").exists());
    }
}
