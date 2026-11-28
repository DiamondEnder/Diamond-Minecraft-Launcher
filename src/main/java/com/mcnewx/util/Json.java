package com.mcnewx.util;

import java.util.ArrayList;
import java.util.List;

/**
 * 轻量 JSON 提取工具（零第三方依赖，仅用字符扫描）。
 *
 * <p>面向"从已知结构的 JSON 里取字段"的手写解析场景（如 Modrinth API 响应），
 * 不做完整 JSON 校验；字段缺失返回 null / 空列表，不抛异常。
 */
public final class Json {

    private Json() {
    }

    /** 返回 key 的数组文本（含方括号）；不存在返回 null。 */
    public static String arr(String json, String key) {
        return raw(json, key, '[');
    }

    /** 返回 key 的对象文本（含花括号）；不存在返回 null。 */
    public static String obj(String json, String key) {
        return raw(json, key, '{');
    }

    /** 返回 key 的字符串值（去引号）；不存在或不是字符串返回 null。 */
    public static String str(String json, String key) {
        int k = json.indexOf("\"" + key + "\"");
        if (k < 0) {
            return null;
        }
        int colon = json.indexOf(':', k);
        if (colon < 0) {
            return null;
        }
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') {
            return null;
        }
        int end = skipString(json, i);
        return json.substring(i + 1, end).replace("\\\"", "\"").replace("\\\\", "\\");
    }

    /** 返回 key 的数字值；不存在返回 0。 */
    public static long num(String json, String key) {
        int k = json.indexOf("\"" + key + "\"");
        if (k < 0) {
            return 0;
        }
        int colon = json.indexOf(':', k);
        if (colon < 0) {
            return 0;
        }
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        int j = i;
        while (j < json.length() && !Character.isWhitespace(json.charAt(j))
                && json.charAt(j) != ',' && json.charAt(j) != '}' && json.charAt(j) != ']') {
            j++;
        }
        if (j <= i) {
            return 0;
        }
        try {
            return Long.parseLong(json.substring(i, j).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 解析数组文本（以 [ 开头）中的所有顶层字符串。 */
    public static List<String> strings(String arrayText) {
        List<String> out = new ArrayList<>();
        if (arrayText == null) {
            return out;
        }
        int i = 0;
        while (i < arrayText.length()) {
            char c = arrayText.charAt(i);
            if (c == '"') {
                int end = skipString(arrayText, i);
                out.add(arrayText.substring(i + 1, end).replace("\\\"", "\"").replace("\\\\", "\\"));
                i = end + 1;
            } else {
                i++;
            }
        }
        return out;
    }

    /** 解析数组文本（以 [ 开头）中的所有顶层对象（完整保留嵌套结构）。 */
    public static List<String> objects(String arrayText) {
        List<String> out = new ArrayList<>();
        if (arrayText == null) {
            return out;
        }
        int i = 0;
        while (i < arrayText.length()) {
            char c = arrayText.charAt(i);
            if (c == '{') {
                int close = match(arrayText, i);
                if (close < 0) {
                    break;
                }
                out.add(arrayText.substring(i, close + 1));
                i = close + 1;
            } else if (c == '"') {
                i = skipString(arrayText, i) + 1;
            } else {
                i++;
            }
        }
        return out;
    }

    // ---------------- 内部 ----------------

    private static String raw(String json, String key, char expected) {
        int k = json.indexOf("\"" + key + "\"");
        if (k < 0) {
            return null;
        }
        int colon = json.indexOf(':', k);
        if (colon < 0) {
            return null;
        }
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != expected) {
            return null;
        }
        int close = match(json, i);
        return close < 0 ? null : json.substring(i, close + 1);
    }

    /** 找到 open 处配对闭合的括号（跳过字符串内容）。 */
    private static int match(String text, int open) {
        char openC = text.charAt(open);
        char closeC = openC == '{' ? '}' : ']';
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                i = skipString(text, i);
                continue;
            }
            if (c == openC) {
                depth++;
            } else if (c == closeC) {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** 跳过字符串（i 指向开引号），返回闭合引号的下标。 */
    private static int skipString(String text, int i) {
        i++;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == '"') {
                return i;
            }
            i++;
        }
        return i;
    }
}
