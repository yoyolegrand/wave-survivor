package com.wavesurvivor.compat;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.2 — COMPAT FACULTATIVE PROJECT MMO : pendant la Conquête, PMMO ignore les prérequis du joueur (kit de l'étendard, sorts du Mage,
 * consommables), joueur par joueur ; c'est retiré à toute sortie. Les autres joueurs gardent PMMO normalement. L'XP de PMMO n'est pas touchée.
 * <p>
 * Aucune dépendance de compilation : tout passe par réflexion (PMMO 1.20.1-1.7.x), comme la commande {@code /pmmo admin <joueur> ignoreReqs} :
 * {@code Core.get(level).getLoader().PLAYER_LOADER.getData()} → {@code Map<ResourceLocation(uuid), PlayerData(override, ignoreReq, bonuses)>},
 * puis {@code Networking.sendToClient(new CP_SyncData(ObjectType.PLAYER, map), joueur)}.
 * On ne retire que l'exemption posée par Wave Survivor (un joueur exempté par un admin ou par le pack le reste).
 * Ces données ne sont pas sauvegardées par PMMO et sont effacées par /reload : on les remet après chaque /reload et toutes les 5 s.
 */
public final class PmmoCompat {

    private PmmoCompat() {}

    /** Joueurs dont Wave Survivor a activé l'exemption. */
    private static final Set<UUID> MINE = ConcurrentHashMap.newKeySet();
    private static Boolean present;
    private static boolean broken;

    // Réflexion (résolue une fois)
    private static Method coreGet, getLoader, getData, sendToClient, pdOverride, pdIgnore, pdBonuses;
    private static Field playerLoader;
    private static Constructor<?> pdNew, pdEmpty, syncNew;
    private static Object objectTypePlayer;

    public static boolean present() {
        if (present == null) present = ModList.get().isLoaded("pmmo");
        return present;
    }

    private static boolean init() {
        if (broken || !present()) return false;
        if (coreGet != null) return true;
        try {
            Class<?> core = Class.forName("harmonised.pmmo.core.Core");
            coreGet = core.getMethod("get", Level.class);
            getLoader = core.getMethod("getLoader");
            playerLoader = Class.forName("harmonised.pmmo.config.readers.CoreLoader").getField("PLAYER_LOADER");
            getData = Class.forName("harmonised.pmmo.config.readers.MergeableCodecDataManager").getMethod("getData");
            Class<?> pd = Class.forName("harmonised.pmmo.config.codecs.PlayerData");
            pdNew = pd.getConstructor(boolean.class, boolean.class, Map.class);
            pdEmpty = pd.getConstructor();
            pdOverride = pd.getMethod("override");
            pdIgnore = pd.getMethod("ignoreReq");
            pdBonuses = pd.getMethod("bonuses");
            Class<?> ot = Class.forName("harmonised.pmmo.api.enums.ObjectType");
            objectTypePlayer = ot.getField("PLAYER").get(null);
            syncNew = Class.forName("harmonised.pmmo.network.clientpackets.CP_SyncData").getConstructor(ot, Map.class);
            sendToClient = Class.forName("harmonised.pmmo.network.Networking").getMethod("sendToClient", Object.class, ServerPlayer.class);
            return true;
        } catch (Throwable t) {
            broken = true;
            WaveSurvivorMod.LOGGER.warn("[PMMO] Compat désactivée (version de PMMO non reconnue) : {}", t.toString());
            return false;
        }
    }

    /** Le réglage de la Conquête (vrai par défaut). */
    private static boolean enabled() {
        try { return com.wavesurvivor.horde.conquest.ConquestRules.cfg().pmmoIgnoreRequirements; } catch (Exception e) { return true; }
    }

    /** Le joueur doit-il être exempté : réglage actif, inventaire mis de côté et dans la dimension de la Conquête. */
    private static boolean wants(ServerPlayer p) {
        return enabled() && com.wavesurvivor.horde.conquest.ConquestStash.flagged(p) && com.wavesurvivor.horde.conquest.ConquestManager.inDim(p);
    }

    /** Remet l'exemption à l'état voulu (appelé à l'entrée, à la sortie, au changement de dimension, après /reload et toutes les 5 s). */
    public static void sync(ServerPlayer p) {
        if (p == null || !init()) return;
        setConquestExempt(p, wants(p));
    }

    /** Active ou retire l'exemption PMMO du joueur (on ne retire que celle posée par Wave Survivor). */
    @SuppressWarnings("unchecked")
    public static void setConquestExempt(ServerPlayer p, boolean on) {
        if (!init()) return;
        UUID id = p.getUUID();
        if (!on && !MINE.contains(id)) return;
        try {
            Object loader = playerLoader.get(getLoader.invoke(coreGet.invoke(null, p.level())));
            Map<ResourceLocation, Object> map = (Map<ResourceLocation, Object>) getData.invoke(loader);
            ResourceLocation key = new ResourceLocation(id.toString());
            Object cur = map.get(key);
            if (cur == null) cur = pdEmpty.newInstance();
            boolean ignoring = (boolean) pdIgnore.invoke(cur);
            if (on) {
                if (ignoring) return;   // déjà exempté (admin, pack… ou nous)
                map.put(key, pdNew.newInstance(pdOverride.invoke(cur), true, pdBonuses.invoke(cur)));
                MINE.add(id);
            } else {
                MINE.remove(id);
                if (!ignoring) return;
                map.put(key, pdNew.newInstance(pdOverride.invoke(cur), false, pdBonuses.invoke(cur)));
            }
            sendToClient.invoke(null, syncNew.newInstance(objectTypePlayer, map), p);
        } catch (Throwable t) {
            broken = true;
            WaveSurvivorMod.LOGGER.warn("[PMMO] Compat désactivée (échec en jeu) : {}", t.toString());
        }
    }

    /** Entrée dans la Conquête : exemption + message (seulement si PMMO est là et le réglage actif). */
    public static void onEnter(ServerPlayer p) {
        if (!present() || !enabled()) return;
        sync(p);
        if (MINE.contains(p.getUUID())) p.sendSystemMessage(com.wavesurvivor.i18n.WSLang.c("conquest.pmmo.enter"));
    }

    // ─── Événements (enregistrés seulement si PMMO est installé) ───

    public static final class PmmoEvents {

        @SubscribeEvent
        public void onTick(TickEvent.ServerTickEvent e) {
            if (e.phase != TickEvent.Phase.END || e.getServer().getTickCount() % 100 != 0) return;
            for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                // léger : seuls les joueurs de la Conquête ou ceux qu'on a exemptés
                if (MINE.contains(p.getUUID()) || com.wavesurvivor.horde.conquest.ConquestManager.inDim(p)) sync(p);
            }
        }

        /** /reload efface les données de PMMO : on remet les exemptions au tick suivant (après le renvoi de PMMO). */
        @SubscribeEvent
        public void onDatapackSync(OnDatapackSyncEvent e) {
            MinecraftServer server = e.getPlayerList().getServer();
            com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(server, 2, () -> {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) sync(p);
            }, "pmmo resync");
        }

        @SubscribeEvent
        public void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
            if (e.getEntity() instanceof ServerPlayer p) sync(p);
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
            if (e.getEntity() instanceof ServerPlayer p) setConquestExempt(p, false);
        }

        @SubscribeEvent
        public void onStart(ServerStartingEvent e) { MINE.clear(); }

        @SubscribeEvent
        public void onStop(ServerStoppedEvent e) { MINE.clear(); }
    }
}
