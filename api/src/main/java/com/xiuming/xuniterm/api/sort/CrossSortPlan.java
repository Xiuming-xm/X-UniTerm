package com.xiuming.xuniterm.api.sort;

import java.util.List;

public final class CrossSortPlan {
    public static final String SKIP_NONE = "";
    public static final String SKIP_BUDGET = "budget_exceeded";
    public static final String SKIP_INVALID = "invalid_snapshot";

    public record Move(String sourceKey, int sourceSlot, String targetKey, int targetSlot, String identityKey, long count, MoveKind kind) {}

    private final List<Move> moves;
    private final long expectedTotal;
    private final boolean noOp;
    private final String skipReason;

    public CrossSortPlan(List<Move> moves, long expectedTotal, boolean noOp, String skipReason) {
        this.moves = moves == null ? List.of() : List.copyOf(moves);
        this.expectedTotal = expectedTotal;
        this.noOp = noOp;
        this.skipReason = skipReason == null ? "" : skipReason;
    }

    public List<Move> moves() { return moves; }
    public long expectedTotal() { return expectedTotal; }
    public boolean noOp() { return noOp; }
    public String skipReason() { return skipReason; }
    public boolean isSkipped() { return !skipReason.isEmpty(); }
    public int estimatedClicks() {
        int clicks = 0;
        for (Move m : moves) clicks += 2;
        return clicks;
    }
}
