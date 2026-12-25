package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.skill.DelayedActionScheduler;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — LA CONQUÊTE, étape 1 (socle) : dimension dédiée vide, portail ouvert à l'autel, entrée « comme un nouveau personnage »
 * (inventaire mis de côté par {@link ConquestStash}, kit d'étendard), sortie avec l'inventaire d'origine rendu.
 *
 * Déroulé : l'autel (horde en mode « conquest ») ou {@code /ws conquest start} ouvre une Conquête. Tant que la partie n'a pas commencé
 * (salle d'attente), tout joueur qui traverse le portail rejoint l'équipe ; la partie démarre {@link #LOBBY_SECONDS} s après la première
 * entrée. Un joueur qui arrive ensuite attend en spectateur (il rejoindra à la forteresse suivante, étapes suivantes).
 * Étape 1 : une mort, une déconnexion ou {@code /ws conquest stop} = sortie (les vies et l'encaissement viendront ensuite).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestManager {

    public static final ResourceKey<Level> DIM = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(WaveSurvivorMod.MODID, "conquest"));
    /** Plateforme d'arrivée (salle d'attente), au bout du pont de la forteresse 1. Chaque Conquête part d'un endroit neuf de la dimension. */
    private static BlockPos arrival = new BlockPos(0, 100, 0);
    /** Hauteur des planches du pont (toutes les forteresses sont à la même hauteur). */
    private static final int BRIDGE_Y = 100;
    public static final int LOBBY_SECONDS = 30;

    public enum Phase { NONE, LOBBY, RUN }

    private static Phase phase = Phase.NONE;
    /** 2.2 — Difficulté de la partie (choisie à l'autel) : PV et dégâts des monstres, bénédictions, PR ; Cauchemar = pas de régénération naturelle. */
    public static com.wavesurvivor.horde.difficulty.Difficulty difficulty = com.wavesurvivor.horde.difficulty.Difficulty.NORMAL;
    private static String hordeName = "";
    private static ResourceKey<Level> portalDim;
    /** Blocs du portail posé à l'autel → état d'origine (remis à la fermeture). */
    private static final Map<BlockPos, BlockState> PORTAL = new LinkedHashMap<>();
    private static long runAt = -1, openedAt = -1;
    /** Équipe de la partie, et joueurs arrivés après le début (en attente de la forteresse suivante). */
    private static final Set<UUID> PLAYERS = new HashSet<>(), WAITING = new HashSet<>();
    /** Nos propres téléportations hors de la dimension (les autres sont bloquées). */
    private static boolean allowTravel;
    /** Forteresses posées : l'actuelle en dernier, la précédente juste avant (effacée quand toute l'équipe est passée sur la nouvelle). */
    private static final List<ConquestFortress> FORTS = new ArrayList<>();
    /** La forteresse suivante est en cours de pose ; l'équipe y sera envoyée à la fin. */
    private static boolean moving;
    /** Fin de partie en cours (game over annoncé, sortie dans quelques secondes). */
    private static boolean ending;
    /** Forteresses conquises pendant la partie. */
    private static int conquered;
    /** Premier joueur entré : il décide si la règle de vote est « host ». */
    private static UUID leader;
    /** Début de la partie (tick serveur), pour le classement. */
    private static long runStart;
    /** Partie reprise après un redémarrage (données de la sauvegarde) et joueurs de la sauvegarde déjà revenus. */
    private static CompoundTag resumeData;
    private static final Set<UUID> RESUMED = new HashSet<>();
    /** Joueurs qui ont validé (ou fermé) l'écran des étendards : la salle d'attente les attend avant de lancer la partie. */
    private static final Set<UUID> PICKED = new HashSet<>();
    /** Attente maximale du choix d'étendard après la fin du décompte (s). */
    private static final int PICK_GRACE_SECONDS = 90;

    /** Écran des étendards validé ou fermé par ce joueur. */
    public static void picked(UUID id) { PICKED.add(id); }

    /** Tout le monde a choisi son étendard (ou l'attente maximale est dépassée) ? */
    /** 2.2 — Départ forcé (60 s) lancé quand au moins la moitié de l'équipe a choisi son étendard ; −1 = pas lancé. */
    private static long forceAt = -1;

    private static int pickedCount() {
        int n = 0;
        for (UUID id : PLAYERS) if (PICKED.contains(id)) n++;
        return n;
    }

    /**
     * 2.2 — Salle d'attente prête : tout le monde a choisi son étendard (départ tout de suite, aucun compte à rebours) ; sinon, dès que la
     * moitié a choisi, 60 s puis départ forcé ; en dessous, on attend. Une reprise garde l'ancien délai (le temps que chacun revienne).
     */
    private static boolean lobbyReady(long now) {
        if (resumeData != null) return now >= runAt && allPicked(now);
        if (PLAYERS.isEmpty()) return false;
        int picked = pickedCount();
        if (picked >= PLAYERS.size()) return true;
        if (picked * 2 >= PLAYERS.size()) {
            if (forceAt < 0) forceAt = now + 60 * 20L;
            return now >= forceAt;
        }
        forceAt = -1;
        return false;
    }

    private static boolean allPicked(long now) {
        return now >= runAt + PICK_GRACE_SECONDS * 20L || PICKED.containsAll(PLAYERS);
    }
    /** Fermeture du serveur en cours : personne n'est payé, la sauvegarde est gardée. */
    private static boolean shuttingDown;
    /** 2.3 — Partie reprise après la 1re forteresse : pas d'île de départ, on arrive au camp des survivants. */
    private static boolean resumedOutpost;
    private static final java.util.Random RNG = new java.util.Random();

    private ConquestManager() {}

    public static boolean active() { return phase != Phase.NONE; }

    public static Phase phase() { return phase; }

    public static boolean inDim(ServerPlayer p) { return p.level().dimension() == DIM; }

    /** Membre de l'équipe (pas en attente de la forteresse suivante). */
    public static boolean member(UUID id) { return PLAYERS.contains(id); }

    /** Centre de la plateforme d'attente. */
    public static BlockPos arrivalPos() { return arrival; }

    public static int conquered() { return conquered; }

    public static UUID leader() { return leader; }

    /** Partie reprise après un redémarrage (le kit ne se change pas : chacun a retrouvé son inventaire de Conquête). */
    public static boolean resuming() { return resumeData != null; }

    /** Une forteresse est en cours de pose (l'équipe y sera envoyée). */
    public static boolean moving() { return moving; }

    // ─── Ouverture ───

    /** Autel lié à une horde « Conquête » : ouvre le portail devant l'autel. */
    public static boolean open(ServerPlayer opener, ServerLevel level, BlockPos altar, HordeConfigMultiData h) {
        if (!canOpen(opener)) return false;
        phase = Phase.LOBBY;
        openedAt = level.getServer().getTickCount();
        hordeName = h != null && h.hordeName != null ? h.hordeName : "";
        ConquestRules.horde = h;
        portalDim = level.dimension();
        prepare(level.getServer());
        buildPortal(level, altar.offset(0, 0, 4));
        level.playSound(null, altar, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 1.5f, 1.2f);
        EventFeedPacket.toAll(level.getServer(), WSLang.c("conquest.portal_open"), "minecraft:ender_eye", EventFeedPacket.KINGDOM, true);
        WaveSurvivorMod.LOGGER.info("[Conquête] Portail ouvert à {} ({}).", altar.toShortString(), level.dimension().location());
        return true;
    }

    /** 2.2 — Îlot enchaîné : la Conquête peut-elle démarrer (mêmes conditions que l'autel) ? Message au joueur sinon. */
    public static boolean canLaunch(ServerPlayer p) { return canOpen(p); }

    /** 2.2 — Îlot enchaîné : lance la Conquête sans portail ; les joueurs donnés (à 6 blocs du bloc) embarquent tout de suite. */
    public static boolean launch(ServerPlayer opener, ServerLevel level, HordeConfigMultiData h, List<ServerPlayer> players) {
        if (!canOpen(opener)) return false;
        phase = Phase.LOBBY;
        openedAt = level.getServer().getTickCount();
        hordeName = h != null && h.hordeName != null ? h.hordeName : "";
        ConquestRules.horde = h;
        portalDim = null;
        prepare(level.getServer());
        int n = 0;
        for (ServerPlayer p : players) if (enter(p)) n++;
        EventFeedPacket.toAll(level.getServer(), WSLang.c("conquest.launcher.departed", n), "minecraft:ender_eye", EventFeedPacket.KINGDOM, true);
        WaveSurvivorMod.LOGGER.info("[Conquête] Lancée par l'Îlot enchaîné ({} joueur(s)).", n);
        return n > 0;
    }

    /** /ws conquest start : Conquête sans portail, les joueurs donnés entrent directement. */
    public static int startFor(MinecraftServer server, List<ServerPlayer> players) {
        if (!active()) {
            if (!canOpen(players.isEmpty() ? null : players.get(0))) return 0;
            phase = Phase.LOBBY;
            openedAt = server.getTickCount();
            hordeName = "";
            ConquestRules.horde = null;
            portalDim = null;
            prepare(server);
        }
        int n = 0;
        for (ServerPlayer p : players) if (enter(p)) n++;
        return n;
    }

    /** Nouvel emplacement (loin des restes d'une partie interrompue), plateforme d'attente et pose de la forteresse 1. */
    private static void prepare(MinecraftServer server) {
        ServerLevel cd = server.getLevel(DIM);
        if (cd == null) return;
        FORTS.clear();
        moving = false;
        arrival = new BlockPos((RNG.nextInt(400) - 200) * 4096, BRIDGE_Y, 0);
        buildArrival(cd, null);
        ConquestMap.startChoice();   // 2.2 : la forteresse 1 est choisie (3 chemins) puis posée, voir firstFortress
    }

    /** 2.2 — Forteresse 1 choisie sur la carte de départ : posée au bout de la plateforme d'attente, sous l'écran de chargement. */
    public static boolean firstFortress(MinecraftServer server, String themeId) {
        ServerLevel cd = server.getLevel(DIM);
        if (cd == null || current() != null || moving) return false;
        ConquestFortress f = newFortress(1, null, themeId, ConquestMap.Type.COMBAT, null, null, null, null);
        FORTS.add(f);
        moving = true;
        startLoading(server);
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.build(cd, f.gen, f.origin, () -> {
            f.built = true;
            moving = false;
        });
        return true;
    }

    /** Plan d'une forteresse n, accrochée derrière {@code prev} (ou au bout de la plateforme d'attente pour la première). */
    private static ConquestFortress newFortress(int n, ConquestFortress prev, String themeId, ConquestMap.Type type,
                                                Long seedIn, List<com.wavesurvivor.horde.conquest.gen.FortressGen.Objective> objIn, String curseIn,
                                                Boolean mountainIn) {
        java.util.List<com.wavesurvivor.horde.conquest.gen.FortressTheme> themes = com.wavesurvivor.horde.conquest.gen.FortressTheme.all();
        com.wavesurvivor.horde.conquest.gen.FortressTheme th = themeId != null ? com.wavesurvivor.horde.conquest.gen.FortressTheme.byId(themeId) : null;
        if (th == null) th = themes.get(RNG.nextInt(themes.size()));
        int floors = type == ConquestMap.Type.BOSS ? 1 : com.wavesurvivor.horde.conquest.gen.FortressGen.floorsFor(n);
        long seed = seedIn != null ? seedIn : RNG.nextLong();
        List<com.wavesurvivor.horde.conquest.gen.FortressGen.Objective> objs = objIn != null && objIn.size() >= floors ? objIn : ConquestRules.objectives(floors, RNG);
        ConquestRooms.install();   // variants de salles (éditeur : Conquête › Salles)
        boolean mountain = mountainIn != null ? mountainIn : ConquestRules.cfg().mountain;   // 2.3 : interrupteur global (éditeur)
        com.wavesurvivor.horde.conquest.gen.FortressGen.avoidGarden = prev == null ? null : prev.gen.gardenStyle;   // 2.3.1 : jamais deux fois de suite le même jardin
        var gen = new com.wavesurvivor.horde.conquest.gen.FortressGen(n, th, seed, objs, floors, type == ConquestMap.Type.BOSS, mountain);
        com.wavesurvivor.horde.conquest.gen.FortressGen.avoidGarden = null;
        int ey = BRIDGE_Y - (gen.bridgeY - 1);   // les planches (y local G - 1) à la hauteur BRIDGE_Y
        BlockPos origin;
        if (prev == null) {
            // le bout du pont touche le bord nord de la plateforme d'attente
            origin = new BlockPos(arrival.getX() - gen.bridgeX, ey, arrival.getZ() - 6 - gen.bridgeZ);
        } else {
            // le pont arrive sur l'arrière de l'île précédente, dans l'axe de la forteresse précédente
            int px = prev.origin.getX() + com.wavesurvivor.horde.conquest.gen.FortressGen.MARGIN + prev.gen.gw * com.wavesurvivor.horde.conquest.gen.FortressGen.CELL / 2;
            origin = new BlockPos(px - gen.bridgeX, ey, prev.min().getZ() + 8 - gen.bridgeZ);   // 2.3 : derrière l'emprise réelle (montagne comprise)
        }
        ConquestFortress f = new ConquestFortress(n, gen, origin);
        f.type = type;
        f.seed = seed;
        f.objectives = objs;
        // Maudite (type de l'île ou Autel corrompu accepté) : un mutateur imposé pendant la forteresse
        if (curseIn != null) {
            if (!curseIn.isEmpty()) try { f.curse = com.wavesurvivor.horde.mutator.Mutator.valueOf(curseIn); } catch (IllegalArgumentException ignored) { }
        } else if (type == ConquestMap.Type.CURSED || (prev != null && ConquestBonus.takeCurse())) {
            com.wavesurvivor.horde.mutator.Mutator[] ms = {com.wavesurvivor.horde.mutator.Mutator.FRENZY, com.wavesurvivor.horde.mutator.Mutator.ARMORED,
                    com.wavesurvivor.horde.mutator.Mutator.VOLATILE, com.wavesurvivor.horde.mutator.Mutator.VENOMOUS,
                    com.wavesurvivor.horde.mutator.Mutator.BRUTES, com.wavesurvivor.horde.mutator.Mutator.ENRAGED};
            f.curse = ms[RNG.nextInt(ms.length)];
        }
        WaveSurvivorMod.LOGGER.info("[Conquête] Forteresse {} ({}{}) : thème {}, {} étage(s), grille {}×{}, à {}.", n, type, f.curse != null ? ", maudite " + f.curse : "",
                th.id, gen.floorsCount, gen.gw, gen.gh, origin.toShortString());
        return f;
    }

    public static ConquestFortress current() { return FORTS.isEmpty() ? null : FORTS.get(FORTS.size() - 1); }

    /**
     * Forteresse suivante : posée derrière l'actuelle, puis l'équipe est envoyée au bout de son pont (les joueurs en attente rejoignent
     * l'équipe). L'ancienne s'efface dès que toute l'équipe est sur la nouvelle. @return faux si une pose est déjà en cours.
     */
    public static boolean nextFortress(MinecraftServer server, String themeId) {
        return nextFortress(server, themeId, ConquestMap.Type.COMBAT, true);
    }

    /** /ws conquest next [thème] [type] (test) : forteresse suivante d'un type donné, la carte suit. */
    public static boolean nextFortress(MinecraftServer server, String themeId, ConquestMap.Type type, boolean test) {
        boolean ok = nextFortress(server, themeId, type);
        if (ok) ConquestMap.forceAdvance(current());   // commande de test : la carte suit
        return ok;
    }

    /** Forteresse suivante d'un type donné (choix de la carte). La pose attend la fin d'un effacement en cours. */
    public static boolean nextFortress(MinecraftServer server, String themeId, ConquestMap.Type type) {
        ServerLevel cd = server.getLevel(DIM);
        ConquestFortress cur = current();
        if (!active() || cd == null || cur == null || moving) return false;
        ConquestFortress f = newFortress(cur.n + 1, cur, themeId, type, null, null, null, null);
        FORTS.add(f);
        moving = true;
        startLoading(server);
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.build(cd, f.gen, f.origin, () -> {
            f.built = true;
            moving = false;
            ConquestCamp.buildOutpost(cd, f.arrivalPoint(), f.gen.theme.id);   // camp des survivants (établis, Iron's) avant l'assaut
            sendTeamTo(server, f);
            eraseOld(cd, f);   // l'équipe est passée (sous l'écran de chargement) : l'ancienne île s'efface maintenant, pas pendant le jeu
        });
        return true;
    }

    // ─── Écran de chargement entre deux îles (2.2) ───

    /** Durée minimale de l'écran (ticks) et attente maximale (sécurité). */
    private static final int LOAD_MIN = 100, LOAD_MAX = 1200;
    private static long loadStart = -1, loadMaxWork = 0;

    private static void startLoading(MinecraftServer server) {
        loadStart = server.getTickCount();
        loadMaxWork = 0;
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.boost = 3;
        sendLoading(server, true, 0f, LOAD_MIN / 20);
    }

    public static boolean loading() { return loadStart >= 0; }

    /** Chaque tick : barre = le plus lent entre le travail fait et les 5 s ; fin quand tout est posé, effacé, et les 5 s passées. */
    private static void loadingTick(MinecraftServer server, long now) {
        if (loadStart < 0) return;
        long left = com.wavesurvivor.horde.conquest.gen.FortressBuilder.remainingWork();
        loadMaxWork = Math.max(loadMaxWork, left);
        long el = now - loadStart;
        boolean workDone = !moving && !com.wavesurvivor.horde.conquest.gen.FortressBuilder.busy();
        if ((workDone && el >= LOAD_MIN) || el >= LOAD_MAX) {
            loadStart = -1;
            com.wavesurvivor.horde.conquest.gen.FortressBuilder.boost = 1;
            sendLoading(server, false, 1f, 0);
            return;
        }
        if (now % 4 != 0) return;
        float work = workDone ? 1f : loadMaxWork <= 0 ? 0f : 1f - (float) left / loadMaxWork;
        float time = Math.min(1f, el / (float) LOAD_MIN);
        sendLoading(server, true, Math.min(work * 0.98f + (workDone ? 0.02f : 0f), time), (int) Math.max(0, (LOAD_MIN - el + 19) / 20));
    }

    private static void sendLoading(MinecraftServer server, boolean show, float progress, int seconds) {
        ServerLevel cd = server.getLevel(DIM);
        if (cd == null) return;
        for (ServerPlayer p : cd.players())
            com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new com.wavesurvivor.network.ConquestLoadingPacket(show, progress, seconds));
    }

    /** Efface toutes les îles d'avant {@code keep} (et la plateforme d'attente) : appelé pendant l'écran de chargement. */
    private static void eraseOld(ServerLevel cd, ConquestFortress keep) {
        while (FORTS.size() > 1 && FORTS.get(0) != keep) {
            ConquestFortress old = FORTS.remove(0);
            // 2.3.1 : dans le couloir du pont, seulement ce que l'ancienne île n'avait pas posé (il en restait un morceau de terrain au bout du pont)
            net.minecraft.world.phys.AABB way = keep.bridgeCorridor();
            com.wavesurvivor.horde.conquest.gen.FortressBuilder.erase(cd, old.min(), old.max(), null,
                    p -> way.contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) ? keep.placed(p) || !old.placed(p) : keep.wants(p), null);
            WaveSurvivorMod.LOGGER.info("[Conquête] Forteresse {} effacée.", old.n);
        }
        eraseArrival(cd);
    }

    /** L'équipe (et les joueurs en attente, qui la rejoignent) au bout du pont de la forteresse {@code f}. */
    private static void sendTeamTo(MinecraftServer server, ConquestFortress f) {
        ServerLevel cd = server.getLevel(DIM);
        if (cd == null) return;
        for (UUID id : new ArrayList<>(WAITING)) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            WAITING.remove(id);
            if (p == null) continue;
            PLAYERS.add(id);
            ConquestLives.join(p);
            ConquestStandards.activate(p);
            p.setGameMode(GameType.SURVIVAL);
            p.sendSystemMessage(WSLang.c("conquest.joined_team"));
        }
        ConquestLives.newFortress(server);   // les tombés reviennent (sans vie en réserve)
        EventIsle.leave(cd);   // l'île d'événement éventuelle s'efface
        BlockPos e = f.arrivalPoint();
        for (UUID id : PLAYERS) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) continue;
            p.teleportTo(cd, e.getX() + 0.5, e.getY(), e.getZ() + 0.5, 180f, 0f);
            p.fallDistance = 0;
        }
        for (ServerPlayer p : cd.players()) p.sendSystemMessage(WSLang.c("conquest.fortress_reached", f.n, WSLang.t(f.gen.theme.nameKey), f.gen.floorsCount));
        ConquestRun.begin(server, f);
        ConquestStandards.onReached(server, f.n);
    }

    /** Boss du sommet vaincu (appelé par ConquestRun). */
    static void fortressConquered(MinecraftServer server, ConquestFortress f) {
        conquered++;
        ConquestBonus.onConquered(server, f);
        ConquestStandards.onConquered(server, f);
        EventFeedPacket.toAll(server, WSLang.c("conquest.conquered_feed", f.n), "minecraft:beacon", EventFeedPacket.KINGDOM, true);
        WaveSurvivorMod.LOGGER.info("[Conquête] Forteresse {} conquise ({} au total).", f.n, conquered);
    }

    /** Encaisser et sortir (Monolithe, accroupi) : toute l'équipe sort, 100 % du butin converti en PR. */
    /** 2.2 — Chronique : durée de la partie, difficulté, membres de l'équipe. */
    static long elapsedTicks(MinecraftServer server) { return Math.max(0, server.getTickCount() - runStart); }

    static String difficultyId() { return difficulty == null ? "normal" : difficulty.id; }

    static List<UUID> members() { return new ArrayList<>(PLAYERS); }

    public static void cashOut(MinecraftServer server, ServerPlayer who) {
        if (phase != Phase.RUN || ending) return;
        ending = true;
        int pct = ConquestRules.cfg().payCashOut;
        ServerLevel cd = server.getLevel(DIM);
        if (cd != null) for (ServerPlayer p : cd.players()) p.sendSystemMessage(WSLang.c("conquest.cashout_by", who.getGameProfile().getName(), conquered));
        record(server, true);
        Set<UUID> all = new HashSet<>(PLAYERS);
        all.addAll(WAITING);
        for (UUID id : all) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) leave(p, "conquest.cashed_out", pct);
        }
        stop(server);
    }

    /** Fin de partie (encaissement ou game over) : classement de l'équipe, statistiques. */
    private static void record(MinecraftServer server, boolean cashedOut) {
        ConquestFortress f = current();
        if (f == null) return;
        StringBuilder names = new StringBuilder();
        List<ServerPlayer> team = new ArrayList<>();
        for (UUID id : PLAYERS) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            team.add(p);
            names.append(names.length() > 0 ? ", " : "").append(p.getGameProfile().getName());
            if (cashedOut) com.wavesurvivor.horde.stats.PlayerStats.add(p, "conquest_cashouts", 1);
        }
        if (team.isEmpty()) return;
        long ticks = Math.max(1, server.getTickCount() - runStart);
        com.wavesurvivor.horde.stats.ModeRecords.end(team, hordeName, cashedOut, ticks, f.n, true);   // 2.3 : records de la fiche « Le mode »
        ConquestChronicle.freeze(server, cashedOut, f.n, conquered, ticks);   // 2.2 : chronique de fin de run
        ConquestNemesis.remember(server, PLAYERS);   // 2.2 : un Némésis pas abattu reviendra dans une prochaine partie
        int rank = ConquestRecords.get(server).submit(new ConquestRecords.Entry(names.toString(), f.n, conquered, ticks, cashedOut), ConquestRules.cfg().topSize);
        for (ServerPlayer p : team) {
            p.sendSystemMessage(WSLang.c("conquest.result", f.n, conquered, com.wavesurvivor.horde.endless.Endless.formatTime(ticks)));
            if (rank > 0) p.sendSystemMessage(WSLang.c(rank == 1 ? "conquest.record" : "conquest.rank", rank));
        }
    }

    /** Tous les joueurs de l'équipe sont tombés sans vie : game over, 50 % du butin converti en PR. */
    public static void checkGameOver(MinecraftServer server) {
        if (phase != Phase.RUN || ending || PLAYERS.isEmpty()) return;
        for (UUID id : PLAYERS) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && inDim(p) && !ConquestLives.down(id)) return;
        }
        ending = true;
        ServerLevel cd = server.getLevel(DIM);
        if (cd != null) for (ServerPlayer p : cd.players()) {
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(WSLang.c("conquest.gameover_title")));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(WSLang.c("conquest.gameover_sub", conquered)));
            p.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.MASTER, 0.6f, 0.8f);
        }
        DelayedActionScheduler.schedule(server, 100, () -> {
            if (!active()) return;
            record(server, false);
            int pct = ConquestRules.cfg().payGameOver;
            Set<UUID> all = new HashSet<>(PLAYERS);
            all.addAll(WAITING);
            for (UUID id : all) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null) leave(p, "conquest.game_over", pct);
            }
            stop(server);
        }, "conquest game over");
    }

    /** Toute l'équipe est passée sur la dernière forteresse : les précédentes (et la plateforme d'attente) s'effacent. */
    private static void eraseBehind(MinecraftServer server) {
        ServerLevel cd = server.getLevel(DIM);
        ConquestFortress cur = current();
        if (cd == null || cur == null || !cur.built || FORTS.size() < 2 || moving) return;
        boolean all = false;
        for (UUID id : PLAYERS) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive() || p.isSpectator() || !inDim(p)) continue;
            // sur la nouvelle forteresse = dans sa boîte, au-delà de la précédente
            ConquestFortress prev = FORTS.get(FORTS.size() - 2);
            boolean on = cur.box().contains(p.position()) && p.getZ() < prev.min().getZ();
            if (!on) return;
            all = true;
        }
        if (!all) return;
        while (FORTS.size() > 1) {
            ConquestFortress old = FORTS.remove(0);
            com.wavesurvivor.horde.conquest.gen.FortressBuilder.erase(cd, old.min(), old.max(), null, cur::wants, null);   // 2.3 : seuls les blocs de la nouvelle forteresse restent
            WaveSurvivorMod.LOGGER.info("[Conquête] Forteresse {} effacée.", old.n);
        }
        eraseArrival(cd);
    }

    private static void eraseArrival(ServerLevel cd) {
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.erase(cd, ConquestCamp.min(arrival), ConquestCamp.max(arrival), null, null);
    }

    /** 2.2 — Mods obligatoires de la Conquête : modid → nom affiché. */
    public static final java.util.Map<String, String> REQUIRED_MODS = new java.util.LinkedHashMap<>(java.util.Map.of());
    static {
        REQUIRED_MODS.put("irons_spellbooks", "Iron's Spells 'n Spellbooks");
        REQUIRED_MODS.put("dungeons_and_combat", "Dungeons & Combat");
        REQUIRED_MODS.put("cataclysm", "L_Ender's Cataclysm");
    }

    /** Mods obligatoires absents (noms affichés), vide si tout est là. */
    public static List<String> missingMods() {
        List<String> out = new ArrayList<>();
        for (var e : REQUIRED_MODS.entrySet()) if (!net.minecraftforge.fml.ModList.get().isLoaded(e.getKey())) out.add(e.getValue());
        return out;
    }

    private static boolean canOpen(ServerPlayer p) {
        List<String> miss = missingMods();
        if (!miss.isEmpty()) {
            if (p != null) p.sendSystemMessage(WSLang.c("conquest.err.mods", String.join(", ", miss)));
            return false;
        }
        String why = active() ? "conquest.err.active"
                : com.wavesurvivor.horde.HordeManager.get().isRunning() || com.wavesurvivor.horde.rift.RiftManager.isActive() ? "conquest.err.busy"
                : null;
        if (why != null && p != null) p.sendSystemMessage(WSLang.c(why));
        return why == null;
    }

    /** Cadre de 5 × 6 (obsidienne pleureuse) et surface de la Faille, comme le portail de sortie de la Faille. */
    private static void buildPortal(ServerLevel level, BlockPos base) {
        PORTAL.clear();
        BlockState frame = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState surface = com.wavesurvivor.registry.ModBlocks.RIFT_PORTAL.get().defaultBlockState();
        for (int dx = -2; dx <= 2; dx++) for (int dy = -1; dy <= 4; dy++) {
            BlockPos q = base.offset(dx, dy, 0);
            boolean edge = dx == -2 || dx == 2 || dy == -1 || dy == 4;
            PORTAL.put(q.immutable(), level.getBlockState(q));
            level.setBlock(q, edge ? (dy == -1 && Math.abs(dx) < 2 ? Blocks.OBSIDIAN.defaultBlockState() : frame) : surface, 3);
        }
    }

    private static void removePortal(MinecraftServer server) {
        ServerLevel l = portalDim == null ? null : server.getLevel(portalDim);
        if (l != null) for (var e : PORTAL.entrySet()) l.setBlock(e.getKey(), e.getValue(), 3);
        PORTAL.clear();
    }

    /** Ce bloc fait-il partie du portail de la Conquête ? (appelé par RiftPortalBlock) */
    public static boolean isPortal(Level level, BlockPos pos) {
        return active() && portalDim != null && level.dimension() == portalDim && PORTAL.containsKey(pos);
    }

    // ─── Entrée ───

    /** Au tick suivant (sinon le mouvement du client écrase la téléportation). */
    public static void enterLater(ServerPlayer p) {
        UUID id = p.getUUID();
        MinecraftServer server = p.getServer();
        DelayedActionScheduler.schedule(server, 1, () -> {
            ServerPlayer q = server.getPlayerList().getPlayer(id);
            if (q != null && q.isAlive() && !inDim(q)) enter(q);
        }, "conquest enter");
    }

    public static boolean enter(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ServerLevel cd = server == null ? null : server.getLevel(DIM);
        if (!active() || cd == null || inDim(p) || PLAYERS.contains(p.getUUID()) || WAITING.contains(p.getUUID())) return false;
        if (!ConquestStash.stash(p)) {
            p.sendSystemMessage(WSLang.c("conquest.err.stash"));
            return false;
        }
        CompoundTag saved = resumeData != null && resumeData.getCompound("players").contains(p.getUUID().toString())
                ? resumeData.getCompound("players").getCompound(p.getUUID().toString()) : null;
        if (saved != null) PICKED.add(p.getUUID());   // reprise : étendard déjà fixé, pas d'écran à attendre
        else PICKED.remove(p.getUUID());
        if (saved != null) restorePlayer(p, saved);   // reprise : son inventaire de Conquête, ses bénédictions, son étendard
        else ConquestProfile.chosen(p).giveKit(p);   // kit du dernier étendard choisi (changeable dans la salle d'attente)
        long now = server.getTickCount();
        boolean late = phase == Phase.RUN;
        if (late && saved == null) WAITING.add(p.getUUID());
        else {
            PLAYERS.add(p.getUUID());
            if (leader == null) leader = p.getUUID();
            if (saved != null) {
                ConquestLives.setLives(p.getUUID(), saved.getInt("lives"));
                RESUMED.add(p.getUUID());
            } else ConquestLives.join(p);
            if (runAt < 0) runAt = now + LOBBY_SECONDS * 20L;
        }
        // Salle d'attente : la plateforme ; arrivé en cours de partie : au bout du pont de la forteresse actuelle (spectateur)
        ConquestFortress cur = current();
        BlockPos at = late && saved != null && ConquestRun.entrancePoint() != null ? ConquestRun.entrancePoint()
                : late && cur != null && (FORTS.size() > 1 || resumedOutpost) ? cur.arrivalPoint() : arrival.above();
        p.teleportTo(cd, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
        p.fallDistance = 0;
        com.wavesurvivor.compat.PmmoCompat.onEnter(p);   // 2.2 : PMMO ignore ses prérequis pendant la Conquête (si installé)
        if (late && saved != null) {   // revenu pendant une partie reprise : il retrouve l'équipe tout de suite
            ConquestStandards.activate(p);
            p.sendSystemMessage(WSLang.c("conquest.session.rejoined"));
        } else if (late) {
            p.setGameMode(GameType.SPECTATOR);
            p.sendSystemMessage(WSLang.c("conquest.waiting"));
        } else {
            p.sendSystemMessage(WSLang.c("conquest.entered", LOBBY_SECONDS));
        }
        cd.playSound(null, p.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.5f, 1.2f);
        UUID pid = p.getUUID();
        if (saved == null) DelayedActionScheduler.schedule(server, 10, () -> {   // écran des étendards, une fois arrivé
            ServerPlayer q = server.getPlayerList().getPlayer(pid);
            if (q != null && inDim(q)) ConquestStandards.openScreen(q);
        }, "conquest banners");
        WaveSurvivorMod.LOGGER.info("[Conquête] {} entre ({}).", p.getGameProfile().getName(), late ? "en attente" : "équipe");
        return true;
    }

    /** Plateforme de la salle d'attente, au bout du pont de la forteresse 1. */
    private static void buildArrival(ServerLevel cd, String theme) {
        ConquestCamp.buildArrival(cd, arrival, theme);   // 2.2 : petit campement avec les établis de toutes les classes
    }

    // ─── Sortie ───

    /** Rend l'inventaire d'origine et ramène le joueur à son point de départ (butin payé au taux du game over si la partie a commencé). */
    public static void leave(ServerPlayer p, String reasonKey) {
        leave(p, reasonKey, phase == Phase.RUN ? ConquestRules.cfg().payGameOver : -1);
    }

    /** @param pct part du butin convertie en PR (−1 = rien, salle d'attente). */
    public static void leave(ServerPlayer p, String reasonKey, int pct) {
        PLAYERS.remove(p.getUUID());
        WAITING.remove(p.getUUID());
        ConquestLives.forget(p.getUUID());
        ConquestRun.dropBar(p);
        if (!ConquestStash.flagged(p)) return;
        // Jamais sur un joueur mort : l'inventaire rendu serait perdu à la réapparition (rendu à ce moment-là, voir onRespawn)
        if (!p.isAlive()) return;
        sacrifice(p, pct);
        CompoundTag ret = ConquestStash.restore(p);
        allowTravel = true;
        try {
            ConquestStash.sendBack(p, ret);
        } finally {
            allowTravel = false;
        }
        com.wavesurvivor.compat.PmmoCompat.sync(p);   // 2.2 : sortie → exemption PMMO retirée
        if (reasonKey != null) p.sendSystemMessage(WSLang.c(reasonKey));
        giveEndItems(p, pct);
    }

    /** Bonus de fin en objets (Reliquaires, Éclats, Clés), donnés une fois l'inventaire d'origine rendu. */
    private static void giveEndItems(ServerPlayer p, int pct) {
        if (pct < 0) return;
        for (var st : ConquestNemesis.endItems()) {   // 2.2 : trophée de chaque Némésis abattu (souvenir, jamais converti en PR)
            p.sendSystemMessage(WSLang.c("conquest.end_item", st.getCount(), st.getHoverName().getString()));
            if (!p.getInventory().add(st)) p.drop(st, false);
        }
        for (var st : ConquestBonus.endItems(pct)) {
            p.sendSystemMessage(WSLang.c("conquest.end_item", st.getCount(), st.getHoverName().getString()));
            if (!p.getInventory().add(st)) p.drop(st, false);
        }
    }

    /** Le butin devient des PR (avant que l'inventaire d'origine soit rendu) ; les bénédictions de la partie s'effacent. */
    private static void sacrifice(ServerPlayer p, int pct) {
        if (pct >= 0) {
            p.sendSystemMessage(WSLang.c("conquest.recap", conquered, ConquestBonus.trophyLine()));
            try {
                ConquestChronicle.deliver(p, ConquestLoot.payout(p, pct));   // 2.2 : sa chronique, avec ses PR
            } catch (Exception e) {
                WaveSurvivorMod.LOGGER.error("[Conquête] Conversion du butin de {} en PR impossible : {}", p.getGameProfile().getName(), e.toString());
            }
        }
        com.wavesurvivor.horde.benediction.RogueUpgradeManager.clearAll(p);
        ConquestCampChest.clear(p);   // le coffre du camp a été converti avec le reste
        ConquestBonus.strip(p);
        ConquestStandards.deactivate(p);
    }

    /** Fin de la Conquête : tout le monde ressort, le portail se referme. */
    public static void stop(MinecraftServer server) {
        if (!active()) return;
        Set<UUID> all = new HashSet<>(PLAYERS);
        all.addAll(WAITING);
        int pct = shuttingDown ? -1 : phase == Phase.RUN ? ConquestRules.cfg().payCashOut : -1;   // arrêt par un opérateur : rien n'est perdu ; fermeture : rien n'est payé (reprise)
        for (UUID id : all) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) leave(p, "conquest.ended", pct);
        }
        // Joueurs présents dans la dimension sans faire partie de l'équipe (téléportés à la main…) : renvoyés aussi
        ServerLevel cd = server.getLevel(DIM);
        if (cd != null) for (ServerPlayer p : new ArrayList<>(cd.players())) leave(p, "conquest.ended", pct);
        removePortal(server);
        // Toutes les forteresses et la plateforme s'effacent (en tâche de fond)
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.clear();
        if (cd != null) {
            for (ConquestFortress f : FORTS) com.wavesurvivor.horde.conquest.gen.FortressBuilder.erase(cd, f.min(), f.max(), null, null);
            eraseArrival(cd);
            EventIsle.eraseAll(cd);
        }
        FORTS.clear();
        moving = false;
        PLAYERS.clear();
        WAITING.clear();
        if (!shuttingDown && (phase == Phase.RUN || resumeData != null)) {   // une salle d'attente ne touche pas à une partie sauvegardée
            ConquestSession ses = ConquestSession.get(server);
            // Joueurs d'une partie reprise qui ne sont jamais revenus : leur butin sauvegardé est payé à leur prochaine connexion
            if (resumeData != null) {
                CompoundTag d = resumeData.copy();
                CompoundTag ps = d.getCompound("players");
                for (UUID id : RESUMED) ps.remove(id.toString());
                d.put("players", ps);
                ConquestSession.payAll(server, ses, d, ConquestRules.cfg().payGameOver);
            }
            ses.clear();
        }
        resumeData = null;
        resumedOutpost = false;
        ConquestHall.reset();
        RESUMED.clear();
        ConquestRun.reset(server);
        ConquestLives.reset();
        ConquestMap.reset();
        ConquestBonus.reset();
        ConquestNemesis.reset();
        ConquestPrisoner.reset();
        ConquestPacts.reset();
        ConquestChronicle.reset();
        ConquestNook.reset();
        ConquestVault.reset();
        ConquestStandards.reset();
        leader = null;
        ConquestRules.horde = null;
        ending = false;
        conquered = 0;
        com.wavesurvivor.item.RiftRelics.resetRun();   // Trophée du Titan : marques de la partie
        if (phase == Phase.RUN) com.wavesurvivor.horde.difficulty.HordeDifficulty.clear();
        difficulty = com.wavesurvivor.horde.difficulty.Difficulty.NORMAL;
        phase = Phase.NONE;
        runAt = -1;
        openedAt = -1;
        PICKED.clear();
        forceAt = -1;
        hordeName = "";
        portalDim = null;
        WaveSurvivorMod.LOGGER.info("[Conquête] Terminée.");
    }

    // ─── Tick ───

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.tick();   // pose / effacement étalés (aussi après la fin de partie)
        if (!active()) {
            if (loadStart >= 0) { loadStart = -1; com.wavesurvivor.horde.conquest.gen.FortressBuilder.boost = 1; }
            return;
        }
        MinecraftServer server = e.getServer();
        long now = server.getTickCount();
        loadingTick(server, now);
        if (now % 40 == 0) eraseBehind(server);
        if (now % 40 == 20) ConquestHall.tick(server);   // 2.3 : cercle des étendards
        if (now % 600 == 0 && phase == Phase.RUN && !ending) captureSession(server);   // point de reprise toutes les 30 s
        if (now % 20 != 0) return;
        ServerLevel cd = server.getLevel(DIM);
        if (phase == Phase.LOBBY && runAt > 0) {
            long left = Math.max(0, (runAt - now) / 20);
            boolean ready = lobbyReady(now);
            net.minecraft.network.chat.Component bar;
            if (resumeData != null && !ready) bar = left > 0 ? WSLang.c("conquest.lobby_bar", left, PLAYERS.size())
                    : WSLang.c("conquest.lobby_wait", Math.max(0, (runAt + PICK_GRACE_SECONDS * 20L - now) / 20));
            else if (!ready) bar = forceAt > 0 ? WSLang.c("conquest.lobby_force", Math.max(0, (forceAt - now) / 20), pickedCount(), PLAYERS.size())
                    : WSLang.c("conquest.lobby_pick", pickedCount(), PLAYERS.size());
            else if (current() == null) bar = WSLang.c("conquest.lobby_choose");
            else bar = WSLang.c("conquest.lobby_building");
            if (cd != null) for (ServerPlayer p : cd.players()) p.displayClientMessage(bar, true);
            // 2.2 : tout le monde est prêt → vote de la première forteresse (3 chemins), rappel toutes les 10 s à qui n'a pas voté
            if (ready && current() == null && !moving) {
                if (!ConquestMap.voting()) ConquestMap.openStartVote(server);
                else if (now % 200 == 0) ConquestMap.remindStart(server);
            }
            // La partie attend que chacun ait choisi son étendard : sinon le premier lancement partait avec le kit du Guerrier
            if (ready && current() != null && current().built && !moving) {   // la forteresse 1 doit être choisie et posée
                phase = Phase.RUN;
                if (resumeData != null && resumeData.contains("difficulty")) {
                    var rd = com.wavesurvivor.horde.difficulty.Difficulty.byId(resumeData.getString("difficulty"));
                    if (rd != null) difficulty = rd;
                }
                com.wavesurvivor.horde.difficulty.HordeDifficulty.setPending(difficulty);
                com.wavesurvivor.horde.difficulty.HordeDifficulty.begin(server);   // annonce + multiplicateurs des monstres
                runStart = now - (resumeData != null ? resumeData.getLong("elapsed") : 0);
                if (resumeData == null) {
                    ConquestChronicle.start();   // 2.2 : nouveau journal (une reprise garde le sien)
                    ConquestNemesis.recall(server, PLAYERS);   // 2.2 : un Némésis laissé en vie par l'un des joueurs revient
                }
                for (UUID id : PLAYERS) {
                    ServerPlayer q = server.getPlayerList().getPlayer(id);
                    if (q != null) ConquestStandards.activate(q);
                }
                if (current() != null) ConquestRun.begin(server, current());
                if (resumeData != null && resumeData.getBoolean("conqueredHere")) ConquestRun.resumeConquered(server);
                if (resumeData != null) captureSession(server);   // nouveau point de reprise tout de suite
                if (cd != null) for (ServerPlayer p : cd.players()) {
                    p.sendSystemMessage(WSLang.c("conquest.run_started"));
                    p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 1f, 1f);
                }
            }
        }
        // Plus personne dans l'équipe ni en attente : la Conquête se referme
        if (runAt > 0 && PLAYERS.isEmpty() && WAITING.isEmpty()) stop(server);
        // Portail ouvert mais personne n'est entré en 5 minutes : il se referme
        else if (runAt < 0 && openedAt > 0 && now - openedAt > 6000) stop(server);
    }

    // ─── Règles de la dimension ───

    /** Étape 1 : une mort dans la dimension = sortie. Rien ne tombe au sol (kit et butin disparaissent). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrops(LivingDropsEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && (inDim(p) || ConquestStash.flagged(p))) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onXpDrop(LivingExperienceDropEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && (inDim(p) || ConquestStash.flagged(p))) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || !inDim(p)) return;
        PLAYERS.remove(p.getUUID());
        WAITING.remove(p.getUUID());
    }

    /** Réapparition après une mort dans la Conquête : inventaire d'origine rendu, retour au point de départ. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.isEndConquered() || !(e.getEntity() instanceof ServerPlayer p) || !ConquestStash.flagged(p)) return;
        leave(p, "conquest.died");
    }

    /** Étape 1 : une déconnexion = sortie (inventaire rendu avant la sauvegarde du joueur). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ConquestStash.flagged(p)) return;
        boolean run = phase == Phase.RUN && (PLAYERS.contains(p.getUUID()) || WAITING.contains(p.getUUID()));
        PLAYERS.remove(p.getUUID());
        WAITING.remove(p.getUUID());
        ConquestLives.forget(p.getUUID());
        ConquestRun.dropBar(p);
        if (p.isAlive()) {
            sacrifice(p, run ? ConquestRules.cfg().payGameOver : -1);
            ConquestStash.restore(p);
        }
        if (run) checkGameOver(p.getServer());   // mort (écran de mort) : rendu à la réapparition, après la reconnexion   // la position est corrigée à la prochaine connexion (dimension de la Conquête → point de retour)
    }

    /** Connexion : sauvegarde non rendue (crash, redémarrage) → rendue ; joueur resté dans la dimension → renvoyé chez lui. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        boolean member = PLAYERS.contains(p.getUUID()) || WAITING.contains(p.getUUID());
        if (!p.isAlive()) return;   // connecté sur l'écran de mort : tout se règle à la réapparition
        MinecraftServer server = p.getServer();
        ConquestSession ses = server == null ? null : ConquestSession.get(server);
        boolean inSave = ses != null && ses.present() && ses.player(p.getUUID()) != null;
        if (ConquestStash.flagged(p) && !member && inSave) {
            // Plantage : son inventaire de Conquête (le plus récent) va dans la sauvegarde avant que l'original lui soit rendu
            CompoundTag t = savePlayer(p, ses.player(p.getUUID()));
            ses.putPlayer(p.getUUID(), t);
            if (resumeData != null) resumeData.getCompound("players").put(p.getUUID().toString(), t);
            leave(p, "conquest.session.saved_login", -1);
        }
        if (active() && resumeData != null && !member && !RESUMED.contains(p.getUUID())
                && resumeData.getCompound("players").contains(p.getUUID().toString())) {
            UUID id = p.getUUID();   // joueur de la partie reprise : il retrouve l'équipe (au tick suivant la connexion)
            DelayedActionScheduler.schedule(server, 20, () -> {
                ServerPlayer q = server.getPlayerList().getPlayer(id);
                if (q != null && q.isAlive() && active() && !inDim(q)) enter(q);
            }, "conquest rejoin");
            return;
        }
        if (ConquestStash.flagged(p) && !member) {
            leave(p, "conquest.restored_login");
        } else if (inDim(p) && !member) {
            CompoundTag ret = ConquestStash.lastReturn(p);
            allowTravel = true;
            try {
                ConquestStash.sendBack(p, ret);
            } finally {
                allowTravel = false;
            }
        }
        ConquestStash.cleanRestored(p);
    }

    /** Pas de coffre de l'Ender dans la Conquête (rien n'entre, rien ne sort). */
    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && inDim(p) && e.getLevel().getBlockState(e.getPos()).is(Blocks.ENDER_CHEST)) {
            e.setCanceled(true);
            p.displayClientMessage(WSLang.c("conquest.no_ender_chest"), true);
        }
    }

    /** On ne quitte la Conquête que par ses propres sorties (autre portail, commande d'un autre mod… bloqués). */
    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent e) {
        if (allowTravel || !(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || e.getDimension() == DIM) return;
        if (!ConquestStash.flagged(p)) return;   // un opérateur sans inventaire mis de côté peut circuler
        e.setCanceled(true);
        p.displayClientMessage(WSLang.c("conquest.no_exit"), true);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent e) {
        // Partie en cours : point de reprise, puis chacun récupère son inventaire d'origine (sans PR) avant l'arrêt
        if (phase == Phase.RUN && !ending) captureSession(e.getServer());
        shuttingDown = phase == Phase.RUN && !ending || resumeData != null;
        try {
            stop(e.getServer());
        } finally {
            shuttingDown = false;
        }
    }

    // ─── Reprise après redémarrage (étape 7) ───

    /** Ce que le joueur emporte dans la Conquête : inventaire, Curios, reliques sans Curios, vies, bénédictions, étendard, relève. */
    private static CompoundTag savePlayer(ServerPlayer p, CompoundTag old) {
        CompoundTag t = old != null ? old.copy() : new CompoundTag();
        t.put("inv", p.getInventory().save(new net.minecraft.nbt.ListTag()));
        net.minecraft.nbt.ListTag cur = ConquestStash.curiosSnapshot(p);
        if (cur != null) t.put("curios", cur);
        if (p.getPersistentData().contains("ws_relic_equip")) t.put("relics", p.getPersistentData().get("ws_relic_equip").copy());
        CompoundTag bl = new CompoundTag();
        for (var en : com.wavesurvivor.horde.benediction.RogueUpgradeManager.levels(p).entrySet()) bl.putInt(en.getKey(), en.getValue());
        t.put("bless", bl);
        t.put("camp", ConquestCampChest.raw(p));   // 2.3 : coffre du camp (avant : perdu à la fermeture du monde)
        if (active() && PLAYERS.contains(p.getUUID())) {
            t.putInt("lives", ConquestLives.lives(p.getUUID()));
            ConquestBanner b = ConquestStandards.bannerOf(p);
            t.putString("banner", (b != null ? b : ConquestProfile.chosen(p)).id);
            int[] st = ConquestStandards.state(p.getUUID());
            t.putInt("relief", st[0]);
            t.putBoolean("survivor", st[1] == 1);
            t.putInt("campaign", st[2]);
        }
        return t;
    }

    /** Reprise : le joueur retrouve ce qu'il avait (il vient d'être vidé par la mise de côté). */
    private static void restorePlayer(ServerPlayer p, CompoundTag t) {
        p.getInventory().load(t.getList("inv", net.minecraft.nbt.Tag.TAG_COMPOUND));
        if (t.contains("curios")) ConquestStash.curiosRestore(p, t.getList("curios", net.minecraft.nbt.Tag.TAG_COMPOUND));
        if (t.contains("relics")) p.getPersistentData().put("ws_relic_equip", t.get("relics").copy());
        CompoundTag bl = t.getCompound("bless");
        for (String id : bl.getAllKeys()) com.wavesurvivor.horde.benediction.RogueUpgradeManager.setLevel(p, id, bl.getInt(id));
        com.wavesurvivor.horde.benediction.RogueUpgradeManager.reapplyAll(p);
        if (t.contains("camp")) ConquestCampChest.setRaw(p, t.getList("camp", net.minecraft.nbt.Tag.TAG_COMPOUND));
        if (t.contains("banner")) ConquestProfile.choose(p, ConquestBanner.byId(t.getString("banner")));
        ConquestStandards.resumeState(p.getUUID(), t.getInt("relief"), t.getBoolean("survivor"), t.getInt("campaign"));
        p.getInventory().setChanged();
        p.inventoryMenu.broadcastChanges();
    }

    /** Point de reprise : forteresse en cours, carte, bonus, et l'état de chaque joueur de l'équipe. */
    static void captureSession(MinecraftServer server) {
        ConquestFortress f = current();
        if (f == null || phase != Phase.RUN) return;
        ConquestSession ses = ConquestSession.get(server);
        CompoundTag old = ses.present() ? ses.copy() : new CompoundTag();
        CompoundTag d = new CompoundTag();
        d.putString("horde", hordeName == null || hordeName.isEmpty() ? "-" : hordeName);
        d.putString("difficulty", difficulty.id);
        d.putInt("n", f.n);
        d.putString("type", f.type.name());
        d.putString("theme", f.gen.theme.id);
        d.putLong("seed", f.seed);
        d.putString("garden", f.gen.gardenStyle);   // 2.3.1 : style du jardin posé
        d.putBoolean("mountain", f.gen.model != null);   // 2.3 : rendu de la forteresse posée
        StringBuilder ob = new StringBuilder();
        if (f.objectives != null) for (var o : f.objectives) ob.append(ob.length() > 0 ? "," : "").append(o.name());
        d.putString("objectives", ob.toString());
        d.putString("curse", f.curse == null ? "" : f.curse.name());
        d.putInt("conquered", conquered);
        d.putBoolean("conqueredHere", !moving && ConquestRun.fortress() == f && ConquestRun.summitCleared());
        d.putLong("elapsed", Math.max(0, server.getTickCount() - runStart));
        if (leader != null) d.putString("leader", leader.toString());
        d.put("map", ConquestMap.save());
        d.put("bonus", ConquestBonus.save());
        d.put("nemesis", ConquestNemesis.save());
        d.put("prisoner", ConquestPrisoner.save());
        d.put("pacts", ConquestPacts.save());
        d.put("chronicle", ConquestChronicle.save());
        d.put("nook", ConquestNook.save());
        CompoundTag oldPs = old.getCompound("players"), ps = new CompoundTag();
        for (String k : oldPs.getAllKeys()) ps.put(k, oldPs.getCompound(k));   // joueurs déconnectés d'une partie reprise : gardés
        for (UUID id : PLAYERS) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) ps.put(id.toString(), savePlayer(p, oldPs.getCompound(id.toString())));
        }
        d.put("players", ps);
        ses.set(d);
    }

    /** /wavesurvivor conquestresume : la forteresse en cours est reconstruite (même plan) et les joueurs de la sauvegarde y retournent. */
    public static boolean resume(MinecraftServer server, ServerPlayer starter) {
        ConquestSession ses = ConquestSession.get(server);
        if (!ses.present()) {
            if (starter != null) starter.sendSystemMessage(WSLang.c("conquest.session.none"));
            return false;
        }
        if (!canOpen(starter)) return false;
        ServerLevel cd = server.getLevel(DIM);
        if (cd == null) return false;
        CompoundTag d = ses.copy();
        HordeConfigMultiData h = WaveSurvivorMod.getConfig().findHorde(d.getString("horde"));
        phase = Phase.LOBBY;
        openedAt = server.getTickCount();
        hordeName = d.getString("horde").equals("-") ? "" : d.getString("horde");
        ConquestRules.horde = h;
        portalDim = null;
        resumeData = d;
        RESUMED.clear();
        conquered = d.getInt("conquered");
        try { leader = d.contains("leader") ? UUID.fromString(d.getString("leader")) : null; } catch (IllegalArgumentException ex) { leader = null; }
        ConquestBonus.load(d.getCompound("bonus"));
        ConquestNemesis.load(d.getCompound("nemesis"));
        ConquestPrisoner.load(d.getCompound("prisoner"));
        ConquestPacts.load(d.getCompound("pacts"));
        ConquestChronicle.load(d.getCompound("chronicle"));
        ConquestNook.load(d.getCompound("nook"));
        // La forteresse en cours, même plan, au bout d'une plateforme neuve
        FORTS.clear();
        moving = false;
        arrival = new BlockPos((RNG.nextInt(400) - 200) * 4096, BRIDGE_Y, 0);
        ConquestMap.Type type;
        try { type = ConquestMap.Type.valueOf(d.getString("type")); } catch (IllegalArgumentException ex) { type = ConquestMap.Type.COMBAT; }
        List<com.wavesurvivor.horde.conquest.gen.FortressGen.Objective> objs = new ArrayList<>();
        for (String o : d.getString("objectives").split(","))
            try { objs.add(com.wavesurvivor.horde.conquest.gen.FortressGen.Objective.valueOf(o)); } catch (IllegalArgumentException ignored) { }
        // 2.3 : une partie sauvegardée avant la montagne garde l'ancien rendu jusqu'à la forteresse suivante
        com.wavesurvivor.horde.conquest.gen.FortressGen.forceGarden = d.contains("garden") ? d.getString("garden") : "formal";
        ConquestFortress f = newFortress(Math.max(1, d.getInt("n")), null, d.getString("theme"), type, d.getLong("seed"), objs, d.getString("curse"),
                d.contains("mountain") && d.getBoolean("mountain"));
        com.wavesurvivor.horde.conquest.gen.FortressGen.forceGarden = null;
        FORTS.add(f);
        // 2.3 : l'île de départ seulement à la 1re forteresse ; plus loin, le camp des survivants au bout du pont (comme en partie)
        resumedOutpost = f.n > 1;
        if (resumedOutpost) ConquestCamp.buildOutpost(cd, f.arrivalPoint(), f.gen.theme.id);
        else buildArrival(cd, f.gen.theme.id);
        if (!ConquestMap.load(d.getCompound("map"))) ConquestMap.start(f.gen.theme.id);
        com.wavesurvivor.horde.conquest.gen.FortressBuilder.build(cd, f.gen, f.origin, () -> f.built = true);
        runAt = server.getTickCount() + 200;   // 10 s pour que tout le monde arrive
        int n = 0;
        for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers()))
            if (ses.player(p.getUUID()) != null && enter(p)) n++;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) p.sendSystemMessage(WSLang.c("conquest.session.resumed", f.n, n));
        WaveSurvivorMod.LOGGER.info("[Conquête] Reprise : forteresse {} ({}), {} joueur(s).", f.n, type, n);
        return true;
    }

    // ─── Commande ───

    public static List<Component> status(MinecraftServer server) {
        List<Component> out = new ArrayList<>();
        out.add(WSLang.c("conquest.status", phase.name(), PLAYERS.size(), WAITING.size(), hordeName.isEmpty() ? "-" : hordeName));
        List<String> pend = ConquestStash.pending(server);
        if (!pend.isEmpty()) out.add(WSLang.c("conquest.status_pending", String.join(", ", pend)));
        return out;
    }
}
