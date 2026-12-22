package com.zyon.client;

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Comandos no chat que comecam com ponto: .help .toggle .set .list .friend .wp .profile .save */
public final class ZyonCommands {
    /** Pedido para abrir o menu (o chat fecha depois de enviar, entao abrimos no proximo tick). */
    public static boolean openRequest;

    private ZyonCommands() {}

    public static void register() {
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!message.startsWith(".") || message.startsWith("..")) return true;
            try {
                handle(message.substring(1).trim());
            } catch (Exception e) {
                ZyonData.say("Erro no comando: " + e.getMessage());
            }
            return false;
        });
    }

    private static Field find(String name) {
        String n = name.toLowerCase(Locale.ROOT).replace("_", "");
        for (Field f : DiscoverySettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            if (f.getName().toLowerCase(Locale.ROOT).equals(n)) return f;
        }
        return null;
    }

    private static void handle(String line) throws Exception {
        String[] a = line.split("\\s+");
        if (a.length == 0 || a[0].isEmpty()) {
            help();
            return;
        }
        DiscoverySettings s = ZyonClient.SETTINGS;
        MinecraftClient mc = MinecraftClient.getInstance();
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "gui", "menu", "abrir" -> openRequest = true;
            case "help" -> help();
            case "list" -> {
                List<String> names = new ArrayList<>();
                for (Field f : DiscoverySettings.class.getFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType() == boolean.class) names.add(f.getName());
                }
                ZyonData.say("Modulos (.toggle nome): " + String.join(", ", names));
            }
            case "toggle", "t" -> {
                Field f = a.length > 1 ? find(a[1]) : null;
                if (f == null || f.getType() != boolean.class) {
                    ZyonData.say("Nao achei esse modulo. Use .list");
                    return;
                }
                boolean v = !f.getBoolean(s);
                f.setBoolean(s, v);
                ZyonData.say(f.getName() + (v ? " ligado" : " desligado"));
            }
            case "set" -> {
                Field f = a.length > 2 ? find(a[1]) : null;
                if (f == null || f.getType() != int.class) {
                    ZyonData.say("Use: .set campo numero (ex: .set nukerRange 5)");
                    return;
                }
                f.setInt(s, Integer.parseInt(a[2]));
                ZyonData.say(f.getName() + " = " + a[2]);
            }
            case "save" -> {
                ZyonData.saveAll();
                ZyonData.say("Tudo salvo.");
            }
            case "profile", "perfil" -> {
                if (a.length < 3) {
                    ZyonData.say("Use: .profile save 1  |  .profile load 1");
                    return;
                }
                String name = "perfil" + a[2];
                if (a[1].equalsIgnoreCase("save")) {
                    ZyonData.saveSettings(name);
                    ZyonData.say("Perfil " + a[2] + " salvo.");
                } else {
                    ZyonData.say(ZyonData.loadSettings(name) ? "Perfil " + a[2] + " carregado." : "Perfil vazio.");
                }
            }
            case "friend", "amigo" -> {
                if (a.length < 2 || a[1].equalsIgnoreCase("list")) {
                    ZyonData.say("Amigos: " + (ZyonData.FRIENDS.isEmpty() ? "(nenhum)" : String.join(", ", ZyonData.FRIENDS)));
                    return;
                }
                if (a.length < 3) {
                    ZyonData.say("Use: .friend add nome | .friend del nome | .friend list");
                    return;
                }
                String n = a[2].toLowerCase(Locale.ROOT);
                if (a[1].equalsIgnoreCase("add")) {
                    ZyonData.FRIENDS.add(n);
                    ZyonData.say(a[2] + " agora e amigo.");
                } else {
                    ZyonData.FRIENDS.remove(n);
                    ZyonData.say(a[2] + " removido.");
                }
                ZyonData.saveLists();
            }
            case "wp", "waypoint" -> {
                ClientPlayerEntity p = mc.player;
                if (p == null || mc.world == null) return;
                String dim = mc.world.getRegistryKey().getValue().toString();
                if (a.length < 2 || a[1].equalsIgnoreCase("list")) {
                    if (ZyonData.WAYPOINTS.isEmpty()) ZyonData.say("Sem waypoints.");
                    for (ZyonData.Waypoint w : ZyonData.WAYPOINTS) {
                        ZyonData.say(w.name() + ": " + w.x() + " " + w.y() + " " + w.z() + " (" + w.dim() + ")");
                    }
                    if (ZyonData.death != null) {
                        ZyonData.Waypoint d = ZyonData.death;
                        ZyonData.say("Morte: " + d.x() + " " + d.y() + " " + d.z() + " (" + d.dim() + ")");
                    }
                    return;
                }
                if (a.length < 3) {
                    ZyonData.say("Use: .wp add nome | .wp del nome | .wp list");
                    return;
                }
                if (a[1].equalsIgnoreCase("add")) {
                    ZyonData.WAYPOINTS.add(new ZyonData.Waypoint(a[2], dim, p.getBlockX(), p.getBlockY(), p.getBlockZ()));
                    ZyonData.say("Waypoint " + a[2] + " salvo aqui.");
                } else {
                    ZyonData.WAYPOINTS.removeIf(w -> w.name().equalsIgnoreCase(a[2]));
                    ZyonData.say("Waypoint " + a[2] + " removido.");
                }
                ZyonData.saveLists();
            }
            case "schem", "litematica" -> {
                String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "status";
                switch (sub) {
                    case "list" -> {
                        List<String> files = ZyonSchem.listFiles();
                        ZyonData.say("Pasta: " + ZyonSchem.schemDir());
                        if (files.isEmpty()) ZyonData.say("Nenhum arquivo (.litematic, .schem ou .nbt).");
                        for (int i = 0; i < files.size(); i++) ZyonData.say((i + 1) + ") " + files.get(i));
                    }
                    case "load" -> {
                        if (a.length < 3) ZyonData.say("Use: .schem load <numero ou nome>");
                        else ZyonData.say(ZyonSchem.load(String.join(" ", java.util.Arrays.copyOfRange(a, 2, a.length))));
                    }
                    case "pos" -> {
                        if (mc.player == null) return;
                        ZyonSchem.setOrigin(mc.player.getBlockPos());
                        ZyonData.say("Origem definida em " + ZyonSchem.originText());
                    }
                    case "clear" -> {
                        ZyonSchem.clear();
                        ZyonData.say("Schematic descarregado.");
                    }
                    default -> ZyonData.say("Build: " + ZyonSchem.statusLine());
                }
            }
            case "amethyst", "ametista" -> {
                if (ZyonAmethyst.findings.isEmpty()) {
                    ZyonData.say("Nada encontrado (ligue o Detector de Ametista e ande pelo mapa).");
                }
                int k = 0;
                for (ZyonAmethyst.Finding f : ZyonAmethyst.findings) {
                    if (f.geode() && s.ameSkipGeode) continue;
                    if (k++ >= 8) break;
                    ZyonData.say((f.geode() ? "Geode " : (f.budding() ? "BASE! " : "Base? ")) + f.x() + " " + f.z()
                            + " (" + f.count() + " blocos)");
                }
            }
            case "stash" -> {
                if (ZyonExtra.stashes.isEmpty()) ZyonData.say("Nenhum stash (ligue o Stash Finder e ande pelo mapa).");
                int k = 0;
                for (ZyonExtra.Stash st : ZyonExtra.stashes) {
                    if (k++ >= 8) break;
                    ZyonData.say("Stash " + st.x() + " " + st.z() + " (" + st.count() + " baus)");
                }
            }
            case "bind" -> {
                if (a.length < 3) {
                    ZyonData.say("Use: .bind <1-8> <modulo>  (depois defina a tecla em Controles > Zyon-Atalho-extra-N)");
                    return;
                }
                Field f = find(a[2]);
                int slot = Integer.parseInt(a[1]) - 1;
                if (f == null || f.getType() != boolean.class || slot < 0 || slot > 7) {
                    ZyonData.say("Slot 1-8 e modulo valido (veja .list)");
                    return;
                }
                ZyonBinds.setExtra(slot, f.getName());
                ZyonData.say("Atalho extra " + (slot + 1) + " = " + f.getName());
            }
            case "unbind" -> {
                int slot = a.length > 1 ? Integer.parseInt(a[1]) - 1 : -1;
                if (slot < 0 || slot > 7) {
                    ZyonData.say("Use: .unbind <1-8>");
                    return;
                }
                ZyonBinds.setExtra(slot, null);
                ZyonData.say("Atalho extra " + (slot + 1) + " limpo.");
            }
            case "binds" -> {
                for (int i = 0; i < 8; i++) {
                    ZyonData.say("Extra " + (i + 1) + ": " + (ZyonBinds.EXTRA_FIELD[i] == null ? "(vazio)" : ZyonBinds.EXTRA_FIELD[i]));
                }
                ZyonData.say("As teclas ficam em Opcoes > Controles > Zyon-...");
            }
            default -> ZyonData.say("Comando desconhecido. Use .help");
        }
    }

    private static void help() {
        ZyonData.say(".gui = abre o menu (sem precisar de tecla)");
        ZyonData.say(".list  .toggle <modulo>  .set <campo> <n>  .save");
        ZyonData.say(".profile save|load <1-3>  .friend add|del|list <nome>");
        ZyonData.say(".wp add|del|list <nome>");
        ZyonData.say(".schem list|load <n>|pos|clear|status  (auto litematica)");
        ZyonData.say(".amethyst  .bind <1-8> <modulo>  .unbind <n>  .binds");
    }
}
