package com.xiuming.xuniterm.api.action;

public final class ClickSemantics {
    private ClickSemantics() {}

    public static Intent resolve(boolean pointerHasItem, int button, boolean shift) {
        if (button != 0 && button != 1) return null;

        if (pointerHasItem) {
            return button == 0 ? Intent.PLACE_ALL_FROM_CURSOR : Intent.PLACE_ONE_FROM_CURSOR;
        }

        if (shift) {
            return button == 0 ? Intent.SHIFT_TAKE_ALL_TO_INVENTORY : Intent.SHIFT_TAKE_HALF_TO_INVENTORY;
        }

        return button == 0 ? Intent.TAKE_ALL_TO_CURSOR : Intent.TAKE_HALF_TO_CURSOR;
    }

    public static Intent panelClick(boolean pointerHasItem) {
        return pointerHasItem ? Intent.RETURN_CURSOR_TO_INVENTORY : null;
    }

    public static boolean usesQuickMove(Intent intent) {
        return false;
    }
}
