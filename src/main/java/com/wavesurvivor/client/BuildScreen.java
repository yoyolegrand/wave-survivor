package com.wavesurvivor.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.wavesurvivor.horde.build.BuildingCatalog;
import com.wavesurvivor.horde.kingdom.DefenseBlock;
import com.wavesurvivor.horde.kingdom.KingdomCosts;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.BuildPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 2.3 — ÉCRAN « CONSTRUIRE » (maquette docs/interface/foyers/1_construire.png), commun au Kingdom et aux Foyers :
 * ressources en haut, catégories à gauche, grille de cartes (coût, nombre posé, « nouveau », verrou), panneau de détail
 * (tableau des niveaux, spécialisations, Construire → placer / Acheter), liste « Déjà construits » (PV, Réparer, Déplacer,
 * Tout réparer). Tout l'état vient du serveur ({@link BuildPackets.State}).
 */
@OnlyIn(Dist.CLIENT)
public class BuildScreen extends Screen {

    private static final String[] CATS = {"defense", "walls", "support", "economy", "utility"};
    private static final String[] CAT_ICON = {"minecraft:bow", "minecraft:brick", "minecraft:golden_apple", "minecraft:wheat", "minecraft:heart_of_the_sea"};
    private static int lastCat = 0;

    private CompoundTag t;
    private final Screen parent;
    private int cat = lastCat, sel = -1, gridScroll = 0, builtScroll = 0;
    private int L, T, W, H;
    private boolean confirmRepairAll = false;
    private record Hit(int x, int y, int w, int h, Runnable r) {}
    private final List<Hit> hits = new ArrayList<>();

    /** Cartes déjà ouvertes (pastille « nouveau » sinon), gardées dans config/wavesurvivor/build_seen.txt. */
    private static Set<String> seen;

    private BuildScreen(CompoundTag t, Screen parent) {
        super(Component.literal(WSLang.t("build.title")));
        this.t = t;
        this.parent = parent;
    }

    public static void onState(CompoundTag tag, boolean open) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BuildScreen s && s.t.getString("ctx").equals(tag.getString("ctx"))) {
            s.t = tag;
            return;
        }
        if (open) mc.setScreen(new BuildScreen(tag, mc.screen));
    }

    public static net.minecraft.world.item.ItemStack kindItem(DefenseBlock.Kind k) {
        String[] ids = {"wavesurvivor:kingdom_archer_tower", "wavesurvivor:kingdom_mage_tower", "wavesurvivor:kingdom_repair_shrine",
                "wavesurvivor:kingdom_barracks", "wavesurvivor:kingdom_collector", "wavesurvivor:kingdom_workshop",
                "wavesurvivor:kingdom_ballista", "wavesurvivor:kingdom_mortar", "wavesurvivor:kingdom_flame_tower",
                "wavesurvivor:kingdom_watchtower", "wavesurvivor:kingdom_arcane_tower",
                "wavesurvivor:kingdom_infirmary", "wavesurvivor:kingdom_alarm_bell", "wavesurvivor:kingdom_garrison_banner", "wavesurvivor:kingdom_sawmill", "wavesurvivor:kingdom_quarry", "wavesurvivor:kingdom_mine", "wavesurvivor:kingdom_warehouse", "wavesurvivor:kingdom_market", "wavesurvivor:kingdom_recall_beacon", "wavesurvivor:kingdom_blessing_altar"};
        return UiKit.stack(ids[k.ordinal()]);
    }

    private void act(String action, String arg, long pos) {
        NetworkHandler.CHANNEL.sendToServer(new BuildPackets.Action(t.getString("ctx"), action, arg, pos));
    }

    // ─── « nouveau » ───

    private static Path seenFile() { return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("build_seen.txt"); }

    private void loadSeen() {
        if (seen != null) return;
        seen = new LinkedHashSet<>();
        try {
            Path f = seenFile();
            if (Files.exists(f)) seen.addAll(Files.readAllLines(f, StandardCharsets.UTF_8));
            else {   // premier lancement : les bâtiments déjà connus ne sont pas « nouveaux »
                for (Tag e : t.getList("cards", Tag.TAG_COMPOUND)) seen.add(((CompoundTag) e).getString("id"));
                saveSeen();
            }
        } catch (Exception ignored) { }
    }

    private static void saveSeen() {
        try {
            Files.createDirectories(seenFile().getParent());
            Files.write(seenFile(), seen, StandardCharsets.UTF_8);
        } catch (Exception ignored) { }
    }

    // ─── Mise en page ───

    @Override
    protected void init() {
        W = Math.min(640, width - 12);
        H = Math.min(360, height - 12);
        L = (width - W) / 2;
        T = (height - H) / 2;
        loadSeen();
    }

    private int gridX() { return L + 128; }
    private int detailW() { return Math.min(200, W / 3); }
    private int gridW() { return L + W - 10 - detailW() - 8 - gridX(); }
    private int gridTop() { return T + 34; }
    private int gridBottom() { return T + (int) (H * 0.6); }

    private List<CompoundTag> cards() {
        List<CompoundTag> out = new ArrayList<>();
        for (Tag e : t.getList("cards", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            if (CATS[cat].equals(c.getString("cat"))) out.add(c);
        }
        return out;
    }

    private int countIn(String c) {
        int n = 0;
        for (Tag e : t.getList("cards", Tag.TAG_COMPOUND)) if (c.equals(((CompoundTag) e).getString("cat"))) n++;
        return n;
    }

    private void btn(GuiGraphics g, int mx, int my, int x, int y, int w, int h, String label, boolean active, Runnable r) {
        boolean hv = active && UiKit.in(mx, my, x, y, w, h);
        UiKit.button(g, font, x, y, w, h, (active ? "" : "§8") + label, active ? 0xFF2A2218 : 0xFF1A1612, active ? UiKit.GOLD_D : 0xFF3A3228, hv);
        if (active) hits.add(new Hit(x, y, w, h, r));
    }

    private static int[][] costs(ListTag l) {
        int[][] out = new int[l.size()][];
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            out[i] = new int[]{c.getInt("r"), c.getInt("n"), c.getInt("have")};
        }
        return out;
    }

    private static boolean affordable(int[][] cost) {
        for (int[] c : cost) if (c[2] < c[1]) return false;
        return true;
    }

    private String lockText(CompoundTag c) {
        return WSLang.t(c.getString("lock"), c.getInt("lockArg")).replaceAll("§.", "");
    }

    // ─── Rendu ───

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        renderBackground(g);
        UiKit.frame(g, L, T, L + W, T + H, UiKit.GOLD_D, 0xF0120E0A, UiKit.GOLD);
        UiKit.item(g, "minecraft:iron_pickaxe", L + 10, T + 7, 14);
        UiKit.cz(g, font, (WSLang.t("build.title") + " · " + t.getString("title")).toUpperCase(Locale.ROOT), L + 30, T + 9, 10f, UiKit.GOLD, false);
        int[] res = t.getIntArray("res");
        int rx = L + W - 34;
        btn(g, mx, my, L + W - 26, T + 6, 18, 16, "§c✕", true, () -> { if (minecraft != null) minecraft.setScreen(null); });
        if (parent != null && !(parent instanceof BuildScreen)) {   // ← Retour, à gauche du ✕ ; les ressources se rangent avant
            String back = "← " + WSLang.t("build.back");
            int bw = font.width(back) + 10;
            btn(g, mx, my, L + W - 30 - bw, T + 6, bw, 16, back, true, this::onClose);
            rx -= bw + 6;
        }
        for (int i = res.length - 1; i >= 0; i--) {
            rx -= font.width(String.valueOf(res[i])) + 20;
            ResourceStyle.amount(g, font, i, res[i], rx, T + 10, true);
        }
        g.fill(L + 6, T + 26, L + W - 6, T + 27, 0xFF6A5028);
        // Catégories
        for (int i = 0; i < CATS.length; i++) {
            int ty = T + 34 + i * 26;
            boolean cur = i == cat;
            g.fill(L + 8, ty, L + 120, ty + 22, cur ? 0xFF3A2C18 : UiKit.in(mx, my, L + 8, ty, 112, 22) ? 0xFF241C12 : 0xFF16120C);
            if (cur) g.fill(L + 8, ty, L + 10, ty + 22, UiKit.GOLD);
            UiKit.item(g, CAT_ICON[i], L + 14, ty + 4, 14);
            UiKit.cz(g, font, WSLang.t("build.cat." + CATS[i]), L + 33, ty + 7, 8f, cur ? UiKit.GOLD : UiKit.INK, false);
            String n = String.valueOf(countIn(CATS[i]));
            g.drawString(font, "§8" + n, L + 114 - font.width(n), ty + 7, 0xFFFFFFFF, false);
            final int k = i;
            hits.add(new Hit(L + 8, ty, 112, 22, () -> { cat = lastCat = k; sel = -1; gridScroll = 0; }));
        }
        int by = T + H - 46;
        g.fill(L + 12, by + 1, L + 19, by + 8, 0xFF44CC55);
        g.drawString(font, "§8= " + WSLang.t("build.new"), L + 22, by, 0xFFFFFFFF, false);
        g.drawString(font, "§f" + t.getString("levelLine"), L + 12, by + 12, 0xFFFFFFFF, false);
        g.drawString(font, "§7" + t.getString("slotLine"), L + 12, by + 23, 0xFFFFFFFF, false);
        if (t.contains("garrisonLine")) g.drawString(font, "§7" + t.getString("garrisonLine"), L + 12, by + 34, 0xFFFFFFFF, false);

        grid(g, mx, my);
        built(g, mx, my);
        detail(g, mx, my);
        super.render(g, mx, my, pt);
    }

    private void grid(GuiGraphics g, int mx, int my) {
        List<CompoundTag> cs = cards();
        int x0 = gridX(), y0 = gridTop(), w = gridW(), cw = (w - 6) / 2, ch = 44, bottom = gridBottom();
        int rows = (cs.size() + 1) / 2;
        int maxScroll = Math.max(0, rows * (ch + 4) - (bottom - y0));
        gridScroll = Math.max(0, Math.min(gridScroll, maxScroll));
        if (cs.isEmpty()) {
            for (var l : font.split(Component.literal("§8" + WSLang.t("build.cat_empty")), w)) { g.drawString(font, l, x0, y0 + 4, 0xFFFFFFFF, false); y0 += 10; }
            return;
        }
        g.enableScissor(x0, gridTop(), x0 + w, bottom);
        for (int i = 0; i < cs.size(); i++) {
            CompoundTag c = cs.get(i);
            int x = x0 + (i % 2) * (cw + 6), y = y0 + (i / 2) * (ch + 4) - gridScroll;
            if (y + ch < y0 || y > bottom) continue;
            boolean locked = c.contains("lock"), cur = i == sel;
            boolean hv = UiKit.in(mx, my, x, y, cw, ch) && my >= y0 && my < bottom;
            g.fill(x, y, x + cw, y + ch, cur ? 0xFF3A2C18 : hv ? 0xFF241C12 : 0xFF17130E);
            g.renderOutline(x, y, cw, ch, cur ? UiKit.GOLD : 0xFF5A4424);
            g.fill(x + 4, y + 4, x + 26, y + 26, 0xFF0E0B08);
            g.renderOutline(x + 4, y + 4, 22, 22, 0xFF3A3020);
            UiKit.item(g, c.getString("icon"), x + 7, y + 7, 16);
            if (c.getInt("count") > 0) g.drawString(font, "×" + c.getInt("count"), x + 14, y + 19, 0xFFFFFFFF, true);
            if (!seen.contains(c.getString("id"))) g.fill(x + 2, y + 2, x + 8, y + 8, 0xFF44CC55);
            String name = UiKit.stack(c.getString("icon")).getHoverName().getString() + (c.contains("qty") ? " ×" + c.getInt("qty") : "");
            if (font.width(name) > cw - 34) name = font.plainSubstrByWidth(name, cw - 38) + "…";
            g.drawString(font, (locked ? "§7" : "§f") + name, x + 30, y + 5, 0xFFFFFFFF, false);
            String sub = locked ? "§c" + lockText(c) : "§8" + WSLang.t("build.role." + c.getString("id"));
            if (font.width(sub) > cw - 34) sub = font.plainSubstrByWidth(sub, cw - 38) + "…";
            g.drawString(font, sub, x + 30, y + 16, 0xFFFFFFFF, false);
            ResourceStyle.costLine(g, font, costs(c.getList("cost", Tag.TAG_COMPOUND)), x + 6, y + 31);
            final int k = i;
            if (my >= y0 && my < bottom) hits.add(new Hit(x, Math.max(y, y0), cw, Math.min(y + ch, bottom) - Math.max(y, y0), () -> {
                sel = k;
                if (seen.add(c.getString("id"))) saveSeen();
            }));
        }
        g.disableScissor();
    }

    private void built(GuiGraphics g, int mx, int my) {
        int x0 = gridX(), w = gridW(), y = gridBottom() + 6, bottom = T + H - 8;
        UiKit.cz(g, font, WSLang.t("build.built").toUpperCase(Locale.ROOT), x0, y, 8.5f, UiKit.GOLD, false);
        int all = t.getInt("repairAll");
        String ra = confirmRepairAll ? WSLang.t("build.repair_all_confirm", all) : WSLang.t("build.repair_all", all);
        int rw = font.width(ra) + 12;
        btn(g, mx, my, x0 + w - rw, y - 3, rw, 14, ra, all > 0, () -> {
            if (!confirmRepairAll) { confirmRepairAll = true; return; }
            confirmRepairAll = false;
            act("repair_all", "", 0);
        });
        if (t.contains("spentTraps") && t.getInt("spentTraps") > 0 && cat == 1) {
            String rr = WSLang.t("build.rearm", t.getInt("spentTraps"), t.getInt("rearmCost"));
            int rrw = font.width(rr) + 12;
            btn(g, mx, my, x0 + w - rw - rrw - 6, y - 3, rrw, 14, rr, true, () -> act("rearm", "", 0));
        }
        y += 14;
        ListTag bl = t.getList("built", Tag.TAG_COMPOUND);
        if (bl.isEmpty()) { g.drawString(font, "§8" + WSLang.t("build.built_none"), x0, y + 2, 0xFFFFFFFF, false); return; }
        int rowH = 13, view = bottom - y;
        int maxScroll = Math.max(0, bl.size() * rowH - view);
        builtScroll = Math.max(0, Math.min(builtScroll, maxScroll));
        int unit = t.getInt("repairUnit");
        g.enableScissor(x0, y, x0 + w, bottom);
        for (int i = 0; i < bl.size(); i++) {
            CompoundTag b = bl.getCompound(i);
            int ry = y + i * rowH - builtScroll;
            if (ry + rowH < y || ry > bottom) continue;
            DefenseBlock.Kind k = DefenseBlock.Kind.values()[Math.max(0, Math.min(DefenseBlock.Kind.values().length - 1, b.getInt("kind")))];
            long pos = b.getLong("pos");
            boolean hv = UiKit.in(mx, my, x0, ry, w / 2, rowH) && my >= y && my < bottom;
            if (hv) g.fill(x0, ry, x0 + w, ry + rowH, 0x20FFFFFF);
            UiKit.item(g, kindItem(k), x0, ry + 1, 10);
            String nm = kindItem(k).getHoverName().getString();
            g.drawString(font, (hv ? "§e" : "§f") + nm + " §8" + WSLang.t("build.lvl", b.getInt("level")), x0 + 13, ry + 2, 0xFFFFFFFF, false);
            if (my >= y && my < bottom) hits.add(new Hit(x0, ry, w / 2, rowH, () -> act("sheet", "", pos)));
            float hp = b.getFloat("hp"), max = Math.max(1, b.getFloat("max"));
            int bx = x0 + w / 2, bw = w / 4;
            float f = hp / max;
            g.fill(bx, ry + 4, bx + bw, ry + 8, 0xFF2A2018);
            g.fill(bx, ry + 4, bx + (int) (bw * f), ry + 8, f > 0.66f ? 0xFF58C048 : f > 0.33f ? 0xFFE0A030 : 0xFFD8503A);
            int ax = bx + bw + 4;
            if (my >= y && my < bottom) {
                btn(g, mx, my, ax, ry, 30, 12, "§7⇄", true, () -> act("move", "", pos));
                if (hp < max - 0.5f) btn(g, mx, my, ax + 32, ry, w - (ax + 32 - x0), 12, WSLang.t("build.repair", unit), true, () -> act("repair", "", pos));
            }
        }
        g.disableScissor();
    }

    private void detail(GuiGraphics g, int mx, int my) {
        int dw = detailW(), x = L + W - 10 - dw, y = T + 34, bottom = T + H - 8;
        g.fill(x, y, x + dw, bottom, 0xFF0E0B08);
        g.renderOutline(x, y, dw, bottom - y, UiKit.GOLD_D);
        List<CompoundTag> cs = cards();
        if (sel < 0 || sel >= cs.size()) {
            for (var l : font.split(Component.literal("§8" + WSLang.t("build.pick")), dw - 12)) { g.drawString(font, l, x + 6, y + 8, 0xFFFFFFFF, false); y += 10; }
            return;
        }
        CompoundTag c = cs.get(sel);
        String id = c.getString("id");
        int kind = c.getInt("kind");
        g.fill(x + 4, y + 4, x + dw - 4, y + 52, 0xFF17130E);
        UiKit.item(g, c.getString("icon"), x + dw / 2f - 16, y + 12, 32);
        y += 58;
        String name = UiKit.stack(c.getString("icon")).getHoverName().getString();
        UiKit.czCenter(g, font, name.toUpperCase(Locale.ROOT), x + dw / 2f, y, 9f, UiKit.GOLD, false);
        y += 14;
        for (FormattedCharSequence l : font.split(Component.literal("§7" + WSLang.t("build.desc." + id)), dw - 12)) {
            g.drawString(font, l, x + 6, y, 0xFFFFFFFF, false);
            y += 10;
        }
        y += 4;
        // Tableau des niveaux (statistiques du catalogue)
        var def = BuildingCatalog.get(id);
        JsonArray rows = def != null && def.stats.has("rows") && def.stats.get("rows").isJsonArray() ? def.stats.getAsJsonArray("rows") : null;
        if (rows != null && !rows.isEmpty()) {
            int labelW = 0;
            for (JsonElement re : rows) labelW = Math.max(labelW, font.width(WSLang.t("build.stat." + re.getAsJsonArray().get(0).getAsString())));
            labelW = Math.min(labelW, (dw - 12) * 45 / 100);
            int c1 = x + 6 + labelW + 6, cstep = Math.max(20, (x + dw - 6 - c1) / 3);
            g.fill(x + 4, y - 1, x + dw - 4, y + 9, 0xFF2A2014);
            boolean levels = rows.get(0).getAsJsonArray().size() > 2;
            if (levels) for (int i = 0; i < 3; i++) g.drawString(font, "§e" + WSLang.t("build.lvl", i + 1), c1 + i * cstep, y, 0xFFFFFFFF, false);
            y += 11;
            for (JsonElement re : rows) {
                if (y > bottom - 40) break;
                JsonArray r = re.getAsJsonArray();
                String lab = WSLang.t("build.stat." + r.get(0).getAsString());
                if (font.width(lab) > labelW) lab = font.plainSubstrByWidth(lab, labelW - 6) + "…";
                g.drawString(font, "§7" + lab, x + 6, y, 0xFFFFFFFF, false);
                for (int i = 1; i < r.size() && i <= 3; i++) {
                    String v = r.get(i).getAsString();
                    fit(g, "§f" + (v.startsWith("@") ? WSLang.t(v.substring(1)) : v), c1 + (i - 1) * cstep, y, cstep - 3);
                }
                y += 10;
            }
            y += 4;
        }
        if (kind >= 0) {
            String[] vs = KingdomCosts.variants(DefenseBlock.Kind.values()[kind]);
            g.drawString(font, "§6" + WSLang.t("build.variants"), x + 6, y, 0xFFFFFFFF, false);
            y += 10;
            for (String v : vs) {
                if (y > bottom - 34) break;
                g.drawString(font, "§f» " + WSLang.t("kingdom.variant." + v).replaceAll("§.", ""), x + 8, y, 0xFFFFFFFF, false);
                y += 10;
            }
        }
        // Bouton
        boolean locked = c.contains("lock");
        int[][] cost = costs(c.getList("cost", Tag.TAG_COMPOUND));
        boolean creative = minecraft != null && minecraft.player != null && minecraft.player.isCreative();
        boolean can = !locked && (creative || affordable(cost));
        String label = locked ? lockText(c) : kind >= 0 ? WSLang.t("build.place_btn") : WSLang.t("build.buy_btn");
        if (!locked && !can) label = WSLang.t("build.too_expensive");
        btn(g, mx, my, x + 6, bottom - 22, dw - 12, 16, label, can, () -> {
            if (kind >= 0) act("start", String.valueOf(kind), 0);
            else act("buy", String.valueOf(c.getInt("code")), 0);
        });
    }

    /** Texte réduit (jusqu'à moitié) pour tenir dans {@code w} pixels. */
    private void fit(GuiGraphics g, String s, int x, int y, int w) {
        int tw = font.width(s);
        if (tw <= w) { g.drawString(font, s, x, y, 0xFFFFFFFF, false); return; }
        float k = Math.max(0.5f, w / (float) tw);
        g.pose().pushPose();
        g.pose().translate(x, y + (1 - k) * 4, 0);
        g.pose().scale(k, k, 1f);
        g.drawString(font, k <= 0.5f && tw * k > w ? font.plainSubstrByWidth(s, (int) (w / k) - 6) + "…" : s, 0, 0, 0xFFFFFFFF, false);
        g.pose().popPose();
    }

    // ─── Entrées ───

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (super.mouseClicked(mx, my, b)) return true;
        if (b != 0) return false;
        for (Hit h : new ArrayList<>(hits)) {
            if (UiKit.in(mx, my, h.x, h.y, h.w, h.h)) {
                Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                h.r.run();
                return true;
            }
        }
        confirmRepairAll = false;
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (UiKit.in(mx, my, gridX(), gridTop(), gridW(), gridBottom() - gridTop())) gridScroll -= (int) Math.signum(delta) * 24;
        else if (mx >= gridX() && mx < gridX() + gridW() && my > gridBottom()) builtScroll -= (int) Math.signum(delta) * 13;
        return true;
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent instanceof BuildScreen ? null : parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
