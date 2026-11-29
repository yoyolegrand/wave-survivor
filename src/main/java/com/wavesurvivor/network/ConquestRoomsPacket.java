package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 2.2 — Liste des variants de salles de la Conquête pour l'éditeur (onglet Conquête › Salles) : le client la demande ({@code request}),
 * le serveur répond avec {type, nom, sx, sz} de chaque variant enregistré dans config/wavesurvivor/conquest_rooms/.
 */
public class ConquestRoomsPacket {

    public final boolean request;
    public final List<String[]> rooms;

    public ConquestRoomsPacket(boolean request, List<String[]> rooms) {
        this.request = request;
        this.rooms = rooms;
    }

    public static ConquestRoomsPacket ask() { return new ConquestRoomsPacket(true, List.of()); }

    public void encode(FriendlyByteBuf b) {
        b.writeBoolean(request);
        b.writeVarInt(rooms.size());
        for (String[] r : rooms) for (int i = 0; i < 4; i++) b.writeUtf(r[i], 64);
    }

    public static ConquestRoomsPacket decode(FriendlyByteBuf b) {
        boolean req = b.readBoolean();
        int n = Math.min(512, b.readVarInt());
        List<String[]> rooms = new ArrayList<>();
        for (int i = 0; i < n; i++) rooms.add(new String[]{b.readUtf(64), b.readUtf(64), b.readUtf(64), b.readUtf(64)});
        return new ConquestRoomsPacket(req, rooms);
    }

    public static void handle(ConquestRoomsPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> {
            if (pkt.request) {
                ServerPlayer p = c.getSender();
                if (p == null || !p.hasPermissions(2)) return;
                NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                        new ConquestRoomsPacket(false, com.wavesurvivor.horde.conquest.ConquestRooms.listing()));
            } else {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.HordeEditorScreen.receiveRooms(pkt.rooms));
            }
        });
        c.setPacketHandled(true);
    }
}
