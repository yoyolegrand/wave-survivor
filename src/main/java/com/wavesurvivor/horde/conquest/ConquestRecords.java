package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — Classement de la Conquête (§8, sauvegardé avec le monde) : meilleures parties d'équipe. Score = forteresse la plus loin atteinte ;
 * à égalité, le plus de forteresses conquises, puis la partie la plus rapide. Le record de chaque joueur est aussi dans ses statistiques
 * (« conquest_best_fortress »). Commande : /ws conquest top.
 */
public class ConquestRecords extends SavedData {

    private static final String NAME = "wavesurvivor_conquest";

    /** Une partie : joueurs, forteresse atteinte, forteresses conquises, durée (ticks), encaissée (sinon game over). */
    public record Entry(String players, int fortress, int conquered, long ticks, boolean cashedOut) {}

    private final List<Entry> list = new ArrayList<>();

    public static ConquestRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ConquestRecords::load, ConquestRecords::new, NAME);
    }

    /** Ajoute une partie ; renvoie son rang (1 = record) ou −1 si elle n'entre pas dans le classement. */
    public int submit(Entry e, int topSize) {
        list.add(e);
        list.sort((a, b) -> a.fortress() != b.fortress() ? Integer.compare(b.fortress(), a.fortress())
                : a.conquered() != b.conquered() ? Integer.compare(b.conquered(), a.conquered()) : Long.compare(a.ticks(), b.ticks()));
        int rank = list.indexOf(e) + 1;
        while (list.size() > Math.max(1, topSize)) list.remove(list.size() - 1);
        if (rank > list.size()) rank = -1;
        setDirty();
        return rank;
    }

    public List<Entry> top() { return list; }

    /** /ws conquest top : le classement et le record de celui qui demande. */
    public static int show(CommandSourceStack src) {
        MinecraftServer srv = src.getServer();
        List<Entry> top = get(srv).top();
        if (top.isEmpty()) src.sendSuccess(() -> WSLang.c("conquest.top_none"), false);
        else {
            src.sendSuccess(() -> WSLang.c("conquest.top_head"), false);
            for (int i = 0; i < Math.min(10, top.size()); i++) {
                Entry e = top.get(i);
                int n = i + 1;
                src.sendSuccess(() -> WSLang.c("conquest.top_line", n, e.fortress(), e.conquered(),
                        com.wavesurvivor.horde.endless.Endless.formatTime(e.ticks()), WSLang.t(e.cashedOut() ? "conquest.top_cash" : "conquest.top_fall"), e.players()), false);
            }
        }
        if (src.getEntity() instanceof ServerPlayer p) {
            long best = com.wavesurvivor.horde.stats.PlayerStats.snapshotOf(p).getOrDefault("conquest_best_fortress", 0L);
            src.sendSuccess(() -> WSLang.c("conquest.top_mine", best), false);
        }
        return 1;
    }

    private static ConquestRecords load(CompoundTag t) {
        ConquestRecords r = new ConquestRecords();
        ListTag l = t.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag e = l.getCompound(i);
            r.list.add(new Entry(e.getString("players"), e.getInt("fortress"), e.getInt("conquered"), e.getLong("ticks"), e.getBoolean("cash")));
        }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (Entry e : list) {
            CompoundTag c = new CompoundTag();
            c.putString("players", e.players());
            c.putInt("fortress", e.fortress());
            c.putInt("conquered", e.conquered());
            c.putLong("ticks", e.ticks());
            c.putBoolean("cash", e.cashedOut());
            l.add(c);
        }
        t.put("entries", l);
        return t;
    }
}
