package com.xiuming.xuniterm.api.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class ScreenPolicy {
    private ScreenPolicy() {}

    public static boolean matches(String pattern, String id) {
        if (pattern == null || id == null) return false;
        String p = pattern.trim();
        String s = id.trim();
        if (p.isEmpty() || s.isEmpty()) return false;
        if (p.equals("*") || p.equals(".*")) return true;
        if (p.indexOf('*') >= 0 || p.indexOf('?') >= 0) {
            return wildcardRegex(p).matcher(s.toLowerCase(Locale.ROOT)).matches();
        }
        return p.equalsIgnoreCase(s);
    }

    public static boolean matchesList(String list, String id) {
        if (list == null || list.isEmpty()) return false;
        for (String pattern : parseList(list)) {
            if (matches(pattern, id)) return true;
        }
        return false;
    }

    public static List<String> parseList(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String part : raw.split("[,;\\n]")) {
            String s = part.trim();
            if (!s.isEmpty() && !out.contains(s)) out.add(s);
        }
        return out;
    }

    public static String joinList(Collection<String> values) {
        if (values == null || values.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            String s = v == null ? "" : v.trim();
            if (s.isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.toString();
    }

    public static boolean isEnabled(String id, String disabledList) {
        return !matchesList(disabledList, id);
    }

    public static boolean isDefaultExpanded(String id, String fixedList, String expandedList, String disabledList) {
        if (matchesList(disabledList, id)) return false;
        return matchesList(fixedList, id) || matchesList(expandedList, id);
    }

    private static java.util.regex.Pattern wildcardRegex(String pattern) {
        String p = pattern.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder("^");
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c == '*' ) {
                if (i + 1 < p.length() && p.charAt(i + 1) == '*') continue;
                sb.append(".*");
            } else if (c == '?') {
                sb.append('.');
            } else {
                sb.append(java.util.regex.Pattern.quote(String.valueOf(c)));
            }
        }
        sb.append('$');
        return java.util.regex.Pattern.compile(sb.toString());
    }
}
