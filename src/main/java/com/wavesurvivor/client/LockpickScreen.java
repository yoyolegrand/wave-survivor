package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.VaultPackets;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

/**
 * 2.2 — Crochetage de la salle forte : 3 goupilles. Une aiguille va et vient sur une jauge ; cliquer (ou Espace) quand elle est dans la
 * zone verte soulève la goupille. La zone rétrécit et l'aiguille accélère à chaque goupille. Un raté = l'alarme (le serveur décide de la
 * suite). Avec le Crochet du cambrioleur, les zones sont bien plus larges. Échap : on abandonne sans rien déclencher.
 */
@OnlyIn(Dist.CLIENT)
public class LockpickScreen extends Screen {

    private static final float[] WIDTH = {0.22f, 0.16f, 0.11f};
    private static final float[] SPEED = {0.75f, 1.0f, 1.3f};   // allers-retours par seconde

    private final BlockPos door;
    private final boolean lockpick;
    private final Random rng = new Random();
    private int pin;
    private float zoneStart, zoneW;
    private long start = Util.getMillis(), flashUntil;
    private boolean done;

    private LockpickScreen(BlockPos door, boolean lockpick) {
        super(Component.literal(WSLang.t("conquest.vault.title")));
        this.door = door;
        this.lockpick = lockpick;
        newZone();
    }

    public static void open(BlockPos door, boolean lockpick) { Minecraft.getInstance().setScreen(new LockpickScreen(door, lockpick)); }

    private void newZone() {
        zoneW = Math.min(0.6f, WIDTH[pin] * (lockpick ? 2.4f : 1f));
        zoneStart = 0.05f + rng.nextFloat() * (0.9f - zoneW);
        start = Util.getMillis();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** Position de l'aiguille (0 à 1), aller-retour. */
    private float needle() {
        double t = (Util.getMillis() - start) / 1000.0 * SPEED[pin] * (lockpick ? 0.8 : 1.0);
        double f = t % 2.0;
        return (float) (f < 1 ? f : 2 - f);
    }

    private void attempt() {
        if (done) return;
        float n = needle();
        if (n >= zoneStart && n <= zoneStart + zoneW) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_PLACE, 1.4f + pin * 0.15f));
            pin++;
            flashUntil = Util.getMillis() + 250;
            if (pin >= 3) {
                done = true;
                NetworkHandler.CHANNEL.sendToServer(new VaultPackets.Result(door, true));
                onClose();
                return;
            }
            newZone();
        } else {
            done = true;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_BREAK, 0.8f));
            NetworkHandler.CHANNEL.sendToServer(new VaultPackets.Result(door, false));
            onClose();
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) { attempt(); return true; }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_SPACE) { attempt(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int w = Math.min(320, width - 40), x0 = (width - w) / 2, y0 = height / 2 - 40;
        g.fill(x0 - 10, y0 - 34, x0 + w + 10, y0 + 70, 0xE6101420);
        g.renderOutline(x0 - 10, y0 - 34, w + 20, 104, 0xFFE9C25A);
        g.drawCenteredString(font, WSLang.t("conquest.vault.title"), width / 2, y0 - 26, 0xFFE9C25A);
        g.drawCenteredString(font, WSLang.t(lockpick ? "conquest.vault.hint_pick" : "conquest.vault.hint"), width / 2, y0 - 14, 0xFFB8BECC);
        // Goupilles
        for (int i = 0; i < 3; i++) {
            int cx = width / 2 - 30 + i * 30;
            int col = i < pin ? 0xFF9CCC65 : i == pin ? 0xFFE9C25A : 0xFF4A5268;
            g.fill(cx - 5, y0, cx + 5, y0 + 14, col);
        }
        // Jauge
        int by = y0 + 26, bh = 14;
        g.fill(x0, by, x0 + w, by + bh, 0xFF1C2232);
        int zs = x0 + (int) (zoneStart * w), ze = x0 + (int) ((zoneStart + zoneW) * w);
        g.fill(zs, by, ze, by + bh, Util.getMillis() < flashUntil ? 0xFFFFFFFF : 0xFF3FAE5A);
        int nx = x0 + (int) (needle() * w);
        g.fill(nx - 1, by - 4, nx + 2, by + bh + 4, 0xFFE9C25A);
        g.drawCenteredString(font, WSLang.t("conquest.vault.pins", pin, 3), width / 2, by + bh + 10, 0xFFE2E6EF);
        super.render(g, mx, my, pt);
    }
}
