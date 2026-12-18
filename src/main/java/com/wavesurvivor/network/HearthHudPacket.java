package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 2.3 — S→C : réserve du foyer dans lequel se trouve le joueur (panneau à droite de l'écran, comme le trésor du Kingdom). */
public class HearthHudPacket {

    public final String name;
    public final int[] vals;
    public final int cap;

    public HearthHudPacket(String name, int[] vals, int cap) {
        this.name = name;
        this.vals = vals;
        this.cap = cap;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeUtf(name, 64);
        b.writeVarIntArray(vals);
        b.writeVarInt(cap);
    }

    public static HearthHudPacket decode(FriendlyByteBuf b) { return new HearthHudPacket(b.readUtf(64), b.readVarIntArray(), b.readVarInt()); }

    public static void handle(HearthHudPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.TreasuryHud.showHearth(pkt.name, pkt.vals, pkt.cap)));
        ctx.get().setPacketHandled(true);
    }
}
