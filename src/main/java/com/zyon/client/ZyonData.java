package com.zyon.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

/** Arquivos do cliente: configuracoes, perfis, amigos e waypoints (pasta config/zyon). */
public final class ZyonData {
    public record Waypoint(String name, String dim, int x, int y, int z) {}

    public static final Set<String> FRIENDS = new LinkedHashSet<>();
    public static final List<Waypoint> WAYPOINTS = new ArrayList<>();
    public static Waypoint death;

    private ZyonData() {}

    static Path dir() {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("zyon");
        try {
            Files.createDirectories(d);
        } catch (IOException ignored) {
        }
        return d;
    }

    public static void say(String msg) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.sendMessage(Text.literal("[Zyon] " + msg), false);
    }

    public static boolean isFriend(Entity e) {
        return ZyonClient.SETTINGS.friendsProtected && e instanceof PlayerEntity
                && FRIENDS.contains(e.getName().getString().toLowerCase(Locale.ROOT));
    }

    // ---------- configuracoes / perfis ----------

    public static void saveSettings(String name) {
        DiscoverySettings s = ZyonClient.SETTINGS;
        Properties pr = new Properties();
        for (Field f : DiscoverySettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            try {
                Object v = f.get(s);
                if (v != null) pr.setProperty(f.getName(), String.valueOf(v));
            } catch (IllegalAccessException ignored) {
            }
        }
        try (OutputStream o = Files.newOutputStream(dir().resolve(name + ".properties"))) {
            pr.store(o, "Zyon Client");
        } catch (IOException ignored) {
        }
    }

    public static boolean loadSettings(String name) {
        Path p = dir().resolve(name + ".properties");
        if (!Files.exists(p)) return false;
        Properties pr = new Properties();
        try (InputStream i = Files.newInputStream(p)) {
            pr.load(i);
        } catch (IOException e) {
            return false;
        }
        DiscoverySettings s = ZyonClient.SETTINGS;
        for (Field f : DiscoverySettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            String v = pr.getProperty(f.getName());
            if (v == null) continue;
            try {
                Class<?> t = f.getType();
                if (t == boolean.class) f.setBoolean(s, Boolean.parseBoolean(v.trim()));
                else if (t == int.class) f.setInt(s, Integer.parseInt(v.trim()));
                else if (t.isEnum()) {
                    for (Object c : t.getEnumConstants()) {
                        if (c.toString().equals(v.trim())) f.set(s, c);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        s.freecam = false;   // nunca comeca ligada
        return true;
    }

    public static void resetSettings() {
        DiscoverySettings fresh = new DiscoverySettings();
        DiscoverySettings s = ZyonClient.SETTINGS;
        for (Field f : DiscoverySettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            try {
                f.set(s, f.get(fresh));
            } catch (IllegalAccessException ignored) {
            }
        }
        saveSettings("current");
    }

    // ---------- amigos e waypoints ----------

    public static void saveLists() {
        try {
            Files.write(dir().resolve("friends.txt"), new ArrayList<>(FRIENDS), StandardCharsets.UTF_8);
            List<String> lines = new ArrayList<>();
            for (Waypoint w : WAYPOINTS) {
                lines.add(w.name() + "|" + w.dim() + "|" + w.x() + "|" + w.y() + "|" + w.z());
            }
            if (death != null) {
                lines.add("!death|" + death.dim() + "|" + death.x() + "|" + death.y() + "|" + death.z());
            }
            Files.write(dir().resolve("waypoints.txt"), lines, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public static void loadLists() {
        try {
            Path pf = dir().resolve("friends.txt");
            if (Files.exists(pf)) {
                for (String l : Files.readAllLines(pf, StandardCharsets.UTF_8)) {
                    if (!l.isBlank()) FRIENDS.add(l.trim().toLowerCase(Locale.ROOT));
                }
            }
            Path pw = dir().resolve("waypoints.txt");
            if (Files.exists(pw)) {
                for (String l : Files.readAllLines(pw, StandardCharsets.UTF_8)) {
                    String[] a = l.split("\\|");
                    if (a.length != 5) continue;
                    Waypoint w = new Waypoint(a[0], a[1], Integer.parseInt(a[2].trim()),
                            Integer.parseInt(a[3].trim()), Integer.parseInt(a[4].trim()));
                    if (a[0].equals("!death")) death = new Waypoint("Morte", w.dim(), w.x(), w.y(), w.z());
                    else WAYPOINTS.add(w);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void loadAll() {
        loadSettings("current");
        loadLists();
        ZyonBinds.load();
    }

    public static void saveAll() {
        saveSettings("current");
        saveLists();
        ZyonBinds.save();
    }
}
