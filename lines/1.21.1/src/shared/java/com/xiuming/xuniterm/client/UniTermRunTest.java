package com.xiuming.xuniterm.client;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class UniTermRunTest {
    private static final boolean ARMED = Boolean.getBoolean("xuniterm.runtest");
    private static final String TAG = "[XUT-RUNTEST] ";

    private static int ticks;
    private static int stage;
    private static int wait;
    private static int idleWait;
    private static boolean done;
    private static int ok;
    private static int fail;
    private static int maxBurst;
    private static boolean worldOpenRequested;
    private static int worldOpenWait;
    private static boolean setupRequested;
    private static volatile boolean setupDone;
    private static volatile String setupError;
    private static boolean rescanned;

    private static volatile BlockPos chestPos;
    private static volatile BlockPos tablePos;
    private static BlockState oldChestState;
    private static BlockState oldTableState;
    private static final ItemStack[] invSnapshot = new ItemStack[36];
    private static ItemStack offhandSnapshot = ItemStack.EMPTY;
    private static final List<ItemStack> armorSnapshot = new ArrayList<>();
    private static final Map<BlockPos, ItemStack[]> savedOthers = new HashMap<>();
    private static final Map<BlockPos, BlockState> savedOtherBlocks = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<BlockPos, BlockState> savedTables = new java.util.concurrent.ConcurrentHashMap<>();
    private static int directBaseline;
    private static int extremeSessionBefore;
    private static String shiftOrderBefore;
    private static boolean equipArmed;
    private static boolean equipBlink;
    private static String damagedKey;
    private static int scatterSessions;
    private static int scatterBaseline;

    private UniTermRunTest() {}

    public static void tick(Minecraft mc) {
        if (!ARMED || mc == null) return;
        if (done) return;
        if (mc.player == null || mc.level == null) {

            if (!worldOpenRequested && ++ticks >= 400) {
                worldOpenRequested = true;
                System.out.println(TAG + "opening test world (测试存档)");
                try {
                    mc.createWorldOpenFlows().openWorld("测试存档", () -> {});
                } catch (Throwable t) {
                    check(false, "open_world " + t);
                    finish(mc);
                }
            } else if (worldOpenRequested && ++worldOpenWait >= 600) {
                check(false, "world_load_timeout");
                finish(mc);
            }
            return;
        }
        worldOpenRequested = true;
        if (++ticks < 60) return;
        if (wait > 0) {
            wait--;
            maxBurst = Math.max(maxBurst, InventoryOps.lastBurstCount());
            return;
        }

        if (equipArmed && (equipCount(mc, 39, Items.IRON_HELMET) != 1
                || equipCount(mc, 40, Items.SHIELD) != 1)) {
            equipBlink = true;
        }
        if (equipArmed && mc.screen instanceof UniTermScreen us
                && (!us.testArmorIconVisible(0) || !us.testOffhandIconVisible())) {
            equipBlink = true;
        }
        if (InteractionEngine.isBusy() && idleWait++ < 300) {
            maxBurst = Math.max(maxBurst, InventoryOps.lastBurstCount());
            return;
        }
        idleWait = 0;
        try {
            step(mc);
        } catch (Throwable t) {
            check(false, "exception@" + stage + " " + t);
            t.printStackTrace(System.out);
            finish(mc);
        }
    }

    private static void step(Minecraft mc) {
        switch (stage) {
            case 0 -> {
                final MinecraftServer server = mc.getSingleplayerServer();
                if (server == null) {
                    System.out.println(TAG + "not singleplayer, skip");
                    finish(mc);
                    return;
                }
                if (!setupRequested) {
                    setupRequested = true;
                    server.execute(() -> {
                        try {
                            final ServerLevel level = server.getLevel(mc.level.dimension());
                            final ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                            if (level == null || sp == null) { setupError = "setup.no_level_or_player"; return; }
                            chestPos = sp.blockPosition().offset(1, 0, 0);
                            tablePos = sp.blockPosition().offset(2, 0, 0);
                            level.getChunkAt(chestPos);
                            level.getChunkAt(tablePos);
                            oldChestState = level.getBlockState(chestPos);
                            oldTableState = level.getBlockState(tablePos);
                            clearOtherContainers(level, chestPos);
                            snapshot(sp.getInventory());
                            level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
                            final BlockEntity be = level.getBlockEntity(chestPos);
                            System.out.println(TAG + "setup diag player=" + sp.blockPosition()
                                    + " chest=" + chestPos + " loaded=" + level.isLoaded(chestPos)
                                    + " state=" + level.getBlockState(chestPos) + " be=" + be);
                            if (!(be instanceof ChestBlockEntity chest)) { setupError = "setup.chest_block"; return; }
                            for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, ItemStack.EMPTY);
                            chest.setItem(0, new ItemStack(Items.OAK_PLANKS, 32));
                            chest.setItem(1, new ItemStack(Items.COBBLESTONE, 16));
                            System.out.println(TAG + "setup server chest[0]=" + chest.getItem(0)
                                    + " [1]=" + chest.getItem(1));
                            level.setBlockAndUpdate(tablePos, Blocks.CRAFTING_TABLE.defaultBlockState());
                            clearInventory(sp.getInventory());
                            sp.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 64));
                            sp.getInventory().setItem(10, new ItemStack(Items.SPRUCE_PLANKS, 20));
                            System.out.println(TAG + "setup chest=" + chestPos + " table=" + tablePos);
                            setupDone = true;
                        } catch (Throwable t) {
                            setupError = "setup.exception " + t;
                            t.printStackTrace(System.out);
                        }
                    });
                    wait = 20;
                    return;
                }
                if (setupError != null) { check(false, setupError); finish(mc); return; }
                if (!setupDone) { wait = 10; return; }
                if (!rescanned) {
                    rescanned = true;
                    ContainerDatabase.clearAll();
                    final int submitted = ContainerRescanService.startNearby(mc);
                    System.out.println(TAG + "auto-scan submitted=" + submitted);
                    wait = 140;
                    return;
                }
                stage = 1;
                wait = 40;
            }
            case 1 -> {
                UniTermScreen.open(mc);
                check(mc.screen instanceof UniTermScreen, "open.terminal");
                stage = 2;
                wait = 80;
            }
            case 2 -> {
                final ContainerRecord rec = ContainerDatabase.findAny(chestPos.getX(), chestPos.getY(), chestPos.getZ());
                if (rec != null) {
                    final StringBuilder sb = new StringBuilder();
                    for (ContainerRecord.Slot s : rec.slots) {
                        if (s.count > 0) sb.append('[').append(s.index).append(':').append(s.itemId).append('x').append(s.count).append(']');
                    }
                    System.out.println(TAG + "scan diag key=" + rec.key() + " slots=" + rec.slots
                            + " containerSlots=" + rec.containerSlots + " items=" + sb);
                }
                check(rec != null, "scan.chest_record");
                if (rec != null) {
                    check(itemCount(rec, "minecraft:oak_planks") == 32, "scan.planks_32");
                    check(itemCount(rec, "minecraft:cobblestone") == 16, "scan.cobble_16");
                }
                check(CraftGridModel.size() == 3, "craft.size_3_near_table");
                final UniTermScreen ls = screen(mc);
                if (ls != null) {
                    check(ls.testCraftGridY() < ls.testInvY(), "layout.craft_above_inv");
                    check(ls.testCraftGridX() > ls.testSideColX(), "layout.craft_right_of_side");
                    check(ls.testArmorTopContainerSlot() == 39, "layout.armor_order_helmet_top");
                    check(ls.testAvatarWidth() == 36, "layout.avatar_compact");
                    check(ls.testArmorX() == ls.testInvX(), "layout.armor_align_inv");
                    check(ls.testCraftOutputRight() == ls.testInvRight(), "layout.product_align_inv");
                    check(ls.testInvX() == (ls.testPanelLeft() + 6 + (ls.testPanelWidth() - 12 - 9 * 18) / 2),
                            "layout.inventory_centered");
                    check(ls.testFilterBtnY() == ls.testDollY(), "layout.filter_align_helmet");
                    check(ls.testOffhandBtnY() == ls.testDollY() + 3 * 18, "layout.offhand_align_boots");
                    check(ls.testSettingsBtnY() == ls.testDollY() + (4 * 18 - 18) / 2, "layout.settings_centered");
                    check(ls.testDepositBtnBottom() == ls.testOffhandBtnY() + 18, "layout.deposit_align_offhand");
                    check(ls.testClearBtnX() < ls.testDepositBtnX() && ls.testClearBtnX() >= ls.testSideColX() + 18,
                            "layout.clear_left_of_deposit");
                    final int savedCols = ls.testCols();
                    ls.testSetCols(9);
                    check(ls.testArmorX() == ls.testInvX() && ls.testAvatarX() > ls.testArmorX()
                            && ls.testCraftGridX() > ls.testSideColX()
                            && ls.testCraftOutputRight() <= ls.testPanelRight(),
                            "layout.narrow_no_overlap");
                    ls.testSetCols(savedCols);
                    System.out.println(TAG + "layout diag cols=" + savedCols + " gridX=" + ls.testGridX()
                            + " invX=" + ls.testInvX() + " avatarW=" + ls.testAvatarWidth()
                            + " craftY=" + ls.testCraftGridY() + " invY=" + ls.testInvY());
                }
                stage = 3;
                wait = 1;
            }
            case 3 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                final int idx = s.testEntryIndexByItem("minecraft:oak_planks");
                check(idx >= 0, "entry.planks_visible");
                if (idx >= 0) {
                    final double[] e = s.testEntryCenter(idx);
                    click(s, e, 0);
                }
                stage = 4;
                wait = 40;
            }
            case 4 -> {
                final UniTermScreen s = screen(mc);
                dumpState(mc, "stage4");
                check(carriedCount(mc, Items.OAK_PLANKS) == 32, "take_whole.cursor_32");
                if (s != null) click(s, s.testInvCenter(11), 0);
                stage = 5;
                wait = 10;
            }
            case 5 -> {
                final UniTermScreen s = screen(mc);
                dumpState(mc, "stage5");
                check(invCount(mc, 11, Items.OAK_PLANKS) == 32, "take_whole.inv_32");
                check(MenuSlots.carried(mc).isEmpty(), "take_whole.cursor_empty");
                if (s == null) { wait = 10; return; }
                final int idx = s.testEntryIndexByItem("minecraft:cobblestone");
                check(idx >= 0, "entry.cobble_visible");
                if (idx >= 0) click(s, s.testEntryCenter(idx), 1);
                stage = 6;
                wait = 40;
            }
            case 6 -> {
                final UniTermScreen s = screen(mc);
                check(carriedCount(mc, Items.COBBLESTONE) == 8, "take_half.cursor_8");
                if (s != null) click(s, s.testInvCenter(12), 0);
                stage = 7;
                wait = 10;
            }
            case 7 -> {
                final UniTermScreen s = screen(mc);
                dumpState(mc, "stage7");
                check(invCount(mc, 12, Items.COBBLESTONE) == 8, "take_half.inv_8");
                if (s == null) { wait = 10; return; }
                UniTermScreen.setTestShift(true);
                click(s, s.testInvCenter(9), 0);
                UniTermScreen.setTestShift(false);
                stage = 8;
                wait = 50;
            }
            case 8 -> {
                dumpState(mc, "stage8");
                check(invCount(mc, 9, Items.IRON_INGOT) == 0, "shift_click.inv_empty");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:iron_ingot") == 64, "shift_click.chest_iron_64");
                stage = 9;
                wait = 1;
            }
            case 9 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                UniTermScreen.setTestShift(true);
                press(s, s.testInvCenter(10), 0);
                drag(s, s.testInvCenter(11), 0);
                drag(s, s.testInvCenter(12), 0);
                release(s, s.testInvCenter(12), 0);
                UniTermScreen.setTestShift(false);
                stage = 10;
                wait = 70;
            }
            case 10 -> {
                dumpState(mc, "stage10");
                check(invCount(mc, 10, Items.SPRUCE_PLANKS) == 0, "shift_drag.inv10_empty");
                check(invCount(mc, 11, Items.OAK_PLANKS) == 0, "shift_drag.inv11_empty");
                check(invCount(mc, 12, Items.COBBLESTONE) == 0, "shift_drag.inv12_empty");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:oak_planks") == 32, "shift_drag.chest_planks_32");
                check(rec != null && itemCount(rec, "minecraft:spruce_planks") == 20, "shift_drag.chest_spruce_20");
                check(rec != null && itemCount(rec, "minecraft:cobblestone") == 16, "shift_drag.chest_cobble_16");
                check(maxBurst >= 2, "burst.multi_click_per_tick");
                System.out.println(TAG + "maxBurstClicksInOneTick=" + maxBurst);
                setServerInv(mc, 10, new ItemStack(Items.COBBLESTONE, 32));
                stage = 11;
                wait = 10;
            }
            case 11 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                press(s, s.testInvCenter(10), 0);
                drag(s, s.testInvCenter(11), 0);
                release(s, s.testInvCenter(11), 0);
                stage = 12;
                wait = 10;
            }
            case 12 -> {
                check(invCount(mc, 10, Items.COBBLESTONE) == 16, "split_drag.src_16");
                check(invCount(mc, 11, Items.COBBLESTONE) == 16, "split_drag.dst_16");
                setServerInv(mc, 10, new ItemStack(Items.OAK_PLANKS, 2));
                setServerInv(mc, 11, ItemStack.EMPTY);
                stage = 13;
                wait = 10;
            }
            case 13 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                press(s, s.testInvCenter(10), 1);
                drag(s, s.testCraftCenter(0, 0), 1);
                release(s, s.testCraftCenter(0, 0), 1);
                stage = 14;
                wait = 40;
            }
            case 14 -> {
                final CraftGridModel.Cell c0 = CraftGridModel.resolve(mc, 0, 0);
                check(c0 != null && c0.count() == 1 && "minecraft:oak_planks".equals(c0.itemId()), "craft_bind.cell_0_0");
                check(c0 != null && c0.playerCraft() && CraftGridModel.boundChestCellCount() == 0,
                        "craft_bind.player_craft_slot_1");
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                press(s, s.testInvCenter(10), 1);
                drag(s, s.testCraftCenter(1, 0), 1);
                release(s, s.testCraftCenter(1, 0), 1);
                stage = 15;
                wait = 40;
            }
            case 15 -> {
                final CraftGridModel.Cell c1 = CraftGridModel.resolve(mc, 1, 0);
                check(c1 != null && c1.count() == 1 && "minecraft:oak_planks".equals(c1.itemId()), "craft_bind.cell_1_0");
                check(c1 != null && c1.playerCraft() && CraftGridModel.boundChestCellCount() == 0,
                        "craft_bind.player_craft_slot_3");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:oak_planks") == 32, "craft_bind.chest_planks_32");

                long visiblePlanks = 0;
                for (TerminalEntry e : TerminalIndex.build(mc, "")) {
                    if ("minecraft:oak_planks".equals(e.itemId)) visiblePlanks += e.reachableCount;
                }
                check(visiblePlanks == 32, "craft_bind.no_duplicate_in_index");
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                click(s, s.testProductCenter(), 0);
                stage = 16;
                wait = 60;
            }
            case 16 -> {
                dumpState(mc, "stage16");
                check(totalInvCount(mc, Items.STICK) == 4, "craft_product.sticks_4");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:oak_planks") == 32, "craft_product.chest_planks_32");
                check(CraftGridModel.cells(mc).isEmpty(), "craft_product.cells_consumed");
                final UniTermScreen s = screen(mc);
                if (s != null) {
                    s.onClose();
                }
                stage = 17;
                wait = 20;
            }
            case 17 -> {
                dumpState(mc, "stage17");
                check(!CraftGridModel.hasAny(mc), "close.no_binding_left");
                check(CraftGridModel.binding(0, 0) == null && CraftGridModel.binding(1, 0) == null,
                        "close.bindings_cleared");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:oak_planks") == 32, "close.no_return_duplicate");
                check(totalInvCount(mc, Items.STICK) == 4, "close.sticks_kept");

                final int totalIron = totalInvCount(mc, Items.IRON_INGOT)
                        + (rec == null ? 0 : itemCount(rec, "minecraft:iron_ingot"));
                final int totalCobble = totalInvCount(mc, Items.COBBLESTONE)
                        + (rec == null ? 0 : itemCount(rec, "minecraft:cobblestone"));
                check(totalIron == 64, "close.iron_conserved");
                check(totalCobble == 16, "close.cobble_conserved");
                stage = 18;
                wait = 10;
            }
            case 18 -> {
                equipArmed = true;
                setServerEquipment(mc, new ItemStack(Items.IRON_HELMET), new ItemStack(Items.SHIELD));
                setServerInv(mc, 9, new ItemStack(Items.COBBLESTONE, 9));
                UniTermScreen.open(mc);
                stage = 19;
                wait = 30;
            }
            case 19 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                check(equipCount(mc, 39, Items.IRON_HELMET) == 1, "equipment.helmet_kept");
                check(equipCount(mc, 40, Items.SHIELD) == 1, "equipment.offhand_kept");
                click(s, s.testInvCenter(9), 0);
                press(s, s.testInvCenter(10), 0);
                drag(s, s.testInvCenter(11), 0);
                release(s, s.testInvCenter(11), 0);
                stage = 20;
                wait = 20;
            }
            case 20 -> {
                check(invCount(mc, 10, Items.COBBLESTONE) == 4, "pointer_drag.slot10_4");
                check(invCount(mc, 11, Items.COBBLESTONE) == 4, "pointer_drag.slot11_4");
                check(carriedCount(mc, Items.COBBLESTONE) == 1, "pointer_drag.cursor_remainder_1");
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                final int emptyIdx = TerminalIndex.build(mc, "").size();
                final double[] cellPos = s.testGridSlotCenter(emptyIdx);
                check(cellPos != null, "empty_cell.clickable");
                if (cellPos != null) click(s, cellPos, 0);
                stage = 21;
                wait = 40;
            }
            case 21 -> {
                check(MenuSlots.carried(mc).isEmpty(), "empty_cell.store_cursor_empty");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:cobblestone") == 17, "empty_cell.chest_cobble_17");
                setServerInv(mc, 9, new ItemStack(Items.OAK_PLANKS, 2));
                stage = 22;
                wait = 15;
            }
            case 22 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                press(s, s.testInvCenter(9), 1);
                drag(s, s.testCraftCenter(0, 0), 1);
                release(s, s.testCraftCenter(0, 0), 1);
                stage = 23;
                wait = 40;
            }
            case 23 -> {
                check(CraftGridModel.resolve(mc, 0, 0) != null, "craft_take.bound");
                check(invCount(mc, 9, Items.OAK_PLANKS) == 1, "craft_take.src_left_1");
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                click(s, s.testCraftCenter(0, 0), 0);
                stage = 24;
                wait = 40;
            }
            case 24 -> {
                check(carriedCount(mc, Items.OAK_PLANKS) == 1, "craft_take.cursor_1");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:oak_planks") == 32, "craft_take.chest_32");
                final UniTermScreen s = screen(mc);
                if (s != null) click(s, s.testInvCenter(9), 0);
                setServerTable(mc, false);
                setServerInv(mc, 9, new ItemStack(Items.OAK_PLANKS, 2));
                stage = 25;
                wait = 45;
            }
            case 25 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                System.out.println(TAG + "craft2x2 diag clientTable=" + mc.level.getBlockState(tablePos)
                        + " found=" + CraftingService.findTable(mc)
                        + " modelSize=" + CraftGridModel.size() + " uiSize=" + s.testCraftSize());
                check(CraftGridModel.size() == 2, "craft2x2.size_2");
                check(s.testCraftSize() == 2, "craft2x2.ui_size_2");
                press(s, s.testInvCenter(9), 1);
                drag(s, s.testCraftCenter(0, 0), 1);
                release(s, s.testCraftCenter(0, 0), 1);
                stage = 26;
                wait = 40;
            }
            case 26 -> {
                check(CraftGridModel.resolve(mc, 0, 0) != null, "craft2x2.placed");
                final UniTermScreen s = screen(mc);
                if (s != null) click(s, s.testCraftCenter(0, 0), 0);
                stage = 27;
                wait = 40;
            }
            case 27 -> {
                check(carriedCount(mc, Items.OAK_PLANKS) == 1, "craft2x2.taken_cursor_1");
                final UniTermScreen s = screen(mc);
                if (s != null) click(s, s.testInvCenter(9), 0);
                setServerTable(mc, true);
                setServerInv(mc, 9, ItemStack.EMPTY);
                stage = 28;
                wait = 30;
            }
            case 28 -> {
                setServerInv(mc, 9, ItemStack.EMPTY);
                stage = 29;
                wait = 25;
            }
            case 29 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                final int idx = s.testEntryIndexByItem("minecraft:oak_planks");
                check(idx >= 0, "direct.entry_visible");
                directBaseline = CraftGridActions.playerCraftOpCount();
                if (idx >= 0) {
                    press(s, s.testEntryCenter(idx), 0);
                    drag(s, s.testCraftCenter(0, 0), 0);
                    release(s, s.testCraftCenter(0, 0), 0);
                }
                stage = 30;
                wait = 50;
            }
            case 30 -> {

                check(CraftGridActions.playerCraftOpCount() > directBaseline, "direct.player_craft_target");
                final CraftGridModel.Cell directCell = CraftGridModel.resolve(mc, 0, 0);
                check(directCell != null && directCell.playerCraft(), "direct.cell_filled_player_craft");
                check(CraftGridModel.boundChestCellCount() == 0, "direct.no_chest_slot_bound");
                dumpState(mc, "stage30");
                check(totalInvCount(mc, Items.OAK_PLANKS) == 0, "direct.backpack_clean");
                check(equipCount(mc, 39, Items.IRON_HELMET) == 1 && equipCount(mc, 40, Items.SHIELD) == 1,
                        "equipment.stable");

                CraftGridActions.testClearPlayerCraft(mc, null);
                CraftGridActions.unbindAll(mc);
                stage = 54;
                wait = 35;
            }
            case 31 -> {
                final ContainerRecord rec = chestRecord();
                if (rec != null) ContainerRescanService.rescanAll(List.of(rec));
                stage = 32;
                wait = 70;
            }
            case 32 -> {
                final ContainerRecord rec = chestRecord();
                check(rec != null, "icon.chest_record");
                int recDamage = -1;
                if (rec != null) {
                    for (ContainerRecord.Slot sl : rec.slots) {
                        if (damagedKey.equals(sl.identityKey) && sl.icon != null) {
                            final Integer d = sl.icon.get(net.minecraft.core.component.DataComponents.DAMAGE);
                            if (d != null) recDamage = d;
                        }
                    }
                }
                check(recDamage == 25, "icon.slot_full_damage");
                TerminalEntry damagedEntry = null;
                for (TerminalEntry e : TerminalIndex.build(mc, "")) {
                    if (damagedKey.equals(e.identityKey)) damagedEntry = e;
                }
                final Integer entryDamage = damagedEntry == null || damagedEntry.icon == null ? null
                        : damagedEntry.icon.get(net.minecraft.core.component.DataComponents.DAMAGE);
                check(entryDamage != null && entryDamage == 25, "icon.entry_full_damage");
                final ItemStack craftIcon = CraftGridModel.iconForIdentity(mc, damagedKey);
                final Integer craftDamage = craftIcon.get(net.minecraft.core.component.DataComponents.DAMAGE);
                check(craftDamage != null && craftDamage == 25, "icon.craft_full_damage");
                final UniTermScreen s = screen(mc);
                if (s != null) {
                    check(s.testCraftOutputRight() == s.testInvRight(), "layout.product_align_inv");
                    final String tip = s.testUnreachableTooltip();
                    check(tip.contains("取不到: 65") && tip.contains("最近拿不到的容器")
                                    && tip.contains("左键点击: 高亮该容器位置"),
                            "tooltip.unreachable_format");
                    final int idx = s.testEntryIndexByItem("minecraft:spruce_planks");
                    check(idx >= 0, "scatter.entry_visible");
                    scatterBaseline = InteractionEngine.sessionCount();
                    if (idx >= 0) click(s, s.testEntryCenter(idx), 0);
                }
                stage = 33;
                wait = 70;
            }
            case 33 -> {
                scatterSessions = InteractionEngine.sessionCount() - scatterBaseline;
                check(scatterSessions == 1, "scatter.one_session_for_container");

                check(carriedCount(mc, Items.SPRUCE_PLANKS) == 35, "scatter.got_all_35_on_cursor");
                check(itemCount(chestRecord(), "minecraft:spruce_planks") == 0, "scatter.chest_cleared");
                dumpState(mc, "stage33");

                dropCursorToInv(mc, 11);
                CraftGridActions.unbindAll(mc);
                setServerInv(mc, 9, new ItemStack(Items.SPRUCE_PLANKS, 9));
                stage = 34;
                wait = 25;
            }
            case 34 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                click(s, s.testInvCenter(9), 0);

                press(s, s.testCraftCenter(0, 0), 0);
                drag(s, s.testCraftCenter(0, 0), 0);
                drag(s, s.testCraftCenter(0, 1), 0);
                drag(s, s.testCraftCenter(1, 0), 0);
                drag(s, s.testCraftCenter(1, 1), 0);
                System.out.println(TAG + "stage34 preview count=" + s.testPreviewCraftCount()
                        + " cursor=" + s.testPreviewCursorCount() + " " + s.testDragDiag());
                check(s.testPreviewCraftCount() == 2 && s.testPreviewCursorCount() == 1,
                        "preview.during_workbench_drag");
                release(s, s.testCraftCenter(1, 1), 0);
                stage = 35;
                wait = 60;
            }
            case 35 -> {
                for (int r = 0; r < 2; r++) {
                    for (int c = 0; c < 2; c++) {
                        final CraftGridModel.Cell cell = CraftGridModel.resolve(mc, r, c);
                        check(cell != null && cell.count() == 2 && "minecraft:spruce_planks".equals(cell.itemId()),
                                "craft_scatter.cell_" + r + "_" + c);
                    }
                }
                check(carriedCount(mc, Items.SPRUCE_PLANKS) == 1, "craft_scatter.cursor_remainder_1");
                check(CraftGridModel.boundChestCellCount() == 0
                        && mc.player.inventoryMenu.slots.get(1).getItem().getCount() == 2
                        && mc.player.inventoryMenu.slots.get(4).getItem().getCount() == 2,
                        "craft_scatter.player_craft_slots");
                dumpState(mc, "stage35");
                dropCursorToInv(mc, 11);
                check(carriedCount(mc, Items.SPRUCE_PLANKS) == 0, "drag.cursor_remainder_placeable");
                CraftGridActions.testClearPlayerCraft(mc, null);
                CraftGridActions.unbindAll(mc);
                stage = 55;
                wait = 35;
            }
            case 36 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                final double[] p9 = s.testInvCenter(9);
                click(s, p9, 0);
                click(s, p9, 0);
                stage = 37;
                wait = 15;
            }
            case 37 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                check(carriedCount(mc, Items.IRON_INGOT) == 12, "vanilla.double_click_pickup_all");
                click(s, s.testInvCenter(9), 0);
                final int chestIronBefore = itemCount(chestRecord(), "minecraft:iron_ingot");
                UniTermScreen.setTestShift(true);
                click(s, s.testInvCenter(9), 1);
                UniTermScreen.setTestShift(false);
                stage = 38;
                wait = 50;
            }
            case 38 -> {
                final UniTermScreen s = screen(mc);
                check(invCount(mc, 9, Items.IRON_INGOT) == 11, "vanilla.shift_right_store_one");
                check(itemCount(chestRecord(), "minecraft:iron_ingot") == 65, "vanilla.chest_iron_65");

                boolean guardOk = true;
                try {
                    final net.minecraft.world.inventory.AbstractContainerMenu menu = mc.player.containerMenu;
                    MenuSlots.clickScreenSlot(mc, s, menu, 9999, 0,
                            net.minecraft.world.inventory.ClickType.PICKUP);
                    if (s != null) {
                        press(s, s.testInvCenter(10), 0);
                        s.onClose();
                        release(s, s.testInvCenter(10), 0);
                    }
                } catch (Throwable t) {
                    guardOk = false;
                    System.out.println(TAG + "crash_guard exception: " + t);
                }
                check(guardOk, "crash_guard.no_exception");
                stage = 39;
                wait = 20;
            }
            case 39 -> {
                UniTermScreen.open(mc);
                check(mc.screen instanceof UniTermScreen, "crash_guard.reopen_terminal");

                boolean xcoreFixed = false;
                try (java.io.InputStream in = Class.forName("com.xiuming.xcore.client.KeyBinds")
                        .getResourceAsStream("KeyBinds.class")) {
                    if (in != null) {
                        final String bytes = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
                        xcoreFixed = bytes.contains("allowInGui");
                    }
                } catch (Throwable ignored) {
                }
                check(xcoreFixed, "xcore.allow_in_gui_enforced");
                check(!equipBlink, "equipment.no_blink_during_sessions");
                check(equipCount(mc, 39, Items.IRON_HELMET) == 1 && equipCount(mc, 40, Items.SHIELD) == 1,
                        "equipment.stable_final");

                final UniTermScreen fs = screen(mc);
                if (fs != null) {
                    final int[] fsz = fs.testFilterSize();
                    check(fsz[0] <= 220 && fsz[1] <= 132, "filter.popup_compact");
                    fs.testOpenFilter();
                    stage = 40;
                    wait = 3;
                } else {
                    stage = 41;
                    wait = 1;
                }
            }
            case 40 -> {
                final UniTermScreen fs = screen(mc);
                if (fs == null) { wait = 10; return; }
                final double[] ctrl = fs.testFilterEnumControlCenter(0);
                check(ctrl != null, "filter.control_present");
                if (ctrl != null) {
                    press(fs, ctrl, 0);
                    release(fs, ctrl, 0);
                }
                stage = 41;
                wait = 1;
            }
            case 41 -> {
                final UniTermScreen fs = screen(mc);
                if (fs != null) {
                    check(fs.testFilterFlushed(), "filter.top_layer_pass");
                    final float anim = fs.testFilterDropAnim();
                    check(anim > 0.0F && anim < 1.0F, "filter.drop_smooth_anim");
                    fs.testCloseFilter();
                }

                setServerInv(mc, 9, new ItemStack(Items.IRON_INGOT, 6));
                setServerInv(mc, 11, ItemStack.EMPTY);
                stage = 42;
                wait = 20;
            }
            case 42 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                CraftGridActions.unbindAll(mc);
                click(s, s.testInvCenter(9), 0);
                click(s, s.testCraftCenter(0, 0), 1);
                stage = 43;
                wait = 40;
            }
            case 43 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                check(carriedCount(mc, Items.IRON_INGOT) == 5, "craft.right_click_remainder_5");
                click(s, s.testInvCenter(11), 0);
                stage = 44;
                wait = 25;
            }
            case 44 -> {
                check(carriedCount(mc, Items.IRON_INGOT) == 0, "craft.remainder_placeable");
                check(invCount(mc, 11, Items.IRON_INGOT) == 5, "craft.remainder_in_inv");
                check(!InteractionEngine.isBusy(), "craft.engine_not_stuck");
                check(!classHasString("com.xiuming.xuniterm.client.UniTermScreen", "xuniterm.ui.sort.confirm.body")
                        && !classHasString("com.xiuming.xuniterm.client.UniTermClient", "xuniterm.ui.sort.confirm.body"),
                        "sort.no_confirm_popup");
                check(classHasString("com.xiuming.xcore.client.ClientConfigUi", "onClose")
                        && !classHasString("com.xiuming.xuniterm.client.UniTermClient", "wrapConfigUi"),
                        "xcore.generic_toggle_close");
                check(classHasString("com.xiuming.xuniterm.client.GlobalSortService", "BatchOpTask"),
                        "sort.batch_same_container");

                CraftGridActions.unbindAll(mc);
                setServerChestSlot(mc, 0, new ItemStack(Items.BRICK, 5));
                setServerInv(mc, 11, ItemStack.EMPTY);
                final ContainerRecord beforeBrick = chestRecord();
                if (beforeBrick != null) ContainerRescanService.rescanAll(List.of(beforeBrick));
                stage = 45;
                wait = 70;
            }
            case 45 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                final int idx = s.testEntryIndexByItem("minecraft:brick");
                check(idx >= 0, "half_take.entry_visible");
                if (idx >= 0) click(s, s.testEntryCenter(idx), 1);
                stage = 46;
                wait = 50;
            }
            case 46 -> {
                check(carriedCount(mc, Items.BRICK) == 3, "half_take.cursor_3");
                dropCursorToInv(mc, 11);
                stage = 47;
                wait = 25;
            }
            case 47 -> {
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:brick") == 2, "half_take.chest_remaining_2");
                final UniTermScreen s = screen(mc);
                check(s != null && s.testEntryIndexByItem("minecraft:brick") >= 0, "half_take.entry_still_visible");

                CraftGridActions.testClearPlayerCraft(mc, null);
                setServerTable(mc, false);
                CraftGridActions.unbindAll(mc);
                setServerInv(mc, 9, new ItemStack(Items.COAL, 6));
                stage = 48;
                wait = 40;
            }
            case 48 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                check(CraftGridModel.size() == 2 && s.testCraftSize() == 2, "craft2x2.recheck_size");
                click(s, s.testInvCenter(9), 0);
                click(s, s.testCraftCenter(0, 0), 0);
                stage = 49;
                wait = 60;
            }
            case 49 -> {
                check(CraftGridModel.resolve(mc, 0, 0) != null, "craft2x2.pointer_place_stays");
                check(carriedCount(mc, Items.COAL) == 0, "craft2x2.pointer_empty_after_place");
                final UniTermScreen cs = screen(mc);
                System.out.println(TAG + "craft2x2 status=" + (cs == null ? "" : cs.testCraftStatus()));

                CraftGridActions.testClearPlayerCraft(mc, null);
                CraftGridActions.unbindAll(mc);
                final UniTermScreen s = screen(mc);
                if (s != null) s.testRunSort();
                stage = 50;
                wait = 100;
            }
            case 50 -> {
                System.out.println(TAG + "sort diag engine=[" + InteractionEngine.testDiag() + "] job=["
                        + GlobalSortService.testDiag() + "]");
                check(!InteractionEngine.isBusy() && !GlobalSortService.isRunning(), "sort.no_hang_after_run");
                final UniTermScreen s = screen(mc);
                if (s != null) s.testOpenFilter();
                stage = 51;
                wait = 10;
            }
            case 51 -> {
                final UniTermScreen s = screen(mc);
                check(s != null && s.testFilterFlushed(), "filter.flush_before_text");
                check(!equipBlink, "equipment.no_blink_during_sessions_final");
                check(equipCount(mc, 39, Items.IRON_HELMET) == 1 && equipCount(mc, 40, Items.SHIELD) == 1,
                        "equipment.stable_final_2");
                if (s != null) s.testCloseFilter();

                setServerTable(mc, true);
                CraftGridActions.testClearPlayerCraft(mc, null);
                CraftGridActions.unbindAll(mc);
                setServerInv(mc, 9, new ItemStack(Items.SPRUCE_PLANKS, 18));
                stage = 52;
                wait = 40;
            }
            case 52 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                check(CraftGridModel.size() == 3 && s.testCraftSize() == 3, "mixed3x3.size_3");
                click(s, s.testInvCenter(9), 0);
                press(s, s.testCraftCenter(0, 0), 0);
                for (int r = 0; r < 3; r++) {
                    for (int c = 0; c < 3; c++) {
                        if (r == 0 && c == 0) continue;
                        drag(s, s.testCraftCenter(r, c), 0);
                    }
                }
                release(s, s.testCraftCenter(2, 2), 0);
                stage = 53;
                wait = 90;
            }
            case 53 -> {
                for (int r = 0; r < 3; r++) {
                    for (int c = 0; c < 3; c++) {
                        final CraftGridModel.Cell cell = CraftGridModel.resolve(mc, r, c);
                        final boolean expectPlayer = r < 2 && c < 2;
                        check(cell != null && cell.count() == 2 && cell.playerCraft() == expectPlayer,
                                "mixed3x3.cell_" + r + "_" + c);
                    }
                }
                check(CraftGridModel.boundChestCellCount() == 5, "mixed3x3.at_most_5_chest_slots");
                check(mc.player.inventoryMenu.slots.get(1).getItem().getCount() == 2
                        && mc.player.inventoryMenu.slots.get(2).getItem().getCount() == 2
                        && mc.player.inventoryMenu.slots.get(3).getItem().getCount() == 2
                        && mc.player.inventoryMenu.slots.get(4).getItem().getCount() == 2,
                        "mixed3x3.player_craft_slots_1_to_4");
                check(carriedCount(mc, Items.SPRUCE_PLANKS) == 0, "mixed3x3.cursor_empty");
                check(!equipBlink, "mixed3x3.equipment_no_blink");
                CraftGridActions.testClearPlayerCraft(mc, null);
                CraftGridActions.unbindAll(mc);
                final String ovDiag = RecipeViewerOverlay.testDiag();
                System.out.println(TAG + "overlay diag=[" + ovDiag + "]");
                final boolean emiPresent = hasClass("dev.emi.emi.screen.EmiScreenManager");
                final boolean jeiPresent = hasClass("mezz.jei.gui.events.GuiEventHandler");
                if (emiPresent) {
                    check(ovDiag.contains("emiBounds=true"), "overlay.emi_bounds_registered");
                    check(ovDiag.contains("emiActive=true") && !ovDiag.contains("emiPanels=0"),
                            "overlay.emi_sidebar_allocated");
                    check(ovDiag.contains("emiApiMixin=true"), "overlay.emi_handled_proxy_mixin");
                    check(ovDiag.contains("emiSetPagesMixin=true"), "overlay.emi_set_pages_mixin");
                    check(ovDiag.contains("emiFillMixin=true"), "overlay.emi_fill_button_mixin");
                    check(ovDiag.contains("emiFillTooltipMixin=true"), "overlay.emi_fill_tooltip_mixin");
                    check(ovDiag.contains("emiHandledByApi=EmiTerminalProxyScreen"),
                            "overlay.emi_handled_proxy_active");
                }
                if (jeiPresent) {
                    final boolean emiDriven = ovDiag.contains("jeiMode=emi");
                    check(emiDriven || (ovDiag.contains("jeiMode=native")
                                    && ovDiag.contains("jeiHandler=true") && ovDiag.contains("jeiBounds=true")),
                            "overlay.jei_handler_registered");
                }
                System.out.println(TAG + "perf diag db.save.maxMs=" + XutPerf.peakMs("db.save")
                        + " screen.render.maxMs=" + XutPerf.peakMs("screen.render"));
                check(XutPerf.peakMs("db.save") < 50L, "perf.no_main_thread_disk_save");
                stage = emiPresent ? 56 : 58;
                wait = 5;
            }
            case 56 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { wait = 10; return; }
                try {
                    final Object searchW = Class.forName("dev.emi.emi.screen.EmiScreenManager")
                            .getField("search").get(null);
                    final Class<?> wCls = searchW.getClass();
                    wCls.getMethod("setFocused", boolean.class).invoke(searchW, true);
                    check(RecipeViewerOverlay.emiSearchActive(), "overlay.emi_search_focus");
                    final String before = String.valueOf(wCls.getMethod("getValue").invoke(searchW));
                    final boolean typed = s.charTyped('z', 0);
                    final String after = String.valueOf(wCls.getMethod("getValue").invoke(searchW));
                    check(typed && !after.equals(before) && after.contains("z"),
                            "overlay.emi_search_char_typed");
                    wCls.getMethod("setValue", String.class).invoke(searchW, before);
                    wCls.getMethod("setFocused", boolean.class).invoke(searchW, false);

                    final Class<?> ingredient = Class.forName("dev.emi.emi.api.stack.EmiIngredient");
                    final Object stack = Class.forName("dev.emi.emi.api.stack.EmiStack")
                            .getMethod("of", ItemStack.class).invoke(null, new ItemStack(Items.OAK_PLANKS));
                    Class.forName("dev.emi.emi.api.EmiApi")
                            .getMethod("displayRecipes", ingredient).invoke(null, stack);
                    check(mc.screen != null
                            && mc.screen.getClass().getName().startsWith("dev.emi.emi.screen.RecipeScreen"),
                            "overlay.emi_recipe_opened");
                    if (mc.screen != null && mc.screen != s
                            && mc.screen.getClass().getName().startsWith("dev.emi.emi.screen.")) {
                        mc.screen.onClose();
                    }
                    stage = 57;
                    wait = 10;
                } catch (Throwable t) {
                    System.out.println(TAG + "emi probe error=" + t);
                    check(false, "overlay.emi_probe_no_error");
                    stage = 57;
                    wait = 1;
                }
            }
            case 57 -> {
                check(screen(mc) != null, "overlay.emi_recipe_close_returns_terminal");
                stage = 59;
                wait = 1;
            }
            case 59 -> {
                for (int i = 0; i < 27; i++) setServerChestSlot(mc, i, ItemStack.EMPTY);
                for (int i = 0; i < 36; i++) setServerInv(mc, i, ItemStack.EMPTY);
                setServerChestSlot(mc, 0, new ItemStack(Items.OAK_PLANKS, 64));
                setServerChestSlot(mc, 1, new ItemStack(Items.OAK_PLANKS, 32));
                final ContainerRecord rec = chestRecord();
                if (rec != null) ContainerRescanService.rescanAll(List.of(rec));
                stage = 60;
                wait = 30;
            }
            case 60 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.rapid_screen"); stage = 70; wait = 1; return; }
                extremeSessionBefore = InteractionEngine.sessionCount();
                final int idx = s.testEntryIndexByItem("minecraft:oak_planks");
                check(idx >= 0, "extreme.rapid_entry_visible");
                if (idx >= 0) {
                    for (int i = 0; i < 5; i++) click(s, s.testEntryCenter(idx), 0);
                }
                check(s.testOptimisticDelta(planksKey()) == -64,
                        "extreme.rapid_click_no_ghost_leak");
                stage = 61;
                wait = 45;
            }
            case 61 -> {
                final UniTermScreen s = screen(mc);
                check(s != null && s.testOptimisticDelta(planksKey()) == 0,
                        "extreme.rapid_delta_settled");
                check(carriedCount(mc, Items.OAK_PLANKS) == 64, "extreme.rapid_cursor_64");
                stage = 62;
                wait = 1;
            }
            case 62 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.store_screen"); stage = 70; wait = 1; return; }
                final int idx = s.testEntryIndexByItem("minecraft:oak_planks");
                check(idx >= 0, "extreme.store_entry_visible");
                if (idx >= 0) click(s, s.testEntryCenter(idx), 0);
                check(s.testOptimisticDelta(planksKey()) == 64,
                        "extreme.store_instant_delta");
                check(s.testHiddenCursor(), "extreme.store_instant_hidden_cursor");
                stage = 63;
                wait = 45;
            }
            case 63 -> {
                final UniTermScreen s = screen(mc);
                check(s != null && s.testOptimisticDelta(planksKey()) == 0,
                        "extreme.store_delta_settled");
                check(carriedCount(mc, Items.OAK_PLANKS) == 0, "extreme.store_cursor_clean");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:oak_planks") == 96,
                        "extreme.store_chest_96");
                check(InteractionEngine.sessionCount() - extremeSessionBefore <= 2,
                        "extreme.reuse_take_store_no_reopen");
                stage = 64;
                wait = 1;
            }
            case 64 -> {
                for (int i = 0; i < 27; i++) setServerChestSlot(mc, i, ItemStack.EMPTY);
                setServerChestSlot(mc, 0, new ItemStack(Items.COBBLESTONE, 1));
                setServerInv(mc, 9, new ItemStack(Items.BRICK, 5));
                final ContainerRecord rec = chestRecord();
                if (rec != null) ContainerRescanService.rescanAll(List.of(rec));
                stage = 65;
                wait = 30;
            }
            case 65 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.occupied_screen"); stage = 70; wait = 1; return; }
                final net.minecraft.world.inventory.AbstractContainerMenu menu = mc.player.containerMenu;
                final int brickSlot = MenuSlots.menuSlotForInv(menu, 9);
                if (brickSlot >= 0) MenuSlots.clickScreenSlot(mc, s, menu, brickSlot, 0,
                        net.minecraft.world.inventory.ClickType.PICKUP);
                check(carriedCount(mc, Items.BRICK) == 5, "extreme.occupied_brick_on_cursor");
                final int idx = s.testEntryIndexByItem("minecraft:cobblestone");
                check(idx >= 0, "extreme.occupied_entry_visible");
                if (idx >= 0) click(s, s.testEntryCenter(idx), 0);
                check(s.testOptimisticDelta(brickKey()) == 5,
                        "extreme.occupied_store_instant");
                check(s.testOptimisticDelta(cobbleKey()) == 0,
                        "extreme.occupied_no_fake_ghost");
                stage = 66;
                wait = 45;
            }
            case 66 -> {
                final UniTermScreen s = screen(mc);
                final ContainerRecord rec = chestRecord();
                check(carriedCount(mc, Items.BRICK) == 0, "extreme.occupied_stored");
                check(rec != null && itemCount(rec, "minecraft:brick") == 5, "extreme.brick_in_chest");
                System.out.println(TAG + "EXTREME brick diag inv=" + totalInvCount(mc, Items.BRICK)
                        + " chest=" + (rec == null ? -1 : itemCount(rec, "minecraft:brick")));
                check(rec != null && itemCount(rec, "minecraft:cobblestone") == 1,
                        "extreme.cobble_untouched");
                check(s != null && s.testOptimisticDelta(brickKey()) == 0,
                        "extreme.occupied_delta_settled");

                final int idx = s == null ? -1 : s.testEntryIndexByItem("minecraft:cobblestone");
                if (idx >= 0) click(s, s.testEntryCenter(idx), 1);
                stage = 67;
                wait = 45;
            }
            case 67 -> {
                check(carriedCount(mc, Items.COBBLESTONE) == 1, "extreme.half_of_one_is_one");
                final ContainerRecord rec = chestRecord();
                check(rec != null && itemCount(rec, "minecraft:cobblestone") == 0,
                        "extreme.cobble_taken");
                stage = 68;
                wait = 1;
            }
            case 68 -> {
                dropCursorToInv(mc, 9);
                for (int i = 0; i < 27; i++) setServerChestSlot(mc, i, ItemStack.EMPTY);
                setServerChestSlot(mc, 0, new ItemStack(Items.OAK_PLANKS, 32));
                final ContainerRecord rec = chestRecord();
                if (rec != null) ContainerRescanService.rescanAll(List.of(rec));
                stage = 69;
                wait = 30;
            }
            case 69 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.shift_screen"); stage = 70; wait = 1; return; }
                final int idx = s.testEntryIndexByItem("minecraft:oak_planks");
                check(idx >= 0, "extreme.shift_entry_visible");
                UniTermScreen.setTestShift(true);
                if (idx >= 0) {
                    for (int i = 0; i < 3; i++) click(s, s.testEntryCenter(idx), 0);
                }
                UniTermScreen.setTestShift(null);
                check(s.testOptimisticDelta(planksKey()) == -32,
                        "extreme.shift_rapid_no_ghost_leak");
                stage = 70;
                wait = 45;
            }
            case 70 -> {
                final UniTermScreen s = screen(mc);
                check(s != null && s.testOptimisticDelta(planksKey()) == 0,
                        "extreme.shift_delta_settled");
                check(totalInvCount(mc, Items.OAK_PLANKS) == 32, "extreme.shift_backpack_32");
                check(carriedCount(mc, Items.OAK_PLANKS) == 0, "extreme.shift_cursor_clean");

                InteractionEngine.releaseReusableMenu(mc);
                stage = 71;
                wait = 5;
            }
            case 71 -> {
                check(mc.player.containerMenu instanceof net.minecraft.world.inventory.InventoryMenu,
                        "extreme.inventory_menu_host");
                for (int i = 0; i < 27; i++) setServerChestSlot(mc, i, ItemStack.EMPTY);
                for (int i = 0; i < 36; i++) setServerInv(mc, i, ItemStack.EMPTY);
                setServerInv(mc, 0, new ItemStack(Items.COBBLESTONE, 12));
                setServerChestSlot(mc, 0, new ItemStack(Items.OAK_PLANKS, 32));
                setServerChestSlot(mc, 1, new ItemStack(Items.BRICK, 8));
                final ContainerRecord rec = chestRecord();
                if (rec != null) ContainerRescanService.rescanAll(List.of(rec));
                stage = 72;
                wait = 30;
            }
            case 72 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.swap_screen"); stage = 78; wait = 1; return; }
                final net.minecraft.world.inventory.AbstractContainerMenu menu = mc.player.containerMenu;
                final double[] p = s.testInvCenter(9);
                s.mouseMoved(p[0], p[1]);
                final int ms = MenuSlots.menuSlotForInv(menu, 9);
                check(s.testMenuSlotAt(p[0], p[1]) == ms, "extreme.swap_slot_mapping");
                check(menu.slots.get(ms).getItem().isEmpty(), "extreme.swap_target_initially_empty");
                s.testKeyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_1);
                check(mc.player.getInventory().getItem(9).getItem() == Items.COBBLESTONE
                        && mc.player.getInventory().getItem(9).getCount() == 12,
                        "extreme.empty_slot_swap_key1");
                check(mc.player.getInventory().getItem(0).isEmpty(), "extreme.hotbar0_emptied");
                stage = 73;
                wait = 1;
            }
            case 73 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.offhand_screen"); stage = 78; wait = 1; return; }
                final double[] p = s.testInvCenter(9);
                s.mouseMoved(p[0], p[1]);
                s.testKeyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_F);
                check(mc.player.getOffhandItem().getItem() == Items.COBBLESTONE
                        && mc.player.getOffhandItem().getCount() == 12, "extreme.f_swap_to_offhand");

                final net.minecraft.world.inventory.AbstractContainerMenu fmenu = mc.player.containerMenu;
                final int fs9 = MenuSlots.menuSlotForInv(fmenu, 9);
                final int fs10 = MenuSlots.menuSlotForInv(fmenu, 10);
                if (!fmenu.slots.get(fs9).getItem().isEmpty()) {
                    MenuSlots.clickScreenSlot(mc, s, fmenu, fs9, 0,
                            net.minecraft.world.inventory.ClickType.PICKUP);
                    MenuSlots.clickScreenSlot(mc, s, fmenu, fs10, 0,
                            net.minecraft.world.inventory.ClickType.PICKUP);
                }
                check(fmenu.slots.get(fs9).getItem().isEmpty(), "extreme.f_swap_target_empty");
                s.mouseMoved(p[0], p[1]);
                s.testKeyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_F);
                check(mc.player.getInventory().getItem(9).getItem() == Items.COBBLESTONE,
                        "extreme.f_swap_empty_slot_back");
                stage = 74;
                wait = 3;
            }
            case 74 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.clear_screen"); stage = 78; wait = 1; return; }
                setServerInv(mc, 10, new ItemStack(Items.OAK_PLANKS, 5));
                stage = 79;
                wait = 5;
            }
            case 79 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.clear_screen"); stage = 58; wait = 1; return; }
                final net.minecraft.world.inventory.AbstractContainerMenu menu = mc.player.containerMenu;
                final int src = MenuSlots.menuSlotForInv(menu, 10);
                MenuSlots.clickScreenSlot(mc, s, menu, src, 0,
                        net.minecraft.world.inventory.ClickType.PICKUP);
                MenuSlots.clickScreenSlot(mc, s, menu, 1, 1,
                        net.minecraft.world.inventory.ClickType.PICKUP);
                MenuSlots.clickScreenSlot(mc, s, menu, src, 0,
                        net.minecraft.world.inventory.ClickType.PICKUP);
                check(!menu.slots.get(1).getItem().isEmpty(), "extreme.player_craft_slot_filled");
                click(s, new double[] { (double) s.testClearBtnX() + 15, (double) s.testClearBtnY() + 10 }, 0);
                stage = 75;
                wait = 45;
            }
            case 75 -> {
                final net.minecraft.world.inventory.AbstractContainerMenu menu = mc.player.containerMenu;
                check(menu instanceof net.minecraft.world.inventory.InventoryMenu,
                        "extreme.clear_menu_still_inventory");
                check(menu.slots.get(1).getItem().isEmpty(), "extreme.player_craft_cleared");
                check(totalInvCount(mc, Items.OAK_PLANKS) == 5, "extreme.player_craft_items_returned");
                stage = 76;
                wait = 1;
            }
            case 76 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.shift_order_screen"); stage = 78; wait = 1; return; }
                s.testRefreshNow();
                shiftOrderBefore = s.testOrderKeys();
                UniTermScreen.setTestShift(true);
                for (int i = 0; i < 27; i++) setServerChestSlot(mc, i, ItemStack.EMPTY);
                setServerChestSlot(mc, 2, new ItemStack(Items.DIRT, 4));
                final ContainerRecord rec = chestRecord();
                if (rec != null) ContainerRescanService.rescanAll(List.of(rec));
                stage = 77;
                wait = 30;
            }
            case 77 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.shift_order_rescreen"); stage = 78; wait = 1; return; }
                s.testRefreshNow();
                final String frozenKeys = s.testOrderKeys();
                check(frozenKeys.startsWith(shiftOrderBefore), "extreme.shift_order_frozen");
                UniTermScreen.setTestShift(null);
                s.testRefreshNow();
                check(!shiftOrderBefore.equals(s.testOrderKeys()), "extreme.shift_order_restored");
                stage = 78;
                wait = 1;
            }
            case 78 -> {
                final UniTermScreen s = screen(mc);
                if (s == null) { check(false, "extreme.preview_screen"); stage = 58; wait = 1; return; }
                int fromInv = -1, toInv = -1;
                for (int i = 0; i < 36; i++) {
                    if (!mc.player.getInventory().getItem(i).isEmpty()) { fromInv = i; break; }
                }
                for (int i = 0; i < 36; i++) {
                    if (i != fromInv && mc.player.getInventory().getItem(i).isEmpty()) { toInv = i; break; }
                }
                check(fromInv >= 0 && toInv >= 0, "extreme.drag_preview_slots");
                if (fromInv >= 0 && toInv >= 0) {
                    final double[] from = s.testInvCenter(fromInv);
                    final double[] to = s.testInvCenter(toInv);
                    s.mouseMoved(from[0], from[1]);
                    s.mouseClicked(from[0], from[1], 0);
                    s.mouseDragged(to[0], to[1], 0, 0.0D, 0.0D);
                    check(s.testPreviewActive() > 0, "extreme.drag_preview_active");
                    s.mouseReleased(to[0], to[1], 0);
                    check(s.testPreviewActive() == 0, "extreme.drag_preview_cleared");
                }
                stage = 58;
                wait = 1;
            }
            case 58 -> {
                System.out.println(TAG + "RESULT ok=" + ok + " fail=" + fail + " maxBurst=" + maxBurst);
                finish(mc);
            }
            case 54 -> {
                final ItemStack damaged = new ItemStack(Items.IRON_PICKAXE, 1);
                damaged.set(net.minecraft.core.component.DataComponents.DAMAGE, 25);
                damagedKey = StackIds.identityKey(damaged);
                setServerChestSlot(mc, 5, damaged);
                setServerChestSlot(mc, 6, new ItemStack(Items.SPRUCE_PLANKS, 6));
                setServerChestSlot(mc, 7, new ItemStack(Items.SPRUCE_PLANKS, 5));
                setServerChestSlot(mc, 8, new ItemStack(Items.SPRUCE_PLANKS, 4));
                stage = 31;
                wait = 25;
            }
            case 55 -> {
                check(!CarryHandoff.hasPendingRestore() && !InteractionEngine.isBusy(),
                        "drag.engine_recovered");
                setServerInv(mc, 9, new ItemStack(Items.IRON_INGOT, 5));
                setServerInv(mc, 10, new ItemStack(Items.IRON_INGOT, 7));
                stage = 36;
                wait = 25;
            }
            default -> finish(mc);
        }
    }

    private static void finish(Minecraft mc) {
        if (done) return;
        done = true;
        try {
            final MinecraftServer server = mc.getSingleplayerServer();
            if (server != null && chestPos != null) {
                final ServerLevel level = server.getLevel(mc.level.dimension());
                final ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (level != null) {
                    for (Map.Entry<BlockPos, BlockState> e : savedTables.entrySet()) {
                        level.setBlockAndUpdate(e.getKey(), e.getValue());
                    }
                    savedTables.clear();
                    for (Map.Entry<BlockPos, BlockState> e : savedOtherBlocks.entrySet()) {
                        level.setBlockAndUpdate(e.getKey(), e.getValue());
                    }
                    savedOtherBlocks.clear();
                    if (oldChestState != null) level.setBlockAndUpdate(chestPos, oldChestState);
                    if (oldTableState != null) level.setBlockAndUpdate(tablePos, oldTableState);
                    for (Map.Entry<BlockPos, ItemStack[]> e : savedOthers.entrySet()) {
                        final BlockEntity be = level.getBlockEntity(e.getKey());
                        if (be instanceof Container c) {
                            for (int i = 0; i < e.getValue().length && i < c.getContainerSize(); i++) {
                                c.setItem(i, e.getValue()[i]);
                            }
                        }
                    }
                    savedOthers.clear();
                }
                if (sp != null) restore(sp.getInventory());
            }
            UniTermScreen.setTestShift(null);
            CraftGridModel.clearAll();
        } catch (Throwable t) {
            System.out.println(TAG + "cleanup failed: " + t);
        }
        System.out.println(TAG + "DONE ok=" + ok + " fail=" + fail);
        try {
            mc.stop();
        } catch (Throwable t) {
            System.exit(fail == 0 ? 0 : 1);
        }
    }

    private static boolean classHasString(String className, String needle) {
        try (java.io.InputStream in = Class.forName(className).getResourceAsStream(
                className.substring(className.lastIndexOf('.') + 1) + ".class")) {
            if (in == null) return false;
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains(needle);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasClass(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void check(boolean cond, String name) {
        if (cond) ok++;
        else {
            fail++;
            System.out.println(TAG + "FAIL " + name);
        }
        System.out.println(TAG + "CHECK " + name + " = " + cond);
    }

    private static UniTermScreen screen(Minecraft mc) {
        return mc.screen instanceof UniTermScreen s && !s.isMini() ? s : null;
    }

    private static void click(UniTermScreen s, double[] p, int button) {
        if (p == null) return;
        s.mouseClicked(p[0], p[1], button);
        s.mouseReleased(p[0], p[1], button);
    }

    private static void press(UniTermScreen s, double[] p, int button) {
        if (p == null) return;
        s.mouseClicked(p[0], p[1], button);
    }

    private static void drag(UniTermScreen s, double[] p, int button) {
        if (p == null) return;
        s.mouseDragged(p[0], p[1], button, 0.0D, 0.0D);
    }

    private static void release(UniTermScreen s, double[] p, int button) {
        if (p == null) return;
        s.mouseReleased(p[0], p[1], button);
    }

    private static void dropCursorToInv(Minecraft mc, int invIndex) {
        if (mc.player == null) return;
        final net.minecraft.world.inventory.AbstractContainerMenu menu = mc.player.containerMenu;
        final int ms = MenuSlots.menuSlotForInv(menu, invIndex);
        if (ms >= 0) {
            MenuSlots.clickScreenSlot(mc, screen(mc), menu, ms, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP);
        }
    }

    private static ContainerRecord chestRecord() {
        return chestPos == null ? null
                : ContainerDatabase.findAny(chestPos.getX(), chestPos.getY(), chestPos.getZ());
    }

    private static void clearOtherContainers(ServerLevel level, BlockPos center) {
        final int cx0 = center.getX() >> 4, cz0 = center.getZ() >> 4;
        final List<BlockPos> remove = new ArrayList<>();
        for (int cx = cx0 - 1; cx <= cx0 + 1; cx++) {
            for (int cz = cz0 - 1; cz <= cz0 + 1; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    final BlockPos p = be.getBlockPos();
                    if (p.equals(center) || p.distSqr(center) > 100) continue;
                    if (!(be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity
                            || be instanceof ShulkerBoxBlockEntity)) continue;
                    if (!(be instanceof Container c)) continue;
                    final ItemStack[] copy = new ItemStack[c.getContainerSize()];
                    boolean any = false;
                    for (int i = 0; i < copy.length; i++) {
                        copy[i] = c.getItem(i).copy();
                        if (!copy[i].isEmpty()) any = true;
                        c.setItem(i, ItemStack.EMPTY);
                    }
                    if (any) savedOthers.put(p.immutable(), copy);
                    savedOtherBlocks.put(p.immutable(), level.getBlockState(p));
                    remove.add(p.immutable());
                }
            }
        }
        for (BlockPos p : remove) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        System.out.println(TAG + "cleared other containers=" + remove.size()
                + " with_items=" + savedOthers.size());
    }

    private static void dumpState(Minecraft mc, String label) {
        final ItemStack carried = MenuSlots.carried(mc);
        final StringBuilder inv = new StringBuilder();
        if (mc.player != null) {
            for (int i = 0; i < 36; i++) {
                final ItemStack st = mc.player.getInventory().getItem(i);
                if (!st.isEmpty()) inv.append('[').append(i).append(':')
                        .append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()))
                        .append('x').append(st.getCount()).append(']');
            }
        }
        final ContainerRecord rec = chestRecord();
        System.out.println(TAG + "STATE " + label + " menu=" + (mc.player == null || mc.player.containerMenu == null
                ? "null" : mc.player.containerMenu.getClass().getSimpleName())
                + " carried=" + carried + " inv=" + inv
                + " chestPlanks=" + (rec == null ? -1 : itemCount(rec, "minecraft:oak_planks"))
                + " chestCobble=" + (rec == null ? -1 : itemCount(rec, "minecraft:cobblestone"))
                + " chestIron=" + (rec == null ? -1 : itemCount(rec, "minecraft:iron_ingot"))
                + " totalSticks=" + totalInvCount(mc, Items.STICK)
                + " totalIron=" + totalInvCount(mc, Items.IRON_INGOT)
                + " totalCobble=" + totalInvCount(mc, Items.COBBLESTONE));
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server != null && mc.player != null) {
            final java.util.UUID uid = mc.player.getUUID();
            server.execute(() -> {
                final ServerPlayer sp = server.getPlayerList().getPlayer(uid);
                if (sp == null) return;
                final StringBuilder sinv = new StringBuilder();
                for (int i = 0; i < 36; i++) {
                    final ItemStack st = sp.getInventory().getItem(i);
                    if (!st.isEmpty()) sinv.append('[').append(i).append(':')
                            .append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()))
                            .append('x').append(st.getCount()).append(']');
                }
                System.out.println(TAG + "SERVER-INV " + label + " menu="
                        + sp.containerMenu.getClass().getSimpleName() + " carried=" + sp.containerMenu.getCarried()
                        + " inv=" + sinv);
            });
        }
    }

    private static int itemCount(ContainerRecord rec, String itemId) {
        if (rec == null) return 0;
        int n = 0;
        for (ContainerRecord.Slot s : rec.slots) {
            if (itemId.equals(s.itemId)) n += s.count;
        }
        return n;
    }

    private static int carriedCount(Minecraft mc, net.minecraft.world.item.Item item) {
        final ItemStack st = MenuSlots.carried(mc);
        return st.isEmpty() || !st.is(item) ? 0 : st.getCount();
    }

    private static int invCount(Minecraft mc, int index, net.minecraft.world.item.Item item) {
        if (mc.player == null || index < 0 || index > 35) return 0;
        final ItemStack st = mc.player.getInventory().getItem(index);
        return st.isEmpty() || !st.is(item) ? 0 : st.getCount();
    }

    private static int equipCount(Minecraft mc, int index, net.minecraft.world.item.Item item) {
        if (mc.player == null) return 0;
        final Inventory inv = mc.player.getInventory();
        final ItemStack st;
        if (index >= 36 && index <= 39) st = inv.armor.get(index - 36);
        else if (index == 40) st = inv.offhand.get(0);
        else return 0;
        return st.isEmpty() || !st.is(item) ? 0 : st.getCount();
    }

    private static int totalInvCount(Minecraft mc, net.minecraft.world.item.Item item) {
        if (mc.player == null) return 0;
        int n = 0;
        for (int i = 0; i < 36; i++) {
            final ItemStack st = mc.player.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(item)) n += st.getCount();
        }
        return n;
    }

    private static void setServerEquipment(Minecraft mc, ItemStack helmet, ItemStack offhand) {
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        final java.util.UUID uuid = mc.player.getUUID();
        final ItemStack h = helmet.copy();
        final ItemStack o = offhand.copy();
        server.execute(() -> {
            final ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp == null) return;
            sp.getInventory().armor.set(3, h);
            sp.getInventory().offhand.set(0, o);
        });
    }

    private static void setServerTable(Minecraft mc, boolean present) {
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        final BlockPos origin = mc.player.blockPosition().immutable();
        server.execute(() -> {
            final ServerLevel level = server.getLevel(mc.level.dimension());
            if (level == null) return;
            if (!present) {
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dy = -4; dy <= 4; dy++) {
                        for (int dz = -6; dz <= 6; dz++) {
                            final BlockPos p = origin.offset(dx, dy, dz);
                            if (!level.isLoaded(p)) continue;
                            if (!level.getBlockState(p).is(Blocks.CRAFTING_TABLE)) continue;
                            savedTables.putIfAbsent(p.immutable(), level.getBlockState(p));
                            level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                        }
                    }
                }
            } else {
                for (Map.Entry<BlockPos, BlockState> e : savedTables.entrySet()) {
                    level.setBlockAndUpdate(e.getKey(), e.getValue());
                }
                savedTables.clear();
                if (tablePos != null && !level.getBlockState(tablePos).is(Blocks.CRAFTING_TABLE)) {
                    level.setBlockAndUpdate(tablePos, Blocks.CRAFTING_TABLE.defaultBlockState());
                }
            }
        });
    }

    private static String planksKey() { return StackIds.identityKey(new ItemStack(Items.OAK_PLANKS)); }
    private static String brickKey() { return StackIds.identityKey(new ItemStack(Items.BRICK)); }
    private static String cobbleKey() { return StackIds.identityKey(new ItemStack(Items.COBBLESTONE)); }

    private static int capOfChest(Minecraft mc, String key) {
        final ContainerRecord rec = chestRecord();
        return rec == null ? -1 : ContainerTargets.capacity(rec, key, 64, true);
    }

    private static void setServerChestSlot(Minecraft mc, int slot, ItemStack stack) {
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || chestPos == null) return;
        final BlockPos pos = chestPos.immutable();
        final ItemStack copy = stack.copy();
        server.execute(() -> {
            final ServerLevel level = server.getLevel(mc.level.dimension());
            if (level == null) return;
            final BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container c && slot >= 0 && slot < c.getContainerSize()) {
                c.setItem(slot, copy);
            }
        });
    }

    private static void setServerInv(Minecraft mc, int index, ItemStack stack) {
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        final java.util.UUID uuid = mc.player.getUUID();
        final ItemStack copy = stack.copy();
        server.execute(() -> {
            final ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp != null) sp.getInventory().setItem(index, copy);
        });
    }

    private static void snapshot(Inventory inv) {
        for (int i = 0; i < 36; i++) invSnapshot[i] = inv.getItem(i).copy();
        offhandSnapshot = inv.offhand.get(0).copy();
        armorSnapshot.clear();
        for (int i = 0; i < 4; i++) armorSnapshot.add(inv.armor.get(i).copy());
    }

    private static void clearInventory(Inventory inv) {
        for (int i = 0; i < 36; i++) inv.setItem(i, ItemStack.EMPTY);
        inv.offhand.set(0, ItemStack.EMPTY);
        for (int i = 0; i < 4; i++) inv.armor.set(i, ItemStack.EMPTY);
    }

    private static void restore(Inventory inv) {
        for (int i = 0; i < 36; i++) inv.setItem(i, invSnapshot[i]);
        inv.offhand.set(0, offhandSnapshot);
        for (int i = 0; i < 4; i++) inv.armor.set(i, armorSnapshot.get(i));
    }
}
