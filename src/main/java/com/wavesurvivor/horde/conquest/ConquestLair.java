package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * 2.3 — LE REPAIRE : passage secret creusé dans la montagne (1 forteresse de montagne sur 2, jamais la 1re ni une forteresse
 * de boss ; voir {@code FortressGen.lair()}). Une faille au pied d'une pente (un peu de vent et de poussière en sortent) mène par
 * un boyau à une salle en dôme. Le premier joueur qui y entre : le boyau se referme (grille), un élite renforcé (le plus fort du
 * pool, PV et dégâts de la chasse ×1,5, 2 compétences de plus) apparaît, barre de vie. Victoire : la grille se lève, roulette des
 * bénédictions (rare au moins) pour toute l'équipe et un coffre de butin de salle secrète (par joueur). Si plus personne n'est dans
 * la salle pendant 30 s, le Repaire se rendort (le gardien disparaît, la grille se lève) et on peut revenir.
 */
public final class ConquestLair {

    private ConquestLair() { }

    private enum St { IDLE, FIGHT, DONE }

    private static final Random RNG = new Random();
    private static ConquestFortress fort;
    private static St st = St.IDLE;
    private static UUID keeper;
    private static int away;
    private static long ticks;
    private static ServerBossEvent bar;

    static void clear() {
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        fort = null;
        st = St.IDLE;
        keeper = null;
        away = 0;
    }

    /** Début d'une forteresse. */
    static void begin(ConquestFortress f) {
        clear();
        if (f.gen.lair != null) fort = f;
    }

    /** Entrée du Repaire de la forteresse en cours (commande de test), ou null. */
    public static BlockPos mouthPos() {
        if (fort == null) return null;
        int[] m = fort.gen.lairMouth;
        return fort.world(m[0], m[1], m[2]);
    }

    /** Entrée à trouver (Boussole des profondeurs) : null sans Repaire ou une fois son gardien vaincu. */
    static BlockPos toFind() { return st == St.DONE ? null : mouthPos(); }

    private static BlockPos center() { int[] c = fort.gen.lair; return fort.world(c[0], c[1], c[2]); }

    private static boolean inChamber(Entity e, double extra) {
        BlockPos c = center();
        int R = fort.gen.lair[3];
        return Math.hypot(e.getX() - c.getX() - 0.5, e.getZ() - c.getZ() - 0.5) <= R + extra && e.getY() >= c.getY() - 2 && e.getY() <= c.getY() + 9;
    }

    /** Appelé toutes les 10 ticks par ConquestRun. */
    static void tick(ServerLevel l, List<ServerPlayer> team) {
        if (fort == null) return;
        ticks++;
        if (st != St.DONE) hint(l, team);
        switch (st) {
            case IDLE -> {
                for (ServerPlayer p : team) if (inChamber(p, -0.5)) { start(l, team); break; }
            }
            case FIGHT -> fight(l, team);
            default -> { }
        }
    }

    /** Indices à l'entrée : un souffle d'air et de poussière qui sort de la faille. */
    private static void hint(ServerLevel l, List<ServerPlayer> team) {
        int[] m = fort.gen.lairMouth;
        BlockPos mp = fort.world(m[0], m[1], m[2]), c = center();
        boolean near = false;
        for (ServerPlayer p : team) if (p.distanceToSqr(mp.getX(), mp.getY(), mp.getZ()) < 40 * 40) { near = true; break; }
        if (!near) return;
        double dx = mp.getX() - c.getX(), dz = mp.getZ() - c.getZ(), len = Math.max(1, Math.hypot(dx, dz));
        double vx = dx / len * 0.12, vz = dz / len * 0.12;
        double x = mp.getX() + 0.5, y = mp.getY() + 0.6 + RNG.nextDouble() * 1.4, z = mp.getZ() + 0.5;
        l.sendParticles(ParticleTypes.CLOUD, x, y, z, 0, vx, 0.01, vz, 1);   // compte 0 : (vx, vy, vz) = vitesse
        l.sendParticles(ParticleTypes.WHITE_ASH, x, y, z, 4, 0.4, 0.5, 0.4, 0.02);
        if (ticks % 8 == 0) l.playSound(null, mp, SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.6f, 0.7f);
    }

    private static void start(ServerLevel l, List<ServerPlayer> team) {
        int vw = ConquestRules.virtualWave(fort.n, fort.gen.floorsCount - 1);
        HordeEntity best = null;
        for (HordeEntity t : ConquestRules.pool(vw)) if (best == null || ConquestRules.cost(t) > ConquestRules.cost(best)) best = t;
        if (best == null) { st = St.DONE; return; }
        var c = ConquestRules.cfg();
        LivingEntity le = ConquestRun.spawnUnit(l, best, center(), c.huntHpMult * 1.5, c.huntDamageMult * 1.5, false);
        if (le == null) { st = St.DONE; return; }
        le.setCustomName(WSLang.c("conquest.lair.boss_name", le.getType().getDescription().getString()).copy().withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
        le.setCustomNameVisible(true);
        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, false, false));
        le.getPersistentData().putBoolean("ws_elite", true);
        ConquestRun.giveSkills(le, c.eliteSkills, ConquestRun.eliteSkillCount() + 2);
        keeper = le.getUUID();
        st = St.FIGHT;
        away = 0;
        bar = new ServerBossEvent(le.getDisplayName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
        gate(l, true);
        BlockPos cp = center();
        l.sendParticles(ParticleTypes.REVERSE_PORTAL, cp.getX() + 0.5, cp.getY() + 1, cp.getZ() + 0.5, 60, 0.6, 1, 0.6, 0.1);
        l.playSound(null, cp, SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1f, 1.1f);
        for (ServerPlayer p : team) {
            if (!inChamber(p, 12)) continue;
            p.connection.send(new ClientboundSetTitleTextPacket(WSLang.c("conquest.lair.title")));
            p.connection.send(new ClientboundSetSubtitleTextPacket(WSLang.c("conquest.lair.sub")));
        }
    }

    private static void fight(ServerLevel l, List<ServerPlayer> team) {
        Entity e = keeper != null ? l.getEntity(keeper) : null;
        if (!(e instanceof LivingEntity le) || !le.isAlive()) { win(l); return; }
        // Le gardien reste dans sa salle
        if (!inChamber(le, 1.5)) {
            BlockPos c = center();
            le.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            le.fallDistance = 0;
            le.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
        }
        // Barre de vie pour ceux qui sont dans la salle ou le boyau
        bar.setProgress(Math.max(0, Math.min(1, le.getHealth() / le.getMaxHealth())));
        boolean any = false;
        for (ServerPlayer p : team) {
            boolean in = inChamber(p, 1);
            if (in) any = true;
            if (inChamber(p, 14)) bar.addPlayer(p); else bar.removePlayer(p);
        }
        if (any) { away = 0; return; }
        if (++away < 60) return;   // 30 s sans personne dans la salle : le Repaire se rendort
        le.discard();
        keeper = null;
        bar.removeAllPlayers();
        bar = null;
        gate(l, false);
        st = St.IDLE;
        for (ServerPlayer p : team) if (inChamber(p, 30)) p.displayClientMessage(WSLang.c("conquest.lair.reset"), true);
    }

    private static void win(ServerLevel l) {
        st = St.DONE;
        keeper = null;
        if (bar != null) { bar.removeAllPlayers(); bar = null; }
        gate(l, false);
        BlockPos cp = center();
        // Coffre de butin (par joueur), au centre de l'arène
        l.setBlock(cp, Blocks.CHEST.defaultBlockState(), 3);
        if (l.getBlockEntity(cp) instanceof Container ct) {
            ConquestLoot.fill(ct, fort.n, ConquestLoot.Chest.SECRET, RNG);
            ConquestChests.track(ct, cp, ConquestLoot.Chest.SECRET, fort.n, false);
        }
        l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, cp.getX() + 0.5, cp.getY() + 1, cp.getZ() + 0.5, 60, 0.6, 1, 0.6, 0.3);
        l.playSound(null, cp, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
        // Bénédiction permanente pour toute l'équipe : roulette, rare au moins
        int vw = ConquestRules.virtualWave(fort.n, fort.gen.floorsCount - 1) + 10;
        for (ServerPlayer p : l.players()) {
            if (!ConquestManager.member(p.getUUID())) continue;
            p.sendSystemMessage(WSLang.c("conquest.lair.won"));
            com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, vw, ConquestRules.blessInt("lairRarity", 1));
        }
    }

    /** Grille du boyau : posée (fermé) ou retirée (ouvert). */
    private static void gate(ServerLevel l, boolean close) {
        List<BlockPos> set = new ArrayList<>();
        for (int[] g : fort.gen.lairGate) {
            BlockPos p = fort.world(g[0], g[1], g[2]);
            BlockState s = l.getBlockState(p);
            if (close && (s.isAir() || s.is(Blocks.COBWEB))) { l.setBlock(p, Blocks.IRON_BARS.defaultBlockState(), 3); set.add(p); }
            else if (!close && s.is(Blocks.IRON_BARS)) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
        for (BlockPos p : set) {
            BlockState s = l.getBlockState(p), up = Block.updateFromNeighbourShapes(s, l, p);
            if (up != s) l.setBlock(p, up, 3);
        }
        if (!fort.gen.lairGate.isEmpty()) {
            int[] g = fort.gen.lairGate.get(0);
            l.playSound(null, fort.world(g[0], g[1], g[2]), close ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.5f, 0.6f);
        }
    }
}
