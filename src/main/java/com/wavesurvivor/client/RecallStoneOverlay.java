package com.wavesurvivor.client;

import com.wavesurvivor.horde.hearth.RecallStoneItem;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * 2.3 — PIERRE DE RAPPEL : pendant qu'on la tient (5 s), une barre sous le viseur se remplit jusqu'à la téléportation,
 * avec le temps restant.
 */
@OnlyIn(Dist.CLIENT)
public final class RecallStoneOverlay implements IGuiOverlay {

    public static final RecallStoneOverlay INSTANCE = new RecallStoneOverlay();

    private RecallStoneOverlay() {}

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenW, int screenH) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.options.hideGui || !p.isUsingItem() || !(p.getUseItem().getItem() instanceof RecallStoneItem)) return;
        int total = p.getUseItem().getUseDuration();
        float done = Math.min(1f, (total - p.getUseItemRemainingTicks() + partialTick) / (float) total);
        int w = 120, x = (screenW - w) / 2, y = screenH / 2 + 14;
        g.fill(x - 2, y - 2, x + w + 2, y + 7, 0xA0000000);
        g.fill(x, y, x + (int) (w * done), y + 5, 0xFF4FD8E8);
        g.fill(x, y, x + (int) (w * done), y + 1, 0xFFB8F4FA);
        float left = (1f - done) * total / 20f;
        String s = WSLang.t("hearth.recall.progress", String.format(java.util.Locale.ROOT, "%.1f", left));
        g.drawString(mc.font, s, (screenW - mc.font.width(s)) / 2, y + 10, 0xFFB8F4FA, true);
    }
}
