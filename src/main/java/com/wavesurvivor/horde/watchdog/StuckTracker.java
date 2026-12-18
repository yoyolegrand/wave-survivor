package com.wavesurvivor.horde.watchdog;

import com.wavesurvivor.horde.boss.BossManager;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.horde.spawn.MobRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 2.3 — UNITÉS BLOQUÉES (garde-fou de phase). Une unité qui ne se rapproche pas de sa cible (Monolithe, Cœur, village) de plus de
 * {@code stuckMinProgress} blocs pendant {@code stuckSeconds} reçoit un avertissement :
 * <ol>
 *   <li>téléportation au point suivant de son chemin (particules d'apparition) ;</li>
 *   <li>unité : <b>remplacée</b> par une copie (mêmes PV, équipement, données) au point suivant ; boss : nouvelle téléportation ;</li>
 *   <li>unité : <b>retirée</b> et comptée comme tuée ; boss : <b>amené près de sa cible</b> pour forcer le combat (jamais remplacé
 *   ni retiré : ses PV, ses phases et son butin restent).</li>
 * </ol>
 * Une unité déjà arrivée, qui frappe sa cible ({@link #busy}) ou qui se bat vraiment avec un joueur (survie / aventure : elle le
 * cible, ou il l'a touchée récemment) ne compte pas : elle n'est pas bloquée.
 */
public final class StuckTracker {

    private StuckTracker() {}

    private static final class S {
        double best = Double.MAX_VALUE;
        int still, strikes;
        long seen, lastStrike;
    }

    private static final Map<UUID, S> STATE = new HashMap<>();
    /** 2.3 — Dernier tick où l'unité frappait sa cible (Cœur, défense) : elle travaille, elle n'est pas bloquée. */
    private static final Map<UUID, Long> BUSY = new HashMap<>();
    private static final int BUSY_TICKS = 60;
    /** Un joueur qui a touché l'unité il y a moins de ce temps (ticks) la retient en combat. */
    private static final int HURT_TICKS = 100;
    private static long clock;

    public static void forget(UUID id) { STATE.remove(id); BUSY.remove(id); }

    public static void clear() { STATE.clear(); BUSY.clear(); }

    /** 2.3 — L'unité frappe sa cible (Cœur d'un foyer, défense) : son compteur de blocage reste à zéro quelques secondes. */
    public static void busy(Mob m) { BUSY.put(m.getUUID(), m.level().getGameTime()); }

    /**
     * 2.3 — En plein combat avec un joueur : elle a pris pour cible un joueur en survie / aventure, ou un tel joueur l'a touchée
     * récemment. Un joueur simplement proche (ou en créatif / spectateur) ne compte pas.
     */
    private static boolean fighting(Mob m) {
        if (m.getTarget() instanceof Player t && t.isAlive() && fighter(t) && t.distanceToSqr(m) <= 32 * 32) return true;
        return m.getLastHurtByMob() instanceof Player h && h.isAlive() && fighter(h)
                && m.tickCount - m.getLastHurtByMobTimestamp() <= HURT_TICKS;
    }

    private static boolean fighter(Player p) { return !p.isSpectator() && !p.isCreative(); }

    /**
     * À appeler régulièrement pour chaque unité en route.
     * @param goal     où l'unité doit aller
     * @param forward  point du chemin un peu plus loin (où la téléporter)
     * @param arrive   rayon autour de {@code goal} où elle est « arrivée » (plus de contrôle)
     * @param interval ticks écoulés depuis le dernier appel pour cette unité
     * @return vrai si l'unité a été remplacée ou retirée : l'appelant doit l'oublier (la copie est reprise comme une nouvelle unité)
     */
    public static boolean check(String mode, String phase, ServerLevel level, Mob m, Vec3 goal, Vec3 forward, double arrive, int interval) {
        return check(mode, phase, level, m, goal, forward, arrive, -1, interval);
    }

    /**
     * 2.3 — Variante où l'arrivée se mesure à l'horizontale : arrivée si l'unité est à moins de {@code arrive} blocs de {@code goal}
     * à l'horizontale ET à moins de {@code arriveDy} blocs en hauteur. Une unité sous terre juste sous sa cible n'est donc plus
     * « arrivée ». {@code arriveDy < 0} : distance 3D (ancien comportement).
     */
    public static boolean check(String mode, String phase, ServerLevel level, Mob m, Vec3 goal, Vec3 forward, double arrive, double arriveDy, int interval) {
        WatchdogConfig c = WatchdogConfig.get();
        if (!c.enabled || !c.mode(mode).enabled || !c.mode(mode).unstuckUnits) return false;
        clock = level.getGameTime();
        if (clock % 1200 == 0) {   // ménage des unités disparues
            STATE.values().removeIf(s -> clock - s.seen > 1200);
            BUSY.values().removeIf(t -> clock - t > 1200);
        }
        S s = STATE.computeIfAbsent(m.getUUID(), k -> new S());
        s.seen = clock;
        double d = Math.sqrt(m.distanceToSqr(goal));
        boolean arrived;
        if (arriveDy < 0) arrived = d <= arrive;
        else {
            double dx = m.getX() - goal.x, dz = m.getZ() - goal.z;
            arrived = dx * dx + dz * dz <= arrive * arrive && Math.abs(m.getY() - goal.y) <= arriveDy;
        }
        Long b = BUSY.get(m.getUUID());
        boolean busy = b != null && clock - b <= BUSY_TICKS;
        if (arrived || busy || fighting(m)) {   // arrivée, occupée à frapper sa cible, ou en plein combat avec un joueur
            s.best = Math.min(s.best, d);
            s.still = 0;
            return false;
        }
        if (d < s.best - Math.max(0.5, c.stuckMinProgress)) {
            s.best = d;
            s.still = 0;
            // elle avance bien depuis longtemps : ses avertissements s'effacent (un long chemin peut avoir plusieurs obstacles)
            if (s.strikes > 0 && clock - s.lastStrike > c.stuckSeconds(mode) * 60L) s.strikes = 0;
            PhaseWatchdog.activity(mode);
            return false;
        }
        s.still += interval;
        if (s.still < c.stuckSeconds(mode) * 20) return false;
        s.still = 0;
        s.strikes++;
        s.lastStrike = clock;
        boolean boss = BossManager.isBoss(m.getUUID());
        String who = (boss ? "boss " : "unit ") + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(m.getType());
        if (s.strikes == 1 || (boss && s.strikes == 2)) {
            teleport(level, m, forward);
            s.best = Math.sqrt(m.distanceToSqr(goal));
            PhaseWatchdog.record(mode, phase, "stuck " + who + " (" + s.strikes + ")", "teleported");
            return false;
        }
        if (boss) {   // 3e fois et plus : amené à 10 blocs de sa cible, pour forcer le combat
            Vec3 dir = m.position().subtract(goal).multiply(1, 0, 1);
            dir = dir.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : dir.normalize();
            teleport(level, m, goal.add(dir.scale(10)));
            s.best = Math.sqrt(m.distanceToSqr(goal));
            PhaseWatchdog.record(mode, phase, "stuck " + who + " (" + s.strikes + ")", "pulled_to_target");
            return false;
        }
        if (s.strikes == 2 && c.mode(mode).replaceUnits) {
            Entity copy = replace(level, m, forward);
            STATE.remove(m.getUUID());
            PhaseWatchdog.record(mode, phase, "stuck " + who + " (2)", copy != null ? "replaced" : "replace_failed");
            if (copy != null) return true;
            s.strikes = 2;   // copie impossible : on passe au retrait la prochaine fois
            STATE.put(m.getUUID(), s);
            return false;
        }
        if (c.mode(mode).removeUnits) {
            STATE.remove(m.getUUID());
            level.sendParticles(ParticleTypes.PORTAL, m.getX(), m.getY() + 1, m.getZ(), 30, 0.4, 0.8, 0.4, 0.3);
            MobRegistry.remove(m.getUUID());
            m.discard();
            PhaseWatchdog.record(mode, phase, "stuck " + who + " (" + s.strikes + ")", "removed");
            PhaseWatchdog.activity(mode);
            return true;
        }
        teleport(level, m, forward);
        PhaseWatchdog.record(mode, phase, "stuck " + who + " (" + s.strikes + ")", "teleported");
        return false;
    }

    /** Téléportation au sol, avec particules au départ et à l'arrivée. */
    public static void teleport(ServerLevel level, Mob m, Vec3 to) {
        int x = (int) Math.floor(to.x), z = (int) Math.floor(to.z);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        level.sendParticles(ParticleTypes.PORTAL, m.getX(), m.getY() + 1, m.getZ(), 30, 0.4, 0.8, 0.4, 0.3);
        m.teleportTo(x + 0.5, y, z + 0.5);
        m.getNavigation().stop();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x + 0.5, y + 1, z + 0.5, 40, 0.4, 0.9, 0.4, 0.05);
        level.playSound(null, BlockPos.containing(x, y, z), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.7f, 1.1f);
    }

    /** Copie conforme (PV, équipement, effets, données) au point donné ; l'original est retiré. */
    private static Entity replace(ServerLevel level, Mob m, Vec3 at) {
        try {
            CompoundTag tag = m.saveWithoutId(new CompoundTag());
            tag.remove("UUID");
            tag.remove("Passengers");
            Entity n = m.getType().create(level);
            if (n == null) return null;
            n.load(tag);
            n.setUUID(UUID.randomUUID());
            int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            n.moveTo(x + 0.5, y, z + 0.5, m.getYRot(), 0f);
            level.sendParticles(ParticleTypes.PORTAL, m.getX(), m.getY() + 1, m.getZ(), 30, 0.4, 0.8, 0.4, 0.3);
            if (!level.addFreshEntity(n)) return null;
            HordeEntity t = MobRegistry.remove(m.getUUID());
            if (t != null) MobRegistry.register(n, t);
            m.discard();
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, x + 0.5, y + 1, z + 0.5, 40, 0.4, 0.9, 0.4, 0.05);
            return n;
        } catch (Exception e) {
            return null;
        }
    }
}
