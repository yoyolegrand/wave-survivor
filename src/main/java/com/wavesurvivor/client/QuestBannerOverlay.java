package com.wavesurvivor.client;

import com.wavesurvivor.network.HermitPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.ArrayDeque;
import java.util.List;

/**
 * 2.4 — Bannière d'annonce des quêtes de l'ermite, en haut au centre : elle descend, reste quelques secondes et s'efface. Or = acceptée,
 * vert = remplie, rouge = manquée. Deux annonces rapprochées passent l'une après l'autre.
 */
@OnlyIn(Dist.CLIENT)
public final class QuestBannerOverlay implements IGuiOverlay {

    public static final QuestBannerOverlay INSTANCE = new QuestBannerOverlay();
    private static final int LIFE = 6000, IN = 260, OUT = 500;
    private static final ArrayDeque<HermitPackets.Banner> WAITING = new ArrayDeque<>();
    private static HermitPackets.Banner shown;
    private static long start;

    private QuestBannerOverlay() {}

    public static void push(HermitPackets.Banner b) {
        WAITING.add(b);
        if (shown != null) start = Math.min(start, System.currentTimeMillis() - (LIFE - OUT));   // la précédente laisse la place
    }

    private static int fade(int argb, float a) { return (Math.max(5, Math.round((argb >>> 24) * a)) << 24) | (argb & 0xFFFFFF); }

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float pt, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) { shown = null; WAITING.clear(); return; }
        if (mc.options.hideGui) return;
        long now = System.currentTimeMillis();
        if (shown != null && now - start > LIFE) shown = null;
        if (shown == null) {
            shown = WAITING.poll();
            if (shown == null) return;
            start = now;
        }
        long age = now - start;
        float in = Mth.clamp(age / (float) IN, 0, 1), a = Math.min(in, Mth.clamp((LIFE - age) / (float) OUT, 0, 1));
        if (a < 0.04f) return;
        int edge = shown.kind == 1 ? 0xFF6FD37C : shown.kind == 2 ? 0xFFE0625A : UiKit.GOLD, text = shown.kind == 1 ? 0xFFB9F2BF : shown.kind == 2 ? 0xFFFFB3AC : 0xFFF3D88A;
        Font f = mc.font;
        int max = Math.min(260, sw - 20);
        List<FormattedCharSequence> under = f.split(Component.literal(shown.under), max - 24);
        float px = Math.min(16, 16f * (max - 24) / Math.max(1, UiKit.czWidth(f, shown.title, 16)));
        int w = Math.max(f.width(shown.over), UiKit.czWidth(f, shown.title, px));
        for (FormattedCharSequence s : under) w = Math.max(w, f.width(s));
        w = Math.min(max, Math.max(170, w + 28));
        int h = 45 + under.size() * 10, x = (sw - w) / 2, y = 44 - Math.round((1 - in) * (1 - in) * 24);
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        UiKit.frame(g, x, y, x + w, y + h, fade(edge, a), fade(0xE6101624, a), fade(text, a));
        g.drawString(f, shown.over, x + (w - f.width(shown.over)) / 2, y + 9, fade(0xFFB4BACB, a), false);
        UiKit.czCenter(g, f, shown.title, x + w / 2f, y + 20, px, fade(text, a), true);
        int ty = y + 39;
        for (FormattedCharSequence s : under) {
            g.drawString(f, s, x + (w - f.width(s)) / 2, ty, fade(UiKit.INK, a), false);
            ty += 10;
        }
        g.pose().popPose();
    }
}
