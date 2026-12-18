package com.wavesurvivor.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 2.3 — ÉCRAN « CONSTRUIRE » (Kingdom et Foyers) :
 * <ul>
 *   <li>{@link Open} (C→S) : ouvrir l'écran d'un contexte (« kingdom » ou « hearth:&lt;uuid&gt; ») ;</li>
 *   <li>{@link State} (S→C) : cartes, coûts, bâtiments posés (ouvre ou rafraîchit) ;</li>
 *   <li>{@link Action} (C→S) : acheter, choisir une défense à poser, déplacer, réparer, tout réparer, fiche, réarmer ;</li>
 *   <li>{@link StartPlace} (S→C) : l'hologramme de pose démarre ; {@link Place} / {@link Cancel} (C→S) ; {@link PlaceResult} (S→C).</li>
 * </ul>
 */
public final class BuildPackets {

    private BuildPackets() {}

    public static class Open {
        public final String ctx;
        public Open(String ctx) { this.ctx = ctx; }
        public void encode(FriendlyByteBuf b) { b.writeUtf(ctx, 64); }
        public static Open decode(FriendlyByteBuf b) { return new Open(b.readUtf(64)); }
        public static void handle(Open pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.build.BuildService.open(p, pkt.ctx);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class State {
        public final CompoundTag tag;
        public final boolean open;
        public State(CompoundTag tag, boolean open) { this.tag = tag; this.open = open; }
        public void encode(FriendlyByteBuf b) { b.writeNbt(tag); b.writeBoolean(open); }
        public static State decode(FriendlyByteBuf b) { return new State(b.readNbt(), b.readBoolean()); }
        public static void handle(State pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.wavesurvivor.client.BuildScreen.onState(pkt.tag, pkt.open)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Action {
        public final String ctx, action, arg;
        public final long pos;
        public Action(String ctx, String action, String arg, long pos) { this.ctx = ctx; this.action = action; this.arg = arg == null ? "" : arg; this.pos = pos; }
        public void encode(FriendlyByteBuf b) { b.writeUtf(ctx, 64); b.writeUtf(action, 32); b.writeUtf(arg, 64); b.writeLong(pos); }
        public static Action decode(FriendlyByteBuf b) { return new Action(b.readUtf(64), b.readUtf(32), b.readUtf(64), b.readLong()); }
        public static void handle(Action pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.build.BuildService.action(p, pkt.ctx, pkt.action, pkt.arg, pkt.pos);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class StartPlace {
        public final String ctx;
        public final int kind, radius, range;
        public final boolean move, circle;
        public final long center;
        public StartPlace(String ctx, int kind, boolean move, long center, int radius, boolean circle, int range) {
            this.ctx = ctx; this.kind = kind; this.move = move; this.center = center; this.radius = radius; this.circle = circle; this.range = range;
        }
        public void encode(FriendlyByteBuf b) {
            b.writeUtf(ctx, 64); b.writeVarInt(kind); b.writeBoolean(move); b.writeLong(center); b.writeVarInt(radius); b.writeBoolean(circle); b.writeVarInt(range);
        }
        public static StartPlace decode(FriendlyByteBuf b) {
            return new StartPlace(b.readUtf(64), b.readVarInt(), b.readBoolean(), b.readLong(), b.readVarInt(), b.readBoolean(), b.readVarInt());
        }
        public static void handle(StartPlace pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.wavesurvivor.client.BuildPlacement.start(pkt.ctx, pkt.kind, pkt.move, pkt.center, pkt.radius, pkt.circle, pkt.range)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Place {
        public final long pos;
        public Place(long pos) { this.pos = pos; }
        public void encode(FriendlyByteBuf b) { b.writeLong(pos); }
        public static Place decode(FriendlyByteBuf b) { return new Place(b.readLong()); }
        public static void handle(Place pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.build.BuildService.place(p, pkt.pos);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Cancel {
        public Cancel() {}
        public void encode(FriendlyByteBuf b) {}
        public static Cancel decode(FriendlyByteBuf b) { return new Cancel(); }
        public static void handle(Cancel pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.build.BuildService.cancel(p);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class PlaceResult {
        public final boolean ok;
        public PlaceResult(boolean ok) { this.ok = ok; }
        public void encode(FriendlyByteBuf b) { b.writeBoolean(ok); }
        public static PlaceResult decode(FriendlyByteBuf b) { return new PlaceResult(b.readBoolean()); }
        public static void handle(PlaceResult pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.wavesurvivor.client.BuildPlacement.onResult(pkt.ok)));
            ctx.get().setPacketHandled(true);
        }
    }
}
