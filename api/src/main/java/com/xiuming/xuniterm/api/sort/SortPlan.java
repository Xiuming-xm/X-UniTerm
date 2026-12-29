package com.xiuming.xuniterm.api.sort;

import java.util.List;

public record SortPlan(
        List<SortMove> moves,
        List<SlotSnapshot> expectedFinal,
        long expectedTotal,
        boolean noOp,
        String skipReason,
        int estimatedClicks) {
    public SortPlan {
        moves = moves == null ? List.of() : List.copyOf(moves);
        expectedFinal = expectedFinal == null ? List.of() : List.copyOf(expectedFinal);
        skipReason = skipReason == null ? "" : skipReason;
    }

    public boolean isSkipped() { return !skipReason.isEmpty(); }
}
