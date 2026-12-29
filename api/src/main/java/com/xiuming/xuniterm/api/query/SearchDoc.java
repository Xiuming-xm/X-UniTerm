package com.xiuming.xuniterm.api.query;

import java.util.List;

public record SearchDoc(String text, List<String> modKeys, List<String> tags, String tooltip) {
    public SearchDoc {
        text = text == null ? "" : text;
        modKeys = modKeys == null ? List.of() : List.copyOf(modKeys);
        tags = tags == null ? List.of() : List.copyOf(tags);
        tooltip = tooltip == null ? "" : tooltip;
    }
}
