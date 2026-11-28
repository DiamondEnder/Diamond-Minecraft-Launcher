package com.mcnewx.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 文本小工具。 */
public final class TextUtil {

    private TextUtil() {
    }

    /** 提取首个匹配的捕获组；无匹配返回 null。 */
    public static String grep(String text, String pattern) {
        Matcher m = Pattern.compile(pattern).matcher(text);
        return m.find() ? m.group(1) : null;
    }
}
