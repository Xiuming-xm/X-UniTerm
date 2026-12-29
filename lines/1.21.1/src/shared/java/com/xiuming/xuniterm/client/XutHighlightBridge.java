package com.xiuming.xuniterm.client;

import com.xiuming.xcore.XCore;
import com.xiuming.xcore.highlight.HighlightLabelSpec;
import com.xiuming.xcore.highlight.HighlightSpec;

import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;

public final class XutHighlightBridge {
    public static final String SCOPE = "xuniterm";
    private static final long LABEL_MS = 5000L;

    private static List<BlockPos> positions = List.of();
    private static long until;
    private static boolean warned;

    private XutHighlightBridge() {}

    public static void highlight(int x, int y, int z, String iconItemKey, String text) {
        final BlockPos pos = new BlockPos(x, y, z);
        positions = List.of(pos);
        until = System.currentTimeMillis() + LABEL_MS;
        try {
            XCore.highlightLabels().submit(HighlightLabelSpec.label(x, y, z)
                    .scope(SCOPE)
                    .icon(iconItemKey == null ? "" : iconItemKey)
                    .line(text == null ? "" : text)
                    .distance(true)
                    .build());
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                XutLog.warn("X-Core label API unavailable: " + t);
            }
        }
    }

    public static void highlightParts(ContainerRecord rec, String iconItemKey, String text) {
        if (rec == null) return;
        final List<BlockPos> list = new ArrayList<>();
        for (String part : rec.allParts()) {
            final String[] xyz = part.split(",");
            if (xyz.length != 3) continue;
            try {
                list.add(new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2])));
            } catch (NumberFormatException ignored) {

            }
        }
        if (list.isEmpty()) list.add(new BlockPos(rec.x, rec.y, rec.z));
        positions = List.copyOf(list);
        until = System.currentTimeMillis() + LABEL_MS;
        try {
            XCore.highlightLabels().submit(HighlightLabelSpec.label(rec.x, rec.y, rec.z)
                    .scope(SCOPE)
                    .icon(iconItemKey == null ? "" : iconItemKey)
                    .line(text == null ? "" : text)
                    .distance(true)
                    .build());
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                XutLog.warn("X-Core label API unavailable: " + t);
            }
        }
    }

    public static void tick(Minecraft mc) {
        if (positions.isEmpty()) return;
        if (System.currentTimeMillis() > until) {
            positions = List.of();
            return;
        }
        try {
            for (BlockPos pos : positions) {
                XCore.highlights().submit(HighlightSpec.box(pos.getX(), pos.getY(), pos.getZ(), 1.0F, 1.0F, 1.0F)
                        .scope(SCOPE)
                        .color(0xFFFFC83D)
                        .lineWidth(2.0F)
                        .throughWalls(true)
                        .pulse(0.5F)
                        .fill(0.15F)
                        .lineOpacity(0.9F)
                        .build());
            }
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                XutLog.warn("X-Core highlight API unavailable: " + t);
            }
        }
    }

    public static void clear() {
        positions = List.of();
        try {
            XCore.highlights().clearScope(SCOPE);
            XCore.highlightLabels().clearScope(SCOPE);
        } catch (Throwable ignored) {

        }
    }
}
