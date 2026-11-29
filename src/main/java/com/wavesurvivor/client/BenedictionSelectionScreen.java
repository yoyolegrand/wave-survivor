package com.wavesurvivor.client;

import com.wavesurvivor.horde.benediction.RogueUpgrade;
import com.wavesurvivor.horde.benediction.RogueUpgradeRegistry;
import com.wavesurvivor.network.ChooseBenedictionPacket;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * Écran de sélection des bénédictions (3 cartes stylées).
 * Ouvert quand le serveur envoie OpenBenedictionScreenPacket (fin de vague ou /ws benediction menu).
 */
@OnlyIn(Dist.CLIENT)
public class BenedictionSelectionScreen extends Screen {

    /** 2.2 — Carte choisie (sinon, fermé par Échap / Fermer : lien dans le chat pour rouvrir le choix). */
    private boolean chosen;

    /** Échap ou « Fermer » (pas un changement d'écran : relance, liste de ses bénédictions). */
    @Override
    public void onClose() {
        super.onClose();
        if (chosen || EXTRA_MODE || minecraft == null || minecraft.player == null) return;
        net.minecraft.network.chat.MutableComponent link = Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.reopen_link"))
                .withStyle(s -> s.withColor(ChatFormatting.GOLD).withUnderlined(true)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/ws benediction reopen"))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                                Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.reopen_hover")))));
        minecraft.player.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.reopen_msg") + " ").append(link), false);
    }

    /** Largeur d'une carte : 170 au plus, réduite pour que 4 choix (Héritage Seigneur 3) tiennent à l'écran. */
    private int CARD_WIDTH = 170;
    private int CARD_HEIGHT = 240; // s'adapte au contenu de la carte la plus remplie (voir init)
    private static final int CARD_SPACING = 20;

    private final List<RogueUpgrade> choices;
    private final int currentWave;
    /** Relances et bannissements restants (1.8). */
    private final int rerolls, bans;
    /** Bénédictions déjà obtenues : sert au bouton « Mes bonus ». */
    private final java.util.Map<String, Integer> owned;
    /** Famille choisie pour la prochaine relance : -1 = au hasard (gardée d'un menu à l'autre). */
    private static int familyIdx = -1;
    /** 2.0 — Destin de la Faille : mode « prendre une carte en plus » activé. */
    private static boolean EXTRA_MODE = false;
    /** Cartes gardées lors de la relance (1.8). Vidé à chaque nouvelle vague / choix. */
    private static final java.util.Set<String> LOCKED = new java.util.HashSet<>();
    private static int lockWave = -1;
    /** Total actuel par stat (attribut + opération), pour l'aperçu « avant → après ». */
    private final java.util.Map<String, Double> totals = new java.util.HashMap<>();
    private static final String[] FAMILIES = {"attack", "defense", "mobility", "utility", "team", "pact", "stats"};
    /** 2.2 — Cartes qui se retournent une à une à l'ouverture (gardées : déjà visibles), boutons de chaque carte. */
    private final long openedAt = net.minecraft.Util.getMillis();
    private boolean[] instant, flipSound;
    private final List<List<Button>> cardButtons = new ArrayList<>();
    private static final int FLIP_DELAY = 120, FLIP_STEP = 170, FLIP_MS = 420;

    public BenedictionSelectionScreen(List<String> ids, int currentWave, int rerolls, int bans, java.util.Map<String, Integer> owned) {
        super(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.choisissez_un_don")));
        this.choices = new ArrayList<>();
        for (String id : ids) {
            RogueUpgrade upg = RogueUpgradeRegistry.get(id);
            if (upg != null) this.choices.add(upg);
        }
        this.currentWave = currentWave;
        this.rerolls = rerolls;
        this.bans = bans;
        this.owned = owned;
        if (currentWave != lockWave) { LOCKED.clear(); lockWave = currentWave; }
        java.util.Set<String> present = new java.util.HashSet<>();
        for (RogueUpgrade u : choices) present.add(u.id());
        LOCKED.retainAll(present);
        instant = new boolean[choices.size()];
        flipSound = new boolean[choices.size()];
        for (int i = 0; i < choices.size(); i++) instant[i] = LOCKED.contains(choices.get(i).id());
        for (java.util.Map.Entry<String, Integer> e : owned.entrySet()) {
            RogueUpgrade u = RogueUpgradeRegistry.get(e.getKey());
            if (u == null) continue;
            for (RogueUpgrade.AttributeMod m : u.modifiers()) totals.merge(modKey(m), m.amount() * e.getValue(), Double::sum);
        }
    }

    private static String modKey(RogueUpgrade.AttributeMod m) { return m.attribute().getDescriptionId() + "|" + m.operation().name(); }

    /** Valeur d'un bonus sans le nom de la stat : « 6 » ou « 15% ». */
    private static String fmtVal(AttributeModifier.Operation op, double v) {
        v *= BenedictionClient.mult;
        if (op == AttributeModifier.Operation.ADDITION) return v == (long) v ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.2f", v);
        return Math.round(v * 100) + "%";
    }

    @Override
    protected void init() {
        super.init();
        int n = choices.size();
        if (n == 0) return;
        CARD_WIDTH = Math.max(110, Math.min(170, (width - 20 - (n - 1) * CARD_SPACING) / n));
        // Hauteur des cartes : assez pour la carte la plus remplie (texte au-dessus du bouton Choisir),
        // sans dépasser l'écran (titre au-dessus, boutons Bannir / Garder en dessous)
        int need = 240;
        for (RogueUpgrade u : choices) need = Math.max(need, bodyStart(u) + measureBody(u) + previewHeight(u) + 38);
        CARD_HEIGHT = Math.max(200, Math.min(need, height - 84));
        int totalWidth = n * CARD_WIDTH + (n - 1) * CARD_SPACING;
        int startX = (width - totalWidth) / 2;
        int cardY = (height - CARD_HEIGHT) / 2;
        cardButtons.clear();

        for (int i = 0; i < n; i++) {
            RogueUpgrade upg = choices.get(i);
            List<Button> mine = new ArrayList<>();
            cardButtons.add(mine);
            int x = startX + i * (CARD_WIDTH + CARD_SPACING);
            boolean extraPick = EXTRA_MODE && BenedictionClient.extra > 0 && n >= 2;
            Button b = Button.builder(
                    extraPick ? Component.literal("§d🃏 " + com.wavesurvivor.i18n.WSLang.t("relic.destin_faille.take"))
                            : Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.choisir")).withStyle(upg.color(), ChatFormatting.BOLD),
                    btn -> {
                        if (extraPick) {   // 2.0 — Destin de la Faille : carte prise en plus, le serveur renvoie le menu sans elle
                            EXTRA_MODE = false;
                            NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.BenedictionActionPacket(
                                    com.wavesurvivor.network.BenedictionActionPacket.EXTRA, upg.id()));
                            return;
                        }
                        NetworkHandler.CHANNEL.sendToServer(new ChooseBenedictionPacket(upg.id()));
                        LOCKED.clear();
                        chosen = true;
                        this.onClose();
                    })
                    .bounds(x + 15, cardY + CARD_HEIGHT - 30, CARD_WIDTH - 30, 20)
                    .build();
            addRenderableWidget(b);
            mine.add(b);

            // Bannir la catégorie de cette carte pour toute la partie (1.8)
            Button ban = Button.builder(
                    Component.literal("§c✖ " + com.wavesurvivor.i18n.WSLang.t("bless.ban", bans)),
                    btn -> NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.BenedictionActionPacket(
                            com.wavesurvivor.network.BenedictionActionPacket.BAN, upg.category())))
                    .bounds(x + 15, cardY + CARD_HEIGHT + 4, CARD_WIDTH - 30, 14)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("bless.ban_tip")))
                    .build();
            ban.active = bans > 0;
            addRenderableWidget(ban);
            mine.add(ban);

            // Garder cette carte quand on relance les autres (1.8)
            boolean locked = LOCKED.contains(upg.id());
            Button lock = Button.builder(Component.literal(locked ? "§e✔ " + com.wavesurvivor.i18n.WSLang.t("bless.locked") : "§7" + com.wavesurvivor.i18n.WSLang.t("bless.lock")),
                    btn -> {
                        if (!LOCKED.remove(upg.id())) LOCKED.add(upg.id());
                        this.rebuildWidgets();
                    })
                    .bounds(x + 15, cardY + CARD_HEIGHT + 20, CARD_WIDTH - 30, 14)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("bless.lock_tip")))
                    .build();
            lock.active = rerolls > 0 && n > 1 && (locked || LOCKED.size() < n - 1);
            addRenderableWidget(lock);
            mine.add(lock);
        }

        // 2.0 — Destin de la Faille : bouton « 2 cartes » (en haut à droite) ; les boutons Choisir deviennent « Prendre en plus »
        if (BenedictionClient.extra > 0 && n >= 2) {
            addRenderableWidget(Button.builder(Component.literal((EXTRA_MODE ? "§d✔ " : "§d🃏 ") + com.wavesurvivor.i18n.WSLang.t("relic.destin_faille.btn", BenedictionClient.extra)),
                            btn -> { EXTRA_MODE = !EXTRA_MODE; this.rebuildWidgets(); })
                    .bounds(width - 168, 8, 160, 20)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("relic.destin_faille.btn_tip")))
                    .build());
        } else EXTRA_MODE = false;

        // Rangée du bas : famille de la relance, relance, fermer
        int by = height - 30;
        String famLabel = familyIdx < 0 ? com.wavesurvivor.i18n.WSLang.t("blessed.family.any") : com.wavesurvivor.i18n.WSLang.t("blessed.family." + FAMILIES[familyIdx]);
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.family_btn", famLabel)), btn -> {
                    familyIdx = familyIdx + 1 >= FAMILIES.length ? -1 : familyIdx + 1;
                    this.rebuildWidgets();
                })
                .bounds(width / 2 - 232, by, 150, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("bless.family_tip")))
                .build());
        Button reroll = Button.builder(Component.literal("§b↻ " + com.wavesurvivor.i18n.WSLang.t("bless.reroll", rerolls)),
                        btn -> NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.BenedictionActionPacket(
                                com.wavesurvivor.network.BenedictionActionPacket.REROLL, (familyIdx < 0 ? "" : FAMILIES[familyIdx]) + "|" + String.join(",", LOCKED))))
                .bounds(width / 2 - 78, by, 110, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("bless.reroll_tip")))
                .build();
        reroll.active = rerolls > 0;
        addRenderableWidget(reroll);
        Button close = Button.builder(
                Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.fermer")).withStyle(ChatFormatting.GRAY),
                btn -> this.onClose())
                .bounds(width / 2 + 40, by, 70, 20)
                .build();
        addRenderableWidget(close);
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.mine_btn")),
                        btn -> minecraft.setScreen(new BlessingSummaryScreen(owned, this)))
                .bounds(width / 2 + 116, by, 110, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Fond assombri
        this.renderBackground(graphics);
        graphics.fill(0, 0, width, height, 0x99000000);

        // Titre et sous-titre
        String title = com.wavesurvivor.i18n.WSLang.t("ui.niveau_superieur");
        int titleY = 40;
        graphics.drawCenteredString(font, Component.literal(title), width / 2, titleY, 0xFFFFFFFF);

        String subtitle = com.wavesurvivor.i18n.WSLang.t("ui.choisissez_un_don_pour_la_vague") + currentWave
                + (BenedictionClient.mult != 1.0 ? "  §6(" + com.wavesurvivor.i18n.WSLang.t("benediction.diff_mult", String.format(java.util.Locale.ROOT, "%.2f", BenedictionClient.mult)) + ")" : "");
        graphics.drawCenteredString(font, Component.literal(subtitle).withStyle(ChatFormatting.GRAY),
                width / 2, titleY + 14, 0xFFAAAAAA);

        // Cards
        int n = choices.size();
        if (n > 0) {
            int totalWidth = n * CARD_WIDTH + (n - 1) * CARD_SPACING;
            int startX = (width - totalWidth) / 2;
            int cardY = (height - CARD_HEIGHT) / 2;
            for (int i = 0; i < n; i++) {
                RogueUpgrade upg = choices.get(i);
                int x = startX + i * (CARD_WIDTH + CARD_SPACING);
                drawFlipped(graphics, upg, i, x, cardY);
            }
        }
        // Les boutons d'une carte n'apparaissent qu'une fois la carte retournée
        for (int i = 0; i < cardButtons.size(); i++) {
            boolean shown = flip(i) >= 1f;
            for (Button b : cardButtons.get(i)) b.visible = shown;
        }

        // Widgets (boutons) par-dessus
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** Avancée du retournement de la carte {@code i} (0 = dos visible, 1 = retournée). */
    private float flip(int i) {
        if (instant == null || i >= instant.length || instant[i]) return 1f;
        long e = net.minecraft.Util.getMillis() - openedAt - (FLIP_DELAY + (long) i * FLIP_STEP);
        return Math.max(0f, Math.min(1f, e / (float) FLIP_MS));
    }

    /** Carte qui pivote sur son axe vertical (dos puis face), se soulève un peu pendant le geste, puis brille selon sa rareté. */
    private void drawFlipped(GuiGraphics g, RogueUpgrade upg, int i, int x, int y) {
        float p = flip(i);
        if (p >= 0.5f && flipSound != null && i < flipSound.length && !flipSound[i]) {
            flipSound[i] = true;
            if (!instant[i]) {
                var sm = net.minecraft.client.Minecraft.getInstance().getSoundManager();
                sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 1.1f + i * 0.05f, 0.9f));
                if (upg.rarity() >= 3) sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.4f, 0.6f));
                else if (upg.rarity() >= 2) sm.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1f));
            }
        }
        float sx = (float) Math.abs(Math.cos(p * Math.PI));
        float cx = x + CARD_WIDTH / 2f;
        g.pose().pushPose();
        g.pose().translate(cx, 0, 0);
        g.pose().scale(Math.max(0.02f, sx), 1f, 1f);
        g.pose().translate(-cx, 0, 0);
        if (p < 0.5f) drawBack(g, x, y); else drawCard(g, upg, x, y);
        g.pose().popPose();
        if (p >= 1f) drawGlow(g, upg, i, x, y);
    }

    /** Dos de carte : fond sombre, liseré bronze, motif de points et grande étoile. */
    private void drawBack(GuiGraphics g, int x, int y) {
        int bronze = 0xFF8A7440;
        g.fill(x, y, x + CARD_WIDTH, y + CARD_HEIGHT, 0xF0121220);
        for (int yy = y + 10; yy < y + CARD_HEIGHT - 8; yy += 14)
            for (int xx = x + 10 + ((yy - y) / 14 % 2) * 7; xx < x + CARD_WIDTH - 8; xx += 14) g.fill(xx, yy, xx + 2, yy + 2, 0x338A7440);
        g.fill(x, y, x + CARD_WIDTH, y + 2, bronze);
        g.fill(x, y + CARD_HEIGHT - 2, x + CARD_WIDTH, y + CARD_HEIGHT, bronze);
        g.fill(x, y, x + 2, y + CARD_HEIGHT, bronze);
        g.fill(x + CARD_WIDTH - 2, y, x + CARD_WIDTH, y + CARD_HEIGHT, bronze);
        g.fill(x + 5, y + 5, x + CARD_WIDTH - 5, y + 6, 0x668A7440);
        g.fill(x + 5, y + CARD_HEIGHT - 6, x + CARD_WIDTH - 5, y + CARD_HEIGHT - 5, 0x668A7440);
        g.pose().pushPose();
        g.pose().translate(x + CARD_WIDTH / 2f, y + CARD_HEIGHT / 2f - 12, 0);
        g.pose().scale(3f, 3f, 1f);
        g.drawCenteredString(font, "✦", 0, 0, 0xFFC9A55A);
        g.pose().popPose();
    }

    /** Éclat de la rareté : contour qui s'élargit en s'effaçant (rare et plus), pulsation (épique), reflet qui balaie la carte (légendaire). */
    private void drawGlow(GuiGraphics g, RogueUpgrade upg, int i, int x, int y) {
        int r = upg.rarity();
        if (r <= 0) return;
        int rgb = upg.color().getColor() != null ? upg.color().getColor() : 0xFFFFFF;
        long now = net.minecraft.Util.getMillis();
        long since = instant[i] ? 99999 : now - openedAt - (FLIP_DELAY + (long) i * FLIP_STEP + FLIP_MS);
        if (since < 700) {   // éclat qui part du bord et rentre vers le centre en s'effaçant (sans jamais déborder de la carte)
            float k = since / 700f;
            int in = 2 + (int) (k * 12), a = (int) ((1 - k) * 0xB0);
            outline(g, x + in, y + in, x + CARD_WIDTH - in, y + CARD_HEIGHT - in, 2, (a << 24) | rgb);
        }
        if (r >= 2) {   // pulsation juste à l'intérieur du liseré
            int a = (int) (0x30 + 0x30 * Math.sin(now / 280.0));
            outline(g, x + 3, y + 3, x + CARD_WIDTH - 3, y + CARD_HEIGHT - 3, 1, (a << 24) | rgb);
        }
        if (r >= 3) {   // reflet doré qui traverse la carte toutes les 2,5 s
            float f = (now % 2500) / 2500f;
            int x0 = x + 2, x1 = x + CARD_WIDTH - 2, y0 = y + 2, y1 = y + CARD_HEIGHT - 2;
            int bx = x0 - 14 + (int) (f * (x1 - x0 + 28));
            int a0 = Math.max(x0, bx), a1 = Math.min(x1, bx + 14), b0 = Math.max(x0, bx + 4), b1 = Math.min(x1, bx + 10);
            if (a1 > a0) g.fill(a0, y0, a1, y1, 0x14FFFFFF);
            if (b1 > b0) g.fill(b0, y0, b1, y1, 0x1CFFFFFF);
        }
    }

    private static void outline(GuiGraphics g, int x0, int y0, int x1, int y1, int t, int argb) {
        g.fill(x0, y0, x1, y0 + t, argb);
        g.fill(x0, y1 - t, x1, y1, argb);
        g.fill(x0, y0 + t, x0 + t, y1 - t, argb);
        g.fill(x1 - t, y0 + t, x1, y1 - t, argb);
    }

    private void drawCard(GuiGraphics g, RogueUpgrade upg, int x, int y) {
        int rarityColor = upg.color().getColor() != null
                ? (0xFF000000 | upg.color().getColor())
                : 0xFFFFFFFF;
        int softRarity = (rarityColor & 0x00FFFFFF) | 0x33000000; // 20% alpha pour glow

        // Fond carte (noir presque opaque)
        g.fill(x, y, x + CARD_WIDTH, y + CARD_HEIGHT, 0xEE1A1A2E);
        // Glow interne subtil
        g.fill(x + 2, y + 2, x + CARD_WIDTH - 2, y + CARD_HEIGHT - 2, softRarity);
        // Bordures (couleur rareté)
        int th = 2;
        g.fill(x, y, x + CARD_WIDTH, y + th, rarityColor);                                // top
        g.fill(x, y + CARD_HEIGHT - th, x + CARD_WIDTH, y + CARD_HEIGHT, rarityColor);    // bottom
        g.fill(x, y, x + th, y + CARD_HEIGHT, rarityColor);                                // left
        g.fill(x + CARD_WIDTH - th, y, x + CARD_WIDTH, y + CARD_HEIGHT, rarityColor);     // right

        boolean curse = com.wavesurvivor.horde.benediction.BlessingDraw.CURSE.equals(upg.family());
        if (curse) g.drawCenteredString(font, Component.literal("§c§l" + com.wavesurvivor.i18n.WSLang.t("bless.curse_tag")), x + CARD_WIDTH / 2, y + 6, 0xFFFF5555);

        // Icône emoji (grosse) - centre haut
        String icon = upg.icon() != null ? upg.icon() : "★";
        int iconY = y + 20;
        // On la scale un peu manuellement via drawString centré
        g.drawCenteredString(font, Component.literal(icon), x + CARD_WIDTH / 2, iconY, rarityColor);

        // Nom (potentiellement wrappé)
        int nameY = y + 45;
        List<FormattedCharSequence> nameLines = font.split(
                Component.literal(upg.name()).withStyle(upg.color(), ChatFormatting.BOLD),
                CARD_WIDTH - 20);
        for (FormattedCharSequence line : nameLines) {
            g.drawCenteredString(font, line, x + CARD_WIDTH / 2, nameY, rarityColor);
            nameY += font.lineHeight + 1;
        }

        // Séparateur (line horizontale)
        int sepY = nameY + 8;
        g.fill(x + 20, sepY, x + CARD_WIDTH - 20, sepY + 1, 0x66FFFFFF);

        // Description (wrappée)
        int descY = sepY + 10;
        // Filet de sécurité : si le contenu dépasse malgré tout (petit écran), on réduit légèrement le texte
        // pour qu'il reste au-dessus du bouton Choisir (et on saute les lignes facultatives).
        int availH = (y + CARD_HEIGHT - 34) - descY;
        // Les lignes « total actuel → total après » ne sont gardées que si TOUT tient ; sinon on les retire, puis on réduit le texte
        boolean showPreview = measureBody(upg) + previewHeight(upg) <= availH;
        int bodyH = measureBody(upg) + (showPreview ? previewHeight(upg) : 0);
        boolean squeeze = bodyH > availH;
        float s = squeeze ? Math.max(0.4f, availH / (float) bodyH) : 1f;
        if (squeeze) {
            g.pose().pushPose();
            g.pose().translate(x + CARD_WIDTH / 2f, descY, 0);
            g.pose().scale(s, s, 1f);
            g.pose().translate(-(x + CARD_WIDTH / 2f), -descY, 0);
        }
        List<FormattedCharSequence> descLines = font.split(
                Component.literal(upg.description()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                CARD_WIDTH - 20);
        for (FormattedCharSequence line : descLines) {
            g.drawCenteredString(font, line, x + CARD_WIDTH / 2, descY, 0xFFCCCCCC);
            descY += font.lineHeight + 1;
        }

        // Gain réel des stats (une ligne par modifier)
        descY += 6;
        for (RogueUpgrade.AttributeMod mod : upg.modifiers()) {
            String statLine = formatModifier(mod);
            for (FormattedCharSequence line : font.split(Component.literal(statLine).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), CARD_WIDTH - 12)) {
                g.drawCenteredString(font, line, x + CARD_WIDTH / 2, descY, 0xFF55FF55);
                descY += font.lineHeight + 1;
            }
            // Aperçu : total actuel → total après ce choix (si la carte a la place)
            if (showPreview) {
                double cur = totals.getOrDefault(modKey(mod), 0.0);
                g.drawCenteredString(font, Component.literal("§8" + fmtVal(mod.operation(), cur) + " → §7" + fmtVal(mod.operation(), cur + mod.amount())),
                        x + CARD_WIDTH / 2, descY, 0xFF888888);
                descY += font.lineHeight + 1;
            }
        }
        // Heal on apply (si applicable)
        if (upg.healOnApply() > 0) {
            String healLine = "+" + Math.round(upg.healOnApply() * BenedictionClient.mult) + com.wavesurvivor.i18n.WSLang.t("ui.pv_immediats");
            g.drawCenteredString(font, Component.literal(healLine).withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    x + CARD_WIDTH / 2, descY, 0xFFFF5555);
            descY += font.lineHeight + 1;
        }
        // Effets spéciaux (Exécution, Aimant, Bastion…) : une ou plusieurs lignes par effet
        for (RogueUpgrade.Effect fx : upg.effects()) {
            for (FormattedCharSequence line : font.split(Component.literal(com.wavesurvivor.horde.benediction.BlessingEffects.describe(fx))
                    .withStyle(ChatFormatting.AQUA), CARD_WIDTH - 16)) {
                g.drawCenteredString(font, line, x + CARD_WIDTH / 2, descY, 0xFF55FFFF);
                descY += font.lineHeight + 1;
            }
        }
        if (upg.maxLevel() > 0) {
            g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.max_level", upg.maxLevel())).withStyle(ChatFormatting.DARK_GRAY),
                    x + CARD_WIDTH / 2, descY + 2, 0xFF777777);
            descY += font.lineHeight + 2;
        }
        if (squeeze) g.pose().popPose();
        // Synergie de famille : où on en est avec cette carte en plus
        if (!squeeze && !curse && com.wavesurvivor.horde.benediction.BlessingSynergy.enabled()
                && com.wavesurvivor.horde.benediction.BlessingSynergy.thresholds().length > 0 && descY + font.lineHeight < y + CARD_HEIGHT - 34) {
            int cnt = com.wavesurvivor.horde.benediction.BlessingSynergy.countFor(upg.family(), owned) + 1;
            int next = com.wavesurvivor.horde.benediction.BlessingSynergy.nextAt(cnt - 1);
            String fam = com.wavesurvivor.i18n.WSLang.t("blessed.family." + upg.family());
            String line;
            if (next == 0) line = "§8" + com.wavesurvivor.i18n.WSLang.t("bless.syn_card_max", fam);
            else if (cnt >= next) {
                int tier = 0;
                for (int t : com.wavesurvivor.horde.benediction.BlessingSynergy.thresholds()) if (cnt >= t) tier++;
                line = "§d" + com.wavesurvivor.i18n.WSLang.t("bless.syn_card_up", fam, tier);
            } else line = "§5" + com.wavesurvivor.i18n.WSLang.t("bless.syn_card", fam, cnt, next);
            g.drawCenteredString(font, Component.literal(line), x + CARD_WIDTH / 2, descY + 4, 0xFFAA55FF);
        }
    }

    /** Hauteur depuis le haut de la carte jusqu'au début de la description (icône, nom, séparateur). */
    private int bodyStart(RogueUpgrade upg) {
        int nameLines = font.split(Component.literal(upg.name()).withStyle(upg.color(), ChatFormatting.BOLD), CARD_WIDTH - 20).size();
        return 45 + nameLines * (font.lineHeight + 1) + 8 + 10;
    }

    /** Hauteur des lignes d'aperçu (« total actuel → total après ce choix »), une par stat. */
    private int previewHeight(RogueUpgrade upg) {
        return upg.modifiers().size() * (font.lineHeight + 1); // toujours comptées : drawCard les dessine même sans bénédiction (0 → +4), sinon le contenu déborde sur le bouton
    }

    /** Hauteur du contenu obligatoire (description, stats, soin, effets, niveau max), comme dans drawCard. */
    private int measureBody(RogueUpgrade upg) {
        int lh = font.lineHeight + 1;
        int h = font.split(Component.literal(upg.description()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), CARD_WIDTH - 20).size() * lh;
        h += 6;
        for (RogueUpgrade.AttributeMod mod : upg.modifiers())
            h += font.split(Component.literal(formatModifier(mod)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), CARD_WIDTH - 12).size() * lh;
        if (upg.healOnApply() > 0) h += lh;
        for (RogueUpgrade.Effect fx : upg.effects()) {
            h += font.split(Component.literal(com.wavesurvivor.horde.benediction.BlessingEffects.describe(fx)).withStyle(ChatFormatting.AQUA), CARD_WIDTH - 16).size() * lh;
        }
        if (upg.maxLevel() > 0) h += font.lineHeight + 2;
        return h;
    }

    /** Formate un modifier en chaîne lisible pour l'affichage : "+2 Armure" ou "+15% Vitesse". */
    static String formatModifier(RogueUpgrade.AttributeMod mod) {
        String attrName = friendlyAttrName(mod.attribute().getDescriptionId());
        double amount = mod.amount() * BenedictionClient.mult; // valeur réelle (difficulté)
        String sign = amount >= 0 ? "+" : "";
        if (mod.operation() == AttributeModifier.Operation.ADDITION) {
            // ADDITION : montant brut
            String num;
            if (amount == (long) amount) num = String.valueOf((long) amount);
            else num = String.format("%.2f", amount);
            return sign + num + " " + attrName;
        } else {
            // MULTIPLY_BASE ou MULTIPLY_TOTAL : pourcentage
            int pct = (int) Math.round(amount * 100);
            return sign + pct + "% " + attrName;
        }
    }

    /** Convertit un descriptionId d'attribut vanilla en nom français court. */
    private static String friendlyAttrName(String descId) {
        // descId est du style "attribute.name.generic.max_health"
        String key = descId != null ? descId.toLowerCase() : "";
        // Attributs d'autres mods (Apothic, Iron's…) : le nom que le jeu leur donne
        if (descId != null && !key.startsWith("attribute.name.generic.")) {
            String t = Component.translatable(descId).getString();
            if (!t.equals(descId)) return t;
        }
        if (key.contains("max_health")) return com.wavesurvivor.i18n.WSLang.t("ui.pv_max");
        if (key.contains("armor_toughness")) return com.wavesurvivor.i18n.WSLang.t("ui.robustesse");
        if (key.contains("armor")) return com.wavesurvivor.i18n.WSLang.t("ui.armure");
        if (key.contains("attack_damage")) return com.wavesurvivor.i18n.WSLang.t("ui.degats_3efd");
        if (key.contains("attack_speed")) return com.wavesurvivor.i18n.WSLang.t("ui.vitesse_d_attaque");
        if (key.contains("movement_speed")) return com.wavesurvivor.i18n.WSLang.t("ui.vitesse");
        if (key.contains("knockback_resistance")) return com.wavesurvivor.i18n.WSLang.t("ui.resistance_recul");
        if (key.contains("luck")) return com.wavesurvivor.i18n.WSLang.t("ui.chance");
        return descId != null ? descId : "?";
    }

    /**
     * Solo (serveur intégré, un seul joueur, pas ouvert au réseau local) : le jeu se met en pause pendant le choix.
     * Multijoueur : pas de pause (le joueur est alors protégé côté serveur pendant son choix).
     */
    @Override
    public boolean isPauseScreen() {
        var s = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        return s != null && !s.isPublished() && s.getPlayerCount() <= 1;
    }
}
