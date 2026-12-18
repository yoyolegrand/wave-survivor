package com.wavesurvivor.compat;

import com.wavesurvivor.WaveSurvivorMod;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * 2.3 — COMPAT FTB TEAMS (facultative, sans dépendance de compilation) : deux joueurs de la même équipe FTB partagent leurs
 * foyers. Lu par réflexion sur l'API publique ({@code FTBTeamsAPI.api().getManager().arePlayersInSameTeam(a, b)}) ;
 * au moindre échec la compat se coupe (les invités du foyer restent la seule source de membres).
 */
public final class FtbTeamsCompat {

    private FtbTeamsCompat() {}

    private static Method api, manager, same;
    private static boolean broken = false;

    public static boolean sameTeam(UUID a, UUID b) {
        if (broken || a == null || b == null) return false;
        if (a.equals(b)) return true;
        try {
            if (same == null) {
                Class<?> apiCls = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI");
                api = apiCls.getMethod("api");
                manager = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI$API").getMethod("getManager");
                same = Class.forName("dev.ftb.mods.ftbteams.api.TeamManager").getMethod("arePlayersInSameTeam", UUID.class, UUID.class);
            }
            Object inst = api.invoke(null);
            Object mgr = manager.invoke(inst);
            return mgr != null && Boolean.TRUE.equals(same.invoke(mgr, a, b));
        } catch (Throwable t) {
            broken = true;
            WaveSurvivorMod.LOGGER.warn("[Foyers] FTB Teams présent mais illisible ({}) : équipes FTB ignorées, seuls les invités comptent.", t.toString());
            return false;
        }
    }
}
