package com.xiuming.xuniterm.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

public final class MultiblockUtil {
    public static final class Resolved {
        public final BlockPos main;
        public final List<String> parts;

        Resolved(BlockPos main, List<String> parts) {
            this.main = main;
            this.parts = List.copyOf(parts);
        }
    }

    private MultiblockUtil() {}

    public static Resolved resolve(Minecraft mc, BlockPos raw) {
        final long perf = XutPerf.start();
        try {
            return resolveInner(mc, raw);
        } finally {
            XutPerf.end("multiblock.resolve", perf);
        }
    }

    private static Resolved resolveInner(Minecraft mc, BlockPos raw) {
        if (mc == null || mc.level == null || raw == null) return new Resolved(raw, raw == null ? List.of() : List.of(ContainerRecord.partKey(raw.getX(), raw.getY(), raw.getZ())));
        final BlockState st = mc.level.getBlockState(raw);
        if (st.getBlock() instanceof ChestBlock) {
            final ChestType type = st.getValue(ChestBlock.TYPE);
            if (type != ChestType.SINGLE) {
                final Direction facing = st.getValue(ChestBlock.FACING);
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    final BlockPos other = raw.relative(dir);
                    final BlockState os = mc.level.getBlockState(other);
                    if (!(os.getBlock() instanceof ChestBlock)) continue;
                    if (os.getValue(ChestBlock.FACING) != facing) continue;
                    final ChestType ot = os.getValue(ChestBlock.TYPE);
                    if (ot == ChestType.SINGLE || ot == type) continue;
                    final BlockPos main;
                    if (type == ChestType.LEFT) {
                        main = raw;
                    } else if (ot == ChestType.LEFT) {
                        main = other;
                    } else {
                        continue;
                    }
                    final List<String> parts = new ArrayList<>();
                    parts.add(ContainerRecord.partKey(raw.getX(), raw.getY(), raw.getZ()));
                    parts.add(ContainerRecord.partKey(other.getX(), other.getY(), other.getZ()));
                    return new Resolved(main, parts);
                }
            }
        }
        return new Resolved(raw, List.of(ContainerRecord.partKey(raw.getX(), raw.getY(), raw.getZ())));
    }
}
