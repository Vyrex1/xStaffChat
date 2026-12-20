package it.vyrex.xstaffchat.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts every color style plugins use (LuckPerms, TAB, ...) into '&' codes + &#RRGGBB. */
public final class Colors {
    // &x&r&r&g&g&b&b  /  §x§r§r§g§g§b§b
    private static final Pattern SPIGOT_HEX = Pattern.compile("(?i)[&§]x([&§][0-9a-f]){6}");
    private static final Pattern ANGLE_HEX = Pattern.compile("(?i)<#([0-9a-f]{6})>");
    private static final Pattern BRACE_HEX = Pattern.compile("(?i)\\{#([0-9a-f]{6})\\}");

    private Colors() { }

    public static String normalize(String s) {
        if (s == null || s.isEmpty()) return "";
        Matcher m = SPIGOT_HEX.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String digits = m.group().replaceAll("(?i)[&§x]", "");
            m.appendReplacement(sb, Matcher.quoteReplacement("&#" + digits));
        }
        m.appendTail(sb);
        String out = sb.toString().replace('§', '&');
        out = ANGLE_HEX.matcher(out).replaceAll("&#$1");
        out = BRACE_HEX.matcher(out).replaceAll("&#$1");
        return out;
    }
}
