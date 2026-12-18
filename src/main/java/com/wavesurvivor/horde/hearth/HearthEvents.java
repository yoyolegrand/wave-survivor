package com.wavesurvivor.horde.hearth;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 2.3 — ÉVÉNEMENTS DES FOYERS : boucle, démarrage / arrêt, Cœur protégé, part des échanges des villages protégés. */
@Mod.EventBusSubscriber(modid = com.wavesurvivor.WaveSurvivorMod.MODID)
public final class HearthEvents {

    private HearthEvents() {}

    @SubscribeEvent
    public static void hearthTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        HearthService.tick(e.getServer());
        HearthSiege.tick(e.getServer());
        HearthRestore.tick(e.getServer());
    }

    /** Blocs posés par les joueurs dans la zone d'un foyer : suivis (abîmables puis restaurés). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hearthPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof net.minecraft.world.entity.player.Player)) return;
        if (e.getLevel() instanceof ServerLevel l) HearthRestore.onPlace(l, e.getPos());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hearthPlayerBreak(BlockEvent.BreakEvent e) {
        if (!e.isCanceled() && e.getLevel() instanceof ServerLevel l) HearthRestore.onPlayerBreak(l, e.getPos());
    }

    @SubscribeEvent
    public static void hearthStarted(ServerStartedEvent e) {
        HearthConfig.reload();
        // FTB Teams (facultatif) : les membres de l'équipe du propriétaire sont membres du foyer
        HearthData.TEAM = net.minecraftforge.fml.ModList.get().isLoaded("ftbteams") ? com.wavesurvivor.compat.FtbTeamsCompat::sameTeam : null;
        HearthService.adoptAll(e.getServer());
    }

    @SubscribeEvent
    public static void hearthStopping(ServerStoppingEvent e) {
        HearthService.shutdown();
        HearthAssault.clear();
    }

    /** Seuls les membres du foyer peuvent casser son Cœur. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hearthCoreBreak(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel l) || !(e.getState().getBlock() instanceof HearthCoreBlock)) return;
        HearthData.Hearth h = HearthService.coreAt(l, e.getPos());
        if (h == null) return;
        if (e.getPlayer() == null || !h.isMember(e.getPlayer().getUUID())) {
            e.setCanceled(true);
            if (e.getPlayer() != null) e.getPlayer().displayClientMessage(net.minecraft.network.chat.Component.literal(
                    com.wavesurvivor.i18n.WSLang.t("hearth.not_member")), true);
        }
    }

    /** Explosions : le Cœur ne saute jamais ; pendant l'assaut d'un foyer, aucun bloc de sa zone ne saute (5b). */
    @SubscribeEvent
    public static void hearthExplosion(ExplosionEvent.Detonate e) {
        HearthRestore.filterExplosion(e.getLevel(), e.getAffectedBlocks(), e.getExplosion().getExploder());
    }

    @SubscribeEvent
    public static void hearthLogin(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) HearthAssault.onLogin(p);
    }

    /** 6c — Infirmerie (réapparition), Pierre de rappel (interrompue par un coup). */
    @SubscribeEvent
    public static void hearthDeath(net.minecraftforge.event.entity.living.LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) HearthService.onDeath(p);
    }

    @SubscribeEvent
    public static void hearthRespawn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) {
        if (!e.isEndConquered() && e.getEntity() instanceof ServerPlayer p) HearthService.onRespawn(p);
    }

    @SubscribeEvent
    public static void hearthHurt(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) HearthService.onHurt(p);
    }

    @SubscribeEvent
    public static void hearthTrade(TradeWithVillagerEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) HearthService.onTrade(p, e.getAbstractVillager(), e.getMerchantOffer());
    }
}
