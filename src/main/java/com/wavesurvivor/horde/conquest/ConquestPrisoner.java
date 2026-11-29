package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Locale;
import java.util.Random;

/**
 * 2.2 — Le prisonnier libéré devient quelqu'un (en plus de la récompense habituelle) : un rôle tiré au hasard parmi 4, qui prend
 * effet au round suivant (prochaine île) :
 * <ul>
 *   <li><b>Marchand</b> : il attend dans l'entrée de la prochaine forteresse avec une boutique (sceaux) ;</li>
 *   <li><b>Éclaireur</b> : pendant toute la prochaine forteresse, coffres cachés et murs fissurés signalés à chaque étage, à toute l'équipe ;</li>
 *   <li><b>Instructeur</b> : XP d'étendard tout de suite, puis recettes de savoir-faire du niveau suivant débloquées pendant toute la prochaine île ;</li>
 *   <li><b>Rebouteux</b> : +1 vie pour chaque joueur à l'arrivée sur la prochaine île.</li>
 * </ul>
 * Un seul rôle en attente (un nouveau prisonnier remplace le précédent). Sauvegardé avec la session de Conquête.
 */
public final class ConquestPrisoner {

    private ConquestPrisoner() {}

    public enum Role {
        MERCHANT, SCOUT, INSTRUCTOR, BONESETTER;

        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private static final Random RNG = new Random();

    /** Rôle en attente de la prochaine île (null = aucun). */
    private static Role pending;
    /** Effets actifs sur l'île en cours. */
    private static boolean scoutHere, instructorHere, merchantHere;
    /** Île où les effets ont été appliqués (une reprise de partie sur la même île les garde). */
    private static int arrivedNode = -1;

    public static Role pending() { return pending; }

    /** Éclaireur actif sur cette forteresse (signalement des secrets à toute l'équipe). */
    static boolean scout() { return scoutHere; }

    /** Instructeur actif sur cette île : +1 niveau pour les recettes de savoir-faire. */
    static boolean instructor() { return instructorHere; }

    // ─── Libération ───

    /** Le prisonnier vient d'être libéré par {@code p} : tirage du rôle, annonce, XP immédiate de l'Instructeur. */
    static void onFreed(ServerLevel l, ServerPlayer p) {
        var c = ConquestRules.cfg();
        int[] w = {Math.max(0, c.prisonerMerchant), Math.max(0, c.prisonerScout), Math.max(0, c.prisonerInstructor), Math.max(0, c.prisonerBonesetter)};
        int total = w[0] + w[1] + w[2] + w[3];
        if (total <= 0) return;
        int r = RNG.nextInt(total), i = 0;
        while (r >= w[i]) r -= w[i++];
        pending = Role.values()[i];
        MinecraftServer server = l.getServer();
        Component title = WSLang.c("conquest.prisoner.role." + pending.key()).copy().withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
        Component line = Component.literal("« " + WSLang.t("conquest.prisoner.line." + pending.key(), p.getGameProfile().getName()) + " »")
                .withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC);
        for (ServerPlayer m : ConquestEvents.team(server)) {
            m.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            m.connection.send(new ClientboundSetTitleTextPacket(title));
            m.connection.send(new ClientboundSetSubtitleTextPacket(line));
        }
        EventFeedPacket.toAll(server, WSLang.c("conquest.prisoner.feed." + pending.key()), "minecraft:emerald", EventFeedPacket.BLESSING, true);
        if (pending == Role.INSTRUCTOR)   // une leçon tout de suite : XP de l'étendard de chacun
            for (ServerPlayer m : ConquestEvents.team(server)) {
                ConquestStandards.Run run = ConquestStandards.run(m);
                if (run != null) ConquestProfile.addXp(m, run.banner, Math.max(0, c.prisonerInstructorXp));
            }
        ConquestChronicle.event("event", "chronicle.ev.prisoner", p.getGameProfile().getName(), WSLang.t("conquest.prisoner.short." + pending.key()));
        WaveSurvivorMod.LOGGER.info("[Conquête] Prisonnier libéré : {}.", pending);
    }

    // ─── Arrivée sur une île ───

    /**
     * L'équipe arrive sur une île : les effets de l'île précédente s'arrêtent, le rôle en attente s'applique.
     * Marchand et Éclaireur ont besoin d'une forteresse : sur une étape sans combat, ils attendent la suivante.
     */
    static void onArrive(MinecraftServer server, ConquestFortress f) {
        int id = ConquestMap.curId();
        if (id == arrivedNode) {   // même île (reprise après redémarrage) : effets conservés, marchand remis
            if (merchantHere && f != null) {
                ServerLevel l = server.getLevel(ConquestManager.DIM);
                if (l != null) ConquestRun.spawnPrisonerMerchant(l, f);
            }
            return;
        }
        arrivedNode = id;
        scoutHere = false;
        instructorHere = false;
        merchantHere = false;
        if (pending == null) return;
        Role r = pending;
        switch (r) {
            case MERCHANT -> {
                if (f == null || f.type == ConquestMap.Type.MERCHANT) return;   // étape, ou île Marchand (déjà 3 boutiques) : il attend la suivante
                ServerLevel l = server.getLevel(ConquestManager.DIM);
                if (l != null) ConquestRun.spawnPrisonerMerchant(l, f);
                merchantHere = true;
            }
            case SCOUT -> {
                if (f == null) return;
                scoutHere = true;
            }
            case INSTRUCTOR -> instructorHere = true;
            case BONESETTER -> {
                for (ServerPlayer m : ConquestEvents.team(server)) {
                    ConquestLives.addLife(m.getUUID());
                    m.level().playSound(null, m.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.5f, 1.3f);
                }
            }
        }
        pending = null;
        EventFeedPacket.toAll(server, WSLang.c("conquest.prisoner.arrive." + r.key()), "minecraft:emerald", EventFeedPacket.BLESSING, true);
    }

    // ─── Partie ───

    static void reset() {
        pending = null;
        scoutHere = false;
        instructorHere = false;
        merchantHere = false;
        arrivedNode = -1;
    }

    static CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("pending", pending == null ? "" : pending.name());
        t.putBoolean("scout", scoutHere);
        t.putBoolean("instructor", instructorHere);
        t.putBoolean("merchant", merchantHere);
        t.putInt("node", arrivedNode);
        return t;
    }

    static void load(CompoundTag t) {
        reset();
        if (t == null) return;
        try { pending = t.getString("pending").isEmpty() ? null : Role.valueOf(t.getString("pending")); } catch (IllegalArgumentException e) { pending = null; }
        scoutHere = t.getBoolean("scout");
        instructorHere = t.getBoolean("instructor");
        merchantHere = t.getBoolean("merchant");
        arrivedNode = t.contains("node") ? t.getInt("node") : -1;
    }

    /** Clé de texte de la note de carte (« le prisonnier vous attend… »), vide sans rôle en attente. */
    public static String mapNote() { return pending == null ? "" : "conquest.prisoner.map." + pending.key(); }
}
