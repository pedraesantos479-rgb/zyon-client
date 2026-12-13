package com.zyon.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Detector de ametista: acha ametista fora de geodes naturais (calcita + basalto liso).
 * Ametista sem geode por perto costuma ser coisa construida por jogador, ou seja, uma base.
 */
public final class ZyonAmethyst {
    public record Mark(BlockPos pos, int color) {}
    public record Finding(int x, int z, int count, boolean geode, boolean budding) {}

    public static volatile List<Mark> marks = new ArrayList<>();
    public static volatile List<Finding> findings = new ArrayList<>();
    private static int timer;

    private ZyonAmethyst() {}

    private static boolean isAme(Block b) {
        return b == Blocks.AMETHYST_BLOCK || b == Blocks.BUDDING_AMETHYST || b == Blocks.AMETHYST_CLUSTER
                || b == Blocks.LARGE_AMETHYST_BUD || b == Blocks.MEDIUM_AMETHYST_BUD || b == Blocks.SMALL_AMETHYST_BUD;
    }

    private static boolean isShell(Block b) {
        return b == Blocks.CALCITE || b == Blocks.SMOOTH_BASALT;
    }

    public static void tick(ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.ameDetect) {
            if (!findings.isEmpty() || !marks.isEmpty()) {
                findings = new ArrayList<>();
                marks = new ArrayList<>();
            }
            return;
        }
        if (timer-- > 0) return;
        timer = 40;
        int r = Math.max(2, Math.min(8, s.ameRange));
        int pcx = p.getChunkPos().x;
        int pcz = p.getChunkPos().z;
        List<Finding> fl = new ArrayList<>();
        List<Mark> ml = new ArrayList<>();
        for (int x = pcx - r; x <= pcx + r; x++) {
            for (int z = pcz - r; z <= pcz + r; z++) {
                WorldChunk c = w.getChunkManager().getWorldChunk(x, z);
                if (c == null) continue;
                ChunkSection[] secs = c.getSectionArray();
                int ame = 0;
                int shell = 0;
                int budding = 0;
                List<BlockPos> pos = new ArrayList<>();
                for (int si = 0; si < secs.length; si++) {
                    ChunkSection sec = secs[si];
                    if (sec == null || sec.isEmpty()) continue;
                    boolean hasA = sec.hasAny(st -> isAme(st.getBlock()));
                    boolean hasS = sec.hasAny(st -> isShell(st.getBlock()));
                    if (!hasA && !hasS) continue;
                    int baseY = (c.getBottomSectionCoord() + si) * 16;
                    for (int dx = 0; dx < 16; dx++) {
                        for (int dy = 0; dy < 16; dy++) {
                            for (int dz = 0; dz < 16; dz++) {
                                BlockState st = sec.getBlockState(dx, dy, dz);
                                Block b = st.getBlock();
                                if (isAme(b)) {
                                    ame++;
                                    if (b == Blocks.BUDDING_AMETHYST) budding++;
                                    if (pos.size() < 80) {
                                        pos.add(new BlockPos(c.getPos().getStartX() + dx, baseY + dy, c.getPos().getStartZ() + dz));
                                    }
                                } else if (isShell(b)) {
                                    shell++;
                                }
                            }
                        }
                    }
                }
                if (ame == 0) continue;
                boolean geode = shell >= 8;
                fl.add(new Finding(c.getPos().getStartX() + 8, c.getPos().getStartZ() + 8, ame, geode, budding > 0));
                if (!geode || !s.ameSkipGeode) {
                    for (BlockPos bp : pos) ml.add(new Mark(bp, geode ? 0xFF9CA3AF : 0xFFD946EF));
                }
            }
        }
        fl.sort(Comparator.comparingDouble(f -> (f.x() - p.getX()) * (f.x() - p.getX()) + (f.z() - p.getZ()) * (f.z() - p.getZ())));
        if (ml.size() > 400) ml = new ArrayList<>(ml.subList(0, 400));
        findings = fl;
        marks = ml;
    }
}
