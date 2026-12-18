package com.wavesurvivor.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * 2.3 — ÉCRAN DU CŒUR DU FOYER :
 * <ul>
 *   <li>{@link Sync} (S→C) : état complet du foyer (ouvre l'écran si {@code open}, sinon le rafraîchit) ;</li>
 *   <li>{@link Action} (C→S) : dépôt, retrait, achat, amélioration, trêve, réglages… (tout revérifié côté serveur).</li>
 * </ul>
 */
public final class HearthPackets {

    private HearthPackets() {}

    public static class Sync {
        public final CompoundTag tag;
        public final boolean open;

        public Sync(CompoundTag tag, boolean open) {
            this.tag = tag;
            this.open = open;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeNbt(tag);
            b.writeBoolean(open);
        }

        public static Sync decode(FriendlyByteBuf b) { return new Sync(b.readNbt(), b.readBoolean()); }

        public static void handle(Sync pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.wavesurvivor.client.HearthScreen.onSync(pkt.tag, pkt.open)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Action {
        public final UUID hearth;
        public final String action, arg;
        public final int n;

        public Action(UUID hearth, String action, String arg, int n) {
            this.hearth = hearth;
            this.action = action;
            this.arg = arg == null ? "" : arg;
            this.n = n;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeUUID(hearth);
            b.writeUtf(action, 32);
            b.writeUtf(arg, 128);
            b.writeVarInt(n);
        }

        public static Action decode(FriendlyByteBuf b) { return new Action(b.readUUID(), b.readUtf(32), b.readUtf(128), b.readVarInt()); }

        public static void handle(Action pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.hearth.HearthService.action(p, pkt.hearth, pkt.action, pkt.arg, pkt.n);
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
