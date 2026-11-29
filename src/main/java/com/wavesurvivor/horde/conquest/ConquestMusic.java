package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.ConquestMusicPacket;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.2 — MUSIQUE DE LA CONQUÊTE (côté serveur) : chaque seconde, un « contexte » par joueur de la dimension (camp, forteresse du
 * thème, jardin, salle piégée, autel, boss, forteresse et combat du Seigneur de guerre) est envoyé au client, qui joue le morceau.
 * Mode « leader » (par défaut) : toute l'équipe entend la musique du joueur le plus avancé ; mode « player » : chacun la sienne.
 * Aucun coût notable dans les deux cas (un petit paquet seulement quand le contexte change ; la musique est jouée par le client).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestMusic {

    private ConquestMusic() {}

    private static final Map<UUID, String> SENT = new HashMap<>();

    /** Ordre d'avancement : camp < forteresse < lieux spéciaux < boss. */
    private static int rank(String ctx) {
        if (ctx.equals("camp")) return 0;
        if (ctx.equals("boss") || ctx.equals("warlord_boss")) return 3;
        if (ctx.equals("garden") || ctx.equals("trap") || ctx.equals("altar")) return 2;
        return 1;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getTickCount() % 20 != 0) return;
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        var cfg = ConquestRules.cfg();
        boolean on = cfg.musicEnabled;
        List<ServerPlayer> here = new ArrayList<>();
        if (l != null) for (ServerPlayer p : l.players()) if (!p.isSpectator() || ConquestManager.member(p.getUUID())) here.add(p);
        Map<UUID, String> want = new HashMap<>();
        if (on && !here.isEmpty()) {
            String leader = "camp";
            Map<UUID, String> own = new HashMap<>();
            for (ServerPlayer p : here) {
                String c = ConquestRun.musicContext(p);
                if (c == null) c = "camp";
                own.put(p.getUUID(), c);
                if (!p.isSpectator() && rank(c) > rank(leader)) leader = c;
            }
            boolean perPlayer = "player".equalsIgnoreCase(cfg.musicMode);
            for (ServerPlayer p : here) want.put(p.getUUID(), perPlayer ? own.get(p.getUUID()) : leader);
        }
        // Envoi seulement aux changements ; ceux qui sont partis (ou musique coupée) reçoivent l'arrêt
        for (var en : new HashMap<>(SENT).entrySet())
            if (!want.containsKey(en.getKey())) {
                SENT.remove(en.getKey());
                ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
                if (p != null) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ConquestMusicPacket(""));
            }
        for (var en : want.entrySet()) {
            if (en.getValue().equals(SENT.get(en.getKey()))) continue;
            SENT.put(en.getKey(), en.getValue());
            ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
            if (p != null) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ConquestMusicPacket(en.getValue()));
        }
    }
}
