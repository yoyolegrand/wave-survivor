package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 2.2 — Infos d'une de NOS barres de boss pour le client : nom de l'entité (pour reconnaître la barre propre d'un boss d'un autre mod),
 * traits (« ❄ Glacial »…) et mode (0 auto, 1 notre barre, 2 sa barre). Voir client/BossBarDedup.
 */
public class BossBarMetaPacket {

    public final UUID bar;
    public final String match, affix;
    public final int mode;

    public BossBarMetaPacket(UUID bar, String match, String affix, int mode) {
        this.bar = bar;
        this.match = match == null ? "" : match;
        this.affix = affix == null ? "" : affix;
        this.mode = mode;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeUUID(bar);
        b.writeUtf(match);
        b.writeUtf(affix);
        b.writeByte(mode);
    }

    public static BossBarMetaPacket decode(FriendlyByteBuf b) {
        return new BossBarMetaPacket(b.readUUID(), b.readUtf(), b.readUtf(), b.readByte());
    }

    public static void handle(BossBarMetaPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.BossBarDedup.put(p)));
        ctx.get().setPacketHandled(true);
    }

    // ─── Côté serveur : barres annoncées (renvoyées aux joueurs qui se connectent) ───

    private static final Map<UUID, BossBarMetaPacket> SENT = new ConcurrentHashMap<>();

    /** Mode d'un boss (« auto », « ours », « theirs »). */
    public static int mode(String s) {
        if (s == null) return 0;
        return switch (s.toLowerCase(java.util.Locale.ROOT)) { case "ours" -> 1; case "theirs" -> 2; default -> 0; };
    }

    /** Annonce une barre à tous les joueurs (nom de l'entité, traits, mode). */
    public static void announce(net.minecraft.server.MinecraftServer server, UUID bar, Entity e, String affix, int mode) {
        if (server == null || bar == null || e == null) return;
        BossBarMetaPacket p = new BossBarMetaPacket(bar, e.getDisplayName().getString(), affix == null ? "" : affix.trim(), mode);
        SENT.put(bar, p);
        NetworkHandler.CHANNEL.send(PacketDistributor.ALL.noArg(), p);
    }

    public static void forget(UUID bar) { if (bar != null) SENT.remove(bar); }

    public static void sendAll(ServerPlayer sp) {
        for (BossBarMetaPacket p : SENT.values()) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sp), p);
    }
}
