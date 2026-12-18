package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 2.3 — LETTRE DE DÉFI :
 * <ul>
 *   <li>{@link Offer} (S→C) : fiche « Le mode » de l'invasion tirée pour ce village, avec un bouton Confirmer ;</li>
 *   <li>{@link Confirm} (C→S) : le joueur confirme (tout est revérifié côté serveur).</li>
 * </ul>
 */
public final class ChallengePackets {

    private ChallengePackets() {}

    public static class Offer {
        public final String site, horde, record;

        public Offer(String site, String horde, String record) {
            this.site = site;
            this.horde = horde;
            this.record = record;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeUtf(site);
            b.writeUtf(horde);
            b.writeUtf(record);
        }

        public static Offer decode(FriendlyByteBuf b) { return new Offer(b.readUtf(), b.readUtf(), b.readUtf()); }

        public static void handle(Offer pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.wavesurvivor.client.ModeInfoScreen.openChallenge(pkt.horde, pkt.record, pkt.site)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Confirm {
        public final String site, horde;

        public Confirm(String site, String horde) {
            this.site = site;
            this.horde = horde;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeUtf(site);
            b.writeUtf(horde);
        }

        public static Confirm decode(FriendlyByteBuf b) { return new Confirm(b.readUtf(), b.readUtf()); }

        public static void handle(Confirm pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.threat.ThreatService.confirmLetter(p, pkt.site, pkt.horde);
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
