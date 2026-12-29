package com.xiuming.xuniterm.api.sort;

public final class GlobalSortPlan {
    public static final String SKIP_NONE = "";
    public static final String SKIP_INVALID = "invalid_snapshot";
    public static final String SKIP_PLAN = "invalid_plan";
    public static final String SKIP_BUDGET = "budget_exceeded";

    public record Move(String sourceContainer, int sourceSlot, String targetContainer, int targetSlot,
                       long count, MoveKind kind) {}

    private final java.util.List<Move> moves;
    private final long expectedTotal;
    private final boolean noOp;
    private final String skipReason;

    public GlobalSortPlan(java.util.List<Move> moves, long expectedTotal, boolean noOp, String skipReason) {
        this.moves = moves == null ? java.util.List.of() : java.util.List.copyOf(moves);
        this.expectedTotal = expectedTotal;
        this.noOp = noOp;
        this.skipReason = skipReason == null ? "" : skipReason;
    }

    public java.util.List<Move> moves() { return moves; }
    public long expectedTotal() { return expectedTotal; }
    public boolean noOp() { return noOp; }
    public String skipReason() { return skipReason; }
    public boolean isSkipped() { return !skipReason.isEmpty(); }
    public int estimatedClicks() {
        int clicks = 0;
        for (Move m : moves) clicks += m.kind() == MoveKind.SWAP ? 3 : 2;
        return clicks;
    }
}
