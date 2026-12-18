package com.wavesurvivor.horde.threat;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 2.3 — LIEUX SUIVIS PAR LA MENACE (sauvegardés avec le monde, dans l'Overworld) : villages connus (cloche) pour l'instant,
 * points de réapparition et Cœurs des Foyers au Lot 5. Plus les avant-postes de pillards déjà comptés (une seule fois chacun).
 */
public class ThreatData extends SavedData {

    private static final String NAME = "wavesurvivor_threat";

    /** Un lieu suivi. */
    public static final class Site {
        public String id;
        /** village, hearth_light, hearth. */
        public String type = "village";
        public String dim;
        public BlockPos pos;
        /** Indice du nom (clé {@code threat.vname.<n>}). */
        public int name;
        public double threat;
        /** Jour de la rumeur (−1 = aucune) et dernier jour de sa fenêtre. */
        public long rumorDay = -1, windowEnd = -1;
        /** Invasion due, en attente d'un joueur (et de la nuit) ; jour où elle est devenue due. */
        public boolean pending;
        public long pendingSince = -1;
        /** Invasion choisie par une Lettre de défi (« » = tirage selon le biome) ; départ immédiat demandé. */
        public String pendingHorde = "";
        public boolean pendingNow;
        /** Jour de la dernière Lettre de défi (délai par village). */
        public long lastLetterDay = -1_000;
        public int won, lost;
        /** 2.3 — Foyers : nom affiché (nom du foyer, ou nom du joueur pour un foyer léger). */
        public String label = "";

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("type", type);
            t.putString("dim", dim);
            t.putLong("pos", pos.asLong());
            t.putInt("name", name);
            t.putDouble("threat", threat);
            t.putLong("rumorDay", rumorDay);
            t.putLong("windowEnd", windowEnd);
            t.putBoolean("pending", pending);
            t.putLong("pendingSince", pendingSince);
            t.putString("pendingHorde", pendingHorde);
            t.putBoolean("pendingNow", pendingNow);
            t.putLong("lastLetterDay", lastLetterDay);
            t.putInt("won", won);
            t.putInt("lost", lost);
            t.putString("label", label);
            return t;
        }

        static Site load(CompoundTag t) {
            Site s = new Site();
            s.id = t.getString("id");
            s.type = t.getString("type");
            s.dim = t.getString("dim");
            s.pos = BlockPos.of(t.getLong("pos"));
            s.name = t.getInt("name");
            s.threat = t.getDouble("threat");
            s.rumorDay = t.getLong("rumorDay");
            s.windowEnd = t.getLong("windowEnd");
            s.pending = t.getBoolean("pending");
            s.pendingSince = t.getLong("pendingSince");
            s.pendingHorde = t.getString("pendingHorde");
            s.pendingNow = t.getBoolean("pendingNow");
            s.lastLetterDay = t.contains("lastLetterDay") ? t.getLong("lastLetterDay") : -1_000;
            s.won = t.getInt("won");
            s.lost = t.getInt("lost");
            s.label = t.getString("label");
            return s;
        }
    }

    public final Map<String, Site> sites = new LinkedHashMap<>();
    /** Avant-postes : position de départ de la structure → pillards tués par des joueurs (−1 = déjà compté comme nettoyé). */
    public final Map<Long, Integer> outposts = new LinkedHashMap<>();
    /** Dernier jour de jeu traité. */
    public long lastDay = -1;

    public static ThreatData get(MinecraftServer srv) {
        return srv.overworld().getDataStorage().computeIfAbsent(ThreatData::load, ThreatData::new, NAME);
    }

    public static ThreatData load(CompoundTag t) {
        ThreatData d = new ThreatData();
        d.lastDay = t.contains("lastDay") ? t.getLong("lastDay") : -1;
        ListTag l = t.getList("sites", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            Site s = Site.load(l.getCompound(i));
            if (!s.id.isEmpty()) d.sites.put(s.id, s);
        }
        CompoundTag o = t.getCompound("outposts");
        for (String k : o.getAllKeys()) {
            try { d.outposts.put(Long.parseLong(k), o.getInt(k)); } catch (NumberFormatException ignored) { }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.putLong("lastDay", lastDay);
        ListTag l = new ListTag();
        for (Site s : sites.values()) l.add(s.save());
        t.put("sites", l);
        CompoundTag o = new CompoundTag();
        outposts.forEach((k, v) -> o.putInt(Long.toString(k), v));
        t.put("outposts", o);
        return t;
    }
}
