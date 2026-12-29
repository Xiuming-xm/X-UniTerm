package com.xiuming.xuniterm.api.query;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class SearchCompleter {
    public static final int MAX_CANDIDATES = 64;
    public static final int MAX_CACHE = 256;

    private SearchCompleter() {}

    public static String sanitize(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '|' || c == '&' || c == '/' || c == '"' || c == '\\' || c == '\'' || Character.isWhitespace(c)) continue;
            sb.append(c);
        }
        return sb.toString();
    }

    public static List<String> complete(String prefix, Collection<String> candidates) {
        if (candidates == null || candidates.isEmpty()) return List.of();
        String rawPrefix = prefix == null ? "" : prefix;
        String needle = rawPrefix.toLowerCase(Locale.ROOT);
        Set<String> seen = new LinkedHashSet<>();

        for (String cand : candidates) {
            String c = sanitize(cand);
            if (c.isEmpty()) continue;
            if (!c.toLowerCase(Locale.ROOT).startsWith(needle)) continue;
            seen.add(c);
        }

        List<String> list = new ArrayList<>(seen);
        list.sort((a, b) -> {
            boolean ax = a.startsWith(rawPrefix);
            boolean bx = b.startsWith(rawPrefix);
            if (ax != bx) return ax ? -1 : 1;
            int c = Integer.compare(a.length(), b.length());
            if (c != 0) return c;
            return a.compareTo(b);
        });
        if (list.size() > MAX_CANDIDATES) return Collections.unmodifiableList(new ArrayList<>(list.subList(0, MAX_CANDIDATES)));
        return Collections.unmodifiableList(list);
    }
}
