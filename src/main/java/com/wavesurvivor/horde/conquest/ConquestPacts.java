package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.mutator.Mutator;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.*;

/**
 * 2.2 — Pactes au camp : au clic sur le Monolithe d'un camp, la Pierre des serments propose 3 pactes tirés au hasard (+ « aucun »).
 * Le pacte choisi impose un malus pendant toute la prochaine forteresse ; sa récompense tombe au pied du Monolithe quand on la conquiert
 * (perdue si on encaisse ou si l'équipe tombe avant). Sauvegardé avec la session de Conquête.
 */
public final class ConquestPacts {

    private ConquestPacts() {}

    /** Malus → récompense. */
    public enum Pact {
        GARRISON(null), FRENZY(Mutator.FRENZY), ARMORED(Mutator.ARMORED), VENOMOUS(Mutator.VENOMOUS), VOLATILE(Mutator.VOLATILE),
        BRUTES(Mutator.BRUTES), FRAGILE(Mutator.FRAGILE), NIGHT(Mutator.ETERNAL_NIGHT), ENRAGED(Mutator.ENRAGED), RELENTLESS(null), ELITES(null);

        /** Mutateur imposé pendant la forteresse (null = malus propre au pacte). */
        public final Mutator mutator;

        Pact(Mutator m) { mutator = m; }

        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private static final Random RNG = new Random();

    /** Pactes proposés au camp actuel (vide = pas de vote en attente). */
    private static final List<Pact> OFFER = new ArrayList<>();
    /** Pacte scellé, en attente de la prochaine forteresse. */
    private static Pact sealed;
    /** Pacte actif sur la forteresse {@code armedN} (récompense à sa conquête). */
    private static Pact armed;
    private static int armedN = -1;

    // ─── Camp ───

    /** Arrivée au camp : 3 pactes tirés (le vote s'ouvre au clic sur le Monolithe). */
    static void atCamp() {
        OFFER.clear();
        if (sealed != null) return;   // déjà un pacte scellé (camp suivant sans forteresse entre les deux)
        List<Pact> pool = new ArrayList<>(List.of(Pact.values()));
        Collections.shuffle(pool, RNG);
        int n = Math.max(1, Math.min(pool.size(), ConquestRules.cfg().pactChoices));
        OFFER.addAll(pool.subList(0, n));
    }

    /** Un vote de pacte attend le clic sur le Monolithe. */
    static boolean pending() { return !OFFER.isEmpty(); }

    /** Options du vote (clés de texte) : les pactes proposés, puis « aucun pacte ». */
    static List<String> options() {
        List<String> out = new ArrayList<>();
        for (Pact p : OFFER) out.add("conquest.pact." + p.key());
        out.add("conquest.pact.none");
        return out;
    }

    /** Résultat du vote. */
    static void choose(MinecraftServer server, int option) {
        Pact p = option >= 0 && option < OFFER.size() ? OFFER.get(option) : null;
        OFFER.clear();
        sealed = p;
        for (ServerPlayer m : ConquestEvents.team(server))
            m.level().playSound(null, m.blockPosition(), p == null ? SoundEvents.STONE_BUTTON_CLICK_OFF : SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.MASTER, 0.8f, 0.7f);
        if (p != null) ConquestChronicle.event("pact", "chronicle.ev.pact_sealed", WSLang.t("conquest.pact." + p.key() + ".short"));
        if (p != null) EventFeedPacket.toAll(server, WSLang.c("conquest.pact.feed_sealed", WSLang.t("conquest.pact." + p.key())), "minecraft:lodestone", EventFeedPacket.CHAOS, true);
        WaveSurvivorMod.LOGGER.info("[Conquête] Pacte du camp : {}.", p);
    }

    // ─── Forteresse ───

    /** Début d'une forteresse : le pacte scellé s'arme (une reprise sur la même forteresse le garde). */
    static void onFortress(MinecraftServer server, ConquestFortress f) {
        OFFER.clear();
        if (f == null) return;
        if (armed != null && armedN != f.n) armed = null;   // forteresse quittée sans la conquérir : récompense perdue
        if (sealed != null) {
            armed = sealed;
            armedN = f.n;
            sealed = null;
            EventFeedPacket.toAll(server, WSLang.c("conquest.pact.feed_armed", WSLang.t("conquest.pact." + armed.key())), "minecraft:lodestone", EventFeedPacket.CHAOS, true);
        }
    }

    private static Pact active() {
        ConquestFortress f = ConquestRun.fortress();
        return armed != null && f != null && f.n == armedN ? armed : null;
    }

    /** Mutateur imposé par le pacte sur cette forteresse (null = aucun). */
    static Mutator mutator() { Pact p = active(); return p == null ? null : p.mutator; }

    /** Garnison : multiplicateur du budget de monstres. */
    static double threatMult() { return active() == Pact.GARRISON ? 1.5 : 1.0; }

    /** Élites partout : multiplicateur de la chance d'élite. */
    static double eliteMult() { return active() == Pact.ELITES ? 2.0 : 1.0; }

    /** Sans répit : pas de bénédiction de fin d'étage. */
    static boolean noFloorBlessing() { return active() == Pact.RELENTLESS; }

    /** Forteresse conquise : la récompense du pacte tombe au pied du Monolithe (ou des PR pour chacun). */
    static void onConquered(ServerLevel l, ConquestFortress f) {
        Pact p = active();
        if (p == null) return;
        armed = null;
        armedN = -1;
        var c = ConquestRules.cfg();
        int tier = Math.min(3, ConquestLoot.tier(f.n) + 1);
        switch (p) {
            case GARRISON -> { for (int i = 0; i < 3; i++) ConquestRun.dropAtMonolith(ConquestLoot.roll(tier, RNG)); }
            case FRENZY, ARMORED, VENOMOUS, VOLATILE, BRUTES -> ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:reliquaire_scelle", 1));
            case FRAGILE -> pr(l, c.pactPrSmall);
            case NIGHT -> {
                ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:roulette_key", 1));
                ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:conquest_seal", 10));
            }
            case ENRAGED -> {
                ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:reliquaire_scelle", 1));
                for (int i = 0; i < 2; i++) ConquestRun.dropAtMonolith(ConquestLoot.roll(tier, RNG));
            }
            case RELENTLESS -> pr(l, c.pactPrBig);
            case ELITES -> ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:reliquaire_scelle", 1));
        }
        ConquestChronicle.event("pact", "chronicle.ev.pact_honored", WSLang.t("conquest.pact." + p.key() + ".short"), f.n);
        EventFeedPacket.toAll(l.getServer(), WSLang.c("conquest.pact.feed_reward", WSLang.t("conquest.pact." + p.key())), "minecraft:lodestone", EventFeedPacket.BLESSING, true);
    }

    private static void pr(ServerLevel l, int n) {
        if (n <= 0) return;
        for (ServerPlayer m : ConquestEvents.team(l.getServer())) { com.wavesurvivor.horde.renaissance.RenaissanceStore.addPoints(m, n); ConquestChronicle.pr(m, n); }
    }

    /** Clé de la note de carte : pacte scellé (prochaine forteresse) ou en cours ; vide sinon. */
    public static String mapNote() {
        if (sealed != null) return "conquest.pact." + sealed.key();
        Pact a = active();
        return a == null ? "" : "conquest.pact." + a.key();
    }

    // ─── Partie ───

    static void reset() {
        OFFER.clear();
        sealed = null;
        armed = null;
        armedN = -1;
    }

    static CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("sealed", sealed == null ? "" : sealed.name());
        t.putString("armed", armed == null ? "" : armed.name());
        t.putInt("armedN", armedN);
        StringBuilder sb = new StringBuilder();
        for (Pact p : OFFER) sb.append(sb.length() > 0 ? "," : "").append(p.name());
        t.putString("offer", sb.toString());
        return t;
    }

    static void load(CompoundTag t) {
        reset();
        if (t == null) return;
        sealed = parse(t.getString("sealed"));
        armed = parse(t.getString("armed"));
        armedN = t.contains("armedN") ? t.getInt("armedN") : -1;
        for (String s : t.getString("offer").split(",")) { Pact p = parse(s); if (p != null) OFFER.add(p); }
    }

    private static Pact parse(String s) {
        try { return s == null || s.isEmpty() ? null : Pact.valueOf(s); } catch (IllegalArgumentException e) { return null; }
    }
}
