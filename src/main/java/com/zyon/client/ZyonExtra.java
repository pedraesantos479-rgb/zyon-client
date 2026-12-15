package com.zyon.client;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Modulos extras: Surround, AutoTrap, AutoWeb, AutoWeapon, Spider, Parkour, Jesus, HoleESP, StashFinder, Notifier, LogoutSpots, AutoLog. */
public final class ZyonExtra {
    public record Stash(int x, int z, int count) {}
    public record Hole(BlockPos pos, int color) {}

    public static volatile List<Stash> stashes = new ArrayList<>();
    public static volatile List<Hole> holes = new ArrayList<>();
    public static final List<ZyonData.Waypoint> LOGOUTS = new ArrayList<>();

    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
    private static final Item[] WEAPONS = {Items.NETHERITE_SWORD, Items.DIAMOND_SWORD, Items.IRON_SWORD,
            Items.STONE_SWORD, Items.GOLDEN_SWORD, Items.WOODEN_SWORD, Items.NETHERITE_AXE, Items.DIAMOND_AXE,
            Items.IRON_AXE};

    private static int surroundTimer, trapTimer, webTimer, stashTimer, holeTimer, trackTimer;
    private static boolean parkJump;
    private static boolean primed;
    private static Set<String> prev = new HashSet<>();
    private static final Map<String, Vec3d> lastPos = new HashMap<>();

    private ZyonExtra() {}

    private static double sq(double v) { return v * v; }

    // ---------- sempre (mesmo com menu aberto) ----------

    public static void tickAlways(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (s.noWeather) {
            w.setRainGradient(0.0f);
            w.setThunderGradient(0.0f);
        }
        if (s.autoLog && p.getHealth() + p.getAbsorptionAmount() <= s.autoLogHealth) {
            s.autoLog = false;
            try {
                p.networkHandler.getConnection().disconnect(Text.literal("Zyon AutoLog: vida baixa"));
            } catch (Throwable ignored) {
            }
            return;
        }
        trackPlayers(mc, p, w, s);
        stashScan(p, w, s);
        holeScan(p, w, s);
    }

    private static void trackPlayers(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!(s.notifier || s.logoutSpots)) {
            lastPos.clear();
            prev = new HashSet<>();
            primed = false;
            return;
        }
        if (trackTimer-- > 0) return;
        trackTimer = 10;
        Set<String> now = new HashSet<>();
        for (PlayerEntity e : w.getPlayers()) {
            if (e == p) continue;
            String n = e.getName().getString();
            now.add(n);
            lastPos.put(n, new Vec3d(e.getX(), e.getY(), e.getZ()));
        }
        if (primed) {
            String dim = w.getRegistryKey().getValue().toString();
            for (String n : prev) {
                if (now.contains(n)) continue;
                boolean offline = mc.getNetworkHandler() != null && mc.getNetworkHandler().getPlayerListEntry(n) == null;
                Vec3d lp = lastPos.get(n);
                if (offline && lp != null && s.logoutSpots) {
                    LOGOUTS.add(new ZyonData.Waypoint("Saiu: " + n, dim, (int) lp.x, (int) lp.y, (int) lp.z));
                    if (LOGOUTS.size() > 12) LOGOUTS.remove(0);
                }
                if (s.notifier) ZyonData.say(n + (offline ? " saiu do servidor" : " saiu da visao"));
            }
            if (s.notifier) {
                for (String n : now) {
                    if (!prev.contains(n)) ZyonData.say(n + " entrou na visao");
                }
            }
        }
        prev = now;
        primed = true;
    }

    private static void stashScan(ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.stashFinder) {
            if (!stashes.isEmpty()) stashes = new ArrayList<>();
            return;
        }
        if (stashTimer-- > 0) return;
        stashTimer = 80;
        int r = Math.max(2, Math.min(8, s.stashRange));
        int pcx = p.getChunkPos().x;
        int pcz = p.getChunkPos().z;
        List<Stash> out = new ArrayList<>();
        for (int x = pcx - r; x <= pcx + r; x++) {
            for (int z = pcz - r; z <= pcz + r; z++) {
                WorldChunk c = w.getChunkManager().getWorldChunk(x, z);
                if (c == null) continue;
                int n = 0;
                for (BlockEntity be : c.getBlockEntities().values()) {
                    int k = ZyonEsp.classify(be);
                    if (k >= 0 && k <= 3) n++;
                }
                if (n >= s.stashMin) out.add(new Stash(c.getPos().getStartX() + 8, c.getPos().getStartZ() + 8, n));
            }
        }
        out.sort(Comparator.comparingInt((Stash st) -> -st.count()));
        stashes = out;
    }

    private static boolean resistant(BlockState st) {
        return st.isOf(Blocks.OBSIDIAN) || st.isOf(Blocks.BEDROCK) || st.isOf(Blocks.CRYING_OBSIDIAN)
                || st.isOf(Blocks.ENDER_CHEST) || st.isOf(Blocks.RESPAWN_ANCHOR);
    }

    private static void holeScan(ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.holeEsp) {
            if (!holes.isEmpty()) holes = new ArrayList<>();
            return;
        }
        if (holeTimer-- > 0) return;
        holeTimer = 20;
        int r = Math.max(3, Math.min(12, s.holeRange));
        BlockPos base = p.getBlockPos();
        List<Hole> out = new ArrayList<>();
        outer:
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -3; dy <= 3; dy++) {
                    BlockPos pos = base.add(dx, dy, dz);
                    if (!w.getBlockState(pos).isAir() || !w.getBlockState(pos.up()).isAir()) continue;
                    BlockState floor = w.getBlockState(pos.down());
                    if (!resistant(floor)) continue;
                    int bed = floor.isOf(Blocks.BEDROCK) ? 1 : 0;
                    boolean ok = true;
                    for (Direction d : SIDES) {
                        BlockState n = w.getBlockState(pos.offset(d));
                        if (!resistant(n)) {
                            ok = false;
                            break;
                        }
                        if (n.isOf(Blocks.BEDROCK)) bed++;
                    }
                    if (!ok) continue;
                    out.add(new Hole(pos, bed == 5 ? 0xFF34D399 : 0xFFF97316));
                    if (out.size() >= 120) break outer;
                }
            }
        }
        holes = out;
    }

    // ---------- so com o jogo livre (sem menu) ----------

    public static void tickActive(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        surround(mc, p, w, s);
        autoTrap(mc, p, w, s);
        autoWeb(mc, p, w, s);
        autoWeapon(mc, p, s);
        movement(mc, p, w, s);
    }

    private static boolean free(ClientWorld w, BlockPos pos) {
        return w.getBlockState(pos).isAir() && w.getOtherEntities((Entity) null, new Box(pos)).isEmpty();
    }

    private static boolean reach(ClientPlayerEntity p, BlockPos pos) {
        return Math.sqrt(sq(pos.getX() + 0.5 - p.getX()) + sq(pos.getY() + 0.5 - p.getEyeY())
                + sq(pos.getZ() + 0.5 - p.getZ())) <= 4.5;
    }

    /** Obsidian em volta dos seus pes. */
    private static void surround(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.surround || surroundTimer-- > 0) return;
        surroundTimer = 1;
        int slot = ZyonModules.findHotbar(p, Items.OBSIDIAN);
        if (slot < 0) return;
        BlockPos feet = p.getBlockPos();
        for (Direction d : SIDES) {
            BlockPos pos = feet.offset(d);
            if (!free(w, pos)) continue;
            if (ZyonModules.placeBlock(mc, p, w, pos, slot, true)) return;
        }
    }

    /** Prende o alvo: obsidian nos lados dos pes, da cabeca e em cima. */
    private static void autoTrap(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.autoTrap || trapTimer-- > 0) return;
        trapTimer = 2;
        int slot = ZyonModules.findHotbar(p, Items.OBSIDIAN);
        if (slot < 0) return;
        PlayerEntity t = ZyonModules.nearestEnemy(p, w, 6);
        if (t == null) return;
        BlockPos b = t.getBlockPos();
        BlockPos[] order = {b.north(), b.south(), b.east(), b.west(),
                b.north().up(), b.south().up(), b.east().up(), b.west().up(), b.up(2)};
        for (BlockPos pos : order) {
            if (!free(w, pos) || !reach(p, pos)) continue;
            if (ZyonModules.placeBlock(mc, p, w, pos, slot, true)) return;
        }
    }

    /** Coloca teia nos pes do alvo. */
    private static void autoWeb(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.autoWeb || webTimer-- > 0) return;
        webTimer = 3;
        int slot = ZyonModules.findHotbar(p, Items.COBWEB);
        if (slot < 0) return;
        PlayerEntity t = ZyonModules.nearestEnemy(p, w, 5);
        if (t == null) return;
        BlockPos pos = t.getBlockPos();
        if (w.getBlockState(pos).isAir() && reach(p, pos)) ZyonModules.placeBlock(mc, p, w, pos, slot, true);
    }

    /** Segura a melhor espada/machado ao bater em alguem. */
    private static void autoWeapon(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.autoWeapon || !mc.options.attackKey.isPressed()) return;
        if (!(mc.targetedEntity instanceof LivingEntity)) return;
        for (Item it : WEAPONS) {
            int sl = ZyonModules.findHotbar(p, it);
            if (sl >= 0) {
                ZyonModules.selectSlot(p, sl);
                return;
            }
        }
    }

    private static void movement(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (parkJump) {
            mc.options.jumpKey.setPressed(false);
            parkJump = false;
        }
        // Spider: sobe parede encostando e andando pra frente
        if (s.spider && p.horizontalCollision && mc.options.forwardKey.isPressed()) {
            Vec3d v = p.getVelocity();
            p.setVelocity(v.x, 0.2, v.z);
        }
        // Jesus: boia na agua
        if (s.jesus && p.isTouchingWater() && !mc.options.sneakKey.isPressed()) {
            Vec3d v = p.getVelocity();
            p.setVelocity(v.x, Math.max(v.y, 0.1), v.z);
        }
        // Parkour: pula sozinho na borda
        if (s.parkour && p.isOnGround() && mc.options.forwardKey.isPressed() && !mc.options.sneakKey.isPressed()) {
            double yaw = Math.toRadians(p.getYaw());
            BlockPos ahead = new BlockPos(MathHelper.floor(p.getX() - Math.sin(yaw) * 0.6),
                    MathHelper.floor(p.getY() - 1.0), MathHelper.floor(p.getZ() + Math.cos(yaw) * 0.6));
            if (w.getBlockState(ahead).isAir() && w.getBlockState(ahead.down()).isAir()) {
                mc.options.jumpKey.setPressed(true);
                parkJump = true;
            }
        }
    }
}
