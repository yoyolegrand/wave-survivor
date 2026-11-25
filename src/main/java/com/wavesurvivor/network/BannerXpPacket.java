package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 2.2 — S→C : expérience d'étendard gagnée pendant la partie (de {@code from} à {@code to}), animée à l'écran en fin de partie. */
public class BannerXpPacket {

    public final int banner, from, to;
    public final com.wavesurvivor.horde.conquest.BannerDesign design;   // étendard personnalisé du joueur

    public BannerXpPacket(int banner, int from, int to, com.wavesurvivor.horde.conquest.BannerDesign design) {
        this.banner = banner; this.from = from; this.to = to; this.design = design;
    }

    public void encode(FriendlyByteBuf b) { b.writeVarInt(banner); b.writeVarInt(from); b.writeVarInt(to); design.write(b); }

    public static BannerXpPacket decode(FriendlyByteBuf b) { return new BannerXpPacket(b.readVarInt(), b.readVarInt(), b.readVarInt(), com.wavesurvivor.horde.conquest.BannerDesign.read(b)); }

    public static void handle(BannerXpPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.BannerXpOverlay.show(pkt.banner, pkt.from, pkt.to, pkt.design)));
        ctx.get().setPacketHandled(true);
    }
}
