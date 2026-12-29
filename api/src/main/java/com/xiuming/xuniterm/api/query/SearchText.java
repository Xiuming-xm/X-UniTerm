package com.xiuming.xuniterm.api.query;

import java.util.Locale;

public final class SearchText
{
    private SearchText()
    {
    }

    public static boolean matches(String haystack, String needle)
    {
        if (needle == null)
        {
            return true;
        }

        final String query = needle.trim().toLowerCase(Locale.ROOT);

        if (query.isEmpty())
        {
            return true;
        }

        final String text = haystack == null ? "" : haystack.toLowerCase(Locale.ROOT);

        if (text.contains(query))
        {
            return true;
        }

        if (containsHan(query))
        {
            return false;
        }

        if (PinyinTable.initials(text).contains(query))
        {
            return true;
        }

        if (PinyinTable.full(text).contains(query.replace(" ", "")))
        {
            return true;
        }

        return PinyinTable.syllables(text).contains(query);
    }

    public static boolean matchesAny(String needle, String... haystacks)
    {
        if (needle == null || needle.trim().isEmpty())
        {
            return true;
        }

        if (haystacks == null)
        {
            return false;
        }

        for (final String haystack : haystacks)
        {
            if (matches(haystack, needle))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean containsHan(String text)
    {
        for (int i = 0; i < text.length(); i++)
        {
            if (PinyinTable.of(text.charAt(i)) != null)
            {
                return true;
            }
        }

        return false;
    }
}
