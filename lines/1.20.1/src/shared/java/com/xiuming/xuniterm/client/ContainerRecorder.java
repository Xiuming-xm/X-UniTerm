package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import com.xiuming.xuniterm.api.screen.ScreenPolicy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.BlockHitResult;

public final class ContainerRecorder {
    private static BlockPos lastBlockPos;
    private static BlockPos activePos;
    private static AbstractContainerScreen<?> activeScreen;
    private static int openTicks;
    private static int lastCaptureTick = -1;
    private static long lastMenuSig = Long.MIN_VALUE;

    private ContainerRecorder() {}

    public static BlockPos lastBlockPos() {
        return lastBlockPos == null ? null : lastBlockPos.immutable();
    }

    public static void tick(Minecraft mc) {
        final long perf = XutPerf.start();
        try {
            tickInner(mc);
        } finally {
            XutPerf.end("recorder.tick", perf);
        }
    }

    private static void tickInner(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        if (!UniTermConfig.flag("scan.enabled")) return;
        if (StealthBackend.isBusy()) return;

        if (mc.screen == null) {

            onContainerClose(mc);
            captureAim(mc);
            activeScreen = null;
            openTicks = 0;
            lastCaptureTick = -1;
            lastMenuSig = Long.MIN_VALUE;
            return;
        }

        if (!(mc.screen instanceof AbstractContainerScreen<?> screen)) {
            activeScreen = null;
            return;
        }

        if (screen != activeScreen) {
            activeScreen = screen;
            openTicks = 0;
            lastCaptureTick = -1;
            lastMenuSig = Long.MIN_VALUE;
            captureAim(mc);
            activePos = lastBlockPos;
        }

        openTicks++;
        final AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == null || menu == mc.player.inventoryMenu) return;
        if (lastCaptureTick == openTicks) return;

        if (openTicks > 4 && openTicks % 2 != 0) return;
        lastCaptureTick = openTicks;
        final BlockPos pos = activePos != null ? activePos : lastBlockPos;
        if (pos == null) return;

        final long sig = menuSignature(mc, menu);
        if (sig == lastMenuSig) return;
        lastMenuSig = sig;
        recordMenu(mc, menu, pos, screen.getClass().getSimpleName());
    }

    private static long menuSignature(Minecraft mc, AbstractContainerMenu menu) {
        long h = 0x9E3779B97F4A7C15L ^ menu.slots.size();
        for (int i = 0; i < menu.slots.size(); i++) {
            final Slot slot = menu.slots.get(i);
            if (!isStorageSlot(mc, slot)) continue;
            final ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            h = h * 31 + i;
            h = h * 31 + BuiltInRegistries.ITEM.getId(stack.getItem());
            h = h * 31 + stack.getCount();
            h = h * 31 + (stack.hasTag() ? stack.getTag().hashCode() : 0);
        }
        return h;
    }

    public static void onContainerClose(Minecraft mc) {
        final BlockPos pos = activePos;
        activePos = null;
        if (mc == null || mc.player == null || pos == null) return;
        final AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == null || menu == mc.player.inventoryMenu) return;
        recordMenu(mc, menu, pos, "xuniterm:container_close");
        lastCaptureTick = -1;
        lastMenuSig = Long.MIN_VALUE;
        openTicks = 0;
    }

    private static void captureAim(Minecraft mc) {
        if (mc.hitResult instanceof BlockHitResult hit) {
            lastBlockPos = hit.getBlockPos().immutable();
        }
    }

    public static void recordSessionMenu(Minecraft mc, AbstractContainerMenu menu, BlockPos pos) {
        if (mc == null || mc.player == null || menu == null || pos == null) return;
        if (menu == mc.player.inventoryMenu || !hasStorageSlots(mc, menu)) return;
        recordMenu(mc, menu, pos, "xuniterm:stealth");
    }

    private static boolean hasStorageSlots(Minecraft mc, AbstractContainerMenu menu) {
        for (Slot slot : menu.slots) {
            if (isStorageSlot(mc, slot)) return true;
        }
        return false;
    }

    private static boolean isStorageSlot(Minecraft mc, Slot slot) {
        return slot != null && slot.container != null
                && slot.container != mc.player.getInventory()
                && !(slot.container instanceof CraftingContainer)
                && !(slot instanceof ResultSlot);
    }

    public static ContainerRecord recordMenu(Minecraft mc, AbstractContainerMenu menu, BlockPos raw, String sourceName) {
        final long perf = XutPerf.start();
        try {
            return recordMenuInner(mc, menu, raw, sourceName);
        } finally {
            XutPerf.end("recorder.recordMenu", perf);
        }
    }

    private static ContainerRecord recordMenuInner(Minecraft mc, AbstractContainerMenu menu, BlockPos raw, String sourceName) {
        if (mc == null || mc.player == null || mc.level == null || menu == null || raw == null) return null;
        final List<Slot> storage = new ArrayList<>();
        int maxStorageIndex = -1;
        for (int i = 0; i < menu.slots.size(); i++) {
            final Slot slot = menu.slots.get(i);
            if (!isStorageSlot(mc, slot)) continue;
            storage.add(slot);

            if (i > maxStorageIndex) maxStorageIndex = i;
        }
        if (storage.isEmpty()) return null;
        final int containerSlots = maxStorageIndex + 1;
        final String dimension = mc.level.dimension().location().toString();
        final String screenId = sourceName == null ? "" : sourceName;
        String blockId = "";
        try {
            blockId = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(raw).getBlock()).toString();
        } catch (Throwable ignored) {

        }
        if (!whitelisted(mc, raw)) {
            XutLog.debug("container not whitelisted: " + blockId + " / " + screenId);
            return null;
        }
        final MultiblockUtil.Resolved resolved = MultiblockUtil.resolve(mc, raw);
        final List<ContainerRecord.Slot> slots = new ArrayList<>();
        for (Slot slot : storage) {
            final ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            final int menuIndex = menu.slots.indexOf(slot);
            if (menuIndex < 0) continue;
            final ContainerRecord.Slot recSlot = new ContainerRecord.Slot(menuIndex, StackIds.itemId(stack),
                    StackIds.identityKey(stack), StackIds.displayName(stack), stack.getCount(),
                    StackIds.maxStack(stack), nestedOfStack(stack));
            recSlot.icon = TerminalIndex.rememberIcon(stack);
            slots.add(recSlot);
        }
        final long now = System.currentTimeMillis();
        final ContainerRecord rec = new ContainerRecord(resolved.main.getX(), resolved.main.getY(), resolved.main.getZ(),
                dimension, containerSlots, now, slots);
        rec.parts.addAll(resolved.parts);
        rec.firstSeen = now;
        rec.lastSeen = now;
        rec.stale = false;
        ContainerDatabase.upsert(rec);
        XutLog.debug("recorded container " + rec.x + "," + rec.y + "," + rec.z + " slots=" + containerSlots
                + " items=" + slots.size() + " parts=" + rec.parts.size());
        return rec;
    }

    public static List<ContainerRecord.Slot> nestedOfStack(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getCount() != 1) return List.of();
        if (!(stack.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof ShulkerBoxBlock)) {
            return List.of();
        }
        final CompoundTag root = stack.getTag();
        if (root == null || !root.contains("BlockEntityTag", Tag.TAG_COMPOUND)) return List.of();
        final ListTag items = root.getCompound("BlockEntityTag").getList("Items", Tag.TAG_COMPOUND);
        if (items.isEmpty()) return List.of();
        final List<ContainerRecord.Slot> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            final CompoundTag itemTag = items.getCompound(i);
            final ItemStack inner = ItemStack.of(itemTag);
            if (inner == null || inner.isEmpty()) continue;
            final int index = itemTag.getInt("Slot");
            if (index < 0 || index > 26) continue;
            final ContainerRecord.Slot innerSlot = new ContainerRecord.Slot(index, StackIds.itemId(inner),
                    StackIds.identityKey(inner), StackIds.displayName(inner), inner.getCount(),
                    StackIds.maxStack(inner));
            innerSlot.icon = TerminalIndex.rememberIcon(inner);
            out.add(innerSlot);
        }
        return out;
    }

    public static boolean whitelisted(Minecraft mc, BlockPos pos) {
        if (mc == null || mc.level == null || pos == null) return false;
        return whitelisted(mc.level.getBlockState(pos));
    }

    public static boolean whitelisted(BlockState state) {
        if (state == null || state.isAir()) return false;
        final String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        final List<String> patterns = UniTermConfig.list("scan.containers");
        for (String raw : patterns) {
            if (raw == null) continue;
            for (String pattern : ScreenPolicy.parseList(raw)) {
                if (pattern.startsWith("#")) {
                    final ResourceLocation tagId = ResourceLocation.tryParse(pattern.substring(1));
                    if (tagId != null && state.is(TagKey.create(Registries.BLOCK, tagId))) return true;
                } else if (ScreenPolicy.matches(pattern, blockId)) {
                    return true;
                }
            }
        }
        return false;
    }
}
