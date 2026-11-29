package com.wavesurvivor.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ConquestPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 2.2 — Écran de carte de la Conquête (§5), en images pré-rendues (kit « plateau + pions », docs/conquete/kit_carte/FICHE_CARTE_CONQUETE.md).
 * <p>
 * Tout le placement vient de textures/gui/conquest/layout.json (ancres, tailles, vecteurs de projection, couleurs) : plateau 2400 × 1350
 * affiché en mode « cover », îles posées par projection (colonne = rangée − rangée courante, voie), ponts choisis parmi les variantes
 * pré-rendues, anneaux et plaques teintés selon l'état. L'interface (titre, trophées, fiche, boutons) reprend la maquette de référence
 * 1600 × 900, en Cinzel (titres, noms, boutons) et Inter (corps). La logique (paquets, votes, boutons, textes) ne change pas.
 */
@OnlyIn(Dist.CLIENT)
public class ConquestMapScreen extends Screen {

    // Types (même ordre que ConquestMap.Type) : ce sont aussi les clés des îles et des icônes du kit
    private static final String[] TYPES = {"combat", "sanctuary", "treasure", "merchant", "cursed", "boss", "camp", "pact", "event"};
    private static final int MERCHANT = 3, BOSS = 5;
    private static final String DIR = "textures/gui/conquest/";
    /** Couleurs des joueurs (pastilles de vote). */
    private static final int[] VOTER = {0x50A0EB, 0xEB913C, 0x6BD66B, 0xFF5C5C, 0xB57BFF, 0xFFE15C, 0x5CE0E0, 0xFF7BC8};
    /** Fonds des boutons (fiche §5). */
    private static final int LAUNCH_FILL = 0x123C3A, CASH_FILL = 0x2C2214, LAUNCH_TEXT = 0xDCFFFA, CASH_TEXT = 0xFAE8BE, NO_VOTE = 0x464856;

    private ConquestPackets.MapOpen data;
    private final Layout L;
    private int selected = -1, hovered = -1;
    /** 2.2 — Mini-étendards des votants affichés (zone, vote) : infobulle au survol. */
    private final List<Object[]> voteHits = new ArrayList<>();
    private float pt;
    private boolean confirmCash;
    private long lastClick;
    private Button launch, cash;

    // Cadrage du plateau (recalculé à chaque image)
    private float k = 1, offX, offY, ms = 0.9f, origX, origY;
    /** Échelle de l'interface : 1 px de la maquette 1600 × 900 → u px d'écran. */
    private float u = 1;
    private final Map<Integer, int[]> labels = new HashMap<>();

    private ConquestMapScreen(ConquestPackets.MapOpen data) {
        super(Component.literal(WSLang.t("conquest.map.title")));
        this.data = data;
        this.L = Layout.load();
        pickDefault();
    }

    /** Paquet reçu : ouvre l'écran ou le met à jour. */
    public static void receive(ConquestPackets.MapOpen pkt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ConquestMapScreen s) {
            s.data = pkt;
            s.pickDefault();
            s.refreshButtons();
        } else mc.setScreen(new ConquestMapScreen(pkt));
    }

    /** Vote terminé : les écrans de la Conquête se ferment. */
    public static void closeAll() {
        ConquestEventScreen.forget();
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ConquestMapScreen || mc.screen instanceof ConquestEventScreen) mc.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ─── Données ───

    private ConquestPackets.NodeView node(int id) {
        for (ConquestPackets.NodeView n : data.nodes) if (n.id() == id) return n;
        return null;
    }

    private static boolean boss(ConquestPackets.NodeView n) { return n.type() == BOSS; }

    /** Bonus de conquête d'un type (réglages de la horde, envoyés dans le paquet). */
    private float bonus(int type) { return type >= 0 && type < data.typeBonus.length ? data.typeBonus[type] : 0; }

    /** Texte d'un bonus de conquête : PR de fin (Combat, Trésor, Maudite), relances (Sanctuaire), remise (Marchand), vies (Boss). */
    private static String bonusText(int type, float v) {
        if (v <= 0) return "";
        String n = v == Math.rint(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%.1f", v);
        return switch (type) {
            case 0, 2, 4 -> WSLang.t("conquest.map.nb.pr", n);
            case 1 -> WSLang.t("conquest.map.nb.reroll", n);
            case MERCHANT -> WSLang.t("conquest.map.nb.discount", n);
            case BOSS -> WSLang.t("conquest.map.nb.lives", n);
            default -> "";
        };
    }

    /** Aucune île présélectionnée : le joueur choisit lui-même (on oublie seulement un choix devenu impossible). */
    private void pickDefault() {
        if (selected >= 0 && (node(selected) == null || node(selected).state() != 3)) selected = -1;
    }

    /** Île en tête du vote (sinon l'île choisie) : son pont s'allume. */
    private int target() {
        Map<Integer, Integer> count = new HashMap<>();
        int best = -1, bc = 0;
        for (ConquestPackets.VoteView v : data.votes) {
            if (node(v.option()) == null) continue;
            int c = count.merge(v.option(), 1, Integer::sum);
            if (c > bc) { bc = c; best = v.option(); }
        }
        return best >= 0 ? best : selected;
    }

    /** Clé d'île / d'icône du kit. */
    private static String key(ConquestPackets.NodeView n) { return n.type() < 0 || n.type() >= TYPES.length ? "unknown" : TYPES[n.type()]; }

    /**
     * 2.2 — Sprite de l'île : une île de combat révélée (thème envoyé par le serveur) prend l'image de son thème
     * (« combat_frost »…) si le layout en a une ; île non révélée, thème perso sans image ou autre type : comme avant.
     */
    private String islandKey(ConquestPackets.NodeView n) {
        String k = key(n);
        if (!"combat".equals(k) || n.theme() == null || n.theme().isEmpty()) return k;
        String t = "combat_" + n.theme();
        return L.islands.containsKey(t) ? t : k;
    }

    private static String iconKey(ConquestPackets.NodeView n) { return n.state() == 1 || n.state() == 2 ? "conquered" : key(n); }

    /** Couleur d'état (anneau, plaque, halo) — fiche §4. */
    private int stateColor(ConquestPackets.NodeView n) {
        if (n.state() == 1) return L.color("visited");
        if (n.state() == 2) return L.color("current");
        if (n.state() == 3 && (n.id() == hovered || n.id() == selected || n.id() == target())) return L.color("selected");
        if (boss(n)) return L.color("boss");
        return n.state() == 3 ? L.color("available") : L.color("locked");
    }

    // ─── Projection (fiche §2) ───

    /** Position d'une île sur le plateau (px du plateau, échelle 1). */
    private float[] pos(ConquestPackets.NodeView n) {
        float col = n.row() - data.curRow, z = (0.5f - n.lane()) * L.laneWidth;
        return new float[]{origX + ms * (col * L.colVec[0] + z * L.zVec[0]), origY + ms * (col * L.colVec[1] + z * L.zVec[1])};
    }

    private float sx(float px) { return offX + px * k; }

    private float sy(float py) { return offY + py * k; }

    /** Cadrage : plateau en « cover », puis échelle et origine de la carte (défaut du kit, recadré seulement si tout ne tient pas). */
    private void frame() {
        k = Math.max(width / (float) L.boardW, height / (float) L.boardH);
        offX = (width - L.boardW * k) / 2f;
        offY = (height - L.boardH * k) / 2f;
        u = Math.min(width / 1600f, height / 900f);
        // Boîte des sprites relative à l'origine, à l'échelle 1
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (ConquestPackets.NodeView n : data.nodes) {
            float col = n.row() - data.curRow, z = (0.5f - n.lane()) * L.laneWidth;
            float rx = col * L.colVec[0] + z * L.zVec[0], ry = col * L.colVec[1] + z * L.zVec[1];
            Layout.Sprite s = L.island(islandKey(n));
            minX = Math.min(minX, rx - s.ax);
            maxX = Math.max(maxX, rx - s.ax + s.w);
            minY = Math.min(minY, ry - s.ay);
            maxY = Math.max(maxY, ry - s.ay + s.h + 60);   // + plaque de nom
        }
        ms = L.mapScale;
        origX = 1200 - ms * 2 * L.colVec[0];
        origY = 810 - ms * 2 * L.colVec[1];
        if (minX == Float.MAX_VALUE) return;
        // Zone libre du plateau (entre les panneaux du haut et les boutons) : px du plateau visibles à l'écran
        float ax0 = (0 - offX) / k + 30, ax1 = (width - offX) / k - 30, ay0 = (300 * u - offY) / k, ay1 = (height - offY) / k - 20;
        boolean fits = origX + ms * minX >= ax0 && origX + ms * maxX <= ax1 && origY + ms * minY >= ay0 && origY + ms * maxY <= ay1;
        if (fits) return;
        ms = Math.max(0.75f, Math.min(1.0f, Math.min((ax1 - ax0) / (maxX - minX), (ay1 - ay0) / (maxY - minY))));
        origX = (ax0 + ax1) / 2f - ms * (minX + maxX) / 2f;
        origY = (ay0 + ay1) / 2f - ms * (minY + maxY) / 2f;
    }

    // ─── Dessin de base ───

    private final Set<ResourceLocation> prepared = new HashSet<>();

    private static ResourceLocation tex(String path) { return new ResourceLocation(WaveSurvivorMod.MODID, DIR + path); }

    /** Filtrage linéaire (pas de crénelage une fois réduit). */
    private void prep(ResourceLocation rl) {
        if (!prepared.add(rl)) return;
        try {
            Minecraft.getInstance().getTextureManager().getTexture(rl).setFilter(true, false);
        } catch (Exception ignored) {}
    }

    /** Image entière posée dans un rectangle d'écran (flottant), teintée (rgb) et transparente (a). */
    private void sprite(GuiGraphics g, String path, float x, float y, float w, float h, int rgb, float a) {
        ResourceLocation rl = tex(path);
        int[] sz = L.size(path);
        region(g, rl, x, y, w, h, 0, 0, sz[0], sz[1], sz[0], sz[1], rgb, a);
    }

    private void region(GuiGraphics g, ResourceLocation rl, float x, float y, float w, float h, int u0, int v0, int uw, int vh, int tw, int th, int rgb, float a) {
        if (w <= 0 || h <= 0 || uw <= 0 || vh <= 0) return;
        prep(rl);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f, a);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w / uw, h / vh, 1);
        g.blit(rl, 0, 0, uw, vh, u0, v0, uw, vh, tw, th);
        g.pose().popPose();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /**
     * Cadre 9-slice (fiche §5) autour du rectangle voulu (x, y, w, h) : texture 64 × 64, bordure de 20 px, marge extérieure de 8 px déjà
     * comprise (le cadre est dessiné 8 px de texture plus grand de chaque côté). t = px d'écran par px de texture.
     */
    private void nine(GuiGraphics g, String path, float x, float y, float w, float h, float t, int rgb, float a) {
        ResourceLocation rl = tex(path);
        int[] sz = L.size(path);
        int s = sz[0], b = L.border;
        float m = L.margin * t, bo = b * t;
        float X = x - m, Y = y - m, W = w + 2 * m, H = h + 2 * m;
        int[][] src = {{0, b}, {b, s - b}, {s - b, s}};
        float[][] dx = {{X, bo}, {X + bo, W - 2 * bo}, {X + W - bo, bo}}, dy = {{Y, bo}, {Y + bo, H - 2 * bo}, {Y + H - bo, bo}};
        for (int j = 0; j < 3; j++)
            for (int i = 0; i < 3; i++)
                region(g, rl, dx[i][0], dy[j][0], dx[i][1], dy[j][1], src[i][0], src[j][0], src[i][1] - src[i][0], src[j][1] - src[j][0], s, s, rgb, a);
    }

    /** Panneau : fond encre + liseré teinté. */
    private void panel(GuiGraphics g, String kind, float x, float y, float w, float h, float t, int accent, float alpha) {
        nine(g, "ui/" + kind + "_fill.png", x, y, w, h, t, L.ink, alpha);
        nine(g, "ui/" + kind + "_frame.png", x, y, w, h, t, accent, 1f);
    }

    private MutableComponent styled(String s, String font) {
        ResourceLocation f = L.font(font);
        return Component.literal(s).withStyle(st -> st.withFont(f));
    }

    /** Taille de dessin pour une police : px d'écran voulus (corps) / taille de la police. */
    private float fscale(String font, float px) { return px / L.fontSize(font); }

    /** Largeur à l'écran d'un texte dans une police et une taille (px d'écran). */
    private float textW(String s, String font, float px) { return this.font.width(styled(s, font)) * fscale(font, px); }

    /** Texte dans une police (cinzel, cinzel_title, inter, inter_bold), taille en px d'écran ; ombre portée en option. */
    private void text(GuiGraphics g, String s, String font, float px, float x, float y, int rgb, boolean shadow) {
        float sc = fscale(font, px);
        Component c = styled(s, font);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(sc, sc, 1);
        if (shadow) {
            float o = 1.33f * u / sc;
            g.pose().pushPose();
            g.pose().translate(o, o, 0);
            g.drawString(this.font, c, 0, 0, 0xBE000000, false);
            g.pose().popPose();
        }
        g.drawString(this.font, c, 0, 0, 0xFF000000 | rgb, false);
        g.pose().popPose();
    }

    private void icon(GuiGraphics g, String key, float x, float y, float size, int rgb) {
        sprite(g, "icons/" + key + ".png", x, y, size, size, rgb, 1f);
    }

    // ─── Boutons ───

    @Override
    protected void init() {
        frame();
        launch = addRenderableWidget(new FancyButton(Math.round(width - 600 * u), Math.round(height - 92 * u), Math.round(270 * u), Math.round(58 * u),
                Component.literal(WSLang.t("conquest.map.launch")), b -> launchVote(), L.teal, LAUNCH_FILL, LAUNCH_TEXT));
        cash = addRenderableWidget(new FancyButton(Math.round(width - 310 * u), Math.round(height - 92 * u), Math.round(280 * u), Math.round(58 * u),
                Component.literal(WSLang.t("conquest.map.cash")), b -> cashVote(), L.gold, CASH_FILL, CASH_TEXT));
        int nb = 0;
        for (int v : data.owned.values()) nb += v;
        blessBtn = addRenderableWidget(new FancyButton(Math.round(30 * u), Math.round(height - 150 * u), Math.round(260 * u), Math.round(48 * u),
                Component.literal(WSLang.t("conquest.map.bless_tab", nb)), b -> { showBless = !showBless; blessScroll = 0; }, L.gold, CASH_FILL, CASH_TEXT));
        refreshButtons();
    }

    /** 2.2 — Onglet « Bénédictions » : panneau ouvert, première ligne affichée. */
    private FancyButton blessBtn;
    private boolean showBless;
    private int blessScroll;

    /** Panneau des bénédictions (style de la carte) : bonus cumulés à gauche, bénédictions à droite. */
    private void drawBlessings(GuiGraphics g) {
        if (!showBless) return;
        List<List<String>> l = BlessingSummaryScreen.lines(data.owned);
        float x0 = X(380), y0 = X(128), w = Math.min(width - X(810), X(820)), h = height - X(128) - X(170);
        panel(g, "panel", x0, y0, w, h, 0.5f * u, L.gold, 0.92f);
        text(g, WSLang.t("conquest.map.bless_title"), "heading", 22 * u, x0 + X(24), y0 + X(16), L.gold, false);
        sprite(g, "ui/separator.png", x0 + X(22), y0 + X(52), w - X(44), X(2.7f), L.gold, 0.6f);
        if (data.owned.isEmpty()) {
            text(g, WSLang.t("bless.mine_none"), "body", 16 * u, x0 + X(24), y0 + X(70), L.muted, false);
            return;
        }
        float colW = (w - X(72)) / 2, ly = y0 + X(66), lh = X(22);
        int rows = Math.max(1, (int) ((h - X(86)) / lh));
        text(g, WSLang.t("conquest.map.bless_totals"), "body_bold", 15 * u, x0 + X(24), ly, L.teal, false);
        text(g, WSLang.t("conquest.map.bless_list"), "body_bold", 15 * u, x0 + X(48) + colW, ly, L.teal, false);
        ly += lh * 1.3f;
        rows -= 1;
        for (int c = 0; c < 2; c++) {
            List<String> col = l.get(c);
            int from = Math.min(blessScroll, Math.max(0, col.size() - rows));
            for (int i = 0; i < rows && from + i < col.size(); i++) {
                String s = col.get(from + i);
                float maxW = colW;
                while (s.length() > 4 && textW(s, "body", 14 * u) > maxW) s = s.substring(0, s.length() - 2);
                text(g, s, "body", 14 * u, x0 + X(24) + c * (colW + X(24)), ly + i * lh, c == 0 ? 0x8FE3A0 : L.text, false);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (showBless) {
            blessScroll = Math.max(0, blessScroll - (int) Math.signum(delta));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    private void refreshButtons() {
        if (launch == null) return;
        if (blessBtn != null) {
            int nb = 0;
            for (int v : data.owned.values()) nb += v;
            blessBtn.setMessage(Component.literal(WSLang.t("conquest.map.bless_tab", nb)));
        }
        launch.active = data.canVote && selected >= 0;
        cash.active = data.canVote;
        cash.visible = data.fortressN > 0;   // 2.2 : choix de la première forteresse, rien à encaisser
        cash.setMessage(Component.literal(WSLang.t(confirmCash ? "conquest.map.cash_confirm" : "conquest.map.cash")));
    }

    private void launchVote() {
        if (selected < 0 || !data.canVote) return;
        NetworkHandler.CHANNEL.sendToServer(new ConquestPackets.Vote(0, selected));
    }

    private void cashVote() {
        if (!data.canVote) return;
        if (!confirmCash) {
            confirmCash = true;
            refreshButtons();
            return;
        }
        confirmCash = false;
        NetworkHandler.CHANNEL.sendToServer(new ConquestPackets.Vote(0, -2));
    }

    /** Bouton du kit : fond teinté, liseré, halo au survol, texte en Cinzel. */
    private final class FancyButton extends Button {
        private final int accent, fill, txt;

        FancyButton(int x, int y, int w, int h, Component msg, OnPress press, int accent, int fill, int txt) {
            super(x, y, w, h, msg, press, DEFAULT_NARRATION);
            this.accent = accent;
            this.fill = fill;
            this.txt = txt;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            float t = 0.5f * u;
            boolean hov = active && isHoveredOrFocused();
            if (hov) nine(g, "ui/button_glow.png", getX(), getY(), width, height, t, accent, 0.9f);
            nine(g, "ui/button_fill.png", getX(), getY(), width, height, t, active ? fill : 0x1A1D24, 0.92f);
            nine(g, "ui/button_frame.png", getX(), getY(), width, height, t, active ? accent : 0x4A5060, 1f);
            String s = getMessage().getString();
            float px = 20 * u;
            text(g, s, "heading", px, getX() + (width - textW(s, "heading", px)) / 2f, getY() + height / 2f - 0.35f * px, active ? (hov ? 0xFFFFFF : txt) : 0x6A7080, false);   // centre des capitales Cinzel ≈ 0,35 × taille sous y
        }
    }

    // ─── Rendu (fiche §3) ───

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        frame();
        this.pt = pt;
        voteHits.clear();
        hovered = pick(mx, my);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float time = (System.currentTimeMillis() % 3_600_000L) / 1000f;
        // 1. Ciel
        sprite(g, L.board, offX, offY, L.boardW * k, L.boardH * k, 0xFFFFFF, 1f);
        // 2. Nuages qui défilent (≈ 6 px/s, deux blits pour boucler)
        int[] cs = L.size(L.clouds);
        float cw = cs[0] * 3f, chh = cs[1] * 3f, shift = (time * 6f) % cw;
        for (int i = 0; i < 2; i++)
            sprite(g, L.clouds, sx(-300 - shift + i * cw), sy(120), cw * k, chh * k, 0xC8D7FF, 0.18f);
        // 3-4. Ponts puis runes
        int tgt = target();
        List<float[]> lit = new ArrayList<>();
        for (ConquestPackets.NodeView a : data.nodes) {
            float[] pa = pos(a);
            for (int nid : a.next()) {
                ConquestPackets.NodeView b = node(nid);
                if (b == null) continue;
                Layout.Bridge e = L.bridge(a.lane(), b.lane(), boss(a), boss(b));
                if (e == null) continue;
                blitAnchored(g, e.plank, e.pax, e.pay, pa, 0xFFFFFF, 1f);
                boolean on = a.state() == 1 && (b.state() == 1 || b.state() == 2) || a.state() == 2 && nid == tgt;
                if (on) lit.add(new float[]{L.bridges.indexOf(e), pa[0], pa[1]});
            }
        }
        float pulse = 0.75f + 0.25f * (float) Math.sin(time * 2.5f);
        for (float[] l : lit) {
            Layout.Bridge e = L.bridges.get((int) l[0]);
            for (int i = 0; i < 2; i++) blitAnchored(g, e.runes, e.rax, e.ray, new float[]{l[1], l[2]}, 0xFFFFFF, pulse);
        }
        // 5. Îles, de la plus lointaine à la plus proche : halo, sprite, anneau
        List<ConquestPackets.NodeView> order = new ArrayList<>(data.nodes);
        order.sort((x, y) -> Float.compare(pos(x)[1], pos(y)[1]));
        for (ConquestPackets.NodeView n : order) {
            float[] p = pos(n);
            int col = stateColor(n);
            if (n.state() == 3 && (n.id() == hovered || n.id() == selected)) {
                float f = boss(n) ? 1.6f : 1f, hw = 330 * ms * f, hh = 165 * ms * f;
                sprite(g, L.halo, sx(p[0] - hw / 2), sy(p[1] - hh / 2 + 10 * ms), hw * k, hh * k, col, 0.55f);
            }
            Layout.Sprite s = L.island(islandKey(n));
            boolean locked = n.state() == 0 && !boss(n);
            int shade = locked ? rgb(0.62f, 0.64f, 0.75f) : n.state() == 1 ? rgb(0.8f, 0.85f, 0.9f) : 0xFFFFFF;
            blitAnchored(g, s.file, s.ax, s.ay, p, shade, 1f);
            Layout.Sprite r = boss(n) ? L.ringLarge : L.ring;
            float ra = locked ? 0.55f : n.state() == 1 ? 0.5f : 1f;
            blitAnchored(g, r.file, r.ax, r.ay, p, col, ra);
        }
        // 6. Plaques de nom sur le flanc rocheux
        drawTags(g);
        // 7. Vignette
        sprite(g, L.vignette, offX, offY, L.boardW * k, L.boardH * k, 0xFFFFFF, 1f);
        // 8. Interface
        drawTitle(g);
        drawTrophies(g);
        drawCard(g);
        drawVoteLine(g);
        drawBlessings(g);
        super.render(g, mx, my, pt);
        for (Object[] h : voteHits) {   // 2.2 : pseudo, étendard et niveau du votant survolé
            int[] r = (int[]) h[0];
            if (mx < r[0] || mx >= r[2] || my < r[1] || my >= r[3]) continue;
            ConquestPackets.VoteView v = (ConquestPackets.VoteView) h[1];
            com.wavesurvivor.horde.conquest.ConquestBanner[] all = com.wavesurvivor.horde.conquest.ConquestBanner.values();
            String bn = WSLang.t("conquest.banner." + all[Math.max(0, Math.min(all.length - 1, v.banner()))].id);
            g.renderTooltip(font, Component.literal(v.name() + " — " + bn + " " + BannerArt.levelText(v.level())), mx, my);
            break;
        }
    }

    private static int rgb(float r, float gr, float b) { return (int) (r * 255) << 16 | (int) (gr * 255) << 8 | (int) (b * 255); }

    /** Sprite du plateau posé sur un point (ancre), à l'échelle de la carte. */
    private void blitAnchored(GuiGraphics g, String path, float ax, float ay, float[] p, int rgb, float a) {
        int[] sz = L.size(path);
        float S = ms * k;
        sprite(g, path, sx(p[0]) - ax * S, sy(p[1]) - ay * S, sz[0] * S, sz[1] * S, rgb, a);
    }

    // ─── Plaques ───

    private String typeName(ConquestPackets.NodeView n) {
        return n.type() < 0 ? WSLang.t("conquest.map.unknown") : WSLang.t("conquest.type." + TYPES[n.type()]);
    }

    private String subLine(ConquestPackets.NodeView n) {
        if (n.state() == 2) return WSLang.t("conquest.map.here");
        if (n.state() == 1) return WSLang.t("conquest.map.conquered");
        if (n.type() >= 6) return WSLang.t("conquest.map.stop");
        if (n.n() <= 0) return WSLang.t("conquest.map.far");
        return WSLang.t(n.type() == BOSS ? "conquest.map.fortress_boss" : "conquest.map.fortress", n.n());
    }

    /** Plaques (en px du plateau ; 1 px de maquette = 1,5 px du plateau) : fond encre 82 %, liseré d'état, icône + nom en Cinzel. */
    private void drawTags(GuiGraphics g) {
        labels.clear();
        float G = 1.5f * k;   // px d'écran par px de maquette, à l'échelle du plateau
        for (ConquestPackets.NodeView n : data.nodes) {
            if (n.state() == 1) continue;
            float[] p = pos(n);
            int col = stateColor(n);
            String title = typeName(n);
            float px = 15 * G;
            float w = textW(title, "heading", px) + 44 * G, h = 26 * G;
            float x0 = sx(p[0]) - w / 2, y0 = sy(p[1] + (boss(n) ? 118 : 66) * ms);
            panel(g, "tag", x0, y0, w, h, 0.5f * G, col, 0.82f);
            icon(g, iconKey(n), x0 + 8 * G, y0 + 5 * G, 16 * G, col);
            text(g, title, "heading", px, x0 + 30 * G, y0 + 4 * G, col, false);
            labels.put(n.id(), new int[]{(int) x0, (int) y0, (int) (x0 + w), (int) (y0 + h)});
            if ((n.flags() & 1) != 0) {   // crâne blanc teinté de rouge ; icône rouge d'origine pour le combat final
                boolean fin = (n.flags() & 2) != 0;
                icon(g, fin ? "nemesis_final" : "nemesis", x0 + w + 3 * G, y0 + 3 * G, 20 * G, fin ? 0xFFFFFF : 0xFF4A4A);
            }   // 2.2 : le Némésis rôde ici
            // 2.2 — Votes sur cette île : le mini-étendard de chaque votant (et sa tête), à droite de la plaque
            List<ConquestPackets.VoteView> here = new ArrayList<>();
            for (ConquestPackets.VoteView v : data.votes) if (v.option() == n.id()) here.add(v);
            float bs = 0.42f * G, step = 54 * bs + 3 * G;
            if (here.size() > 3) step *= 0.4f;   // à partir de 4 : décalés de 60 %
            float vx = x0 + w + ((n.flags() & 1) != 0 ? 26 : 4) * G;
            for (ConquestPackets.VoteView v : here) {
                int[] r = BannerArt.voter(g, v, vx, y0 - 4 * G, bs, BannerArt.time(pt), 1f);
                voteHits.add(new Object[]{r, v});
                vx += step;
            }
        }
    }

    // ─── Interface (maquette 1600 × 900) ───

    private float X(float v) { return v * u; }

    private void drawTitle(GuiGraphics g) {
        panel(g, "panel", X(30), X(22), X(530), X(90), 0.5f * u, L.gold, 0.75f);
        text(g, WSLang.t("conquest.map.title"), "title", 42 * u, X(54), X(30), L.gold, true);
        text(g, data.fortressN > 0 ? WSLang.t("conquest.map.subtitle", data.fortressN) : WSLang.t("conquest.map.subtitle_start"), "body", 16 * u, X(56), X(84), L.text, false);
    }

    private void drawTrophies(GuiGraphics g) {
        List<String[]> rows = new ArrayList<>();   // icône, libellé, valeur
        for (int i = 0; i < data.trophies.length && i < TYPES.length; i++)
            if (data.trophies[i] > 0) {
                // Bonus cumulé des trophées de ce type (la remise des marchands est plafonnée : on montre la remise réelle)
                String v = i == MERCHANT ? bonusText(i, data.discount) : bonusText(i, data.trophies[i] * bonus(i));
                rows.add(new String[]{TYPES[i], WSLang.t("conquest.type." + TYPES[i]) + " ×" + data.trophies[i], v});
            }
        rows.add(new String[]{"loot", WSLang.t("conquest.map.pr_mult"), "×" + String.format(Locale.ROOT, "%.2f", data.prMult)});
        if (data.discount > 0 && (data.trophies.length <= MERCHANT || data.trophies[MERCHANT] == 0))
            rows.add(new String[]{"merchant", WSLang.t("conquest.map.discount"), "−" + data.discount + " %"});
        rows.add(new String[]{"life", WSLang.t("conquest.map.lives"), data.lives + " / " + Math.max(data.lives, data.maxLives)});
        rows.add(new String[]{"loot", WSLang.t("conquest.map.loot"), data.loot + " PR"});
        if (!data.pact.isEmpty()) rows.add(new String[]{"pact", WSLang.t("conquest.map.pact"), WSLang.t(data.pact + ".short")});   // 2.2
        if (!data.prisoner.isEmpty()) rows.add(new String[]{"event", WSLang.t("conquest.map.prisoner"), WSLang.t(data.prisoner)});   // 2.2
        panel(g, "panel", X(30), X(128), X(330), X(66 + 34 * rows.size()), 0.5f * u, L.teal, 0.84f);
        text(g, WSLang.t("conquest.map.trophies"), "heading", 19 * u, X(52), X(142), L.teal, false);
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            float y = X(182 + i * 34);
            icon(g, r[0], X(54), y + X(1), X(16), 0xB4C8D2);
            text(g, r[1], "body", 15 * u, X(80), y, L.muted, false);
            text(g, r[2], "body_bold", 15 * u, X(340) - textW(r[2], "body_bold", 15 * u), y, L.text, false);
        }
    }

    private void drawCard(GuiGraphics g) {
        ConquestPackets.NodeView n = node(hovered >= 0 ? hovered : selected);
        if (n == null) {   // rien de choisi : invitation à cliquer une île
            String hint = WSLang.t("conquest.map.pick_hint");
            text(g, hint, "body_bold", 15 * u, width - X(30) - textW(hint, "body_bold", 15 * u), X(30), L.muted, true);
            return;
        }
        int col = stateColor(n);
        float x0 = width - X(400), y0 = X(22), w = X(370);
        List<String[]> rows = new ArrayList<>();
        if (n.type() >= 0 && n.type() <= BOSS && n.n() > 0) {
            rows.add(new String[]{WSLang.t("conquest.map.floors"), String.valueOf(n.floors())});
            rows.add(new String[]{WSLang.t("conquest.map.threat"), "×" + String.format(Locale.ROOT, "%.1f", n.threat())});
            rows.add(new String[]{WSLang.t("conquest.map.tier"), WSLang.t("conquest.tier." + n.tier())});
            boolean rare = n.type() < data.typeBless.length && data.typeBless[n.type()] > 0;
            rows.add(new String[]{WSLang.t("conquest.map.blessings"), WSLang.t(rare ? "conquest.map.bless_better" : "conquest.map.bless_normal")});
            String b = bonusText(n.type(), bonus(n.type()));
            if (!b.isEmpty()) rows.add(new String[]{WSLang.t("conquest.map.bonus"), b});
        }
        if ((n.flags() & 1) != 0) rows.add(new String[]{WSLang.t("conquest.map.nemesis"), WSLang.t("conquest.map.nemesis_here")});
        String desc = n.type() >= 0 ? WSLang.t("conquest.typedesc." + TYPES[n.type()]) : WSLang.t("conquest.map.unknown_desc");
        float dsc = fscale("body", 14 * u);
        List<FormattedCharSequence> lines = font.split(styled(desc, "body"), (int) (X(324) / dsc));
        // Hauteur : en-tête 96, lignes de 30, description, votes
        float yy = 96 + rows.size() * 30 + (lines.isEmpty() ? 0 : 6 + lines.size() * 18);
        float h = data.teamSize > 1 ? yy + 150 : yy + 10;   // 2.2 : étendards de l'équipe
        panel(g, "panel", x0, y0, w, X(h), 0.5f * u, col, 0.86f);
        icon(g, iconKey(n), x0 + X(18), y0 + X(20), X(30), col);
        text(g, typeName(n), "heading", 28 * u, x0 + X(60), y0 + X(16), col, false);
        String sub = subLine(n) + (n.theme().isEmpty() ? "" : "  ·  " + WSLang.t("conquest.theme." + n.theme()));
        text(g, sub, "body", 14 * u, x0 + X(62), y0 + X(56), L.muted, false);
        sprite(g, "ui/separator.png", x0 + X(22), y0 + X(84), X(326), X(2.7f), col, 0.6f);
        for (int i = 0; i < rows.size(); i++) {
            float y = y0 + X(96 + i * 30);
            text(g, rows.get(i)[0], "body", 16 * u, x0 + X(24), y, L.muted, false);
            text(g, rows.get(i)[1], "body_bold", 16 * u, x0 + X(348) - textW(rows.get(i)[1], "body_bold", 16 * u), y, L.text, false);
        }
        float y = y0 + X(96 + rows.size() * 30 + 6);
        for (FormattedCharSequence line : lines) {
            g.pose().pushPose();
            g.pose().translate(x0 + X(24), y, 0);
            g.pose().scale(dsc, dsc, 1);
            g.drawString(font, line, 0, 0, 0xFF000000 | L.text, false);
            g.pose().popPose();
            y += X(18);
        }
        if (data.teamSize > 1) {
            int voters = 0;
            for (ConquestPackets.VoteView v : data.votes) if (v.option() == n.id()) voters++;
            float vy = y0 + X(yy + 6);
            text(g, WSLang.t("conquest.map.votes", voters, data.teamSize), "body_bold", 14 * u, x0 + X(24), vy, L.muted, false);
            // 2.2 — Étendards de toute l'équipe : pleins pour cette île, à 35 % (et « → île ») pour ceux qui votent ailleurs
            float bs = 0.5f * u, bstep = Math.min(X(64), X(330) / Math.max(1, data.votes.size()));
            for (int i = 0; i < data.votes.size(); i++) {
                ConquestPackets.VoteView v = data.votes.get(i);
                boolean mine = v.option() == n.id();
                float bx = x0 + X(24) + i * bstep, by = vy + X(16);
                int[] r = BannerArt.voter(g, v, bx, by, bs, BannerArt.time(pt), mine ? 1f : 0.35f);
                voteHits.add(new Object[]{r, v});
                String nm = font.plainSubstrByWidth(v.name(), (int) Math.max(20, bstep / Math.max(0.5f, fscale("body", 12 * u)) - 4));
                text(g, nm, "body", 12 * u, bx, r[3] + X(2), mine ? L.text : L.muted, false);
                if (!mine && v.option() != -9) {
                    ConquestPackets.NodeView o = node(v.option());
                    String where = o != null ? typeName(o) : WSLang.t("conquest.map.cash_short");
                    text(g, WSLang.t("banner.ui.vote.elsewhere", where), "body", 11 * u, bx, r[3] + X(16), L.muted, false);
                }
            }
        }
    }

    private void drawVoteLine(GuiGraphics g) {
        String line;
        if (!data.canVote) line = WSLang.t("conquest.map.spectator");
        else if (data.teamSize <= 1) line = WSLang.t("conquest.map.hint_solo");
        else {
            int voted = 0;
            for (ConquestPackets.VoteView v : data.votes) if (v.option() != -9) voted++;
            StringBuilder who = new StringBuilder();
            for (ConquestPackets.VoteView v : data.votes) {
                String opt = v.option() == -9 ? "…" : v.option() == -2 ? WSLang.t("conquest.map.cash_short") : node(v.option()) != null ? typeName(node(v.option())) : "?";
                who.append(who.length() > 0 ? " · " : "").append(v.name()).append(": ").append(opt);
            }
            line = WSLang.t("conquest.map.vote_line", voted, data.teamSize, data.seconds) + "  " + who;
        }
        text(g, line, "body", 14 * u, X(30), height - X(70), L.text, true);
    }

    // ─── Souris (fiche §6) ───

    /** Plaque survolée, sinon île la plus proche dans son ellipse (110 × 70 px du plateau, ×1,6 pour le boss). */
    private int pick(int mx, int my) {
        for (ConquestPackets.NodeView n : data.nodes) {
            int[] lb = labels.get(n.id());
            if (lb != null && mx >= lb[0] && mx <= lb[2] && my >= lb[1] && my <= lb[3]) return n.id();
        }
        int best = -1;
        double bd = 1.0;
        float S = ms * k;
        for (ConquestPackets.NodeView n : data.nodes) {
            float[] p = pos(n);
            float f = boss(n) ? 1.6f : 1f;
            double ex = (mx - sx(p[0])) / (110 * S * f), ey = (my - sy(p[1])) / (70 * S * f);
            double d = ex * ex + ey * ey;
            if (d <= bd) {
                bd = d;
                best = n.id();
            }
        }
        return best;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (showBless) return true;   // panneau ouvert : pas de clic sur les îles derrière
        int id = pick((int) mx, (int) my);
        ConquestPackets.NodeView n = node(id);
        if (n != null && n.state() == 3) {
            long now = System.currentTimeMillis();
            boolean dbl = id == selected && now - lastClick < 350;
            selected = id;
            lastClick = now;
            confirmCash = false;
            refreshButtons();
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.2f));
            if (dbl) launchVote();
            return true;
        }
        return false;
    }

    // ─── layout.json ───

    /** Contenu de textures/gui/conquest/layout.json (+ tailles des polices et des images lues dans les ressources). */
    private static final class Layout {
        record Sprite(String file, float w, float h, float ax, float ay) {}

        record Bridge(float from, float to, boolean fromBoss, boolean toBoss, String plank, float pax, float pay, String runes, float rax, float ray) {}

        String board = "boards/sky.png", clouds = "fx/clouds.png", vignette = "fx/vignette.png", halo = "fx/hover_halo.png";
        int boardW = 2400, boardH = 1350;
        float[] colVec = {391.21f, -85.108f}, zVec = {2.8813f, 6.5507f};
        float laneWidth = 96, mapScale = 0.9f;
        final Map<String, Sprite> islands = new HashMap<>();
        Sprite ring = new Sprite("rings/ring.png", 272, 200, 136, 117.4f), ringLarge = new Sprite("rings/ring_large.png", 402, 288, 201, 160.2f);
        final List<Bridge> bridges = new ArrayList<>();
        final Map<String, Integer> states = new HashMap<>();
        int border = 20, margin = 8, ink = 0x0C0E1A, gold = 0xDEB868, teal = 0x46E6DC, text = 0xE8E2D4, muted = 0xA0A0B0;
        final Map<String, ResourceLocation> fonts = new HashMap<>();
        final Map<ResourceLocation, Float> fontSizes = new HashMap<>();
        final Map<String, int[]> sizes = new HashMap<>();

        static Layout load() {
            Layout l = new Layout();
            try {
                JsonObject o = readJson(new ResourceLocation(WaveSurvivorMod.MODID, DIR + "layout.json"));
                JsonObject b = o.getAsJsonObject("board");
                l.board = b.get("file").getAsString();
                l.boardW = b.getAsJsonArray("size").get(0).getAsInt();
                l.boardH = b.getAsJsonArray("size").get(1).getAsInt();
                JsonObject pr = o.getAsJsonObject("projection");
                l.colVec = vec(pr.getAsJsonArray("col_vec"));
                l.zVec = vec(pr.getAsJsonArray("z_vec"));
                l.laneWidth = pr.get("lane_width").getAsFloat();
                l.mapScale = pr.get("default_map_scale").getAsFloat();
                for (var e : o.getAsJsonObject("islands").entrySet()) {
                    JsonObject i = e.getValue().getAsJsonObject();
                    l.islands.put(e.getKey(), sprite(i));
                }
                JsonObject rings = o.getAsJsonObject("rings");
                l.ring = sprite(rings.getAsJsonObject("normal"));
                l.ringLarge = sprite(rings.getAsJsonObject("large"));
                for (JsonElement el : o.getAsJsonArray("bridges")) {
                    JsonObject br = el.getAsJsonObject();
                    JsonObject pl = br.getAsJsonObject("plank"), ru = br.getAsJsonObject("runes");
                    float[] pa = vec(pl.getAsJsonArray("anchor")), ra = vec(ru.getAsJsonArray("anchor"));
                    l.bridges.add(new Bridge(br.get("from_lane").getAsFloat(), br.get("to_lane").getAsFloat(), br.get("from_boss").getAsBoolean(),
                            br.get("to_boss").getAsBoolean(), pl.get("file").getAsString(), pa[0], pa[1], ru.get("file").getAsString(), ra[0], ra[1]));
                }
                for (var e : o.getAsJsonObject("state_colors").entrySet()) l.states.put(e.getKey(), hex(e.getValue().getAsString()));
                JsonObject ui = o.getAsJsonObject("ui");
                l.border = ui.get("nine_slice_border").getAsInt();
                l.margin = ui.get("outer_margin").getAsInt();
                l.ink = hex(ui.get("ink").getAsString());
                l.gold = hex(ui.get("gold").getAsString());
                l.teal = hex(ui.get("teal").getAsString());
                l.text = hex(ui.get("text").getAsString());
                l.muted = hex(ui.get("muted").getAsString());
                JsonObject fx = o.getAsJsonObject("fx");
                l.clouds = fx.get("clouds").getAsString();
                l.vignette = fx.get("vignette").getAsString();
                l.halo = fx.get("hover_halo").getAsString();
                for (var e : o.getAsJsonObject("fonts").entrySet()) l.fonts.put(e.getKey(), new ResourceLocation(e.getValue().getAsString()));
            } catch (Exception e) {
                WaveSurvivorMod.LOGGER.error("[Conquête] layout.json de la carte illisible : {}", e.toString());
            }
            // Tailles des polices (pour dessiner à une taille précise en px) : lues dans leur .json
            for (ResourceLocation f : l.fonts.values()) {
                float size = 8f;
                try {
                    JsonObject fo = readJson(new ResourceLocation(f.getNamespace(), "font/" + f.getPath() + ".json"));
                    for (JsonElement p : fo.getAsJsonArray("providers")) {
                        JsonObject po = p.getAsJsonObject();
                        if ("ttf".equals(po.get("type").getAsString()) && po.has("size")) { size = po.get("size").getAsFloat(); break; }
                    }
                } catch (Exception ignored) {}
                l.fontSizes.put(f, size);
            }
            return l;
        }

        private static Sprite sprite(JsonObject o) {
            float[] s = vec(o.getAsJsonArray("size")), a = vec(o.getAsJsonArray("anchor"));
            return new Sprite(o.get("file").getAsString(), s[0], s[1], a[0], a[1]);
        }

        private static JsonObject readJson(ResourceLocation rl) throws Exception {
            var res = Minecraft.getInstance().getResourceManager().getResource(rl).orElseThrow();
            try (Reader r = res.openAsReader()) {
                return JsonParser.parseReader(r).getAsJsonObject();
            }
        }

        private static float[] vec(JsonArray a) { return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat()}; }

        private static int hex(String s) { return Integer.parseInt(s.replace("#", ""), 16) & 0xFFFFFF; }

        int color(String state) { return states.getOrDefault(state, 0xE8E2D4); }

        Sprite island(String key) {
            Sprite s = islands.get(key);
            return s != null ? s : islands.getOrDefault("unknown", new Sprite("islands/unknown.png", 273, 249, 129, 134.4f));
        }

        /** Pont le plus proche de (voie de départ, voie d'arrivée, boss au départ, boss à l'arrivée). */
        Bridge bridge(float la, float lb, boolean ba, boolean bb) {
            Bridge best = null;
            float bd = Float.MAX_VALUE;
            for (Bridge e : bridges) {
                float d = Math.abs(e.from - la) + Math.abs(e.to - lb) + (e.fromBoss != ba ? 9 : 0) + (e.toBoss != bb ? 9 : 0);
                if (d < bd) {
                    bd = d;
                    best = e;
                }
            }
            return best;
        }

        ResourceLocation font(String key) { return fonts.getOrDefault(key, new ResourceLocation("minecraft", "default")); }

        float fontSize(String key) { return fontSizes.getOrDefault(font(key), 8f); }

        /** Taille (px) d'une image du kit, lue dans l'en-tête PNG (mise en cache). */
        int[] size(String path) {
            return sizes.computeIfAbsent(path, p -> {
                try {
                    var res = Minecraft.getInstance().getResourceManager().getResource(tex(p)).orElseThrow();
                    try (InputStream in = res.open()) {
                        byte[] h = in.readNBytes(24);
                        int w = (h[16] & 0xFF) << 24 | (h[17] & 0xFF) << 16 | (h[18] & 0xFF) << 8 | (h[19] & 0xFF);
                        int hh = (h[20] & 0xFF) << 24 | (h[21] & 0xFF) << 16 | (h[22] & 0xFF) << 8 | (h[23] & 0xFF);
                        return new int[]{w, hh};
                    }
                } catch (Exception e) {
                    return new int[]{1, 1};
                }
            });
        }
    }
}
