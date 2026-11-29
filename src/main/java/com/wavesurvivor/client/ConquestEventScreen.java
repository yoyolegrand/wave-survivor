package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ConquestPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — Étape sans combat de la Conquête (§5 bis) : un petit texte puis 2 ou 3 choix. En multijoueur, chacun vote (pastilles de couleur,
 * compte à rebours) ; une option impossible (coût non payable) est grisée.
 */
@OnlyIn(Dist.CLIENT)
public class ConquestEventScreen extends Screen {

    private static final int GOLD = 0xFFE9C25A, PANEL = 0xEE101624;
    private static final int[] VOTER = {0xFF4F9DFF, 0xFFFF9F40, 0xFF6BD66B, 0xFFFF5C5C, 0xFFB57BFF, 0xFFFFE15C, 0xFF5CE0E0, 0xFFFF7BC8};

    private ConquestPackets.EventOpen data;
    private final List<Button> buttons = new ArrayList<>();
    private int panelW = 380, panelX, panelY, textH, optH;

    private ConquestEventScreen(ConquestPackets.EventOpen data) {
        super(Component.literal(WSLang.t("conquest.ev." + data.id + ".title")));
        this.data = data;
    }

    /** Événement dont le joueur a fermé l'écran (Échap) : il ne se rouvre plus tout seul (sauf clic sur le Monolithe). */
    private static String dismissed;

    public static void receive(ConquestPackets.EventOpen pkt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ConquestEventScreen s && s.data.id.equals(pkt.id)) {
            s.data = pkt;
            s.rebuildWidgets();
        } else if (pkt.force || !pkt.id.equals(dismissed)) {
            dismissed = null;
            mc.setScreen(new ConquestEventScreen(pkt));
        }
    }

    /** Vote terminé : on oublie l'écran fermé. */
    public static void forget() { dismissed = null; }

    @Override
    public void onClose() {
        dismissed = data.id;
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private List<FormattedCharSequence> text() {
        return font.split(Component.literal(WSLang.t("conquest.ev." + data.id + ".text")), panelW - 24);
    }

    @Override
    protected void init() {
        buttons.clear();
        panelW = Math.min(380, width - 20);
        textH = text().size() * 10;
        int gap = 6;
        // Hauteur de chaque option : son texte complet, sur plusieurs lignes si besoin
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<Integer> hs = new java.util.ArrayList<>();
        optH = 0;
        for (int i = 0; i < data.options.size(); i++) {
            int votes = 0;
            for (ConquestPackets.VoteView v : data.votes) if (v.option() == i) votes++;
            String label = (data.myVote == i ? "▶ " : "") + WSLang.t(data.options.get(i).key()) + (data.teamSize > 1 && votes > 0 ? "  (" + votes + ")" : "");
            int lines = Math.max(1, font.split(Component.literal(label), panelW - 40).size());
            labels.add(label);
            hs.add(Math.max(22, 10 + lines * 10));
            optH += hs.get(i) + gap;
        }
        int h = 40 + textH + 12 + optH + (data.teamSize > 1 ? 14 : 0);
        panelX = (width - panelW) / 2;
        panelY = Math.max(10, (height - h) / 2);
        int y = panelY + 40 + textH + 12;
        for (int i = 0; i < data.options.size(); i++) {
            ConquestPackets.OptView o = data.options.get(i);
            String label = labels.get(i);
            final int idx = i;
            Button b = new WrapButton(panelX + 12, y, panelW - 24, hs.get(i), Component.literal(label),
                    btn -> NetworkHandler.CHANNEL.sendToServer(new ConquestPackets.Vote(1, idx)));
            b.active = o.enabled() && data.canVote;
            if (!o.enabled()) b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(WSLang.t("conquest.ev.cannot"))));
            buttons.add(addRenderableWidget(b));
            y += hs.get(i) + gap;
        }
    }

    /** Bouton dont le texte passe à la ligne (option d'événement longue : rien de coupé). */
    private static final class WrapButton extends Button {
        WrapButton(int x, int y, int w, int h, Component msg, OnPress press) {
            super(x, y, w, h, msg, press, DEFAULT_NARRATION);
        }

        @Override
        public void renderString(GuiGraphics g, net.minecraft.client.gui.Font font, int color) {
            List<FormattedCharSequence> lines = font.split(getMessage(), getWidth() - 16);
            int y = getY() + (getHeight() - lines.size() * 10) / 2 + 1;
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, getX() + (getWidth() - font.width(l)) / 2, y, color | (Mth.ceil(alpha * 255.0F) << 24), true);
                y += 10;
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xC0081226, 0xC01C355E);
        int h = 40 + textH + 12 + optH + (data.teamSize > 1 ? 14 : 0);
        g.fill(panelX, panelY, panelX + panelW, panelY + h, PANEL);
        g.renderOutline(panelX, panelY, panelW, h, GOLD);
        g.renderOutline(panelX + 2, panelY + 2, panelW - 4, h - 4, 0x50E9C25A);
        for (int[] c : new int[][]{{panelX, panelY}, {panelX + panelW - 1, panelY}, {panelX, panelY + h - 1}, {panelX + panelW - 1, panelY + h - 1}}) {
            g.fill(c[0] - 2, c[1] - 1, c[0] + 3, c[1] + 2, GOLD);
            g.fill(c[0] - 1, c[1] - 2, c[0] + 2, c[1] + 3, GOLD);
        }
        g.pose().pushPose();
        g.pose().translate(panelX + 12, panelY + 10, 0);
        g.pose().scale(1.6f, 1.6f, 1f);
        g.drawString(font, getTitle(), 0, 0, GOLD, true);
        g.pose().popPose();
        int y = panelY + 36;
        for (FormattedCharSequence line : text()) {
            g.drawString(font, line, panelX + 12, y, 0xFFE2E6EF, false);
            y += 10;
        }
        super.render(g, mx, my, pt);
        // 2.2 — Votes : le mini-étendard de chaque votant à droite de son option (infobulle au survol)
        String tip = null;
        for (int i = 0; i < buttons.size(); i++) {
            Button b = buttons.get(i);
            float s = Math.min(0.22f, (b.getHeight() - 2) / 80f);
            float vx = b.getX() + b.getWidth() - 4 - 54 * s;
            for (ConquestPackets.VoteView v : data.votes) if (v.option() == i) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                BannerArt.draw(g, com.wavesurvivor.horde.conquest.ConquestBanner.values()[Math.max(0, Math.min(com.wavesurvivor.horde.conquest.ConquestBanner.values().length - 1, v.banner()))],
                        v.design(), v.level(), vx, b.getY() + 1, s, BannerArt.time(pt), false);
                g.pose().popPose();
                if (mx >= vx && mx < vx + 54 * s && my >= b.getY() && my < b.getY() + b.getHeight())
                    tip = v.name() + " — " + WSLang.t("conquest.banner." + com.wavesurvivor.horde.conquest.ConquestBanner.values()[Math.max(0, Math.min(com.wavesurvivor.horde.conquest.ConquestBanner.values().length - 1, v.banner()))].id)
                            + " " + BannerArt.levelText(v.level());
                vx -= 54 * s + 2;
            }
        }
        if (tip != null) g.renderTooltip(font, Component.literal(tip), mx, my);
        if (data.teamSize > 1) {
            int voted = 0;
            for (ConquestPackets.VoteView v : data.votes) if (v.option() != -9) voted++;
            g.drawCenteredString(font, WSLang.t("conquest.map.vote_line", voted, data.teamSize, data.seconds), width / 2, panelY + h - 14, 0xFFC9CFDB);
        }
    }
}
