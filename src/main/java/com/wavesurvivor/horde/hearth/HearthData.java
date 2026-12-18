package com.wavesurvivor.horde.hearth;

import com.wavesurvivor.horde.build.BuildingOwner;
import com.wavesurvivor.horde.economy.Treasury;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.3 — FOYERS ÉTABLIS (sauvegardés avec le monde, dans l'Overworld ; chaque foyer garde sa dimension) : Cœur, propriétaire,
 * invités, niveau, XP, réserve, réglages, trêve, historique des assauts, défenses posées dans la zone.
 */
public class HearthData extends SavedData {

    private static final String NAME = "wavesurvivor_hearths";

    /** Une défense du foyer (pour la reposer en mémoire au démarrage : les blocs, eux, sont déjà dans le monde). */
    public record DefRec(BlockPos pos, String kind, int level, String variant, String order) {}

    /** Un assaut passé (5b) : issue, invasion, vagues, gain ou perte. */
    public record Assault(long day, boolean won, String invasion, int waves, String result) {}

    public static final class Hearth {
        public UUID id;
        public String name = "";
        public UUID owner;
        public String ownerName = "";
        /** Invités : id → nom. */
        public final Map<UUID, String> guests = new LinkedHashMap<>();
        public String dim;
        public BlockPos core;
        public int level = 1;
        public int xp;
        public final Treasury reserve = new Treasury();
        public float coreHp = -1;
        /** Réglages. */
        public boolean onlyIfOnline = true, nightOnly = true, showZone = false;
        /** Trêve : dernier jour de trêve (inclus) ; jour où la prochaine trêve est possible. */
        public long truceUntil = -1, truceReady = -1;
        /** Village protégé : position de la cloche (null sinon) ; part d'émeraudes en attente (fraction). */
        public BlockPos villageBell;
        public double tradeFrac;
        /** Pillé (5b) : production arrêtée jusqu'au prochain « Tout réparer ». */
        public boolean pillaged;
        public final List<Assault> history = new ArrayList<>();
        /** 5b — PV des défenses du foyer (position → PV ; absent = pleins). 0 = hors service jusqu'à réparation. */
        public final Map<Long, Float> defHp = new LinkedHashMap<>();
        /** Difficulté du foyer : 0 Facile, 1 Normal, 2 Difficile. */
        public int difficulty = 1;
        /** 5c — Blocs posés par des joueurs dans la zone (depuis la fondation) : les seuls que les assaillants peuvent abîmer. */
        public final java.util.Set<Long> placed = new java.util.HashSet<>();
        /** 5c — Journal des blocs cassés pendant un assaut (position, état, données du bloc-entité) : restaurés ensuite. */
        public final List<CompoundTag> journal = new ArrayList<>();
        /** 6a — Pièges déclenchés (position, type) : restent « désarmés » jusqu'au réarmement. Réarmement automatique en fin d'assaut. */
        public final List<long[]> spentTraps = new ArrayList<>();
        public boolean autoRearm = false;
        /** 6b — Tour de guet niveau 3 : entrées de l'assaut annoncé (fixées à la rumeur, affichées sur le plan). */
        public final List<Long> plannedEntries = new ArrayList<>();
        /** 6c — Dernier jour de production ; bénédiction choisie à l'Autel (catégorie). */
        public long lastProdDay = -1;
        public String altarBlessing = "";
        /** 6d — Marché : jour des offres en cours et achats déjà faits sur chacune. */
        public long marketDay = -1;
        public int[] marketUses = new int[4];
        public final List<DefRec> defs = new ArrayList<>();

        public BuildingOwner buildingOwner() { return BuildingOwner.hearth(id); }

        public String siteId() { return "hearth:" + id; }

        public boolean isMember(UUID p) {
            return p != null && (p.equals(owner) || guests.containsKey(p) || (TEAM != null && TEAM.test(owner, p)));
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putString("name", name);
            t.putUUID("owner", owner);
            t.putString("ownerName", ownerName);
            ListTag gs = new ListTag();
            guests.forEach((u, n) -> {
                CompoundTag g = new CompoundTag();
                g.putUUID("id", u);
                g.putString("name", n);
                gs.add(g);
            });
            t.put("guests", gs);
            t.putString("dim", dim);
            t.putLong("core", core.asLong());
            t.putInt("level", level);
            t.putInt("xp", xp);
            t.put("reserve", reserve.toNbt());
            t.putFloat("coreHp", coreHp);
            t.putBoolean("onlyIfOnline", onlyIfOnline);
            t.putBoolean("nightOnly", nightOnly);
            t.putBoolean("showZone", showZone);
            t.putLong("truceUntil", truceUntil);
            t.putLong("truceReady", truceReady);
            if (villageBell != null) t.putLong("villageBell", villageBell.asLong());
            t.putDouble("tradeFrac", tradeFrac);
            t.putBoolean("pillaged", pillaged);
            ListTag hs = new ListTag();
            for (Assault a : history) {
                CompoundTag h = new CompoundTag();
                h.putLong("day", a.day());
                h.putBoolean("won", a.won());
                h.putString("invasion", a.invasion());
                h.putInt("waves", a.waves());
                h.putString("result", a.result());
                hs.add(h);
            }
            t.put("history", hs);
            ListTag ds = new ListTag();
            for (DefRec d : defs) {
                CompoundTag e = new CompoundTag();
                e.putLong("pos", d.pos().asLong());
                e.putString("kind", d.kind());
                e.putInt("level", d.level());
                e.putString("variant", d.variant());
                e.putString("order", d.order());
                ds.add(e);
            }
            t.put("defs", ds);
            CompoundTag hp = new CompoundTag();
            defHp.forEach((k, v) -> hp.putFloat(Long.toString(k), v));
            t.put("defHp", hp);
            t.putInt("difficulty", difficulty);
            long[] pl = new long[placed.size()];
            int i = 0;
            for (long v : placed) pl[i++] = v;
            t.putLongArray("placed", pl);
            ListTag jl = new ListTag();
            jl.addAll(journal);
            t.put("journal", jl);
            ListTag st = new ListTag();
            for (long[] s : spentTraps) {
                CompoundTag e = new CompoundTag();
                e.putLong("pos", s[0]);
                e.putInt("kind", (int) s[1]);
                st.add(e);
            }
            t.put("spentTraps", st);
            t.putBoolean("autoRearm", autoRearm);
            long[] pe = new long[plannedEntries.size()];
            for (int k = 0; k < pe.length; k++) pe[k] = plannedEntries.get(k);
            t.putLongArray("plannedEntries", pe);
            t.putLong("lastProdDay", lastProdDay);
            t.putString("altarBlessing", altarBlessing);
            t.putLong("marketDay", marketDay);
            t.putIntArray("marketUses", marketUses == null ? new int[4] : marketUses);
            return t;
        }

        static Hearth load(CompoundTag t) {
            Hearth h = new Hearth();
            h.id = t.getUUID("id");
            h.name = t.getString("name");
            h.owner = t.getUUID("owner");
            h.ownerName = t.getString("ownerName");
            ListTag gs = t.getList("guests", Tag.TAG_COMPOUND);
            for (int i = 0; i < gs.size(); i++) h.guests.put(gs.getCompound(i).getUUID("id"), gs.getCompound(i).getString("name"));
            h.dim = t.getString("dim");
            h.core = BlockPos.of(t.getLong("core"));
            h.level = Math.max(1, t.getInt("level"));
            h.xp = t.getInt("xp");
            h.reserve.fromNbt(t.getCompound("reserve"));
            h.coreHp = t.contains("coreHp") ? t.getFloat("coreHp") : -1;
            h.onlyIfOnline = !t.contains("onlyIfOnline") || t.getBoolean("onlyIfOnline");
            h.nightOnly = !t.contains("nightOnly") || t.getBoolean("nightOnly");
            h.showZone = t.getBoolean("showZone");
            h.truceUntil = t.contains("truceUntil") ? t.getLong("truceUntil") : -1;
            h.truceReady = t.contains("truceReady") ? t.getLong("truceReady") : -1;
            h.villageBell = t.contains("villageBell") ? BlockPos.of(t.getLong("villageBell")) : null;
            h.tradeFrac = t.getDouble("tradeFrac");
            h.pillaged = t.getBoolean("pillaged");
            ListTag hs = t.getList("history", Tag.TAG_COMPOUND);
            for (int i = 0; i < hs.size(); i++) {
                CompoundTag a = hs.getCompound(i);
                h.history.add(new Assault(a.getLong("day"), a.getBoolean("won"), a.getString("invasion"), a.getInt("waves"), a.getString("result")));
            }
            ListTag ds = t.getList("defs", Tag.TAG_COMPOUND);
            for (int i = 0; i < ds.size(); i++) {
                CompoundTag e = ds.getCompound(i);
                h.defs.add(new DefRec(BlockPos.of(e.getLong("pos")), e.getString("kind"), e.getInt("level"), e.getString("variant"), e.getString("order")));
            }
            CompoundTag hp = t.getCompound("defHp");
            for (String k : hp.getAllKeys()) {
                try { h.defHp.put(Long.parseLong(k), hp.getFloat(k)); } catch (NumberFormatException ignored) { }
            }
            h.difficulty = t.contains("difficulty") ? Math.max(0, Math.min(2, t.getInt("difficulty"))) : 1;
            for (long v : t.getLongArray("placed")) h.placed.add(v);
            ListTag jl = t.getList("journal", Tag.TAG_COMPOUND);
            for (int i = 0; i < jl.size(); i++) h.journal.add(jl.getCompound(i));
            ListTag st = t.getList("spentTraps", Tag.TAG_COMPOUND);
            for (int i = 0; i < st.size(); i++) h.spentTraps.add(new long[]{st.getCompound(i).getLong("pos"), st.getCompound(i).getInt("kind")});
            h.autoRearm = t.getBoolean("autoRearm");
            for (long v : t.getLongArray("plannedEntries")) h.plannedEntries.add(v);
            h.lastProdDay = t.contains("lastProdDay") ? t.getLong("lastProdDay") : -1;
            h.altarBlessing = t.getString("altarBlessing");
            h.marketDay = t.contains("marketDay") ? t.getLong("marketDay") : -1;
            int[] mu = t.getIntArray("marketUses");
            h.marketUses = mu.length >= 4 ? mu : new int[4];
            return h;
        }
    }

    public final Map<UUID, Hearth> hearths = new LinkedHashMap<>();

    /** 5c — Équipes d'un autre mod (FTB Teams) : (propriétaire, joueur) → même équipe ? null = pas de mod d'équipes. */
    public static java.util.function.BiPredicate<UUID, UUID> TEAM = null;

    public static HearthData get(MinecraftServer srv) {
        return srv.overworld().getDataStorage().computeIfAbsent(HearthData::load, HearthData::new, NAME);
    }

    public static HearthData load(CompoundTag t) {
        HearthData d = new HearthData();
        ListTag l = t.getList("hearths", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            try {
                Hearth h = Hearth.load(l.getCompound(i));
                d.hearths.put(h.id, h);
            } catch (Exception ignored) { }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        HearthService.snapshotDefs(this);   // défenses à jour (niveau, spécialisation, ordre)
        ListTag l = new ListTag();
        for (Hearth h : hearths.values()) l.add(h.save());
        t.put("hearths", l);
        return t;
    }
}
