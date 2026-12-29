package com.xiuming.xuniterm.api.query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class QueryParser {
    public enum Field { TEXT, MOD, TAG, TOOLTIP }

    public record Term(Field field, String value, boolean negated) {
        public Term {
            field = field == null ? Field.TEXT : field;
            value = value == null ? "" : value;
        }

        public boolean matches(SearchDoc doc) {
            boolean hit;
            switch (field) {
                case MOD -> hit = matchesAny(doc.modKeys(), value);
                case TAG -> hit = matchesAny(doc.tags(), value);
                case TOOLTIP -> hit = SearchText.matches(doc.tooltip(), value);
                default -> hit = SearchText.matches(doc.text(), value);
            }
            return negated != hit;
        }

        private static boolean matchesAny(List<String> values, String needle) {
            for (String v : values) {
                if (SearchText.matches(v, needle)) return true;
            }
            return false;
        }
    }

    public static final class Clause {
        private final List<Term> terms;

        public Clause(List<Term> terms) {
            this.terms = terms == null ? List.of() : List.copyOf(terms);
        }

        public List<Term> terms() { return terms; }

        public boolean matches(SearchDoc doc) {
            for (Term t : terms) {
                if (!t.matches(doc)) return false;
            }
            return true;
        }
    }

    public static final class Query {
        private final List<Clause> clauses;
        private final String raw;

        public Query(List<Clause> clauses, String raw) {
            this.clauses = clauses == null ? List.of() : List.copyOf(clauses);
            this.raw = raw == null ? "" : raw;
        }

        public String raw() { return raw; }
        public List<Clause> clauses() { return clauses; }
        public boolean isEmpty() { return clauses.isEmpty(); }

        public boolean matches(SearchDoc doc) {
            if (clauses.isEmpty()) return true;
            for (Clause c : clauses) {
                if (c.matches(doc)) return true;
            }
            return false;
        }
    }

    private QueryParser() {}

    public static Query parse(String source) {
        String src = source == null ? "" : source.trim();
        if (src.isEmpty()) return new Query(List.of(), src);

        List<Clause> clauses = new ArrayList<>();
        List<Term> current = new ArrayList<>();
        int i = 0;
        int len = src.length();

        while (i < len) {
            char c = src.charAt(i);

            if (c == '|') {
                if (!current.isEmpty()) {
                    clauses.add(new Clause(current));
                    current = new ArrayList<>();
                }
                i++;
                continue;
            }

            if (c == '&' || Character.isWhitespace(c)) {
                i++;
                continue;
            }

            boolean negated = false;
            if (c == '!') {
                negated = true;
                i++;
                if (i >= len) break;
            }

            Field field = Field.TEXT;
            char prefix = src.charAt(i);
            if (prefix == '@' || prefix == '#' || prefix == '$') {
                field = prefix == '@' ? Field.MOD : (prefix == '#' ? Field.TAG : Field.TOOLTIP);
                i++;
            }

            int start = i;
            while (i < len) {
                char d = src.charAt(i);
                if (Character.isWhitespace(d) || d == '|' || d == '&') break;
                i++;
            }

            String value = src.substring(start, i);
            if (!value.isEmpty()) current.add(new Term(field, value, negated));
        }

        if (!current.isEmpty()) clauses.add(new Clause(current));
        return new Query(Collections.unmodifiableList(clauses), src);
    }
}
