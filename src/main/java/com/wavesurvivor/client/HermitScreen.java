package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.HermitPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerDataHolder;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.4 — Dialogue avec l'ermite de la montagne : panneau doré en bas de l'écran, buste animé à gauche, paroles écrites lettre par lettre,
 * fiche de la quête (objectif, avancement, récompenses) et boutons. Le jeu continue derrière ; la fenêtre suit l'état de la quête.
 */
@OnlyIn(Dist.CLIENT)
public class HermitScreen extends Screen {

    private static final int PORTRAIT_W = 84, PORTRAIT_H = 104, PAD = 14, FILL = 0xF2101624, SLOT = 0xFF1B2336, SLOT_EDGE = 0xFF3B4560,
            GREEN = 0xFF7FE08A, RED = 0xFFFF7A70, BLUE = 0xFF9CC8FF;
    /** Lettres écrites par seconde. */
    private static final int SPEED = 55;
    private static final String[] RELICS = {"minecraft:echo_shard", "minecraft:heart_of_the_sea", "minecraft:nautilus_shell"};

    private record Chip(String icon, String text, int x, int row, int w) {}

    private HermitPackets.Dialog d;
    private LivingEntity bust;
    private List<String> lines = List.of(), goal = List.of();
    private final List<Chip> chips = new ArrayList<>();
    private int chipRows, letters, x0, y0, w, h, colX, colW;
    private long since;
    private boolean sent;
    /** Fenêtre de jeu trop basse : la ligne « Récompenses » disparaît, les objets restent. */
    private boolean compact;

    private HermitScreen(HermitPackets.Dialog d) {
        super(Component.literal(WSLang.t("conquest.hermit.ui.name")));
        this.d = d;
        since = System.currentTimeMillis();
    }

    public static void receive(HermitPackets.Dialog d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof HermitScreen s) {
            boolean same = d.speech.equals(s.d.speech);
            s.d = d;
            s.sent = false;
            if (!same) s.since = System.currentTimeMillis();
            s.rebuildWidgets();
        } else if (d.open && mc.screen == null) mc.setScreen(new HermitScreen(d));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** Copie de l'ermite pour le portrait (l'original garde son nom au-dessus de la tête). */
    private LivingEntity bust() {
        if (bust != null || minecraft == null || minecraft.level == null) return bust;
        Entity e = minecraft.level.getEntity(d.entity);
        if (!(e instanceof LivingEntity)) return null;
        if (!(e.getType().create(minecraft.level) instanceof LivingEntity c)) return null;
        if (e instanceof VillagerDataHolder a && c instanceof VillagerDataHolder b) b.setVillagerData(a.getVillagerData());
        return bust = c;
    }

    private List<String> split(String s, int width) {
        return font.getSplitter().splitLines(s, width, Style.EMPTY).stream().map(FormattedText::getString).toList();
    }

    private boolean card() { return d.state != HermitPackets.TALK; }

    /** Hauteur de la fiche de quête : séparateur, titre, objectif, avancement, récompenses. */
    private int cardH() { return card() ? 14 + 20 + goal.size() * 10 + (d.progress.isEmpty() ? 0 : 14) + (rewards() ? (compact ? 5 : 19) + chipRows * 20 : 0) : 0; }

    private int height() { return Math.max(PORTRAIT_H + 18, lines.size() * 11 + 4 + cardH()) + 20 + PAD * 2 + 4; }

    private boolean rewards() { return d.state != HermitPackets.FAILED; }

    @Override
    protected void init() {
        w = Math.min(470, width - 16);
        colW = w - PORTRAIT_W - PAD * 3;
        lines = split(d.speech, colW);
        letters = lines.stream().mapToInt(String::length).sum();
        goal = split(d.goal, colW);
        chips.clear();
        chipRows = 0;
        int cx = 0;
        for (String[] c : new String[][]{{"wavesurvivor:conquest_seal", WSLang.t("conquest.hermit.ui.seals", d.seals)},
                {"minecraft:enchanted_book", WSLang.t("conquest.hermit.ui.bless" + Math.max(0, Math.min(3, d.rarity)))}, {"minecraft:chest", WSLang.t("conquest.hermit.ui.chest")}}) {
            int cw = font.width(c[1]) + 26;
            if (cx > 0 && cx + cw > colW) { cx = 0; chipRows++; }
            chips.add(new Chip(c[0], c[1], cx, chipRows, cw));
            cx += cw + 5;
        }
        chipRows++;
        compact = false;
        h = height();
        if (h > height - 8) { compact = true; h = height(); }
        x0 = (width - w) / 2;
        y0 = Math.max(2, height - h - Math.min(10, Math.max(2, (height - h) / 2)));
        colX = x0 + PAD * 2 + PORTRAIT_W;
        int by = y0 + h - PAD - 18, right = x0 + w - PAD;
        if (d.state == HermitPackets.OFFER) {
            String yes = WSLang.t(d.team ? "conquest.hermit.ui.accept_team" : "conquest.hermit.ui.accept"), no = WSLang.t("conquest.hermit.ui.later");
            int yw = font.width(yes) + 24, nw = font.width(no) + 24;
            GoldButton b = new GoldButton(right - yw, by, yw, yes, true, btn -> {
                if (sent) return;
                sent = true;   // la réponse du serveur met la fenêtre à jour
                NetworkHandler.CHANNEL.sendToServer(new HermitPackets.Accept());
            });
            addRenderableWidget(new GoldButton(right - yw - 8 - nw, by, nw, no, false, btn -> onClose()));
            addRenderableWidget(b);
        } else {
            String bye = WSLang.t("conquest.hermit.ui.bye");
            int bw = font.width(bye) + 24;
            addRenderableWidget(new GoldButton(right - bw, by, bw, bye, false, btn -> onClose()));
        }
    }

    /** L'ermite est loin, le joueur est tombé ou vient d'être frappé : la conversation s'arrête. */
    @Override
    public void tick() {
        if (bust != null) bust.tickCount++;
        if (minecraft == null || minecraft.player == null || minecraft.level == null) return;
        Entity e = minecraft.level.getEntity(d.entity);
        if (!minecraft.player.isAlive() || minecraft.player.hurtTime > 0 || e == null || e.distanceToSqr(minecraft.player) > 9 * 9) onClose();
    }

    private int written() { return (int) Math.min(letters, (System.currentTimeMillis() - since) * SPEED / 1000); }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        since = 0;   // tout le texte d'un coup
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, Math.max(0, y0 - 60), width, height, 0x00060810, 0xB0060810);
        UiKit.frame(g, x0, y0, x0 + w, y0 + h, UiKit.GOLD, FILL, 0xFFFFE9A8);
        int written = written();
        portrait(g, mx, my, written < letters);
        // Paroles
        int y = y0 + PAD, left = written;
        for (String s : lines) {
            if (left > 0) g.drawString(font, left >= s.length() ? s : s.substring(0, left), colX, y, UiKit.INK, false);
            left -= s.length();
            y += 11;
        }
        if (card()) quest(g, y + 4);
        super.render(g, mx, my, pt);
    }

    private void portrait(GuiGraphics g, int mx, int my, boolean talking) {
        int px = x0 + PAD, py = y0 + PAD;
        g.fillGradient(px, py, px + PORTRAIT_W, py + PORTRAIT_H, 0xFF2A344C, 0xFF141A28);
        LivingEntity e = bust();
        if (e != null) {
            float ry = (float) Math.atan((px + PORTRAIT_W / 2f - mx) / 90f), rx = (float) Math.atan((py + 40f - my) / 90f);
            long now = System.currentTimeMillis();
            float nod = talking ? (float) Math.sin(now / 95.0) * 5 : (float) Math.sin(now / 900.0) * 1.5f;
            if (e instanceof Villager v) v.setUnhappyCounter(d.state == HermitPackets.FAILED && talking ? 20 : 0);   // il secoue la tête
            e.yBodyRot = e.yBodyRotO = 180 + ry * 14;
            e.setYRot(180 + ry * 30);
            e.yHeadRot = e.yHeadRotO = e.getYRot();
            e.setXRot(-rx * 14 + nod);
            e.xRotO = e.getXRot();
            g.enableScissor(px + 1, py + 1, px + PORTRAIT_W - 1, py + PORTRAIT_H - 1);
            InventoryScreen.renderEntityInInventory(g, px + PORTRAIT_W / 2, py + PORTRAIT_H + 52, 72, new Quaternionf().rotateZ((float) Math.PI), null, e);
            g.disableScissor();
        }
        g.renderOutline(px, py, PORTRAIT_W, PORTRAIT_H, UiKit.GOLD_D);
        g.renderOutline(px - 1, py - 1, PORTRAIT_W + 2, PORTRAIT_H + 2, 0xFF06070C);
        UiKit.czCenter(g, font, getTitle().getString(), px + PORTRAIT_W / 2f, py + PORTRAIT_H + 5, 11, UiKit.GOLD, true);
    }

    private void quest(GuiGraphics g, int y) {
        UiKit.ornament(g, colX, colX + colW, y + 5, UiKit.GOLD_D, UiKit.GOLD);
        y += 14;
        UiKit.item(g, icon(), colX, y - 1, 14);
        UiKit.cz(g, font, d.title, colX + 18, y - 1, 15, UiKit.GOLD, true);
        String opt = WSLang.t("conquest.hermit.ui.optional");
        if (d.state == HermitPackets.OFFER && UiKit.czWidth(font, d.title, 15) + 28 + font.width(opt) < colW) g.drawString(font, opt, colX + colW - font.width(opt), y + 3, UiKit.MUTED, false);
        y += 20;
        for (String s : goal) {
            g.drawString(font, s, colX, y, UiKit.INK, false);
            y += 10;
        }
        if (!d.progress.isEmpty()) {
            int c = d.state == HermitPackets.DONE ? GREEN : d.state == HermitPackets.FAILED ? RED : BLUE;
            UiKit.diamond(g, colX + 3, y + 6, 2, c);
            int px = g.drawString(font, d.progress, colX + 10, y + 3, c, false) + 6;
            if (d.relics >= 0 && d.state == HermitPackets.ACTIVE) for (int i = 0; i < RELICS.length; i++) {
                UiKit.item(g, RELICS[i], px + i * 14, y + 1, 12);
                if ((d.relics >> i & 1) == 0) {   // pas encore retrouvée : assombrie
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    g.fill(px + i * 14, y + 1, px + i * 14 + 12, y + 13, 0xC8101624);
                    g.pose().popPose();
                }
            }
            y += 14;
        }
        if (!rewards()) return;
        if (!compact) g.drawString(font, WSLang.t("conquest.hermit.ui.rewards"), colX, y + 7, UiKit.MUTED, false);
        y += compact ? 5 : 19;
        for (Chip c : chips) {
            int cx = colX + c.x(), cy = y + c.row() * 20;
            g.fill(cx, cy, cx + c.w(), cy + 17, SLOT);
            g.renderOutline(cx, cy, c.w(), 17, SLOT_EDGE);
            UiKit.item(g, c.icon(), cx + 4, cy + 2, 13);
            g.drawString(font, c.text(), cx + 21, cy + 5, UiKit.INK, false);
        }
    }

    private String icon() {
        return switch (d.quest) {
            case "relics" -> "minecraft:echo_shard";
            case "flawless" -> "minecraft:totem_of_undying";
            case "timed" -> "minecraft:clock";
            default -> "minecraft:iron_pickaxe";
        };
    }

    /** Bouton dessiné dans le style du panneau (doré = action principale). */
    private static final class GoldButton extends Button {
        private final boolean main;

        GoldButton(int x, int y, int w, String label, boolean main, OnPress press) {
            super(x, y, w, 18, Component.literal(label), press, DEFAULT_NARRATION);
            this.main = main;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            boolean on = isHoveredOrFocused();
            UiKit.button(g, Minecraft.getInstance().font, getX(), getY(), getWidth(), getHeight(), getMessage().getString(), main ? 0xFF6A4F16 : SLOT,
                    main ? UiKit.GOLD : on ? 0xFF9AA4C0 : 0xFF5B6480, on);
        }
    }
}
