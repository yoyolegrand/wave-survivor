package com.wavesurvivor.client;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.ScreenFxPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 2.2 — Côté client des effets d'écran : flash coloré qui s'estompe et secousse de caméra qui s'amortit. */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ScreenFxClient {

    private ScreenFxClient() {}

    private static int flashColor, flashTotal, flashLeft;
    private static float shake;
    private static int shakeTotal, shakeLeft;

    /** Cœur volant (Fiole de vie) : début en ms, 0 = aucun. */
    private static long heartAt;

    public static void onPacket(ScreenFxPacket p) {
        if (p.icon == 1) heartAt = net.minecraft.Util.getMillis();
        if (p.flashColor != 0) { flashColor = p.flashColor; flashTotal = flashLeft = Math.max(1, p.ticks); }
        if (p.shake > 0 && (shakeLeft <= 0 || p.shake >= shake * shakeLeft / Math.max(1f, shakeTotal))) {
            shake = p.shake;
            shakeTotal = shakeLeft = Math.max(1, p.ticks);
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (flashLeft > 0) flashLeft--;
        if (shakeLeft > 0) shakeLeft--;
    }

    /** Secousse : petits à-coups de lacet / tangage / roulis qui diminuent jusqu'à la fin. */
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles ev) {
        if (shakeLeft <= 0 || Minecraft.getInstance().isPaused()) return;
        float t = (float) (Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() + ev.getPartialTick() : 0);
        float k = shake * Math.max(0f, (shakeLeft - (float) ev.getPartialTick()) / shakeTotal);
        ev.setYaw(ev.getYaw() + (float) Math.sin(t * 2.7) * 1.4f * k);
        ev.setPitch(ev.getPitch() + (float) Math.sin(t * 3.3 + 1.7) * 1.4f * k);
        ev.setRoll(ev.getRoll() + (float) Math.sin(t * 2.1 + 0.6) * 2.0f * k);
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post ev) {
        drawHeart(ev);
        if (flashLeft <= 0) return;
        float k = Math.max(0f, (flashLeft - ev.getPartialTick()) / flashTotal);
        int a = (int) (((flashColor >>> 24) & 255) * k);
        if (a <= 0) return;
        int w = ev.getWindow().getGuiScaledWidth(), h = ev.getWindow().getGuiScaledHeight();
        ev.getGuiGraphics().fill(0, 0, w, h, (a << 24) | (flashColor & 0xFFFFFF));
    }

    /** Le cœur grossit au centre, puis file en arc vers la ligne des vies du HUD et y éclate en petit anneau. */
    private static void drawHeart(RenderGuiEvent.Post ev) {
        if (heartAt == 0) return;
        long t = net.minecraft.Util.getMillis() - heartAt;
        if (t > 1300) { heartAt = 0; return; }
        var g = ev.getGuiGraphics();
        int w = ev.getWindow().getGuiScaledWidth(), h = ev.getWindow().getGuiScaledHeight();
        float sx = w / 2f, sy = h / 2f - 20, tx = 14, ty = 55 + (ConquestHud.bottom() > 0 ? 0 : 0);
        float x, y, s;
        if (t < 350) {   // apparition : il gonfle au centre
            float k = t / 350f;
            x = sx; y = sy - k * 6; s = 0.5f + 2.5f * k;
        } else if (t < 1050) {   // vol en arc vers le HUD
            float k = (t - 350) / 700f;
            k = k * k * (3 - 2 * k);
            x = sx + (tx - sx) * k;
            y = sy - 6 + (ty - sy + 6) * k - (float) Math.sin(k * Math.PI) * 40;
            s = 3f - 2f * k;
        } else {   // arrivée : anneau qui s'élargit
            float k = (t - 1050) / 250f;
            int r = (int) (4 + k * 10), a = (int) ((1 - k) * 200);
            int col = (a << 24) | ConquestHudKit.RED;
            g.fill((int) tx - r, (int) ty - r, (int) tx + r, (int) ty - r + 1, col);
            g.fill((int) tx - r, (int) ty + r - 1, (int) tx + r, (int) ty + r, col);
            g.fill((int) tx - r, (int) ty - r, (int) tx - r + 1, (int) ty + r, col);
            g.fill((int) tx + r - 1, (int) ty - r, (int) tx + r, (int) ty + r, col);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 400);
        g.pose().scale(s, s, 1f);
        ConquestHudKit.icon(g, "icon_heart", -4, -4, ConquestHudKit.RED);
        g.pose().popPose();
    }
}
