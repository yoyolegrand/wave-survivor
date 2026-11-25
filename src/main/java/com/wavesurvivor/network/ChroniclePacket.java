package com.wavesurvivor.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 2.2 — S→C : ouvre l'écran de la Chronique de fin de run ({@code data} = chronique figée, {@code index} = sa place parmi les
 * {@code count} gardées, 0 = la dernière). Voir {@link Request} pour la demande du client (bouton des Statistiques, flèches).
 */
public class ChroniclePacket {

    public final CompoundTag data;
    public final int index, count;

    public ChroniclePacket(CompoundTag data, int index, int count) {
        this.data = data;
        this.index = index;
        this.count = count;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeNbt(data);
        b.writeVarInt(index);
        b.writeVarInt(count);
    }

    public static ChroniclePacket decode(FriendlyByteBuf b) {
        CompoundTag t = b.readNbt();
        return new ChroniclePacket(t == null ? new CompoundTag() : t, b.readVarInt(), b.readVarInt());
    }

    public static void handle(ChroniclePacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.ChronicleScreen.open(pkt)));
        ctx.get().setPacketHandled(true);
    }

    /** C→S : « montre-moi la chronique n° index » (0 = la dernière). */
    public static class Request {
        public final int index;

        public Request(int index) { this.index = index; }

        public void encode(FriendlyByteBuf b) { b.writeVarInt(index); }

        public static Request decode(FriendlyByteBuf b) { return new Request(b.readVarInt()); }

        public static void handle(Request pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                var p = ctx.get().getSender();
                if (p != null && !com.wavesurvivor.horde.conquest.ConquestChronicle.open(p, Math.max(0, pkt.index)))
                    p.displayClientMessage(com.wavesurvivor.i18n.WSLang.c("chronicle.none"), true);
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
