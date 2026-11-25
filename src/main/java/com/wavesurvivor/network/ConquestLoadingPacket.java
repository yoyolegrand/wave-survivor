package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur → client (2.2) : écran de chargement entre deux îles de la Conquête (la forteresse suivante se pose, l'ancienne s'efface).
 * {@code progress} 0 … 1 ; {@code seconds} = décompte des 5 s ; {@code show = false} ferme l'écran.
 */
public class ConquestLoadingPacket {

    public final boolean show;
    public final float progress;
    public final int seconds;

    public ConquestLoadingPacket(boolean show, float progress, int seconds) {
        this.show = show;
        this.progress = progress;
        this.seconds = seconds;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeBoolean(show);
        b.writeFloat(progress);
        b.writeVarInt(seconds);
    }

    public static ConquestLoadingPacket decode(FriendlyByteBuf b) {
        return new ConquestLoadingPacket(b.readBoolean(), b.readFloat(), b.readVarInt());
    }

    public static void handle(ConquestLoadingPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.ConquestLoadingScreen.receive(pkt.show, pkt.progress, pkt.seconds)));
        ctx.get().setPacketHandled(true);
    }
}
