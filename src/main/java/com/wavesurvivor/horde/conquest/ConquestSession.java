package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * 2.2 — Reprise de la Conquête après un redémarrage du serveur (étape 7), sauvegardée avec le monde.
 * <ul>
 *   <li>Point de reprise toutes les 30 s pendant la partie et à la fermeture du serveur : forteresse en cours (numéro, type, thème, plan,
 *       conquise ou non), carte, bonus et trophées, et pour chaque joueur son inventaire de Conquête (Curios compris), ses vies, ses
 *       bénédictions, son étendard et ses vies de relève.</li>
 *   <li>À la fermeture, chacun récupère son inventaire d'origine (sans conversion en PR). Après un plantage, c'est fait à la connexion,
 *       après avoir mis de côté son inventaire de Conquête dans la sauvegarde.</li>
 *   <li>Au retour : message « Reprendre » / « Abandonner ». Reprendre reconstruit la forteresse en cours (même plan) au début, ou au sommet
 *       si elle était déjà conquise. Abandonner convertit le butin de chacun en PR au taux du game over (payés à la prochaine connexion
 *       des absents).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public class ConquestSession extends SavedData {

    private static final String NAME = "wavesurvivor_conquest_session";

    /** Partie sauvegardée (vide = rien à reprendre). */
    CompoundTag data = new CompoundTag();
    /** PR à verser à la prochaine connexion (partie abandonnée ou finie sans le joueur). */
    CompoundTag pendingPr = new CompoundTag();

    public static ConquestSession get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ConquestSession::load, ConquestSession::new, NAME);
    }

    public boolean present() { return data.contains("horde"); }

    /** Données de la partie (copie). */
    CompoundTag copy() { return data.copy(); }

    void set(CompoundTag t) {
        data = t;
        setDirty();
    }

    void clear() {
        data = new CompoundTag();
        setDirty();
    }

    /** Données d'un joueur de la partie sauvegardée (null s'il n'en fait pas partie). */
    CompoundTag player(UUID id) {
        CompoundTag ps = data.getCompound("players");
        return ps.contains(id.toString()) ? ps.getCompound(id.toString()) : null;
    }

    /** Met à jour les données d'un joueur (connexion après un plantage : son inventaire de Conquête est le plus récent). */
    /** Ce joueur fait-il partie de la partie sauvegardée ? */
    public boolean isMember(UUID id) { return present() && player(id) != null; }

    void putPlayer(UUID id, CompoundTag t) {
        CompoundTag ps = data.getCompound("players");
        ps.put(id.toString(), t);
        data.put("players", ps);
        setDirty();
    }

    void addPending(UUID id, int pr) {
        if (pr <= 0) return;
        pendingPr.putInt(id.toString(), pendingPr.getInt(id.toString()) + pr);
        setDirty();
    }

    // ─── Abandon ───

    /**
     * Abandonne la partie sauvegardée : le butin de chacun est converti en PR au taux du game over (payés tout de suite aux joueurs connectés,
     * à la prochaine connexion pour les autres).
     */
    public static void abandon(MinecraftServer server) {
        ConquestSession s = get(server);
        if (!s.present()) return;
        CompoundTag d = s.copy();
        var h = WaveSurvivorMod.getConfig().findHorde(d.getString("horde"));
        var keep = ConquestRules.horde;
        ConquestRules.horde = h;
        try {
            payAll(server, s, d, ConquestRules.cfg().payGameOver);
        } finally {
            ConquestRules.horde = keep;
        }
        s.clear();
        WaveSurvivorMod.LOGGER.info("[Conquête] Partie sauvegardée abandonnée.");
    }

    /** Butin sauvegardé de chaque joueur → PR (bonus de fin compris), versés ou mis en attente. */
    static void payAll(MinecraftServer server, ConquestSession s, CompoundTag d, int pct) {
        CompoundTag bonus = d.getCompound("bonus");
        double mult = bonus.contains("prMult") ? bonus.getDouble("prMult") : 1.0;
        CompoundTag flat = bonus.getCompound("flat");
        CompoundTag ps = d.getCompound("players");
        for (String k : ps.getAllKeys()) {
            UUID id;
            try { id = UUID.fromString(k); } catch (IllegalArgumentException e) { continue; }
            int pr = worth(ps.getCompound(k), mult, flat.getDouble(k), pct);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) pay(p, pr);
            else s.addPending(id, pr);
        }
    }

    /** Valeur en PR du butin sauvegardé d'un joueur. */
    static int worth(CompoundTag pl, double mult, double flat, int pct) {
        double v = 0;
        for (Tag t : pl.getList("inv", Tag.TAG_COMPOUND)) v += ConquestLoot.value(ItemStack.of((CompoundTag) t));
        for (Tag t : pl.getList("relics", Tag.TAG_COMPOUND)) v += ConquestLoot.value(ItemStack.of((CompoundTag) t));
        for (Tag t : pl.getList("camp", Tag.TAG_COMPOUND)) v += ConquestLoot.value(ItemStack.of((CompoundTag) t));   // 2.3 : coffre du camp
        return (int) Math.max(0, Math.floor((v * ConquestLoot.prRatio() * mult + flat) * Math.max(0, pct) / 100.0));
    }

    private static void pay(ServerPlayer p, int pr) {
        if (pr <= 0) return;
        com.wavesurvivor.horde.renaissance.RenaissanceStore.addPoints(p, pr);
        p.sendSystemMessage(WSLang.c("conquest.session.paid", pr));
    }

    // ─── Connexion ───

    /** PR en attente versés ; une partie interrompue attend → boutons « Reprendre » / « Abandonner ». */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.getServer() == null) return;
        ConquestSession s = get(p.getServer());
        String k = p.getUUID().toString();
        if (s.pendingPr.contains(k)) {
            pay(p, s.pendingPr.getInt(k));
            s.pendingPr.remove(k);
            s.setDirty();
        }
        if (!s.present() || ConquestManager.active() || s.player(p.getUUID()) == null && !p.hasPermissions(2)) return;
        CompoundTag d = s.data;
        String where = WSLang.t(d.getBoolean("conqueredHere") ? "conquest.session.at_summit" : "conquest.session.at_start", d.getInt("n"));
        MutableComponent resume = Component.literal(WSLang.t("session.btn_resume")).withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wavesurvivor conquestresume"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(where))));
        MutableComponent abandon = Component.literal(WSLang.t("session.btn_abandon")).withStyle(st -> st.withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wavesurvivor conquestabandon"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(WSLang.t("conquest.session.hover_abandon")))));
        p.sendSystemMessage(WSLang.c("conquest.session.pending", d.getInt("conquered"), where));
        p.sendSystemMessage(Component.literal("   ").append(resume).append(Component.literal("   ")).append(abandon));
    }

    // ─── NBT ───

    private static ConquestSession load(CompoundTag t) {
        ConquestSession s = new ConquestSession();
        s.data = t.getCompound("data");
        s.pendingPr = t.getCompound("pending");
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("data", data);
        t.put("pending", pendingPr);
        return t;
    }

    static ListTag list(CompoundTag t, String k) { return t.getList(k, Tag.TAG_COMPOUND); }
}
