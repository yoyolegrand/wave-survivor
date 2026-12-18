package com.wavesurvivor.horde.threat;

import com.wavesurvivor.horde.invasion.InvasionGlobal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.event.village.WandererTradesEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.3 — ÉVÉNEMENTS DE LA MENACE : boucle, patrouilles de pillards, capitaines tués, avant-postes nettoyés (structures du tag
 * {@code wavesurvivor:outposts}, l'avant-poste vanilla par défaut), Lettre de défi chez le Marchand ambulant.
 */
@Mod.EventBusSubscriber(modid = com.wavesurvivor.WaveSurvivorMod.MODID)
public final class ThreatEvents {

    private ThreatEvents() {}

    /** Avant-postes reconnus (tag de structures, extensible par les modpacks). */
    public static final TagKey<Structure> OUTPOSTS = TagKey.create(Registries.STRUCTURE, new ResourceLocation("wavesurvivor", "outposts"));
    /** Pillards à tuer dans un avant-poste avant qu'il compte comme nettoyé (quand plus aucun n'est en vie). */
    private static final int OUTPOST_KILLS = 3;

    @SubscribeEvent
    public static void threatTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) ThreatService.tick(e.getServer());
    }

    @SubscribeEvent
    public static void threatStopping(ServerStoppingEvent e) {
        ThreatService.clearCaches();
    }

    /** Patrouille : son capitaine apparaît (une fois par patrouille). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void threatPatrol(MobSpawnEvent.FinalizeSpawn e) {
        if (e.isCanceled() || e.getSpawnType() != MobSpawnType.PATROL || !(e.getEntity() instanceof PatrollingMonster m) || !m.isPatrolLeader()) return;
        ThreatService.onPatrol(e.getLevel().getLevel(), m.blockPosition());
    }

    private static StructureStart outpostAt(ServerLevel l, BlockPos pos) {
        StructureStart st = l.structureManager().getStructureWithPieceAt(pos, OUTPOSTS);
        return st != null && st.isValid() ? st : null;
    }

    /** Capitaine de patrouille tué ; pillards tués dans un avant-poste. */
    @SubscribeEvent
    public static void threatDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof Raider r) || !(r.level() instanceof ServerLevel l)) return;
        if (!(e.getSource().getEntity() instanceof ServerPlayer killer) || !ThreatService.enabled()) return;
        if (r.getCurrentRaid() != null || com.wavesurvivor.horde.spawn.MobRegistry.get(r.getUUID()) != null) return;   // raids, invasions et hordes : pas ici
        if (r.isPatrolLeader() && outpostAt(l, r.blockPosition()) == null) {
            ThreatService.onCaptainKilled(killer, r.blockPosition());
        }
        StructureStart st = outpostAt(l, r.blockPosition());
        if (st == null) return;
        ThreatData d = ThreatData.get(l.getServer());
        long key = st.getChunkPos().toLong();
        int kills = d.outposts.getOrDefault(key, 0);
        if (kills < 0) return;   // déjà nettoyé
        kills++;
        d.outposts.put(key, kills);
        d.setDirty();
        if (kills < OUTPOST_KILLS) return;
        var box = st.getBoundingBox();
        net.minecraft.world.phys.AABB aabb = new net.minecraft.world.phys.AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1).inflate(8);
        boolean left = !l.getEntitiesOfClass(Raider.class, aabb, o -> o != r && o.isAlive() && o.getCurrentRaid() == null).isEmpty();
        if (!left) cleared(d, key, killer, box.getCenter());
    }

    /** Bannière d'illager ramassée dans un avant-poste : nettoyé. */
    @SubscribeEvent
    public static void threatBanner(EntityItemPickupEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(p.level() instanceof ServerLevel l) || !ThreatService.enabled()) return;
        if (!ItemStack.isSameItemSameTags(e.getItem().getItem(), Raid.getLeaderBannerInstance())) return;
        StructureStart st = outpostAt(l, p.blockPosition());
        if (st == null) return;
        ThreatData d = ThreatData.get(l.getServer());
        long key = st.getChunkPos().toLong();
        if (d.outposts.getOrDefault(key, 0) < 0) return;
        cleared(d, key, p, st.getBoundingBox().getCenter());
    }

    private static void cleared(ThreatData d, long key, ServerPlayer p, BlockPos center) {
        d.outposts.put(key, -1);
        d.setDirty();
        ThreatService.onOutpostCleared(p, center);
    }

    /** Lettre de défi chez le Marchand ambulant (échange rare). */
    @SubscribeEvent
    public static void threatTrades(WandererTradesEvent e) {
        e.getRareTrades().add((trader, rand) -> {
            InvasionGlobal g = InvasionGlobal.get();
            int price = g.challengeLetter.traderPrice;
            if (!g.enabled || !g.challengeLetter.enabled || price <= 0) return null;
            return new MerchantOffer(new ItemStack(Items.EMERALD, Math.min(64, price)),
                    new ItemStack(com.wavesurvivor.registry.ModItems.CHALLENGE_LETTER.get()), 2, 10, 0.05f);
        });
    }
}
