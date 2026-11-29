package com.wavesurvivor.horde.merchant;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.2 — NOS VILLAGEOIS (marchands de horde, du chaos, de la Conquête, de la Faille, Marché noir des vocations…).
 * <ul>
 *   <li>Ils entrent dans le monde avec le type d'apparition « invoqué » ({@link #SPAWN_TYPE}), que les mods de remplacement de villageois
 *   ne touchent pas ;</li>
 *   <li>ils portent un tag commun ({@link #TAG}) et un tag de suivi ({@code ws_vk_<uuid>}) : leur disparition se suit par l'identifiant
 *   unique et le tag, plus par l'identifiant temporaire de l'entité ;</li>
 *   <li>filet de sécurité : si un autre mod remplace quand même l'un d'eux, on reprend son remplaçant (nom, ventes, immobilité,
 *   invulnérabilité, tags et données, donc aussi la disparition) et l'ancien identifiant pointe vers lui ({@link #find}).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class WsVillagers {

    private WsVillagers() {}

    /** Type d'apparition de nos villageois : « invoqué » (pas naturel, pas de structure), ignoré par les mods de remplacement. */
    public static final MobSpawnType SPAWN_TYPE = MobSpawnType.MOB_SUMMONED;
    public static final String TAG = "ws_villager";
    private static final String TRACK = "ws_vk_";
    /** Fenêtre pendant laquelle un remplaçant est repris (5 s). */
    private static final int WINDOW = 100;

    /** Ancien identifiant → remplaçant repris. */
    private static final Map<UUID, UUID> ALIAS = new ConcurrentHashMap<>();

    private record Pending(ResourceKey<Level> dim, Mob original, long until) {}

    private static final List<Pending> PENDING = new ArrayList<>();

    /** Tag de suivi d'un villageois du mod (porté aussi par son remplaçant éventuel). */
    public static String trackTag(UUID id) { return TRACK + id; }

    /**
     * Fait entrer un villageois du mod dans le monde (type « invoqué », tags de suivi, filet de sécurité). Ventes, nom et réglages doivent
     * être posés AVANT. @return l'entité réellement présente (l'original ou son remplaçant repris), ou null.
     */
    public static Entity summon(ServerLevel l, Entity e) {
        if (e instanceof Mob m) ForgeEventFactory.onFinalizeSpawn(m, l, l.getCurrentDifficultyAt(m.blockPosition()), SPAWN_TYPE, null, null);
        e.addTag(TAG);
        e.addTag(trackTag(e.getUUID()));
        if (e instanceof Mob m) PENDING.add(new Pending(l.dimension(), m, l.getServer().getTickCount() + WINDOW));
        boolean ok = l.addFreshEntity(e);
        Entity now = find(l, e.getUUID());
        if (now != null) return now;
        return ok ? e : null;
    }

    /** L'entité de cet identifiant, ou son remplaçant repris (null si aucune). */
    public static Entity find(ServerLevel l, UUID id) {
        if (l == null || id == null) return null;
        Entity e = l.getEntity(id);
        if (e != null && e.isAlive()) return e;
        UUID a = ALIAS.get(id);
        if (a != null) {
            Entity r = l.getEntity(a);
            if (r != null && r.isAlive()) return r;
        }
        return e;
    }

    /** Comme {@link #find}, dans toutes les dimensions, puis par le tag de suivi (dernier recours). */
    public static Entity findAnywhere(MinecraftServer server, UUID id) {
        for (ServerLevel l : server.getAllLevels()) {
            Entity e = find(l, id);
            if (e != null && e.isAlive()) return e;
        }
        String tag = trackTag(id);
        for (ServerLevel l : server.getAllLevels())
            for (Entity e : l.getAllEntities()) if (e.isAlive() && e.getTags().contains(tag)) return e;
        return null;
    }

    // ─── Filet de sécurité ───

    /** Un remplaçant possible : un marchand / villageois qui n'est pas à nous, à moins de 2 blocs de l'original. */
    private static boolean candidate(Entity en, Pending p) {
        return en instanceof Mob && (en instanceof AbstractVillager || en instanceof net.minecraft.world.item.trading.Merchant)
                && !en.getTags().contains(TAG) && en != p.original && en.position().distanceToSqr(p.original.position()) <= 4.0;
    }

    /** L'original n'est plus (ou n'a jamais été) dans le monde, sans avoir été tué : il a été remplacé. */
    private static boolean replaced(ServerLevel l, Pending p) {
        Mob o = p.original;
        if (o.getRemovalReason() == Entity.RemovalReason.KILLED) return false;
        return o.isRemoved() || l.getEntity(o.getUUID()) != o;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent e) {
        if (PENDING.isEmpty() || e.loadedFromDisk() || !(e.getLevel() instanceof ServerLevel l)) return;
        Entity en = e.getEntity();
        for (Pending p : new ArrayList<>(PENDING)) {
            if (p.dim() != l.dimension() || !candidate(en, p) || !replaced(l, p)) continue;
            adopt(p, (Mob) en);
            PENDING.remove(p);
            return;
        }
    }

    /** Remplaçant posé avant que l'original ne parte : rattrapé au tick suivant. Fenêtres expirées retirées. */
    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || PENDING.isEmpty()) return;
        long now = e.getServer().getTickCount();
        for (Pending p : new ArrayList<>(PENDING)) {
            ServerLevel l = e.getServer().getLevel(p.dim());
            if (l == null || now > p.until()) { PENDING.remove(p); continue; }
            if (!replaced(l, p)) continue;
            AABB box = p.original.getBoundingBox().inflate(2);
            for (Mob m : l.getEntitiesOfClass(Mob.class, box, x -> candidate(x, p))) {
                adopt(p, m);
                PENDING.remove(p);
                break;
            }
        }
    }

    /** Le remplaçant reprend tout ce qui fait de l'original un villageois du mod. */
    private static void adopt(Pending p, Mob r) {
        Mob o = p.original;
        r.setCustomName(o.getCustomName());
        r.setCustomNameVisible(o.isCustomNameVisible());
        r.setInvulnerable(o.isInvulnerable());
        r.setNoAi(o.isNoAi());
        r.setPersistenceRequired();
        r.moveTo(o.getX(), o.getY(), o.getZ(), o.getYRot(), o.getXRot());
        r.setYHeadRot(o.getYHeadRot());
        for (String t : o.getTags()) r.addTag(t);
        r.getPersistentData().merge(o.getPersistentData().copy());
        if (o instanceof Villager ov && r instanceof Villager rv) {
            rv.setVillagerData(ov.getVillagerData());
            rv.setVillagerXp(ov.getVillagerXp());
        }
        if (o instanceof AbstractVillager ov && r instanceof AbstractVillager rv) {
            MerchantOffers src = ov.getOffers(), dst = rv.getOffers();
            dst.clear();
            for (MerchantOffer of : src) dst.add(new MerchantOffer(of.createTag()));
        }
        if (r instanceof WanderingTrader wt) wt.setDespawnDelay(o instanceof WanderingTrader ow ? ow.getDespawnDelay() : 0);
        ALIAS.put(o.getUUID(), r.getUUID());
        WaveSurvivorMod.LOGGER.info("[Villageois] {} a été remplacé par un autre mod ({}) : remplaçant repris (ventes, immobilité, disparition).",
                o.getUUID(), net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(r.getType()));
    }
}
