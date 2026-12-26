package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 2.2 — Encart permanent de la Conquête (à gauche de l'écran, au-dessus du fil d'événements) : où l'on est, l'objectif et sa jauge
 * (compteur {@code cur / max}), les vies (nombres : le client dessine les cœurs), le butin en PR. Envoyé chaque seconde dans la dimension ;
 * {@code show = false} le retire.
 */
public class ConquestHudPacket {

    public final boolean show;
    public final String title, objective;
    /** 0 = en cours (or), 1 = rempli (vert), 2 = boss / élite (rouge). */
    public final int state;
    /** Avancement de l'objectif : {@code cur} sur {@code max} (max = 0 : pas de compteur, jauge pleine). */
    public final int cur, max;
    public final int lives, maxLives, relief, loot;
    /** Joueur à terre (en attente d'être relevé). */
    public final boolean down;
    /** 2.4 — Quête de l'ermite : texte (vide = aucune) et état (0 en cours, 1 remplie, 2 ratée). */
    public final String quest;
    public final int questState;

    public ConquestHudPacket(boolean show, String title, String objective, int state, int cur, int max,
                             int lives, int maxLives, boolean down, int relief, int loot, String quest, int questState) {
        this.show = show;
        this.title = title;
        this.objective = objective;
        this.state = state;
        this.cur = cur;
        this.max = max;
        this.lives = lives;
        this.maxLives = maxLives;
        this.down = down;
        this.relief = relief;
        this.loot = loot;
        this.quest = quest;
        this.questState = questState;
    }

    public static ConquestHudPacket hide() { return new ConquestHudPacket(false, "", "", 0, 0, 0, 0, 0, false, 0, 0, "", 0); }

    /** Part remplie de la jauge (0 … 1). */
    public float progress() { return max <= 0 ? 1f : Math.max(0f, Math.min(1f, cur / (float) max)); }

    public void encode(FriendlyByteBuf b) {
        b.writeBoolean(show);
        b.writeUtf(title, 256);
        b.writeUtf(objective, 512);
        b.writeVarInt(state);
        b.writeVarInt(cur);
        b.writeVarInt(max);
        b.writeVarInt(lives);
        b.writeVarInt(maxLives);
        b.writeBoolean(down);
        b.writeVarInt(relief);
        b.writeVarInt(loot);
        b.writeUtf(quest, 256);
        b.writeVarInt(questState);
    }

    public static ConquestHudPacket decode(FriendlyByteBuf b) {
        return new ConquestHudPacket(b.readBoolean(), b.readUtf(256), b.readUtf(512), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readUtf(256), b.readVarInt());
    }

    public static void handle(ConquestHudPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.ConquestHud.receive(pkt)));
        ctx.get().setPacketHandled(true);
    }
}
