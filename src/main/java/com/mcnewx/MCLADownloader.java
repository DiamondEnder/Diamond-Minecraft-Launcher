package com.mcnewx;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * MCLA 下载引擎。
 *
 * <p>职责：封装自研 {@code MCLemInstallAPI}，提供版本/依赖/资源的下载能力，具备：
 * <ul>
 *   <li>官方源 / 自建 API 源 / 公共镜像源 <b>三源容灾自动切换</b>；</li>
 *   <li><b>多线程下载</b>（线程池并发）；</li>
 *   <li>实时把下载进度回调到 UI（供界面展示/后续接入）。</li>
 * </ul>
 *
 * <p>骨架代码：仅建立源模型、容灾策略、并发与回调接口，具体下载实现待补充。
 * 详细理论见 {@code docs/02_MCLA_API.md}（待总指挥提供）。
 */
public class MCLADownloader {

    /** 下载源类型。 */
    public enum SourceType {
        OFFICIAL,       // 官方源
        SELF_BUILT,     // 自建 API 源
        PUBLIC_MIRROR   // 公共镜像源
    }

    /** 单个下载源。 */
    public static class DownloadSource {
        private final SourceType type;
        private final String baseUrl;
        private final int priority;
        private boolean available = true;

        public DownloadSource(SourceType type, String baseUrl, int priority) {
            this.type = type;
            this.baseUrl = baseUrl;
            this.priority = priority;
        }

        public SourceType getType() { return type; }
        public String getBaseUrl() { return baseUrl; }
        public int getPriority() { return priority; }
        public boolean isAvailable() { return available; }
        public void setAvailable(boolean available) { this.available = available; }
    }

    /** 下载进度回调，实时输出到 UI 日志面板。 */
    public interface ProgressListener {
        void onProgress(String fileName, long downloaded, long total);
        void onComplete(String fileName);
        void onError(String fileName, Throwable error);
    }

    /** 已注册的下载源，按优先级排序（官方 > 自建 > 公共镜像）。 */
    private final List<DownloadSource> sources = new java.util.ArrayList<>();

    /** 多线程下载线程池。 */
    private ExecutorService executor = Executors.newFixedThreadPool(
            Math.max(2, Runtime.getRuntime().availableProcessors() - 1));

    /** UI 日志回调。 */
    private ProgressListener listener;

    /** 当前容灾策略（自动切换）。 */
    private SourceType failoverPolicy = SourceType.OFFICIAL;

    /** 注册一个下载源。 */
    public void addSource(DownloadSource source) {
        sources.add(source);
        sources.sort(java.util.Comparator.comparingInt(DownloadSource::getPriority));
    }

    /** 设置容灾切换策略。 */
    public void setFailoverPolicy(SourceType policy) {
        this.failoverPolicy = policy;
    }

    /** 绑定 UI 日志回调。 */
    public void setProgressListener(ProgressListener listener) {
        this.listener = listener;
    }

    /** 按容灾策略选择当前可用的源。 */
    public DownloadSource selectSource() {
        // TODO: 从 failoverPolicy 起按优先级找第一个 available 的源
        return sources.stream()
                .filter(DownloadSource::isAvailable)
                .findFirst()
                .orElse(null);
    }

    /** 下载单个文件：失败时自动切换到下一可用源重试。 */
    public void downloadFile(String url, String destPath) {
        // TODO: 封装 MCLemInstallAPI；多线程下载 + 断点续传 + sha1 校验
        // TODO: 源失败 -> 标记不可用 -> 切换到下一源重试
        // TODO: 回调 listener.onProgress / onComplete / onError
    }

    /** 下载完整版本（版本 JSON + 资源 + 依赖）。 */
    public void downloadVersion(String versionId) {
        // TODO: 组装版本下载任务，分发到线程池
    }

    /** 关闭线程池。 */
    public void shutdown() {
        executor.shutdown();
    }

    /** 获取当前注册的下载源。 */
    public List<DownloadSource> getSources() {
        return sources;
    }
}
