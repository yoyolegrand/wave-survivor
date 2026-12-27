package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 2.4 — Ermite de la montagne : fenêtre de dialogue (S→C), quête acceptée (C→S) et bannière d'annonce à l'équipe (S→C). */
public final class HermitPackets {

    private HermitPackets() {}

    /** États de la fenêtre : proposition, quête en cours, remplie, ratée, simple parole (aucune fiche de quête). */
    public static final int OFFER = 0, ACTIVE = 1, DONE = 2, FAILED = 3, TALK = 4;

    public static class Dialog {
        /** Faux = simple mise à jour : ignorée si le joueur n'a pas la fenêtre ouverte. */
        public final boolean open;
        public final int entity, state;
        /** Ce que dit l'ermite, puis la fiche : quête (icône), titre, objectif, avancement (vide = rien). */
        public final String speech, quest, title, goal, progress;
        public final int seals, rarity;
        /** Reliques retrouvées (un bit chacune), −1 = pas cette quête. */
        public final int relics;
        public final boolean team;

        public Dialog(boolean open, int entity, int state, String speech, String quest, String title, String goal, String progress, int seals, int rarity, int relics, boolean team) {
            this.open = open;
            this.entity = entity;
            this.state = state;
            this.speech = speech;
            this.quest = quest;
            this.title = title;
            this.goal = goal;
            this.progress = progress;
            this.seals = seals;
            this.rarity = rarity;
            this.relics = relics;
            this.team = team;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeBoolean(open);
            b.writeVarInt(entity);
            b.writeByte(state);
            b.writeUtf(speech, 1024);
            b.writeUtf(quest, 32);
            b.writeUtf(title, 256);
            b.writeUtf(goal, 512);
            b.writeUtf(progress, 256);
            b.writeVarInt(seals);
            b.writeByte(rarity);
            b.writeByte(relics);
            b.writeBoolean(team);
        }

        public static Dialog decode(FriendlyByteBuf b) {
            return new Dialog(b.readBoolean(), b.readVarInt(), b.readByte(), b.readUtf(1024), b.readUtf(32), b.readUtf(256), b.readUtf(512), b.readUtf(256),
                    b.readVarInt(), b.readByte(), b.readByte(), b.readBoolean());
        }

        public static void handle(Dialog pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.HermitScreen.receive(pkt)));
            ctx.get().setPacketHandled(true);
        }
    }

    /** Le joueur accepte la quête au nom de l'équipe (tout est revérifié côté serveur). */
    public static class Accept {
        public void encode(FriendlyByteBuf b) { }

        public static Accept decode(FriendlyByteBuf b) { return new Accept(); }

        public static void handle(Accept pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.conquest.ConquestHermit.acceptFrom(p);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** Bannière en haut de l'écran : {@code kind} = 0 acceptée (or), 1 remplie (vert), 2 manquée (rouge). */
    public static class Banner {
        public final int kind;
        public final String over, title, under;

        public Banner(int kind, String over, String title, String under) {
            this.kind = kind;
            this.over = over;
            this.title = title;
            this.under = under;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeByte(kind);
            b.writeUtf(over, 256);
            b.writeUtf(title, 256);
            b.writeUtf(under, 512);
        }

        public static Banner decode(FriendlyByteBuf b) { return new Banner(b.readByte(), b.readUtf(256), b.readUtf(256), b.readUtf(512)); }

        public static void handle(Banner pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.QuestBannerOverlay.push(pkt)));
            ctx.get().setPacketHandled(true);
        }
    }
}
