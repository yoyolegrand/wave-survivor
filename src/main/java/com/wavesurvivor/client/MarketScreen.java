package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.HearthPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.3 (6c) — ÉCRAN DU MARCHÉ : échange de ressources de la réserve du foyer. On choisit ce qu'on donne et ce qu'on reçoit,
 * la quantité reçue, et l'écran montre le prix exact avant d'échanger (le serveur revérifie tout). Ouvert depuis la fiche du
 * Marché ou depuis l'onglet Réserve du Cœur (← Retour y ramène).
 */
@OnlyIn(Dist.CLIENT)
public class MarketScreen extends Screen {

    private static final int W = 300, H = 262, NRES = 5;
    private CompoundTag t;
    private final boolean fromHearth;
    private static int give = 1, get = 0, amount = 10;
    /** Onglet : 0 = échange de ressources, 1 = offres du jour (tables des villageois). */
    private static int tab = 0;
    private int L, T;
    private record Hit(int x, int y, int w, int h, Runnable r) {}
    private final List<Hit> hits = new ArrayList<>();

    public MarketScreen(CompoundTag t, boolean fromHearth) {
        super(Component.literal(WSLang.t("market.title")));
        this.t = t;
        this.fromHearth = fromHearth;
    }

    public boolean same(CompoundTag tag) { return t.getUUID("id").equals(tag.getUUID("id")); }

    public void update(CompoundTag tag) { t = tag; }

    private double rate() { return t.getDouble("marketRate"); }

    private int have(int r) { int[] v = t.getIntArray("reserve"); return r < v.length ? v[r] : 0; }

    private int cost() { return (int) Math.ceil(amount * rate()); }

    /** Le plus grand échange possible (réserve de la ressource donnée, place pour la ressource reçue). */
    private int maxAmount() {
        if (rate() <= 0) return 0;
        int byHave = (int) Math.floor(have(give) / rate());
        int room = Math.max(0, t.getInt("cap") - have(get));
        return Math.max(0, Math.min(byHave, room));
    }

    private void trade() {
        NetworkHandler.CHANNEL.sendToServer(new HearthPackets.Action(t.getUUID("id"), "trade", give + "," + get, amount));
    }

    @Override
    protected void init() {
        L = (width - W) / 2;
        T = (height - H) / 2;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private void btn(GuiGraphics g, int mx, int my, int x, int y, int w, String label, boolean on, Runnable r) {
        boolean hov = on && UiKit.in(mx, my, x, y, w, 16);
        UiKit.button(g, font, x, y, w, 16, on ? label : "§8" + label.replaceAll("§.", ""), on ? 0xFF2A2418 : 0xFF1A1A1A, on ? UiKit.GOLD_D : 0xFF3A3A3A, hov);
        if (on) hits.add(new Hit(x, y, w, 16, r));
    }

    /** Colonne de 5 ressources ; la sélection est encadrée en or. */
    private void column(GuiGraphics g, int mx, int my, int x, int y, String title, boolean giveCol) {
        g.drawString(font, "§e" + WSLang.t(title), x, y, 0xFFFFFFFF, false);
        y += 12;
        for (int r = 0; r < NRES; r++) {
            final int rr = r;
            boolean sel = giveCol ? give == r : get == r;
            boolean other = giveCol ? get == r : give == r;
            int bg = sel ? 0x40E9C25A : UiKit.in(mx, my, x, y, 128, 18) ? 0x30FFFFFF : 0x18FFFFFF;
            g.fill(x, y, x + 128, y + 18, bg);
            if (sel) g.renderOutline(x, y, 128, 18, UiKit.GOLD);
            UiKit.item(g, ResourceStyle.icon(r), x + 2, y + 2, 14);
            g.drawString(font, (other ? "§8" : "") + ResourceStyle.shortName(r), x + 20, y + 5, other ? 0xFF666666 : ResourceStyle.color(r), false);
            String n = String.valueOf(have(r));
            g.drawString(font, "§7" + n, x + 124 - font.width(n), y + 5, 0xFFFFFFFF, false);
            hits.add(new Hit(x, y, 128, 18, () -> {
                if (giveCol) { if (rr == get) get = give; give = rr; }
                else { if (rr == give) give = get; get = rr; }
            }));
            y += 20;
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        hits.clear();
        UiKit.frame(g, L, T, L + W, T + H, UiKit.GOLD_D, 0xF0141210, UiKit.GOLD);
        UiKit.czCenter(g, font, WSLang.t("market.title"), L + W / 2f, T + 7, 12, UiKit.GOLD, true);
        btn(g, mx, my, L + W - 24, T + 5, 18, "§c✕", true, () -> {
            NetworkHandler.CHANNEL.sendToServer(new HearthPackets.Action(t.getUUID("id"), "close", "", 0));
            Minecraft.getInstance().setScreen(null);
        });
        if (fromHearth) btn(g, mx, my, L + 6, T + 5, 60, "← " + WSLang.t("build.back"), true, this::onClose);
        int y = T + 24;
        if (rate() <= 0) {
            g.drawCenteredString(font, "§c" + WSLang.t("market.none"), L + W / 2, T + H / 2, 0xFFFFFFFF);
            super.render(g, mx, my, pt);
            return;
        }
        // Onglets
        int tw = (W - 20) / 2;
        btn(g, mx, my, L + 8, y, tw, (tab == 0 ? "§e§l" : "§7") + WSLang.t("market.tab.resources"), true, () -> tab = 0);
        btn(g, mx, my, L + 12 + tw, y, tw, (tab == 1 ? "§e§l" : "§7") + WSLang.t("market.tab.offers"), true, () -> tab = 1);
        y += 20;
        if (tab == 1) { offers(g, mx, my, y); super.render(g, mx, my, pt); return; }
        for (FormattedCharSequence line : font.split(Component.literal("§7" + WSLang.t("market.explain")), W - 16)) {
            g.drawString(font, line, L + 8, y, 0xFFFFFFFF, false);
            y += 10;
        }
        y += 4;
        column(g, mx, my, L + 8, y, "market.give", true);
        g.drawString(font, "§6➜", L + W / 2 - 3, y + 50, 0xFFFFFFFF, false);
        column(g, mx, my, L + W - 136, y, "market.get", false);
        y += 12 + 5 * 20 + 4;
        // Quantité reçue
        if (give == get) get = (give + 1) % NRES;
        int max = maxAmount();
        amount = Math.max(1, amount);
        g.drawString(font, "§7" + WSLang.t("market.amount"), L + 8, y + 4, 0xFFFFFFFF, false);
        int bx = L + 96;
        btn(g, mx, my, bx, y, 24, "−10", amount > 1, () -> amount = Math.max(1, amount - 10));
        btn(g, mx, my, bx + 26, y, 18, "−", amount > 1, () -> amount = Math.max(1, amount - 1));
        String a = "§f§l" + amount;
        g.drawString(font, a, bx + 44 + (30 - font.width(a)) / 2, y + 4, 0xFFFFFFFF, false);
        btn(g, mx, my, bx + 74, y, 18, "+", true, () -> amount++);
        btn(g, mx, my, bx + 94, y, 24, "+10", true, () -> amount += 10);
        btn(g, mx, my, bx + 120, y, 30, WSLang.t("market.max"), max > 0, () -> amount = Math.max(1, maxAmount()));
        y += 20;
        // Aperçu + taux
        String r = rate() == Math.floor(rate()) ? String.valueOf((int) rate()) : String.valueOf(rate()).replace('.', ',');
        g.drawString(font, "§8" + WSLang.t("market.rate", r), L + 8, y, 0xFFFFFFFF, false);
        y += 11;
        int c = cost();
        boolean enough = have(give) >= c, room = have(get) + amount <= t.getInt("cap");
        g.drawString(font, (enough && room ? "§a" : "§c") + WSLang.t("market.preview", c, ResourceStyle.shortName(give), amount, ResourceStyle.shortName(get)), L + 8, y, 0xFFFFFFFF, false);
        y += 11;
        if (!enough) g.drawString(font, "§c" + WSLang.t("market.short", ResourceStyle.shortName(give)), L + 8, y, 0xFFFFFFFF, false);
        else if (!room) g.drawString(font, "§c" + WSLang.t("market.full", ResourceStyle.shortName(get)), L + 8, y, 0xFFFFFFFF, false);
        btn(g, mx, my, L + W - 98, T + H - 22, 90, "§a" + WSLang.t("market.trade"), enough && room, this::trade);
        super.render(g, mx, my, pt);
    }

    /** Offres du jour : coût (1 ou 2 objets) → objet reçu, achats restants, bouton Échanger. Émeraudes = Monnaie de la réserve. */
    private void offers(GuiGraphics g, int mx, int my, int y) {
        for (FormattedCharSequence line : font.split(Component.literal("§7" + WSLang.t("market.offers.explain")), W - 16)) {
            g.drawString(font, line, L + 8, y, 0xFFFFFFFF, false);
            y += 10;
        }
        y += 4;
        net.minecraft.nbt.ListTag l = t.getList("offers", net.minecraft.nbt.Tag.TAG_COMPOUND);
        if (l.isEmpty()) { g.drawString(font, "§8" + WSLang.t("market.offers.none"), L + 8, y, 0xFFFFFFFF, false); return; }
        net.minecraft.world.item.ItemStack hover = null;
        for (int i = 0; i < l.size(); i++) {
            CompoundTag e = l.getCompound(i);
            net.minecraft.world.item.ItemStack a = net.minecraft.world.item.ItemStack.of(e.getCompound("a"));
            net.minecraft.world.item.ItemStack b = e.contains("b") ? net.minecraft.world.item.ItemStack.of(e.getCompound("b")) : net.minecraft.world.item.ItemStack.EMPTY;
            net.minecraft.world.item.ItemStack r = net.minecraft.world.item.ItemStack.of(e.getCompound("r"));
            int left = e.getInt("left");
            g.fill(L + 8, y, L + W - 8, y + 26, 0x20FFFFFF);
            int x = L + 12;
            for (net.minecraft.world.item.ItemStack st : new net.minecraft.world.item.ItemStack[]{a, b}) {
                if (st.isEmpty()) continue;
                g.renderItem(st, x, y + 5);
                g.renderItemDecorations(font, st, x, y + 5);
                if (UiKit.in(mx, my, x, y + 5, 16, 16)) hover = st;
                x += 22;
            }
            g.drawString(font, "§6➜", x + 2, y + 9, 0xFFFFFFFF, false);
            x += 16;
            g.renderItem(r, x, y + 5);
            g.renderItemDecorations(font, r, x, y + 5);
            if (UiKit.in(mx, my, x, y + 5, 16, 16)) hover = r;
            String name = r.getHoverName().getString();
            int maxW = L + W - 110 - (x + 22);
            if (font.width(name) > maxW) name = font.plainSubstrByWidth(name, maxW - 6) + "…";
            g.drawString(font, name, x + 22, y + 5, 0xFFFFFFFF, false);
            g.drawString(font, "§8" + WSLang.t("market.offers.left", left), x + 22, y + 15, 0xFFFFFFFF, false);
            final int idx = i;
            btn(g, mx, my, L + W - 92, y + 5, 80, "§a" + WSLang.t("market.trade"), left > 0,
                    () -> NetworkHandler.CHANNEL.sendToServer(new HearthPackets.Action(t.getUUID("id"), "vtrade", "", idx)));
            y += 30;
        }
        if (hover != null) g.renderTooltip(font, hover, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (b == 0) for (Hit h : new ArrayList<>(hits)) if (UiKit.in(mx, my, h.x(), h.y(), h.w(), h.h())) {
            h.r().run();
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
            return true;
        }
        return super.mouseClicked(mx, my, b);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == 1) return false;
        amount = Math.max(1, amount + (delta > 0 ? 1 : -1) * (hasShiftDown() ? 10 : 1));
        return true;
    }

    /** Retour : au Cœur du foyer (onglet Réserve) si on vient de là ; sinon on ferme (le serveur oublie l'écran ouvert). */
    @Override
    public void onClose() {
        if (fromHearth) { HearthScreen.reopen(t); return; }
        NetworkHandler.CHANNEL.sendToServer(new HearthPackets.Action(t.getUUID("id"), "close", "", 0));
        super.onClose();
    }
}
