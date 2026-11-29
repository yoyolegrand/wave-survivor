package com.wavesurvivor.client;

import com.wavesurvivor.horde.kingdom.KingdomRoles;
import com.wavesurvivor.horde.kingdom.vocation.Vocations;
import com.wavesurvivor.horde.kingdom.vocation.VocationsConfig;
import com.wavesurvivor.horde.renaissance.Heritage;
import com.wavesurvivor.horde.renaissance.RenaissanceConfigData;
import com.wavesurvivor.horde.renaissance.RiftLegacy;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.RelicForgePacket;
import com.wavesurvivor.network.RenaissanceBuyPacket;
import com.wavesurvivor.network.RenaissanceSacrificePacket;
import com.wavesurvivor.network.RenaissanceShopEditPacket;
import com.wavesurvivor.network.RenaissanceStatePacket;
import com.wavesurvivor.network.VocationActionPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Autel de Renaissance — 2.2 : style « Atlas violet étoilé ». Panneau unique avec navigation verticale (Sacrifice, Boutique, Forge,
 * Héritage, Faille, Vocations), médaillon de rang toujours visible, ciel étoilé, encadré de détail à la place des infobulles et boutons
 * dessinés. Seul l'habillage change : la logique, les paquets et les règles restent les mêmes (toute la validation est refaite côté
 * serveur). Exception : les stats permanentes ne s'achètent plus que dans l'Héritage (colonne Corps).
 */
@OnlyIn(Dist.CLIENT)
public class RenaissanceScreen extends Screen {

    private static final int VIOLET = 0xFFD2AAFF, VIOLET_D = 0xFFA855F7, BG = 0xF5100A1A, HEAD = 0xFF1E122E;
    private static final int NAV_W = 100, CELL = 24;
    private static final String[] TAB_KEY = {"ui.sacrifice", "ui.boutique", "forge.tab", "heritage.tab", "rift.legacy.tab", "voc.ui.tab"};
    private static final String[] TAB_ICON = {"minecraft:bone", "minecraft:gold_ingot", "minecraft:iron_ingot", "minecraft:wheat_seeds",
            "wavesurvivor:rift_shard", "minecraft:enchanted_book"};
    private static final String[] TAB_HELP = {"sacrifice", "shop", "forge", "heritage", "rift", "vocations"};

    // État serveur
    private int tab;
    private int points;
    private Map<String, Integer> purchases = new HashMap<>();
    private boolean skillTreeAvailable;
    private boolean statsAvailable;
    private boolean editMode;
    private String pendingDelete;
    private RenaissanceConfigData cfg;

    // Sacrifice : slot → quantité / itemId attendu
    private final Map<Integer, Integer> selected = new HashMap<>();
    private final Map<Integer, String> selectedIds = new HashMap<>();
    private boolean confirmArmed = false;

    private int scroll = 0;
    private int L, T, W, H;
    /** Après un achat de stat depuis l'Héritage, le serveur répond « Boutique » : on reste sur l'onglet Héritage (3). */
    private int stickTab = -1;
    private boolean rebirthArmed = false;
    /** Forge : 0 = améliorer, 1 = fusionner, 2 = équipement (sans Curios), 3 = armure de la Faille. */
    private int forgeSub = 0;
    private String forgeSig = "";
    /** Vocations : métier ouvert (null = cartes des 9 métiers). */
    private KingdomRoles.Role vocRole;
    private boolean vocResetArmed;

    /** Zones cliquables du dernier rendu (boutons dessinés). */
    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();
    private List<Component> tooltip;
    /** Encadré de détail : titre, texte, bouton (libellé, style, action). */
    private String dTitle, dText, dBtn;
    private int dStyle;
    private Runnable dAction;

    public RenaissanceScreen(RenaissanceStatePacket pkt) {
        super(Component.literal(WSLang.t("ui.renaissance")));
        applyStateFields(pkt);
        this.editMode = pkt.editMode;
    }

    // ─── Sync serveur ───

    private void applyStateFields(RenaissanceStatePacket pkt) {
        this.tab = stickTab >= 0 && !pkt.open ? stickTab : (tab == 5 && !pkt.open ? 5 : pkt.tab);
        stickTab = -1;
        this.points = pkt.points;
        this.purchases = new HashMap<>(pkt.purchases);
        this.skillTreeAvailable = pkt.skillTreeAvailable;
        this.statsAvailable = pkt.statsAvailable;
        this.cfg = RenaissanceConfigData.fromJson(pkt.configJson);
        if (pkt.resetSelection) {
            selected.clear();
            selectedIds.clear();
            confirmArmed = false;
        }
    }

    public void applyState(RenaissanceStatePacket pkt) {
        applyStateFields(pkt);
        if (pkt.open) editMode = pkt.editMode;
        pendingDelete = null;
    }

    /** Config courante (utilisée par l'écran Configuration des raretés). */
    public RenaissanceConfigData config() { return cfg; }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        W = Math.min(592, width - 16);
        H = Math.min(336, height - 16);
        L = (width - W) / 2;
        T = (height - H) / 2;
        // Op : configuration des raretés de sacrifice (hors du panneau, comme avant)
        var mcPlayer = Minecraft.getInstance().player;
        if (mcPlayer != null && mcPlayer.hasPermissions(2)) {
            addRenderableWidget(Button.builder(Component.literal(WSLang.t("ui.configuration")),
                    b -> Minecraft.getInstance().setScreen(new RenaissanceRarityScreen(this, cfg))).bounds(width - 110, 10, 100, 18).build());
        }
    }

    void switchTab(int t) {
        tab = t;
        confirmArmed = false;
        rebirthArmed = false;
        scroll = 0;
        vocRole = null;
        if (t == 5) NetworkHandler.CHANNEL.sendToServer(new VocationActionPacket(VocationActionPacket.SYNC, "", ""));
    }

    private int CX() { return L + NAV_W + 14; }
    private int CW() { return L + W - 8 - CX(); }
    private int Y0() { return T + 64; }

    // ─── Outils de dessin ───

    private static final int B_PR = 0, B_GOLD = 1, B_OFF = 2, B_RED = 3;

    /** Bouton dessiné ; renvoie vrai si survolé. */
    private boolean btn(GuiGraphics g, int mx, int my, int x, int y, int w, int h, String label, int style, Runnable action) {
        boolean on = style != B_OFF && action != null;
        boolean hv = on && UiKit.in(mx, my, x, y, w, h);
        int fill = switch (style) { case B_PR -> 0xFF46226A; case B_GOLD -> 0xFF46340E; case B_RED -> 0xFF5A1A1A; default -> 0xFF1E1828; };
        int edge = switch (style) { case B_PR -> VIOLET; case B_GOLD -> UiKit.GOLD; case B_RED -> 0xFFE06050; default -> 0xFF463C5A; };
        String col = switch (style) { case B_GOLD -> "§e"; case B_OFF -> "§8"; default -> "§f"; };
        g.fill(x, y, x + w, y + h, hv ? brighten(fill) : fill);
        g.renderOutline(x, y, w, h, edge);
        String s = fit(label, w - 4);
        g.drawString(font, col + s, x + (w - font.width(s)) / 2, y + (h - 8) / 2, 0xFFFFFFFF, false);
        if (on) hits.add(new Hit(x, y, w, h, action));
        return hv;
    }

    private static int brighten(int c) { return (c & 0xFF000000) | (Math.min(255, ((c >> 16) & 255) + 22) << 16) | (Math.min(255, ((c >> 8) & 255) + 22) << 8) | Math.min(255, (c & 255) + 22); }

    private String fit(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        return font.plainSubstrByWidth(s, Math.max(0, maxW - font.width("…"))) + "…";
    }

    private static String clean(String s) { return s.replaceAll("§.", "").replaceAll("^[^\\p{L}\\p{N}]+", "").trim(); }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.floor(Math.sqrt(r * r - dy * dy + 0.5));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    /** Anneau (épaisseur t) sur la fraction {@code frac} du tour, depuis le haut, sens horaire. */
    private static void ring(GuiGraphics g, int cx, int cy, int r, int t, float frac, int color) {
        int steps = 180;
        for (int i = 0; i < steps * Math.max(0, Math.min(1, frac)); i++) {
            double a = -Math.PI / 2 + 2 * Math.PI * i / steps;
            for (int k = 0; k < t; k++) {
                int x = cx + (int) Math.round(Math.cos(a) * (r - k)), y = cy + (int) Math.round(Math.sin(a) * (r - k));
                g.fill(x, y, x + 1, y + 1, color);
            }
        }
    }

    /** Ciel étoilé : fond sombre et points fixes (graine stable). */
    private static void sky(GuiGraphics g, int x0, int y0, int x1, int y1, long seed) {
        g.fill(x0, y0, x1, y1, 0xFF0A0614);
        Random r = new Random(seed);
        int n = Math.max(10, (x1 - x0) * (y1 - y0) / 420);
        for (int i = 0; i < n; i++) {
            int x = x0 + r.nextInt(Math.max(1, x1 - x0)), y = y0 + r.nextInt(Math.max(1, y1 - y0));
            int b = 80 + r.nextInt(121);
            g.fill(x, y, x + 1, y + 1, 0xFF000000 | (b << 16) | ((int) (b * 0.9) << 8) | Math.min(255, b + 30));
        }
    }

    /** Nœud : 0 = acquis, 1 = prochain, 2 = verrouillé. */
    private static void node(GuiGraphics g, int cx, int cy, int state) {
        switch (state) {
            case 0 -> {
                disc(g, cx, cy, 6, 0x23A855F7);
                disc(g, cx, cy, 5, 0x46A855F7);
                disc(g, cx, cy, 3, VIOLET);
                disc(g, cx, cy, 2, 0xFFE8D6FF);
            }
            case 1 -> {
                disc(g, cx, cy, 5, UiKit.GOLD);
                disc(g, cx, cy, 4, 0xFF0A0614);
                disc(g, cx, cy, 2, UiKit.GOLD);
            }
            default -> {
                disc(g, cx, cy, 2, 0xFF544A6C);
                disc(g, cx, cy, 1, 0xFF2C263C);
            }
        }
    }

    private void subtitle(GuiGraphics g, String s, int x, int y, int w) {
        UiKit.cz(g, font, s, x, y, 9.5f, VIOLET, false);
        g.fill(x, y + 12, x + w, y + 13, 0xFF3C2C56);
    }

    /** Encadré de détail (en bas des onglets à constellation). */
    private void detail(GuiGraphics g, int mx, int my, int y) {
        int x = CX(), w = CW(), h = 34;
        boolean gold = dStyle == B_GOLD;
        g.fill(x, y, x + w, y + h, HEAD);
        g.renderOutline(x, y, w, h, gold ? UiKit.GOLD : VIOLET_D);
        g.fill(x, y, x + 2, y + h, gold ? UiKit.GOLD : VIOLET_D);
        if (dTitle == null) return;
        UiKit.cz(g, font, dTitle, x + 8, y + 5, 8.5f, gold ? UiKit.GOLD : VIOLET, false);
        int bw = dBtn == null ? 0 : Math.max(90, font.width(dBtn) + 12);
        g.drawString(font, "§f" + fit(dText == null ? "" : dText, w - 16 - bw), x + 8, y + 20, 0xFFFFFFFF, false);
        if (dBtn != null) btn(g, mx, my, x + w - bw - 6, y + 4, bw, 14, dBtn, dStyle, dAction);
    }

    private void setDetail(String title, String text, String button, int style, Runnable action) {
        dTitle = title;
        dText = text;
        dBtn = button;
        dStyle = style;
        dAction = action;
    }

    // ─── Rendu ───

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        hits.clear();
        tooltip = null;
        dTitle = null;
        UiKit.frame(g, L, T, L + W, T + H, VIOLET, BG, 0xFFF0DCFF);
        // En-tête
        g.fill(L + 4, T + 4, L + W - 4, T + 28, HEAD);
        g.fill(L + 4, T + 28, L + W - 4, T + 29, VIOLET_D);
        UiKit.item(g, "minecraft:nether_star", L + 10, T + 8, 16);
        UiKit.cz(g, font, WSLang.t("altar.renaissance.title"), L + 30, T + 10, 12f, VIOLET, false);
        String pr = points + " PR";
        int pw = font.width(pr) + 26, px = L + W - 30 - pw;
        g.fill(px, T + 8, px + pw, T + 23, 0xFF2C1442);
        g.renderOutline(px, T + 8, pw, 15, VIOLET_D);
        UiKit.item(g, "minecraft:experience_bottle", px + 3, T + 8, 14);
        g.drawString(font, "§d" + pr, px + 20, T + 12, 0xFFFFFFFF, false);
        int cx0 = L + W - 26;
        g.fill(cx0, T + 8, cx0 + 18, T + 23, UiKit.in(mx, my, cx0, T + 8, 18, 15) ? 0xFF4A2020 : 0xFF321818);
        g.renderOutline(cx0, T + 8, 18, 15, 0xFFA0463C);
        g.drawString(font, "✕", cx0 + 6, T + 12, 0xFFE07060, false);
        hits.add(new Hit(cx0, T + 8, 18, 15, this::onClose));
        renderNav(g, mx, my);
        // Titre et aide de l'onglet
        String title = vocRole != null && tab == 5 ? Vocations.roleName(vocRole) : clean(WSLang.t(TAB_KEY[tab]));
        UiKit.cz(g, font, title, CX(), T + 35, 12f, VIOLET, false);
        if (!(tab == 5 && vocRole != null)) g.drawString(font, "§7" + fit(WSLang.t("altar.help." + TAB_HELP[tab]), CW() - (tab == 3 ? 128 : 0)), CX(), T + 51, 0xFFFFFFFF, false);
        switch (tab) {
            case 0 -> renderSacrifice(g, mx, my);
            case 1 -> renderShop(g, mx, my);
            case 2 -> renderForge(g, mx, my);
            case 3 -> renderHeritage(g, mx, my);
            case 4 -> renderRift(g, mx, my);
            default -> renderVocations(g, mx, my);
        }
        super.render(g, mx, my, pt);
        if (tooltip != null && !tooltip.isEmpty()) g.renderComponentTooltip(font, tooltip, mx, my);
    }

    private void renderNav(GuiGraphics g, int mx, int my) {
        int x = L + 8;
        g.fill(x, T + 33, x + NAV_W, T + H - 8, 0xFF0C0814);
        for (int i = 0; i < TAB_KEY.length; i++) {
            int y = T + 37 + i * 24;
            boolean act = i == tab, hv = UiKit.in(mx, my, x, y, NAV_W, 22);
            if (act) { g.fill(x, y, x + NAV_W, y + 22, 0xFF3C1E5A); g.fill(x, y, x + 2, y + 22, VIOLET); }
            else if (hv) g.fill(x, y, x + NAV_W, y + 22, 0x22D2AAFF);
            UiKit.item(g, TAB_ICON[i], x + 6, y + 3, 16);
            UiKit.cz(g, font, clean(WSLang.t(TAB_KEY[i])), x + 26, y + 7, 8.5f, act ? 0xFFFFFFFF : 0xFFC8B8E0, false);
            final int t = i;
            hits.add(new Hit(x, y, NAV_W, 22, () -> switchTab(t)));
        }
        // Médaillon de rang
        int rank = Heritage.CLIENT_RANK, inv = Heritage.CLIENT_INVESTED;
        int cx = x + NAV_W / 2, cy = T + H - 76;
        boolean max = rank >= Heritage.MAX_RANK;
        int need = max ? 1 : Heritage.RANK_THRESHOLD[Math.min(4, rank)];
        ring(g, cx, cy, 22, 3, 1f, 0xFF3C2C56);
        ring(g, cx, cy, 22, 3, max ? 1f : Math.min(1f, inv / (float) need), VIOLET);
        disc(g, cx, cy, 17, UiKit.GOLD);
        disc(g, cx, cy, 16, 0xFF28143C);
        String r = rank <= 0 ? "0" : roman(rank);
        UiKit.czCenter(g, font, r, cx, cy - 6, 13f, UiKit.GOLD, false);
        String ttl = rank > 0 ? clean(WSLang.t(Heritage.titleKey(rank))) : "—";
        UiKit.czCenter(g, font, ttl, cx, cy + 27, 8.5f, UiKit.GOLD, false);
        String p = max ? WSLang.t("heritage.max_rank").replaceAll("§.", "") : Math.min(inv, need) + "/" + need + " PR";
        g.drawString(font, "§7" + fit(p, NAV_W - 4), cx - Math.min(font.width(p), NAV_W - 4) / 2, cy + 39, 0xFFFFFFFF, false);
    }

    private static String roman(int n) { return new String[]{"", "I", "II", "III", "IV", "V", "VI"}[Math.max(0, Math.min(6, n))]; }

    // ─── Sacrifice ───

    private List<ItemStack> inv() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? mc.player.getInventory().items : List.of();
    }

    private static String idOf(ItemStack st) {
        ResourceLocation k = BuiltInRegistries.ITEM.getKey(st.getItem());
        return k != null ? k.toString() : "";
    }

    private int gridX() { return CX(); }
    private int gridY() { return Y0() + 2; }

    /** Slot inventaire sous la souris (3 rangées 9..35 puis barre rapide 0..8 décalée de 6 px), -1 sinon. */
    private int slotAt(double mx, double my) {
        int gx = gridX(), gy = gridY();
        for (int row = 0; row < 4; row++) {
            int ry = gy + row * CELL + (row == 3 ? 6 : 0);
            for (int col = 0; col < 9; col++) {
                int rx = gx + col * CELL;
                if (mx >= rx && mx < rx + CELL - 1 && my >= ry && my < ry + CELL - 1) return row == 3 ? col : 9 + row * 9 + col;
            }
        }
        return -1;
    }

    private Map<RenaissanceConfigData.Rarity, Integer> byRarity() {
        Map<RenaissanceConfigData.Rarity, Integer> m = new LinkedHashMap<>();
        List<ItemStack> items = inv();
        for (Map.Entry<Integer, Integer> e : selected.entrySet()) {
            if (e.getKey() >= items.size()) continue;
            RenaissanceConfigData.Rarity r = cfg.rarityOf(items.get(e.getKey()));
            if (r != null) m.merge(r, e.getValue(), Integer::sum);
        }
        return m;
    }

    private int selectionValue() {
        int total = 0;
        for (var e : byRarity().entrySet()) total += e.getKey().pointsFor(e.getValue());
        return total;
    }

    private void selectAll() {
        List<ItemStack> items = inv();
        for (int slot = 0; slot < items.size() && slot < 36; slot++) {
            ItemStack st = items.get(slot);
            if (cfg.rarityOf(st) != null) { selected.put(slot, st.getCount()); selectedIds.put(slot, idOf(st)); }
        }
        confirmArmed = false;
    }

    private void onSacrificeClick() {
        if (selectionValue() <= 0) return;
        if (!confirmArmed) { confirmArmed = true; return; }
        List<RenaissanceSacrificePacket.Entry> list = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : selected.entrySet()) list.add(new RenaissanceSacrificePacket.Entry(e.getKey(), e.getValue(), selectedIds.get(e.getKey())));
        NetworkHandler.CHANNEL.sendToServer(new RenaissanceSacrificePacket(list));
        confirmArmed = false;
    }

    private void renderSacrifice(GuiGraphics g, int mx, int my) {
        List<ItemStack> items = inv();
        int gx = gridX(), gy = gridY(), hovered = slotAt(mx, my);
        g.fill(gx - 3, gy - 3, gx + 9 * CELL + 2, gy + 4 * CELL + 8, 0xFF120A1E);
        g.renderOutline(gx - 3, gy - 3, 9 * CELL + 5, 4 * CELL + 11, 0xFF3C2C56);
        for (int row = 0; row < 4; row++) {
            int ry = gy + row * CELL + (row == 3 ? 6 : 0);
            for (int col = 0; col < 9; col++) {
                int slot = row == 3 ? col : 9 + row * 9 + col, rx = gx + col * CELL;
                ItemStack st = slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
                RenaissanceConfigData.Rarity r = st.isEmpty() ? null : cfg.rarityOf(st);
                int sel = selected.getOrDefault(slot, 0);
                g.fill(rx, ry, rx + CELL - 1, ry + CELL - 1, sel > 0 ? 0xFF461E6E : 0xFF1A1226);
                g.renderOutline(rx, ry, CELL - 1, CELL - 1, r != null ? r.argb() : 0xFF2A2236);
                if (sel > 0) g.renderOutline(rx - 1, ry - 1, CELL + 1, CELL + 1, VIOLET);
                if (st.isEmpty()) continue;
                g.renderItem(st, rx + 3, ry + 3);
                g.renderItemDecorations(font, st, rx + 3, ry + 3, sel > 0 ? "§d" + sel + (sel < st.getCount() ? "/" + st.getCount() : "") : null);
                if (r == null) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 300);
                    g.fill(rx, ry, rx + CELL - 1, ry + CELL - 1, 0x96080410);
                    g.pose().popPose();
                }
                if (slot == hovered) {
                    tooltip = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), st));
                    if (r != null) {
                        tooltip.add(Component.literal(""));
                        tooltip.add(Component.literal(r.chatColor() + WSLang.t(r.name) + " §7→ §d" + r.rateLabel()));
                        tooltip.add(Component.literal(WSLang.t("ui.clic_gauche_tout_rien_clic_droit_1_shift")));
                    } else tooltip.add(Component.literal(WSLang.t("ui.non_sacrifiable")));
                }
            }
        }
        // Légende
        int ly = gy + 4 * CELL + 12, lx = gx;
        for (RenaissanceConfigData.Rarity r : cfg.raritiesConfig) {
            String n = WSLang.t(r.name);
            g.renderOutline(lx, ly + 1, 6, 6, r.argb());
            g.drawString(font, "§7" + n, lx + 8, ly, 0xFFFFFFFF, false);
            lx += font.width(n) + 16;
        }
        g.drawString(font, "§8" + WSLang.t("altar.legend_dim"), gx, ly + 12, 0xFFFFFFFF, false);
        g.drawString(font, "§8" + fit(WSLang.t("ui.armure_et_main_secondaire_ne_sont_jamais").replaceAll("§.", ""), 9 * CELL + 10), gx, ly + 22, 0xFFFFFFFF, false);
        // Offrande
        int ox = gx + 9 * CELL + 12, ow = L + W - 8 - ox, oy = Y0(), oh = T + H - 10 - oy;
        g.fill(ox, oy, ox + ow, oy + oh, 0xFF140C22);
        g.renderOutline(ox, oy, ow, oh, 0xFF3C2C56);
        UiKit.cz(g, font, WSLang.t("altar.offering"), ox + 8, oy + 7, 9.5f, VIOLET, false);
        int y = oy + 22, total = 0;
        var br = byRarity();
        for (var e : br.entrySet()) {
            RenaissanceConfigData.Rarity r = e.getKey();
            int n = e.getValue(), p = r.pointsFor(n), kept = n - r.consumedFor(n);
            total += p;
            g.fill(ox + 8, y + 1, ox + 14, y + 7, r.argb());
            g.drawString(font, "§f" + n + "× " + WSLang.t(r.name), ox + 18, y, 0xFFFFFFFF, false);
            String ps = "+" + p + " PR";
            g.drawString(font, "§d" + ps, ox + ow - 8 - font.width(ps), y, 0xFFFFFFFF, false);
            g.drawString(font, "§8" + fit(r.rateLabel() + (kept > 0 ? " · " + WSLang.t("ui.sacrifice_not_used", kept) : ""), ow - 26), ox + 18, y + 10, 0xFFFFFFFF, false);
            y += 24;
            if (y > oy + oh - 96) break;
        }
        if (br.isEmpty()) {
            for (FormattedCharSequence l : font.split(Component.literal("§8" + WSLang.t("ui.clique_sur_les_items_a_offrir_cadres_col").replaceAll("§.", "")), ow - 16)) {
                g.drawString(font, l, ox + 8, y, 0xFF8A7AA0, false);
                y += 10;
            }
        }
        int by = oy + oh - 78;
        g.fill(ox + 6, by, ox + ow - 6, by + 1, 0xFF3C2C56);
        UiKit.cz(g, font, WSLang.t("altar.total"), ox + 8, by + 6, 9.5f, 0xFFFFFFFF, false);
        String ts = "+" + total + " PR";
        UiKit.cz(g, font, ts, ox + ow - 8 - UiKit.czWidth(font, ts, 11f), by + 5, 11f, 0xFFF0B0FF, false);
        btn(g, mx, my, ox + 8, by + 22, 50, 14, WSLang.t("ui.tout"), B_PR, this::selectAll);
        btn(g, mx, my, ox + 62, by + 22, 50, 14, WSLang.t("ui.vider"), B_PR, () -> { selected.clear(); selectedIds.clear(); confirmArmed = false; });
        String lab = confirmArmed ? WSLang.t("ui.confirmer") + total + WSLang.t("ui.pr_fec1") : WSLang.t("ui.sacrifier") + total + WSLang.t("ui.pr_fec1");
        int sy = by + 40;
        boolean ok = total > 0;
        int fill = confirmArmed ? 0xFF6A1A1A : ok ? 0xFF501E78 : 0xFF1E1828;
        boolean hv = ok && UiKit.in(mx, my, ox + 8, sy, ow - 16, 20);
        g.fill(ox + 8, sy, ox + ow - 8, sy + 20, hv ? brighten(fill) : fill);
        g.renderOutline(ox + 8, sy, ow - 16, 20, confirmArmed ? 0xFFE06050 : ok ? VIOLET : 0xFF463C5A);
        UiKit.item(g, "minecraft:bone", ox + 12, sy + 2, 16);
        g.drawString(font, (ok ? "§f" : "§8") + fit(lab.replaceAll("§.", ""), ow - 44), ox + 32, sy + 6, 0xFFFFFFFF, false);
        if (ok) hits.add(new Hit(ox + 8, sy, ow - 16, 20, this::onSacrificeClick));
        g.drawString(font, "§8" + fit(WSLang.t("altar.second_click"), ow - 16), ox + 8, sy + 24, 0xFFFFFFFF, false);
    }

    // ─── Boutique ───

    private void renderShop(GuiGraphics g, int mx, int my) {
        int x = CX(), w = CW(), top = Y0(), bottom = T + H - 10;
        g.enableScissor(x - 2, top, x + w + 2, bottom);
        int y = top - scroll;
        if (skillTreeAvailable) {
            subtitle(g, WSLang.t("ui.competences"), x, y, w);
            y += 18;
            g.fill(x, y, x + w, y + 30, 0xFF1E122E);
            g.renderOutline(x, y, w, 30, 0xFF4A3268);
            g.fill(x + 4, y + 3, x + 28, y + 27, 0xFF120A1E);
            g.renderOutline(x + 4, y + 3, 24, 24, 0xFF4A3268);
            UiKit.item(g, "minecraft:experience_bottle", x + 8, y + 7, 16);
            g.drawString(font, "§f" + WSLang.t("ui.point_de_competence"), x + 34, y + 5, 0xFFFFFFFF, false);
            g.drawString(font, "§7" + fit(WSLang.t("ui.ajoute_des_points_dans_ton_arbre_de_comp").replaceAll("§.", ""), w - 180), x + 34, y + 16, 0xFFFFFFFF, false);
            int c = cfg.skillPointCost;
            btn(g, mx, my, x + w - 140, y + 8, 100, 14, WSLang.t("ui.acheter") + " · " + c + " PR", points >= c ? B_PR : B_OFF,
                    () -> NetworkHandler.CHANNEL.sendToServer(new RenaissanceBuyPacket(RenaissanceConfigData.SKILL_POINT_ID, 1)));
            btn(g, mx, my, x + w - 36, y + 8, 30, 14, "×5", points >= c * 5 ? B_PR : B_OFF,
                    () -> NetworkHandler.CHANNEL.sendToServer(new RenaissanceBuyPacket(RenaissanceConfigData.SKILL_POINT_ID, 5)));
            y += 38;
        }
        subtitle(g, WSLang.t(editMode ? "ui.reliques_edition" : "altar.relics_exclusive"), x, y, w);
        y += 18;
        int cw = (w - 8) / 3, col = 0;
        List<RenaissanceConfigData.ShopItem> list = new ArrayList<>();
        for (RenaissanceConfigData.ShopItem s : cfg.shopItems) if (!RenaissanceConfigData.buildStack(s).isEmpty()) list.add(s);
        int n = list.size() + (editMode ? 1 : 0);
        for (int i = 0; i < n; i++) {
            int cx = x + (i % 3) * (cw + 4), cy = y + (i / 3) * 60;
            if (i >= list.size()) {   // carte « + Ajouter une relique »
                boolean hv = UiKit.in(mx, my, cx, cy, cw, 56);
                g.fill(cx, cy, cx + cw, cy + 56, hv ? 0xFF2A1A40 : 0xFF180F26);
                g.renderOutline(cx, cy, cw, 56, 0xFF6A4A90);
                String a = WSLang.t("ui.ajouter_une_relique");
                g.drawString(font, "§d" + fit(a, cw - 8), cx + (cw - Math.min(font.width(a), cw - 8)) / 2, cy + 24, 0xFFFFFFFF, false);
                hits.add(new Hit(cx, cy, cw, 56, () -> Minecraft.getInstance().setScreen(new RenaissanceShopEditorScreen(this, null))));
                continue;
            }
            RenaissanceConfigData.ShopItem s = list.get(i);
            ItemStack icon = RenaissanceConfigData.buildStack(s);
            int bought = purchases.getOrDefault(s.id, 0);
            boolean sold = s.maxPerPlayer > 0 && bought >= s.maxPerPlayer;
            g.fill(cx, cy, cx + cw, cy + 56, sold ? 0xFF121E16 : 0xFF1E122E);
            g.renderOutline(cx, cy, cw, 56, sold ? 0xFF3C7846 : 0xFF4A3268);
            g.fill(cx + 4, cy + 4, cx + 28, cy + 28, 0xFF120A1E);
            g.renderOutline(cx + 4, cy + 4, 24, 24, sold ? 0xFF3C7846 : 0xFF4A3268);
            g.renderItem(icon, cx + 8, cy + 8);
            if (UiKit.in(mx, my, cx + 4, cy + 4, 24, 24)) {
                tooltip = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), icon));
                if (s.description != null && !s.description.isBlank()) { tooltip.add(Component.literal("")); tooltip.add(Component.literal("§7" + WSLang.t(s.description))); }
            }
            String name = (s.count > 1 ? s.count + "× " : "") + WSLang.t(icon.getHoverName().getString());
            g.drawString(font, "§f" + fit(name, cw - (editMode ? 64 : 36)), cx + 32, cy + 6, 0xFFFFFFFF, false);
            g.drawString(font, "§8" + WSLang.t("altar.bought", bought + (s.maxPerPlayer > 0 ? "/" + s.maxPerPlayer : "")), cx + 32, cy + 17, 0xFFFFFFFF, false);
            if (sold) {
                g.drawString(font, "§a✔ " + WSLang.t("ui.obtenu"), cx + 6, cy + 32, 0xFFFFFFFF, false);
                g.drawString(font, "§2" + fit(WSLang.t("altar.in_collection"), cw - 12), cx + 6, cy + 43, 0xFFFFFFFF, false);
            } else {
                btn(g, mx, my, cx + 6, cy + 36, cw - 12, 14, WSLang.t("ui.acheter") + " · " + s.cost + " PR", points >= s.cost ? B_PR : B_OFF,
                        () -> NetworkHandler.CHANNEL.sendToServer(new RenaissanceBuyPacket(s.id, 1)));
            }
            if (editMode) {
                btn(g, mx, my, cx + cw - 38, cy + 4, 16, 12, "§e✎", B_PR, () -> Minecraft.getInstance().setScreen(new RenaissanceShopEditorScreen(this, cfg.findShop(s.id))));
                boolean armed = s.id.equals(pendingDelete);
                btn(g, mx, my, cx + cw - 20, cy + 4, 16, 12, armed ? "§c?" : "§c✖", B_RED, () -> {
                    if (s.id.equals(pendingDelete)) {
                        NetworkHandler.CHANNEL.sendToServer(new RenaissanceShopEditPacket(RenaissanceShopEditPacket.DELETE, s.id));
                        pendingDelete = null;
                    } else pendingDelete = s.id;
                });
            }
        }
        if (n == 0) g.drawString(font, "§8" + WSLang.t("ui.la_boutique_est_vide").replaceAll("§.", ""), x, y + 4, 0xFFFFFFFF, false);
        g.disableScissor();
        contentH = (y + ((n + 2) / 3) * 60 + scroll) - top;
        scrollbar(g, top, bottom);
    }

    private int contentH;

    private void scrollbar(GuiGraphics g, int top, int bottom) {
        int view = bottom - top;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - view)));
        if (contentH <= view) return;
        int bx = L + W - 7;
        g.fill(bx, top, bx + 2, bottom, 0xFF2A2236);
        int bh = Math.max(14, view * view / contentH), by = top + (view - bh) * scroll / Math.max(1, contentH - view);
        g.fill(bx, by, bx + 2, by + bh, VIOLET_D);
    }

    // ─── Forge ───

    private static String roman5(int l) { return com.wavesurvivor.item.RelicEffects.roman(l); }

    private static String forgeSignature(net.minecraft.world.entity.player.Player mcp) {
        var inv = mcp.getInventory().items;
        return com.wavesurvivor.item.RelicForge.relicsIn(inv).toString() + com.wavesurvivor.item.RelicEquip.CLIENT.size()
                + "|" + com.wavesurvivor.item.RelicForge.dustIn(inv) + "|" + com.wavesurvivor.item.RiftArmor.sig(mcp);
    }

    private void renderForge(GuiGraphics g, int mx, int my) {
        var mcp = Minecraft.getInstance().player;
        if (mcp == null) return;
        var inv = mcp.getInventory().items;
        boolean noCurios = !com.wavesurvivor.item.RelicEffects.curiosAvailable();
        if (!noCurios && forgeSub == 2) forgeSub = 0;
        // Sélecteur segmenté
        int x = CX(), y = Y0(), w = CW();
        List<int[]> segs = new ArrayList<>();
        segs.add(new int[]{0});
        segs.add(new int[]{1});
        if (noCurios) segs.add(new int[]{2});
        segs.add(new int[]{3});
        String[] segName = {"▲ " + WSLang.t("forge.sub_upgrade"), "✦ " + WSLang.t("forge.sub_fuse"), WSLang.t("forge.sub_equip"), WSLang.t("forge.sub_rift")};
        int sx = x;
        for (int[] s : segs) {
            String n = clean(segName[s[0]]).isEmpty() ? segName[s[0]] : segName[s[0]];
            int sw = font.width(n) + 14;
            boolean act = forgeSub == s[0], hv = UiKit.in(mx, my, sx, y, sw, 14);
            g.fill(sx, y, sx + sw, y + 14, act ? 0xFF3C1E5A : hv ? 0xFF241638 : 0xFF180F26);
            g.renderOutline(sx, y, sw, 14, act ? VIOLET : 0xFF3C2C56);
            g.drawString(font, (act ? "§f" : "§7") + n, sx + 7, y + 3, 0xFFFFFFFF, false);
            final int k = s[0];
            hits.add(new Hit(sx, y, sw, 14, () -> { forgeSub = k; scroll = 0; }));
            sx += sw - 1;
        }
        // Poussières → Éclat
        int dust = com.wavesurvivor.item.RelicForge.dustIn(inv), per = com.wavesurvivor.item.RelicForge.DUST_PER_SHARD;
        String dl = WSLang.t("altar.dust") + " " + Math.min(dust, 999) + "/" + per;
        int dw = font.width(dl) + 26;
        boolean dh = btn(g, mx, my, x + w - dw, y, dw, 14, "   " + dl, dust >= per ? B_GOLD : B_OFF,
                dust >= per ? () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("dust", "")) : null);
        UiKit.item(g, "wavesurvivor:rift_shard", x + w - dw + 3, y + 1, 12);
        if (dh) tooltip = List.of(Component.literal(WSLang.t("forge.dust_tip", per)));
        int top = y + 20, bottom = T + H - 10;
        g.enableScissor(x - 2, top, x + w + 2, bottom);
        int cy = top - scroll, count = 0;
        switch (forgeSub) {
            case 1 -> {
                for (var f : com.wavesurvivor.item.RelicFusions.all()) { fusionCard(g, mx, my, f, inv, x, cy, w); cy += 38; count++; }
            }
            case 2 -> {
                var eq = com.wavesurvivor.item.RelicEquip.CLIENT;
                int max = com.wavesurvivor.item.RelicEquip.slots(mcp);
                for (int i = 0; i < eq.size(); i++) { equipCard(g, mx, my, eq.get(i), true, String.valueOf(i), true, x, cy, w); cy += 38; count++; }
                for (int s = 0; s < Math.min(36, inv.size()); s++)
                    if (inv.get(s).getItem() instanceof com.wavesurvivor.item.RelicItem) { equipCard(g, mx, my, inv.get(s), false, String.valueOf(s), eq.size() < max, x, cy, w); cy += 38; count++; }
            }
            case 3 -> {
                for (int code : com.wavesurvivor.item.RiftArmor.slots(mcp)) { riftCard(g, mx, my, mcp, code, x, cy, w); cy += 38; count++; }
                if (count == 0) g.drawString(font, "§8" + WSLang.t("forge.rift_armor.empty").replaceAll("§.", ""), x, cy + 4, 0xFFFFFFFF, false);
            }
            default -> {
                var rel = com.wavesurvivor.item.RelicForge.relicsIn(inv);
                for (net.minecraft.world.item.Item it : rel.keySet()) { upgradeCard(g, mx, my, it, rel.get(it), inv, x, cy, w); cy += 38; count++; }
                if (count == 0) g.drawString(font, "§8" + WSLang.t("forge.empty").replaceAll("§.", ""), x, cy + 4, 0xFFFFFFFF, false);
            }
        }
        g.disableScissor();
        contentH = count * 38;
        scrollbar(g, top, bottom);
    }

    private void card(GuiGraphics g, int x, int y, int w, ItemStack icon, int mx, int my) {
        g.fill(x, y, x + w, y + 34, 0xFF1E122E);
        g.renderOutline(x, y, w, 34, 0xFF4A3268);
        g.fill(x + 4, y + 5, x + 28, y + 29, 0xFF120A1E);
        g.renderOutline(x + 4, y + 5, 24, 24, 0xFF4A3268);
        g.renderItem(icon, x + 8, y + 9);
        if (UiKit.in(mx, my, x + 4, y + 5, 24, 24)) tooltip = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), icon));
    }

    private void upgradeCard(GuiGraphics g, int mx, int my, net.minecraft.world.item.Item it, List<Integer> levels, List<ItemStack> inv, int x, int y, int w) {
        ItemStack icon = new ItemStack(it);
        card(g, x, y, w, icon, mx, my);
        g.drawString(font, "§f" + fit(icon.getHoverName().getString(), 120), x + 34, y + 5, 0xFFFFFFFF, false);
        int best = 0;
        int[] byLvl = new int[5];
        for (int l : levels) { int c = Math.max(1, Math.min(4, l)); byLvl[c]++; best = Math.max(best, c); }
        for (int l = 1; l <= 4; l++) {
            int bx = x + 160 + (l - 1) * 18;
            boolean on = best >= l;
            g.fill(bx, y + 4, bx + 16, y + 14, on ? 0xFF46340E : 0xFF1E1828);
            g.renderOutline(bx, y + 4, 16, 10, on ? UiKit.GOLD : 0xFF463C5A);
            String r = roman5(l);
            g.drawString(font, (on ? "§e" : "§8") + r, bx + (16 - font.width(r)) / 2 + 1, y + 5, 0xFFFFFFFF, false);
        }
        StringBuilder sb = new StringBuilder("§8" + WSLang.t("altar.copies") + " §7");
        for (int l = 1; l <= 4; l++) if (byLvl[l] > 0) sb.append(roman5(l)).append("×").append(byLvl[l]).append("  ");
        g.drawString(font, sb.toString(), x + 34, y + 20, 0xFFFFFFFF, false);
        var plan = com.wavesurvivor.item.RelicForge.planUpgrade(inv, it, Minecraft.getInstance().player);
        final String id = BuiltInRegistries.ITEM.getKey(it).toString();
        if (plan != null) {
            String lbl = plan.shards() > 0 ? WSLang.t("forge.btn_upgrade_shards", roman5(plan.fromLevel() + 1), plan.cost(), plan.shards())
                    : WSLang.t("forge.btn_upgrade", roman5(plan.fromLevel() + 1), plan.cost());
            boolean ok = points >= plan.cost() && com.wavesurvivor.item.RelicForge.shardsIn(inv) >= plan.shards();
            boolean hv = btn(g, mx, my, x + w - 128, y + 10, 122, 14, "▲ " + lbl, ok ? B_GOLD : B_OFF, ok ? () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("upgrade", id)) : null);
            if (hv && plan.shards() > 0) tooltip = List.of(Component.literal(WSLang.t("forge.shards_tip", plan.shards(), com.wavesurvivor.item.RelicForge.shardsIn(inv))));
        } else if (best >= 4) {
            String m = WSLang.t("forge.btn_max");
            g.drawString(font, "§6" + m, x + w - 8 - font.width(m), y + 13, 0xFFFFFFFF, false);
        } else btn(g, mx, my, x + w - 128, y + 10, 122, 14, WSLang.t("forge.btn_need"), B_OFF, null);
    }

    private void fusionCard(GuiGraphics g, int mx, int my, com.wavesurvivor.item.RelicFusions.Fusion f, List<ItemStack> inv, int x, int y, int w) {
        ItemStack a = new ItemStack(f.a().get()), b = new ItemStack(f.b().get()), r = new ItemStack(f.result().get());
        boolean hasA = com.wavesurvivor.item.RelicFusions.findSlot(inv, f.a().get(), com.wavesurvivor.item.RelicFusions.MIN_LEVEL, -1) >= 0;
        boolean hasB = com.wavesurvivor.item.RelicFusions.findSlot(inv, f.b().get(), com.wavesurvivor.item.RelicFusions.MIN_LEVEL, -1) >= 0;
        g.fill(x, y, x + w, y + 34, 0xFF1E122E);
        g.renderOutline(x, y, w, 34, 0xFF4A3268);
        int ix = x + 6;
        ItemStack[] st = {a, b, r};
        for (int k = 0; k < 3; k++) {
            int bx = ix + k * 34;
            g.fill(bx, y + 3, bx + 20, y + 23, 0xFF120A1E);
            g.renderOutline(bx, y + 3, 20, 20, k == 2 ? UiKit.GOLD : 0xFF4A3268);
            g.renderItem(st[k], bx + 2, y + 5);
            if (k < 2) g.drawString(font, (k == 0 ? hasA : hasB) ? "§a✔" : "§c✘", bx + 7, y + 24, 0xFFFFFFFF, false);
            if (k < 2) g.drawString(font, k == 0 ? "§7+" : "§6→", bx + 24, y + 9, 0xFFFFFFFF, false);
            if (UiKit.in(mx, my, bx, y + 3, 20, 20)) {
                tooltip = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), st[k]));
                if (k < 2) tooltip.add(Component.literal(WSLang.t("forge.need_level_ii")));
            }
        }
        g.drawString(font, "§6" + fit(r.getHoverName().getString(), w - 250), ix + 104, y + 12, 0xFFFFFFFF, false);
        boolean ok = com.wavesurvivor.item.RelicFusions.canFuse(inv, f) && points >= com.wavesurvivor.item.RelicFusions.FUSE_COST;
        btn(g, mx, my, x + w - 116, y + 10, 110, 14, WSLang.t("forge.btn_fuse", com.wavesurvivor.item.RelicFusions.FUSE_COST), ok ? B_GOLD : B_OFF,
                ok ? () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("fuse", f.id())) : null);
    }

    private void equipCard(GuiGraphics g, int mx, int my, ItemStack st, boolean equipped, String id, boolean can, int x, int y, int w) {
        if (st.isEmpty()) return;
        card(g, x, y, w, st, mx, my);
        g.drawString(font, (equipped ? "§a✔ " : "§f") + fit(st.getHoverName().getString(), w - 140), x + 34, y + 13, 0xFFFFFFFF, false);
        btn(g, mx, my, x + w - 86, y + 10, 80, 14, WSLang.t(equipped ? "equip.btn_remove" : "equip.btn_equip"), equipped || can ? B_PR : B_OFF,
                equipped || can ? () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket(equipped ? "unequip" : "equip", id)) : null);
    }

    private void riftCard(GuiGraphics g, int mx, int my, net.minecraft.world.entity.player.Player mcp, int code, int x, int y, int w) {
        ItemStack st = com.wavesurvivor.item.RiftArmor.bySlot(mcp, code);
        if (st.isEmpty()) return;
        card(g, x, y, w, st, mx, my);
        g.drawString(font, "§f" + fit(st.getHoverName().getString() + " §7· " + com.wavesurvivor.item.RiftArmor.tierName(st), w - 170), x + 34, y + 5, 0xFFFFFFFF, false);
        var cost = com.wavesurvivor.item.RiftArmor.tierCost(st);
        StringBuilder sb = new StringBuilder();
        if (cost != null) {
            for (var k : cost) {
                int have = com.wavesurvivor.craft.CraftRecipes.count(mcp, k.item());
                ItemStack ic = com.wavesurvivor.craft.CraftRecipes.icon(k.item());
                if (sb.length() > 0) sb.append("§7, ");
                sb.append(have >= k.count() ? "§a" : "§c").append(Math.min(have, 999)).append("/").append(k.count()).append(" §7").append(ic.isEmpty() ? k.item() : ic.getHoverName().getString());
            }
        } else sb.append("§8→ ").append(WSLang.t("rift_armor.next.shrine"));
        g.drawString(font, fit(sb.toString(), w - 170), x + 34, y + 19, 0xFFFFFFFF, false);
        if (cost != null) {
            boolean ok = com.wavesurvivor.item.RiftArmor.canPay(mcp, cost);
            btn(g, mx, my, x + w - 126, y + 10, 120, 14, WSLang.t("forge.rift_armor.upgrade", com.wavesurvivor.item.RiftArmor.roman(com.wavesurvivor.item.RiftArmor.tier(st) + 1)),
                    ok ? B_GOLD : B_OFF, ok ? () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("riftarmor", String.valueOf(code))) : null);
        } else {
            String m = WSLang.t("forge.btn_max");
            g.drawString(font, "§6" + m, x + w - 8 - font.width(m), y + 13, 0xFFFFFFFF, false);
        }
    }

    // ─── Héritage ───

    private static final Heritage.Branch[] BRANCHES = Heritage.Branch.values();
    private static final String[] BRANCH_ICON = {"minecraft:totem_of_undying", "minecraft:emerald", "minecraft:golden_helmet"};

    private boolean canRebirth() {
        int rank = Heritage.CLIENT_RANK;
        return rank < Heritage.MAX_RANK && Heritage.CLIENT_INVESTED >= Heritage.RANK_THRESHOLD[Math.min(4, rank)] && Heritage.CLIENT_WON;
    }

    private void renderHeritage(GuiGraphics g, int mx, int my) {
        int x = CX(), w = CW();
        // Bouton Renaître (en-tête de l'onglet)
        boolean can = canRebirth();
        int rbx = x + w - 120, rby = T + 33;
        boolean rh = UiKit.in(mx, my, rbx, rby, 120, 22);
        g.fill(rbx, rby, rbx + 120, rby + 22, can ? (rh ? 0xFF5A4414 : 0xFF46340E) : 0xFF1E1828);
        g.renderOutline(rbx, rby, 120, 22, can ? UiKit.GOLD : 0xFF463C5A);
        UiKit.item(g, "minecraft:blaze_powder", rbx + 3, rby + 3, 16);
        String l1 = (rebirthArmed ? WSLang.t("heritage.btn_confirm") : WSLang.t("heritage.btn_rebirth")).replaceAll("§.", "").replaceAll("^[^\\p{L}]+", "");
        g.drawString(font, (can ? (rebirthArmed ? "§c" : "§e") : "§8") + fit(l1, 96), rbx + 22, rby + 3, 0xFFFFFFFF, false);
        if (!can) {
            int rank = Heritage.CLIENT_RANK;
            String l2 = rank >= Heritage.MAX_RANK ? WSLang.t("heritage.max_rank").replaceAll("§.", "")
                    : Heritage.CLIENT_INVESTED < Heritage.RANK_THRESHOLD[Math.min(4, rank)]
                    ? WSLang.t("altar.rebirth_need_pr", Heritage.RANK_THRESHOLD[Math.min(4, rank)] - Heritage.CLIENT_INVESTED) : WSLang.t("altar.rebirth_need_win");
            g.drawString(font, "§8" + fit(l2, 96), rbx + 22, rby + 12, 0xFFFFFFFF, false);
        }
        if (can) hits.add(new Hit(rbx, rby, 120, 22, () -> {
            if (!rebirthArmed) { rebirthArmed = true; return; }
            rebirthArmed = false;
            NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("rebirth", ""));
        }));
        if (!can) rebirthArmed = false;
        if (rh) {
            tooltip = new ArrayList<>();
            for (String l : WSLang.t("heritage.rebirth_tip").split("\n")) tooltip.add(Component.literal(l));
        }
        // Ciel et 3 branches
        int bodyW = statsAvailable ? 116 : 0;
        int sx0 = x, sy0 = Y0(), sx1 = x + w - (bodyW > 0 ? bodyW + 6 : 0), sy1 = T + H - 50;
        sky(g, sx0, sy0, sx1, sy1, 0x5EED1L);
        g.renderOutline(sx0, sy0, sx1 - sx0, sy1 - sy0, 0xFF3C2C56);
        int[] nodes = Heritage.CLIENT_NODES;
        int colW = (sx1 - sx0) / 3;
        boolean hoverSet = false;
        int[] fallback = null;
        for (int i = 0; i < BRANCHES.length; i++) {
            int cx = sx0 + i * colW;
            if (i > 0) for (int yy = sy0 + 4; yy < sy1 - 4; yy += 3) g.fill(cx, yy, cx + 1, yy + 1, 0xFF3C2C56);
            String key = "heritage." + BRANCHES[i].name().toLowerCase(java.util.Locale.ROOT);
            UiKit.item(g, BRANCH_ICON[i], cx + 5, sy0 + 4, 12);
            UiKit.cz(g, font, clean(WSLang.t(key)), cx + 20, sy0 + 6, 8f, 0xFFFFFFFF, false);
            String cnt = nodes[i] + "/" + Heritage.MAX_NODE;
            g.drawString(font, "§8" + cnt, cx + colW - 6 - font.width(cnt), sy0 + 6, 0xFFFFFFFF, false);
            for (int n = 1; n <= Heritage.MAX_NODE; n++) {
                int ny = sy0 + 26 + (n - 1) * 20, nx = cx + 12 + (n % 2 == 0 ? 4 : 0);
                boolean owned = nodes[i] >= n, next = nodes[i] == n - 1;
                if (n < Heritage.MAX_NODE) {
                    int nx2 = cx + 12 + ((n + 1) % 2 == 0 ? 4 : 0);
                    int lc = nodes[i] >= n + 1 ? VIOLET_D : 0xFF362C4C;
                    for (int k = 0; k < 20; k++) { int lx = nx + (nx2 - nx) * k / 20; g.fill(lx, ny + k, lx + 1, ny + k + 1, lc); }
                }
                node(g, nx, ny, owned ? 0 : next ? 1 : 2);
                String sh = WSLang.t(key + "." + n + ".short");
                g.drawString(font, (owned ? "§f" : next ? "§e" : "§8") + fit(sh, colW - 30), nx + 9, ny - 4, 0xFFFFFFFF, false);
                boolean hv = UiKit.in(mx, my, cx + 4, ny - 8, colW - 8, 18);
                if (next && hv) g.renderOutline(cx + 4, ny - 8, colW - 8, 17, UiKit.GOLD);
                final String id = BRANCHES[i].name();
                final int cost = Heritage.NODE_COST[n - 1];
                if (next) {
                    if (fallback == null) fallback = new int[]{i, n};
                    if (points >= cost) hits.add(new Hit(cx + 4, ny - 8, colW - 8, 17, () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("heritage", id))));
                }
                if (hv) { heritageDetail(i, n, owned, next); hoverSet = true; }
            }
        }
        if (!hoverSet && fallback != null) heritageDetail(fallback[0], fallback[1], false, true);
        // Colonne « Corps »
        if (bodyW > 0) renderBody(g, mx, my, sx1 + 6, sy0, bodyW, sy1 - sy0);
        detail(g, mx, my, T + H - 44);
    }

    private void heritageDetail(int i, int n, boolean owned, boolean next) {
        String key = "heritage." + BRANCHES[i].name().toLowerCase(java.util.Locale.ROOT);
        String title = WSLang.t(key + "." + n + ".short") + " · " + clean(WSLang.t(key));
        int cost = Heritage.NODE_COST[n - 1];
        final String id = BRANCHES[i].name();
        if (owned) setDetail(title, WSLang.t(key + "." + n).replaceAll("§.", ""), "§a✔", B_PR, null);
        else if (next) setDetail(title, WSLang.t(key + "." + n).replaceAll("§.", ""), WSLang.t("heritage.btn_buy", cost), points >= cost ? B_GOLD : B_OFF,
                points >= cost ? () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("heritage", id)) : null);
        else setDetail(title, WSLang.t(key + "." + n).replaceAll("§.", ""), WSLang.t("heritage.btn_buy", cost), B_OFF, null);
    }

    private void renderBody(GuiGraphics g, int mx, int my, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF120A1E);
        g.renderOutline(x, y, w, h, 0xFF3C2C56);
        UiKit.item(g, "minecraft:golden_apple", x + 5, y + 4, 12);
        UiKit.cz(g, font, clean(WSLang.t("heritage.body")), x + 20, y + 6, 8f, 0xFFFFFFFF, false);
        g.fill(x + 4, y + 18, x + w - 4, y + 19, 0xFF3C2C56);
        int ry = y + 23;
        for (RenaissanceConfigData.StatUpgrade s : cfg.statUpgrades) {
            if (ry + 20 > y + h) break;
            int lvl = purchases.getOrDefault("stat:" + s.id, 0);
            UiKit.item(g, s.iconStack(), x + 4, ry, 12);
            g.drawString(font, fit(WSLang.t(s.name), w - 36), x + 18, ry + 2, 0xFFFFFFFF, false);
            int notches = Math.min(10, Math.max(1, s.maxLevel));
            int filled = s.maxLevel <= 10 ? lvl : Math.round(lvl * 10f / s.maxLevel);
            for (int k = 0; k < notches; k++) g.fill(x + 18 + k * 6, ry + 12, x + 22 + k * 6, ry + 15, k < filled ? VIOLET : 0xFF282236);
            boolean ok = lvl < s.maxLevel && points >= s.costFor(lvl);
            final String sid = "stat:" + s.id;
            boolean hv = btn(g, mx, my, x + w - 14, ry + 1, 10, 10, "+", ok ? B_PR : B_OFF,
                    ok ? () -> { stickTab = 3; NetworkHandler.CHANNEL.sendToServer(new RenaissanceBuyPacket(sid, 1)); } : null);
            if (hv || UiKit.in(mx, my, x + 2, ry, w - 18, 18)) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal(WSLang.t(s.name)));
                if (s.description != null) tooltip.add(Component.literal("§7" + WSLang.t(s.description)));
                tooltip.add(Component.literal(WSLang.t("ui.bonus_actuel") + s.formatTotal(lvl)));
                tooltip.add(Component.literal(lvl >= s.maxLevel ? WSLang.t("ui.niv_max") : WSLang.t("heritage.cost", s.costFor(lvl))));
                tooltip.add(Component.literal(WSLang.t("ui.permanent_survit_a_la_mort_et_aux_hordes")));
            }
            ry += 23;
        }
    }

    // ─── Faille ───

    private void renderRift(GuiGraphics g, int mx, int my) {
        int[] st = RiftLegacy.CLIENT;
        int x = CX(), w = CW(), y = Y0();
        String[] icons = {"wavesurvivor:trophee_titan", "minecraft:gold_ingot", "wavesurvivor:sceau_titan"};
        String[] labels = {"altar.rift.titans", "altar.rift.podiums", "altar.rift.marks"};
        int[] vals = {st[0], st[2], st[3]};
        int pw = (w - 8) / 3;
        for (int i = 0; i < 3; i++) {
            int px = x + i * (pw + 4);
            g.fill(px, y, px + pw, y + 22, 0xFF1E122E);
            g.renderOutline(px, y, pw, 22, 0xFF4A3268);
            UiKit.item(g, icons[i], px + 4, y + 3, 16);
            g.drawString(font, "§8" + fit(WSLang.t(labels[i]), pw - 50), px + 24, y + 7, 0xFFFFFFFF, false);
            String v = String.valueOf(vals[i]);
            g.drawString(font, "§d" + v, px + pw - 6 - font.width(v), y + 7, 0xFFFFFFFF, false);
        }
        // Panthéon
        int py = y + 28;
        subtitle(g, WSLang.t("rift.legacy.pantheon").replaceAll("§.", ""), x, py, w);
        py += 16;
        String[] diffs = {"normal", "hard", "nightmare"};
        for (int i = 1; i <= 3; i++) {
            int cx = x + (i - 1) * (pw + 4);
            boolean got = st[1] >= i;
            if (got) {
                g.fill(cx, py, cx + pw, py + 44, 0xFF32184F);
                sky(g, cx + 1, py + 1, cx + pw - 1, py + 43, 77L * i);
                g.fill(cx + 1, py + 1, cx + pw - 1, py + 43, 0x8832184F);
            } else g.fill(cx, py, cx + pw, py + 44, 0xFF16121E);
            g.renderOutline(cx, py, pw, 44, got ? VIOLET : 0xFF3A3448);
            UiKit.cz(g, font, WSLang.t("rift.legacy.title." + i), cx + 6, py + 5, 8.5f, got ? UiKit.GOLD : 0xFF6A6480, false);
            g.drawString(font, (got ? "§d" : "§8") + fit(WSLang.t("rift.legacy.title_req", WSLang.t("difficulty." + diffs[i - 1])).replaceAll("§.", ""), pw - 10), cx + 6, py + 19, 0xFFFFFFFF, false);
            g.drawString(font, (got ? "§d" : "§8") + fit(WSLang.t("rift.legacy.aura." + i).replaceAll("§.", ""), pw - 10), cx + 6, py + 30, 0xFFFFFFFF, false);
        }
        // Héritage de la Faille : constellation horizontale
        int ly = py + 52;
        subtitle(g, WSLang.t("rift.legacy.nodes").replaceAll("§.", ""), x, ly, w);
        ly += 16;
        int bh = 56;
        sky(g, x, ly, x + w, ly + bh, 0xFA11EL);
        g.renderOutline(x, ly, w, bh, 0xFF3C2C56);
        int n = st[4], step = (w - 40) / (RiftLegacy.NODES - 1), cyN = ly + bh / 2;
        boolean hoverSet = false;
        for (int k = 1; k <= RiftLegacy.NODES; k++) {
            int nx = x + 20 + (k - 1) * step;
            if (k < RiftLegacy.NODES) g.fill(nx, cyN, nx + step, cyN + 1, n >= k + 1 ? VIOLET_D : 0xFF362C4C);
        }
        for (int k = 1; k <= RiftLegacy.NODES; k++) {
            int nx = x + 20 + (k - 1) * step;
            boolean owned = n >= k, next = n == k - 1;
            node(g, nx, cyN, owned ? 0 : next ? 1 : 2);
            String name = WSLang.t("rift.legacy.node." + k);
            int ty = k % 2 == 1 ? cyN - 18 : cyN + 10;
            String sh = fit(name, step - 4);
            g.drawString(font, (owned ? "§f" : next ? "§e" : "§8") + sh, nx - font.width(sh) / 2, ty, 0xFFFFFFFF, false);
            boolean hv = UiKit.in(mx, my, nx - step / 2, ly + 2, step, bh - 4);
            final int cost = RiftLegacy.NODE_COST[k - 1];
            if (next && st[3] >= cost) hits.add(new Hit(nx - 8, cyN - 8, 16, 16, () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("riftnode", ""))));
            if (hv || (!hoverSet && next)) {
                if (hv) hoverSet = true;
                String desc = WSLang.t("rift.legacy.node." + k + ".desc").replace("\n", " ").replaceAll("§.", "");
                if (owned) setDetail(name, desc, "§a✔", B_PR, null);
                else setDetail(name, desc, WSLang.t("altar.unlock_marks", cost), next && st[3] >= cost ? B_GOLD : B_OFF,
                        next && st[3] >= cost ? () -> NetworkHandler.CHANNEL.sendToServer(new RelicForgePacket("riftnode", "")) : null);
            }
        }
        int dy = ly + bh + 4;
        detail(g, mx, my, dy);
        g.drawString(font, "§8" + fit(WSLang.t("rift.legacy.marks_hint").replaceAll("§.", ""), w), x, dy + 37, 0xFFFFFFFF, false);
    }

    // ─── Vocations ───

    private static final KingdomRoles.Role[] ROLES = KingdomRoles.Role.values();

    private void renderVocations(GuiGraphics g, int mx, int my) {
        int x = CX(), w = CW(), y = Y0();
        if (!VocationsClient.ready()) {
            g.drawString(font, "§7" + WSLang.t("voc.ui.loading"), x, y + 4, 0xFFFFFFFF, false);
            return;
        }
        if (vocRole != null) { renderVocTree(g, mx, my); return; }
        int cw = (w - 8) / 3, ch = 80;
        int avail = T + H - 10 - y, rowsFit = Math.max(1, (avail + 4) / (ch + 4));
        if (rowsFit < 3) ch = Math.max(56, (avail - 8) / 3);
        for (int i = 0; i < ROLES.length; i++) {
            KingdomRoles.Role r = ROLES[i];
            int cx = x + (i % 3) * (cw + 4), cy = y + (i / 3) * (ch + 4);
            boolean hv = UiKit.in(mx, my, cx, cy, cw, ch);
            g.fill(cx, cy, cx + cw, cy + ch, hv ? 0xFF2A1A40 : 0xFF1E122E);
            g.renderOutline(cx, cy, cw, ch, hv ? UiKit.GOLD : 0xFF4A3268);
            int lvl = VocationsClient.level(r), max = VocationsConfig.maxLevel();
            int rcx = cx + 18, rcy = cy + 18;
            ring(g, rcx, rcy, 13, 2, 1f, 0xFF3C2C56);
            ring(g, rcx, rcy, 13, 2, max <= 0 ? 0 : lvl / (float) max, VIOLET);
            g.renderItem(new ItemStack(r.icon), rcx - 8, rcy - 8);
            UiKit.cz(g, font, fit(Vocations.roleName(r), cw - 44), cx + 36, cy + 7, 8.5f, 0xFFFFFFFF, false);
            g.drawString(font, "§7" + WSLang.t("voc.ui.mastery", lvl, max), cx + 36, cy + 20, 0xFFFFFFFF, false);
            int free = VocationsClient.pointsFree(r);
            if (free > 0) {
                String b = "★ " + free;
                int bw = font.width(b) + 6;
                g.fill(cx + cw - bw - 3, cy + 3, cx + cw - 3, cy + 14, 0xFF46340E);
                g.renderOutline(cx + cw - bw - 3, cy + 3, bw, 11, UiKit.GOLD);
                g.drawString(font, "§e" + b, cx + cw - bw, cy + 5, 0xFFFFFFFF, false);
            }
            int by = cy + 36;
            g.fill(cx + 6, by, cx + cw - 6, by + 3, 0xFF26232F);
            g.fill(cx + 6, by, cx + 6 + Math.round((cw - 12) * VocationsClient.progress(r)), by + 3, VIOLET_D);
            String u = VocationsClient.ultimate(r);
            String ul = u.isEmpty() ? "§8" + WSLang.t("altar.voc.ult_none") : "§d" + WSLang.t("altar.voc.ult", WSLang.t("voc.ult." + r.id + "." + u));
            g.drawString(font, fit(ul, cw - 12), cx + 6, by + 8, 0xFFFFFFFF, false);
            if (ch >= 70) g.drawString(font, "§8" + fit(WSLang.t("voc.ui.spent", VocationsClient.pointsSpent(r)), cw - 12), cx + 6, by + 20, 0xFFFFFFFF, false);
            hits.add(new Hit(cx, cy, cw, ch, () -> { vocRole = r; vocResetArmed = false; }));
        }
    }

    private void renderVocTree(GuiGraphics g, int mx, int my) {
        KingdomRoles.Role r = vocRole;
        var tree = VocationsConfig.tree(r.id);
        int x = CX(), w = CW();
        if (tree == null) return;
        int lvl = VocationsClient.level(r), free = VocationsClient.pointsFree(r), spent = VocationsClient.pointsSpent(r);
        g.drawString(font, "§7" + WSLang.t("voc.ui.mastery", lvl, VocationsConfig.maxLevel()) + " §8· " + (free > 0 ? "§e" : "§7") + WSLang.t("voc.ui.to_spend", free)
                + " §8· §7" + WSLang.t("voc.ui.spent", spent), x, T + 51, 0xFFFFFFFF, false);
        btn(g, mx, my, x + w - 70, T + 33, 70, 14, "◀ " + WSLang.t("voc.ui.back"), B_PR, () -> vocRole = null);
        // Constellations des branches
        int sy0 = Y0(), sy1 = T + H - 64;
        sky(g, x, sy0, x + w, sy1, r.ordinal() * 991L + 7);
        g.renderOutline(x, sy0, w, sy1 - sy0, 0xFF3C2C56);
        int nb = Math.min(3, tree.branches().size()), colW = w / Math.max(1, nb);
        for (int c = 0; c < nb; c++) {
            var b = tree.branches().get(c);
            int cx = x + c * colW;
            if (c > 0) for (int yy = sy0 + 4; yy < sy1 - 4; yy += 3) g.fill(cx, yy, cx + 1, yy + 1, 0xFF3C2C56);
            UiKit.cz(g, font, fit(WSLang.t("voc.branch." + r.id + "." + b.id()), colW - 40), cx + 6, sy0 + 5, 8f, 0xFFFFFFFF, false);
            String bp = WSLang.t("voc.ui.pts", VocationsClient.branchPoints(r, b));
            g.drawString(font, "§8" + bp, cx + colW - 6 - font.width(bp), sy0 + 5, 0xFFFFFFFF, false);
            int nt = Math.min(4, b.talents().size()), step = Math.max(24, (sy1 - sy0 - 26) / Math.max(1, nt));
            for (int i = 0; i < nt; i++) {
                var t = b.talents().get(i);
                int ny = sy0 + 26 + i * step, nx = cx + 12;
                int rank = VocationsClient.rank(r, t.id());
                int lock = Vocations.lockReason(tree, t.id(), id -> VocationsClient.rank(r, id));
                boolean maxed = rank >= t.ranks(), unlocked = lock == 0 && !t.wip();
                if (i < nt - 1) g.fill(nx, ny, nx + 1, ny + step, rank > 0 ? VIOLET_D : 0xFF362C4C);
                node(g, nx, ny, rank > 0 ? 0 : unlocked ? 1 : 2);
                String name = WSLang.t("voc.talent." + r.id + "." + t.id());
                g.drawString(font, (rank > 0 ? "§f" : unlocked ? "§e" : "§8") + fit(name, colW - 30), nx + 9, ny - 4, 0xFFFFFFFF, false);
                for (int k = 0; k < t.ranks(); k++) g.fill(nx + 9 + k * 6, ny + 6, nx + 13 + k * 6, ny + 9, k < rank ? VIOLET : 0xFF282236);
                boolean hv = UiKit.in(mx, my, cx + 4, ny - 8, colW - 8, 20);
                if (hv) {
                    g.renderOutline(cx + 4, ny - 8, colW - 8, 19, unlocked && !maxed ? UiKit.GOLD : 0xFF4A3268);
                    tooltip = talentTip(r, t, rank, Vocations.requiredBranchPoints(tree, t.id()), lock);
                }
                if (unlocked && !maxed && free > 0 && !VocationsClient.inGame())
                    hits.add(new Hit(cx + 4, ny - 8, colW - 8, 19, () -> NetworkHandler.CHANNEL.sendToServer(new VocationActionPacket(VocationActionPacket.BUY, r.id, t.id()))));
            }
        }
        // Ultimes au choix
        int uy = sy1 + 4;
        boolean paid = VocationsClient.ultimatePaid(r);
        String rule = paid ? WSLang.t("voc.ui.ult_title_paid", VocationsConfig.ultimatePoints())
                : WSLang.t("voc.ui.ult_title", VocationsConfig.ultimatePoints(), VocationsConfig.ultimateCostPR());
        g.drawString(font, "§8" + fit(rule.replaceAll("§.", ""), w - 140), x, uy, 0xFFFFFFFF, false);
        boolean canReset = !VocationsClient.inGame() && spent + (VocationsClient.ultimate(r).isEmpty() ? 0 : 1) > 0;
        btn(g, mx, my, x + w - 130, uy - 3, 130, 13, vocResetArmed ? WSLang.t("voc.ui.reset_confirm") : WSLang.t("voc.ui.reset", VocationsConfig.resetCostPR()),
                canReset ? (vocResetArmed ? B_RED : B_PR) : B_OFF, canReset ? () -> {
                    if (!vocResetArmed) { vocResetArmed = true; return; }
                    vocResetArmed = false;
                    NetworkHandler.CHANNEL.sendToServer(new VocationActionPacket(VocationActionPacket.RESET, r.id, ""));
                } : null);
        String chosen = VocationsClient.ultimate(r);
        int uw = (w - 6) / 2, ucy = uy + 13;
        for (int i = 0; i < tree.ultimates().size() && i < 2; i++) {
            var u = tree.ultimates().get(i);
            int ux = x + i * (uw + 6);
            boolean sel = u.id().equals(chosen), can = spent >= VocationsConfig.ultimatePoints() && !u.wip();
            boolean hv = UiKit.in(mx, my, ux, ucy, uw, 26);
            g.fill(ux, ucy, ux + uw, ucy + 26, sel ? 0xFF32184F : 0xFF1E122E);
            g.renderOutline(ux, ucy, uw, 26, sel ? UiKit.GOLD : hv ? VIOLET : 0xFF4A3268);
            UiKit.cz(g, font, fit(WSLang.t("voc.ult." + r.id + "." + u.id()), uw - 10), ux + 6, ucy + 3, 8f, sel ? UiKit.GOLD : can ? 0xFFFFFFFF : 0xFF6A6480, false);
            String sub = u.wip() ? WSLang.t("voc.ui.soon") : sel ? WSLang.t("voc.ui.ult_chosen") : WSLang.t("voc.ult." + r.id + "." + u.id() + ".d");
            g.drawString(font, "§7" + fit(sub.replaceAll("§.", ""), uw - 10), ux + 6, ucy + 15, 0xFFFFFFFF, false);
            if (hv) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal("§6" + WSLang.t("voc.ult." + r.id + "." + u.id())));
                for (var line : font.split(Component.literal(WSLang.t("voc.ult." + r.id + "." + u.id() + ".d")), 170)) tooltip.add(seq(line));
            }
            if (can && !sel) hits.add(new Hit(ux, ucy, uw, 26, () -> NetworkHandler.CHANNEL.sendToServer(new VocationActionPacket(VocationActionPacket.ULTIMATE, r.id, u.id()))));
        }
    }

    private static Component seq(FormattedCharSequence s) {
        StringBuilder sb = new StringBuilder();
        s.accept((i, st, cp) -> { sb.appendCodePoint(cp); return true; });
        return Component.literal("§7" + sb);
    }

    private List<Component> talentTip(KingdomRoles.Role r, VocationsConfig.Talent t, int rank, int req, int lock) {
        List<Component> tip = new ArrayList<>();
        tip.add(Component.literal("§6" + WSLang.t("voc.talent." + r.id + "." + t.id())));
        for (var line : font.split(Component.literal(WSLang.t("voc.talent." + r.id + "." + t.id() + ".d")), 170)) tip.add(seq(line));
        tip.add(Component.literal("§7" + WSLang.t("voc.ui.rank", rank, t.ranks())));
        if (t.wip()) tip.add(Component.literal(WSLang.t("voc.ui.soon")));
        else if (lock == 2) tip.add(Component.literal("§c" + WSLang.t("voc.ui.requires_prev")));
        else if (lock != 0) tip.add(Component.literal("§c" + WSLang.t("voc.ui.requires", req)));
        return tip;
    }

    // ─── Entrées ───

    @Override
    public void tick() {
        super.tick();
        var mcp = Minecraft.getInstance().player;
        if (tab == 2 && mcp != null) forgeSig = forgeSignature(mcp);
        // L'inventaire bouge : la sélection devenue invalide est nettoyée
        List<ItemStack> items = inv();
        Iterator<Map.Entry<Integer, Integer>> it = selected.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Integer> e = it.next();
            int slot = e.getKey();
            ItemStack st = slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
            if (st.isEmpty() || !idOf(st).equals(selectedIds.get(slot)) || cfg.rarityOf(st) == null) {
                it.remove();
                selectedIds.remove(slot);
                confirmArmed = false;
            } else if (e.getValue() > st.getCount()) {
                e.setValue(st.getCount());
                confirmArmed = false;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (tab == 0) {
            int slot = slotAt(mx, my);
            if (slot >= 0) {
                List<ItemStack> items = inv();
                ItemStack st = slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
                if (!st.isEmpty() && cfg.rarityOf(st) != null && (button == 0 || button == 1)) {
                    int cur = selected.getOrDefault(slot, 0), next;
                    if (button == 0) next = cur > 0 ? 0 : st.getCount();
                    else { next = hasShiftDown() ? cur - 1 : cur + 1; if (next > st.getCount()) next = 0; }
                    if (next <= 0) { selected.remove(slot); selectedIds.remove(slot); }
                    else { selected.put(slot, next); selectedIds.put(slot, idOf(st)); }
                    confirmArmed = false;
                    return true;
                }
            }
        }
        if (button == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (UiKit.in(mx, my, h.x(), h.y(), h.w(), h.h())) {
                    Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                    h.action().run();
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == 1 || tab == 2) {
            scroll = Math.max(0, scroll - (int) Math.signum(delta) * 20);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
