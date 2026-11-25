package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 2.2 — S→C : contexte musical de la Conquête (« camp », « fortress_frost », « boss »…) ; vide = arrêter la musique de la Conquête. */
public class ConquestMusicPacket {

    public final String ctx;

    public ConquestMusicPacket(String ctx) { this.ctx = ctx == null ? "" : ctx; }

    public void encode(FriendlyByteBuf b) { b.writeUtf(ctx, 64); }

    public static ConquestMusicPacket decode(FriendlyByteBuf b) { return new ConquestMusicPacket(b.readUtf(64)); }

    public static void handle(ConquestMusicPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.ConquestMusicClient.set(pkt.ctx)));
        ctx.get().setPacketHandled(true);
    }
}
