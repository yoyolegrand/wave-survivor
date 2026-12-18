package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * 2.3 — FICHE « LE MODE » hors de l'autel (Codex, alerte d'invasion, {@code /ws modeinfo}) : la fiche est calculée par le client
 * depuis la config synchronisée ; seul le record du joueur vient du serveur.
 * <ul>
 *   <li>{@link Request} (C→S) : record du joueur pour une horde ;</li>
 *   <li>{@link Show} (S→C) : record, et ouverture de la fiche si {@code open}.</li>
 * </ul>
 */
public final class ModeInfoPackets {

    private ModeInfoPackets() {}

    /** Ouvre la fiche d'une horde chez le joueur (commande, lien cliquable). */
    public static void open(ServerPlayer p, String horde) {
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new Show(horde, com.wavesurvivor.horde.stats.ModeRecords.encode(p, horde), true));
    }

    public static class Request {
        public final String horde;

        public Request(String horde) { this.horde = horde; }

        public void encode(FriendlyByteBuf buf) { buf.writeUtf(horde); }

        public static Request decode(FriendlyByteBuf buf) { return new Request(buf.readUtf()); }

        public static void handle(Request pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                        new Show(pkt.horde, com.wavesurvivor.horde.stats.ModeRecords.encode(p, pkt.horde), false));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Show {
        public final String horde, record;
        public final boolean open;

        public Show(String horde, String record, boolean open) {
            this.horde = horde;
            this.record = record;
            this.open = open;
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(horde);
            buf.writeUtf(record);
            buf.writeBoolean(open);
        }

        public static Show decode(FriendlyByteBuf buf) { return new Show(buf.readUtf(), buf.readUtf(), buf.readBoolean()); }

        public static void handle(Show pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.wavesurvivor.client.ModeInfoScreen.onShow(pkt.horde, pkt.record, pkt.open)));
            ctx.get().setPacketHandled(true);
        }
    }
}
