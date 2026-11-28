package com.mcnewx.game;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Eind-DX 错误诊断系统（Error Finding System）。
 *
 * <p>扫描 {@code logs/latest.log}、{@code logs/launcher-output.log} 与
 * {@code crash-reports/*.txt}，用规则库把常见崩溃翻译成「问题 / 原因 / 建议 / 证据」。
 * 全程本地运行、不上传日志；未命中已知规则时给出原始错误行与下一步建议。
 *
 * <p>规则覆盖：Mod 冲突（Mixin 注入失败）、Mod 依赖缺失、重复 Mod、注册表冲突、
 * Java 版本不匹配、内存不足、显卡/OpenGL 问题、文件损坏、登录会话失效、
 * classpath 不完整、网络/端口问题、加载器安装不完整。
 */
public final class ErrorFinder {

    private ErrorFinder() {
    }

    /** 单条诊断结论。 */
    public static final class Finding {
        public final String id;
        public final String title;
        public final String severity;   // "严重" / "警告"
        public final String cause;
        public final String advice;
        public final List<String> evidence = new ArrayList<>();
        public int count;

        Finding(String id, String title, String severity, String cause, String advice) {
            this.id = id;
            this.title = title;
            this.severity = severity;
            this.cause = cause;
            this.advice = advice;
        }
    }

    /** 诊断报告。 */
    public static final class Report {
        public final List<String> scannedFiles = new ArrayList<>();
        public final List<Finding> findings = new ArrayList<>();
        public final List<String> mods = new ArrayList<>();
        public int scannedLines;
        public String firstError = "";

        /** 结论摘要（一行）。 */
        public String summary() {
            if (findings.isEmpty()) {
                return "未发现已知故障特征；请查看日志末尾的原始错误行。";
            }
            StringBuilder sb = new StringBuilder("发现 ").append(findings.size()).append(" 个问题：");
            for (int i = 0; i < findings.size(); i++) {
                if (i > 0) {
                    sb.append("；");
                }
                sb.append(findings.get(i).title);
            }
            return sb.append("。建议按顺序处理。").toString();
        }

        /** 导出为纯文本报告。 */
        public String toText() {
            StringBuilder sb = new StringBuilder();
            sb.append("===== Eind-DX 诊断报告 =====\n");
            sb.append("时间：")
                    .append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()))
                    .append("\n");
            sb.append("扫描文件（").append(scannedFiles.size()).append("）：\n");
            for (String f : scannedFiles) {
                sb.append("  - ").append(f).append("\n");
            }
            sb.append("扫描行数：").append(scannedLines).append("\n\n");
            sb.append("结论：").append(summary()).append("\n\n");
            if (!mods.isEmpty()) {
                sb.append("当前 mods 目录（").append(mods.size()).append(" 个 jar）：\n");
                for (String m : mods) {
                    sb.append("  - ").append(m).append("\n");
                }
                sb.append("\n");
            }
            int n = 0;
            for (Finding f : findings) {
                n++;
                sb.append("[").append(n).append("] ").append(f.title)
                        .append("（").append(f.severity).append("）\n");
                sb.append("  原因：").append(f.cause).append("\n");
                sb.append("  建议：").append(f.advice).append("\n");
                sb.append("  证据（命中 ").append(f.count).append(" 次）：\n");
                for (String e : f.evidence) {
                    sb.append("    ").append(e).append("\n");
                }
                sb.append("\n");
            }
            if (!firstError.isEmpty()) {
                sb.append("首个原始错误行：\n  ").append(firstError).append("\n");
            }
            return sb.toString();
        }
    }

    /** 规则定义。 */
    private static final class Rule {
        final String id;
        final String title;
        final String severity;
        final String cause;
        final String advice;
        final Pattern pattern;
        final Pattern firstErrorPattern;

        Rule(String id, String title, String severity, String cause, String advice,
             String pattern, String firstErrorPattern) {
            this.id = id;
            this.title = title;
            this.severity = severity;
            this.cause = cause;
            this.advice = advice;
            this.pattern = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
            this.firstErrorPattern = firstErrorPattern == null ? null
                    : Pattern.compile(firstErrorPattern, Pattern.CASE_INSENSITIVE);
        }
    }

    private static final String ERROR_LINE =
            "(Exception|Error|FATAL|Caused by|A fatal error|---- Minecraft Crash Report ----)";

    private static final List<Rule> RULES = new ArrayList<>();

    static {
        add(new Rule("MIXIN_CONFLICT", "Mod 冲突（Mixin 注入失败）", "严重",
                "多个 Mod 同时修改了同一个游戏类/方法，Mixin 无法同时注入；通常发生在两个功能重叠"
                        + "（如两个优化模组、两个同类物品模组）的 Mod 被装进同一实例时。",
                "逐个移除最近安装的 Mod（二分法排查）：先只保留一个，确认能进游戏后再加下一个；"
                        + "确认冲突的两个 Mod 后只保留其中一个，或换用兼容版本。",
                "Mixin apply failed|Injection failure|Failed to inject|Mixin.*failed|"
                        + "mixin.*conflict|Critical injection failure",
                null));
        add(new Rule("DEP_MISSING", "Mod 依赖缺失 / 版本不匹配", "严重",
                "某个 Mod 依赖的前置 Mod 没有安装、版本不符，或依赖的库类找不到"
                        + "（NoClassDefFoundError / ClassNotFoundException）。",
                "按日志提示补装缺失的前置 Mod 与正确版本；检查是否误删了 Mod 自带的依赖库，"
                        + "或 Mod 与当前游戏版本不匹配。",
                "Incompatible mod set|Missing or unsupported mandatory dependencies|"
                        + "requires.*which is missing|NoClassDefFoundError|ClassNotFoundException|"
                        + "Mod .* requires .* of .* which is missing",
                "Incompatible mod set|Missing or unsupported mandatory dependencies"));
        add(new Rule("DUPLICATE_MOD", "Mod 重复安装", "警告",
                "同一 Mod 被放进了多份（文件名不同但 mod id 相同），或同一个 jar 被加载两次。",
                "检查 mods 目录，删除重复的旧版本 jar，只保留一份。",
                "Duplicate mod|duplicate mod id|already registered.*mod|Mod .* is already loaded",
                null));
        add(new Rule("REGISTRY_CONFLICT", "注册表冲突（内容重名）", "严重",
                "两个 Mod 注册了同名的方块/物品/配方等注册项，后加载的一方覆盖失败。",
                "定位日志里冲突的注册名，移除其中一个 Mod，或改用不冲突的版本。",
                "Registry remapping failed|registry entry.*already|"
                        + "Trying to register.*already registered|Non-mapped registry",
                null));
        add(new Rule("JAVA_VERSION", "Java 版本不匹配", "严重",
                "游戏或 Mod 需要的 Java 版本高于当前使用的运行时（UnsupportedClassVersionError）。",
                "在首页 Java 下拉里选择更高版本的运行时；若列表里没有，点「＋ 添加 Java 路径」"
                        + "指定已安装的 JDK/JRE。",
                "UnsupportedClassVersionError|class file version .* is not supported",
                null));
        add(new Rule("OUT_OF_MEMORY", "内存不足", "严重",
                "分配给游戏的堆内存不够（OutOfMemoryError / GC overhead limit exceeded），"
                        + "大型整合包或高负载 Mod 常见。",
                "减少同时加载的 Mod；或调高启动参数 -Xmx（当前固定 2G，可在后续设置页开放调整）。",
                "OutOfMemoryError|GC overhead limit exceeded|Java heap space",
                null));
        add(new Rule("GRAPHICS", "显卡 / OpenGL 问题", "警告",
                "显卡驱动或 OpenGL 版本不满足游戏要求（Pixel format not accelerated / GLFW 报错）。",
                "更新显卡驱动；双显卡笔记本在显卡控制面板里把 java(w).exe 设为高性能显卡运行。",
                "Pixel format not accelerated|GLFW error|OpenGL.*(error|not supported)|"
                        + "Failed to create window|WGL.*failed",
                null));
        add(new Rule("CORRUPT_FILE", "游戏文件损坏", "严重",
                "客户端 jar 或依赖库压缩包损坏（ZipException / CRC 校验失败），下载中断或磁盘问题导致。",
                "在实例页对该实例点「重装」补全文件；仍失败则删除实例后重新下载。",
                "ZipException|invalid LOC header|invalid entry CRC|corrupted|"
                        + "Error reading.*jar",
                null));
        add(new Rule("AUTH", "登录会话失效", "警告",
                "账号凭据过期或被服务端拒绝（AuthenticationException / InvalidCredentials）。",
                "重新登录启动器账号后再启动游戏。",
                "AuthenticationException|InvalidCredentialsException|failed to authenticate|"
                        + "Invalid session",
                null));
        add(new Rule("CLASSPATH", "classpath / 版本不匹配", "严重",
                "启动时找不到主类或方法签名对不上（Could not find or load main class / "
                        + "NoSuchMethodError），通常是实例文件缺失或版本与依赖库不配套。",
                "在实例页点「重装」补全该实例文件；确认没有把不同版本的库混在一起。",
                "Could not find or load main class|NoSuchMethodError|LinkageError|"
                        + "Unsupported major.minor version",
                "Could not find or load main class|NoSuchMethodError"));
        add(new Rule("NETWORK", "网络 / 端口问题", "警告",
                "连接认证/资源服务器失败，或本地端口被占用（UnknownHost / Connection refused / "
                        + "Address already in use）。",
                "检查网络与代理；关闭占用端口的程序（如另一个正在运行的游戏实例）后重试。",
                "UnknownHostException|Connection refused|Address already in use|SocketException|"
                        + "Connection timed out",
                null));
        add(new Rule("LOADER", "加载器安装不完整", "严重",
                "Forge/Fabric 等加载器的库缺失或版本错误，游戏无法进入加载阶段。",
                "确认实例是该加载器版本并重装；或改用对应加载器的安装流程重新创建实例。",
                "net\\.minecraftforge.*(Exception|Error)|fabric-loader.*(Exception|Error)|"
                        + "Could not find net\\.fabricmc|forge.*failed to load",
                null));
    }

    private static void add(Rule r) {
        RULES.add(r);
    }

    /** 扫描游戏目录下的日志与崩溃报告，生成诊断报告。 */
    public static Report analyze(File gameDir) {
        Report report = new Report();
        List<File> logs = new ArrayList<>();
        File logsDir = new File(gameDir, "logs");
        // 优先固定两份主日志，再补最近的其它 .log（含 Eind-DX 诊断演示样本）
        addIfFile(logs, new File(logsDir, "latest.log"));
        addIfFile(logs, new File(logsDir, "launcher-output.log"));
        File[] extraLogs = logsDir.listFiles((d, n) -> n.toLowerCase().endsWith(".log"));
        if (extraLogs != null) {
            List<File> sorted = new ArrayList<>();
            for (File f : extraLogs) {
                sorted.add(f);
            }
            sorted.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            int added = 0;
            for (File f : sorted) {
                if (logs.contains(f)) {
                    continue;
                }
                if (added >= 4) {
                    break;
                }
                logs.add(f);
                added++;
            }
        }

        File crashDir = new File(gameDir, "crash-reports");
        File[] crashes = crashDir.listFiles((d, n) -> n.toLowerCase().endsWith(".txt"));
        if (crashes != null) {
            List<File> sorted = new ArrayList<>();
            for (File c : crashes) {
                sorted.add(c);
            }
            sorted.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (int i = 0; i < Math.min(3, sorted.size()); i++) {
                logs.add(sorted.get(i));
            }
        }

        Map<String, Finding> byRule = new LinkedHashMap<>();
        for (File log : logs) {
            report.scannedFiles.add(log.getAbsolutePath());
            scanFile(log, report, byRule);
        }

        // mods 目录清单（帮助定位冲突 Mod）
        File modsDir = new File(gameDir, "mods");
        File[] jars = modsDir.listFiles((d, n) -> n.toLowerCase().endsWith(".jar"));
        if (jars != null) {
            List<String> names = new ArrayList<>();
            for (File j : jars) {
                names.add(j.getName());
            }
            names.sort(String.CASE_INSENSITIVE_ORDER);
            for (String n : names) {
                if (report.mods.size() >= 30) {
                    report.mods.add("...（共 " + names.size() + " 个）");
                    break;
                }
                report.mods.add(n);
            }
        }

        for (Finding f : byRule.values()) {
            report.findings.add(f);
        }
        return report;
    }

    /** 扫描单个文件（逐行读取，超大文件只保留末尾部分）。 */
    private static void scanFile(File file, Report report, Map<String, Finding> byRule) {
        final int maxLines = 60000;
        List<String> tail = new ArrayList<>();
        int total = 0;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                Files.newInputStream(file.toPath()), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                total++;
                if (total > maxLines) {
                    if (tail.size() >= maxLines / 2) {
                        tail.remove(0);
                    }
                }
                tail.add(line);
            }
        } catch (IOException e) {
            return;
        }
        report.scannedLines += total;
        for (String line : tail) {
            String trimmed = line.length() > 400 ? line.substring(0, 400) + "…" : line;
            for (Rule rule : RULES) {
                if (rule.pattern.matcher(trimmed).find()) {
                    Finding f = byRule.get(rule.id);
                    if (f == null) {
                        f = new Finding(rule.id, rule.title, rule.severity, rule.cause, rule.advice);
                        byRule.put(rule.id, f);
                    }
                    f.count++;
                    if (f.evidence.size() < 3) {
                        f.evidence.add(trimmed.trim());
                    }
                }
            }
            if (report.firstError.isEmpty() && Pattern.compile(ERROR_LINE, Pattern.CASE_INSENSITIVE)
                    .matcher(trimmed).find()) {
                report.firstError = trimmed.trim();
            }
        }
    }

    private static void addIfFile(List<File> out, File f) {
        if (f.isFile()) {
            out.add(f);
        }
    }

    /** 把报告写到 {@code logs/eind-dx-report.txt}，返回文件路径。 */
    public static File writeReport(File gameDir, Report report) throws IOException {
        File logsDir = new File(gameDir, "logs");
        logsDir.mkdirs();
        File out = new File(logsDir, "eind-dx-report.txt");
        Files.writeString(out.toPath(), report.toText(), StandardCharsets.UTF_8);
        return out;
    }
}
