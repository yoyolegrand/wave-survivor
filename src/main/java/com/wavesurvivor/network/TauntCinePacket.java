package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 2.4 — S→C : provocation du Boss à l'arrivée sur une île de la Conquête. La caméra quitte le joueur et suit {@link #keys}
 * (départ et retour : les yeux du joueur, ajoutés par le client). Liste vide = arrêt immédiat.
 */
public class TauntCinePacket {

    /** Étape de caméra : instant (ticks), position, point regardé ; {@code cut} = changement de plan sec (pas de déplacement). */
    public record Key(int at, Vec3 pos, Vec3 look, boolean cut) {}

    public final int total, nameAt, quoteAt;
    public final List<Key> keys;
    public final Component name, sub, quote;

    public TauntCinePacket(int total, int nameAt, int quoteAt, List<Key> keys, Component name, Component sub, Component quote) {
        this.total = total; this.nameAt = nameAt; this.quoteAt = quoteAt; this.keys = keys;
        this.name = name; this.sub = sub; this.quote = quote;
    }

    public static TauntCinePacket stop() { return new TauntCinePacket(0, 0, 0, List.of(), Component.empty(), Component.empty(), Component.empty()); }

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(total); b.writeVarInt(nameAt); b.writeVarInt(quoteAt);
        b.writeVarInt(keys.size());
        for (Key k : keys) {
            b.writeVarInt(k.at);
            b.writeDouble(k.pos.x); b.writeDouble(k.pos.y); b.writeDouble(k.pos.z);
            b.writeDouble(k.look.x); b.writeDouble(k.look.y); b.writeDouble(k.look.z);
            b.writeBoolean(k.cut);
        }
        b.writeComponent(name); b.writeComponent(sub); b.writeComponent(quote);
    }

    public static TauntCinePacket decode(FriendlyByteBuf b) {
        int total = b.readVarInt(), nameAt = b.readVarInt(), quoteAt = b.readVarInt(), n = Math.min(32, b.readVarInt());
        List<Key> keys = new ArrayList<>();
        for (int i = 0; i < n; i++)
            keys.add(new Key(b.readVarInt(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                    new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readBoolean()));
        return new TauntCinePacket(total, nameAt, quoteAt, keys, b.readComponent(), b.readComponent(), b.readComponent());
    }

    public static void handle(TauntCinePacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.TauntCineClient.onPacket(pkt)));
        ctx.get().setPacketHandled(true);
    }
}
