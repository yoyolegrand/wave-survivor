package com.wavesurvivor.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.fusion.FusedRelic;
import com.wavesurvivor.fusion.FusionAstrolabeMenu;
import com.wavesurvivor.fusion.FusionRules;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import static com.wavesurvivor.client.ConquestHudKit.CINZEL;
import static com.wavesurvivor.client.ConquestHudKit.INTER;
import static com.wavesurvivor.client.ConquestHudKit.INTER_BOLD;
import static com.wavesurvivor.fusion.FusionAstrolabeBlockEntity.*;

/**
 * 2.2 — Écran de l'ASTROLABE DE FUSION (coordonnées : docs/fusion/layout_fusion_astrolabe.json ; aperçu :
 * docs/fusion/gui_final_preview.png). Onglets Fusionner / Séparer, gemmes de contrôle (même slot, reliques différentes, jamais
 * fusionnée, catalyseur), coût en PR (rouge s'il manque), bouton à trois états, halo de l'astrolabe qui pulse pendant l'animation.
 */
@OnlyIn(Dist.CLIENT)
public class FusionAstrolabeScreen extends AbstractContainerScreen<FusionAstrolabeMenu> {

    private static final ResourceLocation BG_FUSE = new ResourceLocation(WaveSurvivorMod.MODID, "textures/gui/fusion_astrolabe_fuse.png");
    private static final ResourceLocation BG_SEP = new ResourceLocation(WaveSurvivorMod.MODID, "textures/gui/fusion_astrolabe_separate.png");
    private static final ResourceLocation WIDGETS = new ResourceLocation(WaveSurvivorMod.MODID, "textures/gui/fusion_astrolabe_widgets.png");
    private static final int GOLD = 0xFFE28C, TEXT = 0xF0E8D6, MUTED = 0xA89EBE, TEAL = 0x46E6DC, OK = 0x6EE696, KO = 0xF05A5A;
    private static final int[] TAB_FUSE = {10, 9, 51, 12}, TAB_SEP = {64, 9, 47, 12}, BTN = {116, 78, 53, 15};

    public FusionAstrolabeScreen(FusionAstrolabeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 186;
    }

    private boolean fuseTab() { return menu.tab() == FusionAstrolabeMenu.TAB_FUSE; }

    // ─── Contrôles ───

    /** État d'un contrôle : 1 ok, 0 ko, −1 en attente (il manque des objets). */
    private int check(int row) {
        ItemStack a = menu.item(SHAPE), b = menu.item(COLOURS);
        boolean both = !a.isEmpty() && !b.isEmpty();
        return switch (row) {
            case 0 -> !both ? -1 : FusionRules.sameSlot(a, b, true) != null ? 1 : 0;
            case 1 -> !both ? -1 : FusionRules.different(a, b) ? 1 : 0;
            case 2 -> !both ? -1 : FusionRules.neverFused(a, b) ? 1 : 0;
            default -> !menu.catalystRequired() || FusionRules.isCatalyst(menu.item(CATALYST)) ? 1 : menu.item(CATALYST).isEmpty() ? -1 : 0;
        };
    }

    private boolean creative() { return minecraft != null && minecraft.player != null && minecraft.player.isCreative(); }

    private int cost() { return creative() ? 0 : fuseTab() ? menu.costFuse() : menu.costSeparate(); }

    private boolean canAct() {
        if (!FusionRules.curios() || menu.busy() || menu.points() < cost()) return false;
        if (fuseTab()) {
            for (int i = 0; i < 4; i++) if (check(i) != 1 && !(i == 3 && creative())) return false;
            return menu.item(RESULT).isEmpty();
        }
        return FusedRelic.isFused(menu.item(FUSED)) && menu.item(OUT_A).isEmpty() && menu.item(OUT_B).isEmpty();
    }

    // ─── Dessin ───

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.blit(fuseTab() ? BG_FUSE : BG_SEP, x, y, 0, 0, imageWidth, imageHeight, 256, 256);
        RenderSystem.enableBlend();
        int[] center = fuseTab() ? new int[]{91, 60} : new int[]{91, 57};
        if (menu.busy()) {   // halo de l'astrolabe qui pulse
            float a = 0.45f + 0.45f * (float) Math.sin(System.currentTimeMillis() / 120.0);
            RenderSystem.setShaderColor(1f, 1f, 1f, a);
            g.blit(WIDGETS, x + center[0] - 36, y + center[1] - 36, 64, 48, 72, 72, 256, 128);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
        if (fuseTab()) {
            if (!menu.item(RESULT).isEmpty() || (canAct() && !menu.busy())) {   // halo du grand serti
                float a = 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 300.0);
                RenderSystem.setShaderColor(1f, 1f, 1f, a);
                g.blit(WIDGETS, x + 91 - 17, y + 60 - 17, 0, 48, 34, 34, 256, 128);
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            }
            if (menu.item(CATALYST).isEmpty()) g.blit(WIDGETS, x + 83, y + 24, 40, 48, 16, 16, 256, 128);   // fantôme du catalyseur
        }
        RenderSystem.disableBlend();
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        var f = font;
        boolean fuse = fuseTab();
        // Onglets et titre
        center(g, WSLang.t("gui.wavesurvivor.fusion.tab_fuse"), CINZEL, TAB_FUSE[0] + TAB_FUSE[2] / 2f, TAB_FUSE[1] + TAB_FUSE[3] / 2f, fuse ? GOLD : MUTED, 1f);
        center(g, WSLang.t("gui.wavesurvivor.fusion.tab_separate"), CINZEL, TAB_SEP[0] + TAB_SEP[2] / 2f, TAB_SEP[1] + TAB_SEP[3] / 2f, fuse ? MUTED : GOLD, 1f);
        center(g, fit(WSLang.t("gui.wavesurvivor.fusion.title"), CINZEL, 58, 0.8f * TXT), CINZEL, 143, 10.5f, GOLD, 0.8f);
        if (!FusionRules.curios()) {
            ConquestHudKit.drawMid(g, f, WSLang.t("gui.wavesurvivor.fusion.need_curios"), INTER_BOLD, 116, 40, KO, false, TXT);
        } else if (fuse) {
            // Libellés sous les sertis, dans la police des onglets
            center(g, WSLang.t("gui.wavesurvivor.fusion.shape"), CINZEL, 27, 57.5f, TEXT, 0.8f);
            center(g, WSLang.t("gui.wavesurvivor.fusion.colours"), CINZEL, 27, 91.5f, TEXT, 0.8f);
            center(g, WSLang.t("gui.wavesurvivor.fusion.result"), CINZEL, 91, 80.5f, GOLD, 0.8f);
            ItemStack a = menu.item(SHAPE), b = menu.item(COLOURS);
            // Aperçu du nom de la relique fusionnée
            String info = a.isEmpty() || b.isEmpty() ? "— + —" : FusedRelic.fusedName(a.getHoverName().getString(), b.getHoverName().getString());
            drawWrapped(g, info, 116, 27, 56, TEAL);
            reasons(g, mx, my);
            costLine(g, 70);
        } else {
            center(g, WSLang.t("gui.wavesurvivor.fusion.result"), CINZEL, 33, 77.5f, GOLD, 0.8f);
            reasons(g, mx, my);
            ConquestHudKit.drawMid(g, f, fit(WSLang.t("gui.wavesurvivor.fusion.gives_back_1"), INTER, 56, TXT), INTER, 116, 32, TEXT, false, TXT);
            ConquestHudKit.drawMid(g, f, fit(WSLang.t("gui.wavesurvivor.fusion.gives_back_2"), INTER, 56, TXT), INTER, 116, 42, TEXT, false, TXT);
            costLine(g, 64);
        }
        // Bouton (3 états)
        boolean on = canAct();
        boolean hover = on && in(mx, my, BTN);
        int u = fuse ? 0 : 56, v = !on ? 30 : hover ? 15 : 0;
        g.blit(WIDGETS, BTN[0], BTN[1], u, v, BTN[2], BTN[3], 256, 128);
        center(g, WSLang.t(fuse ? "gui.wavesurvivor.fusion.tab_fuse" : "gui.wavesurvivor.fusion.tab_separate"), CINZEL,
                BTN[0] + BTN[2] / 2f, BTN[1] + BTN[3] / 2f, on ? GOLD : MUTED, 1.15f);
        // Résultat agrandi ×1,5 dans le grand serti
        if (fuse && !menu.item(RESULT).isEmpty()) bigItem(g, menu.item(RESULT), 79, 48);
        if (!fuse && !menu.item(FUSED).isEmpty()) bigItem(g, menu.item(FUSED), 21, 45);
    }

    /** Texte sur deux lignes au plus (nom fusionné), dans la largeur donnée. */
    private void drawWrapped(GuiGraphics g, String s, float x, float y, float w, int rgb) {
        float sc = 0.95f * TXT;
        if (ConquestHudKit.width(font, s, INTER_BOLD) * sc <= w) { ConquestHudKit.drawMid(g, font, s, INTER_BOLD, x, y, rgb, false, sc); return; }
        String[] words = s.split(" ");
        StringBuilder l1 = new StringBuilder();
        int i = 0;
        for (; i < words.length; i++) {
            String t = l1.length() == 0 ? words[i] : l1 + " " + words[i];
            if (ConquestHudKit.width(font, t, INTER_BOLD) * sc > w && l1.length() > 0) break;
            l1 = new StringBuilder(t);
        }
        StringBuilder l2 = new StringBuilder();
        for (; i < words.length; i++) l2.append(l2.length() == 0 ? "" : " ").append(words[i]);
        ConquestHudKit.drawMid(g, font, fit(l1.toString(), INTER_BOLD, w, sc), INTER_BOLD, x, y - 1, rgb, false, sc);
        if (l2.length() > 0) ConquestHudKit.drawMid(g, font, fit(l2.toString(), INTER_BOLD, w, sc), INTER_BOLD, x, y + 8, rgb, false, sc);
    }

    /** Au survol du bouton quand l'action est refusée : la (les) raison(s) en rouge, à la place des anciens contrôles. */
    private void reasons(GuiGraphics g, int mx, int my) {
        if (!in(mx, my, BTN) || canAct()) return;
        java.util.List<String> why = new java.util.ArrayList<>();
        if (menu.busy()) why.add("busy");
        else if (fuseTab()) {
            if (menu.item(SHAPE).isEmpty() || menu.item(COLOURS).isEmpty()) why.add("need_two");
            else {
                if (check(0) == 0) why.add("same_slot_ko");
                if (check(1) == 0) why.add("different_ko");
                if (check(2) == 0) why.add("never_fused_ko");
            }
            if (check(3) != 1 && !creative()) why.add("catalyst_ko");
            if (!menu.item(RESULT).isEmpty()) why.add("take_result");
        } else {
            if (!FusedRelic.isFused(menu.item(FUSED))) why.add("need_fused");
            if (!menu.item(OUT_A).isEmpty() || !menu.item(OUT_B).isEmpty()) why.add("take_outputs");
        }
        if (menu.points() < cost()) why.add("need_pr");
        float y = fuseTab() ? 44 : 50;
        for (String k : why) {
            if (y > (fuseTab() ? 62 : 58)) break;
            ConquestHudKit.drawMid(g, font, fit("✖ " + WSLang.t("gui.wavesurvivor.fusion.why." + k), INTER, 58, 0.85f), INTER, 116, y, KO, false, 0.85f);
            y += 8;
        }
    }

    private void bigItem(GuiGraphics g, ItemStack st, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 100);
        g.pose().scale(1.5f, 1.5f, 1f);
        g.renderItem(st, 0, 0);
        g.pose().popPose();
    }

    private void costLine(GuiGraphics g, float y) {
        int c = cost();
        float lw = ConquestHudKit.drawMid(g, font, WSLang.t("gui.wavesurvivor.fusion.cost"), INTER, 116, y, MUTED, false, TXT);
        ConquestHudKit.drawMid(g, font, c + " PR", INTER_BOLD, Math.max(130, 116 + lw + 3), y, menu.points() < c ? KO : GOLD, false, 1.05f * TXT);
    }

    /** 2.2 : tous les textes de l'écran 10 % plus grands. */
    private static final float TXT = 1.1f;

    private void center(GuiGraphics g, String s, ResourceLocation fnt, float cx, float midY, int rgb, float scale) {
        scale *= TXT;
        float w = ConquestHudKit.width(font, s, fnt) * scale;
        ConquestHudKit.drawMid(g, font, s, fnt, cx - w / 2f, midY, rgb, false, scale);
    }

    private String fit(String s, ResourceLocation fnt, float max, float scale) {
        while (s.length() > 3 && ConquestHudKit.width(font, s, fnt) * scale > max) s = s.substring(0, s.length() - 2) + "…";
        return s;
    }

    /** Slot Curios principal d'une relique (pour la ligne « Necklace + Necklace »). */
    private static String slotOf(ItemStack st) {
        if (!FusionRules.curios()) return "?";
        var s = com.wavesurvivor.fusion.FusionCurios.slots(st, true);
        s.remove("curio");
        return s.isEmpty() ? "?" : FusedRelic.slotName(s.stream().sorted().findFirst().get());
    }

    private boolean in(double mx, double my, int[] r) {
        double x = mx - leftPos, y = my - topPos;
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    // ─── Zoom ×2 (réduit si la fenêtre est trop petite) : tout l'écran est dessiné agrandi, la souris est ramenée à l'échelle ───

    private float zoom = 1f;

    @Override
    protected void init() {
        // Taille à l'écran : interface vanilla en « Échelle de l'interface : 2 », agrandie de 25 % (réduite si la fenêtre est trop petite)
        double gui = minecraft != null ? minecraft.getWindow().getGuiScale() : 2;
        float fitZ = Math.min((width - 8) / (float) imageWidth, (height - 8) / (float) imageHeight);
        zoom = Math.max(0.5f, Math.min((float) (2.5 / gui), fitZ));   // ≈ échelle 2 vanilla + 25 %
        super.init();
        leftPos = (int) ((width / zoom - imageWidth) / 2);
        topPos = (int) ((height / zoom - imageHeight) / 2);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.pose().pushPose();
        g.pose().scale(zoom, zoom, 1f);
        int sx = (int) (mx / zoom), sy = (int) (my / zoom);
        super.render(g, sx, sy, pt);
        renderTooltip(g, sx, sy);
        g.pose().popPose();
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) { return super.mouseReleased(mx / zoom, my / zoom, button); }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return super.mouseDragged(mx / zoom, my / zoom, button, dx / zoom, dy / zoom);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) { return super.mouseScrolled(mx / zoom, my / zoom, delta); }

    @Override
    public void mouseMoved(double mx, double my) { super.mouseMoved(mx / zoom, my / zoom); }

    @Override
    public boolean isMouseOver(double mx, double my) { return super.isMouseOver(mx / zoom, my / zoom); }

    @Override
    public boolean mouseClicked(double rawX, double rawY, int button) {
        double mx = rawX / zoom, my = rawY / zoom;
        if (button == 0 && minecraft != null && minecraft.gameMode != null) {
            if (in(mx, my, TAB_FUSE) || in(mx, my, TAB_SEP)) {
                int t = in(mx, my, TAB_FUSE) ? FusionAstrolabeMenu.TAB_FUSE : FusionAstrolabeMenu.TAB_SEPARATE;
                menu.setTabLocal(t);
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, t);
                click();
                return true;
            }
            if (in(mx, my, BTN) && canAct()) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, fuseTab() ? 2 : 3);
                click();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void click() {
        if (minecraft != null) minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }
}
