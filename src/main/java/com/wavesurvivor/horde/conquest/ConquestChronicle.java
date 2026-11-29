package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.ChroniclePacket;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.*;

/**
 * 2.2 — Chronique de fin de run : journal de la partie (îles traversées, faits marquants, chiffres de chaque joueur), figé en fin de
 * partie (encaisser ou game over) et montré à chaque joueur sur un écran dédié. Les 5 dernières chroniques sont gardées par joueur
 * (/ws chronicle, bouton de l'écran des Statistiques). Journal sauvegardé avec la session de Conquête.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestChronicle {

    private ConquestChronicle() {}

    private static final int KEEP = 5, MAX_EVENTS = 300;

    /** Îles : {node, type, theme, n, boss, done}. */
    private static final ListTag ISLES = new ListTag();
    /** Faits : {t (secondes depuis le début), icon, key, args[]}. */
    private static final ListTag EVENTS = new ListTag();
    /** Chiffres par joueur (uuid → {name, banner, kills, elites, deaths, seals, pr}). */
    private static final Map<UUID, CompoundTag> STATS = new LinkedHashMap<>();
    private static String nemesisKiller = "";
    /** Chronique figée en fin de partie, en attente d'être remise à chaque joueur. */
    private static CompoundTag frozen;

    // ─── Journal ───

    /** Nouvelle partie (pas une reprise). */
    static void start() {
        ISLES.clear();
        EVENTS.clear();
        STATS.clear();
        nemesisKiller = "";
        frozen = null;
    }

    private static long secs() {
        MinecraftServer s = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        return s == null ? 0 : ConquestManager.elapsedTicks(s) / 20;
    }

    /** Fait marquant : icône (clé d'icône de la carte), clé de texte, arguments déjà résolus. */
    static void event(String icon, String key, Object... args) {
        if (EVENTS.size() >= MAX_EVENTS) return;
        CompoundTag t = new CompoundTag();
        t.putLong("t", secs());
        t.putString("icon", icon);
        t.putString("key", key);
        ListTag a = new ListTag();
        for (Object o : args) a.add(StringTag.valueOf(String.valueOf(o)));
        t.put("args", a);
        EVENTS.add(t);
    }

    /** L'équipe arrive sur une île (forteresse ou étape) ; une reprise sur la même île ne l'ajoute pas deux fois. */
    static void isle(int node, ConquestMap.Type type, String theme, int n) {
        if (!ISLES.isEmpty() && ISLES.getCompound(ISLES.size() - 1).getInt("node") == node) return;
        CompoundTag t = new CompoundTag();
        t.putInt("node", node);
        t.putString("type", type == null ? "combat" : type.key());
        t.putString("theme", theme == null ? "" : theme);
        t.putInt("n", n);
        ISLES.add(t);
    }

    private static CompoundTag lastIsle() { return ISLES.isEmpty() ? null : ISLES.getCompound(ISLES.size() - 1); }

    private static CompoundTag stats(ServerPlayer p) {
        CompoundTag t = STATS.computeIfAbsent(p.getUUID(), k -> new CompoundTag());
        t.putString("name", p.getGameProfile().getName());
        ConquestBanner b = ConquestStandards.bannerOf(p);
        if (b != null) t.putString("banner", b.id);
        return t;
    }

    /** PR gagnés hors butin (Némésis, pactes) : comptés dans la chronique. */
    static void pr(ServerPlayer p, int n) { if (n > 0) stats(p).putInt("pr", stats(p).getInt("pr") + n); }

    static void nemesisSlainBy(String name) { nemesisKiller = name == null ? "" : name; }

    // ─── Écoute ───

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (!ConquestManager.active() || e.getEntity().level().isClientSide()) return;
        LivingEntity le = e.getEntity();
        if (le instanceof ServerPlayer p) {
            if (!ConquestManager.member(p.getUUID()) || !ConquestManager.inDim(p)) return;
            CompoundTag s = stats(p);
            s.putInt("deaths", s.getInt("deaths") + 1);
            ConquestFortress f = ConquestRun.fortress();
            int fl = ConquestRun.currentFloor();
            event("life", "chronicle.ev.death", p.getGameProfile().getName(), f == null ? 0 : f.n, Math.max(1, fl + 1));
            return;
        }
        if (ConquestRun.isBoss(le.getUUID())) {   // boss du sommet : son nom sur l'île
            CompoundTag isle = lastIsle();
            String nm = le.getName().getString();
            if (isle != null) isle.putString("boss", nm);
            ConquestFortress f = ConquestRun.fortress();
            boolean warlord = f != null && f.type == ConquestMap.Type.BOSS;
            event(warlord ? "boss" : "conquered", warlord ? "chronicle.ev.warlord" : "chronicle.ev.boss", nm, f == null ? 0 : f.n);
        }
        if (!le.getPersistentData().getBoolean("ws_conquest_unit")) return;
        Entity who = com.wavesurvivor.horde.rewards.KillTracker.creditedKiller(le, e.getSource());
        if (who instanceof ServerPlayer p && ConquestManager.member(p.getUUID())) {
            CompoundTag s = stats(p);
            s.putInt("kills", s.getInt("kills") + 1);
            if (le.getPersistentData().getBoolean("ws_elite")) s.putInt("elites", s.getInt("elites") + 1);
        }
    }

    @SubscribeEvent
    public static void onPickup(PlayerEvent.ItemPickupEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ConquestManager.active() || !ConquestManager.member(p.getUUID())) return;
        var st = e.getStack();
        if (st.isEmpty() || !"wavesurvivor:conquest_seal".equals(BuiltInRegistries.ITEM.getKey(st.getItem()).toString())) return;
        CompoundTag s = stats(p);
        s.putInt("seals", s.getInt("seals") + st.getCount());
    }

    // ─── Fin de partie ───

    /** Fin de partie (encaisser ou game over) : la chronique est figée pour toute l'équipe. */
    static void freeze(MinecraftServer server, boolean cashedOut, int maxN, int conquered, long ticks) {
        CompoundTag c = new CompoundTag();
        c.putLong("date", System.currentTimeMillis());
        c.putBoolean("cashed", cashedOut);
        c.putInt("maxN", maxN);
        c.putInt("conquered", conquered);
        c.putLong("ticks", ticks);
        c.putString("difficulty", ConquestManager.difficultyId());
        c.putString("nemesisKiller", nemesisKiller);
        c.put("isles", ISLES.copy());
        c.put("events", EVENTS.copy());
        ListTag team = new ListTag();
        for (UUID id : ConquestManager.members()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            CompoundTag s = p != null ? stats(p) : STATS.get(id);
            if (s == null) continue;
            CompoundTag x = s.copy();
            x.putString("uuid", id.toString());
            team.add(x);
        }
        c.put("team", team);
        frozen = c;
    }

    /** Un joueur quitte la partie terminée : sa chronique (avec ses PR du butin) est rangée et lui est montrée à son retour. */
    static void deliver(ServerPlayer p, int lootPr) {
        if (frozen == null) return;
        CompoundTag c = frozen.copy();
        CompoundTag me = STATS.get(p.getUUID());
        c.putString("me", p.getUUID().toString());
        c.putInt("myPr", Math.max(0, lootPr) + (me == null ? 0 : me.getInt("pr")));
        Store.get(p.server).add(p.getUUID(), c);
        UUID id = p.getUUID();
        com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(p.server, 60, () -> {   // une fois revenu dans son monde
            ServerPlayer q = p.server.getPlayerList().getPlayer(id);
            if (q != null) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> q), new ChroniclePacket(c, 0, Store.get(q.server).count(id)));
        }, "conquest chronicle");
    }

    /** /ws chronicle [n] ou bouton des Statistiques : chronique n° {@code index} (0 = la dernière). */
    public static boolean open(ServerPlayer p, int index) {
        Store s = Store.get(p.server);
        CompoundTag c = s.at(p.getUUID(), index);
        if (c == null) return false;
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ChroniclePacket(c, index, s.count(p.getUUID())));
        return true;
    }

    /** Fin de partie : le journal s'efface (la chronique figée a été remise). */
    static void reset() {
        start();
    }

    // ─── Sauvegarde du journal (session) ───

    static CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.put("isles", ISLES.copy());
        t.put("events", EVENTS.copy());
        CompoundTag st = new CompoundTag();
        for (var en : STATS.entrySet()) st.put(en.getKey().toString(), en.getValue().copy());
        t.put("stats", st);
        t.putString("nemesisKiller", nemesisKiller);
        return t;
    }

    static void load(CompoundTag t) {
        start();
        if (t == null) return;
        for (Tag x : t.getList("isles", Tag.TAG_COMPOUND)) ISLES.add(x.copy());
        for (Tag x : t.getList("events", Tag.TAG_COMPOUND)) EVENTS.add(x.copy());
        CompoundTag st = t.getCompound("stats");
        for (String k : st.getAllKeys()) try { STATS.put(UUID.fromString(k), st.getCompound(k)); } catch (IllegalArgumentException ignored) { }
        nemesisKiller = t.getString("nemesisKiller");
    }

    // ─── Chroniques gardées (5 par joueur) ───

    static final class Store extends SavedData {
        private final CompoundTag data;

        private Store(CompoundTag d) { data = d; }

        static Store get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(t -> new Store(t.getCompound("players")), () -> new Store(new CompoundTag()),
                    "wavesurvivor_conquest_chronicles");
        }

        void add(UUID id, CompoundTag c) {
            ListTag l = data.getList(id.toString(), Tag.TAG_COMPOUND);
            l.add(0, c);
            while (l.size() > KEEP) l.remove(l.size() - 1);
            data.put(id.toString(), l);
            setDirty();
        }

        int count(UUID id) { return data.getList(id.toString(), Tag.TAG_COMPOUND).size(); }

        CompoundTag at(UUID id, int i) {
            ListTag l = data.getList(id.toString(), Tag.TAG_COMPOUND);
            return i < 0 || i >= l.size() ? null : l.getCompound(i);
        }

        @Override
        public CompoundTag save(CompoundTag t) {
            t.put("players", data);
            return t;
        }
    }
}
