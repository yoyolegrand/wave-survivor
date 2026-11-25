package com.wavesurvivor.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 2.2 — Salle forte : ouverture du mini-jeu de crochetage (S→C) et son résultat (C→S). */
public final class VaultPackets {

    private VaultPackets() {}

    public static class Open {
        public final BlockPos door;
        public final boolean lockpick;

        public Open(BlockPos door, boolean lockpick) { this.door = door; this.lockpick = lockpick; }

        public void encode(FriendlyByteBuf b) { b.writeBlockPos(door); b.writeBoolean(lockpick); }

        public static Open decode(FriendlyByteBuf b) { return new Open(b.readBlockPos(), b.readBoolean()); }

        public static void handle(Open pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.LockpickScreen.open(pkt.door, pkt.lockpick)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Result {
        public final BlockPos door;
        public final boolean ok;

        public Result(BlockPos door, boolean ok) { this.door = door; this.ok = ok; }

        public void encode(FriendlyByteBuf b) { b.writeBlockPos(door); b.writeBoolean(ok); }

        public static Result decode(FriendlyByteBuf b) { return new Result(b.readBlockPos(), b.readBoolean()); }

        public static void handle(Result pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.conquest.ConquestVault.result(p, pkt.door, pkt.ok);
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
