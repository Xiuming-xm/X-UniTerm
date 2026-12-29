package com.xiuming.xuniterm.api.action;

import java.util.ArrayList;
import java.util.List;

public final class ExactTakePlanner {
    public record Result(List<ClickStep> steps, int cursorCount, int slotCount, String rejectReason) {
        public Result {
            steps = steps == null ? List.of() : List.copyOf(steps);
            rejectReason = rejectReason == null ? "" : rejectReason;
        }

        public boolean ok() { return rejectReason.isEmpty(); }
    }

    private ExactTakePlanner() {}

    public static Result planTake(int stackCount, int requested, int slot) {
        if (slot < 0) return reject("invalid_slot");
        if (stackCount <= 0) return reject("empty_stack");
        if (requested <= 0) return reject("invalid_amount");
        if (requested > stackCount) return reject("insufficient");

        List<ClickStep> steps = new ArrayList<>();
        steps.add(new ClickStep(slot, 0, false, Intent.TAKE_ALL_TO_CURSOR));

        int remaining = stackCount - requested;
        for (int i = 0; i < remaining; i++) {
            steps.add(new ClickStep(slot, 1, false, Intent.PLACE_ONE_FROM_CURSOR));
        }
        return new Result(steps, requested, remaining, "");
    }

    public static Result planStore(int cursorCount, int requested, int slot, int targetFree) {
        if (slot < 0) return reject("invalid_slot");
        if (cursorCount <= 0) return reject("empty_cursor");
        if (requested <= 0) return reject("invalid_amount");
        if (requested > cursorCount) return reject("insufficient_cursor");
        if (requested > targetFree) return reject("target_full");

        List<ClickStep> steps = new ArrayList<>();
        if (requested == cursorCount) {
            steps.add(new ClickStep(slot, 0, false, Intent.PLACE_ALL_FROM_CURSOR));
        } else {
            for (int i = 0; i < requested; i++) {
                steps.add(new ClickStep(slot, 1, false, Intent.PLACE_ONE_FROM_CURSOR));
            }
        }
        return new Result(steps, cursorCount - requested, requested, "");
    }

    private static Result reject(String reason) {
        return new Result(List.of(), 0, 0, reason);
    }
}
