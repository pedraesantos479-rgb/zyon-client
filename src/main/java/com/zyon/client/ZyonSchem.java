package com.zyon.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Auto Litematica: carrega .litematic / .schem / .nbt de config/zyon/schematics e constroi sozinho.
 * Sobrevivencia: usa os itens do inventario. Criativo: pega os itens sozinho.
 * Obs.: so o TIPO do bloco e copiado (direcao de escadas, portas etc. nao).
 */
public final class ZyonSchem {
    public static String name;
    public static BlockPos origin;
    public static int total;
    public static volatile List<BlockPos> ghost = new ArrayList<>();
    private static String lastMissing = "";
    private static String state = "-";

    private static int[] ex = new int[0], ey = new int[0], ez = new int[0];
    private static short[] es = new short[0];
    private static Block[] pal = new Block[0];
    private static Map<Long, int[]> cells = new HashMap<>();
    private static boolean[] done = new boolean[0];
    private static int doneCount, scanPtr, timer, ghostTimer;

    private ZyonSchem() {}

    // ---------- arquivos ----------

    static Path schemDir() {
        Path d = ZyonData.dir().resolve("schematics");
        try {
            Files.createDirectories(d);
        } catch (IOException ignored) {
        }
        return d;
    }

    public static List<String> listFiles() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> st = Files.list(schemDir())) {
            st.forEach(p -> {
                String n = p.getFileName().toString();
                String l = n.toLowerCase(Locale.ROOT);
                if (l.endsWith(".litematic") || l.endsWith(".schem") || l.endsWith(".nbt")) out.add(n);
            });
        } catch (IOException ignored) {
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static String load(String key) {
        List<String> files = listFiles();
        String file = null;
        try {
            int i = Integer.parseInt(key.trim()) - 1;
            if (i >= 0 && i < files.size()) file = files.get(i);
        } catch (NumberFormatException ignored) {
        }
        if (file == null) {
            for (String f : files) {
                if (f.equalsIgnoreCase(key) || f.toLowerCase(Locale.ROOT).startsWith(key.toLowerCase(Locale.ROOT))) {
                    file = f;
                    break;
                }
            }
        }
        if (file == null) return "Arquivo nao encontrado. Use .schem list";
        try {
            parse(schemDir().resolve(file), file);
            return "Carregado " + file + " (" + total + " blocos). Fique onde quer a origem e use .schem pos";
        } catch (Exception e) {
            return "Erro ao ler " + file + ": " + e.getMessage();
        }
    }

    public static String loadNext() {
        List<String> files = listFiles();
        if (files.isEmpty()) return "Pasta vazia: " + schemDir();
        int i = name == null ? -1 : files.indexOf(name);
        return load(files.get((i + 1) % files.size()));
    }

    public static void setOrigin(BlockPos pos) {
        origin = pos;
        scanPtr = 0;
    }

    public static void clear() {
        name = null;
        origin = null;
        total = 0;
        ex = new int[0];
        ey = new int[0];
        ez = new int[0];
        es = new short[0];
        cells = new HashMap<>();
        done = new boolean[0];
        doneCount = 0;
        ghost = new ArrayList<>();
        lastMissing = "";
        state = "-";
    }

    public static String statusLine() {
        if (total == 0) return "sem arquivo (.schem list)";
        if (origin == null) return "defina a origem (.schem pos)";
        String s = doneCount + "/" + total + " " + state;
        if (!lastMissing.isEmpty()) s += " | falta: " + lastMissing;
        return s;
    }

    public static String originText() {
        return origin == null ? "nao definida" : origin.getX() + "," + origin.getY() + "," + origin.getZ();
    }

    // ---------- leitura de NBT (sem depender das classes do jogo) ----------

    private static final class Nbt {
        static Map<String, Object> readRoot(InputStream raw) throws IOException {
            DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)));
            int t = in.readUnsignedByte();
            if (t != 10) throw new IOException("arquivo invalido");
            in.readUTF();
            return map(payload(in, 10));
        }

        static Object payload(DataInputStream in, int t) throws IOException {
            switch (t) {
                case 1: return in.readByte();
                case 2: return in.readShort();
                case 3: return in.readInt();
                case 4: return in.readLong();
                case 5: return in.readFloat();
                case 6: return in.readDouble();
                case 7: {
                    byte[] a = new byte[in.readInt()];
                    in.readFully(a);
                    return a;
                }
                case 8: return in.readUTF();
                case 9: {
                    int et = in.readUnsignedByte();
                    int n = in.readInt();
                    List<Object> l = new ArrayList<>(Math.max(0, n));
                    for (int i = 0; i < n; i++) l.add(payload(in, et));
                    return l;
                }
                case 10: {
                    Map<String, Object> m = new LinkedHashMap<>();
                    while (true) {
                        int ct = in.readUnsignedByte();
                        if (ct == 0) break;
                        String k = in.readUTF();
                        m.put(k, payload(in, ct));
                    }
                    return m;
                }
                case 11: {
                    int[] a = new int[in.readInt()];
                    for (int i = 0; i < a.length; i++) a[i] = in.readInt();
                    return a;
                }
                case 12: {
                    long[] a = new long[in.readInt()];
                    for (int i = 0; i < a.length; i++) a[i] = in.readLong();
                    return a;
                }
                default: throw new IOException("tag desconhecida " + t);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) { return (Map<String, Object>) o; }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object o) { return (List<Object>) o; }

    private static int geti(Map<String, Object> m, String k) { return ((Number) m.get(k)).intValue(); }

    // ---------- carregar ----------

    private static final class Buf {
        int[] x = new int[4096], y = new int[4096], z = new int[4096];
        short[] s = new short[4096];
        int n;

        void add(int px, int py, int pz, int st) {
            if (n == x.length) {
                int c = n * 2;
                x = java.util.Arrays.copyOf(x, c);
                y = java.util.Arrays.copyOf(y, c);
                z = java.util.Arrays.copyOf(z, c);
                s = java.util.Arrays.copyOf(s, c);
            }
            x[n] = px;
            y[n] = py;
            z[n] = pz;
            s[n] = (short) st;
            n++;
        }
    }

    private static final List<Block> palList = new ArrayList<>();
    private static final Map<String, Integer> palIdx = new HashMap<>();

    /** Nome do bloco -> indice na paleta (-1 = ignorar: ar, sem item, desconhecido). */
    private static int palFor(String raw) {
        if (raw == null) return -1;
        int br = raw.indexOf('[');
        String nm = br >= 0 ? raw.substring(0, br) : raw;
        Integer have = palIdx.get(nm);
        if (have != null) return have;
        int idx = -1;
        Identifier id = Identifier.tryParse(nm);
        if (id != null) {
            Block b = Registries.BLOCK.get(id);
            if (!b.getDefaultState().isAir() && b.asItem() != Items.AIR && palList.size() < 30000) {
                palList.add(b);
                idx = palList.size() - 1;
            }
        }
        palIdx.put(nm, idx);
        return idx;
    }

    private static void parse(Path path, String file) throws Exception {
        Map<String, Object> root;
        try (InputStream in = Files.newInputStream(path)) {
            root = Nbt.readRoot(in);
        }
        palList.clear();
        palIdx.clear();
        Buf buf = new Buf();
        String l = file.toLowerCase(Locale.ROOT);
        if (l.endsWith(".litematic")) parseLitematic(root, buf);
        else if (l.endsWith(".schem")) parseSponge(root, buf);
        else parseStructure(root, buf);
        if (buf.n == 0) throw new IOException("nenhum bloco construivel");

        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        for (int i = 0; i < buf.n; i++) {
            minX = Math.min(minX, buf.x[i]);
            minY = Math.min(minY, buf.y[i]);
            minZ = Math.min(minZ, buf.z[i]);
        }
        ex = new int[buf.n];
        ey = new int[buf.n];
        ez = new int[buf.n];
        es = new short[buf.n];
        for (int i = 0; i < buf.n; i++) {
            ex[i] = buf.x[i] - minX;
            ey[i] = buf.y[i] - minY;
            ez[i] = buf.z[i] - minZ;
            es[i] = buf.s[i];
        }
        pal = palList.toArray(new Block[0]);
        total = buf.n;
        name = file;
        origin = null;
        done = new boolean[total];
        doneCount = 0;
        scanPtr = 0;
        ghost = new ArrayList<>();
        lastMissing = "";

        Map<Long, List<Integer>> tmp = new HashMap<>();
        for (int i = 0; i < total; i++) {
            tmp.computeIfAbsent(cellKey(ex[i] >> 3, ey[i] >> 3, ez[i] >> 3), k -> new ArrayList<>()).add(i);
        }
        cells = new HashMap<>();
        for (Map.Entry<Long, List<Integer>> e : tmp.entrySet()) {
            int[] a = new int[e.getValue().size()];
            for (int i = 0; i < a.length; i++) a[i] = e.getValue().get(i);
            cells.put(e.getKey(), a);
        }
    }

    private static long cellKey(int cx, int cy, int cz) {
        return ((long) (cx & 0x1FFFFF) << 42) | ((long) (cy & 0x1FFFFF) << 21) | (long) (cz & 0x1FFFFF);
    }

    private static void parseLitematic(Map<String, Object> root, Buf buf) {
        Map<String, Object> regions = map(root.get("Regions"));
        for (Object ro : regions.values()) {
            Map<String, Object> r = map(ro);
            Map<String, Object> pos = map(r.get("Position"));
            Map<String, Object> size = map(r.get("Size"));
            int sx = geti(size, "x"), sy = geti(size, "y"), sz = geti(size, "z");
            int px = geti(pos, "x"), py = geti(pos, "y"), pz = geti(pos, "z");
            int ax = Math.abs(sx), ay = Math.abs(sy), az = Math.abs(sz);
            int mx = sx < 0 ? px + sx + 1 : px;
            int my = sy < 0 ? py + sy + 1 : py;
            int mz = sz < 0 ? pz + sz + 1 : pz;
            List<Object> pl = list(r.get("BlockStatePalette"));
            int[] mp = new int[pl.size()];
            for (int i = 0; i < mp.length; i++) mp[i] = palFor((String) map(pl.get(i)).get("Name"));
            long[] states = (long[]) r.get("BlockStates");
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, pl.size() - 1)));
            long mask = (1L << bits) - 1L;
            long count = (long) ax * ay * az;
            for (long idx = 0; idx < count; idx++) {
                long startBit = idx * bits;
                int sl = (int) (startBit >>> 6);
                int off = (int) (startBit & 63);
                if (sl >= states.length) break;
                long v = states[sl] >>> off;
                if (off + bits > 64 && sl + 1 < states.length) v |= states[sl + 1] << (64 - off);
                int pi = (int) (v & mask);
                if (pi >= mp.length || mp[pi] < 0) continue;
                int x = (int) (idx % ax);
                int z = (int) ((idx / ax) % az);
                int y = (int) (idx / ((long) ax * az));
                buf.add(mx + x, my + y, mz + z, mp[pi]);
            }
        }
    }

    private static void parseSponge(Map<String, Object> root, Buf buf) {
        Map<String, Object> sc = root.containsKey("Schematic") ? map(root.get("Schematic")) : root;
        int w = ((Number) sc.get("Width")).intValue();
        int h = ((Number) sc.get("Height")).intValue();
        int len = ((Number) sc.get("Length")).intValue();
        Map<String, Object> src = sc.containsKey("Blocks") ? map(sc.get("Blocks")) : sc;
        Map<String, Object> palMap = map(src.get("Palette"));
        byte[] data = (byte[]) (src.containsKey("Data") ? src.get("Data") : src.get("BlockData"));
        Map<Integer, Integer> idToState = new HashMap<>();
        for (Map.Entry<String, Object> e : palMap.entrySet()) {
            idToState.put(((Number) e.getValue()).intValue(), palFor(e.getKey()));
        }
        int idx = 0;
        int pos = 0;
        long cap = (long) w * h * len;
        while (pos < data.length && idx < cap) {
            int value = 0;
            int shift = 0;
            while (pos < data.length) {
                int b = data[pos++] & 0xFF;
                value |= (b & 0x7F) << shift;
                if ((b & 0x80) == 0) break;
                shift += 7;
            }
            Integer st = idToState.get(value);
            if (st != null && st >= 0) {
                int x = idx % w;
                int z = (idx / w) % len;
                int y = idx / (w * len);
                buf.add(x, y, z, st);
            }
            idx++;
        }
    }

    private static void parseStructure(Map<String, Object> root, Buf buf) {
        List<Object> pl = list(root.get("palette"));
        int[] mp = new int[pl.size()];
        for (int i = 0; i < mp.length; i++) mp[i] = palFor((String) map(pl.get(i)).get("Name"));
        for (Object bo : list(root.get("blocks"))) {
            Map<String, Object> b = map(bo);
            List<Object> pp = list(b.get("pos"));
            int st = geti(b, "state");
            if (st < 0 || st >= mp.length || mp[st] < 0) continue;
            buf.add(((Number) pp.get(0)).intValue(), ((Number) pp.get(1)).intValue(),
                    ((Number) pp.get(2)).intValue(), mp[st]);
        }
    }

    // ---------- construcao ----------

    private static void progressSlice(ClientWorld w) {
        int n = Math.min(3000, total);
        for (int k = 0; k < n; k++) {
            int i = scanPtr;
            scanPtr = (scanPtr + 1) % total;
            BlockPos pos = origin.add(ex[i], ey[i], ez[i]);
            if (!w.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
            boolean m = w.getBlockState(pos).getBlock() == pal[es[i]];
            if (m != done[i]) {
                done[i] = m;
                doneCount += m ? 1 : -1;
            }
        }
    }

    /** Blocos que faltam perto do jogador, do mais perto pro mais longe. */
    private static List<Integer> nearMissing(ClientWorld w, ClientPlayerEntity p, double range, int max) {
        double px = p.getX() - origin.getX();
        double py = p.getEyeY() - origin.getY();
        double pz = p.getZ() - origin.getZ();
        int r = (int) Math.ceil(range) + 1;
        int cx0 = ((int) Math.floor(px) - r) >> 3, cx1 = ((int) Math.floor(px) + r) >> 3;
        int cy0 = ((int) Math.floor(py) - r) >> 3, cy1 = ((int) Math.floor(py) + r) >> 3;
        int cz0 = ((int) Math.floor(pz) - r) >> 3, cz1 = ((int) Math.floor(pz) + r) >> 3;
        List<Integer> out = new ArrayList<>();
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cy = cy0; cy <= cy1; cy++) {
                for (int cz = cz0; cz <= cz1; cz++) {
                    int[] arr = cells.get(cellKey(cx, cy, cz));
                    if (arr == null) continue;
                    for (int i : arr) {
                        double dx = ex[i] + 0.5 - px, dy = ey[i] + 0.5 - py, dz = ez[i] + 0.5 - pz;
                        if (dx * dx + dy * dy + dz * dz > range * range) continue;
                        BlockPos pos = origin.add(ex[i], ey[i], ez[i]);
                        if (w.getBlockState(pos).getBlock() == pal[es[i]]) {
                            if (!done[i]) {
                                done[i] = true;
                                doneCount++;
                            }
                            continue;
                        }
                        out.add(i);
                        if (out.size() >= max * 4) break;
                    }
                }
            }
        }
        final double fpx = px, fpy = py, fpz = pz;
        out.sort(Comparator.comparingDouble(i -> sq(ex[i] + 0.5 - fpx) + sq(ey[i] + 0.5 - fpy) + sq(ez[i] + 0.5 - fpz)));
        if (out.size() > max) return new ArrayList<>(out.subList(0, max));
        return out;
    }

    private static double sq(double v) { return v * v; }

    private static int freeHotbarSlot(ClientPlayerEntity p) {
        for (int i = 0; i < 9; i++) {
            if (p.getInventory().getStack(i).isEmpty()) return i;
        }
        return 8;
    }

    /** Traz o item para a hotbar (do inventario ou, no criativo, do nada). Retorna false se nao tem. */
    private static boolean fetchItem(MinecraftClient mc, ClientPlayerEntity p, Item item, DiscoverySettings s) {
        int hs = freeHotbarSlot(p);
        for (int i = 9; i < 36; i++) {
            if (p.getInventory().getStack(i).isOf(item)) {
                mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, i, hs, SlotActionType.SWAP, p);
                return true;
            }
        }
        if (p.isCreative() && s.schemCreativeGive) {
            ItemStack st = new ItemStack(item, 64);
            mc.interactionManager.clickCreativeStack(st, 36 + hs);
            p.playerScreenHandler.getSlot(36 + hs).setStack(st.copy());
            return true;
        }
        return false;
    }

    public static void tick(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (total == 0 || origin == null) {
            if (!ghost.isEmpty()) ghost = new ArrayList<>();
            return;
        }
        progressSlice(w);

        if (s.schemGhost) {
            if (ghostTimer-- <= 0) {
                ghostTimer = 10;
                List<BlockPos> g = new ArrayList<>();
                for (int i : nearMissing(w, p, 24.0, 250)) g.add(origin.add(ex[i], ey[i], ez[i]));
                ghost = g;
            }
        } else if (!ghost.isEmpty()) {
            ghost = new ArrayList<>();
        }

        if (!s.schemBuild) {
            state = "parado";
            return;
        }
        if (mc.currentScreen != null || mc.interactionManager == null) return;
        if (timer-- > 0) return;
        timer = ZyonModules.delayTicks(s.schemSpeed);
        int perTick = 1 + (s.schemSpeed - 1) / 3;
        double reach = Math.min(Math.max(s.schemRange, 2), 5);

        List<Integer> cands = nearMissing(w, p, reach, 60);
        cands.sort(Comparator.comparingInt((Integer i) -> ey[i]));   // de baixo pra cima

        int placed = 0;
        boolean rotated = false;
        Set<String> missing = new LinkedHashSet<>();
        int prevSlot = p.getInventory().getSelectedSlot();
        for (int i : cands) {
            if (placed >= perTick) break;
            Block want = pal[es[i]];
            Item item = want.asItem();
            BlockPos pos = origin.add(ex[i], ey[i], ez[i]);
            BlockState cur = w.getBlockState(pos);
            if (!(cur.isAir() || cur.isReplaceable())) continue;
            if (!w.getOtherEntities((Entity) null, new Box(pos)).isEmpty()) continue;

            BlockPos n = null;
            Direction face = null;
            for (Direction d : Direction.values()) {
                BlockPos nb = pos.offset(d);
                if (w.getBlockState(nb).isSolidBlock(w, nb)) {
                    n = nb;
                    face = d.getOpposite();
                    break;
                }
            }
            if (n == null) continue;

            int slot = ZyonModules.findHotbar(p, item);
            if (slot < 0) {
                if (fetchItem(mc, p, item, s)) break;      // espera o proximo tick
                missing.add(item.getName().getString());
                continue;
            }
            ZyonModules.selectSlot(p, slot);
            Vec3d hit = Vec3d.ofCenter(n).add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5, face.getOffsetZ() * 0.5);
            ZyonModules.rotateTo(p, s, hit);
            rotated = true;
            mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, new BlockHitResult(hit, face, n, false));
            p.swingHand(Hand.MAIN_HAND);
            placed++;
        }
        if (rotated) ZyonModules.rotateBack(p, s);
        if (placed > 0) ZyonModules.selectSlot(p, prevSlot);

        if (placed > 0) state = "construindo";
        else if (!missing.isEmpty()) state = "sem itens";
        else if (cands.isEmpty()) state = "nada ao alcance (ande ate la)";
        else state = "sem apoio ao alcance";
        lastMissing = missing.isEmpty() ? "" : String.join(", ", missing);
    }
}
