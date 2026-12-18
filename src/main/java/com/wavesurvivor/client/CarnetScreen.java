package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.CarnetPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * CARNET DU SURVIVANT : 4 onglets — Démarrage (7 étapes avec lien vers le Codex), Objectifs (cochés automatiquement),
 * Ressources (où on les gagne, à quoi elles servent) et Codex (ouvre le Codex, curseur dans la recherche). Textes dans wslang (carnet.*).
 * 2.2 — Style « carnet de cuir et parchemin » : couverture en cuir, page en papier, rubans d'onglets, texte à l'encre (sans ombre).
 */
@OnlyIn(Dist.CLIENT)
public class CarnetScreen extends Screen {

    /** Pages de l'onglet Démarrage : {id du texte, page du Codex, icône}. */
    private static final String[][] START = {{"altar", "start", "minecraft:ender_eye"}, {"blessings", "blessings", "wavesurvivor:grace_shard"},
            {"renaissance", "renaissance", "minecraft:experience_bottle"}, {"shrine", "shrine", "wavesurvivor:seraph_shrine"},
            {"kingdom", "kingdom", "minecraft:golden_helmet"}, {"conquest", "conquest", "wavesurvivor:conquest_seal"}, {"rift", "rift", "wavesurvivor:rift_shard"}};
    /** Fiches de l'onglet Ressources : {id, objet d'icône}. */
    private static final String[][] RESOURCES = {
            {"coins", "minecraft:emerald"}, {"essence", "minecraft:echo_shard"}, {"materials", "minecraft:iron_ingot"},
            {"pr", "minecraft:experience_bottle"}, {"grace", "wavesurvivor:grace_fragment"}, {"taint", "wavesurvivor:taint_fragment"},
            {"reagents", "minecraft:blaze_powder"}, {"mastery", "minecraft:enchanted_book"}, {"pouch", "wavesurvivor:key_pouch"}, {"vestige", "wavesurvivor:vestige_compass"},
            {"seals", "wavesurvivor:conquest_seal"}, {"banner_xp", "minecraft:white_banner"}};
    private static final String[] TABS = {"start", "objectives", "resources", "villages", "codex"};
    private static final int[] TAB_COLOR = {0x962828, 0x3C5A96, 0x6E3C96, 0x3C7A3C, 0xB48C28};
    private static final String[] TAB_ICON = {"minecraft:book", "minecraft:writable_book", "minecraft:emerald", "minecraft:bell", "minecraft:knowledge_book"};
    /** Onglet qui ouvre le Codex (pas une page du Carnet). */
    private static final int CODEX_TAB = 4;

    private static final ResourceLocation PAPER = new ResourceLocation("wavesurvivor", "textures/gui/carnet/paper.png");
    private static final ResourceLocation LEATHER = new ResourceLocation("wavesurvivor", "textures/gui/carnet/leather.png");

    /** Encre : couleur des codes § sur le papier. */
    private static final int INK = 0x4A3524, INK_DARK = 0x1E120A, INK_RED = 0x8A2E12, INK_CMD = 0x7A4A00, INK_MUTED = 0x8A7658,
            INK_GREEN = 0x2E6A1E, INK_LINK = 0x9A2418, INK_TEAL = 0x1F5F66;

    /** Dernier onglet consulté (gardé pendant la session). */
    private static int lastTab = 0;

    private final List<CarnetPacket.Obj> objectives;
    /** 2.3 — Villages connus (menace). */
    private final List<CarnetPacket.Village> villages;
    private int tab = lastTab == CODEX_TAB ? 0 : lastTab, sel = 0, scroll = 0;
    private int L, T, W, H;
    private List<FormattedCharSequence> lines = new ArrayList<>();
    /** Lignes du Démarrage : index de paragraphe de chaque ligne (puce sur la première). */
    private List<int[]> lineMeta = new ArrayList<>();

    public CarnetScreen(List<CarnetPacket.Obj> objectives) { this(objectives, List.of()); }

    public CarnetScreen(List<CarnetPacket.Obj> objectives, List<CarnetPacket.Village> villages) {
        super(Component.literal(WSLang.t("carnet.title")));
        this.objectives = objectives;
        this.villages = villages;
    }

    public static void open(List<CarnetPacket.Obj> objectives) { open(objectives, List.of()); }

    public static void open(List<CarnetPacket.Obj> objectives, List<CarnetPacket.Village> villages) {
        Minecraft.getInstance().setScreen(new CarnetScreen(objectives, villages));
    }

    /** Onglets : pas et largeur (5 onglets dans la largeur du carnet). */
    private int tabStep() { return (W - 48) / TABS.length; }
    private int tabW() { return tabStep() - 8; }

    // ─── Encre ───

    private static int inkOf(char code) {
        return switch (code) {
            case 'f' -> INK_DARK;
            case '6' -> INK_RED;
            case 'e' -> INK_CMD;
            case '8' -> INK_MUTED;
            case 'a', '2' -> INK_GREEN;
            case 'c', '4' -> INK_LINK;
            case 'b', '3' -> INK_TEAL;
            default -> INK;
        };
    }

    /** Texte « § » → composant à l'encre (les couleurs deviennent des encres, gras / italique / barré gardés). */
    static MutableComponent ink(String s) {
        MutableComponent out = Component.empty();
        Style st = Style.EMPTY.withColor(TextColor.fromRgb(INK));
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                if (buf.length() > 0) { out.append(Component.literal(buf.toString()).withStyle(st)); buf.setLength(0); }
                char code = Character.toLowerCase(s.charAt(++i));
                if ("0123456789abcdef".indexOf(code) >= 0) st = Style.EMPTY.withColor(TextColor.fromRgb(inkOf(code)));
                else if (code == 'l') st = st.withBold(true);
                else if (code == 'o') st = st.withItalic(true);
                else if (code == 'm') st = st.withStrikethrough(true);
                else if (code == 'n') st = st.withUnderlined(true);
                else if (code == 'r') st = Style.EMPTY.withColor(TextColor.fromRgb(INK));
                continue;
            }
            buf.append(c);
        }
        if (buf.length() > 0) out.append(Component.literal(buf.toString()).withStyle(st));
        return out;
    }

    // ─── Mise en page ───

    private int PX() { return L + 8; }
    private int PY() { return T + 7; }
    private int PW() { return W - 8 - 24; }
    private int PH() { return H - 14; }
    private static final int LEFT_W = 118;
    private int RX() { return PX() + LEFT_W + 16; }
    private int RW() { return PX() + PW() - 12 - RX(); }

    @Override
    protected void init() {
        clearWidgets();
        W = Math.min(456, width - 16);
        H = Math.min(320, height - 40);
        L = (width - W) / 2;
        T = (height - H) / 2 + 12;
        rebuildText();
    }

    private void switchTab(int t) {
        if (t == CODEX_TAB) {   // Codex : il s'ouvre directement, curseur dans la recherche
            CodexScreen.openSearch(this);
            return;
        }
        tab = lastTab = t;
        sel = 0;
        scroll = 0;
        rebuildText();
        click();
    }

    private int listSize() { return tab == 0 ? START.length : tab == 2 ? RESOURCES.length : 0; }

    private void rebuildText() {
        lines = new ArrayList<>();
        lineMeta = new ArrayList<>();
        int w = RW() - 8;
        if (tab == 0) {
            String id = START[Math.min(sel, START.length - 1)][0];
            int pi = 0;
            for (String para : WSLang.t("carnet.start." + id).split("\n")) {
                if (para.isBlank()) continue;
                List<FormattedCharSequence> ls = font.split(ink(para), w);
                for (int k = 0; k < ls.size(); k++) { lines.add(ls.get(k)); lineMeta.add(new int[]{pi, k == 0 ? 1 : 0}); }
                pi++;
            }
        } else if (tab == 2) {
            String id = RESOURCES[Math.min(sel, RESOURCES.length - 1)][0];
            addSection("carnet.res.where", "carnet.res." + id + ".where", w);
            addSection("carnet.res.use", "carnet.res." + id + ".use", w);
        }
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    /** Ressources : sous-titre (marqué -1) puis texte. */
    private void addSection(String head, String body, int w) {
        lines.add(FormattedCharSequence.forward(WSLang.t(head), Style.EMPTY));
        lineMeta.add(new int[]{-1, 0});
        for (String para : ("§7" + WSLang.t(body)).split("\n")) {
            if (para.isBlank()) continue;
            for (FormattedCharSequence l : font.split(ink(para), w)) { lines.add(l); lineMeta.add(new int[]{0, 0}); }
        }
        lines.add(FormattedCharSequence.EMPTY);
        lineMeta.add(new int[]{0, 0});
    }

    private int textTop() { return PY() + 34; }
    private int textBottom() { return PY() + PH() - (tab == 0 ? 40 : 10); }
    private int lineH(int i) { return lineMeta.get(i)[0] == -1 ? 16 : lineMeta.get(i)[1] == 1 && i > 0 ? 13 : 10; }

    private int textHeight() {
        int h = 0;
        for (int i = 0; i < lines.size(); i++) h += lineH(i);
        return h;
    }

    private int maxScroll() {
        int view = (tab == 1 || tab == 3 ? PY() + PH() - 6 - (PY() + 28) : textBottom() - textTop());
        int total = tab == 1 ? objectives.size() * 36 : tab == 3 ? villages.size() * 30 : textHeight();
        return Math.max(0, total - view);
    }

    // ─── Interaction ───

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn != 0) return super.mouseClicked(mx, my, btn);
        for (int t = 0; t < TABS.length; t++) {
            int tx = L + 24 + t * tabStep(), th = t == tab ? 17 : 14;
            if (UiKit.in(mx, my, tx, T - th, tabW(), th)) { switchTab(t); return true; }
        }
        if (tab == 0 || tab == 2) {
            int y0 = PY() + 28;
            int step = tab == 0 ? 15 : 14;
            if (mx >= PX() + 6 && mx < PX() + LEFT_W + 6) {
                int row = (int) Math.floor((my - y0) / step);
                if (my >= y0 && row >= 0 && row < listSize()) { sel = row; scroll = 0; rebuildText(); click(); return true; }
            }
        }
        if (tab == 0) {
            int by = PY() + PH() - 34;
            if (UiKit.in(mx, my, RX(), by, font.width(WSLang.t("carnet.see_codex")) + 12, 11)) { CodexScreen.openAt(this, START[sel][1]); return true; }
            if ("kingdom".equals(START[sel][0]) && UiKit.in(mx, my, RX() + font.width(WSLang.t("carnet.see_codex")) + 24, by, font.width(WSLang.t("carnet.kingdom_cycle_link")) + 4, 11)) {
                Minecraft.getInstance().setScreen(new KingdomCycleScreen(this));
                return true;
            }
            int ny = PY() + PH() - 18, cx = RX() + RW() / 2;
            if (UiKit.in(mx, my, cx - 34, ny - 2, 12, 12)) { step(-1); return true; }
            if (UiKit.in(mx, my, cx + 22, ny - 2, 12, 12)) { step(1); return true; }
        }
        return super.mouseClicked(mx, my, btn);
    }

    private void step(int d) {
        sel = Math.floorMod(sel + d, START.length);
        scroll = 0;
        rebuildText();
        click();
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 1.0F));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(delta) * 18));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (tab == 0 && (key == 263 || key == 262)) { step(key == 263 ? -1 : 1); return true; }
        return super.keyPressed(key, sc, mods);
    }

    // ─── Rendu ───

    private void tile(GuiGraphics g, ResourceLocation tex, int x0, int y0, int x1, int y1, int size) {
        for (int y = y0; y < y1; y += size)
            for (int x = x0; x < x1; x += size) {
                int w = Math.min(size, x1 - x), h = Math.min(size, y1 - y);
                g.blit(tex, x, y, 0, 0, w, h, size, size);
            }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        // Rubans d'onglets (derrière la couverture : l'actif dépasse plus)
        for (int t = 0; t < TABS.length; t++) {
            int tx = L + 24 + t * tabStep(), tw = tabW(), th = t == tab ? 17 : 14, col = 0xFF000000 | TAB_COLOR[t];
            g.fill(tx, T - th, tx + tw, T + 2, t == tab ? col : UiKit.dim(col, 0.8f));
            g.fill(tx, T - th, tx + tw, T - th + 1, UiKit.dim(col, 1.25f) | 0xFF000000);
            UiKit.item(g, TAB_ICON[t], tx + 4, T - th + 2, 12);
            String tl = WSLang.t("carnet.tab." + TABS[t]);
            if (font.width(tl) > tw - 21) tl = font.plainSubstrByWidth(tl, tw - 25) + "…";
            g.drawString(font, tl, tx + 19, T - th + 4, 0xFFFFFFFF, true);
        }
        // Couverture en cuir + élastique
        tile(g, LEATHER, L, T, L + W, T + H, 32);
        g.renderOutline(L, T, W, H, 0xFF3A1E14);
        g.fill(L + W - 18, T, L + W - 12, T + H, 0xFF28160E);
        // Page en papier, assombrie sur les bords
        int px = PX(), py = PY(), pw = PW(), ph = PH();
        tile(g, PAPER, px, py, px + pw, py + ph, 128);
        for (int k = 0; k < 6; k++) {
            int a = (int) (26 * (1 - k / 6f)) << 24;
            g.fill(px + k, py, px + k + 1, py + ph, a);
            g.fill(px + pw - k - 1, py, px + pw - k, py + ph, a);
            g.fill(px, py + k, px + pw, py + k + 1, a);
            g.fill(px, py + ph - k - 1, px + pw, py + ph - k, a);
        }
        switch (tab) {
            case 0 -> renderStart(g, mx, my);
            case 1 -> renderObjectives(g, mx, my);
            case 3 -> renderVillages(g);
            default -> renderResources(g, mx, my);
        }
        super.render(g, mx, my, pt);
    }

    /** Colonne de gauche (Démarrage, Ressources) : sommaire, ligne pointillée. */
    private void renderSummary(GuiGraphics g, int mx, int my, boolean numbered) {
        int px = PX(), py = PY();
        UiKit.cz(g, font, WSLang.t("carnet.summary"), px + 10, py + 10, 9f, 0xFF000000 | INK_RED, false);
        int step = numbered ? 15 : 14;
        for (int i = 0; i < listSize(); i++) {
            int y = py + 28 + i * step;
            boolean cur = i == sel, hv = UiKit.in(mx, my, px + 6, y, LEFT_W, step);
            String icon = numbered ? START[i][2] : RESOURCES[i][1];
            UiKit.item(g, icon, px + 12, y, 12);
            String name = WSLang.t(numbered ? "carnet.start." + START[i][0] + ".t" : "carnet.res." + RESOURCES[i][0]);
            String lab = (numbered ? (i + 1) + ". " : "") + name;
            int maxW = LEFT_W - 24;
            if (font.width(lab) > maxW) lab = font.plainSubstrByWidth(lab, maxW - 6) + "…";
            g.drawString(font, ink((cur ? "§f" : hv ? "§6" : "§7") + lab), px + 28, y + 2, 0xFFFFFFFF, false);
            if (cur) {
                g.fill(px + 28, y + 11, px + 28 + font.width(lab), y + 12, 0xFF000000 | INK_LINK);
                for (int k = 0; k < 4; k++) g.fill(px + 5, y + 2 + k, px + 6 + k, y + 9 - k, 0xFF000000 | INK_LINK);
            }
        }
        for (int y = py + 24; y < py + PH() - 6; y += 3) g.fill(px + LEFT_W + 8, y, px + LEFT_W + 9, y + 1, 0xFFAA8C64);
    }

    private void renderHeader(GuiGraphics g, String icon, String title) {
        int rx = RX();
        UiKit.item(g, icon, rx, PY() + 9, 16);
        UiKit.cz(g, font, title, rx + 21, PY() + 12, 10f, 0xFF000000 | INK_DARK, false);
        g.fill(rx, PY() + 29, rx + RW(), PY() + 30, 0xFF8A6A40);
    }

    private void renderStart(GuiGraphics g, int mx, int my) {
        renderSummary(g, mx, my, true);
        renderHeader(g, START[sel][2], WSLang.t("carnet.start." + START[sel][0] + ".t"));
        renderLines(g);
        int rx = RX(), by = PY() + PH() - 34;
        String link = WSLang.t("carnet.see_codex");
        boolean hv = UiKit.in(mx, my, rx, by, font.width(link) + 12, 11);
        g.drawString(font, ink((hv ? "§6" : "§c") + "» " + link), rx + 2, by + 1, 0xFFFFFFFF, false);
        g.fill(rx, by + 11, rx + font.width("» " + link) + 4, by + 12, 0xFF000000 | INK_LINK);
        if ("kingdom".equals(START[sel][0])) {   // 2.1 → 2.2 : le cycle du Royaume, en lien
            String k = WSLang.t("carnet.kingdom_cycle_link");
            int kx = rx + font.width("» " + link) + 24;
            boolean kh = UiKit.in(mx, my, kx, by, font.width(k) + 4, 11);
            g.drawString(font, ink((kh ? "§6" : "§c") + k), kx, by + 1, 0xFFFFFFFF, false);
            g.fill(kx, by + 11, kx + font.width(k), by + 12, 0xFF000000 | INK_LINK);
        }
        int ny = PY() + PH() - 18, cx = rx + RW() / 2;
        String n = (sel + 1) + " / " + START.length;
        g.drawString(font, ink("§c◀"), cx - 32, ny, 0xFFFFFFFF, false);
        g.drawString(font, ink("§8" + n), cx - font.width(n) / 2, ny, 0xFFFFFFFF, false);
        g.drawString(font, ink("§c▶"), cx + 24, ny, 0xFFFFFFFF, false);
    }

    private void renderResources(GuiGraphics g, int mx, int my) {
        renderSummary(g, mx, my, false);
        renderHeader(g, RESOURCES[sel][1], WSLang.t("carnet.res." + RESOURCES[sel][0]));
        renderLines(g);
    }

    /** Texte de droite : paragraphes avec puce carrée rouge (Démarrage), sous-titres en Cinzel rouge (Ressources). */
    private void renderLines(GuiGraphics g) {
        int top = textTop(), bottom = textBottom(), x = RX();
        g.enableScissor(x - 4, top, x + RW() + 4, bottom);
        int y = top - scroll;
        for (int i = 0; i < lines.size(); i++) {
            int lh = lineH(i);
            int[] meta = lineMeta.get(i);
            if (meta[1] == 1 && i > 0) y += 3;
            if (y + 10 >= top && y <= bottom) {
                if (meta[0] == -1) {
                    StringBuilder sb = new StringBuilder();
                    lines.get(i).accept((idx, st, cp) -> { sb.appendCodePoint(cp); return true; });
                    UiKit.cz(g, font, sb.toString(), x, y + 3, 9f, 0xFF000000 | INK_RED, false);
                } else {
                    if (tab == 0 && meta[1] == 1) g.fill(x, y + 3, x + 3, y + 6, 0xFF000000 | INK_LINK);
                    g.drawString(font, lines.get(i), x + (tab == 0 ? 7 : 0), y, 0xFFFFFFFF, false);
                }
            }
            y += meta[1] == 1 && i > 0 ? lh - 3 : lh;
        }
        g.disableScissor();
    }

    private void renderObjectives(GuiGraphics g, int mx, int my) {
        int px = PX(), py = PY(), pw = PW(), ph = PH();
        // Page lignée, marge rouge
        for (int y = py + 26; y < py + ph - 4; y += 12) g.fill(px + 6, y, px + pw - 6, y + 1, 0xFFC8B896);
        g.fill(px + 34, py + 4, px + 35, py + ph - 4, 0xFFD28C82);
        int done = 0;
        for (CarnetPacket.Obj o : objectives) if (o.done()) done++;
        UiKit.cz(g, font, WSLang.t("carnet.tab.objectives"), px + 42, py + 9, 11f, 0xFF000000 | INK_DARK, false);
        String cnt = done + " / " + objectives.size();
        g.drawString(font, ink("§8" + cnt), px + pw - 12 - font.width(cnt), py + 12, 0xFFFFFFFF, false);
        if (objectives.isEmpty()) {
            g.drawString(font, ink("§7" + WSLang.t("carnet.no_objectives")), px + 42, py + 34, 0xFFFFFFFF, false);
            return;
        }
        int y0 = py + 28, bottom = py + ph - 6;
        g.enableScissor(px + 4, y0, px + pw - 4, bottom);
        for (int i = 0; i < objectives.size(); i++) {
            CarnetPacket.Obj o = objectives.get(i);
            int y = y0 + i * 36 - scroll;
            if (y + 36 < y0 || y > bottom) continue;
            // Case à l'encre, coche verte si fait
            int bx = px + 20, by = y + 4;
            g.renderOutline(bx, by, 9, 9, 0xFF000000 | INK);
            if (o.done()) {
                for (int k = 0; k < 3; k++) g.fill(bx + 1 + k, by + 4 + k, bx + 3 + k, by + 6 + k, 0xFF000000 | INK_GREEN);
                for (int k = 0; k < 6; k++) g.fill(bx + 4 + k, by + 6 - k, bx + 6 + k, by + 8 - k, 0xFF000000 | INK_GREEN);
            }
            UiKit.item(g, o.icon(), px + 40, y + 2, 12);
            String name = WSLang.t("carnet.obj." + o.id());
            g.drawString(font, ink((o.done() ? "§8" : "§f") + name), px + 56, y + 4, 0xFFFFFFFF, false);
            if (o.done()) g.fill(px + 56, y + 8, px + 56 + font.width(name), y + 9, 0xFF000000 | INK_MUTED);
            // Récompenses à droite
            int rx = px + pw - 12;
            for (int k = o.items().size() - 1; k >= 0; k--) {
                String c = "×" + o.counts().get(k);
                rx -= font.width(c);
                g.drawString(font, ink("§8" + c), rx, y + 4, 0xFFFFFFFF, false);
                rx -= 13;
                UiKit.item(g, o.items().get(k), rx, y + 2, 12);
                rx -= 4;
            }
            if (o.pr() > 0) {
                String pr = WSLang.t("carnet.reward.pr", o.pr());
                rx -= font.width(pr);
                g.drawString(font, ink((o.done() ? "§8" : "§6") + pr), rx, y + 4, 0xFFFFFFFF, false);
            }
            // Description, progression
            boolean bar = o.threshold() > 1;
            String desc = WSLang.t("carnet.obj." + o.id() + ".d");
            int dw = pw - 56 - 12 - (bar ? 66 : 0);
            if (font.width(desc) > dw) desc = font.plainSubstrByWidth(desc, dw - 6) + "…";
            g.drawString(font, ink("§8" + desc), px + 56, y + 16, 0xFFFFFFFF, false);
            if (bar) {
                int gx = px + pw - 12 - 56, gy = y + 18;
                g.renderOutline(gx - 1, gy - 1, 58, 6, 0xFF000000 | INK);
                g.fill(gx, gy, gx + (int) (56 * Math.min(1.0, o.progress() / (double) o.threshold())), gy + 4, 0xFF000000 | INK_LINK);
                String p = Math.min(o.progress(), o.threshold()) + "/" + o.threshold();
                g.drawString(font, ink("§8" + p), gx + 56 - font.width(p), gy + 6, 0xFFFFFFFF, false);
            }
        }
        g.disableScissor();
    }

    /** 2.3 — Villages connus : nom, distance, menace (jauge), rumeur / attaque due, invasions repoussées et perdues. */
    private void renderVillages(GuiGraphics g) {
        int px = PX(), py = PY(), pw = PW(), ph = PH();
        for (int y = py + 26; y < py + ph - 4; y += 12) g.fill(px + 6, y, px + pw - 6, y + 1, 0xFFC8B896);
        UiKit.cz(g, font, WSLang.t("carnet.tab.villages"), px + 12, py + 9, 11f, 0xFF000000 | INK_DARK, false);
        if (villages.isEmpty()) {
            int y = py + 34;
            for (FormattedCharSequence l : font.split(ink("§7" + WSLang.t("carnet.villages.none")), pw - 24)) {
                g.drawString(font, l, px + 12, y, 0xFFFFFFFF, false);
                y += 11;
            }
            return;
        }
        int y0 = py + 28, bottom = py + ph - 6;
        g.enableScissor(px + 4, y0, px + pw - 4, bottom);
        for (int i = 0; i < villages.size(); i++) {
            CarnetPacket.Village v = villages.get(i);
            int y = y0 + i * 30 - scroll;
            if (y + 30 < y0 || y > bottom) continue;
            UiKit.item(g, "hearth".equals(v.kind()) ? "wavesurvivor:hearth_core" : "hearth_light".equals(v.kind()) ? "minecraft:red_bed" : "minecraft:bell", px + 12, y + 2, 12);
            g.drawString(font, ink("§f" + v.name()), px + 30, y + 4, 0xFFFFFFFF, false);
            String dist = v.distance() < 0 ? WSLang.t("carnet.villages.other_dim") : WSLang.t("carnet.villages.dist", v.distance());
            String status = v.pending() ? "§c" + WSLang.t("carnet.villages.pending")
                    : v.rumorDays() >= 0 ? "§6" + WSLang.t("carnet.villages.rumor", Math.max(1, v.rumorDays())) : "";
            String line2 = "§8" + dist + "  ·  " + WSLang.t("carnet.villages.record", v.won(), v.lost()) + (status.isEmpty() ? "" : "  ·  " + status);
            g.drawString(font, ink(line2), px + 30, y + 16, 0xFFFFFFFF, false);
            // Jauge de menace à droite
            int gw = 70, gx = px + pw - 14 - gw, gy = y + 5;
            g.renderOutline(gx - 1, gy - 1, gw + 2, 6, 0xFF000000 | INK);
            int col = v.threat() >= 75 ? INK_RED : v.threat() >= 40 ? INK_CMD : INK_GREEN;
            g.fill(gx, gy, gx + gw * Math.min(100, v.threat()) / 100, gy + 4, 0xFF000000 | col);
            String pc = v.threat() + " %";
            g.drawString(font, ink("§8" + pc), gx - 6 - font.width(pc), y + 4, 0xFFFFFFFF, false);
        }
        g.disableScissor();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
