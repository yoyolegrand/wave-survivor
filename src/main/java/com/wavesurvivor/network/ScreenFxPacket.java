package com.wavesurvivor.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/**
 * 2.2 — S→C : effet d'écran court. Flash coloré qui s'estompe ({@code flashColor} ARGB, 0 = aucun) et secousse de la caméra
 * ({@code shake} = force, 0 = aucune), pendant {@code ticks}.
 */
public class ScreenFxPacket {

    public final int flashColor, ticks;
    public final float shake;
    /** Icône animée à l'écran : 0 = aucune, 1 = cœur qui vole jusqu'aux vies du HUD. */
    public final int icon;

    public ScreenFxPacket(int flashColor, float shake, int ticks) { this(flashColor, shake, ticks, 0); }

    public ScreenFxPacket(int flashColor, float shake, int ticks, int icon) {
        this.flashColor = flashColor; this.shake = shake; this.ticks = ticks; this.icon = icon;
    }

    public void encode(FriendlyByteBuf b) { b.writeInt(flashColor); b.writeFloat(shake); b.writeVarInt(ticks); b.writeVarInt(icon); }

    public static ScreenFxPacket decode(FriendlyByteBuf b) { return new ScreenFxPacket(b.readInt(), b.readFloat(), b.readVarInt(), b.readVarInt()); }

    /** Fiole de vie : un cœur part du centre de l'écran et rejoint les vies du HUD. */
    public static void heart(ServerPlayer p) {
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ScreenFxPacket(0, 0, 0, 1));
    }

    public static void handle(ScreenFxPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.ScreenFxClient.onPacket(pkt)));
        ctx.get().setPacketHandled(true);
    }

    public static void send(ServerPlayer p, int flashColor, float shake, int ticks) {
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ScreenFxPacket(flashColor, shake, ticks));
    }

    /** Secousse pour les joueurs proches, plus forte près de la source (rien au-delà de {@code radius}). */
    public static void shakeNear(ServerLevel l, BlockPos at, double radius, float shake, int ticks) {
        for (ServerPlayer p : l.players()) {
            double d = Math.sqrt(p.distanceToSqr(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5));
            if (d > radius) continue;
            send(p, 0, (float) (shake * (1 - d / radius * 0.7)), ticks);
        }
    }
}
