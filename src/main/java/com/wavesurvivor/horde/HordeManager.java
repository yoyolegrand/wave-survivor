package com.wavesurvivor.horde;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.benediction.RogueUpgradeManager;
import com.wavesurvivor.horde.boss.BossManager;
import com.wavesurvivor.horde.chaos.ChaosApplier;
import com.wavesurvivor.horde.chaos.ChaosTracker;
import com.wavesurvivor.horde.hud.HordeHudManager;
import com.wavesurvivor.horde.merchant.MerchantSpawner;
import com.wavesurvivor.horde.roulette.RouletteChestSpawner;
import com.wavesurvivor.horde.model.BossWave;
import com.wavesurvivor.horde.model.ChaosEvent;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.horde.model.MultiSpawnEntry;
import com.wavesurvivor.horde.model.SpawnMessages;
import com.wavesurvivor.horde.model.SpecialWave;
import com.wavesurvivor.horde.model.WavePauseEntry;
import com.wavesurvivor.horde.rewards.KillTracker;
import com.wavesurvivor.horde.rewards.RewardsDistributor;
import com.wavesurvivor.horde.spawn.HordeSpawner;
import com.wavesurvivor.horde.spawn.MobRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class HordeManager {

    private static final long WAVE_CLEAR_GRACE_TICKS = 100L;
    private static final long WAVE_MAX_DURATION_TICKS = 12000L;

    public enum State { IDLE, RUNNING, WAITING_NEXT_WAVE, PAUSED, FINISHED }

    private static final HordeManager INSTANCE = new HordeManager();
    public static HordeManager get() { return INSTANCE; }
    private static final Random RNG = new Random();

    private State state = State.IDLE;
    private HordeConfigMultiData activeHorde;
    private int currentWave = 0;
    private long startedAtTick = -1L;
    private long nextActionTick = -1L;
    private long waveStartedAtTick = -1L;
    private long nextChaosTick = -1L;
    /** Durée totale en secondes du délai courant (WAITING_NEXT_WAVE ou PAUSED), pour le HUD countdown. */
    private int currentDelaySeconds = 0;
    /** Position override pour le spawn (utilisé par les altars). Si non-null, remplace cfg.spawnCoords. */
    private BlockPos overrideSpawnPos = null;
    /** Dimension override pour le spawn (utilisé par les altars). */
    private String overrideSpawnDim = null;
    private MinecraftServer server;
    /** Vague spéciale imposée pour la prochaine vague (commande /ws special). */
    private String forcedSpecialWave = null;

    /** @return le nom exact de la vague si elle existe dans la horde en cours, sinon null. */
    public String forceSpecialWave(String name) {
        if (activeHorde == null || activeHorde.configData == null || activeHorde.configData.specialWaves == null) return null;
        for (SpecialWave sw : activeHorde.configData.specialWaves) {
            if (sw.name != null && sw.name.equalsIgnoreCase(name.trim())) {
                forcedSpecialWave = sw.name;
                return sw.name;
            }
        }
        return null;
    }

    private HordeManager() {}

    /**
     * Lance une horde à une position custom (celle d'un altar).
     * Le spawn center + dimension configurés dans la horde sont ignorés le temps de cette instance.
     */
    public boolean startAt(HordeConfigMultiData horde, MinecraftServer srv, BlockPos overridePos, String overrideDim) {
        this.overrideSpawnPos = overridePos;
        this.overrideSpawnDim = overrideDim;
        boolean ok = start(horde, srv);
        if (!ok) {
            // Nettoie l'override si le start a échoué
            this.overrideSpawnPos = null;
            this.overrideSpawnDim = null;
        } else {
            // Niveau de difficulté choisi sur l'écran de l'autel (Normal par défaut)
            com.wavesurvivor.horde.difficulty.HordeDifficulty.begin(srv);
            // Nouvelle horde (ou reprise) : l'ancienne sauvegarde de partie est remplacée (ré-enregistrée d'ici 30 s)
            HordeSession.discard(srv);
            // Mutateurs cochés sur l'écran de l'autel : activés pour cette horde (« Une seule vie » exclue en Kingdom)
            com.wavesurvivor.horde.mutator.HordeMutators.begin(srv, horde.configData != null && horde.configData.isKingdom());
            // 1.6 — Défi du jour : la horde lancée correspond-elle au défi (difficulté + 3 mutateurs) ?
            com.wavesurvivor.horde.roulette.SealedKey.resetDeaths();
            com.wavesurvivor.horde.daily.DailyServer.onHordeStart(srv, horde.configData != null && horde.configData.isKingdom());
            // 1.6 — Boss Rush : mode demandé à l'autel (la barre de la horde compte alors les boss)
            if (com.wavesurvivor.horde.bossrush.BossRush.begin(srv, horde) && !(horde.configData != null && horde.configData.isKingdom())) {
                HordeHudManager.show(srv, com.wavesurvivor.i18n.WSLang.t(horde.hordeName), com.wavesurvivor.horde.bossrush.BossRush.hudTotal());
            }
            // 1.7 — Mode sans fin : demandé à l'autel (jamais en même temps que le Boss Rush)
            if (!com.wavesurvivor.horde.bossrush.BossRush.active()) com.wavesurvivor.horde.endless.Endless.begin(srv, horde);
            else com.wavesurvivor.horde.endless.Endless.setPending(false);
            // 1.7 — Statistiques : une horde lancée pour chaque joueur présent
            com.wavesurvivor.horde.stats.PlayerStats.addForAll(srv, "hordes_started", 1);
            // 1.5 — Héritage : émeraudes et clé de départ (Marchand), coup fatal évité rechargé (Survivant)
            com.wavesurvivor.horde.renaissance.Heritage.onHordeStart(srv);
            // 1.5 — PR gagnés en jouant : compteurs de la partie
            com.wavesurvivor.horde.renaissance.RenaissanceRewards.reset(horde.configData != null && horde.configData.isKingdom());
            // Spawn naturel bloqué : on chasse aussi les monstres sauvages déjà présents (avant l'arrivée de la horde)
            if (horde.configData != null && horde.configData.blockNaturalSpawns) HordeSafety.purgeHostiles(srv);
        }
        return ok;
    }

    /**
     * Lance une horde à une position précise SANS les effets de « début de partie » (bonus d'Héritage, statistiques, défi du jour…) :
     * utilisé par la Faille pour enchaîner ses phases (le Siège est une seconde horde dans la même partie).
     */
    public boolean startAtQuiet(HordeConfigMultiData horde, MinecraftServer srv, BlockPos overridePos, String overrideDim) {
        this.overrideSpawnPos = overridePos;
        this.overrideSpawnDim = overrideDim;
        boolean ok = start(horde, srv);
        if (!ok) {
            this.overrideSpawnPos = null;
            this.overrideSpawnDim = null;
        }
        return ok;
    }

    /** Renvoie le centre de spawn effectif (override si présent, sinon cfg.spawnCoords, sinon position du premier joueur, sinon 0,64,0). */
    private BlockPos getSpawnCenter(HordeConfigMultiData.ConfigDataInner cfg) {
        if (overrideSpawnPos != null) return overrideSpawnPos;
        if (cfg.spawnCoords != null) return new BlockPos(cfg.spawnCoords.x, cfg.spawnCoords.y, cfg.spawnCoords.z);
        // Pas de coordonnées fixes (config d'origine du mod) : la horde se lance là où se trouve le joueur
        if (server != null && !server.getPlayerList().getPlayers().isEmpty()) {
            if (fallbackCenter == null) fallbackCenter = server.getPlayerList().getPlayers().get(0).blockPosition();
            return fallbackCenter;
        }
        return new BlockPos(0, 64, 0);
    }

    /** Centre mémorisé pour toute la horde quand elle a été lancée sans coordonnées fixes ni autel. */
    private BlockPos fallbackCenter = null;

    public boolean start(HordeConfigMultiData horde, MinecraftServer srv) {
        // 1.7 — une invasion de village n'est pas une horde d'autel (Mauvais présage / commande), et une seule chose à la fois
        if (horde != null && horde.configData != null && horde.configData.isInvasion()) {
            WaveSurvivorMod.LOGGER.warn("[HordeManager] '{}' est une invasion de village : elle se lance par le Mauvais présage ou /ws invasion.", horde.hordeName);
            return false;
        }
        if (com.wavesurvivor.horde.invasion.InvasionManager.active()) {
            WaveSurvivorMod.LOGGER.warn("[HordeManager] Une invasion de village est en cours.");
            return false;
        }
        if (state == State.RUNNING || state == State.WAITING_NEXT_WAVE || state == State.PAUSED) {
            WaveSurvivorMod.LOGGER.warn("[HordeManager] Horde déjà en cours.");
            return false;
        }
        this.activeHorde = horde;
        this.server = srv;
        this.currentWave = 0;
        this.startedAtTick = srv.getTickCount();
        this.nextActionTick = srv.getTickCount() + 40;
        this.state = State.WAITING_NEXT_WAVE;
        scheduleNextChaos(srv);

        KillTracker.startTracking();
        MobRegistry.clear();
        int totalWaves = horde.configData != null ? horde.configData.totalWaves : 0;
        HordeHudManager.show(srv, com.wavesurvivor.i18n.WSLang.t(horde.hordeName), totalWaves);
        // Défense du Monolithe (seulement si lancée depuis un autel et activée pour cette horde)
        if (!com.wavesurvivor.horde.rift.RiftManager.keepMonolith()) // Faille : le Monolithe de l'île continue d'une phase à l'autre
            com.wavesurvivor.altar.AltarDefense.onHordeStart(srv, horde.hordeName, overrideSpawnDim, overrideSpawnPos);

        HordeConfigMultiData.ConfigDataInner cfg = horde.configData;
        if (cfg != null) {
            int nEnt = cfg.hordeEntities != null ? cfg.hordeEntities.size() : 0;
            int nBoss = cfg.bossWaves != null ? cfg.bossWaves.size() : 0;
            String coords = cfg.spawnCoords != null
                    ? "(" + cfg.spawnCoords.x + "," + cfg.spawnCoords.y + "," + cfg.spawnCoords.z + com.wavesurvivor.i18n.WSLang.t("srv.dim") + cfg.spawnCoords.dimension
                    : com.wavesurvivor.i18n.WSLang.t("srv.aucune");
            WaveSurvivorMod.LOGGER.info("[HordeManager] start '{}' : {} vagues, {} entités template, {} boss, radius={}, coords={}",
                    horde.hordeName, totalWaves, nEnt, nBoss, cfg.spawnRadius, coords);
            // Zone de spawn sûre : scan du cercle de spawn dès le lancement (blocs bloquants / dangereux exclus)
            com.wavesurvivor.horde.spawn.SpawnZone.clear();
            try {
                ServerLevel zl = resolveLevel(cfg);
                if (zl != null) com.wavesurvivor.horde.spawn.SpawnZone.prepare(zl, getSpawnCenter(cfg), cfg.spawnRadius);
            } catch (Exception ex) {
                WaveSurvivorMod.LOGGER.warn("[HordeManager] Scan de la zone de spawn impossible : {}", ex.getMessage());
            }
        }

        WaveSurvivorMod.LOGGER.info("[HordeManager] Horde '{}' démarrée ({} vagues).", horde.hordeName, totalWaves);
        broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.horde_dcd7") + com.wavesurvivor.i18n.WSLang.t(horde.hordeName) + com.wavesurvivor.i18n.WSLang.t("srv.commence_dans_2_secondes")).withStyle(ChatFormatting.GOLD));

        // Mode Kingdom : portails cardinaux + cycle Assaut / Calme (remplace les vagues)
        if (cfg != null && cfg.isKingdom()) {
            ServerLevel kl = resolveLevel(cfg);
            if (kl != null) {
                HordeHudManager.hide();
                this.state = State.RUNNING;
                com.wavesurvivor.horde.kingdom.KingdomManager.start(srv, horde, kl, getSpawnCenter(cfg));
                return true;
            }
        }

        // Les marchands sont spawnés ENTRE les vagues (voir bloc "fin de vague" dans tick),
        // pas au start de la horde.

        return true;
    }

    /** Arrêt sans le message « Horde arrêtée » (fin de « La Chute du Monolithe », qui affiche son propre bilan). */
    private boolean quietStop = false;

    /** Horde classique : boss final retenu dans son arène (portail ouvert une fois la dernière vague nettoyée). */
    private BossWave raidBoss;

    /** Dernière vague nettoyée : portail ouvert à 5 blocs de l'autel vers l'arène du boss final. */
    private void openClassicRaid(HordeConfigMultiData.ConfigDataInner cfg, MinecraftServer srv) {
        ServerLevel level = resolveLevel(cfg);
        BlockPos home = getSpawnCenter(cfg);
        BossWave b = raidBoss;
        raidBoss = null;
        if (level == null || home == null || b == null) {
            finishHorde(srv);
            return;
        }
        BlockPos g = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.offset(5, 0, 0));
        com.wavesurvivor.horde.kingdom.RaidManager.open(level, g, home, b, cfg.raidRadius, () -> finishHorde(srv), "raid.open_classic");
    }

    /**
     * Reprise d'une partie sauvegardée (juste après startAt) : la vague {@code wave} démarre dans 5 s ;
     * la durée de jeu déjà écoulée est conservée (bilan, statistiques).
     */
    public void resumeAt(int wave, long elapsedTicks) {
        if (server == null) return;
        long now = server.getTickCount();
        this.currentWave = Math.max(0, wave - 1);
        this.state = State.WAITING_NEXT_WAVE;
        this.nextActionTick = now + 100;
        this.currentDelaySeconds = 5;
        if (elapsedTicks > 0) this.startedAtTick = now - elapsedTicks;
    }

    public boolean stopSilently() {
        quietStop = true;
        try { return stop(); } finally { quietStop = false; }
    }

    public boolean stop() {
        if (state == State.IDLE || state == State.FINISHED) return false;
        // Défaite réelle (Monolithe tombé, équipe vaincue) : PR des vagues acquises ; un arrêt manuel ne rapporte rien
        boolean defeat = com.wavesurvivor.horde.renaissance.RenaissanceRewards.consumeDefeat();
        if (defeat && activeHorde != null) {
            com.wavesurvivor.horde.renaissance.RenaissanceRewards.payout(server, activeHorde, false);
            // 2.3 — Records : partie perdue (durée et vague atteinte comptées ; un arrêt manuel ne compte pas)
            if (server != null && !com.wavesurvivor.horde.bossrush.BossRush.active() && !com.wavesurvivor.horde.rift.RiftManager.isActive())
                com.wavesurvivor.horde.stats.ModeRecords.endForAll(server, activeHorde.hordeName, false, startedAtTick > 0 ? server.getTickCount() - startedAtTick : 0, recordWave(), false);
            // 2.3 — Représailles : horde ou Kingdom perdu près d'un village connu (pas la Faille ni le Boss Rush)
            if (!com.wavesurvivor.horde.bossrush.BossRush.active() && !com.wavesurvivor.horde.rift.RiftManager.isActive())
                com.wavesurvivor.horde.threat.ThreatService.onHordeLost(server, altarDim(), altarPos());
        }
        // 1.7 — Mode sans fin : score (vagues terminées) enregistré au classement
        com.wavesurvivor.horde.endless.Endless.onEnd(server, activeHorde != null ? activeHorde.hordeName : "?", wavesCleared(), defeat);
        String name = activeHorde != null ? activeHorde.hordeName : "?";
        WaveSurvivorMod.LOGGER.info("[HordeManager] Horde '{}' arrêtée manuellement (vague {}).", name, currentWave);
        if (!quietStop) broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.horde_d97e") + com.wavesurvivor.i18n.WSLang.t(name) + com.wavesurvivor.i18n.WSLang.t("srv.arretee")).withStyle(ChatFormatting.RED));
        com.wavesurvivor.horde.ready.ReadyManager.clearAll();
        killAllActiveMobs();
        com.wavesurvivor.altar.AltarDefense.onHordeEnd(server, false);
        com.wavesurvivor.horde.skill.NecroTracker.clearAll();
        com.wavesurvivor.horde.boss.LicheController.clearAll(server);
        com.wavesurvivor.horde.breach.BreachManager.clearAll(server);
        com.wavesurvivor.horde.kingdom.KingdomManager.stop(server);
        com.wavesurvivor.horde.boss.CavalierController.clearAll(server);
        com.wavesurvivor.horde.anomaly.AnomalyManager.clearAll();
        com.wavesurvivor.horde.boss.XaltorController.clearAll(server);
        com.wavesurvivor.horde.chaos.TotemAuraManager.clearAll(server);
        com.wavesurvivor.horde.skill.MagicBolts.clearAll();
        BossManager.clearAll(server);
        ChaosTracker.clearAll(server);
        KillTracker.stopTracking();
        HordeHudManager.hide();
        MobRegistry.clear();
        if (defeat && !com.wavesurvivor.horde.endless.EndlessTiers.cashedOut()) com.wavesurvivor.horde.benediction.BlessingStats.recordRun(server, false); // statistiques des bénédictions (1.8)
        RogueUpgradeManager.clearAllPlayers(server);
        MerchantSpawner.despawnAll(server);
        RouletteChestSpawner.despawnAll(server);
        com.wavesurvivor.horde.rift.RiftManager.onHordeEnd(false); // 2.0
        reset();
        return true;
    }

    public boolean skip() {
        if (state == State.IDLE || state == State.FINISHED || activeHorde == null || server == null) return false;
        // Mode Kingdom : passe directement à la phase suivante (Assaut ↔ Calme)
        if (com.wavesurvivor.horde.kingdom.KingdomManager.isActive()) return com.wavesurvivor.horde.kingdom.KingdomManager.skipPhase(server);
        long now = server.getTickCount();

        if (state == State.RUNNING) {
            pendingSpawns.clear();   // les groupes pas encore apparus partent avec la vague (ils s'ajoutaient aux suivantes)
            int killed = killAllActiveMobs();
            BossManager.clearAll(server);
            broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.vague_12a0") + currentWave + com.wavesurvivor.i18n.WSLang.t("srv.passee") + killed + com.wavesurvivor.i18n.WSLang.t("srv.mob_s_elimine_s"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));

            HordeConfigMultiData.ConfigDataInner cfg = activeHorde.configData;

            // Dernière vague skip → terminer la horde immédiatement
            if (cfg != null && currentWave >= cfg.totalWaves && !com.wavesurvivor.horde.endless.Endless.active()) {
                finishHorde(server);
                return true;
            }

            WavePauseEntry pause = (cfg != null) ? findWavePause(cfg, currentWave) : null;
            state = (pause != null) ? State.PAUSED : State.WAITING_NEXT_WAVE;
            nextActionTick = now + 20;
        } else {
            broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.delai_passe_vague_suivante_immediatement"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            nextActionTick = now;
        }
        return true;
    }

    public String forceChaos(int index) {
        if (state == State.IDLE || state == State.FINISHED || activeHorde == null || activeHorde.configData == null) {
            return com.wavesurvivor.i18n.WSLang.t("srv.aucune_horde_active_986e");
        }
        HordeConfigMultiData.ConfigDataInner cfg = activeHorde.configData;
        if (cfg.chaosEvents == null || cfg.chaosEvents.isEmpty()) {
            return com.wavesurvivor.i18n.WSLang.t("srv.cette_horde_n_a_aucun_chaos_event_config");
        }

        ChaosEvent picked;
        if (index < 0) {
            picked = cfg.chaosEvents.get(RNG.nextInt(cfg.chaosEvents.size()));
        } else if (index < cfg.chaosEvents.size()) {
            picked = cfg.chaosEvents.get(index);
        } else {
            return com.wavesurvivor.i18n.WSLang.t("srv.index") + index + com.wavesurvivor.i18n.WSLang.t("srv.hors_limites_0_a") + (cfg.chaosEvents.size() - 1) + ")";
        }

        ServerLevel level = resolveLevel(cfg);
        if (level == null) return com.wavesurvivor.i18n.WSLang.t("srv.impossible_de_resoudre_le_level");
        // Même centre qu'un événement tiré au hasard (autel, royaume) : la commande visait 0/64/0
        BlockPos center = com.wavesurvivor.horde.kingdom.KingdomManager.isActive()
                ? com.wavesurvivor.horde.kingdom.KingdomManager.chaosCenter()
                : getSpawnCenter(cfg);
        if (center == null) center = getSpawnCenter(cfg);
        ChaosApplier.apply(picked, level, center, server);
        WaveSurvivorMod.LOGGER.info("[Chaos] Force '{}' (type={}) via /ws chaos", picked.entityType, picked.type);
        return null;
    }

    public List<ChaosEvent> listChaosEvents() {
        if (activeHorde == null || activeHorde.configData == null) return null;
        return activeHorde.configData.chaosEvents;
    }

    private int killAllActiveMobs() {
        if (server == null) return 0;
        int count = 0;
        for (Map.Entry<UUID, HordeEntity> e : MobRegistry.entries()) {
            Entity ent = findEntityByUuid(server, e.getKey());
            if (ent != null && ent.isAlive()) {
                ent.discard();
                count++;
            }
        }
        MobRegistry.clear();
        return count;
    }

    private static Entity findEntityByUuid(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(uuid);
            if (e != null) return e;
        }
        return null;
    }

    /** Termine la horde immédiatement (broadcast + rewards + cleanup + reset). */
    /**
     * Mode Kingdom — début du Calme : Bénédictions pour chaque joueur, puis marchands + coffres roulette
     * (même logique que la pause entre deux vagues classiques).
     */
    /** Noms des marchands de la horde, dans l'ordre (disposition : un emplacement par marchand). */
    private static java.util.List<String> merchantNames(HordeConfigMultiData.ConfigDataInner cfg) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (cfg.useMerchants && cfg.merchants != null) for (var m : cfg.merchants) out.add(m.name == null ? "" : m.name);
        return out;
    }

    public void kingdomCalmStart(MinecraftServer srv, int cycle) {
        if (activeHorde == null || activeHorde.configData == null) return;
        HordeConfigMultiData.ConfigDataInner cfg = activeHorde.configData;
        if (com.wavesurvivor.horde.bossrush.BossRush.active()) {
            com.wavesurvivor.horde.bossrush.BossRush.onPause(srv); // Boss Rush : les joueurs en vie récupèrent (si réglé)
            if (com.wavesurvivor.horde.bossrush.BossRush.blessings()) RogueUpgradeManager.openMenuForAll(srv, cycle);
        } else {
            RogueUpgradeManager.openMenuForAll(srv, cycle);
        }
        ServerLevel merchLvl = resolveLevel(cfg);
        com.wavesurvivor.altar.AltarStore.AltarEntry altarEntry = (overrideSpawnPos != null && overrideSpawnDim != null)
                ? com.wavesurvivor.altar.AltarStore.get(overrideSpawnDim, overrideSpawnPos) : null;
        if (merchLvl != null && altarEntry != null) {
            // Kingdom : la disposition couvre tout le claim (au moins le rayon de la zone de l'autel)
            int radius = Math.max(altarEntry.zoneRadius, Math.max(4, cfg.kingdom().claimRadius));
            // Arène à marché (Oasis des Pharaons) : marchands et coffres aux repères du plan, pas en cercle autour de l'autel
            var market = com.wavesurvivor.arena.ArenaAltar.market(merchLvl, overrideSpawnPos);
            if (market != null) {
                java.util.List<BlockPos> mpos = new java.util.ArrayList<>();
                for (int i = 0; i < merchantNames(cfg).size(); i++) mpos.add(i < market.merchants().size() ? market.merchants().get(i) : null);
                MerchantSpawner.spawnAll(activeHorde, merchLvl, mpos, overrideSpawnPos);
                java.util.List<com.wavesurvivor.altar.AltarLayout.ChestSpot> spots = new java.util.ArrayList<>();
                for (int i = 0; i < market.chestSpots().size() && i < market.chestNames().size(); i++) {
                    var rc = com.wavesurvivor.horde.roulette.RouletteChestRegistry.getByChestName(market.chestNames().get(i));
                    if (rc != null) spots.add(new com.wavesurvivor.altar.AltarLayout.ChestSpot(market.chestSpots().get(i), rc));
                }
                RouletteChestSpawner.spawnAtSpots(merchLvl, spots);
                giveCalmKey(srv, market.calmKey(), cycle);
            } else {
            var zone = com.wavesurvivor.altar.AltarRecipes.peekZone(activeHorde.hordeName);
            var layout = com.wavesurvivor.altar.AltarLayout.compute(merchLvl, overrideSpawnPos, radius, zone, merchantNames(cfg));
            MerchantSpawner.spawnAll(activeHorde, merchLvl, layout.merchants(), overrideSpawnPos);
            RouletteChestSpawner.spawnAtSpots(merchLvl, layout.chests());
            }
        } else {
            if (merchLvl != null) MerchantSpawner.spawnAll(activeHorde, merchLvl);
            // La Faille : coffres autour du Monolithe de l'île ; sinon les emplacements enregistrés de la horde
            if (!com.wavesurvivor.horde.rift.RiftManager.placeChests(merchLvl)) RouletteChestSpawner.spawnAll(activeHorde.hordeName, srv);
        }
    }

    /** Récompense d'un Calme réussi (arène à marché) : chaque joueur reçoit la clé du coffre indiqué par le plan (pas avant le premier Assaut survécu). */
    private static void giveCalmKey(MinecraftServer srv, String chestName, int cycle) {
        if (chestName == null || chestName.isBlank() || cycle < 1) return;
        String[] names = chestName.split("\\|"); // plusieurs coffres possibles (« A|B|C ») : chaque joueur reçoit la clé de l'un d'eux, au hasard
        for (var p : srv.getPlayerList().getPlayers()) {
            String pick = names[srv.overworld().random.nextInt(names.length)].trim();
            var rc = com.wavesurvivor.horde.roulette.RouletteChestRegistry.getByChestName(pick);
            if (rc == null) continue;
            net.minecraft.world.item.ItemStack key = com.wavesurvivor.horde.loot.LootItems.resolve("roulettechest:key_" + rc.configKey(), 1);
            if (key.isEmpty()) continue;
            net.minecraftforge.items.ItemHandlerHelper.giveItemToPlayer(p, key);
            p.sendSystemMessage(com.wavesurvivor.i18n.WSLang.c("kingdom.calm_key", pick));
        }
    }

    /** Mode Kingdom — fin du Calme : marchands et coffres repartent. */
    public void kingdomCalmEnd(MinecraftServer srv) {
        MerchantSpawner.despawnAll(srv);
        RouletteChestSpawner.despawnAll(srv);
    }

    /** Mode Kingdom — événements du chaos pendant les Assauts (même réglage que les hordes classiques). */
    public void kingdomChaosTick(MinecraftServer srv) { kingdomChaosTick(srv, false); }

    /** @param resourceOnly Calme : seuls les événements de ressources (gisement, arbre) sont tirés. */
    public void kingdomChaosTick(MinecraftServer srv, boolean resourceOnly) {
        if (activeHorde == null || activeHorde.configData == null) return;
        if (srv.getTickCount() % 20 == 0) tickOwnTimers(srv);   // 2.1 : minuteurs perso (même Chaos désactivé)
        HordeConfigMultiData.ConfigDataInner cfg = activeHorde.configData;
        if (!cfg.chaosEnabled || cfg.chaosEvents == null || cfg.chaosEvents.isEmpty()) return;
        if (nextChaosTick < 0) scheduleNextChaos(srv);
        if (srv.getTickCount() >= nextChaosTick) {
            triggerRandomChaos(cfg, srv, resourceOnly);
            scheduleNextChaos(srv);
        }
    }

    /** Événements du chaos de la horde en cours (vide s'il n'y en a pas). */
    public List<ChaosEvent> activeChaosEvents() {
        return activeHorde != null && activeHorde.configData != null && activeHorde.configData.chaosEvents != null ? activeHorde.configData.chaosEvents : List.of();
    }

    /** Événement de ressources (bénéfique) : gisement de minerai ou arbre. */
    public static boolean isResourceEvent(ChaosEvent ev) {
        return ev != null && ("gisement".equalsIgnoreCase(ev.type) || "arbre".equalsIgnoreCase(ev.type));
    }

    /** Mode Kingdom — tirage d'un « assaut spécial » (même chance et mêmes poids que les vagues spéciales). */
    public SpecialWave kingdomPickSpecial(int assault) {
        return activeHorde == null || activeHorde.configData == null ? null : pickSpecialWave(activeHorde.configData, assault);
    }

    /**
     * Fin d'une partie Kingdom.
     * @param victory vrai : les 4 portails sont détruits → unités restantes retirées, récompenses et fin normale.
     *                faux : limite de sécurité atteinte → arrêt sans récompense.
     */
    /** Faille : retire les ennemis encore en vie à la fin des assauts du Siège (la partie continue en Contre-offensive). */
    public void clearKingdomMobs() {
        killAllActiveMobs();
    }

    public void endKingdom(boolean victory) {
        if (server == null) return;
        com.wavesurvivor.horde.kingdom.vocation.VocationXp.finish(server, victory); // Vocations : XP de Maitrise versee (x victoire / x defaite)
        if (victory) {
            killAllActiveMobs();
            finishHorde(server);
        } else {
            stop();
        }
    }

    private void finishHorde(MinecraftServer srv) {
        String name = activeHorde != null ? activeHorde.hordeName : "?";
        WaveSurvivorMod.LOGGER.info("[HordeManager] Horde '{}' TERMINÉE.", name);
        boolean riftMid = com.wavesurvivor.horde.rift.RiftManager.midCampaign(); // 2.0 : phase intermédiaire de la Faille (récompenses à la toute fin)
        if (!riftMid) broadcastImportant(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.horde_59a3") + com.wavesurvivor.i18n.WSLang.t(name) + com.wavesurvivor.i18n.WSLang.t("srv.terminee")).withStyle(ChatFormatting.GREEN));
        if (!riftMid && activeHorde != null && (!com.wavesurvivor.horde.bossrush.BossRush.active() || com.wavesurvivor.horde.bossrush.BossRush.leaderboardRewards())) RewardsDistributor.distribute(activeHorde, srv);
        com.wavesurvivor.horde.bossrush.BossRush.onVictory(srv); // Boss Rush : chrono et classement
        if (activeHorde != null && !com.wavesurvivor.horde.bossrush.BossRush.active()) com.wavesurvivor.horde.roulette.SealedKey.onHordeWon(srv); // horde sans aucune mort : Clé scellée
        com.wavesurvivor.arena.ArenaSession.onVictory(srv);      // arène : coffre de récompense (une fois par arène)
        // PR gagnés en jouant (avant l'enregistrement de la victoire : on sait si c'est la première)
        if (!riftMid && activeHorde != null) com.wavesurvivor.horde.renaissance.RenaissanceRewards.payout(srv, activeHorde, true);
        // 1.7 — Statistiques : horde gagnée (ou Boss Rush) pour chaque joueur présent
        if (!riftMid && activeHorde != null) {
            if (com.wavesurvivor.horde.bossrush.BossRush.active()) com.wavesurvivor.horde.stats.PlayerStats.addForAll(srv, "bossrush_wins", 1);
            else {
                com.wavesurvivor.horde.stats.PlayerStats.addForAll(srv, "hordes_won", 1);
                com.wavesurvivor.horde.stats.PlayerStats.addForAll(srv, com.wavesurvivor.horde.stats.PlayerStats.WON_PREFIX + activeHorde.hordeName, 1);
            }
        }
        // 2.3 — Records par horde (fiche « Le mode ») : temps, vague / Assaut atteint, durée moyenne
        if (!riftMid && activeHorde != null && !com.wavesurvivor.horde.bossrush.BossRush.active() && !com.wavesurvivor.horde.rift.RiftManager.isActive())
            com.wavesurvivor.horde.stats.ModeRecords.endForAll(srv, activeHorde.hordeName, true, startedAtTick > 0 ? srv.getTickCount() - startedAtTick : 0, recordWave(), false);
        // Progression : horde terminée (au niveau de difficulté en cours) pour les joueurs connectés
        // Le Boss Rush ne compte pas comme avoir terminé la horde (déblocages, première victoire)
        if (!riftMid && activeHorde != null && !com.wavesurvivor.horde.bossrush.BossRush.active()) com.wavesurvivor.horde.difficulty.HordeProgress.recordWin(srv, activeHorde.hordeName);
        if (!riftMid) com.wavesurvivor.altar.AltarDefense.onHordeEnd(srv, true);
        com.wavesurvivor.horde.skill.NecroTracker.clearAll();
        com.wavesurvivor.horde.boss.LicheController.clearAll(srv);
        com.wavesurvivor.horde.breach.BreachManager.clearAll(srv);
        com.wavesurvivor.horde.kingdom.KingdomManager.stop(srv);
        com.wavesurvivor.horde.boss.CavalierController.clearAll(srv);
        com.wavesurvivor.horde.anomaly.AnomalyManager.clearAll();
        com.wavesurvivor.horde.boss.XaltorController.clearAll(srv);
        com.wavesurvivor.horde.chaos.TotemAuraManager.clearAll(srv);
        com.wavesurvivor.horde.skill.MagicBolts.clearAll();
        BossManager.clearAll(srv);
        ChaosTracker.clearAll(srv);
        HordeHudManager.hide();
        MobRegistry.clear();
        KillTracker.stopTracking();
        com.wavesurvivor.horde.benediction.BlessingStats.recordRun(srv, true); // statistiques des bénédictions (1.8)
        if (!riftMid) RogueUpgradeManager.clearAllPlayers(srv); // Faille : les bénédictions de la Horde sont gardées pour le Siège, la Contre-offensive et le Titan
        MerchantSpawner.despawnAll(srv);
        RouletteChestSpawner.despawnAll(srv);
        com.wavesurvivor.horde.rift.RiftManager.onHordeEnd(true); // 2.0 : la Faille prend le relais (pause de fin)
        state = State.FINISHED;
        reset();
    }

    public void tick(MinecraftServer srv) {
        if (state != State.RUNNING && state != State.WAITING_NEXT_WAVE && state != State.PAUSED) return;
        if (activeHorde == null || activeHorde.configData == null) return;

        // Mode Kingdom : tout le déroulement est géré par le KingdomManager
        if (com.wavesurvivor.horde.kingdom.KingdomManager.isActive()) {
            com.wavesurvivor.horde.kingdom.KingdomManager.tick(srv);
            return;
        }

        long now = srv.getTickCount();
        HordeConfigMultiData.ConfigDataInner cfg = activeHorde.configData;

        // Sauvegarde de partie toutes les 30 s (reprise possible même après un plantage)
        if (now % 600 == 0) HordeSession.capture(srv);

        // Arène du boss final ouverte : la horde est en pause, seul le raid tourne
        if (com.wavesurvivor.horde.kingdom.RaidManager.isOpen()) {
            com.wavesurvivor.horde.kingdom.RaidManager.tickFromHorde(now);
            com.wavesurvivor.horde.boss.BossManager.updateBars(srv);
            return;
        }

        // Dispatch HUD selon state
        if (state == State.RUNNING) {
            HordeHudManager.update(com.wavesurvivor.horde.bossrush.BossRush.active() ? com.wavesurvivor.horde.bossrush.BossRush.hudWave() : currentWave,
                    com.wavesurvivor.horde.bossrush.BossRush.active() ? com.wavesurvivor.horde.bossrush.BossRush.hudTotal() : com.wavesurvivor.horde.endless.Endless.hudTotal(cfg.totalWaves, currentWave));
        } else if (state == State.WAITING_NEXT_WAVE || state == State.PAUSED) {
            int secondsRemaining = (int) Math.max(0, (nextActionTick - now) / 20);
            HordeHudManager.updateCountdown(com.wavesurvivor.horde.bossrush.BossRush.active() ? com.wavesurvivor.horde.bossrush.BossRush.hudWave() : currentWave,
                    com.wavesurvivor.horde.bossrush.BossRush.active() ? com.wavesurvivor.horde.bossrush.BossRush.hudTotal() : com.wavesurvivor.horde.endless.Endless.hudTotal(cfg.totalWaves, currentWave),
                    secondsRemaining, currentDelaySeconds, state == State.PAUSED);
        }

        if (now % 20 == 0 && cfg.gameOverRadius > 0 && cfg.gameOverRadius < 1000) {
            checkGameOverRadius(cfg, srv);
            if (state == State.IDLE) return;
        }

        if (now % 20 == 0 && !com.wavesurvivor.horde.kingdom.KingdomManager.isActive()) tickOwnTimers(srv);   // 2.1 : minuteurs perso
        if (cfg.chaosEnabled && cfg.chaosEvents != null && !cfg.chaosEvents.isEmpty()
                && now >= nextChaosTick && state == State.RUNNING && !com.wavesurvivor.horde.bossrush.BossRush.active()) {
            triggerRandomChaos(cfg, srv);
            scheduleNextChaos(srv);
        }

        if (state == State.RUNNING) {
            tickPendingSpawns(now);
            // Fin de vague forcée : ≤ 10 % de la vague en vie → compte à rebours, puis les survivantes disparaissent
            boolean forced = WaveCleanup.tick(srv, now, pendingSpawns.isEmpty(), cfg.forceEndSeconds);
            boolean cleared = forced || isWaveClear(now);
            boolean timeout = !com.wavesurvivor.horde.bossrush.BossRush.active() && (now - waveStartedAtTick) > WAVE_MAX_DURATION_TICKS;
            if (cleared || timeout) {
                if (timeout) {
                    WaveSurvivorMod.LOGGER.warn("[HordeManager] Vague {} timeout, passe au suivant.", currentWave);
                    pendingSpawns.clear();
                }
                // Brèches encore ouvertes : se referment en renforçant la horde ; renforts retirés
                com.wavesurvivor.horde.breach.BreachManager.onWaveEnd(srv);
                if (cleared && com.wavesurvivor.horde.endless.Endless.countsForPr(currentWave)) com.wavesurvivor.horde.renaissance.RenaissanceRewards.onWaveCleared(); // PR : vague terminée (sans fin : +1 PR toutes les 2 vagues au-delà des vagues normales)
                if (cleared) com.wavesurvivor.horde.stats.PlayerStats.addForAll(srv, "waves_cleared", 1); // 1.7 : statistiques
                // Horde classique : gisements / arbres garantis pendant la pause entre deux vagues
                if (cleared && !com.wavesurvivor.horde.kingdom.KingdomManager.isActive() && !com.wavesurvivor.horde.bossrush.BossRush.active()) spawnGuaranteedResources(srv);
                // Dernière vague clear → terminer immédiatement (pas de délai) ; Boss Rush : dernier boss retenu
                if ((currentWave >= cfg.totalWaves && !com.wavesurvivor.horde.endless.Endless.active()) || com.wavesurvivor.horde.bossrush.BossRush.isLastStage(currentWave)) {
                    broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.vague_5e08") + currentWave + com.wavesurvivor.i18n.WSLang.t("srv.nettoyee")).withStyle(ChatFormatting.GREEN));
                    // Arène du boss final : un portail s'ouvre près de l'autel au lieu de terminer la horde
                    if (raidBoss != null) {
                        openClassicRaid(cfg, srv);
                        return;
                    }
                    finishHorde(srv);
                    return;
                }
                WavePauseEntry pause = com.wavesurvivor.horde.bossrush.BossRush.active() ? null : findWavePause(cfg, currentWave);
                state = (pause != null) ? State.PAUSED : State.WAITING_NEXT_WAVE;
                long delaySec = (pause != null) ? pause.pauseDuration : (com.wavesurvivor.horde.bossrush.BossRush.active() ? com.wavesurvivor.horde.bossrush.BossRush.pauseSeconds() : cfg.delayBetweenWaves);
                nextActionTick = now + Math.max(20, delaySec * 20L);
                currentDelaySeconds = (int) delaySec;
                // Palier du mode Sans fin : coffre puis choix Continuer / Encaisser (pas de « Prêt » pendant le choix)
                boolean tierVote = com.wavesurvivor.horde.endless.EndlessTiers.onPause(srv, currentWave, now);
                // Bouton « Prêt » : la pause est confiée au moteur (tous prêts = la vague suivante démarre tout de suite)
                if (!tierVote) com.wavesurvivor.horde.ready.ReadyManager.begin(this, new com.wavesurvivor.horde.ready.ReadyManager.Pause() {
                    public java.util.List<ServerPlayer> players() {
                        java.util.List<ServerPlayer> l = new java.util.ArrayList<>();
                        for (ServerPlayer p : srv.getPlayerList().getPlayers()) if (!p.isSpectator()) l.add(p);
                        return l;
                    }
                    public void skip() { nextActionTick = srv.getTickCount(); }
                }, cfg.ready, now, nextActionTick);
                broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.vague_5e08") + currentWave + com.wavesurvivor.i18n.WSLang.t("srv.nettoyee")).withStyle(ChatFormatting.GREEN));
                if (pause != null) {
                    broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.pause_plus_longue") + pause.pauseDuration + "s").withStyle(ChatFormatting.AQUA));
                }
                // Bénédictions : proposer un don à chaque joueur pour cette vague terminée
                if (com.wavesurvivor.horde.bossrush.BossRush.active()) {
                    com.wavesurvivor.horde.bossrush.BossRush.onPause(srv); // les joueurs en vie récupèrent (si réglé)
                    if (com.wavesurvivor.horde.bossrush.BossRush.blessings()) RogueUpgradeManager.openMenuForAll(srv, currentWave);
                } else {
                    RogueUpgradeManager.openMenuForAll(srv, currentWave);
                }

                // Marchands + roulette chests : spawn pendant la pause entre vagues
                ServerLevel merchLvl = resolveLevel(cfg);
                com.wavesurvivor.altar.AltarStore.AltarEntry altarEntry = (overrideSpawnPos != null && overrideSpawnDim != null)
                        ? com.wavesurvivor.altar.AltarStore.get(overrideSpawnDim, overrideSpawnPos) : null;
                if (merchLvl != null && altarEntry != null && altarEntry.zoneRadius > 0) {
                    // Horde lancée depuis un autel avec zone : disposition auto/manuelle dans la zone
                    var zone = com.wavesurvivor.altar.AltarRecipes.peekZone(activeHorde.hordeName);
                    var layout = com.wavesurvivor.altar.AltarLayout.compute(merchLvl, overrideSpawnPos,
                            altarEntry.zoneRadius, zone, merchantNames(cfg));
                    MerchantSpawner.spawnAll(activeHorde, merchLvl, layout.merchants(), overrideSpawnPos);
                    RouletteChestSpawner.spawnAtSpots(merchLvl, layout.chests());
                } else {
                    if (merchLvl != null) {
                        MerchantSpawner.spawnAll(activeHorde, merchLvl);
                    }
                    // Roulette chests : spawn pendant la pause entre vagues (même cycle que marchands)
                    if (!com.wavesurvivor.horde.rift.RiftManager.placeChests(merchLvl)) RouletteChestSpawner.spawnAll(activeHorde.hordeName, srv);
                }
            }
            return;
        }

        if (now < nextActionTick) return;

        if (state == State.WAITING_NEXT_WAVE || state == State.PAUSED) {
            com.wavesurvivor.horde.ready.ReadyManager.end(this);
            // Marchands : despawn (avec poof + son) au moment où la vague suivante va démarrer
            MerchantSpawner.despawnAll(srv);
            // Roulette chests : despawn (même cycle)
            RouletteChestSpawner.despawnAll(srv);

            currentWave = com.wavesurvivor.horde.bossrush.BossRush.active() ? com.wavesurvivor.horde.bossrush.BossRush.nextWave(currentWave, cfg.totalWaves) : currentWave + 1;

            if (currentWave > cfg.totalWaves && !com.wavesurvivor.horde.endless.Endless.active()) {
                finishHorde(srv);
                return;
            }

            if (com.wavesurvivor.horde.bossrush.BossRush.active()) com.wavesurvivor.horde.bossrush.BossRush.onStageStart(srv, currentWave); // Boss Rush : pas de monstres, seulement le boss
            else spawnWave(currentWave, cfg);
            if (!com.wavesurvivor.horde.bossrush.BossRush.active()) onAssaultStartTriggers(srv, currentWave);   // 2.1 : événements « par vague »
            com.wavesurvivor.horde.renaissance.Heritage.onWaveStart(srv); // Héritage : Survivant 2
            SpecialWave chosenSpecial = com.wavesurvivor.horde.bossrush.BossRush.active() ? null : pickSpecialWave(cfg, currentWave);
            if (chosenSpecial != null) {
                spawnSpecialWave(currentWave, cfg, chosenSpecial);
                broadcastWaveMessage(cfg, currentWave, chosenSpecial.name, true);
            } else if (!com.wavesurvivor.horde.bossrush.BossRush.active()) {
                broadcastWaveMessage(cfg, currentWave, null, false);
            }
            spawnBossesForWave(currentWave, cfg);
            com.wavesurvivor.horde.endless.Endless.onWaveStart(srv, currentWave); // 1.7 : annonces du mode sans fin

            // Brèches infernales (horde avec breaches.enabled) : s'ouvrent toutes les N vagues
            {
                ServerLevel bl = resolveLevel(cfg);
                BlockPos bc = overrideSpawnPos != null ? overrideSpawnPos : getSpawnCenter(cfg);
                var ae = (overrideSpawnPos != null && overrideSpawnDim != null)
                        ? com.wavesurvivor.altar.AltarStore.get(overrideSpawnDim, overrideSpawnPos) : null;
                if (!com.wavesurvivor.horde.bossrush.BossRush.active()) com.wavesurvivor.horde.breach.BreachManager.onWaveStart(bl, activeHorde.hordeName, currentWave, bc,
                        ae != null ? ae.zoneRadius : 0);
            }

            state = State.RUNNING;
            waveStartedAtTick = now;
            WaveCleanup.reset();
        }
    }

    private boolean isWaveClear(long now) {
        if (waveStartedAtTick < 0) return false;
        if (!pendingSpawns.isEmpty()) return false; // des monstres attendent encore d'apparaître
        if ((now - waveStartedAtTick) < WAVE_CLEAR_GRACE_TICKS) return false;
        return MobRegistry.size() + BossManager.activeBossCount() == 0;
    }

    private void checkGameOverRadius(HordeConfigMultiData.ConfigDataInner cfg, MinecraftServer srv) {
        BlockPos center = getSpawnCenter(cfg);
        int rSq = cfg.gameOverRadius * cfg.gameOverRadius;

        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            double dx = p.getX() - center.getX();
            double dz = p.getZ() - center.getZ();
            double dSq = dx * dx + dz * dz;
            if (dSq > rSq) {
                broadcastImportant(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.game_over") + p.getName().getString()
                        + com.wavesurvivor.i18n.WSLang.t("srv.est_trop_loin_de_la_zone_rayon") + cfg.gameOverRadius + ").").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
                stop();
                return;
            }
        }
    }

    // ─── 2.1 : déclencheurs propres des événements du Chaos ───

    /** Calmes / pauses écoulés depuis le début de la partie (déclencheur « par Calme »). */
    private int calmCount = 0;
    /** Prochain déclenchement des événements à minuteur perso. */
    private final java.util.IdentityHashMap<ChaosEvent, Long> ownTimers = new java.util.IdentityHashMap<>();

    /** Début d'un Assaut (Kingdom, Siège) ou d'une vague (classique) : événements « par Assaut ». */
    public void onAssaultStartTriggers(MinecraftServer srv, int assault) {
        fireTriggered(srv, "assault", Math.max(1, assault));
    }

    /** Déclenche les événements du mode donné dont le tour est venu (1 fois tous les trigEvery), trigCount fois chacun. */
    private void fireTriggered(MinecraftServer srv, String mode, int index) {
        if (srv == null || activeHorde == null || activeHorde.configData == null || activeHorde.configData.chaosEvents == null) return;
        if (com.wavesurvivor.horde.bossrush.BossRush.active()) return;
        int k = 0;
        for (ChaosEvent ev : activeHorde.configData.chaosEvents) {
            if (ev == null || !mode.equalsIgnoreCase(ev.trigger)) continue;
            int every = Math.max(1, ev.trigEvery);
            if ((index - 1) % every != 0) continue;
            k = fireOwn(srv, ev, k);
        }
    }

    /** Fait apparaître un événement trigCount fois (une apparition toutes les 3 s) ; renvoie le décalage suivant. */
    private int fireOwn(MinecraftServer srv, ChaosEvent ev, int k) {
        int n = Math.max(1, Math.min(10, ev.trigCount));
        for (int i = 0; i < n; i++) {
            final ChaosEvent e = ev;
            int delay = 20 + (k++) * 60;
            com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(srv, delay, () -> {
                if (!isRunning() || activeHorde == null || activeHorde.configData == null) return;
                ServerLevel lvl = resolveLevel(activeHorde.configData);
                if (lvl == null) return;
                BlockPos c;
                if (com.wavesurvivor.horde.kingdom.KingdomManager.isActive())   // ressources dans le royaume, le reste entre le claim et les Portes
                    c = isResourceEvent(e) ? com.wavesurvivor.horde.kingdom.KingdomManager.center() : com.wavesurvivor.horde.kingdom.KingdomManager.chaosCenter();
                else c = getSpawnCenter(activeHorde.configData);
                if (c != null) ChaosApplier.apply(e, lvl, c, srv);
            }, "chaos trigger");
        }
        return k;
    }

    /** Minuteurs perso (chaque seconde, pendant toute la partie : vagues, pauses, Assauts et Calmes). */
    private void tickOwnTimers(MinecraftServer srv) {
        if (activeHorde == null || activeHorde.configData == null || activeHorde.configData.chaosEvents == null) return;
        if (com.wavesurvivor.horde.bossrush.BossRush.active()) return;
        long now = srv.getTickCount();
        for (ChaosEvent ev : activeHorde.configData.chaosEvents) {
            if (ev == null || !"timer".equalsIgnoreCase(ev.trigger)) continue;
            int min = Math.max(5, ev.trigMin), max = Math.max(min, ev.trigMax);
            Long at = ownTimers.get(ev);
            if (at == null) { ownTimers.put(ev, now + (min + RNG.nextInt(max - min + 1)) * 20L); continue; }
            if (now < at) continue;
            fireOwn(srv, ev, 0);
            ownTimers.put(ev, now + (min + RNG.nextInt(max - min + 1)) * 20L);
        }
    }

    private void scheduleNextChaos(MinecraftServer srv) {
        if (activeHorde == null || activeHorde.configData == null) return;
        HordeConfigMultiData.ConfigDataInner cfg = activeHorde.configData;
        if (!cfg.chaosEnabled) { nextChaosTick = -1; return; }
        int min = Math.max(10, cfg.chaosMinInterval);
        int max = Math.max(min + 1, cfg.chaosMaxInterval);
        int sec = min + RNG.nextInt(max - min + 1);
        nextChaosTick = srv.getTickCount() + sec * 20L;
        WaveSurvivorMod.LOGGER.info("[Chaos] Prochain event dans {}s", sec);
    }

    private void triggerRandomChaos(HordeConfigMultiData.ConfigDataInner cfg, MinecraftServer srv) {
        triggerRandomChaos(cfg, srv, false);
    }

    /**
     * Gisements et arbres GARANTIS (réglage « Garantis par Calme » de l'éditeur) : à chaque Calme (Kingdom) ou pause
     * entre deux vagues (classique), chaque événement concerné apparaît N fois, un à la fois toutes les 6 s.
     */
    public void spawnGuaranteedResources(MinecraftServer srv) {
        if (srv == null || activeHorde == null || activeHorde.configData == null || activeHorde.configData.chaosEvents == null) return;
        calmCount++;
        fireTriggered(srv, "calm", calmCount);
        int k = 0;
        for (ChaosEvent ev : activeHorde.configData.chaosEvents) {
            if (ev == null || !isResourceEvent(ev) || ev.guaranteed <= 0 || ev.ownTrigger()) continue;
            int n = Math.min(5, ev.guaranteed);
            // Seigneur 7 (Kingdom) : ressources de Calme +20 % (une ressource de plus avec 20 % de chance par ressource garantie)
            if (com.wavesurvivor.horde.kingdom.KingdomManager.isActive() && com.wavesurvivor.horde.renaissance.Heritage.anyone(srv, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 7)
                    && java.util.concurrent.ThreadLocalRandom.current().nextDouble() < 0.2 * n) n++;
            for (int i = 0; i < n; i++) {
                final ChaosEvent e = ev;
                int delay = 100 + (k++) * 120;
                com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(srv, delay, () -> {
                    if (!isRunning() || activeHorde == null || activeHorde.configData == null) return;
                    ServerLevel lvl = resolveLevel(activeHorde.configData);
                    if (lvl == null) return;
                    BlockPos c = com.wavesurvivor.horde.kingdom.KingdomManager.isActive()
                            ? com.wavesurvivor.horde.kingdom.KingdomManager.center() : getSpawnCenter(activeHorde.configData);
                    if (c != null) ChaosApplier.apply(e, lvl, c, srv);
                }, "guaranteed resource");
            }
        }
    }

    private void triggerRandomChaos(HordeConfigMultiData.ConfigDataInner cfg, MinecraftServer srv, boolean resourceOnly) {
        List<ChaosEvent> events = cfg.chaosEvents;
        if (events == null || events.isEmpty()) return;
        {   // 2.1 : les événements à déclencheur propre (minuteur perso, par Calme, par Assaut) ne sont pas tirés au hasard
            List<ChaosEvent> pool = new java.util.ArrayList<>();
            for (ChaosEvent ev : events) if (ev != null && !ev.ownTrigger()) pool.add(ev);
            if (pool.isEmpty()) return;
            events = pool;
        }
        if (resourceOnly) {
            // Calme : ressources, et les événements marqués « calme » (soleil de plomb, nuée, crue de l'oasis…)
            List<ChaosEvent> res = new java.util.ArrayList<>();
            for (ChaosEvent ev : events) if (isResourceEvent(ev) || (ev != null && "calme".equalsIgnoreCase(ev.phase))) res.add(ev);
            if (res.isEmpty()) return;
            events = res;
        } else if (com.wavesurvivor.horde.kingdom.KingdomManager.isActive()) {
            // Assaut : tout sauf les événements réservés au Calme
            List<ChaosEvent> res = new java.util.ArrayList<>();
            for (ChaosEvent ev : events) if (ev != null && !"calme".equalsIgnoreCase(ev.phase)) res.add(ev);
            if (res.isEmpty()) return;
            events = res;
        }
        ChaosEvent picked = events.get(RNG.nextInt(events.size()));
        ServerLevel level = resolveLevel(cfg);
        if (level == null) return;
        // Mode Kingdom : le chaos tombe entre le claim et les Portes (jamais dans le royaume ni sur une Porte)
        BlockPos center = com.wavesurvivor.horde.kingdom.KingdomManager.isActive()
                ? com.wavesurvivor.horde.kingdom.KingdomManager.chaosCenter()
                : getSpawnCenter(cfg);
        ChaosApplier.apply(picked, level, center, srv);
        // Exploitant présent (Kingdom) : 50 % de chance qu'un gisement ou un arbre de plus accompagne un autre événement
        if (com.wavesurvivor.horde.kingdom.KingdomRoles.present(com.wavesurvivor.horde.kingdom.KingdomRoles.Role.MINER)
                && !isResourceEvent(picked)
                && RNG.nextDouble() < com.wavesurvivor.horde.kingdom.vocation.Voc.base(com.wavesurvivor.horde.kingdom.KingdomRoles.Role.MINER, "frequencyBonus", 0.15) + com.wavesurvivor.horde.kingdom.vocation.Voc.pct(com.wavesurvivor.horde.kingdom.KingdomRoles.Role.MINER, "miner.abundance.frequency")) {
            List<ChaosEvent> deposits = new java.util.ArrayList<>();
            for (ChaosEvent ev : cfg.chaosEvents) if (isResourceEvent(ev)) deposits.add(ev);
            if (!deposits.isEmpty()) {
                ChaosApplier.apply(deposits.get(RNG.nextInt(deposits.size())), level,
                        com.wavesurvivor.horde.kingdom.KingdomManager.chaosCenter(), srv);
            }
        }
    }

    private SpecialWave pickSpecialWave(HordeConfigMultiData.ConfigDataInner cfg, int wave) {
        // Vague forcée par /ws special <nom> (tests) : prioritaire sur le tirage (et sur les vagues exclues)
        if (forcedSpecialWave != null && cfg.specialWaves != null) {
            String want = forcedSpecialWave;
            forcedSpecialWave = null;
            for (SpecialWave sw : cfg.specialWaves) if (want.equalsIgnoreCase(sw.name)) return sw;
        }
        if (!cfg.useSpecialWaves || cfg.specialWaves == null || cfg.specialWaves.isEmpty()) return null;
        // Seules les vagues spéciales autorisées à cette vague participent au tirage (« Vagues exclues »)
        java.util.List<SpecialWave> pool = new java.util.ArrayList<>();
        for (SpecialWave sw : cfg.specialWaves) if (sw.chance > 0 && sw.allowedAt(wave)) pool.add(sw);
        if (pool.isEmpty()) return null;
        if (cfg.specialWaveChance > 0 && RNG.nextInt(100) >= cfg.specialWaveChance) return null;
        int totalWeight = 0;
        // chance = poids relatif ; 0 = vague désactivée (jamais tirée)
        for (SpecialWave sw : pool) totalWeight += sw.chance;
        if (totalWeight <= 0) return null;
        int r = RNG.nextInt(totalWeight);
        int cum = 0;
        for (SpecialWave sw : pool) {
            cum += sw.chance;
            if (r < cum) return sw;
        }
        return null;
    }

    private void spawnSpecialWave(int wave, HordeConfigMultiData.ConfigDataInner cfg, SpecialWave sw) {
        if (sw.entities == null || sw.entities.isEmpty()) return;
        ServerLevel level = resolveLevel(cfg);
        if (level == null) return;
        int playerCount = Math.max(1, server.getPlayerList().getPlayerCount());
        int radius = Math.max(1, cfg.spawnRadius);
        BlockPos center = getSpawnCenter(cfg);

        int total = 0;
        for (SpecialWave.SpecialWaveEntity swe : sw.entities) {
            HordeEntity h = swe.toHordeEntity();
            int count = (int) Math.round(h.getCountForWave(com.wavesurvivor.horde.endless.Endless.templateWave(wave), playerCount)
                    * com.wavesurvivor.horde.endless.Endless.countFactor(wave));
            queueSpawn(level, h, center, radius, count, playerCount);
            int done = Math.max(0, count);
            total += done;
        }
        WaveSurvivorMod.LOGGER.info("[SpecialWave '{}' - Wave {}] {} mobs en plus des normaux.", sw.name, wave, total);
    }

    private void broadcastWaveMessage(HordeConfigMultiData.ConfigDataInner cfg, int wave, String specialName, boolean isSpecial) {
        SpawnMessages sm = cfg.spawnMessages;
        String template;
        String soundId = null;
        if (sm != null) {
            template = isSpecial ? sm.specialWave : sm.normalWave;
            if (sm.useSound) {
                soundId = isSpecial ? sm.specialSound : sm.normalSound;
            }
        } else {
            template = com.wavesurvivor.i18n.WSLang.t("srv.vague_wave_total");
        }
        if (template == null || template.isBlank()) {
            template = com.wavesurvivor.i18n.WSLang.t("srv.vague_wave_total");
        }
        template = com.wavesurvivor.i18n.WSLang.t(template); // message de la config, traduit
        String rendered = template
                .replace("{wave}", String.valueOf(wave))
                .replace("{total}", com.wavesurvivor.horde.endless.Endless.extraWaves(wave) > 0 ? "∞" : String.valueOf(cfg.totalWaves))
                .replace("{name}", specialName != null ? com.wavesurvivor.i18n.WSLang.t(specialName) : "");
        broadcast(Component.literal(rendered).withStyle(isSpecial ? ChatFormatting.DARK_PURPLE : ChatFormatting.YELLOW));

        if (soundId != null && !soundId.isBlank()) {
            playGlobalSound(soundId);
        }
    }

    private void playGlobalSound(String soundId) {
        try {
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(new ResourceLocation(soundId));
            if (sound == null || server == null) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.level().playSound(null, p.blockPosition(), sound, SoundSource.MASTER, 1.0f, 1.0f);
            }
        } catch (Exception ignore) {}
    }

    private WavePauseEntry findWavePause(HordeConfigMultiData.ConfigDataInner cfg, int wave) {
        if (!cfg.useWavePauses || cfg.wavePauses == null) return null;
        for (WavePauseEntry p : cfg.wavePauses) {
            if (p.interval > 0 && wave % p.interval == 0) return p;
        }
        return null;
    }

    private void spawnWave(int wave, HordeConfigMultiData.ConfigDataInner cfg) {
        com.wavesurvivor.horde.benediction.BlessingEffects.onWaveStart(server); // bénédiction de l'Aube
        if (cfg.hordeEntities == null || cfg.hordeEntities.isEmpty()) {
            WaveSurvivorMod.LOGGER.warn("[Wave {}] hordeEntities vide.", wave);
            return;
        }
        ServerLevel level = resolveLevel(cfg);
        if (level == null) return;

        int playerCount = Math.max(1, server.getPlayerList().getPlayerCount());
        int radius = Math.max(1, cfg.spawnRadius);

        boolean useMulti = "multi".equalsIgnoreCase(cfg.spawnType) && cfg.multiSpawns != null && !cfg.multiSpawns.isEmpty();
        List<MultiSpawnEntry> points = useMulti ? cfg.multiSpawns : null;

        int totalSpawned = 0;
        // Héritage — Seigneur 5 : 2 premières vagues −15 % de monstres
        boolean lordFirst = wave <= 2 && com.wavesurvivor.horde.renaissance.Heritage.anyone(server, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 5);
        for (HordeEntity template : cfg.hordeEntities) {
            // 1.7 — Mode sans fin : au-delà de la dernière vague, mêmes monstres que la dernière vague, en nombre croissant
            int totalCount = (int) Math.round(template.getCountForWave(com.wavesurvivor.horde.endless.Endless.templateWave(wave), playerCount)
                    * com.wavesurvivor.horde.endless.Endless.countFactor(wave));
            if (lordFirst && totalCount > 1) totalCount = Math.max(1, (int) Math.round(totalCount * 0.85));
            if (totalCount <= 0) continue;

            if (useMulti) {
                int distributed = 0;
                for (int i = 0; i < points.size(); i++) {
                    MultiSpawnEntry pt = points.get(i);
                    int share = (i == points.size() - 1)
                            ? totalCount - distributed
                            : (int) Math.round(totalCount * pt.percentage / 100.0);
                    if (share <= 0) continue;
                    distributed += share;
                    BlockPos c = new BlockPos(pt.x, pt.y, pt.z);
                    int done = share;
                    queueSpawn(level, template, c, radius, share, playerCount);
                    totalSpawned += done;
                }
            } else {
                BlockPos c = getSpawnCenter(cfg);
                int done = totalCount;
                queueSpawn(level, template, c, radius, totalCount, playerCount);
                totalSpawned += done;
            }
        }
        WaveSurvivorMod.LOGGER.info("[Wave {}] Normale : {} mob(s), {} joueur(s).", wave, totalSpawned, playerCount);
    }

    private void spawnBossesForWave(int wave, HordeConfigMultiData.ConfigDataInner cfg) {
        if (!cfg.useBossWaves || cfg.bossWaves == null || cfg.bossWaves.isEmpty()) return;
        ServerLevel level = resolveLevel(cfg);
        if (level == null) return;

        int radius = Math.max(1, cfg.spawnRadius);
        BlockPos center = getSpawnCenter(cfg);

        for (BossWave boss : cfg.bossWaves) {
            if (boss.waveNumber != wave) continue;
            // Arène du boss final : le boss de la dernière vague ne sort pas, il attend dans son arène
            if (cfg.raidArena && wave >= cfg.totalWaves && raidBoss == null && !com.wavesurvivor.horde.endless.Endless.active()) {
                raidBoss = boss;
                broadcast(Component.literal(com.wavesurvivor.i18n.WSLang.t("raid.await_classic", com.wavesurvivor.i18n.WSLang.t(boss.bossName))));
                continue;
            }
            boolean ok = BossManager.spawnBoss(level, boss, center, radius, server);
            if (ok) {
                broadcastImportant(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.boss_b2e9") + com.wavesurvivor.i18n.WSLang.t(boss.bossName) + com.wavesurvivor.i18n.WSLang.t("srv.apparait")).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            }
        }
        // 1.7 — Mode sans fin : un boss de la horde revient périodiquement au-delà de la dernière vague
        BossWave endlessBoss = com.wavesurvivor.horde.endless.Endless.bossFor(cfg, wave);
        if (endlessBoss != null && BossManager.spawnBoss(level, endlessBoss, center, radius, server)) {
            broadcastImportant(Component.literal(com.wavesurvivor.i18n.WSLang.t("srv.boss_b2e9") + com.wavesurvivor.i18n.WSLang.t(endlessBoss.bossName) + com.wavesurvivor.i18n.WSLang.t("srv.apparait")).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }
    }

    private ServerLevel resolveLevel(HordeConfigMultiData.ConfigDataInner cfg) {
        if (server == null) return null;
        String dim = overrideSpawnDim != null ? overrideSpawnDim
                : (cfg.spawnCoords != null && cfg.spawnCoords.dimension != null
                        ? cfg.spawnCoords.dimension : "minecraft:overworld");
        try {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(dim));
            ServerLevel lvl = server.getLevel(key);
            if (lvl != null) return lvl;
        } catch (Exception ignore) {}
        return server.overworld();
    }

    /** Annonces de la partie : dans le fil d'événements à gauche de l'écran (plus dans le chat). */
    private void broadcast(Component msg) {
        announce(msg, false);
    }

    /** Annonce majeure (boss, défaite, fin de horde) : encart plus visible. */
    private void broadcastImportant(Component msg) {
        announce(msg, true);
    }

    private void announce(Component msg, boolean important) {
        if (server == null) return;
        com.wavesurvivor.network.EventFeedPacket.toAll(server, msg, important ? "minecraft:wither_skeleton_skull" : "",
                important ? com.wavesurvivor.network.EventFeedPacket.DANGER : com.wavesurvivor.network.EventFeedPacket.HORDE, important);
    }

    public void reset() {
        raidBoss = null;
        // Fin de horde (victoire, défaite, arrêt, nouvelle horde) : la sauvegarde de partie est effacée
        // (sauf pendant la fermeture du serveur, qui vient justement de l'enregistrer)
        HordeSession.discard(server);
        com.wavesurvivor.horde.mutator.HordeMutators.clear();
        com.wavesurvivor.horde.difficulty.HordeDifficulty.clear();
        com.wavesurvivor.horde.daily.DailyServer.clear();
        com.wavesurvivor.horde.bossrush.BossRush.clear();
        com.wavesurvivor.horde.endless.Endless.clear();
        com.wavesurvivor.horde.frost.StormManager.clearAll();
        com.wavesurvivor.horde.roulette.GameChestKeys.clear();
        com.wavesurvivor.horde.quake.QuakeManager.clearAll();
        com.wavesurvivor.horde.chaos.DesertEvents.clearAll(server); // 1.9 : mirages, soleil de plomb, Fiole armée
        com.wavesurvivor.horde.skill.IceFx.clearAll(); // fissures, rochers, pics… encore à l'écran
        this.state = State.IDLE;
        this.activeHorde = null;
        this.currentWave = 0;
        this.startedAtTick = -1L;
        this.nextActionTick = -1L;
        this.waveStartedAtTick = -1L;
        this.nextChaosTick = -1L;
        this.calmCount = 0;
        this.ownTimers.clear();
        this.overrideSpawnPos = null;
        this.overrideSpawnDim = null;
        this.forcedSpecialWave = null;
        this.pendingSpawns.clear();
        this.fallbackCenter = null;
        com.wavesurvivor.horde.spawn.SpawnZone.clear(); // la zone sera rescannée au prochain lancement
        com.wavesurvivor.arena.ArenaSession.end();      // arène : grille refermée, braseros rallumés
        this.nextBatchTick = 0L;
    }

    // ─── Spawn progressif (par lots) ───
    // Les monstres d'une vague sont mis en file d'attente puis libérés par lots de spawnBatchSize
    // toutes les spawnBatchInterval secondes. Chaque lot pioche un monstre de chaque type à tour de rôle
    // (vagues mélangées). spawnBatchSize = 0 → tout apparaît d'un coup (ancien comportement).

    private static final class PendingSpawn {
        final ServerLevel level;
        final HordeEntity template;
        final BlockPos center;
        final int radius;
        final int players;
        int left;

        PendingSpawn(ServerLevel level, HordeEntity template, BlockPos center, int radius, int left, int players) {
            this.level = level;
            this.template = template;
            this.center = center;
            this.radius = radius;
            this.left = left;
            this.players = players;
        }
    }

    private final java.util.List<PendingSpawn> pendingSpawns = new java.util.ArrayList<>();
    private long nextBatchTick = 0L;

    private void queueSpawn(ServerLevel level, HordeEntity template, BlockPos center, int radius, int count, int players) {
        if (count <= 0) return;
        int batch = activeHorde != null && activeHorde.configData != null ? activeHorde.configData.spawnBatchSize : 0;
        if (batch <= 0) {
            HordeSpawner.spawnMobs(level, template, center, radius, count, players);
            return;
        }
        pendingSpawns.add(new PendingSpawn(level, template, center, radius, count, players));
    }

    private void tickPendingSpawns(long now) {
        if (pendingSpawns.isEmpty() || now < nextBatchTick) return;
        HordeConfigMultiData.ConfigDataInner cfg = activeHorde != null ? activeHorde.configData : null;
        int budget = Math.max(1, cfg != null ? cfg.spawnBatchSize : 5);
        double interval = cfg != null ? cfg.spawnBatchInterval : 3.0;
        int idx = 0;
        while (budget > 0 && !pendingSpawns.isEmpty()) {
            if (idx >= pendingSpawns.size()) idx = 0;
            PendingSpawn p = pendingSpawns.get(idx);
            HordeSpawner.spawnMobs(p.level, p.template, p.center, p.radius, 1, p.players);
            p.left--;
            budget--;
            if (p.left <= 0) pendingSpawns.remove(idx);
            else idx++;
        }
        nextBatchTick = now + Math.max(1L, Math.round(Math.max(0.05, interval) * 20));
    }

    public State getState() { return state; }
    public HordeConfigMultiData getActiveHorde() { return activeHorde; }
    /** 2.2 : autel d'où la partie a été lancée (null si aucun) — état « active » du Monolithe runique. */
    public BlockPos altarPos() { return overrideSpawnPos; }
    public String altarDim() { return overrideSpawnDim; }
    public int getCurrentWave() { return currentWave; }

    /** Nombre de vagues de la horde en cours (0 si aucune). */
    public int getTotalWavesCount() { return activeHorde != null && activeHorde.configData != null ? activeHorde.configData.totalWaves : 0; }

    /** Vagues terminées (la vague en cours ne compte pas tant qu'elle n'est pas nettoyée). */
    public int wavesCleared() { return state == State.RUNNING ? Math.max(0, currentWave - 1) : Math.max(0, currentWave); }
    public long getStartedAtTick() { return startedAtTick; }

    /** 2.3 — Vague atteinte pour les records : Assaut en Kingdom, vague sinon. */
    private int recordWave() {
        return com.wavesurvivor.horde.kingdom.KingdomManager.isActive() ? com.wavesurvivor.horde.kingdom.KingdomManager.cycle() : currentWave;
    }
    /** Prolonge la pause en cours jusqu'à ce tick (palier du mode Sans fin : laisser le temps de choisir). */
    public void extendPause(long untilTick, long now) {
        if (state != State.WAITING_NEXT_WAVE && state != State.PAUSED) return;
        if (untilTick > nextActionTick) {
            nextActionTick = untilTick;
            currentDelaySeconds = (int) Math.max(1, (untilTick - now) / 20);
        }
    }

    /** Entre deux vagues (pause avant la suivante). */
    public boolean isBetweenWaves() { return state == State.WAITING_NEXT_WAVE; }

    public boolean isRunning() { return state == State.RUNNING || state == State.WAITING_NEXT_WAVE || state == State.PAUSED; }

    /** Vrai si la horde en cours bloque l'apparition naturelle des créatures (réglage « blockNaturalSpawns »). */
    public boolean blocksNaturalSpawns() {
        return isRunning() && activeHorde != null && activeHorde.configData != null && activeHorde.configData.blockNaturalSpawns;
    }
    public MinecraftServer getServer() { return server; }
}
