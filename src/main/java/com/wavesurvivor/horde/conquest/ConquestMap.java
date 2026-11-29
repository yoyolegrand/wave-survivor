package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.conquest.gen.FortressTheme;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ConquestPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — Carte de la Conquête (§5, §5 bis) : une suite infinie de rangées d'îles reliées par des ponts. Chaque rangée propose 2 ou 3 îles
 * (types de forteresses ou étapes sans combat), une rangée de Boss toutes les X. Les types des 2 rangées suivantes sont visibles, les autres
 * restent « inconnues » (sauf oracle). Au Monolithe, l'équipe vote pour la suite (ou pour encaisser) ; une étape sans combat se joue
 * sur place, puis la carte revient (la forteresse suivante garde son numéro).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestMap {

    private ConquestMap() {}

    /** Types d'îles : forteresses (§4) puis étapes sans combat (§5 bis). */
    public enum Type {
        COMBAT, SANCTUARY, TREASURE, MERCHANT, CURSED, BOSS, CAMP, PACT, EVENT;

        public boolean fortress() { return ordinal() <= BOSS.ordinal(); }

        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    static final class Node {
        final int id, row;
        final float lane;
        Type type;
        String theme;
        /** Numéro de la forteresse bâtie sur cette île (0 tant qu'elle ne l'est pas). */
        int builtN;
        final List<Integer> next = new ArrayList<>();

        Node(int id, int row, float lane, Type type, String theme) {
            this.id = id;
            this.row = row;
            this.lane = lane;
            this.type = type;
            this.theme = theme;
        }
    }

    private static final Random RNG = new Random();
    private static final List<List<Node>> ROWS = new ArrayList<>();
    private static final Map<Integer, Node> BY_ID = new HashMap<>();
    private static final Set<Integer> VISITED = new HashSet<>();
    private static Node cur;
    private static int nextId;

    // ─── Vote ───

    private static final class Vote {
        final boolean event;
        final String eventId;
        final List<Integer> options;
        final Map<UUID, Integer> votes = new LinkedHashMap<>();
        /** Fin du vote ; repoussée tant que personne n'a voté (aucun tirage au hasard si l'écran a été fermé trop vite). */
        long deadline;

        Vote(boolean event, String eventId, List<Integer> options, long deadline) {
            this.event = event;
            this.eventId = eventId;
            this.options = options;
            this.deadline = deadline;
        }
    }

    private static Vote vote;
    /** Un combat d'événement est en cours : la carte revient quand il est fini. */
    private static boolean mapAfterFight;

    // ─── Début / fin ───

    public static void reset() {
        base = 0;
        ROWS.clear();
        BY_ID.clear();
        VISITED.clear();
        cur = null;
        nextId = 0;
        vote = null;
        mapAfterFight = false;
    }

    /** 2.2 — Décalage des rangées : 1 quand la carte part du camp (rangée 0) et propose 3 premières forteresses (rangée 1). */
    private static int base;

    /**
     * 2.2 — Début de partie avec choix : rangée 0 = le camp de départ (déjà « visité »), rangée 1 = 3 forteresses Combat de thèmes
     * différents, chacune avec sa propre suite. L'équipe vote dans la salle d'attente ; la forteresse 1 est posée après le vote.
     */
    public static void startChoice() {
        reset();
        base = 1;
        Node camp = new Node(nextId++, 0, 0.5f, Type.CAMP, "");
        List<Node> r0 = new ArrayList<>();
        r0.add(camp);
        ROWS.add(r0);
        BY_ID.put(camp.id, camp);
        cur = camp;
        VISITED.add(camp.id);
        List<FortressTheme> themes = new ArrayList<>(FortressTheme.all());
        java.util.Collections.shuffle(themes, RNG);
        List<Node> r1 = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String th = themes.isEmpty() ? "stone" : themes.get(i % themes.size()).id;
            Node x = new Node(nextId++, 1, (i + 0.5f) / 3, Type.COMBAT, th);
            r1.add(x);
            BY_ID.put(x.id, x);
            link(camp, x);
        }
        ROWS.add(r1);
        ensureAhead();
    }

    /** 2.2 — Le choix de la première forteresse est-il en attente ? */
    public static boolean choosingStart() { return cur != null && base == 1 && cur.row == 0; }

    /** 2.2 — Vote de la première forteresse (sans « encaisser »). */
    static void openStartVote(MinecraftServer server) {
        ensureAhead();
        vote = new Vote(false, "", new ArrayList<>(cur.next), now(server) + Math.max(5, ConquestRules.cfg().voteSeconds) * 20L);
        sendAll(server);
        for (ServerPlayer p : voters(server)) p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.MASTER, 1f, 0.8f);
    }

    /** 2.2 — Rouvre la carte des joueurs qui n'ont pas encore voté (écran fermé par Échap dans la salle d'attente). */
    static void remindStart(MinecraftServer server) {
        if (vote == null || vote.event) return;
        for (ServerPlayer p : voters(server)) if (!vote.votes.containsKey(p.getUUID())) send(p, true);
    }

    /** Début de la partie : la forteresse 1 (Combat) est l'île de départ. */
    public static void start(String theme) {
        reset();
        Node n0 = new Node(nextId++, 0, 0.5f, Type.COMBAT, theme);
        n0.builtN = 1;
        List<Node> r0 = new ArrayList<>();
        r0.add(n0);
        ROWS.add(r0);
        BY_ID.put(n0.id, n0);
        cur = n0;
        VISITED.add(n0.id);
        ensureAhead();
    }

    public static boolean voting() { return vote != null; }

    // ─── Ciel (2.2) : île actuelle ───

    /** Type de l'île où se trouve l'équipe (null avant la première). */
    public static Type currentType() { return cur == null ? null : cur.type; }

    /** Numéro de la forteresse bâtie sur l'île actuelle (0 = pas encore). */
    public static int currentBuiltN() { return cur == null ? 0 : cur.builtN; }

    // ─── Némésis (2.2) ───

    /** Île actuelle (−1 avant la première). */
    static int curId() { return cur == null ? -1 : cur.id; }

    static int curRow() { return cur == null ? 0 : cur.row; }

    /** Îles de forteresse (hors île du Boss) d'une rangée : repaires possibles du Némésis. */
    static List<Integer> lairCandidates(int row) {
        List<Integer> out = new ArrayList<>();
        if (cur != null) while (ROWS.size() <= row && ROWS.size() < cur.row + 20) addRow();
        if (row < 0 || row >= ROWS.size()) return out;
        for (Node x : ROWS.get(row)) if (x.type.fortress() && x.type != Type.BOSS) out.add(x.id);
        return out;
    }

    /** L'île actuelle est-elle sur la rangée juste avant une île du Boss ? */
    public static boolean beforeBoss() {
        if (cur == null) return false;
        for (int id : cur.next) {
            Node nx = BY_ID.get(id);
            if (nx != null && nx.type == Type.BOSS) return true;
        }
        return false;
    }

    private static void ensureAhead() {
        while (ROWS.size() <= cur.row + 7) addRow();
    }

    private static void addRow() {
        var c = ConquestRules.cfg();
        int r = ROWS.size();
        List<Node> prev = ROWS.get(r - 1);
        int every = Math.max(2, c.bossEvery);
        List<Node> row = new ArrayList<>();
        int rr = r - base;   // 2.2 : rangée comptée depuis la première forteresse
        int estN = 1 + rr;   // numéro estimé (les étapes sans combat ne le font pas monter)
        if (rr % every == 0) {
            row.add(new Node(nextId++, r, 0.5f, Type.BOSS, randomTheme()));
        } else {
            int w = 2 + RNG.nextInt(2);
            boolean fortress = false, merchant = false;
            for (int i = 0; i < w; i++) {
                Type t = pickType(estN, rr, merchant);
                if (t == Type.MERCHANT) merchant = true;
                if (t.fortress()) fortress = true;
                row.add(new Node(nextId++, r, (i + 0.5f) / w, t, randomTheme()));
            }
            if (!fortress) row.get(RNG.nextInt(w)).type = Type.COMBAT;   // toujours au moins une forteresse
        }
        for (Node x : row) BY_ID.put(x.id, x);
        // Ponts : chaque île rejoint la (ou les) plus proche(s) de la rangée suivante ; chaque île est atteignable
        for (Node a : prev) {
            Node best = null, second = null;
            for (Node b : row) {
                if (best == null || Math.abs(b.lane - a.lane) < Math.abs(best.lane - a.lane)) { second = best; best = b; }
                else if (second == null || Math.abs(b.lane - a.lane) < Math.abs(second.lane - a.lane)) second = b;
            }
            link(a, best);
            if (second != null && Math.abs(second.lane - a.lane) <= 0.5f && (prev.size() == 1 || RNG.nextDouble() < 0.55)) link(a, second);
        }
        for (Node b : row) {
            boolean in = false;
            for (Node a : prev) if (a.next.contains(b.id)) { in = true; break; }
            if (in) continue;
            Node best = null;
            for (Node a : prev) if (best == null || Math.abs(a.lane - b.lane) < Math.abs(best.lane - b.lane)) best = a;
            link(best, b);
        }
        ROWS.add(row);
    }

    private static void link(Node a, Node b) {
        if (a != null && b != null && !a.next.contains(b.id)) a.next.add(b.id);
    }

    private static Type pickType(int estN, int row, boolean merchantTaken) {
        var c = ConquestRules.cfg();
        Type[] ts = {Type.COMBAT, Type.SANCTUARY, Type.TREASURE, Type.MERCHANT, Type.CURSED, Type.CAMP, Type.PACT, Type.EVENT};
        int[] w = {c.weightCombat, c.weightSanctuary, c.weightTreasure, merchantTaken ? 0 : c.weightMerchant, c.weightCursed, c.weightCamp, c.weightPact, c.weightEvent};
        if (estN < 2) { w[2] = 0; w[3] = 0; w[7] = 0; }
        if (estN < 3) { w[4] = 0; w[6] = 0; }
        if (row <= 1) { w[5] = 0; w[6] = 0; w[7] = 0; }
        int total = 0;
        for (int x : w) total += Math.max(0, x);
        if (total <= 0) return Type.COMBAT;
        int r = RNG.nextInt(total), acc = 0;
        for (int i = 0; i < ts.length; i++) {
            acc += Math.max(0, w[i]);
            if (r < acc) return ts[i];
        }
        return Type.COMBAT;
    }

    private static String randomTheme() {
        List<FortressTheme> all = FortressTheme.all();
        return all.isEmpty() ? "stone" : all.get(RNG.nextInt(all.size())).id;
    }

    // ─── Numéros et fiches ───

    private static int curN() {
        ConquestFortress f = ConquestManager.current();
        return f != null ? f.n : 0;   // 2.2 : avant la première forteresse (choix au départ)
    }

    /** Numéro de forteresse d'une île à venir (depuis la position actuelle ; une étape ne fait pas monter N). */
    private static int nOf(Node x) {
        if (x.builtN > 0) return x.builtN;
        if (!x.type.fortress()) return 0;
        return curN() + Math.max(1, x.row - cur.row);
    }

    private static boolean revealed(Node x) {
        return x.type == Type.BOSS || VISITED.contains(x.id) || x.row <= cur.row + 2 || x.row <= ConquestBonus.revealUntilRow;
    }

    static double typeThreat(Type t) {
        var c = ConquestRules.cfg();
        return switch (t) {
            case MERCHANT -> c.merchantThreat;
            case CURSED -> c.cursedThreat;
            default -> 1.0;
        };
    }

    // ─── Monolithe ───

    /** Clic sur le Monolithe : la carte (vote en cours ou nouveau vote). */
    public static void monolith(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (cur == null) return;
        if (islandBuilding) return;
        if (mapAfterFight) {
            p.displayClientMessage(WSLang.c("conquest.map_fight"), true);
            return;
        }
        if (vote != null) send(p, true);
        else if (ConquestPacts.pending()) openEventVote(server, "camp_pact");   // 2.2 : pactes du camp avant la carte
        else openMapVote(server);
    }

    private static List<ServerPlayer> voters(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ConquestManager.member(p.getUUID()) && ConquestManager.inDim(p)) out.add(p);
        return out;
    }

    private static long now(MinecraftServer server) { return server.getTickCount(); }

    static void openMapVote(MinecraftServer server) {
        ensureAhead();
        List<Integer> opts = new ArrayList<>(cur.next);
        opts.add(-2);
        vote = new Vote(false, "", opts, now(server) + Math.max(5, ConquestRules.cfg().voteSeconds) * 20L);
        sendAll(server);
        for (ServerPlayer p : voters(server)) p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.MASTER, 1f, 0.8f);
    }

    static void openEventVote(MinecraftServer server, String eventId) {
        List<Integer> opts = new ArrayList<>();
        for (int i = 0; i < ConquestEvents.options(eventId).size(); i++) opts.add(i);
        vote = new Vote(true, eventId, opts, now(server) + Math.max(5, ConquestRules.cfg().voteSeconds) * 20L);
        sendAll(server);
        for (ServerPlayer p : voters(server)) p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.MASTER, 1f, 0.7f);
    }

    private static void sendAll(MinecraftServer server) {
        for (ServerPlayer p : voters(server)) send(p);
    }

    private static List<ConquestPackets.VoteView> voteViews(MinecraftServer server) {
        List<ConquestPackets.VoteView> out = new ArrayList<>();
        if (vote == null) return out;
        List<ServerPlayer> vs = voters(server);
        for (int i = 0; i < vs.size(); i++) {
            ServerPlayer q = vs.get(i);
            ConquestBanner b = ConquestStandards.bannerOf(q);   // étendard de la partie (sinon celui choisi)
            if (b == null) b = ConquestProfile.chosen(q);
            out.add(new ConquestPackets.VoteView(q.getGameProfile().getName(), i, vote.votes.getOrDefault(q.getUUID(), -9), q.getUUID(),
                    b.ordinal(), ConquestProfile.rank(q, b), ConquestProfile.design(q, b)));   // 2.2 : rang (10 + étoiles)
        }
        return out;
    }

    private static void send(ServerPlayer p) { send(p, false); }

    /** @param force rouvre l'écran d'événement même si le joueur l'a fermé (clic sur le Monolithe). */
    private static void send(ServerPlayer p, boolean force) {
        if (vote == null) return;
        MinecraftServer server = p.getServer();
        int secs = (int) Math.max(0, (vote.deadline - now(server)) / 20);
        int team = voters(server).size();
        int mine = vote.votes.getOrDefault(p.getUUID(), -9);
        boolean can = ConquestManager.member(p.getUUID());
        if (vote.event) {
            List<ConquestPackets.OptView> opts = new ArrayList<>();
            List<String> keys = ConquestEvents.options(vote.eventId);
            for (int i = 0; i < keys.size(); i++) opts.add(new ConquestPackets.OptView(keys.get(i), ConquestEvents.available(server, vote.eventId, i)));
            NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                    new ConquestPackets.EventOpen(vote.eventId, opts, voteViews(server), secs, team, mine, can, force));
            return;
        }
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ConquestPackets.MapOpen(view(server), cur.row, curN(),
                ConquestManager.conquered(), ConquestBonus.trophies(), (float) ConquestBonus.prMult(), ConquestBonus.discount(),
                ConquestLives.lives(p.getUUID()), ConquestLoot.worth(p), voteViews(server), secs, team, mine, can,
                ConquestLives.maxLives(p.getUUID()), typeBonus(), typeBless(), com.wavesurvivor.horde.benediction.RogueUpgradeManager.levels(p),
                ConquestPrisoner.mapNote(), ConquestPacts.mapNote()));
    }

    /** Bonus de conquête de chaque type, selon les réglages de la horde (fiche de l'île, trophées). */
    private static float[] typeBonus() {
        var c = ConquestRules.cfg();
        float[] b = new float[Type.values().length];
        b[Type.COMBAT.ordinal()] = (float) (c.bonusCombatPr * 100);
        b[Type.SANCTUARY.ordinal()] = c.bonusSanctuaryRerolls;
        b[Type.TREASURE.ordinal()] = (float) (c.bonusTreasurePr * 100);
        b[Type.MERCHANT.ordinal()] = c.bonusMerchantDiscount;
        b[Type.CURSED.ordinal()] = (float) (c.bonusCursedPr * 100);
        b[Type.BOSS.ordinal()] = c.bonusBossLives;
        return b;
    }

    /** Bonus de rareté des bénédictions de chaque type de forteresse. */
    private static int[] typeBless() {
        int[] b = new int[Type.values().length];
        for (Type t : Type.values()) b[t.ordinal()] = ConquestRun.blessBoost(t);
        return b;
    }

    private static List<ConquestPackets.NodeView> view(MinecraftServer server) {
        List<ConquestPackets.NodeView> out = new ArrayList<>();
        int team = Math.max(1, voters(server).size());
        double base = ConquestRules.budget(1, 0, 1);
        Set<Integer> sent = new HashSet<>();
        List<Node> nodes = new ArrayList<>();
        for (int r = Math.max(0, cur.row - 1); r <= Math.min(ROWS.size() - 1, cur.row + 4); r++)
            for (Node x : ROWS.get(r)) {
                if (x.row < cur.row && !VISITED.contains(x.id)) continue;   // îles passées non choisies : retirées
                if (x.row == cur.row && x != cur) continue;
                nodes.add(x);
                sent.add(x.id);
            }
        for (Node x : nodes) {
            int state = x == cur ? 2 : VISITED.contains(x.id) ? 1 : cur.next.contains(x.id) ? 3 : 0;
            boolean rev = revealed(x);
            int n = nOf(x);
            float threat = 0;
            int tier = 0, floors = 0;
            if (x.type.fortress() && n > 0) {
                threat = (float) (ConquestRules.budget(n, 0, team) / base * typeThreat(x.type));
                tier = Math.min(3, ConquestLoot.tier(n) + (x.type == Type.TREASURE ? 1 : 0));
                floors = x.type == Type.BOSS ? 1 : FortressGen.floorsFor(n);
            }
            int[] next = x.next.stream().filter(sent::contains).mapToInt(Integer::intValue).toArray();
            out.add(new ConquestPackets.NodeView(x.id, x.row, x.lane, rev ? x.type.ordinal() : -1, rev ? n : 0, rev ? x.theme : "",
                    state, next, rev ? threat : 0, rev ? tier : 0, rev ? floors : 0, ConquestNemesis.mapFlags(x.id)));   // crâne : visible même non révélée
        }
        return out;
    }

    // ─── Votes ───

    /** Île pendant sa pose (pas de vote au Monolithe). */
    private static boolean islandBuilding;

    /** Sur une île : la suite se choisit au Monolithe (message à l'équipe). */
    private static void hintMonolith(MinecraftServer server) {
        for (ServerPlayer p : voters(server)) p.sendSystemMessage(WSLang.c("conquest.isle.monolith_hint"));
    }

    /** Clic droit sur un poteau de choix d'une île d'événement : vote pour cette option (vote d'événement en cours). */
    public static boolean postVote(ServerPlayer p, int option) {
        if (vote == null || !vote.event) return false;
        if (!ConquestEvents.available(p.getServer(), vote.eventId, option)) {
            p.displayClientMessage(WSLang.c("conquest.isle.unavailable"), true);
            return true;
        }
        p.displayClientMessage(WSLang.c("conquest.isle.voted", WSLang.t(ConquestEvents.options(vote.eventId).get(option))), true);
        onVote(p, 1, option);
        return true;
    }

    /** Vote reçu d'un joueur (paquet). */
    public static void onVote(ServerPlayer p, int kind, int value) {
        if (vote == null || (kind == 1) != vote.event || !ConquestManager.member(p.getUUID()) || !vote.options.contains(value)) return;
        MinecraftServer server = p.getServer();
        if (vote.event && !ConquestEvents.available(server, vote.eventId, value)) return;
        vote.votes.put(p.getUUID(), value);
        boolean host = "host".equalsIgnoreCase(ConquestRules.cfg().voteRule) && p.getUUID().equals(ConquestManager.leader());
        boolean all = true;
        for (ServerPlayer q : voters(server)) if (!vote.votes.containsKey(q.getUUID())) { all = false; break; }
        if (host || all) resolve(server);
        else sendAll(server);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || cur == null || !ConquestManager.active()) return;
        MinecraftServer server = e.getServer();
        long t = now(server);
        if (t % 10 != 0) return;
        // Personne n'a encore voté (écran fermé par Échap, joueur absent…) : on attend, le compte à rebours ne part qu'au premier vote
        if (vote != null && vote.votes.isEmpty()) vote.deadline = t + Math.max(5, ConquestRules.cfg().voteSeconds) * 20L;
        if (vote != null && t >= vote.deadline) resolve(server);
        else if (vote != null && t % 20 == 0) sendAll(server);   // compte à rebours
        // 2.2 : la Pierre des serments luit tant qu'un pacte attend
        net.minecraft.core.BlockPos oath = EventIsle.oathStone();
        if (oath != null && ConquestPacts.pending() && t % 20 == 0) {
            var cd = server.getLevel(ConquestManager.DIM);
            if (cd != null) cd.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT, oath.getX() + 0.5, oath.getY() + 1.4, oath.getZ() + 0.5, 12, 0.3, 0.4, 0.3, 0.6);
        }
        if (mapAfterFight && ConquestRun.eventFightOver()) {
            mapAfterFight = false;
            if (EventIsle.center() != null) hintMonolith(server);
            else openMapVote(server);
        }
    }

    private static void resolve(MinecraftServer server) {
        Vote v = vote;
        if (v == null) return;
        vote = null;
        Map<Integer, Integer> count = new HashMap<>();
        for (int o : v.votes.values()) count.merge(o, 1, Integer::sum);
        int winner;
        if ("host".equalsIgnoreCase(ConquestRules.cfg().voteRule) && v.votes.containsKey(ConquestManager.leader())) {
            winner = v.votes.get(ConquestManager.leader());
        } else if (count.isEmpty()) {
            // Personne n'a voté : une île au hasard (jamais « encaisser ») ; un événement : la dernière option (partir)
            if (v.event) winner = v.options.get(v.options.size() - 1);
            else {
                List<Integer> isles = new ArrayList<>(v.options);
                isles.remove(Integer.valueOf(-2));
                winner = isles.isEmpty() ? -2 : isles.get(RNG.nextInt(isles.size()));
            }
        } else {
            int best = -1;
            List<Integer> tied = new ArrayList<>();
            for (var en : count.entrySet()) {
                if (en.getValue() > best) { best = en.getValue(); tied.clear(); tied.add(en.getKey()); }
                else if (en.getValue() == best) tied.add(en.getKey());
            }
            winner = tied.get(RNG.nextInt(tied.size()));
        }
        for (ServerPlayer p : voters(server)) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ConquestPackets.Close());
        if (v.event && v.eventId.equals("camp_pact")) {   // 2.2 : pacte scellé (ou refusé), puis la carte tout de suite
            ConquestPacts.choose(server, winner);
            openMapVote(server);
            return;
        }
        if (v.event) {
            boolean fight = ConquestEvents.apply(server, v.eventId, winner);
            if (fight) mapAfterFight = true;
            else if (EventIsle.center() != null) hintMonolith(server);   // île : on ramasse, puis la carte au Monolithe
            else openMapVote(server);
            return;
        }
        if (winner == -2) {
            ServerPlayer who = server.getPlayerList().getPlayer(ConquestManager.leader());
            if (who == null && !voters(server).isEmpty()) who = voters(server).get(0);
            if (who != null) ConquestManager.cashOut(server, who);
            return;
        }
        choose(server, BY_ID.get(winner));
    }

    private static void choose(MinecraftServer server, Node node) {
        if (node == null) return;
        Node from = cur;
        cur = node;
        VISITED.add(node.id);
        ensureAhead();
        for (ServerPlayer p : voters(server))
            p.sendSystemMessage(WSLang.c("conquest.map_chosen", WSLang.t("conquest.type." + node.type.key())));
        if (node.type.fortress()) {
            if (ConquestManager.current() == null) {   // 2.2 : première forteresse choisie au départ
                if (!ConquestManager.firstFortress(server, node.theme)) {
                    cur = from;
                    VISITED.remove(node.id);
                    openStartVote(server);
                    return;
                }
                node.builtN = 1;
                return;
            }
            if (!ConquestManager.nextFortress(server, node.theme, node.type)) {
                cur = from;   // pose impossible (déjà en cours) : on revote
                VISITED.remove(node.id);
                openMapVote(server);
                return;
            }
            ConquestFortress f = ConquestManager.current();
            if (f != null) node.builtN = f.n;
            return;
        }
        ConquestNemesis.onArrive(node.id, node.row);   // 2.2 : repaire du Némésis esquivé
        ConquestPrisoner.onArrive(server, null);        // 2.2 : rôle du prisonnier (Instructeur, Rebouteux ; les autres attendent une forteresse)
        ConquestChronicle.isle(node.id, node.type, "", 0);   // 2.2 : frise de la chronique
        // Étape sans combat (+5 d'expérience d'étendard) : sur une île construite pour l'occasion, à côté de la forteresse
        ConquestStandards.onStop(server);
        String evId = switch (node.type) {
            case CAMP -> "camp";
            case PACT -> "pact";
            default -> ConquestEvents.pick(server, curN() + 1);
        };
        Runnable start = () -> {
            switch (node.type) {
                case CAMP -> {   // repos : la carte attend un clic sur le Monolithe (le temps d'utiliser les établis)
                    ConquestEvents.apply(server, "camp", 0);
                    ConquestPacts.atCamp();   // 2.2 : la Pierre des serments proposera ses pactes (clic sur elle ou sur le Monolithe)
                    if (ConquestPacts.pending()) for (ServerPlayer p : voters(server)) p.sendSystemMessage(WSLang.c("conquest.pact.camp_hint"));
                    hintMonolith(server);
                }
                default -> openEventVote(server, evId);
            }
        };
        ConquestFortress here = ConquestManager.current();
        var cd = server.getLevel(ConquestManager.DIM);
        if (here == null || cd == null) start.run();
        else {
            islandBuilding = true;   // pendant la pose : pas de vote au Monolithe
            EventIsle.build(cd, here, evId, node.type == Type.CAMP ? 0 : ConquestEvents.options(evId).size(), () -> {
                islandBuilding = false;
                ConquestRun.atEventIsle(server);
                start.run();
            });
        }
        WaveSurvivorMod.LOGGER.info("[Conquête] Étape sans combat : {} ({}).", node.type, evId);
    }

    /** /ws conquest event (test) : ouvre tout de suite l'étape {@code id} (« camp », « pact » ou un événement) sur une île. */
    public static boolean testEvent(MinecraftServer server, String id) {
        ConquestFortress here = ConquestManager.current();
        var cd = server.getLevel(ConquestManager.DIM);
        if (cur == null || here == null || cd == null || islandBuilding) return false;
        vote = null;
        mapAfterFight = false;
        islandBuilding = true;
        boolean camp = id.equals("camp");
        EventIsle.build(cd, here, id, camp ? 0 : ConquestEvents.options(id).size(), () -> {
            islandBuilding = false;
            ConquestRun.atEventIsle(server);
            if (camp) {
                ConquestEvents.apply(server, "camp", 0);
                ConquestPacts.atCamp();
                hintMonolith(server);
            } else openEventVote(server, id);
        });
        return true;
    }

    /** Identifiants des étapes testables. */
    public static java.util.List<String> eventIds() {
        java.util.List<String> out = new java.util.ArrayList<>(java.util.List.of("camp", "pact"));
        out.addAll(ConquestEvents.ids());
        return out;
    }

    /** /ws conquest next (test) : la carte avance sur une île de forteresse de la rangée suivante. */
    static void forceAdvance(ConquestFortress f) {
        if (cur == null) return;
        vote = null;
        mapAfterFight = false;
        Node pick = null;
        for (int id : cur.next) {
            Node x = BY_ID.get(id);
            if (x != null && x.type.fortress()) { pick = x; break; }
        }
        if (pick == null && !cur.next.isEmpty()) pick = BY_ID.get(cur.next.get(0));
        if (pick == null) return;
        pick.type = f.type;
        pick.builtN = f.n;
        cur = pick;
        VISITED.add(pick.id);
        ensureAhead();
    }

    // ─── Sauvegarde (reprise après redémarrage) ───

    static net.minecraft.nbt.CompoundTag save() {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        if (cur == null) return t;
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        for (List<Node> row : ROWS)
            for (Node x : row) {
                net.minecraft.nbt.CompoundTag n = new net.minecraft.nbt.CompoundTag();
                n.putInt("id", x.id);
                n.putInt("row", x.row);
                n.putFloat("lane", x.lane);
                n.putString("type", x.type.name());
                n.putString("theme", x.theme == null ? "" : x.theme);
                n.putInt("built", x.builtN);
                n.putIntArray("next", x.next.stream().mapToInt(Integer::intValue).toArray());
                l.add(n);
            }
        t.put("nodes", l);
        t.putInt("cur", cur.id);
        t.putInt("nextId", nextId);
        t.putInt("base", base);
        t.putIntArray("visited", VISITED.stream().mapToInt(Integer::intValue).toArray());
        return t;
    }

    /** Remet la carte sauvegardée ; faux si elle est vide ou abîmée (une carte neuve sera tirée). */
    static boolean load(net.minecraft.nbt.CompoundTag t) {
        reset();
        net.minecraft.nbt.ListTag l = t.getList("nodes", net.minecraft.nbt.Tag.TAG_COMPOUND);
        if (l.isEmpty()) return false;
        for (int i = 0; i < l.size(); i++) {
            net.minecraft.nbt.CompoundTag n = l.getCompound(i);
            Type ty;
            try { ty = Type.valueOf(n.getString("type")); } catch (IllegalArgumentException e) { ty = Type.COMBAT; }
            Node x = new Node(n.getInt("id"), n.getInt("row"), n.getFloat("lane"), ty, n.getString("theme"));
            x.builtN = n.getInt("built");
            for (int id : n.getIntArray("next")) x.next.add(id);
            while (ROWS.size() <= x.row) ROWS.add(new ArrayList<>());
            ROWS.get(x.row).add(x);
            BY_ID.put(x.id, x);
        }
        cur = BY_ID.get(t.getInt("cur"));
        nextId = t.getInt("nextId");
        base = t.getInt("base");
        for (int id : t.getIntArray("visited")) VISITED.add(id);
        if (cur == null || ROWS.stream().anyMatch(List::isEmpty)) {
            reset();
            return false;
        }
        ensureAhead();
        return true;
    }

    /** Oracle : révèle les 2 rangées au-delà de celles déjà visibles. */
    static void revealMore() { ConquestBonus.revealUntilRow = cur.row + 4; }
}
