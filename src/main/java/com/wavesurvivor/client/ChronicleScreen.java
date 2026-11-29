package com.wavesurvivor.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ChroniclePacket;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 2.2 — Chronique de fin de run : en-tête (issue, forteresses, durée, difficulté, PR), frise des îles traversées (survol = détail),
 * faits marquants (à gauche, défilants) et distinctions de l'équipe (à droite). Flèches : chroniques plus anciennes / plus récentes.
 */
@OnlyIn(Dist.CLIENT)
public class ChronicleScreen extends Screen {

    private static final int GOLD = 0xFFE8C34A, RED = 0xFFFF6A6A, TEXT = 0xFFE6E6EE, MUTED = 0xFF9AA0B0, PANEL = 0xE0141018, EDGE = 0xFF5A4A2A;
    private static final int ISLE = 22, ISLE_GAP = 6, AWARDS_W = 180;

    private final CompoundTag c;
    private final int index, count;
    private int left, top, w, h, scroll, isleScroll;
    private final List<FormattedCharSequence[]> lines = new ArrayList<>();   // {heure, texte}
    private final List<String> lineIcons = new ArrayList<>();

    private ChronicleScreen(ChroniclePacket p) {
        super(Component.literal(WSLang.t("chronicle.title")));
        this.c = p.data;
        this.index = p.index;
        this.count = p.count;
    }

    public static void open(ChroniclePacket p) { Minecraft.getInstance().setScreen(new ChronicleScreen(p)); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        clearWidgets();
        w = Math.min(560, width - 16);
        h = Math.min(350, height - 16);
        left = (width - w) / 2;
        top = (height - h) / 2;
        addRenderableWidget(Button.builder(Component.literal(WSLang.t("ui.fermer")), b -> onClose()).bounds(left + w - 66, top + 6, 60, 16).build());
        if (index + 1 < count)
            addRenderableWidget(Button.builder(Component.literal("◀"), b -> NetworkHandler.CHANNEL.sendToServer(new ChroniclePacket.Request(index + 1)))
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(WSLang.t("chronicle.older")))).bounds(left + w - 112, top + 6, 20, 16).build());
        if (index > 0)
            addRenderableWidget(Button.builder(Component.literal("▶"), b -> NetworkHandler.CHANNEL.sendToServer(new ChroniclePacket.Request(index - 1)))
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(WSLang.t("chronicle.newer")))).bounds(left + w - 90, top + 6, 20, 16).build());
        // Faits marquants : texte coupé à la largeur de la colonne
        lines.clear();
        lineIcons.clear();
        int textW = factsW() - 58;
        for (Tag x : c.getList("events", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) x;
            ListTag a = e.getList("args", Tag.TAG_STRING);
            Object[] args = new Object[a.size()];
            for (int i = 0; i < a.size(); i++) args[i] = a.getString(i);
            String txt = WSLang.t(e.getString("key"), args);
            long t = e.getLong("t");
            String time = String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60);
            List<FormattedCharSequence> split = font.split(Component.literal(txt), textW);
            for (int i = 0; i < split.size(); i++) {
                lines.add(new FormattedCharSequence[]{i == 0 ? Component.literal(time).getVisualOrderText() : null, split.get(i)});
                lineIcons.add(i == 0 ? e.getString("icon") : "");
            }
        }
    }

    private int factsW() { return w - AWARDS_W - 30; }

    private int factsTop() { return top + 128; }

    private int visibleLines() { return Math.max(1, (top + h - 12 - factsTop()) / 12); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left, top, left + w, top + h, PANEL);
        g.renderOutline(left, top, w, h, EDGE);
        boolean cashed = c.getBoolean("cashed");
        // En-tête
        g.drawString(font, WSLang.t("chronicle.title"), left + 10, top + 9, GOLD, true);
        String date = new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(c.getLong("date")));
        g.drawString(font, date, left + 10, top + 21, MUTED, false);
        String outcome = WSLang.t(cashed ? "chronicle.cashed" : "chronicle.fallen");
        g.drawString(font, outcome, left + 10 + font.width(date) + 10, top + 21, cashed ? GOLD : RED, true);
        long ticks = c.getLong("ticks");
        String dur = com.wavesurvivor.horde.endless.Endless.formatTime(ticks);
        String head = WSLang.t("chronicle.head", c.getInt("conquered"), c.getInt("maxN"), dur, WSLang.t("difficulty." + c.getString("difficulty")), c.getInt("myPr"));
        g.drawString(font, head, left + 10, top + 35, TEXT, false);
        // Équipe : nom (étendard)
        StringBuilder team = new StringBuilder();
        for (Tag x : c.getList("team", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) x;
            if (team.length() > 0) team.append("  ·  ");
            team.append(s.getString("name"));
            if (s.contains("banner")) team.append(" (").append(WSLang.t("conquest.banner." + s.getString("banner"))).append(")");
        }
        g.drawString(font, font.plainSubstrByWidth(team.toString(), w - 20), left + 10, top + 47, MUTED, false);
        // Frise des îles
        g.drawString(font, WSLang.t("chronicle.journey"), left + 10, top + 62, GOLD, false);
        String hover = drawIsles(g, mx, my);
        // Faits marquants
        int fx = left + 10, fy = factsTop();
        g.drawString(font, WSLang.t("chronicle.facts"), fx, fy - 12, GOLD, false);
        int vis = visibleLines();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, lines.size() - vis)));
        if (lines.isEmpty()) g.drawString(font, WSLang.t("chronicle.no_facts"), fx + 4, fy, MUTED, false);
        for (int i = 0; i < vis && scroll + i < lines.size(); i++) {
            FormattedCharSequence[] l = lines.get(scroll + i);
            int y = fy + i * 12;
            String ic = lineIcons.get(scroll + i);
            if (l[0] != null) g.drawString(font, l[0], fx, y, MUTED, false);
            if (!ic.isEmpty()) icon(g, ic, fx + 30, y - 1, 10, 0xFFFFFF);
            g.drawString(font, l[1], fx + 44, y, TEXT, false);
        }
        if (lines.size() > vis) g.drawString(font, (scroll + 1) + "–" + Math.min(lines.size(), scroll + vis) + " / " + lines.size(), fx + factsW() - 60, fy - 12, MUTED, false);
        // Distinctions
        drawAwards(g, left + w - AWARDS_W - 10, fy - 12);
        super.render(g, mx, my, pt);
        if (hover != null) g.renderTooltip(font, font.split(Component.literal(hover), 220), mx, my);
    }

    /** Frise : une île par case (icône du type, liseré à la couleur du thème) ; rend le texte de survol éventuel. */
    private String drawIsles(GuiGraphics g, int mx, int my) {
        ListTag isles = c.getList("isles", Tag.TAG_COMPOUND);
        int x0 = left + 10, y0 = top + 74, room = (w - 20) / (ISLE + ISLE_GAP);
        isleScroll = Math.max(0, Math.min(isleScroll, Math.max(0, isles.size() - room)));
        String hover = null;
        for (int i = 0; i < room && isleScroll + i < isles.size(); i++) {
            CompoundTag t = isles.getCompound(isleScroll + i);
            int x = x0 + i * (ISLE + ISLE_GAP);
            int col = themeColor(t.getString("theme"));
            g.fill(x - 1, y0 - 1, x + ISLE + 1, y0 + ISLE + 1, 0xFF000000 | col);
            g.fill(x, y0, x + ISLE, y0 + ISLE, 0xFF201A26);
            icon(g, t.getString("type"), x + 3, y0 + 3, ISLE - 6, t.contains("boss") ? 0xFFE27A : 0xE6E6EE);
            if (i + isleScroll + 1 < isles.size() && i + 1 < room) g.fill(x + ISLE + 1, y0 + ISLE / 2, x + ISLE + ISLE_GAP - 1, y0 + ISLE / 2 + 1, 0xFF6A6070);
            if (t.getInt("n") > 0) g.drawCenteredString(font, String.valueOf(t.getInt("n")), x + ISLE / 2, y0 + ISLE + 3, MUTED);
            if (mx >= x && mx < x + ISLE && my >= y0 && my < y0 + ISLE) {
                StringBuilder sb = new StringBuilder(WSLang.t("conquest.type." + t.getString("type")));
                if (t.getInt("n") > 0) sb.append(" · ").append(WSLang.t("chronicle.fortress_n", t.getInt("n")));
                if (!t.getString("theme").isEmpty()) sb.append("\n").append(WSLang.t("conquest.theme." + t.getString("theme")));
                if (t.contains("boss")) sb.append("\n").append(WSLang.t("chronicle.isle_boss", t.getString("boss")));
                hover = sb.toString();
            }
        }
        if (isles.size() > room) g.drawString(font, "◀ ▶", left + w - 40, top + 62, MUTED, false);
        return hover;
    }

    private void drawAwards(GuiGraphics g, int x, int y) {
        g.drawString(font, WSLang.t("chronicle.awards"), x, y, GOLD, false);
        ListTag team = c.getList("team", Tag.TAG_COMPOUND);
        int yy = y + 14;
        if (team.size() <= 1) {   // solo : ses propres chiffres
            CompoundTag s = team.isEmpty() ? new CompoundTag() : team.getCompound(0);
            String[][] rows = {{"combat", "chronicle.me.kills", String.valueOf(s.getInt("kills"))}, {"threat", "chronicle.me.elites", String.valueOf(s.getInt("elites"))},
                    {"life", "chronicle.me.deaths", String.valueOf(s.getInt("deaths"))}, {"loot", "chronicle.me.seals", String.valueOf(s.getInt("seals"))}};
            for (String[] r : rows) yy = row(g, x, yy, r[0], WSLang.t(r[1]), r[2]);
        } else {
            yy = award(g, x, yy, "combat", "chronicle.aw.kills", team, "kills");
            yy = award(g, x, yy, "life", "chronicle.aw.deaths", team, "deaths");
            yy = award(g, x, yy, "loot", "chronicle.aw.seals", team, "seals");
        }
        String nk = c.getString("nemesisKiller");
        if (!nk.isEmpty()) row(g, x, yy, "nemesis", WSLang.t("chronicle.aw.nemesis"), nk);
    }

    private int award(GuiGraphics g, int x, int y, String icon, String key, ListTag team, String stat) {
        String best = "-";
        int bv = 0;
        for (Tag t : team) {
            CompoundTag s = (CompoundTag) t;
            if (s.getInt(stat) > bv) { bv = s.getInt(stat); best = s.getString("name"); }
        }
        return row(g, x, y, icon, WSLang.t(key), bv > 0 ? best + " (" + bv + ")" : "-");
    }

    private int row(GuiGraphics g, int x, int y, String icon, String label, String value) {
        icon(g, icon, x, y, 10, 0xB4C8D2);
        g.drawString(font, font.plainSubstrByWidth(label, AWARDS_W - 14), x + 14, y + 1, MUTED, false);
        g.drawString(font, font.plainSubstrByWidth(value, AWARDS_W - 14), x + 14, y + 12, TEXT, false);
        return y + 26;
    }

    private static int themeColor(String theme) {
        return switch (theme) {
            case "stone" -> 0x9A9A9A;
            case "nether" -> 0xC0392B;
            case "frost" -> 0x9AD8F0;
            case "desert" -> 0xE0C27A;
            case "rift" -> 0xA060E0;
            case "ruins" -> 0x6FA85A;
            default -> 0x6A6070;
        };
    }

    private static void icon(GuiGraphics g, String key, int x, int y, int size, int rgb) {
        ResourceLocation rl = new ResourceLocation("wavesurvivor", "textures/gui/conquest/icons/" + key + ".png");
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 1f);
        g.blit(rl, x, y, size, size, 0, 0, 32, 32, 32, 32);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (my >= top + 70 && my < top + 110) isleScroll -= (int) Math.signum(delta);
        else scroll -= (int) Math.signum(delta) * 3;
        return true;
    }
}
