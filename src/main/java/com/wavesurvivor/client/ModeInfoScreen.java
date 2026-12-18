package com.wavesurvivor.client;

import com.wavesurvivor.horde.info.ModeInfo;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ModeInfoPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 2.3 — FICHE « LE MODE » seule, hors de l'autel : depuis le Codex (page Fiches des modes), le lien de l'alerte d'invasion ou
 * {@code /ws modeinfo <horde>}. La fiche est calculée ici ; le record du joueur arrive du serveur ({@link ModeInfoPackets}).
 */
@OnlyIn(Dist.CLIENT)
public class ModeInfoScreen extends Screen {

    private final String horde;
    private final Screen parent;
    private ModeInfo info;
    private String record = "";
    /** 2.3 — Lettre de défi : village visé (null = fiche simple, sans bouton Confirmer). */
    private String challengeSite;

    public ModeInfoScreen(String horde, Screen parent) {
        super(Component.literal(WSLang.t("info.sec.mode")));
        this.horde = horde;
        this.parent = parent;
    }

    /** Ouvre la fiche et demande le record du joueur au serveur. */
    public static void open(String horde, Screen parent) {
        Minecraft.getInstance().setScreen(new ModeInfoScreen(horde, parent));
        NetworkHandler.CHANNEL.sendToServer(new ModeInfoPackets.Request(horde));
    }

    /** Réponse du serveur : record (et ouverture si demandée par une commande ou un lien). */
    public static void onShow(String horde, String record, boolean open) {
        Minecraft mc = Minecraft.getInstance();
        if (open) {
            ModeInfoScreen s = new ModeInfoScreen(horde, mc.screen);
            s.record = record;
            mc.setScreen(s);
        } else if (mc.screen instanceof ModeInfoScreen s && s.horde.equals(horde)) {
            s.record = record;
            s.rebuild();
        }
    }

    /** 2.3 — Lettre de défi : fiche de l'invasion tirée pour ce village, avec Confirmer / Annuler. */
    public static void openChallenge(String horde, String record, String site) {
        Minecraft mc = Minecraft.getInstance();
        ModeInfoScreen s = new ModeInfoScreen(horde, null);
        s.record = record;
        s.challengeSite = site;
        mc.setScreen(s);
    }

    private void rebuild() {
        info = ModeInfoPanel.build(horde, AltarConfirmScreen.DIFF, record, null);
    }

    @Override
    protected void init() {
        rebuild();
        addRenderableWidget(Button.builder(Component.literal("✕"), b -> onClose()).bounds(width - 30, 8, 20, 18).build());
        if (challengeSite != null) {
            String site = challengeSite;
            addRenderableWidget(Button.builder(Component.literal("§c§l" + WSLang.t("threat.letter.confirm")), b -> {
                NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.ChallengePackets.Confirm(site, horde));
                onClose();
            }).bounds(width / 2 - 124, height - 34, 120, 20).build());
            addRenderableWidget(Button.builder(Component.literal(WSLang.t("threat.letter.cancel")), b -> onClose())
                    .bounds(width / 2 + 4, height - 34, 120, 20).build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int x0 = 16, y0 = 8, x1 = width - 16, y1 = height - 8;
        int acc = ModeInfoPanel.accent(info != null ? info.mode : "waves");
        UiKit.frame(g, x0, y0, x1, y1, acc, 0xF0120E12, UiKit.GOLD);
        if (info != null) {
            int tw = UiKit.cz(g, font, info.title.toUpperCase(java.util.Locale.ROOT), x0 + 12, y0 + 9, 11f, acc, false);
            g.drawString(font, "§7" + info.subtitle, x0 + 20 + tw, y0 + 10, 0xFFFFFFFF, false);
        }
        ModeInfoPanel.draw(g, font, info, x0 + 12, y0 + 30, x1 - x0 - 24, y1 - y0 - 40 - (challengeSite != null ? 30 : 0));
        if (challengeSite != null) {
            String h = WSLang.t("threat.letter.hint");
            g.drawString(font, "§7" + h, (width - font.width(h)) / 2, height - 47, 0xFFFFFFFF, false);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
