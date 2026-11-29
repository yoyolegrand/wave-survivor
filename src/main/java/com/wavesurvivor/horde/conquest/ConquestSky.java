package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.ConquestSkyPacket;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — Ambiance du ciel de la Conquête (docs/conquete/ciel) : le serveur la choisit selon l'île où se trouve l'équipe et l'étage en cours,
 * et l'envoie aux joueurs de la dimension ({@link ConquestSkyPacket}) : sans fondu à l'arrivée, avec fondu ensuite.
 * <ul>
 *   <li>île du Boss → warlord ; dernier étage (et sommet) d'une forteresse → orage ; rangée juste avant le Boss → warlord ;</li>
 *   <li>Sanctuaire → sanctuaire ; Maudite → maudite ; Trésor, Marchand → tresor ; Camp, Événement → campement ; Pacte → pacte ;</li>
 *   <li>sinon (combat, salle d'attente) → conquete.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestSky {

    private ConquestSky() {}

    private static final Map<UUID, String> SENT = new HashMap<>();

    /** Ambiance actuelle de la Conquête. */
    public static String mood() {
        if (!ConquestManager.active()) return "conquete";
        ConquestMap.Type t = ConquestMap.currentType();
        if (t == null) return "conquete";
        if (t == ConquestMap.Type.BOSS) return "warlord";
        if (!t.fortress()) return t == ConquestMap.Type.PACT ? "pacte" : "campement";
        // Dernier étage (ou sommet) de la forteresse de cette île : l'orage gronde
        ConquestFortress f = ConquestRun.fortress();
        if (f != null && ConquestMap.currentBuiltN() == f.n && ConquestRun.floorIndex() >= 0
                && ConquestRun.floorIndex() >= ConquestRun.floorCount() - 1) return "orage";
        if (ConquestMap.beforeBoss()) return "warlord";
        return switch (t) {
            case SANCTUARY -> "sanctuaire";
            case CURSED -> "maudite";
            case TREASURE, MERCHANT -> "tresor";
            default -> "conquete";
        };
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.getServer().getTickCount() % 10 != 0) return;
        Set<UUID> here = new HashSet<>();
        String m = null;
        for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
            if (!ConquestManager.inDim(p)) continue;
            if (m == null) m = mood();
            UUID id = p.getUUID();
            here.add(id);
            String old = SENT.get(id);
            if (m.equals(old)) continue;
            SENT.put(id, m);
            final String mood = m;
            NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ConquestSkyPacket(mood, old == null));   // arrivée : sans fondu
        }
        SENT.keySet().retainAll(here);   // sortis de la dimension : la prochaine arrivée sera sans fondu
    }
}
