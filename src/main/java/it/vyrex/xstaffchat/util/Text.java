package it.vyrex.xstaffchat.util;

import java.util.Map;
import java.util.regex.Pattern;

public final class Text {
    private static final Pattern COLORS = Pattern.compile("(?i)[&§]#[0-9a-f]{6}|[&§][0-9a-fk-orx]");

    private Text() { }

    /** Single-pass %placeholder% replacement: values are never re-scanned (no placeholder injection). */
    public static String apply(String template, Map<String, String> vars) {
        if (template == null) return "";
        StringBuilder out = new StringBuilder(template.length() + 32);
        int i = 0;
        while (i < template.length()) {
            char c = template.charAt(i);
            if (c == '%') {
                int j = template.indexOf('%', i + 1);
                if (j > i) {
                    String v = vars.get(template.substring(i + 1, j));
                    if (v != null) {
                        out.append(v);
                        i = j + 1;
                        continue;
                    }
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    public static String strip(String s) { return s == null ? "" : COLORS.matcher(s).replaceAll(""); }

    public static boolean hasColors(String s) { return s != null && COLORS.matcher(s).find(); }
}
