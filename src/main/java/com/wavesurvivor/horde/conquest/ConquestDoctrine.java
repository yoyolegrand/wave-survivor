package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.2 — Doctrine des étendards : après le niveau 10, l'expérience remplit 5 étoiles de Renommée (1 point de Doctrine chacune, plus un
 * cosmétique) ; 3 défis de maîtrise par étendard (expérience, un motif d'étendard, 1 point). Les points achètent les paliers d'UNE voie
 * (3 voies par étendard, paliers à 1, 2 et 3 points) et renforcent le passif (+50 % par point, 2 au plus). Changement gratuit hors partie.
 * Titres (Maître …, … illustre) : {@link com.wavesurvivor.horde.renaissance.PlayerTitles}. Effets de la voie : {@link ConquestStandards} ({@code voie(...)}).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestDoctrine {

    private ConquestDoctrine() {}

    /** Défi de maîtrise : identifiant (clé de texte), objectif, expérience donnée. */
    public record Challenge(String id, int goal, int xp) {}

    /** Coût cumulé d'une voie selon le palier atteint (0 à 3). */
    public static final int[] PATH_COST = {0, 1, 3, 6};
    public static final int MAX_BOOST = 2, PATHS = 3;

    private static final Map<ConquestBanner, Challenge[]> CHALLENGES = new HashMap<>();
    static {
        CHALLENGES.put(ConquestBanner.CRUSADER, new Challenge[]{
                new Challenge("heal", 400, 150),     // PV rendus par l'Aura de soin (toi et tes alliés)
                new Challenge("tank", 3000, 300),    // dégâts encaissés
                new Challenge("slay", 300, 500)});   // monstres vaincus
        CHALLENGES.put(ConquestBanner.WARRIOR, new Challenge[]{new Challenge("block", 200, 150), new Challenge("melee", 15000, 300), new Challenge("elites", 50, 500)});
        CHALLENGES.put(ConquestBanner.ARCHER, new Challenge[]{new Challenge("hits", 1000, 150), new Challenge("elites_ranged", 30, 300), new Challenge("kills_ranged", 300, 500)});
        CHALLENGES.put(ConquestBanner.MAGE, new Challenge[]{new Challenge("spell", 15000, 150), new Challenge("slay", 300, 300), new Challenge("fortresses", 10, 500)});
        CHALLENGES.put(ConquestBanner.RAIDER, new Challenge[]{new Challenge("chests", 100, 150), new Challenge("seals", 2000, 300), new Challenge("axe", 300, 500)});
        CHALLENGES.put(ConquestBanner.ALCHEMIST, new Challenge[]{new Challenge("potions", 200, 150), new Challenge("acid", 3000, 300), new Challenge("flasks", 100, 500)});
        CHALLENGES.put(ConquestBanner.VETERAN, new Challenge[]{new Challenge("fortresses", 15, 150), new Challenge("tank", 5000, 300), new Challenge("slay", 300, 500)});
        CHALLENGES.put(ConquestBanner.HERALD, new Challenge[]{new Challenge("calls", 150, 150), new Challenge("touched", 500, 300), new Challenge("slay", 300, 500)});
    }

    /** Cible de chaque palier [voie][palier-1] : traits (t × 2 + choix), 8 = passif, 9 = maîtrise ; vide = effet à part. Affichage. */
    private static final Map<ConquestBanner, int[][][]> TARGETS = new HashMap<>();
    static {
        TARGETS.put(ConquestBanner.CRUSADER, new int[][][]{
                {{0}, {0}, {2}},       // Lumière : Aura de soin, Aura de soin, Relève
                {{8}, {}, {}},         // Bastion : passif, (Représailles), (Dernier bastion)
                {{1, 5}, {}, {9}}});   // Zèle : Ferveur + Jugement, (Soif de bataille), Cri de ralliement
        TARGETS.put(ConquestBanner.WARRIOR, new int[][][]{{{}, {2}, {9}}, {{1}, {}, {4}}, {{}, {0}, {}}});
        TARGETS.put(ConquestBanner.ARCHER, new int[][][]{{{5}, {}, {}}, {{2}, {0}, {9}}, {{}, {}, {}}});
        TARGETS.put(ConquestBanner.MAGE, new int[][][]{{{0}, {}, {9}}, {{1}, {4}, {9}}, {{3}, {5}, {}}});
        TARGETS.put(ConquestBanner.RAIDER, new int[][][]{{{5}, {1}, {9}}, {{2}, {}, {}}, {{4}, {0}, {}}});
        TARGETS.put(ConquestBanner.ALCHEMIST, new int[][][]{{{0}, {0}, {9}}, {{2}, {8}, {}}, {{3}, {1}, {}}});
        TARGETS.put(ConquestBanner.VETERAN, new int[][][]{{{1}, {8}, {}}, {{5}, {0}, {9}}, {{4}, {3}, {}}});
        TARGETS.put(ConquestBanner.HERALD, new int[][][]{{{0}, {3}, {9}}, {{1}, {5}, {}}, {{2}, {4}, {}}});
    }

    /** Ce que modifie le palier {@code k} (1 à 3) de la voie {@code path}. */
    public static int[] targets(ConquestBanner b, int path, int k) {
        int[][][] t = TARGETS.get(b);
        return t == null || path < 0 || path >= t.length || k < 1 || k > 3 ? new int[0] : t[path][k - 1];
    }

    /** Cet étendard a-t-il déjà ses voies et ses défis ? (le Croisé d'abord, les autres suivront) */
    public static boolean available(ConquestBanner b) { return CHALLENGES.containsKey(b) && TARGETS.containsKey(b); }

    public static Challenge[] challenges(ConquestBanner b) { return CHALLENGES.getOrDefault(b, new Challenge[0]); }

    // ─── Données du profil ───

    private static CompoundTag root(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        CompoundTag pers = data.getCompound("PlayerPersisted");
        data.put("PlayerPersisted", pers);
        CompoundTag d = pers.getCompound("ws_conquest_doctrine");
        pers.put("ws_conquest_doctrine", d);
        return d;
    }

    private static CompoundTag of(ServerPlayer p, ConquestBanner b) {
        CompoundTag r = root(p);
        CompoundTag t = r.getCompound(b.id);
        r.put(b.id, t);
        return t;
    }

    public static int progress(ServerPlayer p, ConquestBanner b, int i) { return of(p, b).getInt("c" + i); }

    public static boolean done(ServerPlayer p, ConquestBanner b, int i) {
        Challenge[] cs = challenges(b);
        return i < cs.length && progress(p, b, i) >= cs[i].goal();
    }

    /** Défis réussis (bits 0-2) : motifs d'étendard débloqués. */
    public static int challengeMask(ServerPlayer p, ConquestBanner b) {
        int m = 0;
        for (int i = 0; i < 3; i++) if (done(p, b, i)) m |= 1 << i;
        return m;
    }

    public static int points(ServerPlayer p, ConquestBanner b) {
        int n = ConquestProfile.starsFor(ConquestProfile.xp(p, b)) + of(p, b).getInt("bonus");
        for (int i = 0; i < 3; i++) if (done(p, b, i)) n++;
        return n;
    }

    /** Voie choisie (−1 = aucune), palier (0 à 3), renfort du passif (0 à 2). */
    public static int path(ServerPlayer p, ConquestBanner b) { CompoundTag t = of(p, b); return t.contains("path") ? t.getInt("path") : -1; }

    public static int pathRank(ServerPlayer p, ConquestBanner b) { return of(p, b).getInt("rank"); }

    public static int boost(ServerPlayer p, ConquestBanner b) { return of(p, b).getInt("boost"); }

    public static int spent(int rank, int boost) { return PATH_COST[Math.max(0, Math.min(3, rank))] + boost; }

    /** Change la doctrine (hors partie) ; refusé si les points manquent. */
    public static void set(ServerPlayer p, ConquestBanner b, int path, int rank, int boost) {
        if (!available(b)) return;
        if (path == path(p, b) && rank == pathRank(p, b) && boost == boost(p, b)) return;   // inchangé (ex. : seul le titre change)
        if (ConquestStandards.run(p) != null) {
            p.displayClientMessage(WSLang.c("conquest.doctrine.locked"), true);
            return;
        }
        path = Math.max(-1, Math.min(PATHS - 1, path));
        rank = path < 0 ? 0 : Math.max(0, Math.min(3, rank));
        boost = Math.max(0, Math.min(MAX_BOOST, boost));
        if (spent(rank, boost) > points(p, b)) {
            p.displayClientMessage(WSLang.c("conquest.doctrine.no_points"), true);
            return;
        }
        CompoundTag t = of(p, b);
        t.putInt("path", path);
        t.putInt("rank", rank);
        t.putInt("boost", boost);
    }

    // ─── Défis ───

    private static final Map<UUID, float[]> PARTIAL = new HashMap<>();

    /** Progression d'un défi de l'étendard porté dans la partie en cours ; annonce, expérience et point à la réussite. */
    static void advance(ServerPlayer p, int i, float amount) {
        ConquestStandards.Run r = ConquestStandards.run(p);
        if (r == null || amount <= 0) return;
        ConquestBanner b = r.banner;
        Challenge[] cs = challenges(b);
        if (i >= cs.length || done(p, b, i)) return;
        float[] acc = PARTIAL.computeIfAbsent(p.getUUID(), k -> new float[3]);
        acc[i] += amount;
        int whole = (int) acc[i];
        if (whole <= 0) return;
        acc[i] -= whole;
        CompoundTag t = of(p, b);
        int now = Math.min(cs[i].goal(), t.getInt("c" + i) + whole);
        t.putInt("c" + i, now);
        if (now < cs[i].goal()) return;
        String name = WSLang.t("conquest.challenge." + b.id + "." + cs[i].id());
        p.sendSystemMessage(WSLang.c("conquest.challenge.done", name, cs[i].xp()));
        p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
        ConquestProfile.addXp(p, b, cs[i].xp());
    }

    /** Progression du défi {@code id} de l'étendard porté (rien si cet étendard n'a pas ce défi). */
    public static void count(ServerPlayer p, String id, float amount) {
        ConquestStandards.Run r = ConquestStandards.run(p);
        if (r == null) return;
        Challenge[] cs = challenges(r.banner);
        for (int i = 0; i < cs.length; i++) if (cs[i].id().equals(id)) { advance(p, i, amount); return; }
    }

    /** Nouvelle étoile de Renommée : annonce et récompense. */
    static void starGained(ServerPlayer p, ConquestBanner b, int star) {
        p.sendSystemMessage(WSLang.c("conquest.renown.star", WSLang.t("conquest.banner." + b.id), star, WSLang.t("conquest.renown.reward" + star)));
        p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1.3f);
        if (star >= 4) refreshName(p);
    }

    /** Aura de soin : PV réellement rendus. */
    static void healed(ServerPlayer crusader, float amount) { advance(crusader, 0, amount); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent e) {
        if (e.isCanceled() || e.getEntity().level().isClientSide || e.getEntity().level().dimension() != ConquestManager.DIM) return;
        float dealt = Math.min(e.getAmount(), e.getEntity().getHealth());
        if (e.getEntity() instanceof ServerPlayer p) { count(p, "tank", dealt); return; }   // Croisé, Vétéran
        if (!(e.getSource().getEntity() instanceof ServerPlayer a)) return;
        var key = e.getSource().typeHolder().unwrapKey();
        if (key.isPresent() && "irons_spellbooks".equals(key.get().location().getNamespace())) count(a, "spell", dealt);   // Mage
        else if (e.getSource().getDirectEntity() == a) count(a, "melee", dealt);   // Guerrier
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof Enemy) || !(e.getSource().getEntity() instanceof ServerPlayer p) || !ConquestManager.inDim(p)) return;
        ConquestStandards.Run r = ConquestStandards.run(p);
        if (r == null) return;
        count(p, "slay", 1);
        ConquestStandards.onDoctrineKill(p);
    }

    // ─── Titres : voir PlayerTitles (Renaissance, Faille, Conquête) ───

    private static void refreshName(ServerPlayer p) {
        p.refreshDisplayName();
        p.refreshTabListName();
    }

    /** Commande de test : défi {@code i} réussi d'office (ou remis à zéro si {@code reset}). */
    public static void forceChallenge(ServerPlayer p, ConquestBanner b, int i, boolean reset) {
        Challenge[] cs = challenges(b);
        if (i < 0 || i >= cs.length) return;
        if (reset) { of(p, b).putInt("c" + i, 0); return; }
        if (done(p, b, i)) return;
        of(p, b).putInt("c" + i, cs[i].goal());
        p.sendSystemMessage(WSLang.c("conquest.challenge.done", WSLang.t("conquest.challenge." + b.id + "." + cs[i].id()), cs[i].xp()));
        p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
        ConquestProfile.addXp(p, b, cs[i].xp());
    }

    /** Points bonus donnés par commande (tests). */
    public static void setBonus(ServerPlayer p, ConquestBanner b, int n) { of(p, b).putInt("bonus", Math.max(0, n)); }

    public static void forget(UUID id) { PARTIAL.remove(id); }
}
