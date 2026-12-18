package com.wavesurvivor.horde.stats;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.Map;

/**
 * 2.3 — RECORDS PAR HORDE (fiche « Le mode ») : victoires, meilleur temps (victoire), meilleure vague / Assaut / forteresse,
 * durée moyenne réelle des parties. Clés de {@link PlayerStats} : {@code won_horde:<horde>} (existante), {@code best_time:<horde>}
 * (secondes, la plus petite), {@code best_wave:<horde>}, {@code time_sum:<horde>} et {@code time_n:<horde>}.
 */
public final class ModeRecords {

    private ModeRecords() {}

    public static final String BEST_TIME = "best_time:", BEST_WAVE = "best_wave:", TIME_SUM = "time_sum:", TIME_N = "time_n:";

    /**
     * Fin d'une partie (victoire ou défaite ; un arrêt manuel ne compte pas).
     * @param addWin vrai : compte aussi la victoire ({@code won_horde:}) — faux quand le mode le fait déjà lui-même
     */
    public static void end(Collection<ServerPlayer> players, String horde, boolean won, long ticks, int wave, boolean addWin) {
        if (horde == null || horde.isBlank() || players == null) return;
        long secs = Math.max(1, ticks / 20);
        for (ServerPlayer p : players) {
            if (p == null) continue;
            if (won && addWin) PlayerStats.add(p, PlayerStats.WON_PREFIX + horde, 1);
            if (won) PlayerStats.min(p, BEST_TIME + horde, secs);
            if (wave > 0) PlayerStats.max(p, BEST_WAVE + horde, wave);
            PlayerStats.add(p, TIME_SUM + horde, secs);
            PlayerStats.add(p, TIME_N + horde, 1);
        }
    }

    /** Tous les joueurs connectés (hordes classiques et Kingdom, comme les autres statistiques de fin de horde). */
    public static void endForAll(MinecraftServer srv, String horde, boolean won, long ticks, int wave, boolean addWin) {
        if (srv != null) end(srv.getPlayerList().getPlayers(), horde, won, ticks, wave, addWin);
    }

    /** Record du joueur pour une horde : « victoires;meilleur temps (s);meilleure vague;durée moyenne (s) » (0 = aucun). */
    public static String encode(ServerPlayer p, String horde) {
        if (p == null || horde == null) return "";
        Map<String, Long> s = PlayerStats.snapshotOf(p);
        long n = s.getOrDefault(TIME_N + horde, 0L);
        long avg = n > 0 ? s.getOrDefault(TIME_SUM + horde, 0L) / n : 0;
        return s.getOrDefault(PlayerStats.WON_PREFIX + horde, 0L) + ";" + s.getOrDefault(BEST_TIME + horde, 0L) + ";"
                + s.getOrDefault(BEST_WAVE + horde, 0L) + ";" + avg;
    }
}
