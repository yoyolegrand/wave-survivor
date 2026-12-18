package com.wavesurvivor.client;

import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.OpenAltarConfirmScreenPacket;
import com.wavesurvivor.network.TriggerAltarPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Écran de lancement d'une horde depuis l'autel lié.
 * Si la horde a plusieurs VARIANTES (Vanilla / Moddée...) : sélecteur ◀ ▶, infos de la variante,
 * mods requis (✓ installé / ✗ absent) et "Lancer" grisé s'il manque un mod.
 */
@OnlyIn(Dist.CLIENT)
public class AltarConfirmScreen extends Screen {

    private final OpenAltarConfirmScreenPacket data;
    private int index = 0;
    private Button launchBtn;
    /** Mutateurs cochés (gardés d'un lancement à l'autre pendant la session). */
    static final java.util.Set<com.wavesurvivor.horde.mutator.Mutator> SELECTED =
            java.util.EnumSet.noneOf(com.wavesurvivor.horde.mutator.Mutator.class);
    /** Niveau de difficulté choisi (gardé d'un lancement à l'autre pendant la session). */
    static com.wavesurvivor.horde.difficulty.Difficulty DIFF = com.wavesurvivor.horde.difficulty.Difficulty.NORMAL;
    /** Mode Kingdom : rôle choisi (« » = aucun), gardé d'un lancement à l'autre pendant la session. */
    static String ROLE = "";
    /** Mode Boss Rush choisi (« », « rush », « gauntlet »), gardé d'un lancement à l'autre pendant la session. */
    static String MODE = "";
    /** Mode sans fin (1.7) choisi, gardé d'un lancement à l'autre pendant la session (exclusif avec le Boss Rush). */
    static boolean ENDLESS = false;
    /** 2.3 — Onglet affiché : 0 = Lancer, 1 = Le mode (gardé pendant la session). */
    static int TAB = 0;
    /** 2.3 — Fiche « Le mode » en cache (recalculée si la horde ou la difficulté change). */
    private com.wavesurvivor.horde.info.ModeInfo info;
    private String infoKey = "";

    private com.wavesurvivor.horde.info.ModeInfo info() {
        OpenAltarConfirmScreenPacket.Variant v = current();
        String key = v.hordeName() + "|" + DIFF.id + "|" + v.record();
        if (!key.equals(infoKey)) {
            infoKey = key;
            java.util.List<String[]> mods = new java.util.ArrayList<>();
            for (OpenAltarConfirmScreenPacket.Mod m : v.mods()) mods.add(new String[]{m.id(), m.installed() ? "1" : "0"});
            info = ModeInfoPanel.build(v.hordeName(), DIFF, v.record(), mods);
        }
        return info;
    }

    /** Infobulle du bouton de difficulté : nom du niveau + description. */
    private static String diffTooltip(com.wavesurvivor.horde.difficulty.Difficulty d) {
        return d.color + "§l" + com.wavesurvivor.i18n.WSLang.t("difficulty." + d.id) + "\n§7"
                + com.wavesurvivor.i18n.WSLang.t("difficulty." + d.id + ".desc") + "\n§8" + com.wavesurvivor.i18n.WSLang.t("difficulty.click");
    }

    /** Infobulle du bouton « Défi du jour » : difficulté imposée, mutateurs et récompense. */
    private static String dailyTooltip(com.wavesurvivor.horde.daily.DailyChallenge.Plan plan) {
        StringBuilder names = new StringBuilder();
        for (com.wavesurvivor.horde.mutator.Mutator m : plan.mutators()) {
            names.append(names.length() > 0 ? "§7, " : "").append("§f").append(m.icon).append(" ")
                    .append(com.wavesurvivor.i18n.WSLang.t("mutator." + m.id));
        }
        var d = plan.difficulty();
        return "§6§l" + com.wavesurvivor.i18n.WSLang.t("daily.title") + " §7(" + plan.date() + ")\n§7"
                + com.wavesurvivor.i18n.WSLang.t("daily.tip.diff", d.color + com.wavesurvivor.i18n.WSLang.t("difficulty." + d.id)) + "\n§7"
                + com.wavesurvivor.i18n.WSLang.t("daily.tip.muta", names.toString()) + "\n§7"
                + com.wavesurvivor.i18n.WSLang.t("daily.tip.reward", com.wavesurvivor.horde.daily.DailyChallenge.reward(1, d, false),
                        com.wavesurvivor.horde.daily.DailyChallenge.reward(1, d, true)) + "\n§8"
                + com.wavesurvivor.i18n.WSLang.t("daily.tip.click");
    }

    public AltarConfirmScreen(OpenAltarConfirmScreenPacket data) {
        super(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.autel_runique")));
        this.data = data;
    }

    private OpenAltarConfirmScreenPacket.Variant current() {
        return data.variants.get(Math.max(0, Math.min(index, data.variants.size() - 1)));
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        int centerX = width / 2;

        // 2.3 — Onglets : Lancer / Le mode
        Button tabLaunch = Button.builder(Component.literal((TAB == 0 ? "§e" : "§7") + "⚔ " + com.wavesurvivor.i18n.WSLang.t("info.tab.launch")),
                b -> { TAB = 0; init(); }).bounds(centerX - 102, 8, 100, 18).build();
        Button tabMode = Button.builder(Component.literal((TAB == 1 ? "§e" : "§7") + "📖 " + com.wavesurvivor.i18n.WSLang.t("info.tab.mode")),
                b -> { TAB = 1; init(); }).bounds(centerX + 2, 8, 100, 18).build();
        tabLaunch.active = TAB != 0;
        tabMode.active = TAB != 1;
        addRenderableWidget(tabLaunch);
        addRenderableWidget(tabMode);

        // Sélecteur de variante (si plusieurs)
        if (data.variants.size() > 1 && TAB == 0) {
            addRenderableWidget(Button.builder(Component.literal("◀"), b -> { cycle(-1); })
                    .bounds(centerX - 150, 110, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), b -> { cycle(1); })
                    .bounds(centerX + 130, 110, 20, 20).build());
        }

        launchBtn = Button.builder(
                        Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.lancer_la_horde")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                        btn -> {
                            NetworkHandler.CHANNEL.sendToServer(new TriggerAltarPacket(data.altarPos, current().hordeName(),
                                    com.wavesurvivor.horde.mutator.Mutator.join(SELECTED), DIFF.id,
                                    current().kingdom() ? ROLE : "", ENDLESS ? "endless" : MODE));
                            this.onClose();
                        })
                .bounds(centerX - 110, height - 60, 100, 22)
                .build();
        launchBtn.active = current().launchable();
        addRenderableWidget(launchBtn);

        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.annuler")).withStyle(ChatFormatting.GRAY), btn -> this.onClose())
                .bounds(centerX + 10, height - 60, 100, 22).build());

        // Mutateurs : ouvre l'écran de sélection (nombre coché + multiplicateur de récompenses)
        String mult = String.format(java.util.Locale.ROOT, "%.2f", com.wavesurvivor.horde.mutator.Mutator.multiplier(SELECTED)).replace('.', ',');
        String mLabel = SELECTED.isEmpty() ? com.wavesurvivor.i18n.WSLang.t("mutator.button_none")
                : com.wavesurvivor.i18n.WSLang.t("mutator.button", SELECTED.size(), mult);
        addRenderableWidget(Button.builder(Component.literal(mLabel),
                        btn -> { if (minecraft != null) minecraft.setScreen(new MutatorScreen(this)); })
                .bounds(centerX - 16, height - 86, 126, 20).build());

        // Niveau de difficulté : clic = niveau suivant parmi ceux autorisés par la horde
        java.util.List<com.wavesurvivor.horde.difficulty.Difficulty> allowed =
                new java.util.ArrayList<>(com.wavesurvivor.horde.difficulty.Difficulty.allowed(current().difficulties()));
        if (!allowed.contains(DIFF)) DIFF = com.wavesurvivor.horde.difficulty.Difficulty.defaultFor(current().difficulties());
        Button diffBtn = Button.builder(Component.literal("⚔ " + DIFF.color + com.wavesurvivor.i18n.WSLang.t("difficulty." + DIFF.id)),
                        btn -> {
                            DIFF = allowed.get((allowed.indexOf(DIFF) + 1) % allowed.size());
                            init();
                        })
                .bounds(centerX - 110, height - 86, 90, 20).build();
        diffBtn.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(diffTooltip(DIFF))));
        addRenderableWidget(diffBtn);

        // Mode Kingdom : rôle de celui qui lance (clic = rôle suivant parmi ceux proposés par la horde)
        if (current().kingdom()) {
            java.util.List<String> roles = new java.util.ArrayList<>();
            roles.add("");
            for (String r : current().roles().split(",")) if (!r.isBlank()) roles.add(r.trim());
            if (!roles.contains(ROLE)) ROLE = "";
            String rName = ROLE.isEmpty() ? com.wavesurvivor.i18n.WSLang.t("kingdom.role.none")
                    : com.wavesurvivor.i18n.WSLang.t("kingdom.role." + ROLE);
            Button roleBtn = Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.altar.role", rName)),
                            btn -> {
                                ROLE = roles.get((roles.indexOf(ROLE) + 1) % roles.size());
                                init();
                            })
                    .bounds(centerX - 110, height - 32, 220, 18).build();
            roleBtn.setTooltip(net.minecraft.client.gui.components.Tooltip.create(ROLE.isEmpty()
                    ? com.wavesurvivor.i18n.WSLang.c("kingdom.role.none.desc")
                    : com.wavesurvivor.i18n.WSLang.c("kingdom.role." + ROLE + ".desc")));
            addRenderableWidget(roleBtn);
        }

        // Bouton "Custom" (haut droite) : couleur / particules de l'autel
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.custom_0434")),
                        btn -> NetworkHandler.CHANNEL.sendToServer(
                                new com.wavesurvivor.network.AltarCustomPackets.Request(data.altarPos)))
                .bounds(width - 90, 10, 80, 18).build());

        // Bouton « Défi du jour » (haut gauche, sous le Codex) : coche d'un clic les 3 mutateurs et la difficulté du jour
        var daily = com.wavesurvivor.horde.daily.DailyChallenge.today();
        Button dailyBtn = Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("daily.button")),
                        btn -> {
                            java.util.Set<com.wavesurvivor.horde.difficulty.Difficulty> okDiffs =
                                    com.wavesurvivor.horde.difficulty.Difficulty.allowed(current().difficulties());
                            if (!okDiffs.contains(daily.difficulty())) {
                                if (minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(
                                        com.wavesurvivor.i18n.WSLang.c("daily.not_allowed", com.wavesurvivor.i18n.WSLang.t("difficulty." + daily.difficulty().id)), true);
                                return;
                            }
                            SELECTED.clear();
                            SELECTED.addAll(daily.mutators());
                            DIFF = daily.difficulty();
                            init();
                        })
                .bounds(10, 32, 110, 18).build();
        dailyBtn.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(dailyTooltip(daily))));
        addRenderableWidget(dailyBtn);

        // Bouton « Boss Rush » (haut gauche, sous le Défi du jour) : Désactivé → Boss Rush → Gantelet
        // Le champ « rush » porte deux blocs séparés par « # » : Boss Rush, puis mode sans fin (1.7)
        String[] segs = (current().rush() == null ? "" : current().rush()).split("#", -1);
        String rushInfo = segs.length > 0 ? segs[0] : "";
        String endlessInfo = segs.length > 1 ? segs[1] : "";
        if (!rushInfo.isEmpty()) {
            String[] ri = rushInfo.split(";");
            boolean gauntletOk = ri.length > 2 && ri[2].equals("1");
            boolean rushLocked = ri.length > 3 && ri[3].equals("1");
            if (!MODE.equals("rush") && !(MODE.equals("gauntlet") && gauntletOk)) MODE = "";
            if (rushLocked) MODE = "";
            String rushLabel = MODE.equals("gauntlet") ? com.wavesurvivor.i18n.WSLang.t("bossrush.btn_gauntlet")
                    : MODE.equals("rush") ? com.wavesurvivor.i18n.WSLang.t("bossrush.btn_on") : com.wavesurvivor.i18n.WSLang.t("bossrush.btn_off");
            Button rushBtn = Button.builder(Component.literal(rushLabel), btn -> {
                        if (MODE.isEmpty()) MODE = "rush";
                        else if (MODE.equals("rush") && gauntletOk) MODE = "gauntlet";
                        else MODE = "";
                        if (!MODE.isEmpty()) ENDLESS = false; // le Boss Rush et le sans fin s'excluent
                        init();
                    })
                    .bounds(10, 54, 110, 18).build();
            rushBtn.active = !rushLocked;
            String rushTip = "§6§l" + com.wavesurvivor.i18n.WSLang.t("bossrush.title") + "\n§7"
                    + com.wavesurvivor.i18n.WSLang.t("bossrush.tip", ri.length > 1 ? ri[1] : "?", ri.length > 0 ? ri[0] : "?")
                    + (gauntletOk ? "\n§7" + com.wavesurvivor.i18n.WSLang.t("bossrush.tip_gauntlet") : "")
                    + (rushLocked ? "\n§c" + com.wavesurvivor.i18n.WSLang.t("bossrush.tip_locked") : "\n§8" + com.wavesurvivor.i18n.WSLang.t("bossrush.tip_click"));
            rushBtn.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(rushTip)));
            addRenderableWidget(rushBtn);
        } else {
            MODE = "";
        }

        // Bouton « Sans fin » (haut gauche, sous le Boss Rush) : la horde ne s'arrête plus après sa dernière vague
        if (!endlessInfo.isEmpty()) {
            String[] ei = endlessInfo.split(";");
            boolean endLocked = ei.length > 2 && ei[2].equals("1");
            if (endLocked) ENDLESS = false;
            Button endBtn = Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t(ENDLESS ? "endless.btn_on" : "endless.btn_off")), btn -> {
                        ENDLESS = !ENDLESS;
                        if (ENDLESS) MODE = "";
                        init();
                    })
                    .bounds(10, 76, 110, 18).build();
            endBtn.active = !endLocked;
            String endTip = "§6§l" + com.wavesurvivor.i18n.WSLang.t("endless.title") + "\n§7"
                    + com.wavesurvivor.i18n.WSLang.t("endless.tip", ei.length > 3 ? ei[3] : "?", ei.length > 0 ? ei[0] : "?")
                    + (ei.length > 1 && !ei[1].equals("0") ? "\n§7" + com.wavesurvivor.i18n.WSLang.t("endless.tip_boss", ei[1]) : "")
                    + (endLocked ? "\n§c" + com.wavesurvivor.i18n.WSLang.t("endless.tip_locked") : "\n§8" + com.wavesurvivor.i18n.WSLang.t("endless.tip_click"));
            endBtn.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(endTip)));
            addRenderableWidget(endBtn);
        } else {
            ENDLESS = false;
        }

        // Bouton « Statistiques » (haut gauche) : compteurs et succès du joueur
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("stats.button")),
                        btn -> NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.StatsPackets.Request()))
                .bounds(10, 98, 110, 18).build());

        // Bouton "Codex" (haut gauche) : guide des mécaniques
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("codex.button")),
                        btn -> CodexScreen.open(this))
                .bounds(10, 10, 80, 18).build());
    }

    private void cycle(int dir) {
        int n = data.variants.size();
        index = ((index + dir) % n + n) % n;
        init();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.fill(0, 0, width, height, 0xCC000000);
        OpenAltarConfirmScreenPacket.Variant v = current();
        if (TAB == 1) {   // 2.3 — onglet « Le mode » : la fiche calculée depuis la config de la horde
            int x0 = 128, y0 = 32, x1 = width - 10, y1 = height - 108;
            var mi = info();
            int acc = ModeInfoPanel.accent(mi != null ? mi.mode : "waves");
            UiKit.frame(g, x0, y0, x1, y1, acc, 0xF0120E12, UiKit.GOLD);
            if (mi != null) {
                String pos = data.variants.size() > 1 ? "  §8(" + (index + 1) + "/" + data.variants.size() + ")" : "";
                int tw = UiKit.cz(g, font, mi.title.toUpperCase(java.util.Locale.ROOT), x0 + 10, y0 + 8, 10f, acc, false);
                g.drawString(font, "§7" + mi.subtitle + " · " + com.wavesurvivor.i18n.WSLang.t(v.label()) + pos, x0 + 18 + tw, y0 + 9, 0xFFFFFFFF, false);
            }
            ModeInfoPanel.draw(g, font, mi, x0 + 10, y0 + 26, x1 - x0 - 20, y1 - y0 - 32);
            if (v.locked()) g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("unlock.screen_locked")), width / 2, height - 102, 0xFFFF6666);
            else if (!v.launchable()) g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.mods_manquants_installe_les_ou_choisis_u")), width / 2, height - 102, 0xFFFF6666);
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.autel_runique_cfec")), width / 2, 30, 0xFFFF5555);
        g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.voulez_vous_sceller_le_pacte_et_invoquer")),
                width / 2, 55, 0xFFAAAAAA);

        int panelX = width / 2 - 150;
        int panelY = 80;
        int panelW = 300;
        int modsLines = v.mods().isEmpty() ? 1 : 1 + (v.mods().size() + 1) / 2;
        String[] lockLines = v.lock() == null || v.lock().isEmpty() ? new String[0] : v.lock().split("\n");
        int lockH = lockLines.length == 0 ? 0 : 14 + lockLines.length * 11;
        int panelH = 110 + modsLines * 12 + lockH;
        boolean ok = v.launchable();
        int border = ok ? 0xFFAA2222 : 0xFF666666;
        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xEE1A1A2E);
        g.fill(panelX, panelY, panelX + panelW, panelY + 2, border);
        g.fill(panelX, panelY + panelH - 2, panelX + panelW, panelY + panelH, border);

        int cy = panelY + 10;
        g.drawCenteredString(font, Component.literal("§6§l📜 " + com.wavesurvivor.i18n.WSLang.t(data.familyName)), width / 2, cy, 0xFFFFAA00);
        // Difficulté affichée de la horde (étoiles), en haut à droite du panneau
        if (v.stars() > 0) {
            StringBuilder st = new StringBuilder();
            for (int s = 1; s <= 5; s++) st.append(s <= v.stars() ? "§6★" : "§8☆");
            g.drawString(font, Component.literal(st.toString()), panelX + panelW - 8 - font.width("★★★★★"), panelY + 6, 0xFFFFFFFF, false);
        }
        cy += 18;

        // Variante choisie
        String vl = com.wavesurvivor.i18n.WSLang.t(v.label());
        String label = v.mods().isEmpty() ? "§a" + vl : (ok ? "§b" + vl : "§7" + vl);
        String pos = data.variants.size() > 1 ? " §8(" + (index + 1) + "/" + data.variants.size() + ")" : "";
        g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.version") + label + pos), width / 2, cy + 6, 0xFFFFFFFF);
        cy += 26;

        g.drawString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.vagues_totales") + v.totalWaves() + com.wavesurvivor.i18n.WSLang.t("ui.boss") + v.totalBosses()),
                panelX + 20, cy, 0xFFAAAAAA, false);
        cy += 13;
        if (!v.specialInfo().isBlank()) {
            g.drawString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.speciales_5f11") + v.specialInfo()), panelX + 20, cy, 0xFFAAAAAA, false);
        }
        cy += 16;

        // Mods requis
        if (v.mods().isEmpty()) {
            g.drawString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.standalone_aucun_autre_mod_requis")), panelX + 20, cy, 0xFFFFFFFF, false);
        } else {
            g.drawString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.mods_requis")), panelX + 20, cy, 0xFFFFFFFF, false);
            cy += 12;
            for (int i = 0; i < v.mods().size(); i++) {
                OpenAltarConfirmScreenPacket.Mod m = v.mods().get(i);
                int x = panelX + 26 + (i % 2) * 138;
                int y = cy + (i / 2) * 12;
                String name = m.id();
                if (font.width(name) > 118) name = font.plainSubstrByWidth(name, 112) + "…";
                g.drawString(font, Component.literal((m.installed() ? "§a✔ " : "§c✘ ") + "§f" + name), x, y, 0xFFFFFFFF, false);
            }
        }

        // Déblocage : conditions de la horde (✔ remplie / ✖ manquante), au-dessus de la position de l'autel
        if (lockLines.length > 0) {
            int ly = panelY + panelH - 18 - lockH + 4;
            g.drawString(font, Component.literal((v.locked() ? "§c§l🔒 " : "§a§l🔓 ") + com.wavesurvivor.i18n.WSLang.t("unlock.title")),
                    panelX + 20, ly, 0xFFFFFFFF, false);
            for (int i = 0; i < lockLines.length; i++) {
                String l = lockLines[i];
                boolean done = l.startsWith("1|");
                String txt = l.length() > 2 ? l.substring(2) : l;
                g.drawString(font, Component.literal((done ? "§a✔ §7" : "§c✖ §f") + txt), panelX + 26, ly + 12 + i * 11, 0xFFFFFFFF, false);
            }
        }

        g.drawString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.position") + data.altarPos.getX() + ", " + data.altarPos.getY() + ", "
                + data.altarPos.getZ() + "]"), panelX + 20, panelY + panelH - 14, 0xFF666666, false);

        if (v.locked()) {
            g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("unlock.screen_locked")),
                    width / 2, height - 102, 0xFFFF6666);
        } else if (!ok) {
            g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.mods_manquants_installe_les_ou_choisis_u")),
                    width / 2, height - 102, 0xFFFF6666);
        } else {
            g.drawCenteredString(font, Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.une_fois_lancee_la_horde_ne_pourra_pas_e")),
                    width / 2, height - 102, 0xFFFF6666);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
