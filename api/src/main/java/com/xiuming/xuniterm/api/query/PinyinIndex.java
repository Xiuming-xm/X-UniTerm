package com.xiuming.xuniterm.api.query;

public final class PinyinIndex {
    private PinyinIndex() {}

    public static boolean matches(String text, String query) {
        return SearchText.matches(text, query);
    }

    public static boolean matchesAny(String query, String... texts) {
        return SearchText.matchesAny(query, texts);
    }

    public static String initials(String text) {
        return PinyinTable.initials(text == null ? "" : text);
    }

    public static String full(String text) {
        return PinyinTable.full(text == null ? "" : text);
    }

    public static String syllables(String text) {
        return PinyinTable.syllables(text == null ? "" : text);
    }
}
