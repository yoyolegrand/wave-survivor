package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * 2.2 — Profil de Conquête d'un joueur (§2 bis, §2 ter) : étendard choisi, expérience de chaque étendard (10 niveaux, gardée même en
 * défaite), traits choisis (niveaux 3, 6, 9), écoles du Mage, étendards débloqués. Stocké dans la partie « PlayerPersisted » des données
 * du joueur (conservée à la mort et jamais touchée par la mise de côté de l'inventaire).
 */
public final class ConquestProfile {

    private ConquestProfile() {}

    private static final String KEY = "ws_conquest_profile";

    /** Expérience totale pour atteindre chaque niveau (index = niveau − 1). */
    public static final int[] XP = {0, 60, 150, 280, 450, 680, 980, 1360, 1830, 2400};
    /** 2.2 — Renommée : expérience totale pour chaque étoile après le niveau 10 (★1 à ★5). */
    public static final int[] STAR_XP = {3000, 3800, 4800, 6000, 7400};

    private static CompoundTag root(ServerPlayer p) {
        CompoundTag data = p.getPersistentData();
        CompoundTag pers = data.getCompound("PlayerPersisted");
        data.put("PlayerPersisted", pers);
        CompoundTag prof = pers.getCompound(KEY);
        pers.put(KEY, prof);
        return prof;
    }

    // ─── Étendard choisi ───

    public static ConquestBanner chosen(ServerPlayer p) {
        ConquestBanner b = ConquestBanner.byId(root(p).getString("banner"));
        return unlocked(p, b) ? b : ConquestBanner.WARRIOR;
    }

    public static void choose(ServerPlayer p, ConquestBanner b) { root(p).putString("banner", b.id); }

    /** 2.2 — Design de l'étendard {@code b} (profil persistant, « designs »), vérifié au niveau actuel. */
    public static BannerDesign design(ServerPlayer p, ConquestBanner b) {
        return BannerDesign.fromNbt(root(p).getCompound("designs").getCompound(b.id)).sanitize(b, rank(p, b), ConquestDoctrine.challengeMask(p, b));
    }

    public static void setDesign(ServerPlayer p, ConquestBanner b, BannerDesign d) {
        net.minecraft.nbt.CompoundTag all = root(p).getCompound("designs");
        all.put(b.id, d.toNbt());
        root(p).put("designs", all);
    }

    // ─── Expérience ───

    public static int xp(ServerPlayer p, ConquestBanner b) { return root(p).getCompound("xp").getInt(b.id); }

    public static int level(ServerPlayer p, ConquestBanner b) { return levelFor(xp(p, b)); }

    public static int levelFor(int xp) {
        int lv = 1;
        for (int i = 0; i < XP.length; i++) if (xp >= XP[i]) lv = i + 1;
        return lv;
    }

    /** Ajoute de l'expérience à l'étendard ; annonce la montée de niveau. */
    public static void addXp(ServerPlayer p, ConquestBanner b, int amount) {
        if (amount <= 0) return;
        CompoundTag x = root(p).getCompound("xp");
        int before = x.getInt(b.id), lvBefore = levelFor(before);
        x.putInt(b.id, before + amount);
        root(p).put("xp", x);
        int lv = levelFor(before + amount);
        int st0 = starsFor(before), st1 = starsFor(before + amount);
        if (st1 > st0 && lv >= 10) ConquestDoctrine.starGained(p, b, st1);
        p.displayClientMessage(WSLang.c("conquest.banner.xp", amount, WSLang.t("conquest.banner." + b.id)), true);
        if (lv > lvBefore) {
            p.sendSystemMessage(WSLang.c("conquest.banner.level_up", WSLang.t("conquest.banner." + b.id), lv));
            String unlock = switch (lv) {
                case 2, 5 -> "conquest.banner.unlock_kit";
                case 3, 6, 9 -> "conquest.banner.unlock_trait";
                case 4, 8 -> "conquest.banner.unlock_passive";
                case 7 -> "conquest.banner.unlock_silver";
                case 10 -> "conquest.banner.unlock_mastery";
                default -> null;
            };
            if (unlock != null) p.sendSystemMessage(WSLang.c(unlock));
            if (lv >= 10) com.wavesurvivor.horde.stats.PlayerStats.add(p, "conquest_mastered", 1);   // succès « Maître d'étendard »
            p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 1f, 1.2f);
        }
    }

    /** 2.2 — Étoiles de Renommée (0 à 5) pour cette expérience. */
    public static int starsFor(int xp) {
        int n = 0;
        for (int s : STAR_XP) if (xp >= s) n++;
        return n;
    }

    /** 2.2 — Rang d'affichage : le niveau (1 à 10), puis 10 + étoiles (11 à 15). Sert aux déblocages cosmétiques et au rendu. */
    public static int rankFor(int xp) {
        int lv = levelFor(xp);
        return lv < 10 ? lv : 10 + starsFor(xp);
    }

    public static int rank(ServerPlayer p, ConquestBanner b) { return rankFor(xp(p, b)); }

    /** Palier du bonus passif : 0 (niv. 1 à 3), 1 (niv. 4 à 7), 2 (niv. 8 et plus). */
    public static int passiveTier(int level) { return level >= 8 ? 2 : level >= 4 ? 1 : 0; }

    // ─── Traits ───

    /** Trait choisi au palier t (0 = niv. 3, 1 = niv. 6, 2 = niv. 9) : 0 ou 1. */
    public static int trait(ServerPlayer p, ConquestBanner b, int t) { return root(p).getCompound("traits").getCompound(b.id).getInt("t" + t); }

    public static void setTrait(ServerPlayer p, ConquestBanner b, int t, int choice) {
        CompoundTag all = root(p).getCompound("traits");
        CompoundTag mine = all.getCompound(b.id);
        mine.putInt("t" + t, choice == 1 ? 1 : 0);
        all.put(b.id, mine);
        root(p).put("traits", all);
    }

    // ─── Écoles du Mage ───

    public static String school(ServerPlayer p, int i) {
        String s = root(p).getString("school" + i);
        return s.isEmpty() ? "fire" : s;
    }

    public static void setSchool(ServerPlayer p, int i, String school) { root(p).putString("school" + i, school); }

    // ─── Déblocages ───

    public static boolean unlocked(ServerPlayer p, ConquestBanner b) {
        if (!ConquestRules.bannerEnabled(b)) return false;
        if (b == ConquestBanner.MAGE && !ConquestIrons.available()) return false;
        String u = ConquestRules.bannerUnlock(b);
        return u == null || root(p).getCompound("unlocks").getBoolean(u);
    }

    /** Condition remplie (forteresse 5, premier Seigneur de guerre, première Maudite, forteresse 15) : annonce les étendards débloqués. */
    public static void achieve(ServerPlayer p, String id) {
        CompoundTag u = root(p).getCompound("unlocks");
        if (u.getBoolean(id)) return;
        u.putBoolean(id, true);
        root(p).put("unlocks", u);
        for (ConquestBanner b : ConquestBanner.values())
            if (id.equals(ConquestRules.bannerUnlock(b)) && ConquestRules.bannerEnabled(b)) {
                p.sendSystemMessage(WSLang.c("conquest.banner.unlocked", WSLang.t("conquest.banner." + b.id)));
                p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
            }
    }

    public static boolean achieved(ServerPlayer p, String id) { return root(p).getCompound("unlocks").getBoolean(id); }
}
