package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.function.Consumer;

/**
 * 2.2 — PALETTE DE COULEURS : les 16 couleurs du jeu en grille, clic = choisie (plus de couleur ratée en cliquant trop vite sur un
 * bouton qui défile). « Aucune » retire la couleur ; Échap / Annuler revient sans rien changer. Renvoie le code (0-9, a-f) ou null.
 */
@OnlyIn(Dist.CLIENT)
public class ColorPickerScreen extends Screen {

    private static final String CODES = "0123456789abcdef";
    private static final int SW = 28, GAP = 6;

    private final Screen parent;
    private final Character current;
    private final Consumer<Character> onPick;

    public ColorPickerScreen(Screen parent, Character current, Consumer<Character> onPick) {
        super(Component.literal(WSLang.t("ui.color_pick")));
        this.parent = parent;
        this.current = current;
        this.onPick = onPick;
    }

    private int gridX() { return width / 2 - (4 * SW + 3 * GAP) / 2; }
    private int gridY() { return height / 2 - (4 * SW + 3 * GAP) / 2 - 10; }

    @Override
    protected void init() {
        int y = gridY() + 4 * SW + 3 * GAP + 12;
        addRenderableWidget(Button.builder(Component.literal("§7∅ " + WSLang.t("ui.color_none")), b -> pick(null))
                .bounds(width / 2 - 104, y, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal(WSLang.t("ui.annuler")), b -> minecraft.setScreen(parent))
                .bounds(width / 2 + 4, y, 100, 20).build());
    }

    private void pick(Character c) {
        minecraft.setScreen(parent);
        onPick.accept(c);
    }

    private int at(double mx, double my) {
        for (int i = 0; i < 16; i++) {
            int x = gridX() + (i % 4) * (SW + GAP), y = gridY() + (i / 4) * (SW + GAP);
            if (mx >= x && mx < x + SW && my >= y && my < y + SW) return i;
        }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, gridY() - 22, 0xFFFFFFFF);
        int hover = at(mx, my);
        for (int i = 0; i < 16; i++) {
            char c = CODES.charAt(i);
            ChatFormatting f = ChatFormatting.getByCode(c);
            int rgb = f != null && f.getColor() != null ? f.getColor() : 0xFFFFFF;
            int x = gridX() + (i % 4) * (SW + GAP), y = gridY() + (i / 4) * (SW + GAP);
            boolean sel = current != null && current == c;
            int border = sel ? 0xFFFFD84A : i == hover ? 0xFFFFFFFF : 0xFF3A3F55;
            g.fill(x - 2, y - 2, x + SW + 2, y + SW + 2, border);
            g.fill(x, y, x + SW, y + SW, 0xFF000000 | rgb);
        }
        if (hover >= 0) {
            ChatFormatting f = ChatFormatting.getByCode(CODES.charAt(hover));
            if (f != null) g.drawCenteredString(font, Component.literal(WSLang.t("ui.color_sample")).withStyle(f), width / 2, gridY() + 4 * SW + 3 * GAP + 2, 0xFFFFFFFF);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i >= 0) {
            pick(CODES.charAt(i));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() { minecraft.setScreen(parent); }
}
