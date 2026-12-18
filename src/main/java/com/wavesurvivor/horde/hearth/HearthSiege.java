package com.wavesurvivor.horde.hearth;

import com.wavesurvivor.horde.hearth.HearthData.Hearth;
import com.wavesurvivor.horde.invasion.InvasionManager;
import com.wavesurvivor.horde.kingdom.KingdomDefenses;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.horde.spawn.HordeSpawner;
import com.wavesurvivor.horde.spawn.MobRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 2.3 — UNITÉS DE SIÈGE DES ASSAUTS DE FOYER (Lot 5c), à partir du niveau 3 du foyer (une de plus par niveau) :
 *  - BÉLIER (Ravageur) : charge le bâtiment le plus proche (bloc posé, défense, Cœur) et frappe ×5 chaque seconde ;
 *  - SAPEUR (Creeper) : court vers un bâtiment, mèche 1,5 s, souffle qui casse les blocs posés (journalisés) et abîme
 *    défenses et Cœur ;
 *  - GRIMPEUR (Araignée) : escalade les murs posés.
 * Même rôle que les unités de siège du Kingdom ({@code siegeRole}), mais sur les blocs du foyer ({@link HearthRestore}).
 */
public final class HearthSiege {

    private HearthSiege() {}

    private static final int DETECT = 10;
    private static final Map<UUID, Long> FUSES = new HashMap<>();
    private static final Map<UUID, Long> RAM_HIT = new HashMap<>();
    private static final String[] ROLES = {"ram", "sapper", "climber"};

    private static HordeEntity template(String role) {
        HordeEntity t = new HordeEntity();
        t.siegeRole = role;
        t.lootTable = new ArrayList<>();
        t.followRange = 48;
        switch (role) {
            case "ram" -> { t.entityType = "minecraft:ravager"; t.maxHealth = 80; t.attackDamage = 6; t.movementSpeed = 0.3; t.knockbackResistance = 1.0; }
            case "sapper" -> { t.entityType = "minecraft:creeper"; t.maxHealth = 20; t.attackDamage = 2; t.movementSpeed = 0.3; }
            default -> { t.entityType = "minecraft:spider"; t.maxHealth = 18; t.attackDamage = 3; t.movementSpeed = 0.35; }
        }
        return t;
    }

    /** Début d'une vague : unités de siège en plus, aux entrées (niveau du foyer ≥ siegeFromLevel). Renvoie le nombre apparu. */
    public static int spawnWave(ServerLevel l, UUID hearthId, BlockPos[] points, int wave, int players) {
        Hearth h = HearthService.byId(l.getServer(), hearthId);
        int from = HearthConfig.get().siegeFromLevel;
        if (h == null || from <= 0 || h.level < from || points == null || points.length == 0) return 0;
        int n = h.level - from + 1, out = 0;
        for (int i = 0; i < n; i++) {
            String role = ROLES[(wave + i) % ROLES.length];
            out += HordeSpawner.spawnMobs(l, template(role), points[(wave + i) % points.length], 4, 1, players);
        }
        return out;
    }

    private static String roleOf(UUID id) {
        HordeEntity t = MobRegistry.get(id);
        return t == null || t.siegeRole == null ? "" : t.siegeRole;
    }

    /** Toutes les 10 ticks pendant l'assaut d'un foyer établi. */
    public static void tick(MinecraftServer srv) {
        UUID hid = InvasionManager.activeHearth();
        if (hid == null) { FUSES.clear(); RAM_HIT.clear(); return; }
        boolean full = srv.getTickCount() % 10 == 0;   // grimpeurs : chaque tick ; le reste : toutes les 10 ticks
        Hearth h = HearthService.byId(srv, hid);
        ServerLevel l = h == null ? null : HearthService.level(srv, h);
        if (l == null) return;
        long now = srv.getTickCount();
        for (var en : new ArrayList<>(MobRegistry.entries())) {
            String role = roleOf(en.getKey());
            if (role.isEmpty() || (!full && !"climber".equals(role))) continue;
            Entity e = l.getEntity(en.getKey());
            if (!(e instanceof Mob m) || !m.isAlive() || !m.getPersistentData().getBoolean("ws_hearth")) continue;
            switch (role) {
                case "sapper" -> sapper(l, h, m, now);
                case "ram" -> ram(l, h, m, now);
                case "climber" -> climb(l, h, m);
                default -> { }
            }
        }
        if (!full) return;
        FUSES.keySet().removeIf(id -> l.getEntity(id) == null);
        RAM_HIT.keySet().removeIf(id -> l.getEntity(id) == null);
    }

    /** Cible d'une unité : bloc posé, défense ou Cœur le plus proche, à moins de 10 blocs (null sinon). */
    private static BlockPos target(Level l, Hearth h, Mob m) {
        BlockPos best = HearthRestore.nearestPlaced(l, h, m.blockPosition(), DETECT);
        double bd = best == null ? (double) DETECT * DETECT : best.distSqr(m.blockPosition());
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            double dd = d.pos().distSqr(m.blockPosition());
            if (dd < bd && HearthService.defenseHp(h, d.pos(), d.kind(), d.level()) > 0) { bd = dd; best = d.pos(); }
        }
        if (h.core.distSqr(m.blockPosition()) < bd) best = h.core;
        return best;
    }

    /** Dégâts sur une cible : Cœur, défense (PV du foyer) ou bloc posé. */
    private static void damage(ServerLevel l, Hearth h, BlockPos t, float dmg) {
        if (t.equals(h.core)) { HearthAssault.addCoreDamage(dmg); return; }
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            if (!d.pos().equals(t)) continue;
            float hp = HearthService.defenseHp(h, d.pos(), d.kind(), d.level());
            h.defHp.put(d.pos().asLong(), Math.max(0, hp - dmg));
            return;
        }
        HearthRestore.hitBlock(l, h, t, dmg);
    }

    private static void sapper(ServerLevel l, Hearth h, Mob m, long now) {
        Long fuse = FUSES.get(m.getUUID());
        if (fuse != null) {
            l.sendParticles(ParticleTypes.SMOKE, m.getX(), m.getY() + m.getBbHeight() + 0.2, m.getZ(), 4, 0.1, 0.1, 0.1, 0.01);
            if (now >= fuse) detonate(l, h, m);
            return;
        }
        BlockPos t = target(l, h, m);
        if (t == null) return;
        m.setTarget(null);
        m.getNavigation().moveTo(t.getX() + 0.5, t.getY(), t.getZ() + 0.5, 1.15);
        if (m.position().distanceToSqr(Vec3.atCenterOf(t)) < (t.equals(h.core) ? 9.0 : 6.5)) {
            FUSES.put(m.getUUID(), now + 30);
            m.getNavigation().stop();
            l.playSound(null, m.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 1.2f, 1f);
        }
    }

    private static void detonate(ServerLevel l, Hearth h, Mob m) {
        FUSES.remove(m.getUUID());
        BlockPos at = m.blockPosition();
        l.explode(m, m.getX(), m.getY() + 0.5, m.getZ(), 2.5f, Level.ExplosionInteraction.NONE);   // entités seulement
        HearthRestore.blast(l, h, at, 2);
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            if (d.pos().distSqr(at) <= 9) damage(l, h, d.pos(), 200f);
        }
        if (h.core.distSqr(at) <= 4.5 * 4.5) HearthAssault.addCoreDamage(200f);
        m.discard();
    }

    private static void ram(ServerLevel l, Hearth h, Mob m, long now) {
        BlockPos t = target(l, h, m);
        if (t == null) return;
        m.setTarget(null);
        m.getNavigation().moveTo(t.getX() + 0.5, t.getY(), t.getZ() + 0.5, 1.3);
        double dx = m.getX() - (t.getX() + 0.5), dz = m.getZ() - (t.getZ() + 0.5);
        double reach = (t.equals(h.core) ? 3.0 : 2.2) + m.getBbWidth() * 0.5;
        if (dx * dx + dz * dz > reach * reach || now - RAM_HIT.getOrDefault(m.getUUID(), 0L) < 20) return;
        RAM_HIT.put(m.getUUID(), now);
        var atk = m.getAttribute(Attributes.ATTACK_DAMAGE);
        float dmg = (float) (atk != null ? Math.max(1.0, atk.getValue()) : 4.0) * 5f;
        m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        l.playSound(null, t, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.6f, 0.8f);
        l.sendParticles(ParticleTypes.CRIT, t.getX() + 0.5, t.getY() + 1, t.getZ() + 0.5, 12, 0.4, 0.4, 0.4, 0.2);
        damage(l, h, t, dmg);
    }

    private static void climb(ServerLevel l, Hearth h, Mob m) {
        if (!m.horizontalCollision) return;
        Vec3 look = Vec3.directionFromRotation(0, m.getYRot()).normalize();
        BlockPos front = BlockPos.containing(m.getX() + look.x * 0.9, m.getY() + 0.5, m.getZ() + look.z * 0.9);
        if (h.placed.contains(front.asLong()) || h.placed.contains(front.above().asLong())) {
            Vec3 v = m.getDeltaMovement();
            m.setDeltaMovement(v.x, 0.28, v.z);
            m.fallDistance = 0;
        }
    }
}
