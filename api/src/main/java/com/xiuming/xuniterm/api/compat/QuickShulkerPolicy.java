package com.xiuming.xuniterm.api.compat;

public final class QuickShulkerPolicy {
    public record Resolution(boolean enabled, boolean fallbackOff, QuickShulkerMode nextMode) {}

    private QuickShulkerPolicy() {}

    public static Resolution resolve(QuickShulkerMode mode, boolean available) {
        if (mode == null) mode = QuickShulkerMode.AUTO;
        return switch (mode) {
            case OFF -> new Resolution(false, false, QuickShulkerMode.OFF);
            case AUTO -> new Resolution(available, false, QuickShulkerMode.AUTO);
            case ON -> available
                    ? new Resolution(true, false, QuickShulkerMode.ON)
                    : new Resolution(false, true, QuickShulkerMode.OFF);
        };
    }

    public static QuickShulkerMode afterRejected(QuickShulkerMode mode) {
        return mode == QuickShulkerMode.ON ? QuickShulkerMode.OFF : (mode == null ? QuickShulkerMode.OFF : mode);
    }
}
