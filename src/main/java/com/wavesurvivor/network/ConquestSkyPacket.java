package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur → client (2.2) : ambiance du ciel de la Conquête (conquete, sanctuaire, maudite, warlord, orage, tresor, campement, pacte).
 * {@code instant} = sans fondu (arrivée dans la dimension).
 */
public class ConquestSkyPacket {

    public final String mood;
    public final boolean instant;

    public ConquestSkyPacket(String mood, boolean instant) {
        this.mood = mood;
        this.instant = instant;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeUtf(mood, 32);
        b.writeBoolean(instant);
    }

    public static ConquestSkyPacket decode(FriendlyByteBuf b) {
        return new ConquestSkyPacket(b.readUtf(32), b.readBoolean());
    }

    public static void handle(ConquestSkyPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.ConquestSkyEffects.receive(pkt.mood, pkt.instant)));
        ctx.get().setPacketHandled(true);
    }
}
