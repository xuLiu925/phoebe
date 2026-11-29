package com.rebuild.phoebe.common;

import java.util.regex.Pattern;

/**
 * 文本规则工具。
 */
public final class TextRules {

    /** 中英文标点。 */
    private static final String PUNCT = "[\\p{P}\\p{S}&&[^#@_\\-/:.%（）()《》<>\"“”'‘’]]";
    private static final Pattern CONSECUTIVE_PUNCT = Pattern.compile(PUNCT + "{2,}");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");

    private TextRules() {
    }

    /**
     * 按“汉字=2 字符、其他=1 字符”计数。
     */
    @Evidence(level = EvidenceLevel.PUBLIC, source = "A", note = "问题不少于10字符(=5汉字)，不多于98字符(=49汉字)")
    public static int countChars(String s) {
        if (s == null) {
            return 0;
        }
        int n = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            n += isWide(cp) ? 2 : 1;
            i += Character.charCount(cp);
        }
        return n;
    }

    private static boolean isWide(int cp) {
        Character.UnicodeScript sc = Character.UnicodeScript.of(cp);
        if (sc == Character.UnicodeScript.HAN) {
            return true;
        }
        Character.UnicodeBlock b = Character.UnicodeBlock.of(cp);
        return b == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION
                || b == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS;
    }

    /**
     * 是否含有 2 个及以上连续标点（如 “？？”“！！”）。
     * 原文举例为重复的问号/叹号；省略号“……”是否允许 [U]，此处按连续标点处理。
     */
    @Evidence(level = EvidenceLevel.PUBLIC, source = "A", note = "不能含有2个及以上的连续标点符号")
    public static boolean hasConsecutivePunct(String s) {
        return s != null && CONSECUTIVE_PUNCT.matcher(s).find();
    }

    /**
     * 包断词归一化：去掉标点、符号、各种空白（含不间断空格、全角空格）并转小写（与 CPT 订单 keyword_norm 一致）。
     * 原写法 \\s 匹配不到不间断空格（U+00A0），带与不带它的同一个词会被当成两个词。
     */
    public static String normalizeKeyword(String s) {
        if (s == null) {
            return "";
        }
        return s.replaceAll("[\\p{P}\\p{S}\\p{Z}\\s]", "").toLowerCase();
    }

    /**
     * 空格规范化：不间断空格（U+00A0 等）、全角空格（U+3000）换成半角空格并去掉首尾空白。
     * 对应原项目线上问题：问题里带不间断空格，转 GBK 失败，被误判成短词。
     */
    public static String normalizeSpaces(String s) {
        if (s == null) {
            return null;
        }
        return s.replace('\u00A0', ' ').replace('\u2007', ' ').replace('\u202F', ' ').replace('\u3000', ' ').trim();
    }

    private static final java.nio.charset.Charset GBK = java.nio.charset.Charset.forName("GBK");

    /** 第一个无法用 GBK 表示的字符位置；全部可以表示返回 -1。 */
    public static int firstNonGbkChar(String s) {
        if (s == null) {
            return -1;
        }
        java.nio.charset.CharsetEncoder encoder = GBK.newEncoder();
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (!encoder.canEncode(new String(Character.toChars(cp)))) {
                return i;
            }
            i += Character.charCount(cp);
        }
        return -1;
    }

    /** GBK 字节数（汉字 2 字节）；包含无法用 GBK 表示的字符时抛 IllegalArgumentException（不再按“?”计 1 字节）。 */
    public static int gbkLength(String s) {
        if (s == null) {
            return 0;
        }
        int bad = firstNonGbkChar(s);
        if (bad >= 0) {
            throw new IllegalArgumentException(String.format("illegal char U+%04X", s.codePointAt(bad)));
        }
        return s.getBytes(GBK).length;
    }

    /** 去掉富文本 HTML 标签，用于答案字数统计。 */
    public static String stripHtml(String s) {
        if (s == null) {
            return "";
        }
        return HTML_TAG.matcher(s).replaceAll("").replace("&nbsp;", " ").trim();
    }
}
