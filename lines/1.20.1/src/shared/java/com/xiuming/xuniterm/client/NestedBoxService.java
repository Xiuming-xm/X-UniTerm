package com.xiuming.xuniterm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class NestedBoxService {
    private static volatile int stagedInv = -1;

    private NestedBoxService() {}

    public static int stagedInvIndex() {
        return stagedInv;
    }

    public static boolean take(TerminalEntry.Source src, String identityKey, String itemId, int mode, int exactAmount,
                               boolean toPointer, TerminalActions.Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || src == null || src.record == null || !src.record.nested) {
            fail(done, "no_source");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        if (toPointer && PointerModel.active()) {
            fail(done, "pointer_busy");
            return false;
        }
        final ContainerRecord box = src.record;
        if (box.nestedFromPlayer) {
            final int boxInv = box.nestedBoxInv;
            if (boxInv < 0 || QuickShulkerService.menuSlotForInventory(mc, boxInv) < 0) {
                fail(done, "box_missing");
                return false;
            }
            final ItemStack stack = mc.player.getInventory().getItem(boxInv);
            if (!QuickShulkerService.isOpenableShulker(stack)
                    || (!box.nestedBoxIdentity.isEmpty() && !box.nestedBoxIdentity.equals(StackIds.identityKey(stack)))) {
                fail(done, "box_changed");
                return false;
            }
            if (toPointer && !CarryHandoff.hasEmptyInventorySlot(mc, mc.player.containerMenu)) {
                fail(done, "no_space");
                return false;
            }
            final boolean started = TerminalActions.boxTakeRequest(box, boxInv, src.slot, identityKey, itemId,
                    mode, exactAmount, toPointer, (success, reason, moved) -> {
                        NestedBoxIndex.invalidate();
                        if (done != null) done.onDone(success, reason, moved);
                    });
            if (!started) fail(done, "busy");
            return started;
        }
        return startContainerBoxTake(mc, src, box, identityKey, itemId, mode, exactAmount, toPointer, done);
    }

    public static boolean store(TerminalEntry.Source target, String identityKey, String itemId, int amount,
                                boolean fromCursor, TerminalActions.Done done) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || target == null || target.record == null || !target.record.nested) {
            fail(done, "no_target");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(done, "busy");
            return false;
        }
        final ContainerRecord box = target.record;
        if (box.nestedFromPlayer) {
            final int boxInv = box.nestedBoxInv;
            if (boxInv < 0 || QuickShulkerService.menuSlotForInventory(mc, boxInv) < 0) {
                fail(done, "box_missing");
                return false;
            }
            final ItemStack stack = mc.player.getInventory().getItem(boxInv);
            if (!QuickShulkerService.isOpenableShulker(stack)
                    || (!box.nestedBoxIdentity.isEmpty() && !box.nestedBoxIdentity.equals(StackIds.identityKey(stack)))) {
                fail(done, "box_changed");
                return false;
            }
            if (fromCursor && !CarryHandoff.hasEmptyInventorySlot(mc, mc.player.containerMenu)) {
                fail(done, "no_space");
                return false;
            }
            final boolean started = TerminalActions.boxStoreRequest(box, boxInv, identityKey, itemId, amount,
                    fromCursor, (success, reason, moved) -> {
                        NestedBoxIndex.invalidate();
                        if (done != null) done.onDone(success, reason, moved);
                    });
            if (!started) fail(done, "busy");
            return started;
        }
        return startContainerBoxStore(mc, target, box, identityKey, itemId, amount, fromCursor, done);
    }

    private static boolean startContainerBoxTake(Minecraft mc, TerminalEntry.Source src, ContainerRecord box,
                                                 String identityKey, String itemId, int mode, int exactAmount,
                                                 boolean toPointer, TerminalActions.Done done) {
        final ContainerRecord parent = parentOf(mc, box, done);
        if (parent == null) return false;
        if (!ContainerTargets.reachable(mc, parent)) {
            fail(done, "unreachable");
            return false;
        }
        final AbstractContainerMenu menu = mc.player.containerMenu;
        final boolean held = PointerModel.active();
        final int park = held ? CarryHandoff.firstEmptyInventorySlot(mc, menu) : -1;
        if (held && park < 0) {
            fail(done, "no_space");
            return false;
        }
        final int temp = findEmptyInvSlot(mc, menu, park);
        if (temp < 0) {
            fail(done, "no_space");
            return false;
        }
        if (toPointer) {
            if (findEmptyInvSlot(mc, menu, park, temp) < 0) {
                fail(done, "no_space");
                return false;
            }
        } else {
            final ContainerRecord.Slot inner = innerSlot(box, src.slot, identityKey);
            if (inner != null) {
                final int want = mode == TerminalActions.WHOLE ? inner.count
                        : (mode == TerminalActions.HALF ? (inner.count + 1) / 2 : exactAmount);
                if (ContainerTargets.inventoryCapacity(mc, identityKey, inner.maxStack, true, temp) < want) {
                    fail(done, "no_space");
                    return false;
                }
            }
        }
        final Flow flow = new Flow(true, box, parent, box.nestedParentSlot, box.nestedBoxIdentity,
                identityKey, itemId, src.slot, mode, exactAmount, 0, toPointer, temp, done);
        return submitStage(flow);
    }

    private static boolean startContainerBoxStore(Minecraft mc, TerminalEntry.Source target, ContainerRecord box,
                                                  String identityKey, String itemId, int amount, boolean fromCursor,
                                                  TerminalActions.Done done) {
        final ContainerRecord parent = parentOf(mc, box, done);
        if (parent == null) return false;
        if (!ContainerTargets.reachable(mc, parent)) {
            fail(done, "unreachable");
            return false;
        }
        final AbstractContainerMenu menu = mc.player.containerMenu;
        final int park = fromCursor ? CarryHandoff.firstEmptyInventorySlot(mc, menu) : -1;
        if (fromCursor && park < 0) {
            fail(done, "no_space");
            return false;
        }
        final int temp = findEmptyInvSlot(mc, menu, park);
        if (temp < 0) {
            fail(done, "no_space");
            return false;
        }
        final Flow flow = new Flow(false, box, parent, box.nestedParentSlot, box.nestedBoxIdentity,
                identityKey, itemId, target.slot, TerminalActions.WHOLE, 0, amount, false, temp, done);
        return submitStage(flow);
    }

    private static ContainerRecord parentOf(Minecraft mc, ContainerRecord box, TerminalActions.Done done) {
        final ContainerRecord parent = ContainerDatabase.findAny(box.x, box.y, box.z);
        if (parent == null || parent.stale) {
            fail(done, "no_source");
            return null;
        }
        ContainerRecord.Slot outer = null;
        for (ContainerRecord.Slot s : parent.slots) {
            if (s.index == box.nestedParentSlot) {
                outer = s;
                break;
            }
        }
        if (outer == null || outer.count != 1 || outer.nested.isEmpty()) {
            fail(done, "box_changed");
            return null;
        }
        if (!box.nestedBoxIdentity.isEmpty() && !box.nestedBoxIdentity.equals(outer.identityKey)) {
            fail(done, "box_changed");
            return null;
        }
        return parent;
    }

    private static boolean submitStage(Flow flow) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            fail(flow.done, "no_player");
            return false;
        }
        if (InteractionEngine.isBusy()) {
            fail(flow.done, "busy");
            return false;
        }
        final BlockPos pos = new BlockPos(flow.parent.x, flow.parent.y, flow.parent.z);
        final StageTask task = new StageTask(flow.parentSlot, flow.boxIdentity, flow.tempInv);
        final boolean submitted = InteractionEngine.submit(new InteractionEngine.Request(pos,
                StealthBackend.blockUseOpener(pos), task, (success, reason, moved) -> {
                    if (!success) {
                        NestedBoxIndex.invalidate();
                        if (flow.done != null) flow.done.onDone(false, reason, 0);
                        return;
                    }
                    stagedInv = flow.tempInv;
                    startBox(flow);
                }, false, null, false));
        if (!submitted) {
            NestedBoxIndex.invalidate();
            fail(flow.done, "busy");
        }
        return submitted;
    }

    private static void startBox(Flow flow) {
        final InteractionEngine.Callback boxCallback = (success, reason, moved) -> {
            flow.boxSuccess = success;
            flow.boxReason = reason == null ? "" : reason;
            flow.moved = moved;
            submitReturn(flow);
        };
        final boolean started = flow.take
                ? TerminalActions.boxTakeRequest(flow.box, flow.tempInv, flow.innerSlot, flow.identityKey,
                        flow.itemId, flow.mode, flow.exactAmount, flow.toPointer, boxCallback)
                : TerminalActions.boxStoreRequest(flow.box, flow.tempInv, flow.identityKey, flow.itemId,
                        flow.amount, true, boxCallback);
        if (!started) {
            flow.boxSuccess = false;
            flow.boxReason = "busy";
            flow.moved = 0;
            submitReturn(flow);
        }
    }

    private static void submitReturn(Flow flow) {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            stagedInv = -1;
            NestedBoxIndex.invalidate();
            if (flow.done != null) flow.done.onDone(false, "box_not_returned", flow.moved);
            return;
        }
        if (InteractionEngine.isBusy()) {
            stagedInv = -1;
            NestedBoxIndex.invalidate();
            if (flow.done != null) flow.done.onDone(false, "box_not_returned", flow.moved);
            return;
        }
        final BlockPos pos = new BlockPos(flow.parent.x, flow.parent.y, flow.parent.z);
        final ReturnTask task = new ReturnTask(flow.parentSlot, flow.tempInv);
        final boolean submitted = InteractionEngine.submit(new InteractionEngine.Request(pos,
                StealthBackend.blockUseOpener(pos), task, (success, reason, moved) -> {
                    stagedInv = -1;
                    NestedBoxIndex.invalidate();
                    if (flow.done == null) return;
                    if (flow.boxSuccess && success) {
                        flow.done.onDone(true, "", flow.moved);
                    } else if (!flow.boxSuccess) {
                        flow.done.onDone(false, flow.boxReason, flow.moved);
                    } else {
                        flow.done.onDone(false, "box_not_returned", flow.moved);
                    }
                }, false, null, false));
        if (!submitted) {
            stagedInv = -1;
            NestedBoxIndex.invalidate();
            if (flow.done != null) flow.done.onDone(false, "box_not_returned", flow.moved);
        }
    }

    private static ContainerRecord.Slot innerSlot(ContainerRecord box, int preferred, String identityKey) {
        for (ContainerRecord.Slot s : box.slots) {
            if (s.index == preferred && s.identityKey.equals(identityKey)) return s;
        }
        for (ContainerRecord.Slot s : box.slots) {
            if (s.identityKey.equals(identityKey)) return s;
        }
        return null;
    }

    private static int findEmptyInvSlot(Minecraft mc, AbstractContainerMenu menu, int... exclude) {
        for (int inv : new int[]{9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26,
                27, 28, 29, 30, 31, 32, 33, 34, 35, 0, 1, 2, 3, 4, 5, 6, 7, 8}) {
            boolean skip = false;
            for (int e : exclude) {
                if (e == inv) {
                    skip = true;
                    break;
                }
            }
            if (skip) continue;
            final int slot = MenuSlots.menuSlotForInv(menu, inv);
            if (slot < 0) continue;
            if (menu.slots.get(slot).getItem().isEmpty()) return inv;
        }
        return -1;
    }

    private static void fail(TerminalActions.Done done, String reason) {
        if (done != null) done.onDone(false, reason, 0);
    }

    private static final class Flow {
        final boolean take;
        final ContainerRecord box;
        final ContainerRecord parent;
        final int parentSlot;
        final String boxIdentity;
        final String identityKey;
        final String itemId;
        final int innerSlot;
        final int mode;
        final int exactAmount;
        final int amount;
        final boolean toPointer;
        final int tempInv;
        final TerminalActions.Done done;
        boolean boxSuccess;
        String boxReason = "";
        int moved;

        Flow(boolean take, ContainerRecord box, ContainerRecord parent, int parentSlot, String boxIdentity,
             String identityKey, String itemId, int innerSlot, int mode, int exactAmount, int amount,
             boolean toPointer, int tempInv, TerminalActions.Done done) {
            this.take = take;
            this.box = box;
            this.parent = parent;
            this.parentSlot = parentSlot;
            this.boxIdentity = boxIdentity == null ? "" : boxIdentity;
            this.identityKey = identityKey == null ? "" : identityKey;
            this.itemId = itemId == null ? "" : itemId;
            this.innerSlot = innerSlot;
            this.mode = mode;
            this.exactAmount = exactAmount;
            this.amount = amount;
            this.toPointer = toPointer;
            this.tempInv = tempInv;
            this.done = done;
        }
    }

    private static int storageSlot(Minecraft mc, AbstractContainerMenu menu, int containerSlot) {
        for (int i : MenuSlots.storageSlots(mc, menu)) {
            final Slot slot = menu.slots.get(i);
            if (slot.getContainerSlot() == containerSlot) return i;
        }
        return -1;
    }

    private static final class StageTask implements InteractionEngine.Task {
        private final int parentSlot;
        private final String expectedIdentity;
        private final int tempInv;

        StageTask(int parentSlot, String expectedIdentity, int tempInv) {
            this.parentSlot = parentSlot;
            this.expectedIdentity = expectedIdentity == null ? "" : expectedIdentity;
            this.tempInv = tempInv;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (!menu.getCarried().isEmpty()) {
                s.fail("cursor_busy");
                return;
            }
            final int source = storageSlot(mc, menu, parentSlot);
            if (source < 0) {
                s.fail("box_missing");
                return;
            }
            final ItemStack box = menu.slots.get(source).getItem();
            if (!QuickShulkerService.isOpenableShulker(box)
                    || (!expectedIdentity.isEmpty() && !expectedIdentity.equals(StackIds.identityKey(box)))) {
                s.fail("box_changed");
                return;
            }
            final int tempSlot = s.slotForInv(tempInv);
            if (tempSlot < 0 || !menu.slots.get(tempSlot).getItem().isEmpty()) {
                s.fail("no_space");
                return;
            }
            s.clickSlot(source, 0);
            if (menu.getCarried().isEmpty() || menu.getCarried().getCount() != 1
                    || !expectedIdentity.equals(StackIds.identityKey(menu.getCarried()))) {
                if (!menu.getCarried().isEmpty()) s.clickSlot(source, 0);
                s.fail("box_changed");
                return;
            }
            s.clickSlot(tempSlot, 0);
            if (!menu.getCarried().isEmpty()) {

                s.clickSlot(source, 0);
                s.fail("move_failed");
                return;
            }
            final ItemStack moved = menu.slots.get(tempSlot).getItem();
            if (moved.isEmpty() || moved.getCount() != 1 || !QuickShulkerService.isShulkerStack(moved)) {
                s.fail("move_failed");
                return;
            }
            ContainerRecorder.recordSessionMenu(mc, menu, s.target());
            s.complete(true, "", 1);
        }
    }

    private static final class ReturnTask implements InteractionEngine.Task {
        private final int parentSlot;
        private final int tempInv;

        ReturnTask(int parentSlot, int tempInv) {
            this.parentSlot = parentSlot;
            this.tempInv = tempInv;
        }

        @Override
        public void onReady(InteractionEngine.Session s) {
            final Minecraft mc = s.mc();
            final AbstractContainerMenu menu = s.menu();
            if (!menu.getCarried().isEmpty()) {
                s.fail("cursor_busy");
                return;
            }
            final int tempSlot = s.slotForInv(tempInv);
            if (tempSlot < 0) {
                s.fail("no_space");
                return;
            }
            final ItemStack box = menu.slots.get(tempSlot).getItem();
            if (box.isEmpty() || box.getCount() != 1 || !QuickShulkerService.isShulkerStack(box)) {
                s.fail("box_missing");
                return;
            }
            final int target = storageSlot(mc, menu, parentSlot);
            if (target < 0) {
                s.fail("slot_missing");
                return;
            }
            if (!menu.slots.get(target).getItem().isEmpty()) {
                s.fail("slot_occupied");
                return;
            }
            s.clickSlot(tempSlot, 0);
            if (menu.getCarried().isEmpty() || !QuickShulkerService.isShulkerStack(menu.getCarried())) {
                if (!menu.getCarried().isEmpty()) s.clickSlot(tempSlot, 0);
                s.fail("box_missing");
                return;
            }
            s.clickSlot(target, 0);
            if (!menu.getCarried().isEmpty()) {
                s.clickSlot(tempSlot, 0);
                s.fail("move_failed");
                return;
            }
            final ItemStack returned = menu.slots.get(target).getItem();
            if (returned.isEmpty() || !QuickShulkerService.isShulkerStack(returned)) {
                s.fail("move_failed");
                return;
            }
            ContainerRecorder.recordSessionMenu(mc, menu, s.target());
            s.complete(true, "", 0);
        }
    }
}
