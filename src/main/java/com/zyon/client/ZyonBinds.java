package com.zyon.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Teclas de atalho para ligar/desligar modulos sem abrir o painel.
 * Defina a tecla em Opcoes > Controles > procure "Zyon-...". Sem tecla ate voce escolher.
 */
public final class ZyonBinds {
    private record Bind(String label, String field, KeyBinding kb) {}

    private static final List<Bind> BINDS = new ArrayList<>();
    private static final KeyBinding[] EXTRA = new KeyBinding[8];
    public static final String[] EXTRA_FIELD = new String[8];

    private static final String[][] DEFAULTS = {
            {"KillAura", "killAura"}, {"Auto Crystal", "autoCrystal"}, {"CPvP Tudo-em-1", "cpvpAll"},
            {"Auto Obsidian", "autoObsidian"}, {"Auto Totem", "autoTotem"}, {"Freecam", "freecam"},
            {"Nuker", "nuker"}, {"Auto Bridge", "autoBridge"}, {"Fly", "fly"}, {"Fullbright", "fullbright"},
            {"X-Ray", "xray"}, {"ESP Jogadores", "playerEsp"}, {"Tracers", "tracers"},
            {"Auto Sprint", "autoSprint"}, {"Safe Walk", "safeWalk"}, {"NoFall", "noFall"},
            {"Auto Walk", "autoWalk"}, {"Auto Build", "schemBuild"}, {"Detector Ametista", "ameDetect"},
            {"TriggerBot", "triggerBot"}, {"Aim Assist", "aimAssist"}, {"Auto Armor", "autoArmor"},
            {"Chest Stealer", "chestStealer"}, {"Zoom", "zoom"},
            {"Surround", "surround"}, {"Auto Trap", "autoTrap"}, {"Auto Web", "autoWeb"},
            {"Auto Weapon", "autoWeapon"}, {"Spider", "spider"}, {"Parkour", "parkour"}, {"Jesus", "jesus"},
            {"Hole ESP", "holeEsp"}, {"Stash Finder", "stashFinder"}, {"Notifier", "notifier"},
            {"Auto Eat", "autoEat"}, {"Auto Gapple", "autoGapple"}, {"Auto Tool", "autoTool"},
            {"Fast Place", "fastPlace"}, {"Anti AFK", "antiAfk"}, {"Mace helper", "maceHelper"},
            {"Trajetoria", "trajectories"}, {"Rastro", "breadcrumbs"}, {"ESP Entidades", "entityEsp"},
            {"ESP Itens", "itemEsp"}, {"ESP Baus", "chestEsp"}, {"Hitbox", "hitboxViz"}, {"Name Tags", "nameTags"}
    };

    public static List<String[]> modules() {
        List<String[]> l = new ArrayList<>();
        for (String[] d : DEFAULTS) l.add(d);
        return l;
    }

    /** Liga/desliga um modulo pelo nome do campo (sem mensagem). */
    public static void flip(String field) {
        try {
            Field f = DiscoverySettings.class.getField(field);
            f.setBoolean(ZyonClient.SETTINGS, !f.getBoolean(ZyonClient.SETTINGS));
        } catch (Exception ignored) {
        }
    }

    private ZyonBinds() {}

    private static KeyBinding reg(String label) {
        String key = "Zyon-" + label.replace(' ', '-');
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(
                key, InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, KeyBinding.Category.MISC));
    }

    public static void register() {
        for (String[] d : DEFAULTS) BINDS.add(new Bind(d[0], d[1], reg(d[0])));
        for (int i = 0; i < EXTRA.length; i++) EXTRA[i] = reg("Atalho-extra-" + (i + 1));
    }

    public static List<String> moduleNames() {
        List<String> out = new ArrayList<>();
        for (Field f : DiscoverySettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            if (f.getType() == boolean.class) out.add(f.getName());
        }
        return out;
    }

    private static void toggle(MinecraftClient mc, String field, String label) {
        try {
            Field f = DiscoverySettings.class.getField(field);
            boolean v = !f.getBoolean(ZyonClient.SETTINGS);
            f.setBoolean(ZyonClient.SETTINGS, v);
            if (mc.player != null) {
                mc.player.sendMessage(Text.literal("Zyon: " + label + (v ? " LIGADO" : " desligado")), true);
            }
        } catch (Exception ignored) {
        }
    }

    public static void tick(MinecraftClient mc) {
        for (Bind b : BINDS) {
            while (b.kb().wasPressed()) toggle(mc, b.field(), b.label());
        }
        for (int i = 0; i < EXTRA.length; i++) {
            while (EXTRA[i] != null && EXTRA[i].wasPressed()) {
                if (EXTRA_FIELD[i] != null) toggle(mc, EXTRA_FIELD[i], EXTRA_FIELD[i]);
            }
        }
    }

    public static void setExtra(int slot, String field) {
        if (slot < 0 || slot >= EXTRA_FIELD.length) return;
        EXTRA_FIELD[slot] = field;
        save();
    }

    // ---------- arquivo ----------

    public static void save() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < EXTRA_FIELD.length; i++) {
            if (EXTRA_FIELD[i] != null) lines.add(i + "=" + EXTRA_FIELD[i]);
        }
        try {
            Files.write(ZyonData.dir().resolve("binds.txt"), lines, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public static void load() {
        Path p = ZyonData.dir().resolve("binds.txt");
        if (!Files.exists(p)) return;
        try {
            for (String l : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                String[] a = l.split("=");
                if (a.length != 2) continue;
                int i = Integer.parseInt(a[0].trim());
                if (i >= 0 && i < EXTRA_FIELD.length) EXTRA_FIELD[i] = a[1].trim();
            }
        } catch (Exception ignored) {
        }
    }
}
