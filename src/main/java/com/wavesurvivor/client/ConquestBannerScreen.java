package com.wavesurvivor.client;

import com.wavesurvivor.horde.conquest.ConquestBanner;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ConquestBannerPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

/**
 * 2.2 — Écran des étendards de la Conquête (§2 bis, §2 ter) : les 7 bannières (broderie simple, argent au niveau 7, or au niveau 10),
 * niveau et barre d'expérience, conditions de déblocage ; pour l'étendard sélectionné : bonus passif, kit, traits au choix (niveaux 3, 6, 9),
 * maîtrise (niveau 10) et, pour le Mage, les écoles de magie.
 */
@OnlyIn(Dist.CLIENT)
public class ConquestBannerScreen extends Screen {

    private static final int GOLD = 0xFFE9C25A, SILVER = 0xFFC3CBD9, PANEL = 0xE6101624;
    private static final int[] REQ = {3, 6, 9};

    private ConquestBannerPackets.Open data;
    private int sel;
    private final int[][] traits = new int[ConquestBanner.values().length][3];
    private String s1, s2;
    private int bw = 46, bh = 96, top = 34, gap = 8;
    /** 2.2 — Échelle des étendards de la rangée (BannerArt, toile 54 × 80). */
    private float rowScale = 1.2f;
    /** 2.2 — Onglet « Personnaliser » : design en cours d'édition par étendard, modifié sans être sauvegardé, zone choisie. */
    private boolean custom;
    /** 2.2 — Onglet « Doctrine » (Renommée, défis, voies, titre). */
    private boolean doctrine;
    private final com.wavesurvivor.horde.conquest.BannerDesign[] edits = new com.wavesurvivor.horde.conquest.BannerDesign[ConquestBanner.values().length];
    private final boolean[] dirty = new boolean[ConquestBanner.values().length];
    private int zone;
    private String flash;
    private long flashUntil;

    private ConquestBannerScreen(ConquestBannerPackets.Open d) {
        super(Component.literal(WSLang.t("conquest.banner.title")));
        load(d);
    }

    private void load(ConquestBannerPackets.Open d) {
        data = d;
        sel = d.chosen;
        for (ConquestBannerPackets.BannerView v : d.banners)   // design du serveur (sauvegardé) : l'édition repart de lui
            if (!dirty[v.id()]) edits[v.id()] = v.design().copy();
        for (ConquestBannerPackets.BannerView v : d.banners)
            for (int t = 0; t < 3 && t < v.traits().length; t++) traits[v.id()][t] = v.traits()[t];
        s1 = d.school1;
        s2 = d.school2;
    }

    /** 2.2 — Dernière liste d'étendards reçue (le Codex affiche le design du joueur). */
    public static ConquestBannerPackets.Open last;

    public static void receive(ConquestBannerPackets.Open pkt) {
        last = pkt;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ConquestBannerScreen s) {
            int keep = s.sel;
            s.load(pkt);
            s.sel = keep;
            s.rebuildWidgets();
        } else mc.setScreen(new ConquestBannerScreen(pkt));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private ConquestBannerPackets.BannerView view(int i) {
        for (ConquestBannerPackets.BannerView v : data.banners) if (v.id() == i) return v;
        return data.banners.get(0);
    }

    private static String name(ConquestBanner b) { return WSLang.t("conquest.banner." + b.id); }

    private int rowX() { return (width - (ConquestBanner.values().length * (bw + gap) - gap)) / 2; }

    // ─── Boutons ───

    @Override
    protected void init() {
        int n = ConquestBanner.values().length;
        rowScale = Math.min((height < 300 ? 76 : 96) / 80f, (width - 40f) / (n * 54f + (n - 1) * gap));
        bw = Math.round(54 * rowScale);
        bh = Math.round(80 * rowScale);
        int panelY = top + bh + 34;
        // 2.2 — Onglets Choisir / Personnaliser
        boolean choosing = !custom && !doctrine;
        Button tChoose = Button.builder(Component.literal((choosing ? "§6▶ " : "§7") + WSLang.t("banner.ui.tab.choose")), x -> { custom = false; doctrine = false; rebuildWidgets(); })
                .bounds(8, 6, 110, 20).build();
        Button tCustom = Button.builder(Component.literal((custom ? "§6▶ " : "§e✎ ") + WSLang.t("banner.ui.tab.customize")), x -> { custom = true; doctrine = false; rebuildWidgets(); })
                .bounds(122, 6, 130, 20).tooltip(Tooltip.create(Component.literal(WSLang.t("banner.ui.tab.customize_tip")))).build();
        Button tDoc = Button.builder(Component.literal((doctrine ? "§6▶ " : "§e★ ") + WSLang.t("conquest.doctrine.tab")), x -> { doctrine = true; custom = false; rebuildWidgets(); })
                .bounds(width - 128, 6, 120, 20).tooltip(Tooltip.create(Component.literal(WSLang.t("conquest.doctrine.tab_tip")))).build();
        tChoose.active = !choosing;   // l'onglet ouvert est grisé : on voit où l'on est
        tCustom.active = !custom;
        tDoc.active = !doctrine;
        addRenderableWidget(tChoose);
        addRenderableWidget(tCustom);
        addRenderableWidget(tDoc);
        if (doctrine) {
            initDoctrine();
            return;
        }
        if (custom) {
            initCustom();
            return;
        }
        ConquestBanner b = ConquestBanner.values()[sel];
        ConquestBannerPackets.BannerView v = view(sel);
        int rx = width / 2 + 6, bwid = Math.min(130, (width / 2 - 30) / 2);
        // Traits : deux choix par palier
        for (int t = 0; t < 3; t++) {
            int y = panelY + 16 + t * 26;
            for (int c = 0; c < 2; c++) {
                final int tt = t, cc = c;
                boolean on = traits[sel][t] == c;
                String key = "conquest.trait." + b.id + "." + t + "." + c;
                Button btn = Button.builder(Component.literal((on && v.level() >= REQ[t] ? "▶ " : "") + WSLang.t(key)), x -> {
                            traits[sel][tt] = cc;
                            rebuildWidgets();
                        }).bounds(rx + 34 + c * (bwid + 4), y, bwid, 20)
                        .tooltip(Tooltip.create(Component.literal(WSLang.t(key + ".desc") + doctrineFor(b, v, t * 2 + c)))).build();
                btn.active = v.unlocked() && v.level() >= REQ[t];
                addRenderableWidget(btn);
            }
        }
        // Écoles du Mage
        if (b == ConquestBanner.MAGE && !data.schools.isEmpty()) {
            int y = panelY + 16 + 3 * 26 + 18;
            addRenderableWidget(Button.builder(Component.literal(WSLang.t("conquest.banner.school1", school(s1))), x -> {
                s1 = next(s1);
                rebuildWidgets();
            }).bounds(rx, y, bwid + 17, 20).build());
            Button b2 = Button.builder(Component.literal(WSLang.t("conquest.banner.school2", school(s2))), x -> {
                s2 = next(s2);
                rebuildWidgets();
            }).bounds(rx + bwid + 21, y, bwid + 17, 20).tooltip(Tooltip.create(Component.literal(WSLang.t("conquest.banner.school2_tip")))).build();
            b2.active = v.level() >= 5;
            addRenderableWidget(b2);
        }
        Button ok = Button.builder(Component.literal(WSLang.t(data.locked ? "conquest.banner.confirm_next" : "conquest.banner.confirm")), x -> confirm())
                .bounds(width / 2 - 154, height - 28, 150, 20).build();
        ok.active = v.unlocked();
        addRenderableWidget(ok);
        addRenderableWidget(Button.builder(Component.literal(WSLang.t("conquest.banner.close")), x -> onClose()).bounds(width / 2 + 4, height - 28, 150, 20).build());
    }

    private String school(String id) {
        return Component.translatable("school.irons_spellbooks." + id).getString();
    }

    private String next(String cur) {
        int i = data.schools.indexOf(cur);
        return data.schools.get((i + 1) % data.schools.size());
    }

    /** Choix envoyé (validé) : la fermeture n'envoie alors rien de plus. */
    private boolean sent;

    private void confirm() {
        NetworkHandler.CHANNEL.sendToServer(new ConquestBannerPackets.Choose(sel, traits[sel].clone(), s1 == null ? "" : s1, s2 == null ? "" : s2));
        sent = true;
        onClose();
    }

    @Override
    public void onClose() {
        // Fermé sans valider : on garde l'étendard actuel, mais la salle d'attente sait que ce joueur est prêt
        if (!sent) NetworkHandler.CHANNEL.sendToServer(new ConquestBannerPackets.Choose(-1, new int[3], "", ""));
        sent = true;
        super.onClose();
    }

    // ─── Rendu ───

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xF0081226, 0xF01C2E52);
        g.drawCenteredString(font, WSLang.t("conquest.banner.title"), width / 2, 8, GOLD);
        g.drawCenteredString(font, WSLang.t(data.locked ? "conquest.banner.sub_locked" : "conquest.banner.sub"), width / 2, 20, 0xFFB8BECC);
        int x0 = rowX();
        ConquestBanner[] all = ConquestBanner.values();
        String hover = null;
        for (int i = 0; i < all.length; i++) {
            int x = x0 + i * (bw + gap);
            ConquestBannerPackets.BannerView v = view(i);
            boolean selected = i == sel;
            drawBanner(g, all[i], v, x, top - (selected ? 4 : 0), selected, pt);
            int ty = top + bh + 3;
            String nm = name(all[i]);
            g.pose().pushPose();
            g.pose().translate(x + bw / 2f, ty, 0);
            float sc = Math.min(1f, (bw + gap - 2) / (float) Math.max(1, font.width(nm)));
            g.pose().scale(sc, sc, 1);
            g.drawCenteredString(font, nm, 0, 0, selected ? GOLD : 0xFFE2E6EF);
            g.pose().popPose();
            if (v.unlocked()) {
                g.drawCenteredString(font, WSLang.t("conquest.banner.level", v.level()), x + bw / 2, ty + 10, 0xFFB8BECC);
                g.fill(x, ty + 20, x + bw, ty + 23, 0xFF2A3348);
                float f = v.level() >= 10 ? 1f : (v.xp() - v.xpCur()) / (float) Math.max(1, v.xpNext() - v.xpCur());
                g.fill(x, ty + 20, x + (int) (bw * Math.max(0, Math.min(1, f))), ty + 23, v.level() >= 10 ? GOLD : 0xFF5CB8FF);
            } else g.drawCenteredString(font, WSLang.t("conquest.banner.locked_short"), x + bw / 2, ty + 10, 0xFF8C93A3);
            if (mx >= x && mx <= x + bw && my >= top - 4 && my <= ty + 24)
                hover = v.unlocked() ? WSLang.t("conquest.banner.xp_tip", v.xp(), v.level() >= 10 ? v.xp() : v.xpNext())
                        : WSLang.t("conquest.banner.locked", WSLang.t("conquest.banner.unlock." + v.unlock()));
        }
        if (doctrine) drawDoctrine(g, mx, my);
        else if (custom) drawCustom(g, mx, my, pt);
        else drawDetails(g, mx, my);
        super.render(g, mx, my, pt);
        if (custom) customTooltips(g, mx, my);
        if (doctrine) drawTitleMenu(g, mx, my);
        if (doctrine && hoverTip != null && !titleOpen) g.renderTooltip(font, font.split(Component.literal(hoverTip), 260), mx, my);
        hoverTip = null;
        if (flash != null && System.currentTimeMillis() < flashUntil) g.drawCenteredString(font, flash, width / 2, height - 42, 0xFFFFE27A);
        if (hover != null) g.renderTooltip(font, Component.literal(hover), mx, my);
    }

    /** Une bannière (2.2 : BannerArt, avec le design du joueur ; l'aperçu de l'onglet Personnaliser pour l'étendard choisi). */
    private void drawBanner(GuiGraphics g, ConquestBanner b, ConquestBannerPackets.BannerView v, int x, int y, boolean selected, float pt) {
        com.wavesurvivor.horde.conquest.BannerDesign d = edits[b.ordinal()] != null ? edits[b.ordinal()] : v.design();
        BannerArt.draw(g, b, d, v.unlocked() ? v.rank() : 1, x, y, rowScale, BannerArt.time(pt), !v.unlocked());
        if (selected) g.renderOutline(x - 2, y - 2, bw + 4, bh + 4, GOLD);
    }

    private void drawDetails(GuiGraphics g, int mx, int my) {
        ConquestBanner b = ConquestBanner.values()[sel];
        ConquestBannerPackets.BannerView v = view(sel);
        int panelY = top + bh + 34, x0 = 12, x1 = width - 12, y1 = height - 34;
        g.fill(x0, panelY - 4, x1, y1, PANEL);
        g.renderOutline(x0, panelY - 4, x1 - x0, y1 - panelY + 4, GOLD);
        int lx = x0 + 8, y = panelY + 2, colW = width / 2 - 30;
        g.drawString(font, name(b) + (v.unlocked() ? "  " + WSLang.t("conquest.banner.level", v.level()) : ""), lx, y, GOLD, false);
        y += 14;
        if (!v.unlocked()) {
            g.drawString(font, WSLang.t("conquest.banner.locked", WSLang.t("conquest.banner.unlock." + v.unlock())), lx, y, 0xFFE07B7B, false);
            if ("irons".equals(v.unlock())) g.drawString(font, WSLang.t("conquest.banner.need_irons"), lx, y + 12, 0xFFE07B7B, false);
            return;
        }
        // Passif (valeurs de l'éditeur, au palier du joueur) puis bonus d'attributs du kit de son niveau
        for (FormattedCharSequence line : font.split(Component.literal(passiveText(b, v)), colW)) {
            g.drawString(font, line, lx, y, 0xFFE2E6EF, false);
            y += 10;
        }
        // 2.2 — Doctrine active : voie et effets de chaque palier acquis
        if (v.hasDoctrine() && v.path() >= 0 && v.pathRank() > 0) {
            g.drawString(font, "§6✦ " + WSLang.t("conquest.doctrine.active", WSLang.t("conquest.path." + b.id + "." + v.path()), "I".repeat(v.pathRank())), lx, y, 0xFFE9C25A, false);
            y += 10;
            for (int k = 1; k <= v.pathRank(); k++)
                for (FormattedCharSequence line : font.split(Component.literal("§a• " + WSLang.t("conquest.path." + b.id + "." + v.path() + "." + k + ".short")), colW)) {
                    g.drawString(font, line, lx + 4, y, 0xFF9CCC65, false);
                    y += 10;
                }
        }
        for (String bonus : v.bonuses()) {
            for (FormattedCharSequence line : font.split(Component.literal(WSLang.t("conquest.banner.bonus", bonusText(bonus))), colW)) {
                g.drawString(font, line, lx, y, 0xFF8FD3FF, false);
                y += 10;
            }
        }
        y += 4;
        g.drawString(font, WSLang.t("conquest.banner.kit"), lx, y, 0xFFB8BECC, false);
        y += 11;
        int ix = lx;
        ItemStack tip = ItemStack.EMPTY;
        for (ItemStack st : v.kit()) {
            if (ix + 18 > lx + colW) { ix = lx; y += 18; }
            g.renderItem(st, ix, y);
            g.renderItemDecorations(font, st, ix, y);
            if (mx >= ix && mx < ix + 16 && my >= y && my < y + 16) tip = st;
            ix += 18;
        }
        y += 22;
        for (FormattedCharSequence line : font.split(Component.literal(WSLang.t("conquest.banner.next_reward", nextReward(v.level()))), colW)) {
            g.drawString(font, line, lx, y, 0xFF9CCC65, false);
            y += 10;
        }
        // 2.2 — Savoir-faire : ce que cet étendard sait fabriquer (grisé tant que le niveau n'est pas atteint)
        if (!v.knowledge().isEmpty()) {
            y += 8;
            g.drawString(font, WSLang.t("conquest.banner.knowledge"), lx, y, GOLD, false);
            y += 4;
            g.drawString(font, WSLang.t("conquest.banner.knowledge_hint"), lx + font.width(WSLang.t("conquest.banner.knowledge")) + 6, y - 4, 0xFF6A7080, false);
            y += 10;
            for (var k : v.knowledge()) {
                if (y + 18 > y1 - 4) break;
                boolean ok = v.level() >= k.level();
                int col = ok ? 0xFFE2E6EF : 0xFF6A7080;
                g.drawString(font, (ok ? "§a" : "§8🔒 ") + WSLang.t("conquest.banner.level_short", k.level()), lx, y + 5, col, false);
                int ix2 = lx + 46;
                g.renderItem(k.result(), ix2, y);
                g.renderItemDecorations(font, k.result(), ix2, y);
                if (mx >= ix2 && mx < ix2 + 16 && my >= y && my < y + 16) tip = k.result();
                String nm = k.result().getHoverName().getString();
                int nameW = Math.min(font.width(nm), 120);
                g.drawString(font, font.plainSubstrByWidth(nm, 120), ix2 + 20, y + 5, col, false);
                int gx = ix2 + 20 + nameW + 8;
                g.drawString(font, "=", gx - 6, y + 5, 0xFF6A7080, false);
                for (ItemStack s : k.ingredients()) {
                    if (gx + 16 > lx + colW) break;
                    g.renderItem(s, gx, y);
                    g.renderItemDecorations(font, s, gx, y);
                    if (mx >= gx && mx < gx + 16 && my >= y && my < y + 16) tip = s;
                    gx += 18;
                }
                if (!ok) g.fill(ix2 - 1, y - 1, gx, y + 17, 0x88101420);
                y += 19;
            }
        }
        // Colonne de droite : traits et maîtrise
        int rx = width / 2 + 6;
        g.drawString(font, WSLang.t("conquest.banner.traits"), rx, panelY + 2, 0xFFB8BECC, false);
        for (int k = 0; k < 3; k++)
            g.drawString(font, WSLang.t("conquest.banner.trait_lv", REQ[k]), rx, panelY + 22 + k * 26, v.level() >= REQ[k] ? 0xFFE2E6EF : 0xFF6A7080, false);
        int my2 = panelY + 16 + 3 * 26 + (b == ConquestBanner.MAGE && !data.schools.isEmpty() ? 42 : 4);
        boolean mast = v.level() >= 10;
        g.drawString(font, WSLang.t("conquest.banner.mastery", WSLang.t("conquest.mastery." + b.id)) + (b.activeMastery ? " " + WSLang.t("conquest.banner.key_hint") : ""),
                rx, my2, mast ? GOLD : 0xFF6A7080, false);
        int yy = my2 + 11;
        for (FormattedCharSequence line : font.split(Component.literal(WSLang.t("conquest.mastery." + b.id + ".desc") + doctrineFor(b, v, 9)), x1 - rx - 8)) {
            if (yy > y1 - 10) break;
            g.drawString(font, line, rx, yy, mast ? 0xFFE9DFC0 : 0xFF6A7080, false);
            yy += 10;
        }
        if (!tip.isEmpty()) g.renderTooltip(font, tip, mx, my);
    }

    /** 2.2 — Texte du passif avec la Doctrine : valeur renforcée (+50 % par Renfort) et variante « en permanence » (Bastion I). */
    private String passiveText(ConquestBanner b, ConquestBannerPackets.BannerView v) {
        double k = 1 + 0.5 * (v.hasDoctrine() ? v.boost() : 0);
        double p0 = v.passive()[0] * k, p1 = v.passive()[1] * k;
        if (b == ConquestBanner.CRUSADER) p0 = Math.min(60, p0);
        boolean always = false;
        if (b == ConquestBanner.CRUSADER && v.hasDoctrine() && v.path() >= 0)
            for (int r = 1; r <= v.pathRank(); r++) for (int t : com.wavesurvivor.horde.conquest.ConquestDoctrine.targets(b, v.path(), r)) if (t == 8) always = true;
        String key = "conquest.banner.passive." + b.id + (always ? ".always" : "");
        String txt = WSLang.t(key, num(p0), num(p1));
        if (v.hasDoctrine() && v.boost() > 0) txt += " §a(" + WSLang.t("conquest.doctrine.boosted", v.boost() * 50) + ")";
        if (b != ConquestBanner.CRUSADER) txt += doctrineFor(b, v, 8);   // paliers qui modifient le passif (acide, Aguerri…)
        return txt;
    }

    /** 2.2 — Texte du passif de cet étendard avec {@code boost} renforts (infobulle des Renforts). */
    private String passiveAt(ConquestBanner b, ConquestBannerPackets.BannerView v, int boost) {
        double k = 1 + 0.5 * boost;
        double p0 = v.passive()[0] * k, p1 = v.passive()[1] * k;
        if (b == ConquestBanner.CRUSADER) p0 = Math.min(60, p0);
        return WSLang.t("conquest.banner.passive." + b.id, num(p0), num(p1));
    }

    /** 2.2 — Ligne « ✦ Doctrine : … » ajoutée à un trait (t × 2 + choix) ou à la maîtrise (9) modifiés par la voie active. */
    private String doctrineFor(ConquestBanner b, ConquestBannerPackets.BannerView v, int target) {
        if (!v.hasDoctrine() || v.path() < 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int r = 1; r <= v.pathRank(); r++)
            for (int t : com.wavesurvivor.horde.conquest.ConquestDoctrine.targets(b, v.path(), r))
                if (t == target) sb.append("\n§a✦ ").append(WSLang.t("conquest.path." + b.id + "." + v.path() + "." + r + ".short"));
        return sb.toString();
    }

    /** Nombre sans « .0 » inutile. */
    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.2f", v).replaceAll("0+$", "");
    }

    /** « minecraft:generic.max_health|2.0|add » → « +2 Max Health » ; multiplications en pourcentage. */
    private static String bonusText(String s) {
        String[] p = s.split("\\|");
        String attr = p.length > 0 ? p[0] : "?";
        double amount = 0;
        try { amount = p.length > 1 ? Double.parseDouble(p[1]) : 0; } catch (NumberFormatException ignored) { }
        String op = p.length > 2 ? p[2] : "add";
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(attr);
        String name = attr;
        if (rl != null && net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.containsKey(rl))
            name = Component.translatable(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(rl).getDescriptionId()).getString();
        String sign = amount >= 0 ? "+" : "";
        return "add".equals(op) ? sign + num(amount) + " " + name : sign + num(amount * 100) + "% " + name;
    }

    /** Récompense obtenue en atteignant le niveau {@code lv} (fin de partie : montée de niveau), null au niveau 1. */
    static String rewardAt(int lv) {
        if (lv <= 1) return null;
        return switch (lv) {
            case 2 -> WSLang.t("conquest.banner.got.kit");
            case 5 -> WSLang.t("conquest.banner.got.kit2");
            case 3, 6, 9 -> WSLang.t("conquest.banner.got.trait");
            case 4, 8 -> WSLang.t("conquest.banner.got.passive");
            case 7 -> WSLang.t("conquest.banner.got.silver");
            default -> WSLang.t("conquest.banner.got.mastery");
        };
    }

    private static String nextReward(int lv) {
        return switch (lv) {
            case 1, 4 -> WSLang.t("conquest.banner.reward." + (lv == 1 ? "kit" : "kit2"), lv + 1);
            case 2, 5, 8 -> WSLang.t("conquest.banner.reward.trait", lv + 1);
            case 3, 7 -> WSLang.t("conquest.banner.reward.passive", lv + 1);
            case 6 -> WSLang.t("conquest.banner.reward.silver", 7);
            case 9 -> WSLang.t("conquest.banner.reward.mastery", 10);
            default -> WSLang.t("conquest.banner.reward.max");
        };
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (doctrine && titleOpen && titleMenuClick(mx, my)) return true;
        int x0 = rowX();
        for (int i = 0; i < ConquestBanner.values().length; i++) {
            int x = x0 + i * (bw + gap);
            if (mx >= x && mx <= x + bw && my >= top - 4 && my <= top + bh + 26) {
                if (sel != i) {
                    zone = 0;
                    sel = i;
                    rebuildWidgets();
                    Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                }
                return true;
            }
        }
        if (custom && customClick(mx, my)) return true;
        return super.mouseClicked(mx, my, button);
    }

    // ─── 2.2 — Onglet « Personnaliser » ───

    private com.wavesurvivor.horde.conquest.BannerDesign edit() {
        if (edits[sel] == null) edits[sel] = view(sel).design().copy();
        return edits[sel];
    }

    /** Édition possible : étendard débloqué et niveau 3 au moins. */
    private boolean canEdit() { return view(sel).unlocked() && view(sel).level() >= 3; }

    /** Rang d'édition : niveau, puis 10 + étoiles de Renommée. */
    private int lv() { return view(sel).unlocked() ? view(sel).rank() : 0; }

    private int mask() { return view(sel).challengeMask(); }

    private boolean motifLocked(int z, int i) { return !com.wavesurvivor.horde.conquest.BannerDesign.motifOk(z, i, lv(), mask()); }

    /** « Niv. 6 », « ★2 », « Défi 1 ». */
    private static String needText(int need) {
        if (need >= 21) return WSLang.t("banner.ui.need.challenge", need - 20);
        if (need > 10) return WSLang.t("banner.ui.need.star", need - 10);
        return WSLang.t("banner.ui.lv_short", need);
    }

    private int panelY() { return top + bh + 34; }

    private int rightX() { return width - 16 - 6 * 34; }

    private void initCustom() {
        int y = height - 28, w = Math.min(96, (width - 40) / 6);
        int x = width / 2 - (6 * (w + 4)) / 2;
        boolean ok = canEdit();
        Button save = Button.builder(Component.literal((dirty[sel] ? "§e✦ " : "") + WSLang.t("banner.ui.save")), b -> {
            NetworkHandler.CHANNEL.sendToServer(new ConquestBannerPackets.SaveDesign(sel, edit()));
            dirty[sel] = false;
        }).bounds(x, y, w, 20).build();
        save.active = ok && dirty[sel];
        addRenderableWidget(save);
        Button rnd = Button.builder(Component.literal(WSLang.t("banner.ui.random")), b -> {
            edits[sel] = com.wavesurvivor.horde.conquest.BannerDesign.random(lv(), mask(), new java.util.Random());
            dirty[sel] = true;
            rebuildWidgets();
        }).bounds(x + (w + 4), y, w, 20).build();
        rnd.active = ok;
        addRenderableWidget(rnd);
        Button reset = Button.builder(Component.literal(WSLang.t("banner.ui.reset")), b -> {
            edits[sel] = com.wavesurvivor.horde.conquest.BannerDesign.defaults();
            dirty[sel] = true;
            rebuildWidgets();
        }).bounds(x + 2 * (w + 4), y, w, 20).build();
        reset.active = ok;
        addRenderableWidget(reset);
        addRenderableWidget(Button.builder(Component.literal(WSLang.t("banner.ui.copy")), b -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(edit().toCode());
            flash(WSLang.t("banner.ui.copied"));
        }).bounds(x + 3 * (w + 4), y, w, 20).build());
        Button paste = Button.builder(Component.literal(WSLang.t("banner.ui.paste")), b -> {
            com.wavesurvivor.horde.conquest.BannerDesign d = com.wavesurvivor.horde.conquest.BannerDesign.fromCode(Minecraft.getInstance().keyboardHandler.getClipboard());
            if (d == null) { flash(WSLang.t("banner.ui.code.bad")); return; }
            ConquestBanner bb = ConquestBanner.values()[sel];
            if (d.lossyAt(bb, lv(), mask())) flash(WSLang.t("banner.ui.code.partial"));
            edits[sel] = d.sanitize(bb, lv(), mask());
            dirty[sel] = true;
            rebuildWidgets();
        }).bounds(x + 4 * (w + 4), y, w, 20).build();
        paste.active = ok;
        addRenderableWidget(paste);
        addRenderableWidget(Button.builder(Component.literal(WSLang.t("conquest.banner.close")), b -> onClose()).bounds(x + 5 * (w + 4), y, w, 20).build());
        // Éclat (niveau 10)
        Button shine = Button.builder(Component.literal((edit().shine() ? "☑ " : "☐ ") + WSLang.t("banner.ui.shine")), b -> {
            com.wavesurvivor.horde.conquest.BannerDesign d = edit();
            edits[sel] = new com.wavesurvivor.horde.conquest.BannerDesign(d.motif(), d.color(), !d.shine());
            dirty[sel] = true;
            rebuildWidgets();
        }).bounds(rightX(), height - 54, 100, 16).tooltip(Tooltip.create(Component.literal(WSLang.t("banner.ui.locked", 10)))).build();
        shine.active = ok && lv() >= 10;
        addRenderableWidget(shine);
    }

    private void flash(String s) {
        flash = s;
        flashUntil = System.currentTimeMillis() + 3000;
    }

    private static String motifName(ConquestBanner b, int z, int m) {
        String id = com.wavesurvivor.horde.conquest.BannerDesign.MOTIFS[z][m];
        if (id == null) return WSLang.t("banner.ui.motif.none");
        if ("signature".equals(id)) return "★ " + WSLang.t("banner.ui.signature." + b.id);
        return WSLang.t("banner.ui." + com.wavesurvivor.horde.conquest.BannerDesign.ZONE_IDS[z] + "." + id);
    }

    private static String colorName(int c) {
        String id = com.wavesurvivor.horde.conquest.BannerDesign.COLOR_IDS[c];
        if (c == 0) return WSLang.t("banner.ui.color.trim");
        if (c <= 16) return Component.translatable("color.minecraft." + id).getString();
        if (c <= 20) return WSLang.t("banner.ui.color.metal." + id);
        return WSLang.t("banner.ui.color." + id);
    }

    private int zoneRowY(int z) { return panelY() + 14 + z * 24; }

    private int hoverZone(int mx, int my) {
        for (int z = 0; z < 7; z++) if (mx >= 14 && mx < 174 && my >= zoneRowY(z) && my < zoneRowY(z) + 22) return z;
        return -1;
    }

    private void drawCustom(GuiGraphics g, int mx, int my, float pt) {
        ConquestBanner b = ConquestBanner.values()[sel];
        com.wavesurvivor.horde.conquest.BannerDesign d = edit();
        int py = panelY(), y1 = height - 34, trim = b.trim & 0xFFFFFF;
        float t = BannerArt.time(pt);
        g.fill(10, py - 4, width - 10, y1 - 30, PANEL);
        g.renderOutline(10, py - 4, width - 20, y1 - 26 - py, GOLD);
        g.drawString(font, name(b) + (view(sel).unlocked() ? "  " + WSLang.t("conquest.banner.level", view(sel).level()) : ""), 16, py, GOLD, false);
        // Zones
        for (int z = 0; z < 7; z++) {
            int y = zoneRowY(z);
            boolean on = z == zone;
            if (on) g.fill(14, y, 174, y + 22, 0x40E9C25A);
            g.drawString(font, WSLang.t("banner.ui.zone." + com.wavesurvivor.horde.conquest.BannerDesign.ZONE_IDS[z]), 18, y + 2, on ? GOLD : 0xFFE2E6EF, false);
            g.drawString(font, font.plainSubstrByWidth(motifName(b, z, d.motif()[z]), 130), 18, y + 12, 0xFF9AA2B4, false);
            if (com.wavesurvivor.horde.conquest.BannerDesign.colored(z, d.motif()[z]) && d.motif()[z] != (z == 5 || z == 6 ? -1 : 0)) {
                int rgb = com.wavesurvivor.horde.conquest.BannerDesign.rgb(d.color()[z], trim, t);
                g.fill(160, y + 5, 170, y + 15, 0xFF000000 | rgb);
                g.renderOutline(159, y + 4, 12, 12, 0xFF101420);
            }
        }
        // Aperçu (la zone survolée clignote)
        int rx = rightX(), cx0 = 186, cw = rx - 12 - cx0;
        float s = Math.max(1f, Math.min((y1 - 36 - py) / 80f, cw / 54f));
        float bx = cx0 + (cw - 54 * s) / 2, by = py + 4;
        int hz = hoverZone(mx, my);
        BannerArt.draw(g, b, d, Math.max(1, lv()), bx, by, s, t, !view(sel).unlocked(), 1f, hz >= 0 ? hz : zone);
        if (dirty[sel]) g.drawCenteredString(font, WSLang.t("banner.ui.unsaved"), (int) (bx + 27 * s), (int) (by + 80 * s) + 2, 0xFFFFE27A);
        if (!canEdit()) g.drawCenteredString(font, "🔒 " + WSLang.t("banner.ui.locked", 3), (int) (bx + 27 * s), py + 40, 0xFFE07B7B);
        // Motifs de la zone : vignettes de l'étendard avec ce seul motif
        String[] ms = com.wavesurvivor.horde.conquest.BannerDesign.MOTIFS[zone];
        for (int i = 0; i < ms.length; i++) {
            int x = rx + (i % 6) * 34, y = py + 2 + (i / 6) * 50;
            com.wavesurvivor.horde.conquest.BannerDesign one = com.wavesurvivor.horde.conquest.BannerDesign.defaults();
            one.motif()[0] = 0;
            one.motif()[zone] = (byte) i;
            one.color()[zone] = d.color()[zone];
            boolean on = d.motif()[zone] == i, locked = !canEdit() || motifLocked(zone, i);
            g.fill(x - 1, y - 1, x + 33, y + 47, on ? 0xFFE9C25A : 0xFF2A3348);
            g.fill(x, y, x + 32, y + 46, 0xFF141A28);
            BannerArt.draw(g, b, one, Math.max(1, lv()), x + 3, y + 1, 0.5f, t, false);
            if (locked) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                g.fill(x, y, x + 32, y + 46, 0xB0101420);
                g.drawCenteredString(font, "🔒", x + 16, y + 12, 0xFFB8BECC);
                g.drawCenteredString(font, needText(com.wavesurvivor.horde.conquest.BannerDesign.MOTIF_LV[zone][i]), x + 16, y + 26, 0xFFB8BECC);
                g.pose().popPose();
            }
        }
        // Palette (masquée pour une pointe sans couleur)
        if (com.wavesurvivor.horde.conquest.BannerDesign.colored(zone, d.motif()[zone])) {
            int py2 = paletteY();
            for (int c = 0; c < com.wavesurvivor.horde.conquest.BannerDesign.COLORS; c++) {
                int[] p = swatch(c);
                int rgb = com.wavesurvivor.horde.conquest.BannerDesign.rgb(c, trim, t);
                boolean locked = !canEdit() || com.wavesurvivor.horde.conquest.BannerDesign.colorLevel(c) > lv();
                g.fill(p[0] - 1, p[1] - 1, p[0] + 15, p[1] + 15, d.color()[zone] == c ? 0xFFE9C25A : 0xFF101420);
                g.fill(p[0], p[1], p[0] + 14, p[1] + 14, 0xFF000000 | rgb);
                if (locked) g.fill(p[0], p[1], p[0] + 14, p[1] + 14, 0xB0101420);
            }
            g.drawString(font, WSLang.t("banner.ui.lv_short", 9), rx, py2 + 3 * 18 + 3, 0xFF9AA2B4, false);
            g.drawString(font, WSLang.t("banner.ui.lv_short", 10), rx + 104, py2 + 3 * 18 + 3, 0xFF9AA2B4, false);
        }
    }

    private int paletteY() { return panelY() + 2 + ((com.wavesurvivor.horde.conquest.BannerDesign.MOTIFS[zone].length + 5) / 6) * 50 + 6; }

    /** Case de la palette : 0 + 16 teintures sur 3 lignes, puis métaux (niv. 9) et irisée / braise (niv. 10). */
    private int[] swatch(int c) {
        int rx = rightX(), y = paletteY();
        if (c <= 16) return new int[]{rx + (c % 9) * 18, y + (c / 9) * 18};
        if (c <= 20) return new int[]{rx + (c - 17) * 18, y + 3 * 18 + 14};
        return new int[]{rx + 104 + (c - 21) * 18, y + 3 * 18 + 14};
    }

    private boolean customClick(double mx, double my) {
        int z = hoverZone((int) mx, (int) my);
        if (z >= 0) {
            zone = z;
            rebuildWidgets();
            return true;
        }
        if (!canEdit()) return false;
        com.wavesurvivor.horde.conquest.BannerDesign d = edit();
        int rx = rightX(), py = panelY();
        String[] ms = com.wavesurvivor.horde.conquest.BannerDesign.MOTIFS[zone];
        for (int i = 0; i < ms.length; i++) {
            int x = rx + (i % 6) * 34, y = py + 2 + (i / 6) * 50;
            if (mx >= x && mx < x + 32 && my >= y && my < y + 46) {
                if (motifLocked(zone, i)) return true;
                d.motif()[zone] = (byte) i;
                if (!com.wavesurvivor.horde.conquest.BannerDesign.colored(zone, i)) d.color()[zone] = 0;
                dirty[sel] = true;
                rebuildWidgets();
                return true;
            }
        }
        if (com.wavesurvivor.horde.conquest.BannerDesign.colored(zone, d.motif()[zone]))
            for (int c = 0; c < com.wavesurvivor.horde.conquest.BannerDesign.COLORS; c++) {
                int[] p = swatch(c);
                if (mx >= p[0] && mx < p[0] + 14 && my >= p[1] && my < p[1] + 14) {
                    if (com.wavesurvivor.horde.conquest.BannerDesign.colorLevel(c) > lv()) return true;
                    d.color()[zone] = (byte) c;
                    dirty[sel] = true;
                    rebuildWidgets();
                    return true;
                }
            }
        return false;
    }

    private void customTooltips(GuiGraphics g, int mx, int my) {
        ConquestBanner b = ConquestBanner.values()[sel];
        int rx = rightX(), py = panelY();
        String[] ms = com.wavesurvivor.horde.conquest.BannerDesign.MOTIFS[zone];
        for (int i = 0; i < ms.length; i++) {
            int x = rx + (i % 6) * 34, y = py + 2 + (i / 6) * 50;
            if (mx >= x && mx < x + 32 && my >= y && my < y + 46) {
                int need = com.wavesurvivor.horde.conquest.BannerDesign.MOTIF_LV[zone][i];
                g.renderTooltip(font, Component.literal(motifName(b, zone, i) + (motifLocked(zone, i) ? "  §c" + needText(need) : "")), mx, my);
                return;
            }
        }
        if (!com.wavesurvivor.horde.conquest.BannerDesign.colored(zone, edit().motif()[zone])) return;
        for (int c = 0; c < com.wavesurvivor.horde.conquest.BannerDesign.COLORS; c++) {
            int[] p = swatch(c);
            if (mx >= p[0] && mx < p[0] + 14 && my >= p[1] && my < p[1] + 14) {
                int need = com.wavesurvivor.horde.conquest.BannerDesign.colorLevel(c);
                g.renderTooltip(font, Component.literal(colorName(c) + (need > lv() ? "  §c" + needText(need) : "")), mx, my);
                return;
            }
        }
    }

    // ─── 2.2 — Onglet « Doctrine » ───

    private static final int[] PATH_COST = {0, 1, 3, 6};
    private String titleSel;

    private int spent(int rank, int boost) { return PATH_COST[Math.max(0, Math.min(3, rank))] + boost; }

    private void sendDoctrine(int path, int rank, int boost) {
        NetworkHandler.CHANNEL.sendToServer(new ConquestBannerPackets.Doctrine(sel, path, rank, boost, titleSel != null ? titleSel : data.title));
    }

    private int nodeX(int path) { return width / 2 + 10 + path * ((width / 2 - 28) / 3); }

    private int nodeW() { return (width / 2 - 28) / 3 - 6; }

    private int nodeY(int k) { return panelY() + 30 + (k - 1) * 26; }

    private void initDoctrine() {
        ConquestBanner b = ConquestBanner.values()[sel];
        ConquestBannerPackets.BannerView v = view(sel);
        if (titleSel == null) titleSel = data.title;
        boolean can = v.unlocked() && v.hasDoctrine() && !data.locked;
        if (v.hasDoctrine()) {
            for (int path = 0; path < 3; path++)
                for (int k = 1; k <= 3; k++) {
                    final int pp = path, kk = k;
                    boolean on = v.path() == path && v.pathRank() >= k;
                    String key = "conquest.path." + b.id + "." + path + "." + k;
                    Button n = Button.builder(Component.literal((on ? "§a✔ " : "§7" + "I".repeat(k) + " §r") + WSLang.t(key)), x -> {
                        if (v.path() == pp && v.pathRank() >= kk) sendDoctrine(kk - 1 > 0 ? pp : -1, kk - 1, v.boost());
                        else if (spent(kk, v.boost()) > v.points()) flash(WSLang.t("conquest.doctrine.no_points"));
                        else sendDoctrine(pp, kk, v.boost());
                    }).bounds(nodeX(path), nodeY(k), nodeW(), 20).tooltip(Tooltip.create(Component.literal(
                            WSLang.t(key + ".desc") + "\n\n" + WSLang.t("conquest.doctrine.cost_total", PATH_COST[k])))).build();
                    n.active = can;
                    addRenderableWidget(n);
                }
            for (int i = 1; i <= 2; i++) {
                final int ii = i;
                boolean on = v.boost() >= i;
                Button bo = Button.builder(Component.literal((on ? "§a✔ " : "") + WSLang.t("conquest.doctrine.boost_n", i)), x -> {
                    if (v.boost() >= ii) sendDoctrine(v.path(), v.pathRank(), ii - 1);
                    else if (spent(v.pathRank(), ii) > v.points()) flash(WSLang.t("conquest.doctrine.no_points"));
                    else sendDoctrine(v.path(), v.pathRank(), ii);
                }).bounds(nodeX(0) + (i - 1) * (nodeW() + 6), nodeY(3) + 40, nodeW(), 20)
                        .tooltip(Tooltip.create(Component.literal(WSLang.t("conquest.doctrine.boost_desc") + "\n\n§a" + WSLang.t("conquest.doctrine.boost_with", ii)
                        + "\n§f" + passiveAt(b, v, ii)))).build();
                bo.active = can;
                addRenderableWidget(bo);
            }
        }
        // Titre (global, toutes sources) : menu déroulant
        String cur = titleSel == null ? "" : titleSel;
        Button title = Button.builder(Component.literal(WSLang.t("conquest.doctrine.title", titleLabel(cur)) + (titleOpen ? " ▲" : " ▼")), x -> {
            titleOpen = !titleOpen;
            rebuildWidgets();
        }).bounds(16, height - 28, titleW(), 20).tooltip(Tooltip.create(Component.literal(WSLang.t("conquest.doctrine.title_tip")))).build();
        addRenderableWidget(title);
        addRenderableWidget(Button.builder(Component.literal(WSLang.t("conquest.banner.close")), x -> onClose()).bounds(width - 166, height - 28, 150, 20).build());
    }

    /** Menu déroulant des titres ouvert ? */
    private boolean titleOpen;

    private int titleW() { return Math.min(240, width / 2 - 30); }

    /** Titre coloré (« Automatique », « Aucun », ou le titre). */
    private static String titleLabel(String id) {
        if (id.isEmpty() || id.equals(com.wavesurvivor.horde.renaissance.PlayerTitles.NONE)) return "§7" + com.wavesurvivor.horde.renaissance.PlayerTitles.text(id);
        return com.wavesurvivor.horde.renaissance.PlayerTitles.color(id) + com.wavesurvivor.horde.renaissance.PlayerTitles.text(id);
    }

    /** Entrées du menu : automatique, aucun, puis chaque titre débloqué. */
    private java.util.List<String> titleEntries() {
        java.util.List<String> l = new java.util.ArrayList<>();
        l.add(com.wavesurvivor.horde.renaissance.PlayerTitles.AUTO);
        l.add(com.wavesurvivor.horde.renaissance.PlayerTitles.NONE);
        l.addAll(data.titles);
        return l;
    }

    /** Zone d'une entrée du menu (au-dessus du bouton) : {x, y, w, h}. */
    private int[] titleRow(int i, int n) {
        int h = 13, top = height - 30 - n * h;
        return new int[]{16, top + i * h, titleW(), h};
    }

    private void drawTitleMenu(GuiGraphics g, int mx, int my) {
        if (!titleOpen) return;
        java.util.List<String> l = titleEntries();
        int[] r0 = titleRow(0, l.size());
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(r0[0] - 2, r0[1] - 2, r0[0] + r0[2] + 2, height - 30, 0xF0101420);
        g.renderOutline(r0[0] - 2, r0[1] - 2, r0[2] + 4, height - 28 - r0[1], GOLD);
        String cur = titleSel == null ? "" : titleSel;
        for (int i = 0; i < l.size(); i++) {
            int[] r = titleRow(i, l.size());
            boolean hov = mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
            if (hov) g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0x40E9C25A);
            String id = l.get(i);
            g.drawString(font, (id.equals(cur) ? "§a✔ " : "   ") + titleLabel(id), r[0] + 4, r[1] + 3, 0xFFFFFFFF, false);
        }
        g.pose().popPose();
    }

    private boolean titleMenuClick(double mx, double my) {
        if (!titleOpen) return false;
        java.util.List<String> l = titleEntries();
        for (int i = 0; i < l.size(); i++) {
            int[] r = titleRow(i, l.size());
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                titleSel = l.get(i);
                titleOpen = false;
                ConquestBannerPackets.BannerView v = view(sel);
                sendDoctrine(v.path(), v.pathRank(), v.boost());
                rebuildWidgets();
                return true;
            }
        }
        boolean onButton = mx >= 16 && mx < 16 + titleW() && my >= height - 28 && my < height - 8;
        if (onButton) return false;   // le bouton referme lui-même le menu
        titleOpen = false;            // clic ailleurs : on referme sans rien faire d'autre
        rebuildWidgets();
        return true;
    }

    private void drawDoctrine(GuiGraphics g, int mx, int my) {
        ConquestBanner b = ConquestBanner.values()[sel];
        ConquestBannerPackets.BannerView v = view(sel);
        int py = panelY(), y1 = height - 34, x0 = 12, x1 = width - 12;
        g.fill(x0, py - 4, x1, y1, PANEL);
        g.renderOutline(x0, py - 4, x1 - x0, y1 - py + 4, GOLD);
        int lx = x0 + 8, colW = width / 2 - 30, y = py + 2;
        g.drawString(font, name(b) + (v.unlocked() ? "  " + BannerArt.levelText(v.rank()) : ""), lx, y, GOLD, false);
        y += 14;
        if (!v.unlocked()) {
            g.drawString(font, WSLang.t("conquest.banner.locked", WSLang.t("conquest.banner.unlock." + v.unlock())), lx, y, 0xFFE07B7B, false);
            return;
        }
        // Renommée
        int stars = Math.max(0, v.rank() - 10);
        g.drawString(font, WSLang.t("conquest.doctrine.renown") + "  §e" + "★".repeat(stars) + "§8" + "★".repeat(5 - stars), lx, y, 0xFFE2E6EF, false);
        y += 11;
        int[] sx = com.wavesurvivor.horde.conquest.ConquestProfile.STAR_XP;
        String rl;
        float f;
        if (v.level() < 10) { rl = WSLang.t("conquest.doctrine.renown_locked"); f = 0; }
        else if (stars >= 5) { rl = WSLang.t("conquest.doctrine.renown_max"); f = 1; }
        else {
            int from = stars == 0 ? com.wavesurvivor.horde.conquest.ConquestProfile.XP[9] : sx[stars - 1];
            rl = WSLang.t("conquest.doctrine.renown_next", v.xp(), sx[stars]);
            f = (v.xp() - from) / (float) Math.max(1, sx[stars] - from);
        }
        g.fill(lx, y, lx + colW, y + 4, 0xFF2A3348);
        g.fill(lx, y, lx + (int) (colW * Math.max(0, Math.min(1, f))), y + 4, GOLD);
        y += 7;
        g.drawString(font, rl, lx, y, 0xFF9AA2B4, false);
        if (mx >= lx && mx < lx + colW && my >= y - 18 && my < y + 10) {
            StringBuilder sb = new StringBuilder(WSLang.t("conquest.doctrine.renown_tip"));
            for (int i = 1; i <= 5; i++) sb.append("\n").append(i <= stars ? "§e★" : "§8★").append(i).append(" §7").append(WSLang.t("conquest.renown.reward" + i));
            hoverTip = sb.toString();
        }
        y += 14;
        int used = spent(v.pathRank(), v.boost());
        g.drawString(font, WSLang.t("conquest.doctrine.points", Math.max(0, v.points() - used), v.points()), lx, y, 0xFF9CCC65, false);
        if (mx >= lx && mx < lx + colW && my >= y && my < y + 10) hoverTip = WSLang.t("conquest.doctrine.points_tip");
        y += 16;
        // Défis
        g.drawString(font, WSLang.t("conquest.doctrine.challenges"), lx, y, GOLD, false);
        y += 12;
        if (!v.hasDoctrine()) {
            for (FormattedCharSequence line : font.split(Component.literal(WSLang.t("conquest.doctrine.soon")), colW)) {
                g.drawString(font, line, lx, y, 0xFF9AA2B4, false);
                y += 10;
            }
        } else for (int i = 0; i < 3 && i < com.wavesurvivor.horde.conquest.ConquestDoctrine.challenges(b).length; i++) {
            var ch = com.wavesurvivor.horde.conquest.ConquestDoctrine.challenges(b)[i];
            int prog = v.challenges()[i], goal = Math.max(1, v.challenges()[3 + i]);
            boolean ok = prog >= goal;
            String id = "conquest.challenge." + b.id + "." + ch.id();
            g.drawString(font, (ok ? "§a✔ " : "") + WSLang.t(id), lx, y, ok ? 0xFF9CCC65 : 0xFFE2E6EF, false);
            String pr = ok ? WSLang.t("conquest.doctrine.done") : prog + " / " + goal;
            g.drawString(font, pr, lx + colW - font.width(pr), y, 0xFF9AA2B4, false);
            g.fill(lx, y + 10, lx + colW, y + 12, 0xFF2A3348);
            g.fill(lx, y + 10, lx + (int) (colW * Math.min(1f, prog / (float) goal)), y + 12, ok ? 0xFF9CCC65 : 0xFF5CB8FF);
            if (mx >= lx && mx < lx + colW && my >= y && my < y + 13)
                hoverTip = WSLang.t(id + ".desc", goal) + "\n§7" + WSLang.t("conquest.doctrine.challenge_reward", ch.xp(), needMotif(i));
            y += 17;
        }
        // Voies
        int rx = nodeX(0);
        g.drawString(font, WSLang.t("conquest.doctrine.paths"), rx, py + 2, GOLD, false);
        if (!v.hasDoctrine()) return;
        for (int p = 0; p < 3; p++) {
            boolean act = v.path() == p && v.pathRank() > 0;
            String k = "conquest.path." + b.id + "." + p;
            g.drawString(font, (act ? "§a" : "§f") + WSLang.t(k), nodeX(p), py + 14, 0xFFFFFFFF, false);
            String role = WSLang.t(k + ".role");
            g.drawString(font, role, nodeX(p) + nodeW() - font.width(role), py + 14, 0xFF9AA2B4, false);
        }
        g.drawString(font, WSLang.t("conquest.doctrine.boost") + "  §7" + WSLang.t("conquest.doctrine.boost_short"), rx, nodeY(3) + 28, GOLD, false);
        if (data.locked) g.drawString(font, WSLang.t("conquest.doctrine.locked_note"), rx, nodeY(3) + 66, 0xFFE07B7B, false);
        else g.drawString(font, WSLang.t("conquest.doctrine.free_note"), rx, nodeY(3) + 66, 0xFF6A7080, false);
    }


    /** Motif débloqué par le défi i (chef « Couronne », coins « Écus », flancs « Croix »). */
    private static String needMotif(int i) {
        return switch (i) {
            case 0 -> WSLang.t("banner.ui.flanks.crosses");
            case 1 -> WSLang.t("banner.ui.corners.shields");
            default -> WSLang.t("banner.ui.chef.crown");
        };
    }

    /** Infobulle de l'onglet Doctrine (calculée pendant le dessin). */
    private String hoverTip;
}
