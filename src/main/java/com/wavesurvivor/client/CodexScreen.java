package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CODEX : guide des mécaniques du mod (/ws codex ou bouton « Codex » de l'autel).
 * 2.2 — Style « Atlas sombre » : cadre doré, en-tête avec recherche intégrée, ◀ ▶ et ✕ ; sommaire en 7 chapitres repliables avec une
 * icône d'objet par page ; titres en Cinzel. Le texte de chaque page (wslang codex.<id>.body) est lu en blocs : sous-titres « §6§l »,
 * puces « • », [tip], [warn], [row]Gauche|Droite, [img:texture], [widget:banners], [widget:levels], et en ligne [key:X], [cmd:/…],
 * [item:id] (les mots « §e/… » deviennent des pastilles de commande). Les listes (rôles, présages, mutateurs…) réutilisent les
 * descriptions du jeu, donc restent à jour.
 */
@OnlyIn(Dist.CLIENT)
public class CodexScreen extends Screen {

    /** Chapitres : {id, icône, pages…}. L'ordre des pages suit celui des chapitres. */
    private static final String[][] CHAPTERS = {
            {"basics", "minecraft:book", "start", "blessings", "difficulty", "daily", "interface", "stats"},
            {"modes", "minecraft:iron_sword", "modecards", "classic", "frost", "desert", "breaches", "boss", "bossrush", "endless", "invasion", "hearth"},
            {"rift", "wavesurvivor:rift_shard", "rift", "rift_creatures", "rift_islets"},
            {"conquest", "wavesurvivor:conquest_seal", "conquest", "conquest_banners", "conquest_doctrine", "conquest_secrets", "conquest_items"},
            {"kingdom", "minecraft:golden_helmet", "kingdom", "objectives", "treasury", "monolith", "defenses", "workshop", "tools", "roles", "vocations", "alchemy", "omens"},
            {"items", "wavesurvivor:grace_fragment", "relics", "pouch", "vestige", "shrine", "crafting", "renaissance"},
            {"world", "minecraft:filled_map", "arenas", "ruins", "editor"}};

    static final String[] PAGES;
    private static final int[] CHAPTER_OF;
    static {
        List<String> p = new ArrayList<>();
        for (String[] c : CHAPTERS) for (int i = 2; i < c.length; i++) p.add(c[i]);
        PAGES = p.toArray(new String[0]);
        CHAPTER_OF = new int[PAGES.length];
        int k = 0;
        for (int c = 0; c < CHAPTERS.length; c++) for (int i = 2; i < CHAPTERS[c].length; i++) CHAPTER_OF[k++] = c;
    }

    private static final Map<String, String> PAGE_ICON = new HashMap<>();
    static {
        String[] m = {"start", "minecraft:book", "classic", "minecraft:iron_sword", "frost", "minecraft:snowball", "desert", "minecraft:sand",
                "breaches", "wavesurvivor:eclat_breche", "blessings", "wavesurvivor:grace_shard", "difficulty", "minecraft:skeleton_skull",
                "daily", "minecraft:clock", "boss", "minecraft:wither_skeleton_skull", "bossrush", "minecraft:dragon_head", "endless", "minecraft:ender_pearl",
                "invasion", "minecraft:bell", "hearth", "wavesurvivor:hearth_core", "rift", "wavesurvivor:rift_shard", "rift_creatures", "minecraft:phantom_membrane", "rift_islets", "minecraft:end_stone",
                "conquest", "wavesurvivor:conquest_seal", "conquest_banners", "wavesurvivor:conquest_rally_banner", "conquest_doctrine", "minecraft:nether_star",
                "conquest_secrets", "wavesurvivor:conquest_guardian_key", "conquest_items", "wavesurvivor:acid_grenade", "kingdom", "minecraft:golden_helmet",
                "objectives", "minecraft:writable_book", "treasury", "minecraft:emerald", "monolith", "minecraft:lodestone", "defenses", "minecraft:shield",
                "workshop", "minecraft:smithing_table", "tools", "minecraft:iron_pickaxe", "roles", "minecraft:armor_stand", "vocations", "minecraft:enchanted_book",
                "alchemy", "minecraft:brewing_stand", "omens", "minecraft:ender_eye", "relics", "wavesurvivor:anneau_ancrage", "pouch", "wavesurvivor:key_pouch",
                "vestige", "wavesurvivor:vestige_compass", "shrine", "wavesurvivor:seraph_shrine", "crafting", "minecraft:crafting_table", "arenas", "minecraft:target",
                "ruins", "minecraft:cracked_stone_bricks", "renaissance", "minecraft:experience_bottle", "stats", "minecraft:spyglass", "interface", "minecraft:compass",
                "editor", "minecraft:feather", "modecards", "minecraft:knowledge_book"};
        for (int i = 0; i + 1 < m.length; i += 2) PAGE_ICON.put(m[i], m[i + 1]);
    }

    private static final String[] WORKSHOP_SPECS = {"forge", "armory", "enchant"};
    private static final String[] HERITAGE_BRANCHES = {"survivor", "merchant", "lord"};
    private static final String[] DIFFICULTIES = {"easy", "normal", "hard", "nightmare"};
    private static final String[] MUTATORS = {"frenzy", "armored", "swarm", "volatile", "venomous", "fragile", "hungry",
            "one_life", "enraged", "escort", "eternal_night", "unstable", "glass_monolith", "brutes", "runts"};
    private static final String[] AFFIXES = {"vampiric", "armored", "summoner", "swift", "reflector", "volatile", "glacial",
            "infernal", "stormcaller", "blinking", "regenerating", "berserker", "magnetic", "toxic"};
    private static final String[][] DEFENSES = {
            {"kingdom_archer_tower", "archer"}, {"kingdom_mage_tower", "mage"}, {"kingdom_repair_shrine", "shrine"},
            {"kingdom_barracks", "barracks"}, {"kingdom_collector", "collector"}};
    private static final String[][] TRAPS = {
            {"kingdom_trap_spikes", "spikes"}, {"kingdom_trap_fire", "fire"}, {"kingdom_trap_frost", "frost"},
            {"kingdom_trap_explosive", "explosive"}, {"kingdom_trap_snare", "snare"}};
    private static final String[] ROLES = {"arcanist", "miner", "builder", "commander", "quartermaster",
            "alchemist", "bounty_hunter", "augur", "scavenger"};
    private static final String[] FLASKS = {"frost", "fire", "heal", "storm", "bastion"};
    private static final String[] OMENS = {"tide", "bounty", "slumber", "frenzy", "iron_rain", "drowsy",
            "royal_hunt", "fair_winds", "blood_moon", "offering"};

    /** Dernière page consultée (gardée pendant la session). */
    private static int lastPage = 0;
    /** Ouvrir avec le curseur dans la recherche (onglet Codex du Carnet). */
    private boolean focusSearch;

    private final Screen parent;
    private int page;
    private int openChapter;
    private int scroll = 0, sideScroll = 0;
    private int L, T, W, H;
    private EditBox search;
    private String query = "";
    private List<CodexSearch.Hit> hits = new ArrayList<>();
    private List<Block> blocks = new ArrayList<>();
    private int contentH;

    public CodexScreen(Screen parent) {
        super(Component.literal(WSLang.t("codex.title")));
        this.parent = parent;
        this.page = Math.max(0, Math.min(PAGES.length - 1, lastPage));
        this.openChapter = CHAPTER_OF[page];
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreen(new CodexScreen(parent));
    }

    /** Ouvre le Codex directement sur la page « id » (ex. depuis le Carnet du Survivant). */
    public static void openAt(Screen parent, String id) {
        for (int i = 0; i < PAGES.length; i++) if (PAGES[i].equals(id)) lastPage = i;
        Minecraft.getInstance().setScreen(new CodexScreen(parent));
    }

    /** 2.2 — Ouvre le Codex avec le curseur dans le champ de recherche. */
    public static void openSearch(Screen parent) {
        CodexScreen s = new CodexScreen(parent);
        s.focusSearch = true;
        Minecraft.getInstance().setScreen(s);
    }

    // ─── Mise en page ───

    private int SX() { return L + 8; }
    private static final int SW = 150;
    private int CX() { return SX() + SW + 10; }
    private int CW() { return L + W - CX() - 14; }
    private int bodyTop() { return T + 66; }
    private int bodyBottom() { return T + H - 10; }

    @Override
    protected void init() {
        clearWidgets();
        // 2.2 : tout le Codex est dessiné 10 % plus grand (échelle S, coordonnées « virtuelles » = écran / S)
        S = Math.max(1f, Math.min(1.1f, Math.min(width / 584f, height / 348f)));
        int vw = Math.round(width / S), vh = Math.round(height / S);
        W = Math.min(568, vw - 16);
        H = Math.min(332, vh - 16);
        L = (vw - W) / 2;
        T = (vh - H) / 2;
        int sx = L + 170, sw = Math.min(190, W - 170 - 84);
        search = new EditBox(font, sx + 17, T + 12, sw - 20, 10, Component.literal(WSLang.t("codex.search.hint")));
        search.setBordered(false);
        search.setMaxLength(60);
        search.setHint(Component.literal("§8" + WSLang.t("codex.search.hint")));
        search.setValue(query);
        search.setResponder(s -> { query = s; scroll = 0; hits = CodexSearch.run(s); });
        addRenderableWidget(search);
        if (focusSearch) {
            setInitialFocus(search);
            focusSearch = false;
        }
        kingdomButtons();
        rebuild();
    }

    private final List<Button> kingdomButtons = new ArrayList<>();

    /** 2.1 — Page « Mode Kingdom » : écran du cycle et « Revoir le tuto ». */
    private void kingdomButtons() {
        for (Button b : kingdomButtons) removeWidget(b);
        kingdomButtons.clear();
        if (!"kingdom".equals(PAGES[page]) || searching()) return;
        int bw = 92, bx = CX() + CW() - bw * 2 - 4;
        kingdomButtons.add(addRenderableWidget(Button.builder(Component.literal(WSLang.t("kingdom.tuto.codex_cycle")),
                b -> Minecraft.getInstance().setScreen(new KingdomCycleScreen(this))).bounds(bx, T + 32, bw, 12).build()));
        kingdomButtons.add(addRenderableWidget(Button.builder(Component.literal(WSLang.t("kingdom.tuto.codex_reset")),
                b -> { com.wavesurvivor.network.NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.KingdomTutoPackets.Action("reset")); b.active = false; })
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(WSLang.t("kingdom.tuto.codex_reset_tip"))))
                .bounds(bx + bw + 4, T + 32, bw, 12).build()));
    }

    private boolean searching() { return query.trim().length() >= 2; }

    private void goTo(int p) {
        page = lastPage = Math.floorMod(p, PAGES.length);
        openChapter = CHAPTER_OF[page];
        scroll = 0;
        kingdomButtons();
        rebuild();
        ensureSideVisible();
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 1.0F));
    }

    private void rebuild() {
        blocks = layout(content(PAGES[page]), CW());
        contentH = 0;
        for (Block b : blocks) contentH += b.h;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private int maxScroll() {
        int view = bodyBottom() - bodyTop();
        return Math.max(0, (searching() ? hits.size() * 26 : contentH) - view);
    }

    // ─── Contenu (texte du Codex + listes générées) ───

    /** Paragraphes de la page : texte du codex (lignes séparées par \n) + listes générées. */
    static List<String> content(String id) {
        List<String> out = new ArrayList<>();
        body(out, "codex." + id + ".body");
        switch (id) {
            case "difficulty" -> {
                section(out, "codex.sec.difficulties");
                for (String d : DIFFICULTIES) entry(out, "§f" + WSLang.t("difficulty." + d), WSLang.t("difficulty." + d + ".desc"));
                section(out, "codex.sec.mutators");
                out.add("§7" + WSLang.t("mutator.subtitle"));
                for (String m : MUTATORS) entry(out, "§d" + WSLang.t("mutator." + m), WSLang.t("mutator." + m + ".desc"));
            }
            case "daily" -> {
                var plan = com.wavesurvivor.horde.daily.DailyChallenge.today();
                section(out, "codex.sec.today");
                out.add("§7" + plan.date() + " (UTC)");
                out.add("§e• " + WSLang.t("daily.tip.diff", plan.difficulty().color + WSLang.t("difficulty." + plan.difficulty().id)));
                for (com.wavesurvivor.horde.mutator.Mutator m : plan.mutators())
                    entry(out, "§d" + WSLang.t("mutator." + m.id), WSLang.t("mutator." + m.id + ".desc"));
            }
            case "boss" -> {
                section(out, "codex.sec.affixes");
                for (String a : AFFIXES) entry(out, WSLang.t("boss.affix." + a), WSLang.t("boss.affix." + a + ".desc"));
            }
            case "defenses" -> {
                section(out, "codex.sec.defenses");
                for (String[] d : DEFENSES) entry(out, "§f" + block(d[0]), WSLang.t("kingdom.defense.desc." + d[1]));
                out.add("§8" + strip(WSLang.t("kingdom.defense.hint")));
                section(out, "codex.sec.walls");
                entry(out, "§f" + block("kingdom_rampart"), WSLang.t("kingdom.rampart.desc"));
                entry(out, "§f" + block("kingdom_gate_part"), WSLang.t("codex.gate.desc"));
                entry(out, WSLang.t("kingdom.charge.name"), WSLang.t("kingdom.charge.tooltip"));
                section(out, "codex.sec.traps");
                for (String[] t : TRAPS) entry(out, "§f" + block(t[0]), WSLang.t("kingdom.trap.desc." + t[1]));
                out.add("§8" + strip(WSLang.t("kingdom.trap.hint")));
            }
            case "relics" -> {
                section(out, "codex.sec.sets");
                body(out, "codex.sets.hint");
                for (com.wavesurvivor.item.RelicSets.Family f : com.wavesurvivor.item.RelicSets.Family.values()) {
                    StringBuilder names = new StringBuilder();
                    for (net.minecraft.world.item.Item it : f.items()) {
                        if (names.length() > 0) names.append(", ");
                        names.append(Component.translatable(it.getDescriptionId()).getString());
                    }
                    out.add("");
                    out.add("§e• " + WSLang.t("set." + f.id));
                    out.add("§8" + names);
                    for (int t = 2; t <= f.max; t++) out.add("§7  " + t + " : " + WSLang.t("set." + f.id + "." + t));
                }
            }
            case "renaissance" -> {
                for (String b : HERITAGE_BRANCHES) {
                    out.add("");
                    out.add("§e• " + WSLang.t("heritage." + b));
                    for (int n = 1; n <= com.wavesurvivor.horde.renaissance.Heritage.MAX_NODE; n++) out.add("§7  " + n + ". " + WSLang.t("heritage." + b + "." + n));
                }
                out.add("");
                body(out, "codex.renaissance.tail");
                for (int r = 1; r <= 5; r++) out.add("§7  " + r + " · §f" + WSLang.t("heritage.title." + r));
            }
            case "workshop" -> {
                section(out, "codex.sec.specs");
                for (String v : WORKSHOP_SPECS) entry(out, "§f" + WSLang.t("kingdom.variant." + v), WSLang.t("kingdom.variant.desc." + v));
            }
            case "roles" -> { for (String r : ROLES) multi(out, WSLang.t("kingdom.role." + r + ".desc")); }
            case "alchemy" -> { for (String f : FLASKS) multi(out, WSLang.t("kingdom.alchemy.desc." + f)); }
            case "omens" -> { for (String o : OMENS) multi(out, WSLang.t("kingdom.omen." + o + ".desc")); }
            default -> {}
        }
        return out;
    }

    private static String block(String id) { return Component.translatable("block.wavesurvivor." + id).getString(); }

    private static String strip(String s) { return s.replaceAll("§.", ""); }

    private static void body(List<String> out, String key) {
        String t = WSLang.t(key);
        if (t.equals(key)) return;
        for (String l : t.split("\n", -1)) out.add(l);
    }

    private static void section(List<String> out, String key) {
        out.add("");
        out.add("§6§l" + WSLang.t(key));
    }

    private static void entry(List<String> out, String name, String desc) {
        out.add("§e• " + name);
        out.add("§7" + desc.replace("|", " "));
    }

    /** Description « Nom|ligne|ligne » (rôles, fioles, présages) : nom en titre, une ligne par segment. */
    private static void multi(List<String> out, String desc) {
        String[] parts = desc.split("\\||\n");
        out.add("");
        out.add("§e• §l" + parts[0]);
        for (int i = 1; i < parts.length; i++) out.add("  " + parts[i]);
    }

    /** Nom court d'une page dans le sommaire (clé codex.<id>.short, sinon le titre sans « de la Conquête »). */
    private static String shortName(String id) {
        String k = "codex." + id + ".short", s = WSLang.t(k);
        if (!s.equals(k)) return s;
        return WSLang.t("codex." + id).replace(" de la Conquête", "").trim();
    }

    // ─── Blocs ───

    private abstract static class Block {
        int h;
        abstract void draw(GuiGraphics g, int x, int y, int mx, int my);
    }

    /** Morceau d'une ligne : texte (codes § inclus), touche, objet ou commande. */
    private record Piece(int kind, String text, ItemStack stack, int w, boolean glue) {}

    private static final Pattern TOKEN = Pattern.compile("\\[(key|item|cmd):([^\\]]+)\\]");

    private List<List<Piece>> wrap(String para, int width) {
        para = para.replaceAll("§e(/[^§\\[]*?)\\s*(?=§|$)", "[cmd:$1]");   // « §e/ws … » → pastille de commande
        List<Piece> pieces = new ArrayList<>();
        String fmt = "";
        boolean space = true;   // un blanc précède-t-il la position courante ?
        Matcher m = TOKEN.matcher(para);
        int at = 0;
        while (true) {
            boolean found = m.find();
            String txt = para.substring(at, found ? m.start() : para.length());
            StringBuilder word = new StringBuilder();
            String wordFmt = fmt;
            boolean wordGlue = false;
            for (int i = 0; i < txt.length(); i++) {
                char c = txt.charAt(i);
                if (c == '§' && i + 1 < txt.length()) {
                    char code = Character.toLowerCase(txt.charAt(++i));
                    if ("0123456789abcdef".indexOf(code) >= 0) fmt = "§" + code;
                    else if (code == 'r') fmt = "";
                    else fmt += "§" + code;
                    if (word.length() > 0) word.append('§').append(code);
                    continue;
                }
                if (c == ' ') {
                    if (word.length() > 0) { pieces.add(textPiece(wordFmt + word, wordGlue)); word.setLength(0); }
                    space = true;
                    continue;
                }
                if (word.length() == 0) {
                    wordFmt = fmt;
                    wordGlue = !space && !pieces.isEmpty();
                    space = false;
                }
                word.append(c);
            }
            if (word.length() > 0) pieces.add(textPiece(wordFmt + word, wordGlue));
            if (!found) break;
            boolean glue = !space && !pieces.isEmpty();
            String kind = m.group(1), val = m.group(2);
            switch (kind) {
                case "key" -> pieces.add(new Piece(1, val, null, Math.max(10, font.width(val) + 4), glue));
                case "item" -> pieces.add(new Piece(2, val, UiKit.stack(val.trim()), 10, glue));
                default -> pieces.add(new Piece(3, val, null, font.width(val) + 6, glue));
            }
            space = false;
            at = m.end();
        }
        List<List<Piece>> lines = new ArrayList<>();
        List<Piece> cur = new ArrayList<>();
        int x = 0, sp = font.width(" ");
        for (Piece p : pieces) {
            int add = (cur.isEmpty() || p.glue() ? 0 : sp) + p.w();
            if (!cur.isEmpty() && x + add > width) {
                lines.add(cur);
                cur = new ArrayList<>();
                x = 0;
                add = p.w();
            }
            cur.add(p);
            x += add;
        }
        if (!cur.isEmpty() || lines.isEmpty()) lines.add(cur);
        return lines;
    }

    private Piece textPiece(String s, boolean glue) { return new Piece(0, s, null, font.width(s), glue); }

    /** Dessine une ligne de morceaux ; couleur par défaut {@code base} (texte sans code). */
    private int drawLine(GuiGraphics g, List<Piece> line, int x, int y, int base) {
        int sp = font.width(" "), cx = x;
        for (int i = 0; i < line.size(); i++) {
            Piece p = line.get(i);
            if (i > 0 && !p.glue()) cx += sp;
            switch (p.kind()) {
                case 0 -> g.drawString(font, p.text(), cx, y, base, false);
                case 1 -> {
                    g.fill(cx, y - 1, cx + p.w(), y + 9, 0xFF3C4050);
                    g.renderOutline(cx, y - 1, p.w(), 10, 0xFFC8C8D2);
                    g.fill(cx + 1, y + 7, cx + p.w() - 1, y + 8, 0xFF1E2028);
                    g.drawString(font, p.text(), cx + (p.w() - font.width(p.text())) / 2 + 1, y, 0xFFFFFFFF, false);
                }
                case 2 -> UiKit.item(g, p.stack(), cx, y - 1, 9);
                default -> {
                    g.fill(cx, y - 1, cx + p.w(), y + 9, 0xFF1A1E2C);
                    g.renderOutline(cx, y - 1, p.w(), 10, 0xFF4A5068);
                    g.drawString(font, "§e" + p.text(), cx + 3, y, 0xFFFFFFFF, false);
                }
            }
            cx += p.w();
        }
        return cx - x;
    }

    private static final int BASE = 0xFFBFC3CF;

    private List<Block> layout(List<String> raw, int cw) {
        List<Block> out = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            String line = raw.get(i);
            String bare = line.replaceAll("^(§.)+", "");
            if (line.isBlank()) { out.add(spacer(5)); continue; }
            if (line.startsWith("[row]")) {
                List<String[]> rows = new ArrayList<>();
                while (i < raw.size() && raw.get(i).startsWith("[row]")) {
                    String r = raw.get(i).substring(5);
                    int bar = r.lastIndexOf('|');
                    rows.add(bar < 0 ? new String[]{r, ""} : new String[]{r.substring(0, bar), r.substring(bar + 1)});
                    i++;
                }
                i--;
                out.add(table(rows, cw));
                continue;
            }
            if (line.startsWith("[tip]") || line.startsWith("[warn]")) { out.add(callout(line.startsWith("[tip]"), line.substring(line.indexOf(']') + 1), cw)); continue; }
            if (line.startsWith("[img:")) { out.add(image(line.substring(5, line.indexOf(']')), cw)); continue; }
            if (line.startsWith("[widget:banners]")) { out.add(banners(cw)); continue; }
            if (line.startsWith("[widget:levels]")) { out.add(levels(cw)); continue; }
            if (line.startsWith("[widget:modecards]")) { out.add(modeCards(cw)); continue; }
            if (line.startsWith("§6§l")) { out.add(subtitle(line.substring(4).replaceAll("§.", ""))); continue; }
            if (bare.startsWith("• ")) {
                String prefix = line.substring(0, line.length() - bare.length());
                out.add(para(prefix + bare.substring(2), cw, 8, true));
                continue;
            }
            int indent = 0;
            if (bare.startsWith("  ")) indent = 8;
            out.add(para(line, cw, indent, false));
        }
        out.add(spacer(6));
        return out;
    }

    private Block spacer(int h) {
        Block b = new Block() { @Override void draw(GuiGraphics g, int x, int y, int mx, int my) {} };
        b.h = h;
        return b;
    }

    private Block subtitle(String text) {
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) { UiKit.cz(g, font, text, x, y + 6, 12.5f, UiKit.GOLD, false); }
        };
        b.h = 21;
        return b;
    }

    private Block para(String text, int cw, int indent, boolean bullet) {
        List<List<Piece>> lines = wrap(text.replaceAll("^\\s+", ""), cw - indent);
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) {
                if (bullet) UiKit.diamond(g, x + 2, y + 3, 2, UiKit.GOLD);
                for (int k = 0; k < lines.size(); k++) drawLine(g, lines.get(k), x + indent, y + k * 10, BASE);
            }
        };
        b.h = lines.size() * 10 + 1;
        return b;
    }

    private Block callout(boolean tip, String text, int cw) {
        List<List<Piece>> lines = wrap(text, cw - 14);
        int fill = tip ? 0xFF0E2828 : 0xFF2A1212, edge = tip ? 0xFF288C82 : 0xFF8C3A2E, bar = tip ? 0xFF40D6C8 : 0xFFE0604A;
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) {
                int h = this.h - 4;
                g.fill(x, y, x + cw, y + h, fill);
                g.renderOutline(x, y, cw, h, edge);
                g.fill(x, y, x + 2, y + h, bar);
                g.drawString(font, (tip ? "§b" : "§c") + WSLang.t(tip ? "codex.tip" : "codex.warn"), x + 8, y + 3, 0xFFFFFFFF, false);
                for (int k = 0; k < lines.size(); k++) drawLine(g, lines.get(k), x + 8, y + 13 + k * 10, BASE);
            }
        };
        b.h = 13 + lines.size() * 10 + 3 + 4;
        return b;
    }

    private Block table(List<String[]> rows, int cw) {
        boolean two = rows.size() >= 6;
        int per = two ? (rows.size() + 1) / 2 : rows.size(), colw = two ? cw / 2 : cw;
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) {
                for (int i = 0; i < rows.size(); i++) {
                    int cx = x + (i / per) * colw, cy = y + (i % per) * 13, w = colw - (two ? 4 : 0);
                    g.fill(cx, cy, cx + w, cy + 11, (i % 2 == 0) ? 0xFF161A2A : 0xFF121522);
                    List<List<Piece>> left = wrap(rows.get(i)[0], w - 8);
                    drawLine(g, left.get(0), cx + 2, cy + 2, 0xFFFFFFFF);
                    String right = rows.get(i)[1];
                    List<List<Piece>> rl = wrap(right, w);
                    int rw = 0, sp = font.width(" ");
                    for (int k = 0; k < rl.get(0).size(); k++) rw += rl.get(0).get(k).w() + (k > 0 && !rl.get(0).get(k).glue() ? sp : 0);
                    drawLine(g, rl.get(0), cx + w - 4 - rw, cy + 2, 0xFFA0A6B8);
                }
            }
        };
        b.h = per * 13 + 4;
        return b;
    }

    private static final Map<String, int[]> IMG_SIZE = new HashMap<>();

    private Block image(String path, int cw) {
        ResourceLocation rl = ResourceLocation.tryParse(path.trim());
        int[] sz = rl == null ? null : IMG_SIZE.computeIfAbsent(path, k -> {
            try (var in = Minecraft.getInstance().getResourceManager().open(rl); var img = com.mojang.blaze3d.platform.NativeImage.read(in)) {
                return new int[]{img.getWidth(), img.getHeight()};
            } catch (Exception e) {
                return new int[]{0, 0};
            }
        });
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) {
                if (sz == null || sz[0] <= 0) return;
                int h = this.h - 4;
                g.blit(rl, x, y, cw, h, 0, 0, sz[0], sz[1], sz[0], sz[1]);
            }
        };
        b.h = sz == null || sz[0] <= 0 ? 0 : Math.round(cw * sz[1] / (float) sz[0]) + 4;
        return b;
    }

    private Block banners(int cw) {
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) {
                g.fillGradient(x, y, x + cw, y + 64, 0xFF141828, 0xFF1E1E30);
                g.renderOutline(x, y, cw, 64, 0xFF282E42);
                var all = com.wavesurvivor.horde.conquest.ConquestBanner.values();
                float slot = cw / (float) all.length, t = BannerArt.time(0);
                var open = ConquestBannerScreen.last;
                for (int i = 0; i < all.length; i++) {
                    float bx = x + slot * i + slot / 2;
                    com.wavesurvivor.horde.conquest.BannerDesign d = null;
                    int lv = 1;
                    if (open != null) for (var v : open.banners) if (v.id() == i && v.unlocked()) { d = v.design(); lv = v.rank(); }
                    float s = Math.min(0.58f, (slot - 4) / 54f);
                    BannerArt.draw(g, all[i], d, lv, bx - 27 * s, y + 3, s, t, false);
                    UiKit.czCenter(g, font, WSLang.t("conquest.banner." + all[i].id).toUpperCase(java.util.Locale.ROOT), bx, y + 53, 7f, i < 3 ? UiKit.INK : UiKit.MUTED, false);
                }
            }
        };
        b.h = 70;
        return b;
    }

    // ─── 2.3 — Fiches des modes : une ligne par horde (config reçue du serveur), clic = fiche « Le mode » ───

    /** Zones cliquables posées pendant le dessin (coordonnées virtuelles), vidées à chaque image. */
    private final List<Object[]> clicks = new ArrayList<>();

    private Block modeCards(int cw) {
        var cfg = ClientConfigCache.get();
        List<com.wavesurvivor.config.model.HordeConfigMultiData> hs = new ArrayList<>();
        if (cfg != null && cfg.hordeConfigMulti != null) for (var h : cfg.hordeConfigMulti) if (h != null && h.hordeName != null) hs.add(h);
        String[] order = {"waves", "invasion", "kingdom", "rift", "conquest"};
        hs.sort(java.util.Comparator.comparingInt((com.wavesurvivor.config.model.HordeConfigMultiData h) ->
                java.util.Arrays.asList(order).indexOf(com.wavesurvivor.horde.info.ModeInfoBuilder.mode(h)))
                .thenComparing(h -> WSLang.t(h.hordeName)));
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) {
                if (hs.isEmpty()) {
                    g.drawString(font, "§7" + WSLang.t("info.codex.none"), x + 4, y + 4, 0xFFFFFFFF, false);
                    return;
                }
                for (int k = 0; k < hs.size(); k++) {
                    var h = hs.get(k);
                    String mode = com.wavesurvivor.horde.info.ModeInfoBuilder.mode(h);
                    int ry = y + k * 16;
                    boolean hover = mx >= x && mx < x + cw && my >= ry && my < ry + 15 && my >= bodyTop() && my < bodyBottom();
                    g.fill(x, ry, x + cw, ry + 15, hover ? 0x40FFFFFF : 0x18FFFFFF);
                    g.fill(x, ry, x + 2, ry + 15, ModeInfoPanel.accent(mode));
                    g.drawString(font, "§f" + WSLang.t(h.hordeName), x + 8, ry + 4, 0xFFFFFFFF, false);
                    String right = "§7" + WSLang.t("info.mode." + mode);
                    int st = h.configData != null ? h.configData.stars : 0;
                    if (st > 0) {
                        StringBuilder s = new StringBuilder(" ");
                        for (int i = 1; i <= 5; i++) s.append(i <= st ? "§6★" : "§8☆");
                        right += s;
                    }
                    g.drawString(font, right, x + cw - 6 - font.width(right), ry + 4, 0xFFFFFFFF, false);
                    String name = h.hordeName;
                    clicks.add(new Object[]{x, ry, cw, 15, (Runnable) () -> ModeInfoScreen.open(name, CodexScreen.this)});
                }
            }
        };
        b.h = Math.max(16, hs.size() * 16);
        return b;
    }

    private static final String[] LV_KIND = {"kit", "kit", "trait", "passive", "kit", "trait", "silver", "passive", "trait", "mastery"};

    private Block levels(int cw) {
        Block b = new Block() {
            @Override
            void draw(GuiGraphics g, int x, int y, int mx, int my) {
                float step = (cw - 32) / 9f;
                g.fill(x + 16, y + 6, x + cw - 16, y + 7, 0xFF464C62);
                for (int i = 0; i < 10; i++) {
                    int nx = Math.round(x + 16 + step * i);
                    int col = i == 0 ? 0xFF6E7488 : switch (LV_KIND[i]) {
                        case "trait" -> 0xFF40D6C8;
                        case "passive" -> 0xFF78C85A;
                        case "kit" -> 0xFFC8A050;
                        case "silver" -> 0xFFC3CBD9;
                        default -> UiKit.GOLD;
                    };
                    g.fill(nx - 6, y, nx + 7, y + 13, 0xFF0E111C);
                    g.renderOutline(nx - 6, y, 13, 13, col);
                    String n = String.valueOf(i + 1);
                    g.drawString(font, n, nx - font.width(n) / 2 + 1, y + 3, col, false);
                    String lab = WSLang.t("codex.lvl." + LV_KIND[i]);
                    g.drawString(font, "§7" + lab, nx - font.width(lab) / 2, y + 16, 0xFFFFFFFF, false);
                }
            }
        };
        b.h = 30;
        return b;
    }

    // ─── Sommaire ───

    /** Lignes du sommaire : {type (0 chapitre, 1 page), index, y relatif}. */
    private List<int[]> sideRows() {
        List<int[]> out = new ArrayList<>();
        int y = 0, k = 0;
        for (int c = 0; c < CHAPTERS.length; c++) {
            out.add(new int[]{0, c, y});
            y += 18;
            int n = CHAPTERS[c].length - 2;
            if (c == openChapter) {
                for (int i = 0; i < n; i++) { out.add(new int[]{1, k + i, y}); y += 14; }
                y += 3;
            }
            k += n;
        }
        out.add(new int[]{2, 0, y});
        return out;
    }

    private int sideTop() { return T + 36; }
    private int sideBottom() { return T + H - 10; }

    private int sideHeight() { List<int[]> r = sideRows(); return r.get(r.size() - 1)[2]; }

    private void ensureSideVisible() {
        for (int[] r : sideRows())
            if (r[0] == 1 && r[1] == page) {
                int view = sideBottom() - sideTop();
                if (r[2] - sideScroll < 0) sideScroll = r[2];
                else if (r[2] + 14 - sideScroll > view) sideScroll = r[2] + 14 - view;
            }
        sideScroll = Math.max(0, Math.min(sideScroll, Math.max(0, sideHeight() - (sideBottom() - sideTop()))));
    }

    // ─── Interaction ───

    /** Échelle d'affichage du Codex (1,1 si l'écran le permet). */
    private float S = 1f;

    /** Ciseaux en coordonnées virtuelles (GuiGraphics les attend en coordonnées d'écran). */
    private void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.enableScissor(Math.round(x0 * S), Math.round(y0 * S), Math.round(x1 * S), Math.round(y1 * S));
    }

    @Override
    public boolean mouseReleased(double mx, double my, int btn) { return super.mouseReleased(mx / S, my / S, btn); }

    @Override
    public boolean mouseDragged(double mx, double my, int btn, double dx, double dy) { return super.mouseDragged(mx / S, my / S, btn, dx / S, dy / S); }

    @Override
    public boolean mouseClicked(double rmx, double rmy, int btn) {
        double mx = rmx / S, my = rmy / S;
        if (super.mouseClicked(mx, my, btn)) return true;
        if (btn != 0) return false;
        // 2.3 — Fiches des modes : clic sur une horde (dans la zone visible du texte)
        if (my >= bodyTop() && my < bodyBottom())
            for (Object[] c : new ArrayList<>(clicks))
                if (UiKit.in(mx, my, (int) c[0], (int) c[1], (int) c[2], (int) c[3])) { ((Runnable) c[4]).run(); return true; }
        // ◀ ▶ ✕
        if (UiKit.in(mx, my, L + W - 74, T + 8, 18, 15)) { goTo(page - 1); return true; }
        if (UiKit.in(mx, my, L + W - 52, T + 8, 18, 15)) { goTo(page + 1); return true; }
        if (UiKit.in(mx, my, L + W - 26, T + 8, 18, 15)) { onClose(); return true; }
        // Sommaire
        if (mx >= SX() && mx < SX() + SW && my >= sideTop() && my < sideBottom()) {
            for (int[] r : sideRows()) {
                int y = sideTop() + r[2] - sideScroll;
                if (r[0] == 0 && my >= y && my < y + 16) {
                    int c = r[1];
                    if (openChapter == c) { openChapter = -1; }
                    else {
                        openChapter = c;
                        int first = 0;
                        for (int cc = 0; cc < c; cc++) first += CHAPTERS[cc].length - 2;
                        if (CHAPTER_OF[page] != c) { goTo(first); return true; }
                    }
                    ensureSideVisible();
                    return true;
                }
                if (r[0] == 1 && my >= y && my < y + 13) {
                    query = "";
                    search.setValue("");
                    goTo(r[1]);
                    return true;
                }
            }
        }
        // Résultats de recherche
        if (searching() && mx >= CX() && mx < CX() + CW() && my >= bodyTop() - 30 && my < bodyBottom()) {
            int y0 = T + 36;
            int row = (int) Math.floor((my - y0 + scroll) / 26.0);
            if (my >= y0 && row >= 0 && row < hits.size()) {
                int p = hits.get(row).page();
                query = "";
                search.setValue("");
                goTo(p);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double rmx, double rmy, double delta) {
        double mx = rmx / S;
        if (mx < SX() + SW) {
            sideScroll = Math.max(0, Math.min(Math.max(0, sideHeight() - (sideBottom() - sideTop())), sideScroll - (int) Math.signum(delta) * 14));
            return true;
        }
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(delta) * 20));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (key == 256 && !query.isEmpty()) {   // Échap : vide d'abord la recherche
            query = "";
            search.setValue("");
            hits.clear();
            return true;
        }
        boolean typing = search != null && search.isFocused();
        if (key == 265 || key == 264 || (!typing && (key == 263 || key == 262))) {   // ↑ ↓ (et ← → hors saisie) : page précédente / suivante
            goTo(page + ((key == 265 || key == 263) ? -1 : 1));
            return true;
        }
        return super.keyPressed(key, sc, mods);
    }

    // ─── Rendu ───

    @Override
    public void render(GuiGraphics g, int rmx, int rmy, float pt) {
        renderBackground(g);
        g.pose().pushPose();
        g.pose().scale(S, S, 1f);
        int mx = Math.round(rmx / S), my = Math.round(rmy / S);
        clicks.clear();
        draw(g, mx, my, pt);
        g.pose().popPose();
    }

    private void draw(GuiGraphics g, int mx, int my, float pt) {
        UiKit.frame(g, L, T, L + W, T + H, UiKit.GOLD, 0xF50E111C, 0xFFFFE696);
        // En-tête
        g.fill(L + 4, T + 4, L + W - 4, T + 28, 0xFF161A2A);
        g.fill(L + 4, T + 28, L + W - 4, T + 29, UiKit.GOLD_D);
        UiKit.item(g, "minecraft:book", L + 10, T + 8, 16);
        UiKit.cz(g, font, "CODEX", L + 30, T + 8, 17f, UiKit.GOLD, false);
        int sx = L + 170, sw = Math.min(190, W - 170 - 84);
        g.fill(sx, T + 9, sx + sw, T + 23, 0xFF0A0C14);
        g.renderOutline(sx, T + 9, sw, 14, 0xFF464C62);
        g.renderOutline(sx + 5, T + 11, 6, 6, 0xFF969CAF);
        g.fill(sx + 10, T + 16, sx + 13, T + 19, 0xFF969CAF);
        for (int i = 0; i < 2; i++) {
            int bx = L + W - 74 + i * 22;
            boolean hv = UiKit.in(mx, my, bx, T + 8, 18, 15);
            g.fill(bx, T + 8, bx + 18, T + 23, hv ? 0xFF2E3448 : 0xFF1E2232);
            g.renderOutline(bx, T + 8, 18, 15, UiKit.GOLD_D);
            g.drawString(font, i == 0 ? "◀" : "▶", bx + 6, T + 12, UiKit.GOLD, false);
        }
        int cx0 = L + W - 26;
        g.fill(cx0, T + 8, cx0 + 18, T + 23, UiKit.in(mx, my, cx0, T + 8, 18, 15) ? 0xFF4A2020 : 0xFF321818);
        g.renderOutline(cx0, T + 8, 18, 15, 0xFFA0463C);
        g.drawString(font, "✕", cx0 + 6, T + 12, 0xFFE07060, false);

        renderSide(g, mx, my);
        if (searching()) renderHits(g, mx, my);
        else renderPage(g, mx, my);
        super.render(g, mx, my, pt);
    }

    private void renderSide(GuiGraphics g, int mx, int my) {
        int sx = SX();
        g.fill(sx, T + 33, sx + SW, T + H - 8, 0xFF0A0C14);
        scissor(g, sx, sideTop(), sx + SW, sideBottom());
        for (int[] r : sideRows()) {
            int y = sideTop() + r[2] - sideScroll;
            if (y > sideBottom() || y + 16 < sideTop()) continue;
            if (r[0] == 0) {
                int c = r[1];
                boolean open = c == openChapter;
                g.fill(sx + 2, y, sx + SW - 2, y + 16, open ? 0xFF282212 : 0xFF141826);
                if (open) g.fill(sx + 2, y, sx + 4, y + 16, UiKit.GOLD);
                UiKit.item(g, CHAPTERS[c][1], sx + 6, y, 16);
                UiKit.cz(g, font, WSLang.t("codex.ch." + CHAPTERS[c][0]), sx + 26, y + 4, 10f, open ? UiKit.GOLD : UiKit.INK, false);
                String arrow = open ? "▾" : "▸";
                g.drawString(font, arrow, sx + SW - 8 - font.width(arrow), y + 4, open ? UiKit.GOLD : 0xFF6A7080, false);
                if (!open) {
                    String cnt = String.valueOf(CHAPTERS[c].length - 2);
                    g.drawString(font, cnt, sx + SW - 18 - font.width(cnt), y + 4, 0xFF6A7080, false);
                }
            } else if (r[0] == 1) {
                int p = r[1];
                boolean sel = p == page && !searching();
                boolean hv = UiKit.in(mx, my, sx + 10, y, SW - 14, 13);
                if (sel) {
                    g.fill(sx + 10, y, sx + SW - 4, y + 13, 0x3DE9C25A);
                    g.renderOutline(sx + 10, y, SW - 14, 13, 0x8CE9C25A);
                } else if (hv) g.fill(sx + 10, y, sx + SW - 4, y + 13, 0x18FFFFFF);
                UiKit.item(g, PAGE_ICON.getOrDefault(PAGES[p], "minecraft:paper"), sx + 13, y + 1, 12);
                String lab = shortName(PAGES[p]);
                if (font.width(lab) > SW - 34) lab = font.plainSubstrByWidth(lab, SW - 38) + "…";
                g.drawString(font, (sel ? "§f" : "§7") + lab, sx + 28, y + 3, 0xFFFFFFFF, false);
            }
        }
        g.disableScissor();
    }

    private void renderPage(GuiGraphics g, int mx, int my) {
        int cx = CX(), cw = CW();
        int c = CHAPTER_OF[page], first = 0;
        for (int cc = 0; cc < c; cc++) first += CHAPTERS[cc].length - 2;
        g.drawString(font, "§8" + WSLang.t("codex.ch." + CHAPTERS[c][0]) + "  ›  §7" + (page - first + 1) + " / " + (CHAPTERS[c].length - 2), cx, T + 34, 0xFFFFFFFF, false);
        UiKit.cz(g, font, WSLang.t("codex." + PAGES[page]), cx, T + 45, 14f, UiKit.GOLD, false);
        UiKit.ornament(g, cx, cx + cw, T + 62, UiKit.GOLD_D, UiKit.GOLD);
        int top = bodyTop(), bottom = bodyBottom();
        scissor(g, cx - 2, top, cx + cw + 2, bottom);
        int y = top - scroll;
        for (Block b : blocks) {
            if (y + b.h >= top && y <= bottom) b.draw(g, cx, y, mx, my);
            y += b.h;
        }
        g.disableScissor();
        scrollbar(g, top, bottom, contentH);
    }

    private void scrollbar(GuiGraphics g, int top, int bottom, int total) {
        int view = bottom - top;
        if (total <= view) return;
        int bx = L + W - 9;
        g.fill(bx, top, bx + 3, bottom, 0xFF282C3C);
        int barH = Math.max(14, view * view / total);
        int barY = top + (view - barH) * scroll / Math.max(1, total - view);
        g.fill(bx, barY, bx + 3, barY + barH, UiKit.GOLD_D);
    }

    private void renderHits(GuiGraphics g, int mx, int my) {
        int cx = CX(), cw = CW(), y0 = T + 36, bottom = bodyBottom();
        if (hits.isEmpty()) {
            g.drawString(font, "§7" + WSLang.t("carnet.search.none"), cx, y0 + 4, 0xFFFFFFFF, false);
            return;
        }
        scissor(g, cx - 2, y0, cx + cw + 2, bottom);
        for (int i = 0; i < hits.size(); i++) {
            CodexSearch.Hit h = hits.get(i);
            int y = y0 + i * 26 - scroll;
            if (y + 26 < y0 || y > bottom) continue;
            boolean hv = UiKit.in(mx, my, cx, y, cw, 23);
            g.fill(cx, y, cx + cw, y + 23, hv ? 0xFF2A2414 : 0xFF141826);
            g.renderOutline(cx, y, cw, 23, hv ? UiKit.GOLD_D : 0xFF282E42);
            UiKit.item(g, PAGE_ICON.getOrDefault(PAGES[h.page()], "minecraft:paper"), cx + 4, y + 5, 12);
            g.drawString(font, "§e" + h.title(), cx + 20, y + 3, 0xFFFFFFFF, false);
            String sn = h.snippet();
            if (font.width(sn) > cw - 26) sn = font.plainSubstrByWidth(sn, cw - 32) + "…";
            g.drawString(font, "§7" + sn, cx + 20, y + 13, 0xFFFFFFFF, false);
        }
        g.disableScissor();
        scrollbar(g, y0, bottom, hits.size() * 26);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
