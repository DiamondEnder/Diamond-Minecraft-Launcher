package com.mcnewx.game;

import com.mcnewx.util.Json;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Modrinth 公开 API 客户端（零第三方依赖，手写 JSON 解析）。
 *
 * <p>用于「下载」页的 Mod / 资源包搜索与下载：数据来源为 Modrinth 公开 API，
 * 搜索元数据 + 取最新发布版本的下载直链；下载文件复用 {@link Mirrors} 的单源下载。
 */
public final class Modrinth {

    /** Modrinth API 根地址。 */
    public static final String API = "https://api.modrinth.com/v2";

    /** 搜索结果条目。 */
    public static final class Hit {
        public final String projectId;
        public final String title;
        public final String description;
        public final String author;
        public final long downloads;
        public final List<String> versions;
        /** 项目图标地址（Modrinth CDN），可能为空。 */
        public final String iconUrl;

        public Hit(String projectId, String title, String description, String author,
                   long downloads, List<String> versions) {
            this(projectId, title, description, author, downloads, versions, null);
        }

        public Hit(String projectId, String title, String description, String author,
                   long downloads, List<String> versions, String iconUrl) {
            this.projectId = projectId;
            this.title = title;
            this.description = description;
            this.author = author;
            this.downloads = downloads;
            this.versions = versions;
            this.iconUrl = iconUrl;
        }
    }

    private Modrinth() {
    }

    /**
     * 按关键词搜索。
     *
     * @param projectType "mod"（Mod）或 "resourcepack"（资源包）
     */
    public static List<Hit> search(String query, String projectType, int limit) throws IOException {
        String facets = "[[" + "\"project_type:" + projectType + "\"" + "]]";
        String url = API + "/search?query="
                + URLEncoder.encode(query == null ? "" : query, StandardCharsets.UTF_8)
                + "&facets=" + URLEncoder.encode(facets, StandardCharsets.UTF_8)
                + "&limit=" + limit;
        String text = Mirrors.fetchText(url);
        String hits = Json.arr(text, "hits");
        List<Hit> out = new ArrayList<>();
        for (String obj : Json.objects(hits)) {
            String id = Json.str(obj, "project_id");
            String title = Json.str(obj, "title");
            if (id == null || title == null) {
                continue;
            }
            out.add(new Hit(id, title, Json.str(obj, "description"),
                    Json.str(obj, "author"), Json.num(obj, "downloads"),
                    Json.strings(Json.arr(obj, "versions")), Json.str(obj, "icon_url")));
        }
        return out;
    }

    /**
     * 取项目最新发布版本的下载文件。
     *
     * @return 二元组 {文件名, 下载直链}；无可用文件抛 IOException。
     */
    public static String[] latestFile(String projectId) throws IOException {
        String text = Mirrors.fetchText(API + "/project/" + projectId + "/version");
        for (String v : Json.objects(text)) {
            for (String fileObj : Json.objects(Json.arr(v, "files"))) {
                String url = Json.str(fileObj, "url");
                String filename = Json.str(fileObj, "filename");
                if (url != null) {
                    return new String[]{filename == null ? "" : filename, url};
                }
            }
        }
        throw new IOException("该 Mod 没有可用的下载文件");
    }

    /**
     * 最新发布文件，额外带 SHA-1 校验值。
     *
     * @return 三元组 {文件名, 下载直链, sha1（可能为 null）}
     */
    public static String[] latestFileWithHash(String projectId) throws IOException {
        String text = Mirrors.fetchText(API + "/project/" + projectId + "/version");
        for (String v : Json.objects(text)) {
            for (String fileObj : Json.objects(Json.arr(v, "files"))) {
                String url = Json.str(fileObj, "url");
                if (url == null) {
                    continue;
                }
                String filename = Json.str(fileObj, "filename");
                String hashes = Json.obj(fileObj, "hashes");
                String sha1 = hashes == null ? null : Json.str(hashes, "sha1");
                return new String[]{filename == null ? "" : filename, url, sha1};
            }
        }
        throw new IOException("这个项目没有可用的下载文件");
    }
}
