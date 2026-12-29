package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.xiuming.xuniterm.api.craft.CraftInput;
import com.xiuming.xuniterm.api.craft.CraftPlan;
import com.xiuming.xuniterm.api.craft.CraftPlanner;
import com.xiuming.xuniterm.api.craft.CraftRecipe;
import com.xiuming.xuniterm.api.craft.CraftResult;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class CraftingService {
    public interface Done {
        void onDone(boolean success, String reason, int crafted);
    }

    private CraftingService() {}

    public static Map<String, Long> available(Minecraft mc) {
        final Map<String, Long> out = new LinkedHashMap<>();
        if (mc == null || mc.player == null || mc.level == null) return out;
        for (int inv = 0; inv < 36; inv++) {
            final ItemStack s = mc.player.getInventory().getItem(inv);
            if (s.isEmpty()) continue;
            out.merge(StackIds.identityKey(s), (long) s.getCount(), Long::sum);
        }
        final String dim = mc.level.dimension().identifier().toString();
        for (ContainerRecord rec : ContainerDatabase.all()) {
            if (!rec.dimension.isEmpty() && !rec.dimension.equals(dim)) continue;
            if (!mc.level.isLoaded(new BlockPos(rec.x, rec.y, rec.z))) continue;
            if (!ContainerTargets.reachable(mc, rec)) continue;
            for (ContainerRecord.Slot s : rec.slots) {
                if (s.count <= 0) continue;
                out.merge(s.identityKey, (long) s.count, Long::sum);
            }
        }
        return out;
    }

    public static CraftPlan plan(Minecraft mc, CraftRecipe recipe) {
        if (recipe == null) return null;
        return CraftPlanner.plan(recipe, available(mc));
    }

    public static boolean craft(Minecraft mc, CraftRecipe recipe, CraftPlan plan, Done done) {
        if (mc == null || mc.player == null || mc.level == null || recipe == null || plan == null) {
            fail(done, "invalid");
            return false;
        }
        if (!plan.isCraftable()) {
            fail(done, "missing_materials");
            return false;
        }
        XutLog.debug("craft request " + recipe.id() + " pointer=" + PointerModel.active()
                + " busy=" + InteractionEngine.isBusy());
        if (PointerModel.active() || InteractionEngine.isBusy()) {
            fail(done, PointerModel.active() ? "pointer_busy" : "busy");
            return false;
        }

        final BlockPos tablePos = findTable(mc);
        final boolean use2x2 = tablePos == null;
        if (use2x2 && !recipe.fits2x2()) {
            fail(done, "needs_table");
            return false;
        }
        if (use2x2 && !(mc.player.containerMenu instanceof InventoryMenu)) {
            fail(done, "needs_inventory");
            return false;
        }

        final Map<String, Integer> fromContainers = new LinkedHashMap<>();
        final Map<ContainerRecord, Map<String, Integer>> perContainer = new LinkedHashMap<>();
        for (CraftInput input : plan.inputs()) {
            int need = (int) Math.min(Integer.MAX_VALUE, input.count());
            for (int inv = 0; inv < 36 && need > 0; inv++) {
                final ItemStack s = mc.player.getInventory().getItem(inv);
                if (s.isEmpty() || !input.identityKey().equals(StackIds.identityKey(s))) continue;
                need -= Math.min(need, s.getCount());
            }
            if (need <= 0) continue;
            fromContainers.merge(input.identityKey(), need, Integer::sum);
        }
        if (!fromContainers.isEmpty()) {
            for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
                for (ContainerRecord.Slot slot : rec.slots) {
                    int need = fromContainers.getOrDefault(slot.identityKey, 0);
                    if (need <= 0) continue;
                    int take = Math.min(need, slot.count);
                    if (take <= 0) continue;
                    perContainer.computeIfAbsent(rec, k -> new LinkedHashMap<>()).merge(slot.identityKey, take, Integer::sum);
                    fromContainers.put(slot.identityKey, need - take);
                }
            }
            for (Map.Entry<String, Integer> e : fromContainers.entrySet()) {
                if (e.getValue() > 0) {
                    fail(done, "missing_materials");
                    return false;
                }
            }
        }

        final CraftJob job = new CraftJob();
        for (Map.Entry<ContainerRecord, Map<String, Integer>> e : perContainer.entrySet()) {
            final ContainerRecord rec = e.getKey();
            final Map<String, Integer> amounts = e.getValue();
            final BlockPos pos = new BlockPos(rec.x, rec.y, rec.z).immutable();
            InteractionEngine.submit(new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                    new GatherTask(rec, amounts, job), (success, reason, moved) -> {
                        if (!success) job.gatherFailed = true;
                    }));
        }
        final java.util.concurrent.atomic.AtomicBoolean doneOnce = new java.util.concurrent.atomic.AtomicBoolean(false);
        final InteractionEngine.Task craftTask = new CraftTask(recipe, plan, use2x2, job);
        final InteractionEngine.Callback craftCallback = (success, reason, moved) ->
                finishCraft(mc, job, doneOnce, success, reason, moved, done);
        final InteractionEngine.Request craftRequest = tablePos == null
                ? new InteractionEngine.Request(null, null, craftTask, craftCallback)
                : new InteractionEngine.Request(tablePos.immutable(), StealthBackend.blockUseOpener(tablePos), craftTask, craftCallback);
        XutLog.debug("craft submit use2x2=" + use2x2 + " table=" + tablePos + " gathers=" + perContainer.size());
        final boolean submitted = InteractionEngine.submit(craftRequest);
        XutLog.debug("craft submitted=" + submitted);
        return submitted;
    }

    public static boolean gatherForPaste(Minecraft mc, Map<String, Integer> needed, Runnable done) {
        if (done == null) return false;
        if (mc == null || mc.player == null || needed == null || needed.isEmpty()) {
            done.run();
            return true;
        }
        if (PointerModel.active() || InteractionEngine.isBusy()) return false;
        final Map<String, Integer> remaining = new LinkedHashMap<>(needed);
        final Map<ContainerRecord, Map<String, Integer>> perContainer = new LinkedHashMap<>();
        for (ContainerRecord rec : ContainerTargets.nearby(mc)) {
            for (ContainerRecord.Slot slot : rec.slots) {
                final int need = remaining.getOrDefault(slot.identityKey, 0);
                if (need <= 0 || slot.count <= 0) continue;
                final int take = Math.min(need, slot.count);
                perContainer.computeIfAbsent(rec, k -> new LinkedHashMap<>()).merge(slot.identityKey, take, Integer::sum);
                remaining.put(slot.identityKey, need - take);
            }
        }
        if (perContainer.isEmpty()) {
            done.run();
            return true;
        }
        final java.util.concurrent.atomic.AtomicInteger pending =
                new java.util.concurrent.atomic.AtomicInteger(perContainer.size());
        final CraftJob job = new CraftJob();
        for (Map.Entry<ContainerRecord, Map<String, Integer>> e : perContainer.entrySet()) {
            final BlockPos pos = new BlockPos(e.getKey().x, e.getKey().y, e.getKey().z).immutable();
            final boolean submitted = InteractionEngine.submit(new InteractionEngine.Request(pos,
                    StealthBackend.blockUseOpener(pos), new GatherTask(e.getKey(), e.getValue(), job),
                    (success, reason, moved) -> {
                        if (pending.decrementAndGet() == 0) done.run();
                    }));
            if (!submitted && pending.decrementAndGet() == 0) done.run();
        }
        return true;
    }

    public static BlockPos findTable(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return null;
        final boolean bypass = UniTermConfig.flag("terminal.bypass_mode");
        final double range = com.xiuming.xuniterm.api.model.ReachPolicy.effectiveRange(
                UniTermConfig.dbl("terminal.interact_range"), bypass);
        final int r = (int) Math.ceil(range);
        final BlockPos origin = mc.player.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int dy = -Math.min(r, 4); dy <= Math.min(r, 4); dy++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    final BlockPos p = origin.offset(dx, dy, dz);
                    if (!mc.level.isLoaded(p)) continue;
                    if (!mc.level.getBlockState(p).is(Blocks.CRAFTING_TABLE)) continue;
                    final double d = Math.sqrt(p.distSqr(mc.player.blockPosition()));
                    if (d > range) continue;
                    if (d < bestD) {
                        bestD = d;
                        best = p.immutable();
                    }
                }
            }
        }
        return best;
    }

    private static void fail(Done done, String reason) {
        XutLog.debug("craft fail: " + reason);
        if (done != null) done.onDone(false, reason, 0);
    }

    private static void finishCraft(Minecraft mc, CraftJob job, java.util.concurrent.atomic.AtomicBoolean doneOnce,
                                    boolean success, String reason, int moved, Done done) {
        if (!doneOnce.compareAndSet(false, true)) return;
        if (!success) {

            for (Map.Entry<BlockPos, Map<String, Integer>> e : job.gathered.entrySet()) {
                if (e.getValue().isEmpty()) continue;
                final BlockPos pos = e.getKey();
                InteractionEngine.submit(new InteractionEngine.Request(pos, StealthBackend.blockUseOpener(pos),
                        new RollbackTask(e.getValue()), (ok, why, n) -> {
                            if (!ok) XutLog.warn("craft rollback incomplete: " + why);
                        }));
            }
        }
        if (done != null) done.onDone(success, reason, moved);
    }

    private static final class RollbackTask implements InteractionEngine.Task {
        private final Map<String, Integer> amounts;

        RollbackTask(Map<String, Integer> amounts) {
            this.amounts = amounts;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final int containerCount = menu.slots.size() >= 36 ? menu.slots.size() - 36 : 0;
            if (containerCount <= 0) {
                s.fail("rollback_menu_too_small");
                return;
            }
            final List<Integer> dests = new ArrayList<>();
            for (int i = 0; i < containerCount; i++) dests.add(i);
            for (Map.Entry<String, Integer> e : amounts.entrySet()) {
                int need = e.getValue();
                for (int inv = 0; inv < 36 && need > 0; inv++) {
                    final int src = s.slotForInv(inv);
                    if (src < 0) continue;
                    final ItemStack stack = menu.slots.get(src).getItem();
                    if (stack.isEmpty() || !e.getKey().equals(StackIds.identityKey(stack))) continue;
                    final int take = Math.min(need, stack.getCount());
                    if (!InventoryOps.moveExactToSlots(mc, menu, src, dests, take)) {
                        s.fail("rollback_space");
                        return;
                    }
                    need -= take;
                }
            }
            ContainerRecorder.recordMenu(mc, menu, s.target(), "xuniterm:craft_rollback");
            s.complete(true, "", 0);
        }
    }

    private static final class CraftJob {
        boolean gatherFailed;
        final Map<BlockPos, Map<String, Integer>> gathered = new LinkedHashMap<>();

        void addGathered(BlockPos pos, String key, int count) {
            if (pos == null || key == null || count <= 0) return;
            gathered.computeIfAbsent(pos.immutable(), k -> new LinkedHashMap<>()).merge(key, count, Integer::sum);
        }
    }

    private static final class GatherTask implements InteractionEngine.Task {
        private final ContainerRecord record;
        private final Map<String, Integer> amounts;
        private final CraftJob job;

        GatherTask(ContainerRecord record, Map<String, Integer> amounts, CraftJob job) {
            this.record = record;
            this.amounts = amounts;
            this.job = job;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final int containerCount = menu.slots.size() >= 36 ? menu.slots.size() - 36 : 0;
            final List<Integer> dests = new ArrayList<>();
            for (int inv = 0; inv < 36; inv++) {
                final int slot = s.slotForInv(inv);
                if (slot >= 0) dests.add(slot);
            }
            if (containerCount <= 0) {
                s.fail("menu_too_small");
                return;
            }
            for (Map.Entry<String, Integer> e : amounts.entrySet()) {
                int need = e.getValue();
                for (int i = 0; i < containerCount && need > 0; i++) {
                    final ItemStack stack = menu.slots.get(i).getItem();
                    if (stack.isEmpty() || !e.getKey().equals(StackIds.identityKey(stack))) continue;
                    final int take = Math.min(need, stack.getCount());
                    if (!InventoryOps.moveExactToSlots(mc, menu, i, dests, take)) {
                        job.gatherFailed = true;
                        s.fail("gather_space");
                        return;
                    }
                    job.addGathered(s.target(), e.getKey(), take);
                    need -= take;
                }
                if (need > 0) {
                    job.gatherFailed = true;
                    s.fail("gather_missing");
                    return;
                }
            }
            ContainerRecorder.recordMenu(mc, menu, s.target(), "xuniterm:craft_gather");
            s.complete(true, "", 0);
        }
    }

    private static final class CraftTask implements InteractionEngine.Task {
        private final CraftRecipe recipe;
        private final CraftPlan plan;
        private final boolean use2x2;
        private final CraftJob job;
        private boolean awaitingResult;
        private int resultWaitTicks;
        private int gridCount;
        private List<Integer> playerDests;

        CraftTask(CraftRecipe recipe, CraftPlan plan, boolean use2x2, CraftJob job) {
            this.recipe = recipe;
            this.plan = plan;
            this.use2x2 = use2x2;
            this.job = job;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (job.gatherFailed) {
                s.fail("gather_failed");
                return;
            }
            if (use2x2 && !(menu instanceof InventoryMenu)) {
                s.fail("not_inventory");
                return;
            }
            if (!use2x2 && !(menu instanceof CraftingMenu)) {
                s.fail("not_crafting_table");
                return;
            }
            final int targetWidth = use2x2 ? 2 : 3;
            if (recipe.gridWidth() > targetWidth || recipe.gridHeight() > targetWidth) {
                s.fail("grid_too_small");
                return;
            }
            playerDests = new ArrayList<>();
            for (int inv = 0; inv < 36; inv++) {
                final int slot = s.slotForInv(inv);
                if (slot >= 0) playerDests.add(slot);
            }
            gridCount = use2x2 ? 4 : 9;

            for (int gridSlot = 1; gridSlot <= gridCount; gridSlot++) {
                final ItemStack old = menu.slots.get(gridSlot).getItem();
                if (old.isEmpty()) continue;
                if (!InventoryOps.moveExactToSlots(mc, menu, gridSlot, playerDests, old.getCount())) {
                    s.fail("grid_clear_failed");
                    return;
                }
            }

            for (CraftInput input : plan.inputs()) {
                final int row = input.gridIndex() / recipe.gridWidth();
                final int col = input.gridIndex() % recipe.gridWidth();
                final int gridSlot = 1 + row * targetWidth + col;
                int need = (int) Math.min(Integer.MAX_VALUE, input.count());
                while (need > 0) {
                    int source = -1;
                    for (int inv = 0; inv < 36; inv++) {
                        final int slot = s.slotForInv(inv);
                        if (slot < 0) continue;
                        final ItemStack st = menu.slots.get(slot).getItem();
                        if (!st.isEmpty() && input.identityKey().equals(StackIds.identityKey(st))) {
                            source = slot;
                            break;
                        }
                    }
                    if (source < 0) {
                        s.fail("missing_in_inventory");
                        return;
                    }
                    final ItemStack st = menu.slots.get(source).getItem();
                    final int cap = InventoryOps.capacity(menu, gridSlot, input.identityKey(), st.getMaxStackSize(), true);
                    if (cap <= 0) {
                        s.fail("grid_full");
                        return;
                    }
                    final int move = Math.min(need, Math.min(st.getCount(), cap));
                    if (!InventoryOps.moveExactToSlots(mc, menu, source, List.of(gridSlot), move)) {
                        s.fail("place_failed");
                        return;
                    }
                    need -= move;
                }
            }
            awaitingResult = true;
            resultWaitTicks = 0;
        }

        @Override
        public void onTick(InteractionEngine.Session s) {
            if (!awaitingResult) return;
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            final ItemStack result = menu.slots.get(0).getItem();
            if (result.isEmpty()) {
                if (++resultWaitTicks > 40) s.fail("no_result");
                return;
            }
            if (!plan.output().identityKey().equals(StackIds.identityKey(result))) {
                s.fail("result_mismatch");
                return;
            }
            awaitingResult = false;
            XutLog.debug("craft result ready after " + resultWaitTicks + " ticks: " + result.getCount());
            finishResult(s, mc, menu, result);
        }

        private void finishResult(InteractionEngine.Session s, Minecraft mc, AbstractContainerMenu menu, ItemStack result) {
            final int outCount = result.getCount();
            final String outKey = StackIds.identityKey(result);

            int stagingSlot = -1;
            for (int inv = 0; inv < 36; inv++) {
                final int slot = s.slotForInv(inv);
                if (slot >= 0 && menu.slots.get(slot).getItem().isEmpty()) { stagingSlot = slot; break; }
            }
            final boolean cursorDelivery = stagingSlot >= 0;
            if (!cursorDelivery && InventoryOps.totalCapacity(menu, playerDests, outKey, result.getMaxStackSize(), true) < outCount) {
                s.fail("no_space_for_product");
                return;
            }
            if (cursorDelivery) {

                InventoryOps.click(mc, menu, 0, 0);
                if (menu.getCarried().isEmpty() || !outKey.equals(StackIds.identityKey(menu.getCarried()))) {
                    s.fail("take_product_failed");
                    return;
                }
                InventoryOps.click(mc, menu, stagingSlot, 0);
                if (!menu.getCarried().isEmpty()) {
                    s.fail("stage_product_failed");
                    return;
                }
                final List<Integer> cleanupDests = new ArrayList<>();
                for (int slot : playerDests) if (slot != stagingSlot) cleanupDests.add(slot);
                for (int gridSlot = 1; gridSlot <= gridCount; gridSlot++) {
                    final ItemStack left = menu.slots.get(gridSlot).getItem();
                    if (left.isEmpty()) continue;
                    if (!InventoryOps.moveExactToSlots(mc, menu, gridSlot, cleanupDests, left.getCount())) {
                        s.fail("leftover_space");
                        return;
                    }
                }

                InventoryOps.click(mc, menu, stagingSlot, 0);
                if (menu.getCarried().isEmpty() || !outKey.equals(StackIds.identityKey(menu.getCarried()))) {
                    s.fail("take_product_failed");
                    return;
                }
                s.returnCursor();
                s.complete(true, "", outCount);
                return;
            }

            for (int gridSlot = 1; gridSlot <= gridCount; gridSlot++) {
                final ItemStack left = menu.slots.get(gridSlot).getItem();
                if (left.isEmpty()) continue;
                if (!InventoryOps.moveExactToSlots(mc, menu, gridSlot, playerDests, left.getCount())) {
                    s.fail("leftover_space");
                    return;
                }
            }
            if (!InventoryOps.moveExactToSlots(mc, menu, 0, playerDests, outCount)) {
                s.fail("take_product_failed");
                return;
            }
            s.complete(true, "", outCount);
        }
    }
}
