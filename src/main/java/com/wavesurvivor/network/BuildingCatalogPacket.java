package com.wavesurvivor.network;

import com.wavesurvivor.horde.build.BuildingCatalog;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 2.3 — S→C : catalogue des bâtiments résolu (prix réels du serveur), à la connexion et après /ws reload. */
public class BuildingCatalogPacket {

    private static final int MAX = 1 << 20;
    public final String json;

    public BuildingCatalogPacket(String json) {
        this.json = json;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(json, MAX);
    }

    public static BuildingCatalogPacket decode(FriendlyByteBuf buf) {
        return new BuildingCatalogPacket(buf.readUtf(MAX));
    }

    public static void handle(BuildingCatalogPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> BuildingCatalog.applyFromServer(pkt.json));
        ctx.get().setPacketHandled(true);
    }
}
