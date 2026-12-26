package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.horde.benediction.RogueUpgradeManager;
import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.merchant.WsVillagers;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.4 — L'ermite de la montagne (terrain : {@code gen/HermitPass}). Clic droit : il propose une quête ; un second clic l'accepte pour toute
 * l'équipe. Quatre quêtes, toujours facultatives : retrouver trois reliques cachées dans les salles, vaincre le Boss sans qu'aucun joueur
 * ne meure, le vaincre avant la fin d'un temps, rapporter un minerai de la mine abandonnée. Quête remplie et Boss vaincu : un coffre
 * (butin par joueur) apparaît près du Monolithe, avec des Sceaux de conquête et une bénédiction rare au moins pour chacun.
 */
public final class ConquestHermit {

    private ConquestHermit() { }

    static final String TAG = "ws_conquest_hermit";
    private static final Random RNG = new Random();
    private static final Item[] RELICS = {Items.ECHO_SHARD, Items.HEART_OF_THE_SEA, Items.NAUTILUS_SHELL};

    private enum St { IDLE, ACTIVE, DONE, FAILED }

    private static ConquestFortress fort;
    private static St st = St.IDLE;
    private static UUID hermit;
    /** Temps restant pour vaincre le Boss (ticks). */
    private static int timeLeft;
    private static boolean carried, rewarded;
    private static long ticks;
    private static BlockPos chest;
    /** Reliques restantes : place → rang dans {@link #RELICS} ; entité affichée. */
    private static final Map<BlockPos, Integer> HIDDEN = new HashMap<>();
    private static final Map<BlockPos, UUID> SHOWN = new HashMap<>();
    /** Joueurs qui ont déjà entendu la proposition : instant du clic (évite d'accepter sur un double-clic). */
    private static final Map<UUID, Long> OFFERED = new HashMap<>();
    private static final Set<UUID> HINTED = new HashSet<>(), BLESS = new HashSet<>();

    static void clear(ServerLevel l) {
        if (l != null) {
            for (UUID id : SHOWN.values()) { Entity e = l.getEntity(id); if (e != null) e.discard(); }
            Entity h = hermit == null ? null : WsVillagers.find(l, hermit);
            if (h != null) h.discard();
        }
        fort = null;
        st = St.IDLE;
        hermit = null;
        timeLeft = 0;
        carried = false;
        rewarded = false;
        chest = null;
        HIDDEN.clear();
        SHOWN.clear();
        OFFERED.clear();
        HINTED.clear();
        BLESS.clear();
    }

    /** Début d'une forteresse : l'ermite s'installe dans son camp. */
    static void begin(ServerLevel l, ConquestFortress f) {
        clear(l);
        if (f.gen.hermit == null) return;
        fort = f;
        spawn(l);
    }

    private static BlockPos at(int[] c) { return fort.world(c[0], c[1], c[2]); }

    private static String quest() { return fort.gen.hermitQuest; }

    private static void spawn(ServerLevel l) {
        BlockPos p = at(fort.gen.hermit);
        Villager v = EntityType.VILLAGER.create(l);
        if (v == null) return;
        float yaw = Direction.fromDelta(fort.gen.hermit[3], 0, fort.gen.hermit[4]).toYRot();
        v.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw, 0);
        v.setYHeadRot(yaw);
        v.setYBodyRot(yaw);
        VillagerType type = switch (fort.gen.theme.id) {
            case "frost" -> VillagerType.SNOW;
            case "desert" -> VillagerType.DESERT;
            case "ruins" -> VillagerType.SWAMP;
            case "nether" -> VillagerType.SAVANNA;
            default -> VillagerType.TAIGA;
        };
        v.setVillagerData(v.getVillagerData().setType(type).setProfession(VillagerProfession.NITWIT).setLevel(1));
        v.setNoAi(true);
        v.setInvulnerable(true);
        v.setPersistenceRequired();
        v.setCustomName(WSLang.c("conquest.hermit.name"));
        v.setCustomNameVisible(true);
        v.getPersistentData().putBoolean(TAG, true);
        v.getPersistentData().putBoolean("ws_horde_unit", true);   // retiré avec les restes de partie
        Entity placed = WsVillagers.summon(l, v);
        hermit = (placed != null ? placed : v).getUUID();
    }

    /** Commande de test : place de l'ermite, ou null s'il n'y en a pas dans cette forteresse. */
    public static BlockPos where() { return fort == null ? null : at(fort.gen.hermitDoor); }

    // ─── Dialogue ───

    private static void say(ServerPlayer p, String key, Object... args) {
        p.sendSystemMessage(WSLang.c("conquest.hermit.says", WSLang.t(key, args)));
    }

    private static void sayAll(ServerLevel l, String key, Object... args) {
        for (ServerPlayer p : l.players()) if (ConquestManager.member(p.getUUID())) say(p, key, args);
    }

    private static int minutes() { return fort.gen.floorsCount >= 3 ? 4 : 3; }

    /** @return vrai si l'entité visée est l'ermite (le clic est alors annulé). */
    static boolean interact(ServerPlayer p, Entity target, InteractionHand hand) {
        if (!target.getPersistentData().getBoolean(TAG)) return false;
        if (hand != InteractionHand.MAIN_HAND || fort == null || !ConquestManager.member(p.getUUID())) return true;
        ServerLevel l = p.serverLevel();
        long now = l.getGameTime();
        switch (st) {
            case IDLE -> {
                if (!ConquestRun.climbing()) { say(p, "conquest.hermit.late"); break; }
                Long t = OFFERED.get(p.getUUID());
                if (t == null) {
                    OFFERED.put(p.getUUID(), now);
                    say(p, "conquest.hermit.hello");
                    say(p, "conquest.hermit." + quest() + ".offer", minutes());
                    p.sendSystemMessage(WSLang.c("conquest.hermit.accept"));
                } else if (now - t >= 15) accept(l, p);
                else return true;
            }
            case ACTIVE -> {
                if (carried) finish(l);
                else say(p, "conquest.hermit." + quest() + ".wait", minutes(), HIDDEN.size());
            }
            case DONE -> say(p, rewarded ? "conquest.hermit.farewell" : "conquest.hermit.done_wait");
            case FAILED -> say(p, "conquest.hermit.failed");
        }
        l.playSound(null, target.blockPosition(), st == St.FAILED ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1f, 0.75f);
        return true;
    }

    private static void accept(ServerLevel l, ServerPlayer p) {
        st = St.ACTIVE;
        timeLeft = minutes() * 60 * 20;
        switch (quest()) {
            case "relics" -> hide(l);
            case "mine" -> {
                if (ConquestCave.minedSome()) carried = true;   // l'équipe a déjà un minerai de la mine sur elle
                else give(p, ConquestLoot.stack("wavesurvivor:conquest_breach_charge", 1));
            }
            default -> { }
        }
        for (ServerPlayer o : l.players()) {
            if (!ConquestManager.member(o.getUUID())) continue;
            o.sendSystemMessage(WSLang.c("conquest.hermit.accepted", p.getGameProfile().getName(), WSLang.t("conquest.hermit." + quest() + ".goal", minutes())));
            o.playNotifySound(SoundEvents.UI_TOAST_IN, SoundSource.PLAYERS, 1f, 0.8f);
        }
        if (carried) finish(l);
        else say(p, "conquest.hermit." + quest() + ".go", minutes());
    }

    // ─── Suivi ───

    /** Appelé toutes les 10 ticks par ConquestRun. */
    static void tick(ServerLevel l, List<ServerPlayer> team) {
        if (fort == null) return;
        ticks++;
        for (ServerPlayer p : team) {
            if (BLESS.contains(p.getUUID()) && !RogueUpgradeManager.choosing(p.getUUID())) {   // jamais par-dessus un choix en cours : il serait perdu
                BLESS.remove(p.getUUID());
                RogueUpgradeManager.openMenu(p, ConquestRules.virtualWave(fort.n, fort.gen.floorsCount - 1) + 10, ConquestRules.blessInt("hermitRarity", 1));
            }
            if (st == St.IDLE && fort.gen.hermitStart != null && ConquestRun.climbing()
                    && p.distanceToSqr(Vec3.atCenterOf(at(fort.gen.hermitStart))) < 7 * 7 && HINTED.add(p.getUUID())) p.displayClientMessage(WSLang.c("conquest.hermit.trail"), true);
        }
        if (ticks % 2 == 0) look(l, team);
        if (st == St.ACTIVE) follow(l, team);
        if (st == St.DONE && !rewarded && ConquestRun.summitCleared()) reward(l);
    }

    /** L'ermite suit des yeux le joueur le plus proche ; étincelles tant qu'il a une quête à proposer. */
    private static void look(ServerLevel l, List<ServerPlayer> team) {
        BlockPos p = at(fort.gen.hermit);
        ServerPlayer near = null;
        for (ServerPlayer o : team) if (o.distanceToSqr(Vec3.atCenterOf(p)) < 12 * 12 && (near == null || o.distanceToSqr(Vec3.atCenterOf(p)) < near.distanceToSqr(Vec3.atCenterOf(p)))) near = o;
        if (near == null) return;
        Entity h = hermit == null ? null : WsVillagers.find(l, hermit);
        if (h == null) { spawn(l); return; }
        float yaw = (float) Math.toDegrees(Math.atan2(-(near.getX() - h.getX()), near.getZ() - h.getZ()));
        h.setYRot(yaw);
        h.setYHeadRot(yaw);
        h.setYBodyRot(yaw);
        if (st == St.IDLE && ConquestRun.climbing()) l.sendParticles(ParticleTypes.HAPPY_VILLAGER, h.getX(), h.getY() + 2.1, h.getZ(), 2, 0.25, 0.15, 0.25, 0);
    }

    private static void follow(ServerLevel l, List<ServerPlayer> team) {
        switch (quest()) {
            case "relics" -> relics(l, team);
            case "flawless" -> { if (ConquestRun.summitCleared()) finish(l); }
            case "timed" -> {
                if (ConquestRun.summitCleared()) finish(l);
                else if (ConquestRun.bossFight() && !ConquestBossCine.active()) {   // la mise en scène de l'entrée ne compte pas
                    timeLeft -= 10;
                    if (timeLeft <= 0) fail(l, "conquest.hermit.timed.fail");
                    else if (timeLeft == 600) for (ServerPlayer p : team) p.displayClientMessage(WSLang.c("conquest.hermit.timed.soon"), true);
                }
            }
            default -> { }
        }
    }

    /** Un joueur est mort (vie perdue ou mise à terre). */
    static void onDeath(ServerPlayer p) {
        if (fort != null && st == St.ACTIVE && "flawless".equals(quest()) && !ConquestRun.summitCleared()) fail(p.serverLevel(), "conquest.hermit.flawless.fail", p.getGameProfile().getName());
    }

    /** Un minerai de la mine abandonnée vient d'être extrait. */
    static void mined(ServerPlayer p) {
        if (fort == null || st != St.ACTIVE || carried || !"mine".equals(quest())) return;
        carried = true;
        for (ServerPlayer o : p.serverLevel().players()) if (ConquestManager.member(o.getUUID())) o.sendSystemMessage(WSLang.c("conquest.hermit.mine.got", p.getGameProfile().getName()));
    }

    private static void finish(ServerLevel l) {
        st = St.DONE;
        for (ServerPlayer p : l.players()) if (ConquestManager.member(p.getUUID())) {
            p.sendSystemMessage(WSLang.c(ConquestRun.summitCleared() ? "conquest.hermit.done_now" : "conquest.hermit.done"));
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1.2f);
        }
    }

    private static void fail(ServerLevel l, String key, Object... args) {
        st = St.FAILED;
        sayAll(l, key, args);
    }

    // ─── Récompense ───

    private static void reward(ServerLevel l) {
        rewarded = true;
        BlockPos c = fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ);
        for (int[] o : new int[][]{{3, 0}, {-3, 0}, {3, 2}, {-3, 2}, {3, -2}, {-3, -2}, {4, 0}, {-4, 0}}) {
            BlockPos p = c.offset(o[0], 0, o[1]);
            if (!l.getBlockState(p).canBeReplaced() || !l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP)) continue;
            l.setBlock(p, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, o[0] > 0 ? Direction.WEST : Direction.EAST), 3);
            if (l.getBlockEntity(p) instanceof Container ct) {
                ConquestLoot.fill(ct, fort.n, ConquestLoot.Chest.SECRET, RNG);
                ConquestChests.track(ct, p, ConquestLoot.Chest.SECRET, fort.n, false);
            }
            chest = p;
            l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 50, 0.5, 0.8, 0.5, 0.25);
            l.playSound(null, p, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1f, 1.5f);
            break;
        }
        int seals = 4 + fort.n / 2;
        for (ServerPlayer p : l.players()) {
            if (!ConquestManager.member(p.getUUID())) continue;
            give(p, ConquestLoot.stack("wavesurvivor:conquest_seal", seals));
            p.sendSystemMessage(WSLang.c("conquest.hermit.reward", seals));
            BLESS.add(p.getUUID());
        }
        ConquestChronicle.event("event", "chronicle.ev.hermit", WSLang.t("conquest.hermit." + quest() + ".title"), fort.n);
    }

    private static void give(ServerPlayer p, ItemStack s) { if (!s.isEmpty() && !p.getInventory().add(s)) p.drop(s, false); }

    // ─── Les trois reliques ───

    /** Trois reliques dans trois salles différentes, de préférence à des étages différents, jamais sous l'étage en cours. */
    private static void hide(ServerLevel l) {
        List<FortressGen.Room> rooms = new ArrayList<>();
        int low = Math.max(0, ConquestRun.floorNow());
        for (FortressGen.Room rm : fort.gen.rooms)
            if (rm.k >= low) switch (rm.kind) {
                case COMBAT, GALLERY, CHEST, ALTAR, ELITE, ENCHANT, WARFORGE, CHAPEL_GRACE, CHAPEL_TAINT -> rooms.add(rm);
                default -> { }
            }
        Collections.shuffle(rooms, RNG);
        int[] used = new int[fort.gen.floorsCount];
        for (int i = 0; i < RELICS.length; i++) {
            BlockPos at = null;
            while (at == null && !rooms.isEmpty()) {
                FortressGen.Room rm = rooms.stream().min(java.util.Comparator.comparingInt(x -> used[x.k])).orElseThrow();
                rooms.remove(rm);
                at = nook(l, rm);
                if (at != null) used[rm.k]++;
            }
            if (at != null) HIDDEN.put(at, i);
        }
        if (HIDDEN.isEmpty()) finish(l);   // aucune salle libre : l'équipe n'y est pour rien
        total = HIDDEN.size();
    }

    private static int total;

    /** Recoin d'une salle : case au sol que l'on rejoint à pied depuis le milieu, serrée contre des murs ou des meubles. */
    private static BlockPos nook(ServerLevel l, FortressGen.Room rm) {
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (int x = rm.a0(); x <= rm.a1(); x++) for (int z = rm.b0(); z <= rm.b1(); z++) {   // départ : la case libre la plus proche du milieu
            BlockPos p = fort.world(x, rm.y0 + 1, z);
            if (free(l, p) && (q.isEmpty() || d2(p, rm) < d2(q.peek(), rm))) { q.clear(); q.add(p); }
        }
        if (q.isEmpty()) return null;
        BlockPos lo = fort.world(rm.a0(), 0, rm.b0()), hi = fort.world(rm.a1(), 0, rm.b1());
        seen.add(q.peek());
        List<BlockPos> best = new ArrayList<>();
        int score = 0;
        while (!q.isEmpty()) {
            BlockPos p = q.poll();
            int k = 0;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos o = p.relative(d);
                if (!l.getBlockState(o).getCollisionShape(l, o).isEmpty()) k++;
                else if (o.getX() >= lo.getX() && o.getX() <= hi.getX() && o.getZ() >= lo.getZ() && o.getZ() <= hi.getZ() && free(l, o) && seen.add(o)) q.add(o);
            }
            if (k > score) { score = k; best.clear(); }
            if (k == score) best.add(p);
        }
        return best.isEmpty() ? null : best.get(RNG.nextInt(best.size()));
    }

    private static double d2(BlockPos p, FortressGen.Room rm) { return p.distSqr(fort.world(rm.cx, rm.y0 + 1, rm.cz)); }

    private static boolean free(ServerLevel l, BlockPos p) {
        return l.getBlockState(p).getCollisionShape(l, p).isEmpty() && l.getFluidState(p).isEmpty() && l.getBlockState(p.above()).getCollisionShape(l, p.above()).isEmpty()
                && l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP);
    }

    /** Une relique luit et tinte quand on approche ; on la prend en passant dessus. */
    private static void relics(ServerLevel l, List<ServerPlayer> team) {
        for (BlockPos p : new ArrayList<>(HIDDEN.keySet())) {
            double near = 1e9;
            ServerPlayer who = null;
            for (ServerPlayer o : team) {
                double d = o.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                if (Math.abs(o.getY() - p.getY()) < 3 && d < near) { near = d; who = o; }
            }
            if (near > 32 * 32) continue;
            show(l, p);
            if (near < 1.7 * 1.7) { take(l, p, who); continue; }
            if (near < 14 * 14 && ticks % 2 == 0) l.sendParticles(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 1, 0.2, 0.25, 0.2, 0.005);
            if (near < 9 * 9 && ticks % 4 == 0) l.playSound(null, p, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2f, near < 16 ? 1.5f : near < 36 ? 1.2f : 0.9f);
        }
    }

    private static void show(ServerLevel l, BlockPos p) {
        UUID id = SHOWN.get(p);
        if (id != null && l.getEntity(id) != null) return;
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(0.5), x -> x.getPersistentData().getBoolean(TAG))) e.discard();   // jamais deux au même endroit
        ItemEntity e = new ItemEntity(l, p.getX() + 0.5, p.getY() + 0.15, p.getZ() + 0.5, new ItemStack(RELICS[HIDDEN.get(p)]), 0, 0, 0);
        e.setNeverPickUp();
        e.setUnlimitedLifetime();
        e.setNoGravity(true);
        e.setInvulnerable(true);
        e.getPersistentData().putBoolean(TAG, true);
        l.addFreshEntity(e);
        SHOWN.put(p, e.getUUID());
    }

    private static void take(ServerLevel l, BlockPos p, ServerPlayer who) {
        Entity e = SHOWN.containsKey(p) ? l.getEntity(SHOWN.remove(p)) : null;
        if (e != null) e.discard();
        HIDDEN.remove(p);
        l.sendParticles(ParticleTypes.WAX_OFF, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 14, 0.3, 0.3, 0.3, 0.1);
        l.playSound(null, p, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1f, 1.3f);
        for (ServerPlayer o : l.players()) if (ConquestManager.member(o.getUUID())) o.sendSystemMessage(WSLang.c("conquest.hermit.relics.found", who.getGameProfile().getName(), total - HIDDEN.size(), total));
        if (HIDDEN.isEmpty()) finish(l);
    }

    // ─── Encart à l'écran ───

    /** Ligne de la quête dans l'encart (vide = aucune quête acceptée). */
    static String hud() {
        if (fort == null || st == St.IDLE || rewarded) return "";
        if (st == St.DONE) return WSLang.t("conquest.hermit.hud.done");
        if (st == St.FAILED) return WSLang.t("conquest.hermit.hud.failed");
        return switch (quest()) {
            case "relics" -> WSLang.t("conquest.hermit.hud.relics", total - HIDDEN.size(), total);
            case "flawless" -> WSLang.t("conquest.hermit.hud.flawless");
            case "timed" -> ConquestRun.bossFight() ? WSLang.t("conquest.hermit.hud.timed", timeLeft / 1200, String.format("%02d", timeLeft / 20 % 60))
                    : WSLang.t("conquest.hermit.hud.timed_wait", minutes());
            default -> WSLang.t(carried ? "conquest.hermit.hud.mine_back" : "conquest.hermit.hud.mine");
        };
    }

    /** 0 = en cours, 1 = remplie, 2 = ratée. */
    static int hudState() { return st == St.DONE ? 1 : st == St.FAILED ? 2 : 0; }
}
