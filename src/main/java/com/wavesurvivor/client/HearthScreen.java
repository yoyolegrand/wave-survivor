package com.wavesurvivor.client;

import com.wavesurvivor.horde.kingdom.DefenseBlock;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.HearthPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 2.3 — ÉCRAN DU CŒUR DU FOYER (maquette docs/interface/foyers/2_coeur_vue_ensemble.png) : barre des ressources du royaume en
 * haut, onglets à gauche (Vue d'ensemble, Construire, Réserve, Garnison, Améliorations, Réglages). Tout l'état vient du serveur
 * ({@link HearthPackets.Sync}) ; chaque bouton envoie une action, revérifiée côté serveur.
 */
@OnlyIn(Dist.CLIENT)
public class HearthScreen extends Screen {

    private static final String[] TABS = {"overview", "build", "reserve", "garrison", "upgrades", "settings"};
    private static final String[] TAB_ICON = {"minecraft:map", "minecraft:iron_pickaxe", "minecraft:chest", "minecraft:iron_sword", "minecraft:experience_bottle", "minecraft:comparator"};
    private static final String[] KIND_ITEM = {"wavesurvivor:kingdom_archer_tower", "wavesurvivor:kingdom_mage_tower", "wavesurvivor:kingdom_repair_shrine",
            "wavesurvivor:kingdom_barracks", "wavesurvivor:kingdom_collector", "wavesurvivor:kingdom_workshop",
            "wavesurvivor:kingdom_ballista", "wavesurvivor:kingdom_mortar", "wavesurvivor:kingdom_flame_tower",
            "wavesurvivor:kingdom_watchtower", "wavesurvivor:kingdom_arcane_tower",
            "wavesurvivor:kingdom_infirmary", "wavesurvivor:kingdom_alarm_bell", "wavesurvivor:kingdom_garrison_banner", "wavesurvivor:kingdom_sawmill", "wavesurvivor:kingdom_quarry", "wavesurvivor:kingdom_mine", "wavesurvivor:kingdom_warehouse", "wavesurvivor:kingdom_market", "wavesurvivor:kingdom_recall_beacon", "wavesurvivor:kingdom_blessing_altar"};
    /** Portée affichée sur le plan, par type de défense (archers, mage, sanctuaire, caserne, Glaneur, atelier). */
    /** Portée dessinée sur le plan : seulement les bâtiments à zone d'effet (sanctuaire, guet, infirmerie, bannière), pas les tours. */
    private static final int[] KIND_RANGE = {0, 0, 16, 0, 0, 0, 0, 0, 0, 16, 0, 6, 0, 12, 0, 0, 0, 0, 0, 0, 0};
    /** Zoom du plan : 0 = toute la zone, 1 = ×2, 2 = ×4 (molette sur le plan, ou + / −). */
    private static int mapZoom = 0;
    private int mapX0, mapY0, mapS;
    private static int lastTab = 0;
    /** 6c — Marché : ressource donnée / reçue. */

    private CompoundTag t;
    private int tab = lastTab;
    private int L, T, W, H;
    private EditBox nameBox, guestBox;
    private record Hit(int x, int y, int w, int h, Runnable r) {}
    private final List<Hit> hits = new ArrayList<>();

    private HearthScreen(CompoundTag t) {
        super(Component.literal(WSLang.t("hearth.screen.title")));
        this.t = t;
        if (tab == 1) tab = 0;
    }

    /** Réponse du serveur : ouvre l'écran ou rafraîchit celui qui est ouvert. */
    public static void onSync(CompoundTag tag, boolean open) {
        Minecraft mc = Minecraft.getInstance();
        if (tag.getBoolean("openMarket")) {   // 6c : fiche du Marché › écran d'échange
            mc.setScreen(new MarketScreen(tag, false));
            return;
        }
        if (mc.screen instanceof MarketScreen m && m.same(tag)) { m.update(tag); return; }
        if (mc.screen instanceof HearthScreen s && s.t.getUUID("id").equals(tag.getUUID("id"))) {
            s.t = tag;
            if (open) s.rebuildWidgets();
            return;
        }
        if (open) mc.setScreen(new HearthScreen(tag));
    }

    /** Retour depuis le Marché : l'écran du Cœur, sur l'onglet Réserve. */
    public static void reopen(CompoundTag tag) {
        lastTab = 2;
        Minecraft.getInstance().setScreen(new HearthScreen(tag));
    }

    private UUID id() { return t.getUUID("id"); }

    private void act(String a, String arg, int n) {
        NetworkHandler.CHANNEL.sendToServer(new HearthPackets.Action(id(), a, arg, n));
    }

    // ─── Mise en page ───

    @Override
    protected void init() {
        W = Math.min(580, width - 16);
        H = Math.min(340, height - 16);
        L = (width - W) / 2;
        T = (height - H) / 2;
        nameBox = null;
        guestBox = null;
        if (tab == 5) {
            int x = cx() + 4, y = T + 52;
            if (t.getBoolean("isOwner")) {
                nameBox = new EditBox(font, x, y, 180, 16, Component.empty());
                nameBox.setMaxLength(32);
                nameBox.setValue(t.getString("name"));
                addRenderableWidget(nameBox);
                guestBox = new EditBox(font, x, T + H - 34, 140, 16, Component.empty());
                guestBox.setMaxLength(16);
                addRenderableWidget(guestBox);
            }
        }
    }

    private int cx() { return L + 132; }
    private int cw() { return L + W - 10 - cx(); }

    private boolean hover(int mx, int my, int x, int y, int w, int h) { return UiKit.in(mx, my, x, y, w, h); }

    /** Bouton dessiné + zone cliquable. */
    private void btn(GuiGraphics g, int mx, int my, int x, int y, int w, String label, boolean active, Runnable r) {
        boolean hv = active && hover(mx, my, x, y, w, 16);
        UiKit.button(g, font, x, y, w, 16, (active ? "" : "§8") + label, active ? 0xFF2A2218 : 0xFF1A1612, active ? UiKit.GOLD_D : 0xFF3A3228, hv);
        if (active) hits.add(new Hit(x, y, w, 16, r));
    }

    private static String pct(double v) { return String.format(Locale.ROOT, "%+.1f", v).replace('.', WSLang.t("hearth.decimal").charAt(0)); }

    // ─── Rendu ───

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        renderBackground(g);
        UiKit.frame(g, L, T, L + W, T + H, UiKit.GOLD_D, 0xF0120E0A, UiKit.GOLD);
        // En-tête : titre, ressources, fermer
        UiKit.item(g, "wavesurvivor:hearth_core", L + 10, T + 7, 14);
        String title = WSLang.t("hearth.screen.title").toUpperCase(Locale.ROOT) + " · " + t.getString("name");
        UiKit.cz(g, font, title, L + 30, T + 9, 10f, UiKit.GOLD, false);
        int[] res = t.getIntArray("reserve");
        int rx = L + W - 34;
        for (int i = res.length - 1; i >= 0; i--) {
            String s = String.valueOf(res[i]);
            rx -= font.width(s) + 20;
            ResourceStyle.amount(g, font, i, res[i], rx, T + 10, true);
        }
        btn(g, mx, my, L + W - 26, T + 6, 18, "§c✕", true, this::onClose);
        g.fill(L + 6, T + 26, L + W - 6, T + 27, 0xFF6A5028);
        // Onglets
        for (int i = 0; i < TABS.length; i++) {
            int ty = T + 34 + i * 26;
            boolean cur = i == tab, locked = false;
            boolean hv = hover(mx, my, L + 8, ty, 116, 22);
            g.fill(L + 8, ty, L + 124, ty + 22, cur ? 0xFF3A2C18 : hv ? 0xFF241C12 : 0xFF16120C);
            if (cur) g.fill(L + 8, ty, L + 10, ty + 22, UiKit.GOLD);
            UiKit.item(g, TAB_ICON[i], L + 14, ty + 4, 14);
            UiKit.cz(g, font, WSLang.t("hearth.tab." + TABS[i]), L + 33, ty + 7, 8f, locked ? 0xFF6A6460 : cur ? UiKit.GOLD : UiKit.INK, false);
            final int k = i;
            hits.add(new Hit(L + 8, ty, 116, 22, () -> {
                if (k == 1) { NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.BuildPackets.Open("hearth:" + id())); return; }   // 6a : écran Construire
                tab = lastTab = k;
                rebuildWidgets();
            }));
        }
        switch (tab) {
            case 0 -> overview(g, mx, my);
            case 1 -> build(g, mx, my);
            case 2 -> reserve(g, mx, my);
            case 3 -> garrison(g, mx, my);
            case 4 -> upgrades(g, mx, my);
            default -> settings(g, mx, my);
        }
        super.render(g, mx, my, pt);
    }

    private void section(GuiGraphics g, String key, int x, int y) {
        UiKit.cz(g, font, WSLang.t(key).toUpperCase(Locale.ROOT), x, y, 8.5f, UiKit.GOLD, false);
    }

    // ── Vue d'ensemble ──

    private void overview(GuiGraphics g, int mx, int my) {
        int x0 = cx(), y0 = T + 34;
        int ms = Math.min(cw() / 2 - 8, H - 110);
        // Plan vu de dessus
        g.fill(x0, y0, x0 + ms, y0 + ms, 0xFF22341E);
        g.renderOutline(x0, y0, ms, ms, UiKit.GOLD_D);
        mapX0 = x0; mapY0 = y0; mapS = ms;
        int r = t.getInt("radius");
        double sc = (ms / 2.0 - 6) / Math.max(1, r) * (1 << mapZoom);
        int mcx = x0 + ms / 2, mcy = y0 + ms / 2;
        g.enableScissor(x0 + 1, y0 + 1, x0 + ms - 1, y0 + ms - 1);
        circle(g, mcx, mcy, r * sc, 0xFFE9C25A);
        for (Tag e : t.getList("defs", Tag.TAG_COMPOUND)) {
            CompoundTag d = (CompoundTag) e;
            int kind = d.getInt("kind");
            int px = mcx + (int) Math.round(d.getInt("x") * sc), py = mcy + (int) Math.round(d.getInt("z") * sc);
            int range = KIND_RANGE[kind] + (kind == 1 && d.getInt("level") >= 2 ? 4 : 0);
            if (range > 0) circle(g, px, py, range * sc, kind == 2 ? 0x8060E080 : kind == 9 ? 0x80E8D06F : kind == 11 ? 0x80FF8080 : 0x80E86060);
            UiKit.item(g, KIND_ITEM[kind], px - 5, py - 5, 10);
            float hp = d.getFloat("hp"), max = Math.max(1f, d.getFloat("max"));
            if (hp <= 0) g.drawString(font, "§c✖", px - 3, py - 4, 0xFFFFFFFF, true);
            else if (hp < max - 0.5f) g.fill(px - 5, py + 6, px - 5 + (int) (10 * hp / max), py + 7, 0xFFE0A030);
        }
        g.fill(mcx - 3, mcy - 3, mcx + 3, mcy + 3, 0xFFFFC23A);
        for (Tag e : t.getList("entries", Tag.TAG_COMPOUND)) {   // 6b : entrées annoncées par la Tour de guet (niveau 3)
            CompoundTag en = (CompoundTag) e;
            int ex = mcx + (int) Math.round(en.getInt("x") * sc), ez = mcy + (int) Math.round(en.getInt("z") * sc);
            UiKit.diamond(g, ex, ez, 4, 0xFFE03030);
        }
        g.disableScissor();
        g.drawString(font, "§7" + WSLang.t("hearth.map.radius", r) + (mapZoom > 0 ? "  §8×" + (1 << mapZoom) : ""), x0 + 4, y0 + ms - 11, 0xFFFFFFFF, false);
        btn(g, mx, my, x0 + ms - 34, y0 + 3, 14, "+", mapZoom < 2, () -> mapZoom++);
        btn(g, mx, my, x0 + ms - 18, y0 + 3, 14, "−", mapZoom > 0, () -> mapZoom--);
        // Sous le plan : équipe, réglages, village
        int ty = y0 + ms + 6;
        StringBuilder team = new StringBuilder(t.getString("owner"));
        for (Tag e : t.getList("guests", Tag.TAG_COMPOUND)) team.append(", ").append(((CompoundTag) e).getString("name"));
        g.drawString(font, WSLang.t("hearth.team", team), x0, ty, 0xFFECE8DC, false);
        String when = WSLang.t(t.getBoolean("onlyIfOnline") ? "hearth.attacks.online" : "hearth.attacks.always") + ", "
                + WSLang.t(t.getBoolean("nightOnly") ? "hearth.attacks.night" : "hearth.attacks.anytime");
        g.drawString(font, "§8" + WSLang.t("hearth.attacks", when), x0, ty + 11, 0xFFFFFFFF, false);
        if (t.contains("village")) g.drawString(font, "§a" + WSLang.t("hearth.protects", t.getString("village")), x0, ty + 22, 0xFFFFFFFF, false);
        String core = WSLang.t("hearth.core_hp", Math.round(t.getFloat("coreHp")), Math.round(t.getFloat("coreMax")));
        g.drawString(font, (t.getBoolean("assault") ? "§c⚔ " + WSLang.t("hearth.assault_now") + " · " : t.getBoolean("pillaged") ? "§c" + WSLang.t("hearth.pillaged") + " · " : "§7") + core,
                x0, ty + 33, 0xFFFFFFFF, false);
        String dm = t.getString("damageMode");
        String dmg = t.getInt("journal") > 0 ? "§e" + WSLang.t("hearth.restoring", t.getInt("journal"))
                : "§8" + WSLang.t("hearth.damage." + ("none".equals(dm) || "real".equals(dm) ? dm : "restore"));
        g.drawString(font, dmg, x0, ty + 44, 0xFFFFFFFF, false);
        if (t.getBoolean("ftb")) g.drawString(font, "§8" + WSLang.t("hearth.ftb"), x0, ty + 55, 0xFFFFFFFF, false);
        // Colonne de droite
        int rx = x0 + ms + 12, rw = L + W - 10 - rx, y = y0;
        section(g, "hearth.sec.threat", rx, y);
        int threat = t.getInt("threat");
        y += 13;
        g.fill(rx, y, rx + rw, y + 7, 0xFF2A2018);
        g.fill(rx, y, rx + rw * Math.min(100, threat) / 100, y + 7, threat >= 75 ? 0xFFD8503A : threat >= 40 ? 0xFFE0A030 : 0xFF58C048);
        g.fill(rx + rw * 3 / 4, y - 1, rx + rw * 3 / 4 + 1, y + 8, 0xFFFFFFFF);
        y += 10;
        double gain = t.getDouble("gain"), base = t.getDouble("gainBase");
        String gl = WSLang.t("hearth.gain", pct(gain)) + (base - gain > 0.05 ? " " + WSLang.t("hearth.gain_reduced", pct(gain - base)) : "");
        g.drawString(font, "§7" + gl, rx, y, 0xFFFFFFFF, false);
        String tp = threat + " %";
        g.drawString(font, (threat >= 75 ? "§c" : "§f") + tp, rx + rw - font.width(tp), y, 0xFFFFFFFF, false);
        y += 13;
        int truce = t.getInt("truceLeft");
        if (t.getBoolean("pending") || t.getInt("rumor") >= 0 || truce > 0) {
            String msg = truce > 0 ? "§a" + WSLang.t("hearth.truce_active", truce)
                    : t.getBoolean("pending") ? "§c⚠ " + WSLang.t("hearth.pending") : "§c⚠ " + WSLang.t("hearth.rumor", Math.max(1, t.getInt("rumor")));
            List<net.minecraft.util.FormattedCharSequence> ls = font.split(Component.literal(msg), rw - 8);
            int bh = ls.size() * 10 + 6;
            g.fill(rx, y, rx + rw, y + bh, truce > 0 ? 0x3040A040 : 0x40A02020);
            g.renderOutline(rx, y, rw, bh, truce > 0 ? 0xFF40A040 : 0xFFC03A2A);
            for (int i = 0; i < ls.size(); i++) g.drawString(font, ls.get(i), rx + 4, y + 4 + i * 10, 0xFFFFFFFF, false);
            y += bh + 6;
        }
        if (t.contains("reveal")) {   // 6b : Tour de guet
            g.drawString(font, "§6" + WSLang.t("hearth.reveal", WSLang.t(t.getString("reveal"))), rx, y, 0xFFFFFFFF, false);
            y += 12;
        }
        section(g, "hearth.sec.production", rx, y);
        y += 12;
        ListTag prod = t.getList("production", Tag.TAG_COMPOUND);   // 6c : production par jour
        if (prod.isEmpty()) {
            g.drawString(font, "§8" + WSLang.t(t.getBoolean("pillaged") ? "hearth.production_pillaged" : "hearth.production_none"), rx, y, 0xFFFFFFFF, false);
            y += 10;
        }
        for (Tag e : prod) {
            int[] v = ((CompoundTag) e).getIntArray("v");
            ResourceStyle.amount(g, font, v[0], v[1], rx, y, true);
            String src = DefenseBlock.Kind.values()[Math.max(0, Math.min(DefenseBlock.Kind.values().length - 1, v[2]))].name().toLowerCase(Locale.ROOT);
            g.drawString(font, "§8" + WSLang.t("ui.shop.map.def." + src), rx + 70, y, 0xFFFFFFFF, false);
            y += 10;
        }
        g.drawString(font, "§7" + WSLang.t("hearth.reserve_cap", t.getInt("cap")), rx, y, 0xFFFFFFFF, false);
        y += 15;
        section(g, "hearth.sec.history", rx, y);
        y += 12;
        ListTag hs = t.getList("history", Tag.TAG_COMPOUND);
        if (hs.isEmpty()) {
            g.drawString(font, "§8" + WSLang.t("hearth.history_none"), rx, y, 0xFFFFFFFF, false);
            y += 10;
        }
        for (int i = Math.max(0, hs.size() - 3); i < hs.size(); i++) {
            CompoundTag a = hs.getCompound(i);
            g.drawString(font, (a.getBoolean("won") ? "§a" + WSLang.t("hearth.won") : "§c" + WSLang.t("hearth.lost")) + " §f" + WSLang.t(a.getString("invasion"))
                    + " · " + WSLang.t("hearth.waves", a.getInt("waves")), rx, y, 0xFFFFFFFF, false);
            String res = a.getString("result");
            g.drawString(font, res, rx + rw - font.width(res), y, 0xFFFF77FF, false);
            y += 10;
        }
        y += 5;
        int lvl = t.getInt("level");
        section(g, WSLang.t("hearth.sec.level", lvl), rx, y);
        y += 12;
        if (t.contains("nextXp")) {
            int xp = t.getInt("xp"), nx = Math.max(1, t.getInt("nextXp"));
            g.fill(rx, y, rx + rw, y + 5, 0xFF2A2018);
            g.fill(rx, y, rx + (int) (rw * Math.min(1.0, xp / (double) nx)), y + 5, UiKit.GOLD);
            y += 8;
            int[] n = t.getIntArray("next");
            for (var l : font.split(Component.literal("§7" + WSLang.t("hearth.xp_next", xp, nx, lvl + 1, n[0], n[1], n[2])), rw)) {
                g.drawString(font, l, rx, y, 0xFFFFFFFF, false);
                y += 10;
            }
        } else g.drawString(font, "§6" + WSLang.t("hearth.max_level"), rx, y, 0xFFFFFFFF, false);
        // Boutons
        int by = T + H - 24;
        int ready = t.getInt("truceReadyIn");
        btn(g, mx, my, rx, by, 104, truce > 0 ? WSLang.t("hearth.truce_btn_on") : ready > 0 ? WSLang.t("hearth.truce_btn_wait", ready) : WSLang.t("hearth.truce_btn"),
                truce == 0 && ready == 0, () -> act("truce", "", 0));
        btn(g, mx, my, rx + 108, by, 104, WSLang.t("hearth.repair_all"), true, () -> act("repair_all", "", 0));
        if (hasLetter()) btn(g, mx, my, rx + 216, by, Math.min(110, rw - 216), WSLang.t("hearth.letter_btn"), true, () -> act("letter", "", 0));
    }

    private boolean hasLetter() {
        if (minecraft == null || minecraft.player == null) return false;
        for (var st : minecraft.player.getInventory().items) if (st.is(com.wavesurvivor.registry.ModItems.CHALLENGE_LETTER.get())) return true;
        return false;
    }

    private void circle(GuiGraphics g, int cx, int cy, double r, int color) {
        int n = Math.max(24, (int) (r * 3));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            int x = cx + (int) Math.round(Math.cos(a) * r), y = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    // ── Construire (provisoire : l'écran Construire complet arrive au Lot 6) ──

    private void build(GuiGraphics g, int mx, int my) {
        int x = cx(), y = T + 34;
        int[] s = t.getIntArray("slots");
        section(g, "hearth.tab.build", x, y);
        String sl = WSLang.t("hearth.slots", s[0], s[1], s[2], s[3]);
        g.drawString(font, "§7" + sl, x + cw() - font.width(sl), y, 0xFFFFFFFF, false);
        y += 16;
        for (Tag e : t.getList("shop", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            int kind = c.getInt("kind");
            boolean locked = c.contains("locked");
            g.fill(x, y, x + cw(), y + 30, 0x30FFFFFF);
            UiKit.item(g, KIND_ITEM[kind], x + 4, y + 6, 18);
            String name = UiKit.stack(KIND_ITEM[kind]).getHoverName().getString();
            g.drawString(font, (locked ? "§7" : "§f") + name, x + 28, y + 4, 0xFFFFFFFF, false);
            g.drawString(font, "§8" + WSLang.t("kingdom.defense.desc." + DefenseBlock.Kind.values()[kind].name().toLowerCase(Locale.ROOT)).replaceAll("§.", ""), x + 28, y + 17, 0xFFFFFFFF, false);
            int[][] cost = costs(c.getList("cost", Tag.TAG_COMPOUND));
            int lw = 0;
            for (int[] cc : cost) lw += 19 + font.width(String.valueOf(cc[1])) + 6;
            int bx = x + cw() - 74;
            ResourceStyle.costLine(g, font, cost, bx - lw - 4, y + 4);
            if (locked) {
                String why = WSLang.t(c.getString("locked"), s[1], s[3]);
                if (font.width(why) > 120) why = font.plainSubstrByWidth(why, 116) + "…";
                g.drawString(font, "§c" + why, x + cw() - 4 - font.width(why), y + 18, 0xFFFFFFFF, false);
            } else {
                btn(g, mx, my, bx, y + 7, 70, WSLang.t("hearth.buy"), true, () -> act("buy", String.valueOf(kind), 0));
            }
            y += 33;
        }
        for (var l : font.split(Component.literal("§8" + WSLang.t("hearth.build_hint")), cw())) {
            g.drawString(font, l, x, y + 2, 0xFFFFFFFF, false);
            y += 10;
        }
    }

    private static int[][] costs(ListTag l) {
        int[][] out = new int[l.size()][];
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            out[i] = new int[]{c.getInt("r"), c.getInt("n"), c.getInt("have")};
        }
        return out;
    }

    // ── Réserve ──

    private void reserve(GuiGraphics g, int mx, int my) {
        int x = cx(), y = T + 34;
        section(g, "hearth.sec.reserve", x, y);
        String cap = WSLang.t("hearth.reserve_cap", t.getInt("cap"));
        g.drawString(font, "§7" + cap, x + cw() - font.width(cap), y, 0xFFFFFFFF, false);
        y += 14;
        int[] res = t.getIntArray("reserve");
        for (int i = 0; i < res.length; i++) {
            g.fill(x, y, x + cw(), y + 18, 0x24FFFFFF);
            UiKit.item(g, ResourceStyle.icon(i), x + 3, y + 2, 14);
            g.drawString(font, ResourceStyle.shortName(i), x + 22, y + 5, ResourceStyle.color(i), false);
            String n = res[i] + " / " + t.getInt("cap");
            g.drawString(font, "§f" + n, x + 110, y + 5, 0xFFFFFFFF, false);
            int bx = x + cw() - 3 * 46;
            final int ri = i;
            for (int k = 0; k < 3; k++) {
                int amt = k == 0 ? 1 : k == 1 ? 10 : 64;
                btn(g, mx, my, bx + k * 46, y + 1, 42, "−" + amt, res[i] > 0, () -> act("withdraw", String.valueOf(ri), amt));
            }
            y += 20;
        }
        g.drawString(font, "§8" + WSLang.t("hearth.withdraw_hint", (int) Math.round(t.getDouble("withdrawLoss"))), x, y + 1, 0xFFFFFFFF, false);
        if (t.contains("market")) {   // 6c : Marché › écran d'échange dédié
            y += 13;
            double rt = t.getDouble("marketRate");
            String rate = (rt == Math.floor(rt) ? String.valueOf((int) rt) : String.valueOf(rt).replace('.', ',')) + ":1";
            g.drawString(font, "§6" + WSLang.t("hearth.market", rate), x, y + 4, 0xFFFFFFFF, false);
            btn(g, mx, my, x + cw() - 110, y, 110, WSLang.t("market.open"), true, () -> Minecraft.getInstance().setScreen(new MarketScreen(t, true)));
            y += 6;
        }
        y += 16;
        section(g, "hearth.sec.deposit", x, y);
        ListTag dl = t.getList("deposit", Tag.TAG_COMPOUND);
        btn(g, mx, my, x + cw() - 110, y - 4, 110, WSLang.t("hearth.deposit_all"), !dl.isEmpty(), () -> act("deposit", "*", 0));
        y += 14;
        if (dl.isEmpty()) {
            for (var l : font.split(Component.literal("§8" + WSLang.t("hearth.deposit_none")), cw())) {
                g.drawString(font, l, x, y, 0xFFFFFFFF, false);
                y += 10;
            }
            return;
        }
        int bottom = T + H - 8;
        for (Tag e : dl) {
            if (y + 18 > bottom) break;
            CompoundTag c = (CompoundTag) e;
            int[] v = c.getIntArray("v");   // count, res, amount, per
            String item = c.getString("item");
            UiKit.item(g, item, x + 3, y + 1, 14);
            g.drawString(font, "§f×" + v[0] + " §7" + UiKit.stack(item).getHoverName().getString(), x + 22, y + 4, 0xFFFFFFFF, false);
            int gain = v[0] / Math.max(1, v[3]) * v[2];
            g.drawString(font, "§7→ ", x + 220, y + 4, 0xFFFFFFFF, false);
            ResourceStyle.amount(g, font, v[1], gain, x + 234, y + 4, true);
            btn(g, mx, my, x + cw() - 70, y, 70, WSLang.t("hearth.deposit"), gain > 0, () -> act("deposit", item, 0));
            y += 18;
        }
    }

    // ── Garnison ──

    private static final String[] ORDERS = {"hold", "monolith", "patrol", "follow"};

    private void garrison(GuiGraphics g, int mx, int my) {
        int x = cx(), y = T + 34;
        section(g, "hearth.tab.garrison", x, y);
        String cnt = WSLang.t("hearth.garrison_count", t.getInt("soldiers"), t.getInt("garrison"));
        g.drawString(font, "§7" + cnt, x + cw() - font.width(cnt), y, 0xFFFFFFFF, false);
        y += 16;
        ListTag bl = t.getList("barracks", Tag.TAG_COMPOUND);
        if (bl.isEmpty()) {
            for (var l : font.split(Component.literal("§7" + WSLang.t(t.getInt("garrison") > 0 ? "hearth.garrison_none" : "hearth.garrison_level")), cw())) {
                g.drawString(font, l, x, y, 0xFFFFFFFF, false);
                y += 10;
            }
            return;
        }
        for (Tag e : bl) {
            if (y + 40 > T + H - 8) break;
            CompoundTag b = (CompoundTag) e;
            g.fill(x, y, x + cw(), y + 38, 0x24FFFFFF);
            UiKit.item(g, KIND_ITEM[3], x + 4, y + 4, 16);
            String v = b.getString("variant");
            String title = WSLang.t("hearth.barracks_row", b.getInt("x"), b.getInt("z"), b.getInt("level")) + (v.isEmpty() ? "" : " · " + WSLang.t("kingdom.variant." + v).replaceAll("§.", ""));
            g.drawString(font, "§f" + title, x + 24, y + 4, 0xFFFFFFFF, false);
            String sol = WSLang.t("hearth.barracks_soldiers", b.getInt("soldiers"));
            g.drawString(font, "§7" + sol, x + cw() - 4 - font.width(sol), y + 4, 0xFFFFFFFF, false);
            String pos = b.getInt("x") + "," + b.getInt("y") + "," + b.getInt("z");
            int bw = (cw() - 28) / 4;
            for (int i = 0; i < ORDERS.length; i++) {
                boolean cur = ORDERS[i].equals(b.getString("order"));
                final int k = i;
                btn(g, mx, my, x + 24 + i * bw, y + 18, bw - 4, (cur ? "§e" : "") + WSLang.t("hearth.order." + ORDERS[i]), !cur, () -> act("order", pos, k));
            }
            y += 42;
        }
        g.drawString(font, "§8" + WSLang.t("hearth.garrison_hint"), x, Math.min(y + 2, T + H - 12), 0xFFFFFFFF, false);
    }

    // ── Améliorations ──

    private void upgrades(GuiGraphics g, int mx, int my) {
        int x = cx(), y = T + 34;
        int lvl = t.getInt("level"), max = t.getInt("maxLevel");
        section(g, "hearth.tab.upgrades", x, y);
        y += 16;
        String[] head = {WSLang.t("hearth.col.level"), WSLang.t("hearth.col.radius"), WSLang.t("hearth.col.defenses"), WSLang.t("hearth.col.garrison")};
        int[] cols = {x + 4, x + 70, x + 140, x + 230};
        for (int i = 0; i < head.length; i++) g.drawString(font, "§6" + head[i], cols[i], y, 0xFFFFFFFF, false);
        y += 12;
        g.drawString(font, (lvl >= 1 ? "§f" : "§7") + WSLang.t("hearth.cur_level", lvl), cols[0], y, 0xFFFFFFFF, false);
        int[] s = t.getIntArray("slots");
        g.drawString(font, "§f" + t.getInt("radius"), cols[1], y, 0xFFFFFFFF, false);
        g.drawString(font, "§f" + s[1], cols[2], y, 0xFFFFFFFF, false);
        g.drawString(font, "§f" + t.getInt("garrison"), cols[3], y, 0xFFFFFFFF, false);
        y += 22;
        if (lvl >= max || !t.contains("nextXp")) {
            g.drawString(font, "§6" + WSLang.t("hearth.max_level"), x, y, 0xFFFFFFFF, false);
            return;
        }
        int[] n = t.getIntArray("next");
        section(g, WSLang.t("hearth.next_level", lvl + 1), x, y);
        y += 14;
        g.drawString(font, "§7" + WSLang.t("hearth.next_gives", n[0], n[1], n[2]), x, y, 0xFFFFFFFF, false);
        y += 12;
        String unlock = WSLang.t("hearth.unlock." + (lvl + 1));
        for (var l : font.split(Component.literal("§7" + unlock), cw())) {
            g.drawString(font, l, x, y, 0xFFFFFFFF, false);
            y += 10;
        }
        y += 4;
        int xp = t.getInt("xp"), nx = t.getInt("nextXp");
        g.drawString(font, (xp >= nx ? "§a" : "§c") + WSLang.t("hearth.need_xp_line", xp, nx), x, y, 0xFFFFFFFF, false);
        y += 14;
        int[][] cost = costs(t.getList("nextCost", Tag.TAG_COMPOUND));
        g.drawString(font, "§7" + WSLang.t("kingdom.cost").replaceAll("§.", ""), x, y, 0xFFFFFFFF, false);
        ResourceStyle.costLine(g, font, cost, x + 50, y);
        y += 18;
        boolean afford = xp >= nx;
        for (int[] c : cost) if (c[2] < c[1]) afford = false;
        boolean creative = minecraft != null && minecraft.player != null && minecraft.player.isCreative();
        btn(g, mx, my, x, y, 180, WSLang.t("hearth.upgrade_btn", lvl + 1), afford || creative, () -> act("upgrade", "", 0));
    }

    // ── Réglages ──

    private void settings(GuiGraphics g, int mx, int my) {
        int x = cx(), y = T + 34;
        boolean owner = t.getBoolean("isOwner");
        section(g, "hearth.set.name", x, y);
        if (owner && nameBox != null) btn(g, mx, my, x + 190, y + 18, 80, WSLang.t("hearth.rename"), true, () -> act("rename", nameBox.getValue(), 0));
        else g.drawString(font, "§f" + t.getString("name"), x + 4, y + 22, 0xFFFFFFFF, false);
        y += 44;
        int diff = t.getInt("difficulty");
        btn(g, mx, my, x, y, 70, WSLang.t("hearth.diff." + diff), !t.getBoolean("assault"), () -> act("difficulty", "", 0));
        g.drawString(font, "§f" + WSLang.t("hearth.set.difficulty", t.getInt("waves")), x + 76, y + 4, 0xFFFFFFFF, false);
        toggle(g, mx, my, x, y + 20, "nightOnly", "hearth.set.night_only");
        toggle(g, mx, my, x, y + 40, "showZone", "hearth.set.show_zone");
        toggle(g, mx, my, x, y + 60, "autoRearm", "hearth.set.auto_rearm");
        y += 84;
        int truce = t.getInt("truceLeft"), ready = t.getInt("truceReadyIn");
        btn(g, mx, my, x, y, 150, truce > 0 ? WSLang.t("hearth.truce_btn_on") : ready > 0 ? WSLang.t("hearth.truce_btn_wait", ready) : WSLang.t("hearth.truce_btn"),
                truce == 0 && ready == 0, () -> act("truce", "", 0));
        g.drawString(font, "§8" + WSLang.t("hearth.truce_hint"), x + 156, y + 4, 0xFFFFFFFF, false);
        y += 26;
        section(g, "hearth.set.guests", x, y);
        y += 13;
        g.drawString(font, "§f" + t.getString("owner") + " §8(" + WSLang.t("hearth.owner") + ")", x + 4, y, 0xFFFFFFFF, false);
        y += 12;
        for (Tag e : t.getList("guests", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            g.drawString(font, "§f" + c.getString("name"), x + 4, y + 4, 0xFFFFFFFF, false);
            if (owner) {
                String gid = c.getUUID("id").toString();
                btn(g, mx, my, x + 160, y, 70, WSLang.t("hearth.guest_remove"), true, () -> act("guest_remove", gid, 0));
            }
            y += 18;
            if (y > T + H - 56) break;
        }
        if (owner && guestBox != null) {
            btn(g, mx, my, x + 146, T + H - 34, 90, WSLang.t("hearth.guest_add"), true, () -> {
                act("guest_add", guestBox.getValue(), 0);
                guestBox.setValue("");
            });
        } else if (!owner) {
            g.drawString(font, "§8" + WSLang.t("hearth.owner_only"), x, T + H - 30, 0xFFFFFFFF, false);
        }
    }

    private void toggle(GuiGraphics g, int mx, int my, int x, int y, String key, String label) {
        boolean on = t.getBoolean(key);
        btn(g, mx, my, x, y, 36, on ? "§a" + WSLang.t("hearth.on") : "§7" + WSLang.t("hearth.off"), true, () -> act("toggle", key, 0));
        g.drawString(font, "§f" + WSLang.t(label), x + 42, y + 4, 0xFFFFFFFF, false);
    }

    // ─── Entrées ───

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (super.mouseClicked(mx, my, btn)) return true;
        if (btn != 0) return false;
        for (Hit h : new ArrayList<>(hits)) {
            if (UiKit.in(mx, my, h.x, h.y, h.w, h.h)) {
                Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                h.r.run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == 0 && UiKit.in(mx, my, mapX0, mapY0, mapS, mapS)) {
            mapZoom = Math.max(0, Math.min(2, mapZoom + (delta > 0 ? 1 : -1)));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public void onClose() {
        act("close", "", 0);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
