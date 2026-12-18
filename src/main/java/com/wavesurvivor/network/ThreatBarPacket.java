package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 2.3 — S→C : barre « Menace de <village> : 62 % » (quelques secondes en entrant, en continu au-dessus du seuil de rumeur). */
public class ThreatBarPacket {

    public final String name;
    public final int pct, seconds;
    public final boolean rumor, pending;

    public ThreatBarPacket(String name, int pct, boolean rumor, boolean pending, int seconds) {
        this.name = name;
        this.pct = pct;
        this.rumor = rumor;
        this.pending = pending;
        this.seconds = seconds;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeUtf(name, 128);
        b.writeVarInt(pct);
        b.writeBoolean(rumor);
        b.writeBoolean(pending);
        b.writeVarInt(seconds);
    }

    public static ThreatBarPacket decode(FriendlyByteBuf b) {
        return new ThreatBarPacket(b.readUtf(128), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readVarInt());
    }

    public static void handle(ThreatBarPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.ThreatBarOverlay.show(pkt.name, pkt.pct, pkt.rumor, pkt.pending, pkt.seconds)));
        ctx.get().setPacketHandled(true);
    }
}
