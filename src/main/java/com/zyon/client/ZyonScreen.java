package com.zyon.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Menu do cliente. As formas sao desenhadas em pixels reais da tela (bordas suaves, sem "serrilhado")
 * e o texto usa a fonte Poppins (se os arquivos de fonte estiverem no mod).
 */
public final class ZyonScreen extends Screen {
    private static final int HEADER = 40, SIDE = 96, ROW_H = 30, FOOT = 20, TITLE_H = 20;
    private static final int CARD = 0xFF1A1C2E;
    private static final int CARD_HOVER = 0xFF23263D;
    private static final int OFF = 0xFF3D4260;
    private static final int GREEN = 0xFF34D399;
    private static final int TEXT = 0xFFF1F3FA;
    private static final int DIM = 0xFF8B94B3;
    private static final int[] THEMES = {0xFF7C5CFF, 0xFF3B82F6, 0xFF10B981, 0xFFEF4444, 0xFFF59E0B, 0xFFEC4899};
    private static final String[] THEME_NAMES = {"Roxo", "Azul", "Verde", "Vermelho", "Laranja", "Rosa"};
    private static final String[] TABS = {"Ativos", "Combate", "CPvP", "Movimento", "Jogador", "Mundo", "Render",
            "Camera", "Scanner", "Build", "HUD", "Config"};
    private static final String[] ICONS = {"A", "C", "X", "M", "J", "W", "R", "V", "S", "B", "H", "K"};
    private static final int[] ICON_COLORS = {0xFF22C55E, 0xFFEF4444, 0xFFF97316, 0xFF34D399, 0xFF22D3EE,
            0xFF60A5FA, 0xFFFBBF24, 0xFFF472B6, 0xFFA78BFA, 0xFF38BDF8, 0xFFFB7185, 0xFF94A3B8};

    private static int tab = 0;
    private static int page = 0;

    private int left, top, W, H;
    private int perCol, perPage, tabStep, tabH;
    private float sc = 1f;
    private Style ui = Style.EMPTY;
    private Row activeSlider;
    private int activeCx, activeCw;
    private final Map<String, Float> anim = new HashMap<>();

    private static final class Row {
        final String name, desc;
        final BooleanSupplier on;
        final Supplier<String> value;
        final Runnable click;
        final IntSupplier geti;
        final IntConsumer seti;
        final IntFunction<String> fmt;
        final int min, max, step;

        Row(String name, String desc, BooleanSupplier on, Supplier<String> value, Runnable click,
            IntSupplier geti, IntConsumer seti, IntFunction<String> fmt, int min, int max, int step) {
            this.name = name;
            this.desc = desc;
            this.on = on;
            this.value = value;
            this.click = click;
            this.geti = geti;
            this.seti = seti;
            this.fmt = fmt;
            this.min = min;
            this.max = max;
            this.step = step;
        }
    }

    private static Row toggle(String name, String desc, BooleanSupplier get, Runnable flip) {
        return new Row(name, desc, get, null, flip, null, null, null, 0, 0, 1);
    }

    private static Row cycle(String name, String desc, Supplier<String> val, Runnable next) {
        return new Row(name, desc, null, val, next, null, null, null, 0, 0, 1);
    }

    private static Row slider(String name, int min, int max, int step, IntSupplier get, IntConsumer set,
                              IntFunction<String> fmt) {
        return new Row(name, "", null, null, null, get, set, fmt, min, max, step);
    }

    private static int next(int cur, int[] opts) {
        for (int i = 0; i < opts.length; i++) {
            if (opts[i] == cur) return opts[(i + 1) % opts.length];
        }
        return opts[0];
    }

    private List<Row> rows() {
        DiscoverySettings s = ZyonClient.SETTINGS;
        List<Row> r = new ArrayList<>();
        switch (TABS[tab]) {
            case "Ativos" -> {
                for (String[] m : ZyonBinds.modules()) {
                    final String field = m[1];
                    try {
                        if (DiscoverySettings.class.getField(field).getBoolean(s)) {
                            r.add(toggle(m[0], "Toque para desligar", () -> true, () -> ZyonBinds.flip(field)));
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (r.isEmpty()) r.add(cycle("Nenhum ativo", "Ligue algo nas outras abas", () -> "-", () -> { }));
            }
            case "Combate" -> {
                r.add(toggle("KillAura", "Ataca o alvo mais perto", () -> s.killAura, () -> s.killAura = !s.killAura));
                r.add(slider("Alcance KillAura", 3, 6, 1, () -> s.killAuraRange, v -> s.killAuraRange = v, v -> v + " bl"));
                r.add(toggle("So jogadores", "Ignora mobs", () -> s.killAuraPlayersOnly,
                        () -> s.killAuraPlayersOnly = !s.killAuraPlayersOnly));
                r.add(toggle("TriggerBot", "Ataca ao mirar", () -> s.triggerBot, () -> s.triggerBot = !s.triggerBot));
                r.add(toggle("AutoClicker", "Clica segurando o botao", () -> s.autoClicker, () -> s.autoClicker = !s.autoClicker));
                r.add(slider("CPS Clicker", 4, 20, 2, () -> s.autoClickerCps, v -> s.autoClickerCps = v, v -> v + " cps"));
                r.add(toggle("Aim Assist", "Ajuda a mirar", () -> s.aimAssist, () -> s.aimAssist = !s.aimAssist));
                r.add(slider("Forca Aim", 5, 50, 5, () -> s.aimStrength, v -> s.aimStrength = v, v -> v + "%"));
                r.add(toggle("Auto Weapon", "Espada/machado ao bater", () -> s.autoWeapon, () -> s.autoWeapon = !s.autoWeapon));
                r.add(toggle("Hit Sounds", "Som ao acertar", () -> s.hitSounds, () -> s.hitSounds = !s.hitSounds));
                r.add(toggle("Mace helper", "Mace na queda no alvo", () -> s.maceHelper, () -> s.maceHelper = !s.maceHelper));
                r.add(toggle("Wind Charge", "Impulso p/ cima perto", () -> s.windCharge, () -> s.windCharge = !s.windCharge));
                r.add(toggle("Amigos protegidos", "Nao ataca (.friend add)", () -> s.friendsProtected,
                        () -> s.friendsProtected = !s.friendsProtected));
                r.add(toggle("Auto Log", "Sai do servidor c/ vida baixa", () -> s.autoLog, () -> s.autoLog = !s.autoLog));
                r.add(slider("Vida do AutoLog", 2, 10, 1, () -> s.autoLogHealth, v -> s.autoLogHealth = v, v -> v + " hp"));
            }
            case "CPvP" -> {
                r.add(toggle("CPvP Tudo-em-1", "Obsidian + Crystal", () -> s.cpvpAll, () -> s.cpvpAll = !s.cpvpAll));
                r.add(toggle("Auto Crystal", "Poe e quebra crystals", () -> s.autoCrystal, () -> s.autoCrystal = !s.autoCrystal));
                r.add(toggle("Auto Obsidian", "Poe a base do crystal", () -> s.autoObsidian, () -> s.autoObsidian = !s.autoObsidian));
                r.add(slider("Velocidade", 1, 10, 1, () -> s.cpvpSpeed, v -> s.cpvpSpeed = v, v -> v + "/10"));
                r.add(slider("Alcance", 3, 6, 1, () -> s.crystalRange, v -> s.crystalRange = v, v -> v + " bl"));
                r.add(toggle("Camera parada", "So o boneco gira", () -> s.silentRotation, () -> s.silentRotation = !s.silentRotation));
                r.add(toggle("So jogadores", "Desligue p/ testar em mobs", () -> s.cpvpPlayersOnly,
                        () -> s.cpvpPlayersOnly = !s.cpvpPlayersOnly));
                r.add(toggle("Auto Totem", "Totem na mao", () -> s.autoTotem, () -> s.autoTotem = !s.autoTotem));
                r.add(slider("Totem quando", 0, 20, 2, () -> s.totemHealth, v -> s.totemHealth = v,
                        v -> v == 0 ? "sempre" : "<= " + v));
                r.add(toggle("Surround", "Obsidian em volta de voce", () -> s.surround, () -> s.surround = !s.surround));
                r.add(toggle("Auto Trap", "Prende o alvo", () -> s.autoTrap, () -> s.autoTrap = !s.autoTrap));
                r.add(toggle("Auto Web", "Teia nos pes do alvo", () -> s.autoWeb, () -> s.autoWeb = !s.autoWeb));
                r.add(toggle("Auto Armor", "Veste a melhor peca", () -> s.autoArmor, () -> s.autoArmor = !s.autoArmor));
            }
            case "Movimento" -> {
                r.add(toggle("Auto Sprint", "Corre sozinho", () -> s.autoSprint, () -> s.autoSprint = !s.autoSprint));
                r.add(toggle("Toggle Sprint", "Sprint travado", () -> s.toggleSprint, () -> s.toggleSprint = !s.toggleSprint));
                r.add(toggle("Toggle Sneak", "Agachar travado", () -> s.toggleSneak, () -> s.toggleSneak = !s.toggleSneak));
                r.add(toggle("Fly", "Voo (pule=sobe, shift=desce)", () -> s.fly, () -> s.fly = !s.fly));
                r.add(slider("Velocidade fly", 1, 10, 1, () -> s.flySpeed, v -> s.flySpeed = v, v -> v + "/10"));
                r.add(toggle("NoFall", "Sem dano de queda", () -> s.noFall, () -> s.noFall = !s.noFall));
                r.add(toggle("Safe Walk", "Agacha na borda", () -> s.safeWalk, () -> s.safeWalk = !s.safeWalk));
                r.add(toggle("Spider", "Sobe paredes", () -> s.spider, () -> s.spider = !s.spider));
                r.add(toggle("Parkour", "Pula na borda sozinho", () -> s.parkour, () -> s.parkour = !s.parkour));
                r.add(toggle("Jesus", "Boia na agua", () -> s.jesus, () -> s.jesus = !s.jesus));
                r.add(toggle("Auto Bridge", "Bloco embaixo na ponte", () -> s.autoBridge, () -> s.autoBridge = !s.autoBridge));
                r.add(slider("Velocidade ponte", 1, 10, 1, () -> s.bridgeSpeed, v -> s.bridgeSpeed = v, v -> v + "/10"));
                r.add(toggle("Auto Walk", "Anda sozinho pra frente", () -> s.autoWalk, () -> s.autoWalk = !s.autoWalk));
            }
            case "Jogador" -> {
                r.add(toggle("Auto Eat", "Come com fome", () -> s.autoEat, () -> s.autoEat = !s.autoEat));
                r.add(toggle("Auto Gapple", "Come maca com vida baixa", () -> s.autoGapple, () -> s.autoGapple = !s.autoGapple));
                r.add(slider("Vida do gapple", 4, 16, 2, () -> s.gappleHealth, v -> s.gappleHealth = v, v -> v + " hp"));
                r.add(toggle("Auto Refill", "Repoe a hotbar", () -> s.autoRefill, () -> s.autoRefill = !s.autoRefill));
                r.add(toggle("Auto Respawn", "Renasce sozinho", () -> s.autoRespawn, () -> s.autoRespawn = !s.autoRespawn));
                r.add(toggle("Auto Tool", "Melhor ferramenta ao minerar", () -> s.autoTool, () -> s.autoTool = !s.autoTool));
                r.add(toggle("Fast Place", "Poe blocos todo tick", () -> s.fastPlace, () -> s.fastPlace = !s.fastPlace));
                r.add(toggle("Chest Stealer", "Pega tudo do bau", () -> s.chestStealer, () -> s.chestStealer = !s.chestStealer));
                r.add(slider("Velocidade stealer", 1, 10, 1, () -> s.stealerSpeed, v -> s.stealerSpeed = v, v -> v + "/10"));
                r.add(toggle("Anti AFK", "Pula sozinho", () -> s.antiAfk, () -> s.antiAfk = !s.antiAfk));
                r.add(slider("Intervalo AFK", 10, 120, 10, () -> s.afkSeconds, v -> s.afkSeconds = v, v -> v + " s"));
                r.add(toggle("Notifier", "Avisa quem entra/sai", () -> s.notifier, () -> s.notifier = !s.notifier));
            }
            case "Mundo" -> {
                r.add(toggle("Nuker", "Quebra blocos perto", () -> s.nuker, () -> s.nuker = !s.nuker));
                r.add(slider("Alcance Nuker", 1, 16, 1, () -> s.nukerRange, v -> s.nukerRange = v, v -> v + " bl"));
                r.add(toggle("Nuker so minerios", "Ignora pedra e terra", () -> s.nukerOres, () -> s.nukerOres = !s.nukerOres));
                r.add(toggle("Auto ferramenta", "Troca p/ a melhor", () -> s.nukerAutoTool, () -> s.nukerAutoTool = !s.nukerAutoTool));
                r.add(slider("Blocos por tick", 1, 300, 1, () -> s.nukerPerTick, v -> s.nukerPerTick = v, v -> v + "/tick"));
                r.add(toggle("X-Ray", "Marca minerios na parede", () -> s.xray, () -> s.xray = !s.xray));
                r.add(toggle("X-Ray so raros", "Diamante, debris, ouro", () -> s.xrayRare, () -> s.xrayRare = !s.xrayRare));
                r.add(slider("Alcance X-Ray", 8, 24, 4, () -> s.xrayRange, v -> s.xrayRange = v, v -> v + " bl"));
                r.add(toggle("Sem clima", "Sem chuva/trovao", () -> s.noWeather, () -> s.noWeather = !s.noWeather));
            }
            case "Render" -> {
                r.add(toggle("ESP Jogadores", "Caixa nos jogadores", () -> s.playerEsp, () -> s.playerEsp = !s.playerEsp));
                r.add(toggle("ESP Entidades", "Mobs e animais", () -> s.entityEsp, () -> s.entityEsp = !s.entityEsp));
                r.add(toggle("ESP Itens", "Itens no chao", () -> s.itemEsp, () -> s.itemEsp = !s.itemEsp));
                r.add(toggle("ESP Baus", "Baus e ender chest", () -> s.chestEsp, () -> s.chestEsp = !s.chestEsp));
                r.add(toggle("ESP Storage", "Barril, shulker, funil", () -> s.storageEsp, () -> s.storageEsp = !s.storageEsp));
                r.add(toggle("Tracers", "Linhas ate os alvos", () -> s.tracers, () -> s.tracers = !s.tracers));
                r.add(toggle("Name Tags", "Nome, vida e distancia", () -> s.nameTags, () -> s.nameTags = !s.nameTags));
                r.add(toggle("Hitbox", "Caixa 3D do alvo", () -> s.hitboxViz, () -> s.hitboxViz = !s.hitboxViz));
                r.add(slider("Alcance ESP", 32, 128, 16, () -> s.espRange, v -> s.espRange = v, v -> v + " bl"));
                r.add(toggle("Hole ESP", "Buracos seguros (CPvP)", () -> s.holeEsp, () -> s.holeEsp = !s.holeEsp));
                r.add(slider("Alcance hole", 3, 12, 1, () -> s.holeRange, v -> s.holeRange = v, v -> v + " bl"));
                r.add(toggle("Logout spots", "Onde jogadores sairam", () -> s.logoutSpots, () -> s.logoutSpots = !s.logoutSpots));
                r.add(toggle("Trajetoria", "Linha do arremesso", () -> s.trajectories, () -> s.trajectories = !s.trajectories));
                r.add(toggle("Rastro", "Onde voce andou", () -> s.breadcrumbs, () -> s.breadcrumbs = !s.breadcrumbs));
                r.add(toggle("Waypoints", "Marcadores (.wp add)", () -> s.waypointMarkers, () -> s.waypointMarkers = !s.waypointMarkers));
                r.add(toggle("Marcador morte", "Onde voce morreu", () -> s.deathMarker, () -> s.deathMarker = !s.deathMarker));
            }
            case "Camera" -> {
                r.add(toggle("Freecam", "Camera livre", () -> s.freecam, () -> s.freecam = !s.freecam));
                r.add(slider("Velocidade freecam", 1, 10, 1, () -> s.freecamSpeed, v -> s.freecamSpeed = v, v -> v + "/10"));
                r.add(toggle("Freecam sai no dano", "Volta se o corpo apanhar", () -> s.freecamAutoExit,
                        () -> s.freecamAutoExit = !s.freecamAutoExit));
                r.add(toggle("Corpo parado", "Corpo nao gira com o mouse", () -> s.freecamFreezeBody,
                        () -> s.freecamFreezeBody = !s.freecamFreezeBody));
                r.add(toggle("Radar inimigos", "ESP e lista no freecam", () -> s.freecamRadar,
                        () -> s.freecamRadar = !s.freecamRadar));
                r.add(slider("Alcance radar", 16, 96, 16, () -> s.freecamRadarRange, v -> s.freecamRadarRange = v, v -> v + " bl"));
                r.add(toggle("Fullbright", "Ve no escuro", () -> s.fullbright, () -> s.fullbright = !s.fullbright));
                r.add(toggle("Zoom", "Segure a tecla C", () -> s.zoom, () -> s.zoom = !s.zoom));
                r.add(toggle("Mira custom", "Mira colorida", () -> s.customCrosshair, () -> s.customCrosshair = !s.customCrosshair));
                r.add(toggle("HUD modulos", "Lista de ativos", () -> s.hudModules, () -> s.hudModules = !s.hudModules));
            }
            case "Scanner" -> {
                r.add(toggle("Base Finder", "Acha bases (pesado)", () -> s.baseFinder, () -> s.baseFinder = !s.baseFinder));
                r.add(toggle("Chunk Finder", "Chunks com atividade", () -> s.chunkFinder, () -> s.chunkFinder = !s.chunkFinder));
                r.add(toggle("Amethyst", "Procura ametista", () -> s.amethystScanner, () -> s.amethystScanner = !s.amethystScanner));
                r.add(cycle("Modo Finder", "Tipo de busca", () -> s.finderMode.name(), s::cycleFinderMode));
                r.add(cycle("Modo Amethyst", "Tipo de busca", () -> s.amethystMode.name(), s::cycleAmethystMode));
                r.add(toggle("HUD achados", "Resultados na tela", () -> s.hudFindings, () -> s.hudFindings = !s.hudFindings));
                r.add(slider("Alcance scanner", 2, 8, 1, () -> s.rangeChunks, v -> s.rangeChunks = v, v -> v + " ch"));
                r.add(toggle("Detector ametista", "Acha bases por ametista", () -> s.ameDetect, () -> s.ameDetect = !s.ameDetect));
                r.add(toggle("Ametista ESP", "Marca na tela (paredes)", () -> s.ameEsp, () -> s.ameEsp = !s.ameEsp));
                r.add(toggle("Ignorar geodes", "So mostra o que nao e natural", () -> s.ameSkipGeode, () -> s.ameSkipGeode = !s.ameSkipGeode));
                r.add(toggle("HUD ametista", "Lista bases na tela", () -> s.ameHud, () -> s.ameHud = !s.ameHud));
                r.add(slider("Alcance ametista", 2, 8, 1, () -> s.ameRange, v -> s.ameRange = v, v -> v + " ch"));
                r.add(toggle("Stash Finder", "Acha chunks cheios de baus", () -> s.stashFinder, () -> s.stashFinder = !s.stashFinder));
                r.add(slider("Alcance stash", 2, 8, 1, () -> s.stashRange, v -> s.stashRange = v, v -> v + " ch"));
                r.add(slider("Minimo de baus", 3, 30, 1, () -> s.stashMin, v -> s.stashMin = v, v -> v + " baus"));
            }
            case "HUD" -> {
                r.add(toggle("FPS", "Quadros por segundo", () -> s.hudFps, () -> s.hudFps = !s.hudFps));
                r.add(toggle("Ping", "Latencia do servidor", () -> s.hudPing, () -> s.hudPing = !s.hudPing));
                r.add(toggle("Coordenadas", "Posicao XYZ", () -> s.hudCoords, () -> s.hudCoords = !s.hudCoords));
                r.add(toggle("Direcao", "Para onde olha", () -> s.hudDirection, () -> s.hudDirection = !s.hudDirection));
                r.add(toggle("Relogio", "Hora do aparelho", () -> s.hudClock, () -> s.hudClock = !s.hudClock));
                r.add(toggle("Memoria", "RAM do jogo", () -> s.hudMemory, () -> s.hudMemory = !s.hudMemory));
                r.add(toggle("Bioma", "Bioma atual", () -> s.hudBiome, () -> s.hudBiome = !s.hudBiome));
                r.add(toggle("Velocimetro", "Blocos por segundo", () -> s.hudSpeed, () -> s.hudSpeed = !s.hudSpeed));
                r.add(toggle("CPS", "Seus cliques", () -> s.hudCps, () -> s.hudCps = !s.hudCps));
                r.add(toggle("Keystrokes", "Teclas WASD", () -> s.hudKeystrokes, () -> s.hudKeystrokes = !s.hudKeystrokes));
                r.add(toggle("Armadura", "Pecas e durabilidade", () -> s.hudArmor, () -> s.hudArmor = !s.hudArmor));
                r.add(toggle("Efeitos", "Efeitos de pocao", () -> s.hudEffects, () -> s.hudEffects = !s.hudEffects));
                r.add(toggle("Inventario", "Itens do inventario", () -> s.hudInventory, () -> s.hudInventory = !s.hudInventory));
                r.add(toggle("Crystals", "Conta seus crystals", () -> s.cntCrystals, () -> s.cntCrystals = !s.cntCrystals));
                r.add(toggle("Totems", "Conta seus totems", () -> s.cntTotems, () -> s.cntTotems = !s.cntTotems));
                r.add(toggle("Obsidian", "Conta obsidian", () -> s.cntObsidian, () -> s.cntObsidian = !s.cntObsidian));
                r.add(toggle("Ender Pearls", "Conta pearls", () -> s.cntPearls, () -> s.cntPearls = !s.cntPearls));
                r.add(toggle("Anchors", "Conta anchors", () -> s.cntAnchors, () -> s.cntAnchors = !s.cntAnchors));
                r.add(toggle("Hole HUD", "Esta num hole?", () -> s.holeHud, () -> s.holeHud = !s.holeHud));
                r.add(toggle("Dano explosao", "Estimativa do crystal", () -> s.explosionDmg, () -> s.explosionDmg = !s.explosionDmg));
                r.add(toggle("Target HUD", "Vida do alvo", () -> s.targetHud, () -> s.targetHud = !s.targetHud));
                r.add(toggle("Combo", "Acertos seguidos", () -> s.comboHud, () -> s.comboHud = !s.comboHud));
                r.add(toggle("Reach", "Distancia do ultimo hit", () -> s.reachHud, () -> s.reachHud = !s.reachHud));
                r.add(toggle("Criticals", "Pronto pra critico", () -> s.critHud, () -> s.critHud = !s.critHud));
                r.add(toggle("Aviso totem", "Sem totem na mao", () -> s.totemWarning, () -> s.totemWarning = !s.totemWarning));
                r.add(toggle("Aviso armadura", "Durabilidade baixa", () -> s.durabilityWarning,
                        () -> s.durabilityWarning = !s.durabilityWarning));
            }
            case "Build" -> {
                r.add(toggle("Auto Build", "Constroi o schematic", () -> s.schemBuild, () -> s.schemBuild = !s.schemBuild));
                r.add(cycle("Arquivo", "Toque p/ proximo arquivo", () -> ZyonSchem.name == null ? "nenhum" : ZyonSchem.name,
                        () -> ZyonData.say(ZyonSchem.loadNext())));
                r.add(cycle("Origem", "Toque p/ definir aqui", () -> ZyonSchem.originText(), () -> {
                    MinecraftClient m = MinecraftClient.getInstance();
                    if (m.player != null) {
                        ZyonSchem.setOrigin(m.player.getBlockPos());
                        ZyonData.say("Origem definida em " + ZyonSchem.originText());
                    }
                }));
                r.add(cycle("Progresso", "Toque p/ ver no chat", () -> ZyonSchem.statusLine(),
                        () -> ZyonData.say("Build: " + ZyonSchem.statusLine())));
                r.add(slider("Velocidade", 1, 10, 1, () -> s.schemSpeed, v -> s.schemSpeed = v, v -> v + "/10"));
                r.add(slider("Alcance", 3, 5, 1, () -> s.schemRange, v -> s.schemRange = v, v -> v + " bl"));
                r.add(toggle("Fantasma", "Mostra o que falta", () -> s.schemGhost, () -> s.schemGhost = !s.schemGhost));
                r.add(toggle("Criativo pega itens", "Pega sozinho no criativo", () -> s.schemCreativeGive,
                        () -> s.schemCreativeGive = !s.schemCreativeGive));
                r.add(cycle("Pasta", "Toque p/ ver o caminho", () -> "schematics",
                        () -> ZyonData.say("Coloque .litematic/.schem/.nbt em: " + ZyonSchem.schemDir())));
                r.add(cycle("Descarregar", "Limpa o schematic", () -> "limpar", () -> ZyonSchem.clear()));
            }
            default -> {
                r.add(cycle("Salvar agora", "Grava as configuracoes", () -> "salvar", () -> {
                    ZyonData.saveAll();
                    ZyonData.say("Tudo salvo.");
                }));
                for (int n = 1; n <= 3; n++) {
                    final String pn = "perfil" + n;
                    final int fn = n;
                    r.add(cycle("Salvar perfil " + n, "Guarda o estado atual", () -> "salvar", () -> {
                        ZyonData.saveSettings(pn);
                        ZyonData.say("Perfil " + fn + " salvo.");
                    }));
                    r.add(cycle("Carregar perfil " + n, "Aplica o perfil", () -> "carregar", () -> {
                        ZyonData.say(ZyonData.loadSettings(pn) ? "Perfil " + fn + " carregado." : "Perfil " + fn + " vazio.");
                    }));
                }
                r.add(cycle("Tema", "Cor do menu", () -> THEME_NAMES[s.guiTheme % THEME_NAMES.length],
                        () -> s.guiTheme = (s.guiTheme + 1) % THEME_NAMES.length));
                r.add(slider("Opacidade", 40, 100, 10, () -> s.guiOpacity, v -> s.guiOpacity = v, v -> v + "%"));
                r.add(cycle("Editar HUD", "Arraste os blocos", () -> "abrir",
                        () -> MinecraftClient.getInstance().setScreen(new ZyonHudEditor())));
                r.add(cycle("Atalhos de tecla", "Controles > Zyon-...", () -> "ver",
                        () -> ZyonData.say("Defina as teclas em Opcoes > Controles (procure Zyon-)")));
                for (int k = 0; k < 8; k++) {
                    final int slot = k;
                    r.add(cycle("Atalho extra " + (k + 1), "Toque p/ trocar o modulo",
                            () -> ZyonBinds.EXTRA_FIELD[slot] == null ? "(vazio)" : ZyonBinds.EXTRA_FIELD[slot],
                            () -> {
                                java.util.List<String> names = ZyonBinds.moduleNames();
                                String cur = ZyonBinds.EXTRA_FIELD[slot];
                                int idx = cur == null ? -1 : names.indexOf(cur);
                                ZyonBinds.setExtra(slot, idx + 1 >= names.size() ? null : names.get(idx + 1));
                            }));
                }
                r.add(cycle("Resetar tudo", "Volta ao padrao", () -> "resetar", () -> {
                    ZyonData.resetSettings();
                    ZyonData.say("Configuracoes resetadas.");
                }));
            }
        }
        return r;
    }

    public ZyonScreen() { super(Text.literal("Zyon Client")); }

    // ---------- fonte ----------

    private static Style loadUiStyle() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            boolean ok = mc.getResourceManager().getResource(Identifier.of("zyon", "font/ui.json")).isPresent()
                    && mc.getResourceManager().getResource(Identifier.of("zyon", "font/poppins.ttf")).isPresent();
            if (ok) return Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("zyon", "ui")));
        } catch (Throwable ignored) {
        }
        return Style.EMPTY;
    }

    private Text T(String s) { return Text.literal(s).setStyle(ui); }
    private Text TB(String s) { return Text.literal(s).setStyle(ui.withBold(true)); }
    private int tw(String s) { return textRenderer.getWidth(T(s)); }

    private void txt(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawText(textRenderer, T(s), x, y, color, false);
    }

    private void txtB(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawText(textRenderer, TB(s), x, y, color, false);
    }

    private String fit(String s, int maxW) {
        if (tw(s) <= maxW) return s;
        while (s.length() > 1 && tw(s + "..") > maxW) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    // ---------- formas suaves (pixels reais) ----------

    private static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (int) (((a >>> 24) & 0xFF) + (((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * t);
        int rr = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int gg = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bb = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    private static int alpha(int rgb, int a) { return (a << 24) | (rgb & 0xFFFFFF); }

    private int accent() { return THEMES[Math.floorMod(ZyonClient.SETTINGS.guiTheme, THEMES.length)]; }

    private void devBegin(DrawContext ctx) {
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(1f / sc, 1f / sc);
    }

    private void devEnd(DrawContext ctx) {
        ctx.getMatrices().popMatrix();
    }

    /** Retangulo arredondado com borda suavizada. Coordenadas em unidades do menu; precisa estar entre devBegin/devEnd. */
    private void rr(DrawContext ctx, float gx1, float gy1, float gx2, float gy2, float gr, int color) {
        int x1 = Math.round(gx1 * sc), y1 = Math.round(gy1 * sc);
        int x2 = Math.round(gx2 * sc), y2 = Math.round(gy2 * sc);
        if (x2 <= x1 || y2 <= y1) return;
        int r = Math.max(0, Math.min(Math.round(gr * sc), Math.min(x2 - x1, y2 - y1) / 2));
        if (r <= 1) {
            ctx.fill(x1, y1, x2, y2, color);
            return;
        }
        int a0 = color >>> 24;
        ctx.fill(x1, y1 + r, x2, y2 - r, color);
        for (int i = 0; i < r; i++) {
            double yc = r - i - 0.5;
            double dx = r - Math.sqrt(Math.max(0.0, (double) r * r - yc * yc));
            int full = (int) Math.ceil(dx);
            float frac = (float) (full - dx);
            ctx.fill(x1 + full, y1 + i, x2 - full, y1 + i + 1, color);
            ctx.fill(x1 + full, y2 - i - 1, x2 - full, y2 - i, color);
            if (frac > 0.03f && full >= 1) {
                int ca = ((int) (a0 * frac) << 24) | (color & 0xFFFFFF);
                ctx.fill(x1 + full - 1, y1 + i, x1 + full, y1 + i + 1, ca);
                ctx.fill(x2 - full, y1 + i, x2 - full + 1, y1 + i + 1, ca);
                ctx.fill(x1 + full - 1, y2 - i - 1, x1 + full, y2 - i, ca);
                ctx.fill(x2 - full, y2 - i - 1, x2 - full + 1, y2 - i, ca);
            }
        }
    }

    private int cardW() { return (W - SIDE - 24 - 8) / 2; }
    private int cardX(int j) { return left + SIDE + 12 + (j / perCol) * (cardW() + 8); }
    private int cardY(int j) { return top + HEADER + 8 + TITLE_H + (j % perCol) * ROW_H; }
    private int pages(int n) { return Math.max(1, (n + perPage - 1) / perPage); }

    private void sliderSet(Row row, int cx, int cw) {
        MinecraftClient mc = MinecraftClient.getInstance();
        double mx = mc.mouse.getX() * mc.getWindow().getScaledWidth() / (double) mc.getWindow().getWidth();
        double frac = (mx - (cx + 9)) / (double) (cw - 18);
        frac = Math.max(0.0, Math.min(1.0, frac));
        int steps = Math.max(1, (row.max - row.min) / row.step);
        int idx = (int) Math.round(frac * steps);
        row.seti.accept(row.min + idx * row.step);
    }

    @Override
    protected void init() {
        ui = loadUiStyle();
        W = Math.min(450, width - 12);
        H = Math.min(268, height - 12);
        left = (width - W) / 2;
        top = (height - H) / 2;
        perCol = Math.max(3, (H - HEADER - 8 - TITLE_H - FOOT) / ROW_H);
        perPage = perCol * 2;
        tabStep = Math.max(16, Math.min(26, (H - HEADER - 16) / TABS.length));
        tabH = tabStep - 2;

        // botoes invisiveis (so recebem o toque); o visual e desenhado em render()
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            addDrawableChild(ButtonWidget.builder(Text.empty(), b -> { tab = idx; page = 0; clearAndInit(); })
                    .dimensions(left + 8, top + HEADER + 10 + i * tabStep, SIDE - 12, tabH).build());
        }
        List<Row> rows = rows();
        int pgs = pages(rows.size());
        if (page >= pgs) page = pgs - 1;
        int cw = cardW();
        int start = page * perPage;
        for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
            final Row row = rows.get(i);
            final int j = i - start;
            final int cx = cardX(j);
            addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
                        if (row.geti != null) {
                            activeSlider = row;
                            activeCx = cx;
                            activeCw = cw;
                            sliderSet(row, cx, cw);
                        } else {
                            row.click.run();
                            if ("Ativos".equals(TABS[tab])) clearAndInit();
                        }
                    })
                    .dimensions(cx, cardY(j), cw, ROW_H - 4).build());
        }
        if (pgs > 1) {
            int fy = top + H - FOOT - 2;
            addDrawableChild(ButtonWidget.builder(Text.empty(), b -> { page = Math.max(0, page - 1); clearAndInit(); })
                    .dimensions(left + W - 96, fy, 30, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.empty(), b -> { page = Math.min(pgs - 1, page + 1); clearAndInit(); })
                    .dimensions(left + W - 42, fy, 30, 16).build());
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (activeSlider != null) {
            if (MinecraftClient.getInstance().mouse.wasLeftButtonClicked()) {
                sliderSet(activeSlider, activeCx, activeCw);
            } else {
                activeSlider = null;
            }
        }

        super.render(ctx, mouseX, mouseY, delta);

        sc = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        DiscoverySettings S = ZyonClient.SETTINGS;
        int acc = accent();
        int accL = lerp(acc, 0xFFFFFFFF, 0.45f);
        int op = Math.max(40, Math.min(100, S.guiOpacity)) * 255 / 100;
        int x0 = left, y0 = top;

        // ===== painel =====
        devBegin(ctx);
        rr(ctx, x0 + 1, y0 + 3, x0 + W + 1, y0 + H + 3, 10, 0x55000000);
        rr(ctx, x0 - 0.5f, y0 - 0.5f, x0 + W + 0.5f, y0 + H + 0.5f, 10, alpha(acc, 0x88));
        rr(ctx, x0, y0, x0 + W, y0 + H, 9.5f, alpha(0x11121F, op));
        rr(ctx, x0 + 6, y0 + HEADER - 0.5f, x0 + W - 6, y0 + HEADER + 0.5f, 0, alpha(acc, 0xAA));
        rr(ctx, x0 + 12, y0 + 9, x0 + 34, y0 + 31, 6, acc);
        String act = ZyonHud.activeModules(S).size() + " ativos";
        int aw = tw(act) + 16;
        rr(ctx, x0 + W - 12 - aw, y0 + 12, x0 + W - 12, y0 + 28, 8, alpha(GREEN, 0x33));
        rr(ctx, x0 + 6, y0 + HEADER + 6, x0 + SIDE, y0 + H - 6, 8, 0x66000000);
        devEnd(ctx);

        txtB(ctx, "Z", x0 + 20, y0 + 15, 0xFFFFFFFF);
        txtB(ctx, "ZYON", x0 + 42, y0 + 11, 0xFFFFFFFF);
        txt(ctx, "client 1.21.11", x0 + 42, y0 + 23, DIM);
        txt(ctx, act, x0 + W - 12 - aw + 8, y0 + 16, GREEN);

        // ===== abas =====
        for (int i = 0; i < TABS.length; i++) {
            int tx = x0 + 8, ty = y0 + HEADER + 10 + i * tabStep, tw0 = SIDE - 12;
            boolean sel = i == tab;
            boolean hov = mouseX >= tx && mouseX < tx + tw0 && mouseY >= ty && mouseY < ty + tabH;
            devBegin(ctx);
            if (sel) rr(ctx, tx, ty, tx + tw0, ty + tabH, 6, alpha(acc, 0x55));
            else if (hov) rr(ctx, tx, ty, tx + tw0, ty + tabH, 6, 0x22FFFFFF);
            if (sel) rr(ctx, tx, ty + 3, tx + 2.5f, ty + tabH - 3, 1.2f, acc);
            int iy = ty + (tabH - 12) / 2;
            rr(ctx, tx + 8, iy, tx + 20, iy + 12, 4, ICON_COLORS[i]);
            devEnd(ctx);
            txtB(ctx, ICONS[i], tx + 11, iy + 2, 0xFF0B0B14);
            txt(ctx, TABS[i], tx + 25, iy + 2, sel ? TEXT : DIM);
        }

        // ===== titulo da secao =====
        List<Row> rows = rows();
        int pgs = pages(rows.size());
        if (page >= pgs) page = pgs - 1;
        int contentX = x0 + SIDE + 12;
        txtB(ctx, TABS[tab], contentX, y0 + HEADER + 9, TEXT);
        String cnt = rows.size() + " opcoes";
        txt(ctx, cnt, x0 + W - 12 - tw(cnt), y0 + HEADER + 10, DIM);

        // ===== cartoes =====
        int cw = cardW();
        int start = page * perPage;
        for (int i = start; i < Math.min(rows.size(), start + perPage); i++) {
            Row row = rows.get(i);
            int j = i - start;
            int cx = cardX(j), cy = cardY(j), ch = ROW_H - 4;
            boolean hov = mouseX >= cx && mouseX < cx + cw && mouseY >= cy && mouseY < cy + ch;

            float target = row.on != null && row.on.getAsBoolean() ? 1f : 0f;
            String key = tab + ":" + i + ":" + row.name;
            float cur = anim.getOrDefault(key, target);
            cur += (target - cur) * 0.35f;
            if (Math.abs(target - cur) < 0.02f) cur = target;
            anim.put(key, cur);

            devBegin(ctx);
            rr(ctx, cx, cy, cx + cw, cy + ch, 6, lerp(hov ? CARD_HOVER : CARD, acc, 0.18f * cur));

            if (row.geti != null) {
                int v = row.geti.getAsInt();
                String vs = row.fmt.apply(v);
                int vw = tw(vs);
                int tx1 = cx + 9, tx2 = cx + cw - 9, ty = cy + 17;
                rr(ctx, tx1, ty, tx2, ty + 4, 2, 0xFF2C3150);
                double frac = (v - row.min) / (double) Math.max(1, row.max - row.min);
                float kx = tx1 + (float) (frac * (tx2 - tx1 - 8)) + 4;
                if (kx > tx1 + 2) rr(ctx, tx1, ty, kx, ty + 4, 2, acc);
                rr(ctx, kx - 4, ty - 2.5f, kx + 4, ty + 6.5f, 4, 0xFFFFFFFF);
                devEnd(ctx);
                txt(ctx, fit(row.name, cw - vw - 28), cx + 9, cy + 3, TEXT);
                txt(ctx, vs, cx + cw - 9 - vw, cy + 3, accL);
                continue;
            }

            int rightW;
            if (row.on != null) {
                float px = cx + cw - 10 - 28, py = cy + (ch - 14) / 2f;
                rr(ctx, px, py, px + 28, py + 14, 7, lerp(OFF, GREEN, cur));
                float kx = px + 2 + 14 * cur;
                rr(ctx, kx, py + 2, kx + 10, py + 12, 5, 0xFFFFFFFF);
                rightW = 44;
                devEnd(ctx);
            } else {
                String v = row.value.get();
                int vw = tw(v) + 14;
                float vx = cx + cw - 8 - vw, vy = cy + (ch - 15) / 2f;
                rr(ctx, vx, vy, vx + vw, vy + 15, 7.5f, alpha(acc, 0x44));
                devEnd(ctx);
                txt(ctx, v, (int) vx + 7, (int) vy + 3, accL);
                rightW = vw + 14;
            }
            int maxText = cw - 14 - rightW;
            txt(ctx, fit(row.name, maxText), cx + 10, cy + 3, TEXT);
            txt(ctx, fit(row.desc, maxText), cx + 10, cy + 14, DIM);
        }

        // ===== rodape =====
        int fy = y0 + H - FOOT - 2;
        txt(ctx, "ESC fecha  |  arraste as barras", contentX, fy + 3, DIM);
        if (pgs > 1) {
            boolean h1 = mouseX >= x0 + W - 96 && mouseX < x0 + W - 66 && mouseY >= fy && mouseY < fy + 16;
            boolean h2 = mouseX >= x0 + W - 42 && mouseX < x0 + W - 12 && mouseY >= fy && mouseY < fy + 16;
            devBegin(ctx);
            rr(ctx, x0 + W - 96, fy, x0 + W - 66, fy + 16, 8, h1 ? alpha(acc, 0x77) : alpha(acc, 0x33));
            rr(ctx, x0 + W - 42, fy, x0 + W - 12, fy + 16, 8, h2 ? alpha(acc, 0x77) : alpha(acc, 0x33));
            devEnd(ctx);
            txt(ctx, "<", x0 + W - 83, fy + 3, TEXT);
            txt(ctx, ">", x0 + W - 29, fy + 3, TEXT);
            String pg = (page + 1) + "/" + pgs;
            txt(ctx, pg, x0 + W - 54 - tw(pg) / 2, fy + 3, TEXT);
        }
    }

    public void removed() {
        ZyonData.saveSettings("current");
    }

    @Override
    public boolean shouldPause() { return false; }
}
