package com.wavesurvivor.horde.kingdom;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.boss.BossManager;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.horde.spawn.MobRegistry;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — UNITÉS QUI NE SUIVENT PAS LE CHEMIN (Kingdom et Siège de la Faille).
 * <ul>
 *   <li><b>Objectif de marche prioritaire</b> ({@link MarchGoal}) : posé sur chaque unité en marche, priorité 0, il bloque les autres
 *   objectifs de déplacement (IA de boss d'un autre mod, errance…). Les slimes et cubes de magma (déplacement par sauts, qui ignore la
 *   navigation) sont dirigés à la main vers le point visé.</li>
 *   <li><b>Filet de sécurité de fin d'Assaut</b> ({@link #tick}) : quand il ne reste que quelques unités ou boss, loin de tout joueur,
 *   sans progresser vers le Monolithe pendant 45 s, ils sont attirés de force près du Monolithe ; si rien ne bouge encore 60 s plus tard,
 *   l'Assaut est clos (récompense conservée).</li>
 * </ul>
 * La téléportation en avant sur le chemin d'une unité qui ne progresse plus est faite par {@link KingdomMarch}.
 */
final class KingdomStuckGuard {

    private KingdomStuckGuard() {}

    // ─── Objectif de marche prioritaire ───

    private static final Set<UUID> GOAL_SET = new HashSet<>();
    private static Method slimeDir, slimeMove;
    private static boolean slimeBroken;

    /** Pose l'objectif de marche (une fois par unité). */
    static void addMarchGoal(Mob m) {
        if (!GOAL_SET.add(m.getUUID())) return;
        try {
            m.goalSelector.addGoal(0, new MarchGoal(m));
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.debug("[Kingdom] Objectif de marche impossible sur {} : {}", m.getType(), t.toString());
        }
    }

    static void clear() {
        GOAL_SET.clear();
        stuckTicks = 0;
        pulled = false;
        lastSum = -1;
    }

    /** Slime / cube de magma : saut vers {@code to} (le contrôle de mouvement des slimes ignore la navigation). */
    private static void steerSlime(Slime s, Vec3 to) {
        if (slimeBroken) return;
        try {
            if (slimeDir == null) {
                Class<?> mc = Class.forName("net.minecraft.world.entity.monster.Slime$SlimeMoveControl");
                slimeDir = ObfuscationReflectionHelper.findMethod(mc, "m_33672_", float.class, boolean.class);
                slimeMove = ObfuscationReflectionHelper.findMethod(mc, "m_33670_", double.class);
            }
            Object ctl = s.getMoveControl();
            if (!slimeDir.getDeclaringClass().isInstance(ctl)) return;
            float yaw = (float) (Math.toDegrees(Math.atan2(to.z - s.getZ(), to.x - s.getX())) - 90.0);
            s.setYRot(yaw);
            s.setYHeadRot(yaw);
            slimeDir.invoke(ctl, yaw, false);
            slimeMove.invoke(ctl, 1.0);
        } catch (Throwable t) {
            slimeBroken = true;
            WaveSurvivorMod.LOGGER.warn("[Kingdom] Pilotage des slimes impossible ({}), seule la téléportation les fera avancer.", t.toString());
        }
    }

    /** Priorité 0, MOVE + LOOK (+ JUMP pour les slimes) : tant que l'unité marche, son IA ne la détourne pas du chemin. */
    static final class MarchGoal extends Goal {
        private final Mob mob;

        MarchGoal(Mob m) {
            this.mob = m;
            setFlags(m instanceof Slime ? EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP) : EnumSet.of(Flag.MOVE));
        }

        @Override public boolean canUse() { return KingdomMarch.isMarching(mob.getUUID()); }

        @Override public boolean canContinueToUse() { return canUse(); }

        @Override public boolean requiresUpdateEveryTick() { return mob instanceof Slime; }

        @Override
        public void tick() {
            Vec3 to = KingdomMarch.marchTarget(mob.getUUID());
            if (to == null) return;
            if (mob instanceof Slime s) steerSlime(s, to);
            else if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(to.x, to.y, to.z, 1.0);
        }
    }

    // ─── Filet de sécurité de fin d'Assaut ───

    private static final int FEW = 3, PULL_AFTER = 45 * 20, CLOSE_AFTER = 60 * 20;
    private static int stuckTicks;
    private static boolean pulled;
    private static double lastSum = -1;

    /** Unités d'Assaut encore en vie dans le monde du royaume : celles de la horde et les boss d'assaut. */
    private static List<Mob> remaining(ServerLevel level) {
        List<Mob> out = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (var en : MobRegistry.entries()) if (seen.add(en.getKey()) && level.getEntity(en.getKey()) instanceof Mob m && m.isAlive()) out.add(m);
        for (UUID id : BossManager.activeBossIds()) if (!RaidManager.isArenaBoss(id) && seen.add(id) && level.getEntity(id) instanceof Mob m && m.isAlive()) out.add(m);
        return out;
    }

    /**
     * Appelé toutes les secondes pendant un Assaut dont toutes les unités sont sorties.
     * @return vrai si l'Assaut a été clos de force (unités retirées)
     */
    static boolean tick(ServerLevel level, BlockPos center, int engage) {
        List<Mob> left = remaining(level);
        if (left.isEmpty() || left.size() > FEW) { reset(); return false; }
        Vec3 c = Vec3.atBottomCenterOf(center);
        double sum = 0;
        for (Mob m : left) {
            for (Player p : level.players()) if (p.isAlive() && !p.isSpectator() && p.distanceToSqr(m) < 24 * 24) { reset(); return false; }   // on les combat
            sum += Math.sqrt(m.distanceToSqr(c));
        }
        if (lastSum < 0 || sum < lastSum - 3) { lastSum = sum; stuckTicks = 0; return false; }   // ils avancent
        stuckTicks += 20;
        if (!pulled && stuckTicks >= PULL_AFTER) {
            pulled = true;
            stuckTicks = 0;
            for (Mob m : left) pull(level, m, center, engage);
            com.wavesurvivor.network.EventFeedPacket.toAll(level.getServer(), WSLang.c("kingdom.stuck_pulled", left.size()),
                    "minecraft:ender_pearl", com.wavesurvivor.network.EventFeedPacket.DANGER, false);
            com.wavesurvivor.horde.watchdog.PhaseWatchdog.record("kingdom", KingdomManager.watchPhase(), "few_stuck " + left.size(), "pulled");
            return false;
        }
        if (pulled && stuckTicks >= CLOSE_AFTER) {
            for (Mob m : left) {
                level.sendParticles(ParticleTypes.PORTAL, m.getX(), m.getY() + 1, m.getZ(), 30, 0.4, 0.8, 0.4, 0.3);
                MobRegistry.remove(m.getUUID());
                if (BossManager.isBoss(m.getUUID())) BossManager.onBossDeath(m.getUUID());
                m.discard();
            }
            com.wavesurvivor.network.EventFeedPacket.toAll(level.getServer(), WSLang.c("kingdom.stuck_closed"),
                    "minecraft:clock", com.wavesurvivor.network.EventFeedPacket.KINGDOM, false);
            com.wavesurvivor.horde.watchdog.PhaseWatchdog.record("kingdom", KingdomManager.watchPhase(), "few_stuck " + left.size(), "assault_closed");
            reset();
            return true;
        }
        return false;
    }

    private static void reset() {
        stuckTicks = 0;
        pulled = false;
        lastSum = -1;
    }

    /** Amène l'unité à portée d'engagement du Monolithe, sur le terrain, avec particules d'apparition. */
    private static void pull(ServerLevel level, Mob m, BlockPos center, int engage) {
        double a = Math.atan2(m.getZ() - center.getZ(), m.getX() - center.getX());
        double r = Math.max(6, engage - 4);
        int x = (int) Math.floor(center.getX() + Math.cos(a) * r), z = (int) Math.floor(center.getZ() + Math.sin(a) * r);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        level.sendParticles(ParticleTypes.PORTAL, m.getX(), m.getY() + 1, m.getZ(), 30, 0.4, 0.8, 0.4, 0.3);
        m.teleportTo(x + 0.5, y, z + 0.5);
        m.getNavigation().stop();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x + 0.5, y + 1, z + 0.5, 40, 0.4, 0.9, 0.4, 0.05);
        level.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1f, 0.7f);
    }

    /** Pour KingdomMarch : unité retirée de la horde (morte, partie) : objectif oublié. */
    static void forget(Entity e) { if (e != null) GOAL_SET.remove(e.getUUID()); }
}
