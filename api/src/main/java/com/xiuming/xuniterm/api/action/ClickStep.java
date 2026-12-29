package com.xiuming.xuniterm.api.action;

public record ClickStep(int slot, int button, boolean shift, Intent intent) {
    public ClickStep {
        if (intent == null) throw new IllegalArgumentException("intent == null");
        if (button != 0 && button != 1) throw new IllegalArgumentException("button must be 0 or 1");
    }

    public boolean left() { return button == 0; }
    public boolean right() { return button == 1; }
}
