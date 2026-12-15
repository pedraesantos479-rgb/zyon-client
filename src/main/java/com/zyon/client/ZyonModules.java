package com.zyon.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.TntBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ZyonModules {
    // estado
    private static boolean addedNightVision;
    private static int crystalTimer;
    private static int obsidianTimer;
    private static int totemTimer;
    private static int bridgeTimer;
    private static BlockPos nukerTarget;
    private static boolean wasDead;
    private static boolean safeSneaking;
    private static int armorTimer;
    private static int windTimer;
    private static int afkTimer;
    private static boolean afkJump;
    private static int stealTimer;
    private static int flyTick;
    private static boolean autoWalkOn;
    private static boolean gapEating;
    private static int gapSlot;
    private static int gapPrev;
    private static int nukerPrevSlot = -1;
    public static String crystalStatus = "-";
    public static String bridgeStatus = "-";
    private static ArmorStandEntity fcStand;
    private static ClientWorld fcWorld;
    private static double fcX, fcY, fcZ;
    private static final int FC_ID = -8421;
    private static float fcYaw, fcPitch, fcBodyYaw, fcBodyPitch;
    private static int clickTimer;
    private static int refillTimer;
    private static final Item[] lastHotbar = new Item[9];
    private static boolean eating;
    private static int eatSlot;
    private static int eatPrevSlot;
    private static boolean sneakApplied;
    private static boolean sprintApplied;
    private static boolean zooming;
    private static int savedFov = 70;

    // estatisticas (lidas pelo HUD)
    public static double speedH;
    public static double speedV;
    public static boolean critReady;
    public static int combo;
    public static double lastReach;
    private static double lastX, lastZ;
    private static boolean attackWasDown;
    private static final ArrayDeque<Long> clicks = new ArrayDeque<>();
    private static long lastAttackMs;
    private static int lastTargetHurt;
    private static int lastSelfHurt;

    private ZyonModules() {}

    public static void renderHud(DrawContext ctx, float delta) {
        freecamFrame(MinecraftClient.getInstance());
        ZyonEsp.render(ctx, delta);
        ZyonHud.render(ctx);
    }

    public static int cps() { return clicks.size(); }

    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null) return;
        DiscoverySettings s = ZyonClient.SETTINGS;

        trackDeath(w, p);
        if (s.autoRespawn && p.isDead()) {
            p.requestRespawn();
            return;
        }

        trackStats(mc, p, w, s);
        sprint(mc, p, s);
        toggles(mc, s);
        fullbright(p, s);
        ZyonEsp.tickScan(mc, p, w, s);
        ZyonEsp.tickXray(p, w, s);
        ZyonAmethyst.tick(p, w, s);
        ZyonExtra.tickAlways(mc, p, w, s);
        zoom(mc, s);
        freecamTick(mc, p, w, s);
        ZyonEsp.recordTrail(p, s);
        antiAfk(mc, p, s);
        noFall(p, s);
        fly(mc, p, s);
        autoWalk(mc, s);
        chestStealer(mc, p, s);
        autoRefill(mc, p, s);

        if (mc.currentScreen != null || mc.interactionManager == null) {
            if (eating) stopEat(mc, p);
            if (gapEating) stopGap(mc, p);
            return;
        }
        autoTotem(mc, p, s);
        autoBridge(mc, p, w, s);
        safeWalk(mc, p, w, s);
        ZyonSchem.tick(mc, p, w, s);
        ZyonExtra.tickActive(mc, p, w, s);
        autoArmor(mc, p, s);
        autoTool(mc, p, w, s);
        fastPlace(mc, p, s);
        autoGapple(mc, p, s);
        maceHelper(mc, p, w, s);
        nuker(mc, p, w, s);
        killAura(mc, p, w, s);
        triggerBot(mc, p, s);
        autoClicker(mc, p, s);
        aimAssist(mc, p, w, s);
        autoObsidian(mc, p, w, s);
        autoCrystal(mc, p, w, s);
        autoEat(mc, p, s);
    }

    // ---------- Estatisticas ----------

    private static void markAttack() { lastAttackMs = System.currentTimeMillis(); }

    private static void trackStats(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        speedH = Math.sqrt(sq(p.getX() - lastX) + sq(p.getZ() - lastZ)) * 20.0;
        speedV = p.getVelocity().y * 20.0;
        lastX = p.getX();
        lastZ = p.getZ();

        boolean down = mc.options.attackKey.isPressed();
        long now = System.currentTimeMillis();
        if (down && !attackWasDown) {
            clicks.addLast(now);
            lastAttackMs = now;
        }
        attackWasDown = down;
        while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000) clicks.pollFirst();

        critReady = p.fallDistance > 0.0 && !p.isOnGround() && !p.isClimbing()
                && !p.isTouchingWater() && !p.hasVehicle();

        PlayerEntity t = nearestEnemy(p, w, 8);
        int th = t == null ? 0 : t.hurtTime;
        if (t != null && th > 0 && th > lastTargetHurt && now - lastAttackMs < 450) {
            combo++;
            lastReach = p.distanceTo(t);
            if (s.hitSounds) {
                w.playSound(p, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 1.0f, 1.6f);
            }
        }
        lastTargetHurt = th;
        int sh = p.hurtTime;
        if (sh > lastSelfHurt) combo = 0;
        lastSelfHurt = sh;
    }

    // ---------- Jogador ----------

    private static void sprint(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (s.autoSprint && mc.options.forwardKey.isPressed() && !p.isSneaking()
                && !p.horizontalCollision && p.getHungerManager().getFoodLevel() > 6) {
            p.setSprinting(true);
        }
    }

    private static void toggles(MinecraftClient mc, DiscoverySettings s) {
        if (s.toggleSneak != sneakApplied) {
            mc.options.getSneakToggled().setValue(s.toggleSneak);
            sneakApplied = s.toggleSneak;
        }
        if (s.toggleSprint != sprintApplied) {
            mc.options.getSprintToggled().setValue(s.toggleSprint);
            sprintApplied = s.toggleSprint;
        }
    }

    private static void fullbright(ClientPlayerEntity p, DiscoverySettings s) {
        if (s.fullbright) {
            if (!p.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 100000, 0, false, false, false));
                addedNightVision = true;
            }
        } else if (addedNightVision) {
            p.removeStatusEffect(StatusEffects.NIGHT_VISION);
            addedNightVision = false;
        }
    }

    private static void zoom(MinecraftClient mc, DiscoverySettings s) {
        boolean want = s.zoom && ZyonClient.zoomKey != null && ZyonClient.zoomKey.isPressed()
                && mc.currentScreen == null;
        if (want && !zooming) {
            savedFov = mc.options.getFov().getValue();
            mc.options.getFov().setValue(30);
            zooming = true;
        } else if (!want && zooming) {
            mc.options.getFov().setValue(savedFov);
            zooming = false;
        }
    }

    private static boolean goodFood(ItemStack st) {
        if (!st.contains(DataComponentTypes.FOOD)) return false;
        return !(st.isOf(Items.GOLDEN_APPLE) || st.isOf(Items.ENCHANTED_GOLDEN_APPLE)
                || st.isOf(Items.CHORUS_FRUIT) || st.isOf(Items.ROTTEN_FLESH)
                || st.isOf(Items.SPIDER_EYE) || st.isOf(Items.POISONOUS_POTATO)
                || st.isOf(Items.PUFFERFISH));
    }

    private static void autoEat(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.autoEat) {
            if (eating) stopEat(mc, p);
            return;
        }
        int food = p.getHungerManager().getFoodLevel();
        if (eating) {
            if (food >= 20 || !goodFood(p.getInventory().getStack(eatSlot))) {
                stopEat(mc, p);
            } else {
                selectSlot(p, eatSlot);
                mc.options.useKey.setPressed(true);
            }
            return;
        }
        if (food <= 14 && !p.isUsingItem()) {
            for (int i = 0; i < 9; i++) {
                if (goodFood(p.getInventory().getStack(i))) {
                    eatPrevSlot = p.getInventory().getSelectedSlot();
                    eatSlot = i;
                    selectSlot(p, i);
                    eating = true;
                    break;
                }
            }
        }
    }

    private static void stopEat(MinecraftClient mc, ClientPlayerEntity p) {
        mc.options.useKey.setPressed(false);
        selectSlot(p, eatPrevSlot);
        eating = false;
    }

    private static void autoRefill(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (s.autoRefill && mc.currentScreen == null && mc.interactionManager != null && refillTimer-- <= 0) {
            refillTimer = 8;
            for (int h = 0; h < 9; h++) {
                ItemStack cur = p.getInventory().getStack(h);
                Item want = cur.isEmpty() ? lastHotbar[h]
                        : (cur.isStackable() && cur.getCount() <= 8 ? cur.getItem() : null);
                if (want == null) continue;
                int best = -1;
                int bestCount = cur.getCount();
                for (int i = 9; i < 36; i++) {
                    ItemStack o = p.getInventory().getStack(i);
                    if (o.isOf(want) && o.getCount() > bestCount) {
                        best = i;
                        bestCount = o.getCount();
                    }
                }
                if (best >= 0) {
                    mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, best, h, SlotActionType.SWAP, p);
                    break;
                }
            }
        }
        for (int h = 0; h < 9; h++) {
            ItemStack st = p.getInventory().getStack(h);
            if (!st.isEmpty()) lastHotbar[h] = st.getItem();
        }
    }

    // ---------- Combate ----------

    private static void faceTarget(ClientPlayerEntity p, Entity t, float strength) {
        Vec3d c = t.getBoundingBox().getCenter();
        double dx = c.x - p.getX();
        double dy = c.y - p.getEyeY();
        double dz = c.z - p.getZ();
        double hd = Math.sqrt(dx * dx + dz * dz);
        float ty = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float tp = (float) -Math.toDegrees(Math.atan2(dy, hd));
        float dyaw = MathHelper.wrapDegrees(ty - p.getYaw());
        float dpit = tp - p.getPitch();
        p.setYaw(p.getYaw() + dyaw * strength);
        p.setPitch(MathHelper.clamp(p.getPitch() + dpit * strength, -90.0f, 90.0f));
    }

    private static void killAura(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.killAura) return;
        double r = s.killAuraRange;
        List<LivingEntity> list = w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r),
                e -> e != p && e.isAlive() && !e.isSpectator() && p.distanceTo(e) <= r
                        && !ZyonData.isFriend(e)
                        && (!s.killAuraPlayersOnly || e instanceof PlayerEntity));
        if (list.isEmpty()) return;
        LivingEntity t = list.stream().min(Comparator.comparingDouble(e -> p.distanceTo(e))).get();
        if (p.getAttackCooldownProgress(0.5f) < 0.95f) return;
        rotateTo(p, s, t.getBoundingBox().getCenter());
        mc.interactionManager.attackEntity(p, t);
        p.swingHand(Hand.MAIN_HAND);
        markAttack();
        rotateBack(p, s);
    }

    private static void triggerBot(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.triggerBot) return;
        Entity e = mc.targetedEntity;
        if (!(e instanceof LivingEntity le) || !le.isAlive() || le == p || ZyonData.isFriend(le)) return;
        if (s.killAuraPlayersOnly && !(le instanceof PlayerEntity)) return;
        if (p.getAttackCooldownProgress(0.5f) < 0.95f) return;
        mc.interactionManager.attackEntity(p, le);
        p.swingHand(Hand.MAIN_HAND);
        markAttack();
    }

    private static void autoClicker(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.autoClicker || !mc.options.attackKey.isPressed()) return;
        if (clickTimer-- > 0) return;
        clickTimer = Math.max(1, 20 / Math.max(1, s.autoClickerCps)) - 1;
        Entity e = mc.targetedEntity;
        if (e != null && e.isAlive() && e != p) {
            mc.interactionManager.attackEntity(p, e);
            p.swingHand(Hand.MAIN_HAND);
            markAttack();
        }
    }

    private static void aimAssist(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.aimAssist || !mc.options.attackKey.isPressed()) return;
        PlayerEntity t = nearestEnemy(p, w, 5);
        if (t == null) return;
        Vec3d c = t.getBoundingBox().getCenter();
        double dx = c.x - p.getX();
        double dy = c.y - p.getEyeY();
        double dz = c.z - p.getZ();
        double hd = Math.sqrt(dx * dx + dz * dz);
        float ty = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float tp = (float) -Math.toDegrees(Math.atan2(dy, hd));
        if (Math.abs(MathHelper.wrapDegrees(ty - p.getYaw())) > 70.0f || Math.abs(tp - p.getPitch()) > 50.0f) return;
        faceTarget(p, t, Math.max(0.02f, s.aimStrength / 200.0f));
    }

    private static void autoCrystal(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!(s.autoCrystal || s.cpvpAll)) {
            crystalStatus = "-";
            return;
        }
        if (crystalTimer-- > 0) return;
        crystalTimer = delayTicks(s.cpvpSpeed);
        double placeRange = Math.min(s.crystalRange, 5.0);
        double breakRange = Math.min(s.crystalRange + 0.5, 5.0);

        LivingEntity target = nearestLiving(p, w, 10, s.cpvpPlayersOnly);
        if (target == null) {
            crystalStatus = s.cpvpPlayersOnly ? "sem jogador a 10 blocos" : "sem alvo a 10 blocos";
            return;
        }
        if (p.isUsingItem()) {
            crystalStatus = "pausado (usando item)";
            return;
        }

        boolean rotated = false;

        // 1) quebra os crystals ao alcance (os mais perto do alvo primeiro)
        List<EndCrystalEntity> crystals = w.getEntitiesByClass(EndCrystalEntity.class,
                p.getBoundingBox().expand(breakRange),
                c -> c.isAlive() && p.distanceTo(c) <= breakRange);
        crystals.sort(Comparator.comparingDouble(c -> c.distanceTo(target)));
        List<EndCrystalEntity> broken = new ArrayList<>();
        int maxBreaks = s.cpvpSpeed >= 8 ? 2 : 1;
        for (int i = 0; i < crystals.size() && i < maxBreaks; i++) {
            EndCrystalEntity c = crystals.get(i);
            rotateTo(p, s, c.getBoundingBox().getCenter());
            rotated = true;
            mc.interactionManager.attackEntity(p, c);
            p.swingHand(Hand.MAIN_HAND);
            markAttack();
            broken.add(c);
            crystalStatus = "quebrando";
        }

        // 2) coloca crystal na base livre mais perto do alvo (pode ser a mesma de onde acabou de quebrar:
        //    o servidor processa o ataque antes da colocacao)
        boolean offhand = p.getOffHandStack().isOf(Items.END_CRYSTAL);
        int slot = findHotbar(p, Items.END_CRYSTAL);
        if (!offhand && slot < 0) {
            if (rotated) rotateBack(p, s);
            crystalStatus = "sem crystal na hotbar";
            return;
        }
        BlockPos tp = target.getBlockPos();
        BlockPos best = null;
        double bestD = 1e9;
        int bases = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -2; dy <= 1; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos pos = tp.add(dx, dy, dz);
                    if (!baseUsable(w, pos, broken)) continue;
                    bases++;
                    double cx = pos.getX() + 0.5;
                    double cy = pos.getY() + 1.0;
                    double cz = pos.getZ() + 0.5;
                    double dEye = Math.sqrt(sq(cx - p.getX()) + sq(cy - p.getEyeY()) + sq(cz - p.getZ()));
                    if (dEye > placeRange) continue;
                    double dSelf = Math.sqrt(sq(cx - p.getX()) + sq(cz - p.getZ()));
                    if (dSelf < 1.2 && Math.abs(cy - p.getY()) < 2.0) continue;
                    double d = sq(cx - target.getX()) + sq(cy - target.getY()) + sq(cz - target.getZ());
                    if (d < bestD) {
                        bestD = d;
                        best = pos;
                    }
                }
            }
        }
        if (best == null) {
            if (rotated) rotateBack(p, s);
            if (broken.isEmpty()) {
                crystalStatus = bases == 0 ? "sem base livre (obsidian/bedrock) perto do alvo" : "base fora de alcance";
            }
            return;
        }
        if (!offhand) selectSlot(p, slot);
        Vec3d hitVec = Vec3d.ofCenter(best).add(0, 0.5, 0);
        rotateTo(p, s, hitVec);
        rotated = true;
        Hand hand = offhand ? Hand.OFF_HAND : Hand.MAIN_HAND;
        mc.interactionManager.interactBlock(p, hand, new BlockHitResult(hitVec, Direction.UP, best, false));
        p.swingHand(hand);
        if (rotated) rotateBack(p, s);
        crystalStatus = "colocando";
    }

    /** Base valida: obsidian/bedrock, 2 blocos livres em cima e nada no lugar (crystals que vamos quebrar contam como livre). */
    private static boolean baseUsable(ClientWorld w, BlockPos pos, List<EndCrystalEntity> broken) {
        BlockState st = w.getBlockState(pos);
        if (!(st.isOf(Blocks.OBSIDIAN) || st.isOf(Blocks.BEDROCK))) return false;
        BlockPos a = pos.up();
        if (!w.getBlockState(a).isAir() || !w.getBlockState(a.up()).isAir()) return false;
        Box box = new Box(a.getX(), a.getY(), a.getZ(), a.getX() + 1, a.getY() + 2, a.getZ() + 1);
        for (Entity e : w.getOtherEntities((Entity) null, box)) {
            if (e instanceof EndCrystalEntity && broken.contains(e)) continue;
            return false;
        }
        return true;
    }

    // ---------- Morte, Anti AFK, Safe Walk, Auto Armor, Mace ----------

    private static void trackDeath(ClientWorld w, ClientPlayerEntity p) {
        boolean dead = p.isDead() || p.getHealth() <= 0.0f;
        if (dead && !wasDead) {
            ZyonData.death = new ZyonData.Waypoint("Morte", w.getRegistryKey().getValue().toString(),
                    p.getBlockX(), p.getBlockY(), p.getBlockZ());
            ZyonData.saveLists();
        }
        wasDead = dead;
    }

    private static void antiAfk(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (afkJump) {
            mc.options.jumpKey.setPressed(false);
            afkJump = false;
        }
        if (!s.antiAfk) {
            afkTimer = 0;
            return;
        }
        if (++afkTimer >= Math.max(5, s.afkSeconds) * 20) {
            afkTimer = 0;
            mc.options.jumpKey.setPressed(true);
            afkJump = true;
            p.swingHand(Hand.MAIN_HAND);
        }
    }

    private static void safeWalk(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.safeWalk || s.autoBridge) {
            if (safeSneaking) {
                mc.options.sneakKey.setPressed(false);
                safeSneaking = false;
            }
            return;
        }
        boolean edge = false;
        if (p.isOnGround() && !mc.options.jumpKey.isPressed()) {
            double yaw = Math.toRadians(p.getYaw());
            double f = (mc.options.forwardKey.isPressed() ? 1 : 0) - (mc.options.backKey.isPressed() ? 1 : 0);
            double st = (mc.options.rightKey.isPressed() ? 1 : 0) - (mc.options.leftKey.isPressed() ? 1 : 0);
            double mx = -Math.sin(yaw) * f - Math.cos(yaw) * st;
            double mz = Math.cos(yaw) * f - Math.sin(yaw) * st;
            double len = Math.sqrt(mx * mx + mz * mz);
            if (len > 0) {
                mx /= len;
                mz /= len;
                BlockPos ahead = new BlockPos(MathHelper.floor(p.getX() + mx * 0.6),
                        MathHelper.floor(p.getY() - 1.0), MathHelper.floor(p.getZ() + mz * 0.6));
                edge = w.getBlockState(ahead).isAir() && w.getBlockState(ahead.down()).isAir();
            }
        }
        if (edge) {
            mc.options.sneakKey.setPressed(true);
            safeSneaking = true;
        } else if (safeSneaking) {
            mc.options.sneakKey.setPressed(false);
            safeSneaking = false;
        }
    }

    private static final Item[][] ARMOR_RANK = {
            {Items.NETHERITE_HELMET, Items.DIAMOND_HELMET, Items.IRON_HELMET, Items.CHAINMAIL_HELMET,
                    Items.GOLDEN_HELMET, Items.TURTLE_HELMET, Items.LEATHER_HELMET},
            {Items.NETHERITE_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.IRON_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE,
                    Items.GOLDEN_CHESTPLATE, Items.LEATHER_CHESTPLATE},
            {Items.NETHERITE_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.IRON_LEGGINGS, Items.CHAINMAIL_LEGGINGS,
                    Items.GOLDEN_LEGGINGS, Items.LEATHER_LEGGINGS},
            {Items.NETHERITE_BOOTS, Items.DIAMOND_BOOTS, Items.IRON_BOOTS, Items.CHAINMAIL_BOOTS,
                    Items.GOLDEN_BOOTS, Items.LEATHER_BOOTS}
    };
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** Veste sozinho a melhor peca do inventario nos espacos de armadura vazios. */
    private static void autoArmor(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.autoArmor || armorTimer-- > 0) return;
        armorTimer = 6;
        for (int k = 0; k < 4; k++) {
            if (!p.getEquippedStack(ARMOR_SLOTS[k]).isEmpty()) continue;
            int bestSlotId = -1;
            int bestRank = 99;
            for (int i = 0; i < 36; i++) {
                ItemStack st = p.getInventory().getStack(i);
                if (st.isEmpty()) continue;
                for (int r = 0; r < ARMOR_RANK[k].length; r++) {
                    if (st.isOf(ARMOR_RANK[k][r]) && r < bestRank) {
                        bestRank = r;
                        bestSlotId = i < 9 ? 36 + i : i;
                    }
                }
            }
            if (bestSlotId >= 0) {
                mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, bestSlotId, 0,
                        SlotActionType.QUICK_MOVE, p);
                return;
            }
        }
    }

    /** Wind Charge para o alto + Mace na queda em cima do alvo. */
    private static void maceHelper(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (windTimer > 0) windTimer--;
        if (!(s.maceHelper || s.windCharge)) return;
        PlayerEntity target = nearestEnemy(p, w, 7);
        if (target == null) return;
        if (s.windCharge && p.isOnGround() && windTimer <= 0) {
            int slot = findHotbar(p, Items.WIND_CHARGE);
            if (slot >= 0) {
                int prev = p.getInventory().getSelectedSlot();
                selectSlot(p, slot);
                sendLook(p, p.getYaw(), 90.0f);
                mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
                p.swingHand(Hand.MAIN_HAND);
                sendLook(p, p.getYaw(), p.getPitch());
                selectSlot(p, prev);
                windTimer = 20;
            }
        }
        if (s.maceHelper && !p.isOnGround() && p.fallDistance > 1.5 && p.distanceTo(target) <= 4.5) {
            int slot = findHotbar(p, Items.MACE);
            if (slot >= 0) {
                int prev = p.getInventory().getSelectedSlot();
                selectSlot(p, slot);
                rotateTo(p, s, target.getBoundingBox().getCenter());
                mc.interactionManager.attackEntity(p, target);
                p.swingHand(Hand.MAIN_HAND);
                markAttack();
                rotateBack(p, s);
                selectSlot(p, prev);
            }
        }
    }

    // ---------- Extras: Auto Tool, Fast Place, NoFall, Fly, Chest Stealer, Auto Walk, Auto Gapple ----------

    private static int bestToolSlot(ClientPlayerEntity p, BlockState st) {
        int cur = p.getInventory().getSelectedSlot();
        float best = p.getInventory().getStack(cur).getMiningSpeedMultiplier(st);
        int bestSlot = -1;
        for (int i = 0; i < 9; i++) {
            float sp = p.getInventory().getStack(i).getMiningSpeedMultiplier(st);
            if (sp > best + 0.01f) {
                best = sp;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    /** Ao minerar, troca para a melhor ferramenta da hotbar. */
    private static void autoTool(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.autoTool || s.nuker || !mc.options.attackKey.isPressed()) return;
        if (!(mc.crosshairTarget instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) return;
        int slot = bestToolSlot(p, w.getBlockState(bhr.getBlockPos()));
        if (slot >= 0) selectSlot(p, slot);
    }

    /** Coloca blocos todo tick enquanto o botao de usar esta apertado. */
    private static void fastPlace(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.fastPlace || !mc.options.useKey.isPressed()) return;
        if (!(p.getMainHandStack().getItem() instanceof BlockItem)) return;
        if (!(mc.crosshairTarget instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) return;
        mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, bhr);
        p.swingHand(Hand.MAIN_HAND);
    }

    private static void sendOnGround(ClientPlayerEntity p, boolean ground) {
        try {
            Class<?> c = PlayerMoveC2SPacket.OnGroundOnly.class;
            Object pkt;
            try {
                pkt = c.getConstructor(boolean.class, boolean.class).newInstance(ground, p.horizontalCollision);
            } catch (NoSuchMethodException e) {
                pkt = c.getConstructor(boolean.class).newInstance(ground);
            }
            p.networkHandler.sendPacket((Packet<?>) pkt);
        } catch (Throwable ignored) {
        }
    }

    /** Avisa o servidor que voce esta no chao durante a queda (sem dano de queda). */
    private static void noFall(ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.noFall) return;
        if (!p.isOnGround() && p.fallDistance > 2.5 && p.getVelocity().y < -0.3) sendOnGround(p, true);
    }

    /** Voo por velocidade: pular sobe, agachar desce, WASD move. */
    private static void fly(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.fly || s.freecam || mc.currentScreen != null) return;
        double spd = 0.1 * Math.max(1, Math.min(10, s.flySpeed));
        double yaw = Math.toRadians(p.getYaw());
        double f = (mc.options.forwardKey.isPressed() ? 1 : 0) - (mc.options.backKey.isPressed() ? 1 : 0);
        double st = (mc.options.rightKey.isPressed() ? 1 : 0) - (mc.options.leftKey.isPressed() ? 1 : 0);
        double mx = -Math.sin(yaw) * f - Math.cos(yaw) * st;
        double mz = Math.cos(yaw) * f - Math.sin(yaw) * st;
        double len = Math.sqrt(mx * mx + mz * mz);
        if (len > 1.0) {
            mx /= len;
            mz /= len;
        }
        double vy = ((mc.options.jumpKey.isPressed() ? 1 : 0) - (mc.options.sneakKey.isPressed() ? 1 : 0)) * spd;
        if (vy == 0 && ++flyTick % 20 == 0) vy = -0.04;   // empurrao leve: evita o kick por "voar"
        p.setVelocity(mx * spd, vy, mz * spd);
        p.fallDistance = 0;
    }

    /** Ao abrir um bau, move os itens para o seu inventario. */
    private static void chestStealer(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.chestStealer || mc.interactionManager == null) return;
        if (!(p.currentScreenHandler instanceof GenericContainerScreenHandler gh)) return;
        if (stealTimer-- > 0) return;
        stealTimer = delayTicks(s.stealerSpeed);
        int n = gh.getRows() * 9;
        int count = s.stealerSpeed >= 9 ? 4 : (s.stealerSpeed >= 6 ? 2 : 1);
        for (int i = 0; i < n && count > 0; i++) {
            if (!gh.slots.get(i).getStack().isEmpty()) {
                mc.interactionManager.clickSlot(gh.syncId, i, 0, SlotActionType.QUICK_MOVE, p);
                count--;
            }
        }
    }

    private static void autoWalk(MinecraftClient mc, DiscoverySettings s) {
        if (s.autoWalk && mc.currentScreen == null) {
            mc.options.forwardKey.setPressed(true);
            autoWalkOn = true;
        } else if (autoWalkOn) {
            mc.options.forwardKey.setPressed(false);
            autoWalkOn = false;
        }
    }

    private static boolean isGapple(ItemStack st) {
        return st.isOf(Items.GOLDEN_APPLE) || st.isOf(Items.ENCHANTED_GOLDEN_APPLE);
    }

    /** Come maca dourada quando a vida cai abaixo do limite. */
    private static void autoGapple(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.autoGapple) {
            if (gapEating) stopGap(mc, p);
            return;
        }
        double hp = p.getHealth() + p.getAbsorptionAmount();
        if (gapEating) {
            if (hp >= s.gappleHealth + 6 || !isGapple(p.getInventory().getStack(gapSlot))) {
                stopGap(mc, p);
            } else {
                selectSlot(p, gapSlot);
                mc.options.useKey.setPressed(true);
            }
            return;
        }
        if (hp <= s.gappleHealth && !p.isUsingItem() && !eating) {
            for (int i = 0; i < 9; i++) {
                if (isGapple(p.getInventory().getStack(i))) {
                    gapPrev = p.getInventory().getSelectedSlot();
                    gapSlot = i;
                    selectSlot(p, i);
                    gapEating = true;
                    break;
                }
            }
        }
    }

    private static void stopGap(MinecraftClient mc, ClientPlayerEntity p) {
        mc.options.useKey.setPressed(false);
        selectSlot(p, gapPrev);
        gapEating = false;
    }

    // ---------- Rotacao silenciosa: o servidor ve o boneco girar, a sua camera nao mexe ----------

    private static void sendLook(ClientPlayerEntity p, float yaw, float pitch) {
        try {
            Class<?> c = PlayerMoveC2SPacket.LookAndOnGround.class;
            Object pkt;
            try {
                pkt = c.getConstructor(float.class, float.class, boolean.class, boolean.class)
                        .newInstance(yaw, pitch, p.isOnGround(), p.horizontalCollision);
            } catch (NoSuchMethodException e) {
                pkt = c.getConstructor(float.class, float.class, boolean.class)
                        .newInstance(yaw, pitch, p.isOnGround());
            }
            p.networkHandler.sendPacket((Packet<?>) pkt);
        } catch (Throwable ignored) {
        }
    }

    /** Gira para o ponto: silencioso (so pacote) ou mexendo a camera, conforme a opcao. */
    static void rotateTo(ClientPlayerEntity p, DiscoverySettings s, Vec3d c) {
        double dx = c.x - p.getX();
        double dy = c.y - p.getEyeY();
        double dz = c.z - p.getZ();
        double hd = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, hd));
        if (s.silentRotation) {
            sendLook(p, yaw, pitch);
        } else {
            p.setYaw(yaw);
            p.setPitch(pitch);
        }
    }

    /** Depois da acao, manda de volta a rotacao real da camera. */
    static void rotateBack(ClientPlayerEntity p, DiscoverySettings s) {
        if (s.silentRotation) sendLook(p, p.getYaw(), p.getPitch());
    }

    private static void lookAtPoint(ClientPlayerEntity p, Vec3d c) {
        double dx = c.x - p.getX();
        double dy = c.y - p.getEyeY();
        double dz = c.z - p.getZ();
        double hd = Math.sqrt(dx * dx + dz * dz);
        p.setYaw((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        p.setPitch((float) -Math.toDegrees(Math.atan2(dy, hd)));
    }

    private static double selfDamage(ClientWorld w, ClientPlayerEntity p, double x, double y, double z, DiscoverySettings s) {
        return explosionDamage(w, p, x, y, z) * (1.0 - s.selfProtection / 100.0);
    }

    private static boolean selfSafe(ClientWorld w, ClientPlayerEntity p, double x, double y, double z, DiscoverySettings s) {
        double d = selfDamage(w, p, x, y, z, s);
        double hp = p.getHealth() + p.getAbsorptionAmount();
        if (s.antiSuicide && d >= hp) return false;
        if (s.maxSelfDamage == 0) return true;
        return d <= s.maxSelfDamage && d < hp - 1.0;
    }

    public static LivingEntity nearestLiving(ClientPlayerEntity p, ClientWorld w, double r, boolean playersOnly) {
        List<LivingEntity> l = w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r),
                e -> e != p && e.isAlive() && !e.isSpectator() && !ZyonData.isFriend(e)
                        && (!playersOnly || e instanceof PlayerEntity));
        LivingEntity best = null;
        double bd = 1e9;
        for (LivingEntity e : l) {
            double d = p.distanceTo(e);
            if (d <= r && d < bd) {
                best = e;
                bd = d;
            }
        }
        return best;
    }

    /** Dano estimado de um crystal (formula do jogo, sem checar paredes). */
    private static double explosionDamage(ClientWorld w, LivingEntity e, double x, double y, double z) {
        double q = 12.0;
        double dist = Math.sqrt(sq(e.getX() - x) + sq(e.getY() - y) + sq(e.getZ() - z));
        if (dist >= q) return 0.0;
        double impact = 1.0 - dist / q;
        double dmg = (impact * impact + impact) / 2.0 * 7.0 * q + 1.0;
        Difficulty d = w.getDifficulty();
        if (d == Difficulty.PEACEFUL) return 0.0;
        if (d == Difficulty.EASY) dmg = Math.min(dmg / 2.0 + 1.0, dmg);
        else if (d == Difficulty.HARD) dmg = dmg * 1.5;
        double armor = e.getArmor();
        double red = Math.min(20.0, Math.max(armor / 5.0, armor - dmg / 2.0));
        return dmg * (1.0 - red / 25.0);
    }

    private static void autoTotem(MinecraftClient mc, ClientPlayerEntity p, DiscoverySettings s) {
        if (!s.autoTotem) return;
        if (p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
        if (s.totemHealth > 0 && p.getHealth() + p.getAbsorptionAmount() > s.totemHealth) return;
        if (totemTimer-- > 0) return;
        totemTimer = 2;
        int slotId = -1;
        for (int i = 9; i < 36 && slotId < 0; i++) {
            if (p.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) slotId = i;
        }
        for (int i = 0; i < 9 && slotId < 0; i++) {
            if (p.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) slotId = 36 + i;
        }
        if (slotId < 0) return;
        mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slotId, 40, SlotActionType.SWAP, p);
    }

    private static void autoObsidian(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!(s.autoObsidian || s.cpvpAll)) return;
        if (obsidianTimer-- > 0) return;
        obsidianTimer = 1 + delayTicks(s.cpvpSpeed);

        LivingEntity target = nearestLiving(p, w, 10, s.cpvpPlayersOnly);
        if (target == null) return;
        int slot = findHotbar(p, Items.OBSIDIAN);
        if (slot < 0) return;
        double placeRange = Math.min(s.crystalRange, 4.5);
        BlockPos tp = target.getBlockPos();

        // ja existe uma base ao alcance perto do alvo? entao nao poe outra
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos b = tp.add(dx, dy, dz);
                    if (!isCrystalBase(w, b)) continue;
                    double d = Math.sqrt(sq(b.getX() + 0.5 - p.getX()) + sq(b.getY() + 1.0 - p.getEyeY())
                            + sq(b.getZ() + 0.5 - p.getZ()));
                    if (d <= placeRange) return;
                }
            }
        }

        // base nova: bloco em cima do chao, ao lado do alvo, com 2 blocos livres em cima
        BlockPos best = null;
        double bestD = 1e9;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos pos = tp.add(dx, 0, dz);
                if (!w.getBlockState(pos).isAir()) continue;
                if (!w.getBlockState(pos.up()).isAir() || !w.getBlockState(pos.up(2)).isAir()) continue;
                BlockPos below = pos.down();
                if (!w.getBlockState(below).isSolidBlock(w, below)) continue;
                if (!w.getOtherEntities((Entity) null, new Box(pos)).isEmpty()) continue;
                double dEye = Math.sqrt(sq(pos.getX() + 0.5 - p.getX()) + sq(pos.getY() + 0.5 - p.getEyeY())
                        + sq(pos.getZ() + 0.5 - p.getZ()));
                if (dEye > placeRange) continue;
                double dSelf = Math.sqrt(sq(pos.getX() + 0.5 - p.getX()) + sq(pos.getZ() + 0.5 - p.getZ()));
                if (dSelf < 1.5 && Math.abs(pos.getY() - p.getY()) < 2.0) continue;
                double dt = sq(pos.getX() + 0.5 - target.getX()) + sq(pos.getZ() + 0.5 - target.getZ());
                if (dt < bestD) {
                    bestD = dt;
                    best = pos;
                }
            }
        }
        if (best == null) return;
        placeBlock(mc, p, w, best, slot, true);
    }

    // ---------- Nuker (quebra blocos perto) ----------

    private static boolean nukerValid(ClientWorld w, ClientPlayerEntity p, DiscoverySettings s, BlockPos pos) {
        BlockState st = w.getBlockState(pos);
        if (st.isAir() || !st.getFluidState().isEmpty()) return false;
        if (st.getHardness(w, pos) < 0) return false;                 // bedrock etc.
        if (pos.equals(p.getBlockPos().down())) return false;         // nao quebra o chao onde voce pisa
        if (s.nukerOres && !ZyonEsp.isOre(st.getBlock())) return false;
        double d = Math.sqrt(sq(pos.getX() + 0.5 - p.getX()) + sq(pos.getY() + 0.5 - p.getEyeY())
                + sq(pos.getZ() + 0.5 - p.getZ()));
        return d <= Math.min(s.nukerRange, 16);
    }

    /** Blocos validos perto, do mais proximo pro mais longe (anel por anel, so ate achar o suficiente). */
    private static List<BlockPos> nukerCollect(ClientWorld w, ClientPlayerEntity p, DiscoverySettings s, int limit) {
        int r = Math.max(1, Math.min(16, s.nukerRange));
        BlockPos base = p.getBlockPos();
        List<BlockPos> list = new ArrayList<>();
        for (int ring = 0; ring <= r && list.size() < limit; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dy = -ring; dy <= ring; dy++) {
                    for (int dz = -ring; dz <= ring; dz++) {
                        if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) != ring) continue;
                        BlockPos pos = base.add(dx, dy, dz);
                        if (nukerValid(w, p, s, pos)) list.add(pos);
                    }
                }
            }
        }
        list.sort(Comparator.comparingDouble(b -> sq(b.getX() + 0.5 - p.getX()) + sq(b.getY() + 0.5 - p.getEyeY())
                + sq(b.getZ() + 0.5 - p.getZ())));
        return list;
    }

    private static Direction faceTo(ClientPlayerEntity p, BlockPos pos) {
        return Direction.getFacing(p.getX() - (pos.getX() + 0.5), p.getEyeY() - (pos.getY() + 0.5),
                p.getZ() - (pos.getZ() + 0.5));
    }

    /** Troca para a melhor ferramenta da hotbar para esse bloco. */
    private static void nukerTool(ClientPlayerEntity p, BlockState st) {
        int bestSlot = -1;
        float bestSpeed = p.getInventory().getStack(p.getInventory().getSelectedSlot()).getMiningSpeedMultiplier(st);
        for (int i = 0; i < 9; i++) {
            float sp = p.getInventory().getStack(i).getMiningSpeedMultiplier(st);
            if (sp > bestSpeed + 0.01f) {
                bestSpeed = sp;
                bestSlot = i;
            }
        }
        if (bestSlot >= 0) {
            if (nukerPrevSlot < 0) nukerPrevSlot = p.getInventory().getSelectedSlot();
            selectSlot(p, bestSlot);
        }
    }

    private static void nukerRestore(ClientPlayerEntity p) {
        if (nukerPrevSlot >= 0) {
            selectSlot(p, nukerPrevSlot);
            nukerPrevSlot = -1;
        }
    }

    private static void nuker(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.nuker) {
            nukerTarget = null;
            nukerRestore(p);
            return;
        }
        boolean creative = p.isCreative();
        int limit = Math.max(1, Math.min(300, s.nukerPerTick));

        // sobrevivencia: continua o bloco lento que ja esta quebrando
        if (!creative && nukerTarget != null && mc.interactionManager.isBreakingBlock()
                && nukerValid(w, p, s, nukerTarget)) {
            mc.interactionManager.updateBlockBreakingProgress(nukerTarget, faceTo(p, nukerTarget));
            p.swingHand(Hand.MAIN_HAND);
            return;
        }
        nukerTarget = null;

        List<BlockPos> list = nukerCollect(w, p, s, limit);
        if (list.isEmpty()) {
            nukerRestore(p);
            return;
        }
        int done = 0;
        BlockPos slow = null;
        for (BlockPos pos : list) {
            if (done >= limit) break;
            BlockState st = w.getBlockState(pos);
            if (st.isAir()) continue;
            if (s.nukerAutoTool) nukerTool(p, st);
            // blocos que quebram na hora (criativo ou ferramenta forte) saem varios por tick
            boolean instant = creative || st.calcBlockBreakingDelta(p, w, pos) >= 1.0f;
            if (!instant) {
                if (slow == null) slow = pos;
                continue;
            }
            Direction face = faceTo(p, pos);
            for (int c = 0; c < 6; c++) {
                mc.interactionManager.updateBlockBreakingProgress(pos, face);
                if (w.getBlockState(pos).isAir()) break;
            }
            done++;
        }
        if (done > 0) {
            p.swingHand(Hand.MAIN_HAND);
            return;
        }
        if (slow != null) {
            nukerTarget = slow;
            if (s.nukerAutoTool) nukerTool(p, w.getBlockState(slow));
            Direction face = faceTo(p, slow);
            for (int c = 0; c < 6; c++) {
                mc.interactionManager.updateBlockBreakingProgress(slow, face);
                if (mc.interactionManager.isBreakingBlock()) break;
            }
            p.swingHand(Hand.MAIN_HAND);
        }
    }

    // ---------- Freecam ----------

    public static void startTick(MinecraftClient mc) {
        DiscoverySettings s = ZyonClient.SETTINGS;
        if (s.freecam && fcStand != null && mc.currentScreen == null) {
            // o corpo do jogador fica parado enquanto a camera voa
            mc.options.forwardKey.setPressed(false);
            mc.options.backKey.setPressed(false);
            mc.options.leftKey.setPressed(false);
            mc.options.rightKey.setPressed(false);
            mc.options.jumpKey.setPressed(false);
            mc.options.sneakKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
            mc.options.attackKey.setPressed(false);
            mc.options.useKey.setPressed(false);
        }
    }

    private static void freecamStop(MinecraftClient mc, ClientPlayerEntity p) {
        if (fcStand != null && mc.getCameraEntity() == fcStand) mc.setCameraEntity(p);
        if (fcWorld != null && fcStand != null) {
            try {
                fcWorld.removeEntity(FC_ID, Entity.RemovalReason.DISCARDED);
            } catch (Throwable ignored) {
            }
        }
        fcStand = null;
        fcWorld = null;
    }

    private static void freecamTick(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.freecam) {
            if (fcStand != null) freecamStop(mc, p);
            return;
        }
        if (fcStand != null && s.freecamAutoExit && p.hurtTime > 0) {
            s.freecam = false;
            freecamStop(mc, p);
            ZyonData.say("Freecam fechada: seu corpo levou dano.");
            return;
        }
        if (fcStand != null && fcWorld != w) {
            fcStand = null;
            fcWorld = null;
        }
        if (fcStand == null) {
            try {
                ArmorStandEntity st = new ArmorStandEntity(EntityType.ARMOR_STAND, w);
                st.setId(FC_ID);
                st.setNoGravity(true);
                st.setInvisible(true);
                fcX = p.getX();
                fcY = p.getEyeY();
                fcZ = p.getZ();
                st.setPosition(fcX, fcY - st.getEyeHeight(EntityPose.STANDING), fcZ);
                st.setYaw(p.getYaw());
                st.setPitch(p.getPitch());
                fcYaw = p.getYaw();
                fcPitch = p.getPitch();
                fcBodyYaw = p.getYaw();
                fcBodyPitch = p.getPitch();
                w.addEntity(st);
                mc.setCameraEntity(st);
                fcStand = st;
                fcWorld = w;
            } catch (Throwable t) {
                s.freecam = false;
            }
            return;
        }
        if (mc.currentScreen == null) {
            double fwd = (ZyonClient.fcForward.isPressed() ? 1 : 0) - (ZyonClient.fcBack.isPressed() ? 1 : 0);
            double str = (ZyonClient.fcRight.isPressed() ? 1 : 0) - (ZyonClient.fcLeft.isPressed() ? 1 : 0);
            double vert = (ZyonClient.fcUp.isPressed() ? 1 : 0) - (ZyonClient.fcDown.isPressed() ? 1 : 0);
            double yaw = Math.toRadians(s.freecamFreezeBody ? fcYaw : p.getYaw());
            double mx = -Math.sin(yaw) * fwd - Math.cos(yaw) * str;
            double mz = Math.cos(yaw) * fwd - Math.sin(yaw) * str;
            double len = Math.sqrt(mx * mx + mz * mz);
            if (len > 1.0) {
                mx /= len;
                mz /= len;
            }
            double spd = 0.2 * Math.max(1, Math.min(10, s.freecamSpeed));
            fcX += mx * spd;
            fcZ += mz * spd;
            fcY += vert * spd;
        }
        fcStand.setPosition(fcX, fcY - fcStand.getEyeHeight(EntityPose.STANDING), fcZ);
        fcStand.setYaw(s.freecamFreezeBody ? fcYaw : p.getYaw());
        fcStand.setPitch(s.freecamFreezeBody ? fcPitch : p.getPitch());
        if (mc.getCameraEntity() != fcStand) mc.setCameraEntity(fcStand);
    }

    /**
     * Roda a cada quadro: passa o movimento do mouse para a camera e devolve o corpo
     * para o angulo em que ele estava, entao o personagem fisico nao gira.
     */
    public static void freecamFrame(MinecraftClient mc) {
        DiscoverySettings s = ZyonClient.SETTINGS;
        ClientPlayerEntity p = mc.player;
        if (!s.freecam || fcStand == null || p == null) return;
        if (s.freecamFreezeBody) {
            float dy = p.getYaw() - fcBodyYaw;
            float dp = p.getPitch() - fcBodyPitch;
            if (dy != 0.0f || dp != 0.0f) {
                fcYaw += dy;
                fcPitch = MathHelper.clamp(fcPitch + dp, -90.0f, 90.0f);
                p.setYaw(fcBodyYaw);
                p.setPitch(fcBodyPitch);
            }
            fcStand.setYaw(fcYaw);
            fcStand.setPitch(fcPitch);
        } else {
            fcStand.setYaw(p.getYaw());
            fcStand.setPitch(p.getPitch());
        }
    }

    public static boolean freecamActive() {
        return fcStand != null && ZyonClient.SETTINGS.freecam;
    }

    /** Distancia da camera livre ate o corpo. */
    public static double freecamDistance(ClientPlayerEntity p) {
        return Math.sqrt(sq(fcX - p.getX()) + sq(fcY - p.getEyeY()) + sq(fcZ - p.getZ()));
    }

    // ---------- Auto Bridge ----------

    /** Velocidade 1..10 vira espera em ticks (10 = mais rapido). */
    static int delayTicks(int speed) {
        return Math.max(0, (10 - Math.max(1, Math.min(10, speed))) / 2);
    }

    private static void autoBridge(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, DiscoverySettings s) {
        if (!s.autoBridge) {
            bridgeStatus = "-";
            return;
        }
        if (bridgeTimer-- > 0) return;
        int slot = findBuildBlock(p);
        if (slot < 0) {
            bridgeStatus = "sem bloco na hotbar";
            return;
        }

        // direcao em que voce quer andar (teclas), nao a velocidade: funciona agachado na borda
        double yaw = Math.toRadians(p.getYaw());
        double f = (mc.options.forwardKey.isPressed() ? 1 : 0) - (mc.options.backKey.isPressed() ? 1 : 0);
        double st = (mc.options.rightKey.isPressed() ? 1 : 0) - (mc.options.leftKey.isPressed() ? 1 : 0);
        double mx = -Math.sin(yaw) * f - Math.cos(yaw) * st;
        double mz = Math.cos(yaw) * f - Math.sin(yaw) * st;
        double len = Math.sqrt(mx * mx + mz * mz);
        if (len > 0) {
            mx /= len;
            mz /= len;
        }
        int by = MathHelper.floor(p.getY() - 1.0);
        List<BlockPos> cands = new ArrayList<>();
        cands.add(new BlockPos(MathHelper.floor(p.getX()), by, MathHelper.floor(p.getZ())));
        if (len > 0) {
            cands.add(new BlockPos(MathHelper.floor(p.getX() + mx * 0.9), by, MathHelper.floor(p.getZ() + mz * 0.9)));
        }
        boolean anyAir = false;
        for (BlockPos pos : cands) {
            if (!w.getBlockState(pos).isAir()) continue;
            anyAir = true;
            if (!w.getOtherEntities((Entity) null, new Box(pos)).isEmpty()) continue;
            if (placeBlock(mc, p, w, pos, slot, false)) {
                bridgeTimer = delayTicks(s.bridgeSpeed);
                bridgeStatus = "colocando";
                return;
            }
        }
        bridgeStatus = anyAir ? "sem bloco de apoio ao lado" : "chao ok";
    }

    static boolean placeBlock(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w, BlockPos pos, int slot, boolean rotate) {
        Direction[] dirs = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        for (Direction dir : dirs) {
            BlockPos n = pos.offset(dir);
            if (!w.getBlockState(n).isSolidBlock(w, n)) continue;
            Direction face = dir.getOpposite();
            Vec3d hitVec = Vec3d.ofCenter(n).add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5, face.getOffsetZ() * 0.5);
            int prev = p.getInventory().getSelectedSlot();
            selectSlot(p, slot);
            if (rotate) rotateTo(p, ZyonClient.SETTINGS, hitVec);
            mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, new BlockHitResult(hitVec, face, n, false));
            p.swingHand(Hand.MAIN_HAND);
            if (rotate) rotateBack(p, ZyonClient.SETTINGS);
            selectSlot(p, prev);
            return true;
        }
        return false;
    }

    private static boolean usableBlock(ItemStack st) {
        if (st.isEmpty() || !(st.getItem() instanceof BlockItem bi)) return false;
        Block b = bi.getBlock();
        if (b == Blocks.OBSIDIAN || b == Blocks.BEDROCK || b == Blocks.COBWEB) return false;
        return !(b instanceof FallingBlock) && !(b instanceof TntBlock) && !b.getDefaultState().hasBlockEntity();
    }

    private static int findBuildBlock(ClientPlayerEntity p) {
        int cur = p.getInventory().getSelectedSlot();
        if (usableBlock(p.getInventory().getStack(cur))) return cur;
        for (int i = 0; i < 9; i++) {
            if (usableBlock(p.getInventory().getStack(i))) return i;
        }
        return -1;
    }

    // ---------- Utilidades ----------

    public static int count(ClientPlayerEntity p, Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (st.isOf(item)) n += st.getCount();
        }
        return n;
    }

    public static int durabilityPercent(ItemStack st) {
        if (st.isEmpty() || !st.isDamageable() || st.getMaxDamage() <= 0) return 100;
        return 100 * (st.getMaxDamage() - st.getDamage()) / st.getMaxDamage();
    }

    public static PlayerEntity nearestEnemy(ClientPlayerEntity p, ClientWorld w, double r) {
        PlayerEntity best = null;
        double bd = 1e9;
        for (PlayerEntity e : w.getPlayers()) {
            if (e == p || !e.isAlive() || e.isSpectator() || ZyonData.isFriend(e)) continue;
            double d = p.distanceTo(e);
            if (d > r || d >= bd) continue;
            best = e;
            bd = d;
        }
        return best;
    }

    private static boolean isCrystalBase(ClientWorld w, BlockPos pos) {
        BlockState st = w.getBlockState(pos);
        if (!(st.isOf(Blocks.OBSIDIAN) || st.isOf(Blocks.BEDROCK))) return false;
        BlockPos a = pos.up();
        if (!w.getBlockState(a).isAir() || !w.getBlockState(a.up()).isAir()) return false;
        Box box = new Box(a.getX(), a.getY(), a.getZ(), a.getX() + 1, a.getY() + 2, a.getZ() + 1);
        return w.getOtherEntities((Entity) null, box).isEmpty();
    }

    static int findHotbar(ClientPlayerEntity p, Item item) {
        for (int i = 0; i < 9; i++) {
            if (p.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }

    static void selectSlot(ClientPlayerEntity p, int slot) {
        if (p.getInventory().getSelectedSlot() != slot) p.getInventory().setSelectedSlot(slot);
    }

    private static double sq(double v) { return v * v; }
}
