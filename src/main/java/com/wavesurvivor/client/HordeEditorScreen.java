package com.wavesurvivor.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.wavesurvivor.horde.editor.HordeJson;
import com.wavesurvivor.horde.loot.LootItems;
import com.wavesurvivor.network.HordeEditorPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Éditeur d'une horde : Général / Mobs / Spéciales / Boss / Aperçu.
 * Toute saisie modifie directement le JSON de la horde (aucun champ inconnu n'est perdu).
 * Presse-papiers (JSON) : copier / coller mobs, vagues spéciales, entités de vague et boss, entre hordes.
 */
@OnlyIn(Dist.CLIENT)
public class HordeEditorScreen extends Screen {

    private static final String[] TAB_NAMES = {"⚙ Général", "🧟 Mobs", "⭐ Spéciales", "👑 Boss", "🛒 Pauses", "🌀 Chaos", "🗿 Autel", "📊 Aperçu"};
    private static final int T_GENERAL = 0, T_MOBS = 1, T_SPECIAL = 2, T_BOSS = 3, T_MERCH = 4, T_CHAOS = 5, T_ALTAR = 6, T_PREVIEW = 7;
    private static final String[] PROFESSIONS = {"armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman",
            "fletcher", "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith", "nitwit", "none"};
    private static final String[] CHAOS_TYPES = {"spawn", "merchant", "lightning", "totem", "gisement", "arbre", "tempete", "seisme", "sables_mouvants", "soleil", "nuee", "mirage", "crue"};
    private static final String[] PICKAXE_TIERS = {"bois", "pierre", "fer", "diamant", "netherite"};
    private static final String[] TOTEM_AURAS = {"fureur", "soin", "malediction", "invocation"};
    private static final String[] VANILLA_TYPES = {
            "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager", "minecraft:skeleton",
            "minecraft:stray", "minecraft:wither_skeleton", "minecraft:spider", "minecraft:cave_spider", "minecraft:creeper",
            "minecraft:witch", "minecraft:pillager", "minecraft:vindicator", "minecraft:evoker", "minecraft:ravager",
            "minecraft:piglin_brute", "minecraft:blaze", "minecraft:phantom", "minecraft:vex", "minecraft:slime",
            "minecraft:magma_cube", "minecraft:enderman", "minecraft:silverfish", "minecraft:guardian", "minecraft:warden",
            "minecraft:wither", "minecraft:iron_golem", "wavesurvivor:diablotin", "wavesurvivor:eclat_neant"};
    private static final String[] EQUIP_SLOTS = {"mainhand", "offhand", "head", "chest", "legs", "feet"};
    private static final String[] EQUIP_LABELS = {"Main", "Main 2", "Tête", "Torse", "Jambes", "Pieds"};

    private final HordeEditorListScreen parent;
    private final JsonObject horde;
    private String oldName;
    private final List<String> customEntities;
    private final List<String> allTypes = new ArrayList<>();
    private final List<String> vanillaTypes = new ArrayList<>(List.of(VANILLA_TYPES));

    private int tab = 0;
    /** Première ouverture d'une horde de Conquête déjà traitée (arrivée sur ses sections). */
    private boolean conqOpened;
    private int selMob = -1, selSpecial = -1, selSpecialEnt = -1, selBoss = -1, selMerchant = -1, selChaos = -1;
    private int lootScroll = 0, previewScroll = 0, tradeScroll = 0;
    private boolean dirty = false, confirmClose = false;
    private String status = "";

    // ─── Édition à plusieurs (verrous par onglet, cf. HordeEditSessions) ───
    /** Éditeur affiché (reçoit les verrous et les mises à jour des autres joueurs). */
    private static HordeEditorScreen ACTIVE;
    /** Onglet → joueur qui l'occupe (les autres éditeurs de la même horde). */
    private final java.util.Map<Integer, String> lockedBy = new java.util.HashMap<>();
    /** Nombre d'éditeurs de la horde (moi compris). */
    private int editors = 1;
    /** Onglets modifiés depuis le dernier enregistrement. */
    private final java.util.Set<Integer> dirtyTabs = new java.util.HashSet<>();
    /** Copie de la horde à l'entrée dans l'onglet (« Annuler mes modifs »). */
    private JsonObject tabSnapshot;
    private JsonObject altarSnapshot;
    private boolean altarDeletedSnapshot, presenceSent = false;
    private int heartbeat = 0;
    private final List<Button> tabButtons = new ArrayList<>();
    private Button revertBtn;

    private int left, top, W, H;
    private final List<Object[]> labels = new ArrayList<>(); // {x, y, texte}

    // Bloc équipement + loot actif (fiche affichée)
    private JsonObject formOwner = null;
    private String formEquipKey = "equipment", formLootKey = "loot_table";
    private int formX, formEquipY, formLootY;
    private boolean formIsCustom = false;

    // Listes
    private final ListBox mobList, specialList, specialEntList, bossList, merchantList, chaosList, breachList;

    /** Case d'objet cliquable (échanges) : clic = choisir dans l'inventaire, clic droit = vider (si autorisé). */
    private record IconSlot(int x, int y, Supplier<String> id, Consumer<String> set, Runnable clear) {}
    private final List<IconSlot> iconSlots = new ArrayList<>();

    // Autel (altar_recipes.json) : null = aucune config pour cette horde
    private JsonObject altar;
    private boolean altarDeleted = false;
    private int altarSub = 0, chestScroll = 0;
    /** Gisement (onglet Chaos) : 0 = butin à la destruction, 1 = par coup ; défilement de la liste. */
    private int gisLootMode = 0, gisDropScroll = 0;
    private int totemFxScroll = 0;
    /** Onglet Brèches & Anomalies : vue (0 = Brèches, 1 = Anomalies), type sélectionné, défilements. */
    private int eventsSub = 0, breachMobScroll = 0, breachRewardScroll = 0, anomalyFxScroll = 0;
    /** Onglet Boss : 0 = le boss, 1 = ses sbires (équipement, butin, stats). */
    private int bossSub = 0;
    /** 1.6 — Onglet Boss : affiche les réglages du Boss Rush à la place du détail d'un boss. */
    private boolean bossRushView = false;
    /** 1.7 — Onglet Boss : affiche les réglages du mode sans fin. */
    private boolean endlessView = false;
    private final int[] breachTypeIdx = {0}, anomalyTypeIdx = {0};
    /** Effets proposés par ◀ ▶ (saisie libre possible, effets moddés compris). */
    private static final String[] EFFECTS = {"minecraft:speed", "minecraft:slowness", "minecraft:haste", "minecraft:mining_fatigue",
            "minecraft:strength", "minecraft:weakness", "minecraft:resistance", "minecraft:regeneration", "minecraft:poison",
            "minecraft:wither", "minecraft:blindness", "minecraft:darkness", "minecraft:nausea", "minecraft:hunger",
            "minecraft:jump_boost", "minecraft:levitation", "minecraft:slow_falling", "minecraft:glowing", "minecraft:invisibility",
            "minecraft:fire_resistance", "minecraft:absorption", "minecraft:instant_damage", "minecraft:instant_health",
            "minecraft:night_vision"};

    /** Sélection d'un item dans l'inventaire (équipement / loot). */
    private Consumer<String> picker = null;
    private String pickerTitle = "";
    /** Mode « œuf » du sélecteur : reçoit l'objet cliqué (au lieu de son identifiant). */
    private Consumer<ItemStack> stackPicker = null;

    public HordeEditorScreen(HordeEditorListScreen parent, JsonObject horde, String oldName, List<String> customEntities, String altarJson) {
        super(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.editeur_de_horde")));
        this.parent = parent;
        this.horde = horde;
        this.oldName = oldName != null ? oldName : "";
        this.customEntities = customEntities != null ? customEntities : List.of();
        this.altar = HordeJson.parseObject(altarJson);
        allTypes.addAll(vanillaTypes);
        allTypes.addAll(this.customEntities);
        if (this.oldName.isEmpty()) dirty = true;

        mobList = new ListBox(() -> labelsOf(mobs(), false), () -> selMob, i -> { selMob = i; lootScroll = 0; init(); });
        specialList = new ListBox(() -> {
            List<String> l = new ArrayList<>();
            for (JsonElement e : specials()) if (e.isJsonObject()) {
                JsonObject s = e.getAsJsonObject();
                int w = HordeJson.num(s, "chance", 0);
                l.add((w <= 0 ? "§8" : "§f") + HordeJson.str(s, "name", "?").trim() + " §7(" + w + ")");
            }
            return l;
        }, () -> selSpecial, i -> { selSpecial = i; selSpecialEnt = -1; init(); });
        specialEntList = new ListBox(() -> labelsOf(specialEnts(), true), () -> selSpecialEnt,
                i -> { selSpecialEnt = i; lootScroll = 0; init(); });
        breachList = new ListBox(() -> labelsOf(breachUnits(), true), () -> selBreach,
                i -> { selBreach = i; lootScroll = 0; init(); });
        bossList = new ListBox(() -> {
            List<String> l = new ArrayList<>();
            int maxWave = 0;
            for (JsonElement e : bosses()) if (e.isJsonObject()) maxWave = Math.max(maxWave, HordeJson.num(e.getAsJsonObject(), "waveNumber", 0));
            for (JsonElement e : bosses()) if (e.isJsonObject()) {
                JsonObject b = e.getAsJsonObject();
                int wn = HordeJson.num(b, "waveNumber", 0);
                boolean fin = kingdom() && wn == maxWave;
                l.add((fin ? "§6♛ " : "") + "§c" + (kingdom() ? "A" : "V") + wn + " §f" + HordeJson.str(b, "bossName", com.wavesurvivor.i18n.WSLang.t("ui.boss_5859")).replaceAll("§.", ""));
            }
            return l;
        }, () -> selBoss, i -> { selBoss = i; lootScroll = 0; init(); });
        merchantList = new ListBox(() -> {
            List<String> l = new ArrayList<>();
            for (JsonElement e : merchants()) if (e.isJsonObject()) {
                JsonObject m = e.getAsJsonObject();
                l.add("§f" + HordeJson.str(m, "name", com.wavesurvivor.i18n.WSLang.t("ui.marchand")) + " §8(" + HordeJson.arr(m, "trades").size() + ")");
            }
            return l;
        }, () -> selMerchant, i -> { selMerchant = i; tradeScroll = 0; init(); });
        chaosList = new ListBox(() -> {
            List<String> l = new ArrayList<>();
            for (JsonElement e : chaosEvents()) if (e.isJsonObject()) {
                JsonObject c = e.getAsJsonObject();
                String t = HordeJson.str(c, "type", "spawn");
                String icon = switch (t) { case "merchant" -> "§a🛒"; case "lightning" -> "§e⚡"; case "spawn" -> "§c☠"; case "totem" -> "§6⚜"; case "gisement" -> "§e⛏"; case "arbre" -> "§a🪓"; case "tempete" -> "§b❄"; case "seisme" -> "§6🌋"; case "sables_mouvants" -> "§6≈"; case "soleil" -> "§e☀"; case "nuee" -> "§6🪲"; case "mirage" -> "§d✦"; case "crue" -> "§b🌴"; default -> "§8?"; };
                l.add(icon + " §f" + HordeJson.str(c, "message", t).replaceAll("§.", "").trim());
            }
            return l;
        }, () -> selChaos, i -> { selChaos = i; tradeScroll = 0; gisDropScroll = 0; totemFxScroll = 0; init(); });
    }

    // ─── Accès JSON ───

    private JsonObject cd() { return HordeJson.obj(horde, "configData"); }
    private JsonArray mobs() { return HordeJson.arr(cd(), rift() ? RIFT_ENT[riftPhase] : "hordeEntities"); }
    private JsonArray specials() { return HordeJson.arr(cd(), rift() ? RIFT_SPECIAL[riftPhase] : "specialWaves"); }
    private JsonArray bosses() { return HordeJson.arr(cd(), rift() ? RIFT_BOSS[riftPhase] : "bossWaves"); }

    /** 2.0 — Faille : phase éditée dans les onglets Mobs / Spéciales / Boss (0 Horde, 1 Siège, 2 Contre-offensive, 3 Titan). */
    private static int riftPhase = 0;
    private static final String[] RIFT_ENT = {"hordeEntities", "siegeEntities", "counterEntities", "titanEntities"};
    private static final String[] RIFT_SPECIAL = {"specialWaves", "siegeSpecialWaves", "counterSpecialWaves", "titanSpecialWaves"};
    private static final String[] RIFT_BOSS = {"bossWaves", "siegeBossWaves", "counterBossWaves", "titanBossWaves"};
    private static final String[] RIFT_PH = {"", "siege", "counter", "titan"};

    /** Rangée de 4 sous-onglets (Horde / Siège / Contre-offensive / Titan) en haut des onglets Mobs, Spéciales et Boss du mode Faille. */
    private void riftPhaseRow(int y) {
        String[] keys = {"ui.rift.ph_horde", "ui.rift.ph_siege", "ui.rift.ph_counter", "ui.rift.ph_titan"};
        int x = listX();
        for (int i = 0; i < 4; i++) {
            final int ph = i;
            button(x + i * 104, y, 100, (riftPhase == i ? "§e§l" : "§7") + t(keys[i]), () -> {
                riftPhase = ph;
                selMob = selSpecial = selSpecialEnt = selBoss = -1;
                init();
            });
        }
    }
    private JsonArray merchants() { return HordeJson.arr(cd(), "merchants"); }
    private JsonArray pauses() { return HordeJson.arr(cd(), "wavePauses"); }
    private JsonArray chaosEvents() { return HordeJson.arr(cd(), "chaosEvents"); }

    private static JsonObject at(JsonArray a, int i) {
        return i >= 0 && i < a.size() && a.get(i).isJsonObject() ? a.get(i).getAsJsonObject() : null;
    }

    private JsonObject special() { return at(specials(), selSpecial); }
    private JsonArray specialEnts() {
        JsonObject s = special();
        return s != null ? HordeJson.arr(s, "entities") : new JsonArray();
    }

    /** Onglet Calme en mode Kingdom : 0 = Marchands, 1 = Brèches ; unité de brèche sélectionnée. */
    private int calmSub = 0, selBreach = -1;
    /** Onglet Calme › Objectifs : réglage affiché (0 général, 1 convoi, 2 champion, 3 trésor, 4 purification). */
    private int objSub = 0, objDropScroll = 0;

    /** Unités des brèches du Calme (mode Kingdom). */
    private JsonArray breachUnits() {
        return HordeJson.arr(HordeJson.obj(cd(), "kingdom"), "calmBreachUnits");
    }

    private List<String> labelsOf(JsonArray a, boolean special) {
        List<String> l = new ArrayList<>();
        for (JsonElement e : a) {
            if (!e.isJsonObject()) { l.add("?"); continue; }
            JsonObject m = e.getAsJsonObject();
            String col = customEntities.contains(HordeJson.str(m, "entity_type", "")) ? "§d" : "§f";
            if (special) {
                l.add("§7" + HordeJson.num(m, "count", 1) + "× " + col + HordeJson.displayName(m));
            } else {
                int min = HordeJson.num(m, "min_wave", 0);
                l.add((kingdom() && HordeJson.bool(m, "kingdom_guardian", false) ? "§6⛨ " : "") + col + HordeJson.displayName(m)
                        + (min > 1 ? " §8" + (kingdom() ? "A" : "V") + min + "+" : ""));
            }
        }
        return l;
    }

    private void changed() {
        dirty = true;
        confirmClose = false;
        dirtyTabs.add(tab);
    }

    private void copyJson(JsonObject o, String what) {
        Minecraft.getInstance().keyboardHandler.setClipboard(new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o));
        status = "§a📋 " + what + com.wavesurvivor.i18n.WSLang.t("ui.copie_dans_le_presse_papiers");
    }

    private JsonObject clipboard() {
        return HordeJson.parseObject(Minecraft.getInstance().keyboardHandler.getClipboard());
    }

    // ─── Widgets ───

    @Override
    protected void init() {
        clearWidgets();
        labels.clear();
        iconSlots.clear();
        staticIcons.clear();
        formOwner = null;
        boolean conqMode = conquest();
        if (conqMode && !conqOpened) {   // horde de Conquête : on arrive sur ses sections, pas sur « Général »
            conqOpened = true;
            if (tab == T_GENERAL || tab == T_SPECIAL || tab == T_CHAOS) tab = T_MERCH;
        }
        W = Math.min(width - 8, conqMode ? 660 : 520);   // Conquête : fiche agrandie (beaucoup de réglages)
        H = Math.min(height - 8, conqMode ? 400 : 320);
        flowWrap = false;
        left = (width - W) / 2;
        top = (height - H) / 2;

        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.enregistrer")), b -> save())
                .bounds(left + W - 170, top + 5, 90, 16).build());
        // Vérification de la horde (aussi lancée à chaque enregistrement)
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("check.btn")), b -> openIssues())
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("check.btn_tip")))
                .bounds(left + W - 334, top + 5, 66, 16).build());
        // Export : la version ENREGISTRÉE de la horde part dans config/wavesurvivor/export (fichier .zip)
        // (à plusieurs : remplacé par « Annuler mes modifs », plus bas)
        if (!collab()) {
        Button exp = addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("exchange.export_btn")), b -> {
                    if (dirty) {
                        status = com.wavesurvivor.i18n.WSLang.t("exchange.export.save_first");
                        return;
                    }
                    NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.HordeExchangePackets.Export(oldName));
                    status = com.wavesurvivor.i18n.WSLang.t("exchange.export.sent");
                })
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("exchange.export_tip")))
                .bounds(left + W - 264, top + 5, 90, 16).build());
        exp.active = !oldName.isEmpty();
        }
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.fermer")), b -> onClose())
                .bounds(left + W - 76, top + 5, 70, 16).build());

        tabButtons.clear();
        if (conqMode) conquestTabBar();
        else {
            int tw = Math.min(90, (W - 12) / TAB_NAMES.length - 2);
            int tx = left + 6;
            for (int i = 0; i < TAB_NAMES.length; i++) {
                final int t = i;
                Button b = addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t(
                        tabKey(i))), bt -> switchTab(t))
                        .bounds(tx, top + 24, tw, 16).build());
                tabButtons.add(b);
                tx += tw + 2;
            }
            refreshTabButtons();
        }

        // Édition à plusieurs : première ouverture = présence annoncée + copie de l'onglet
        ACTIVE = this;
        if (!presenceSent) {
            presenceSent = true;
            snapshotTab();
            sendPresence(true);
        }
        revertBtn = null;
        if (collab()) {
            revertBtn = addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("collab.revert")), b -> revertTab())
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("collab.revert_tip")))
                    .bounds(left + W - 264, top + 5, 90, 16).build());
            revertBtn.active = dirtyTabs.contains(tab);
        }

        switch (tab) {
            case T_GENERAL -> buildGeneral();
            case T_MOBS -> buildMobs();
            case T_SPECIAL -> buildSpecials();
            case T_BOSS -> buildBosses();
            case T_MERCH -> { if (invasion()) buildInvasionSettings(); else if (rift()) buildRiftSettings(); else if (conquest()) buildConquestSettings(); else buildMerchants(); }
            case T_CHAOS -> { if (invasion()) label(left + 10, top + 52, t("ui.inv.no_events")); else buildChaos(); }
            case T_ALTAR -> { if (invasion()) label(left + 10, top + 52, t("ui.inv.no_altar")); else buildAltar(); }
            case T_PREVIEW -> buildTestTools();
            default -> {}
        }
    }

    // ─── Tester une vague (onglet Aperçu) ───

    /** Vague à tester (la version en cours d'édition, même non enregistrée). */
    private static int testWave = 1;

    private void buildTestTools() {
        int max = Math.max(1, HordeJson.num(cd(), "totalWaves", 1));
        testWave = Math.max(1, Math.min(testWave, max));
        int y = top + H - 24, x = left + 10;
        button(x, y, 16, "◀", () -> { testWave = Math.max(1, testWave - 1); init(); });
        label(x + 22, y + 4, "§f" + (kingdom() ? "A" : "V") + testWave);
        button(x + 50, y, 16, "▶", () -> { testWave = Math.min(max, testWave + 1); init(); });
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("test.btn")), b -> {
                    NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.HordeTestPackets.Test(
                            new GsonBuilder().disableHtmlEscaping().create().toJson(horde), testWave));
                    status = com.wavesurvivor.i18n.WSLang.t("test.sent", (kingdom() ? "A" : "V") + testWave);
                })
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("test.btn_tip")))
                .bounds(x + 72, y, 110, 16).build());
        addRenderableWidget(Button.builder(Component.literal(com.wavesurvivor.i18n.WSLang.t("test.clear")), b -> {
                    NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.HordeTestPackets.Clear());
                })
                .bounds(x + 188, y, 90, 16).build());
    }

    private void label(int x, int y, String text) { labels.add(new Object[]{x, y, text}); }

    /** Texte long sur plusieurs lignes (retour automatique à la largeur donnée ; la couleur de tête est reprise). Renvoie la hauteur utilisée. */
    private int labelWrap(int x, int y, String text, int width) {
        String prefix = text.length() >= 2 && text.charAt(0) == '\u00a7' ? text.substring(0, 2) : "";
        String body = prefix.isEmpty() ? text : text.substring(2);
        StringBuilder line = new StringBuilder();
        int lines = 0;
        for (String w : body.split(" ")) {
            String trial = line.length() == 0 ? w : line + " " + w;
            if (line.length() > 0 && font.width(trial) > width) {
                label(x, y + lines * 10, prefix + line);
                lines++;
                line = new StringBuilder(w);
            } else {
                line = new StringBuilder(trial);
            }
        }
        if (line.length() > 0) { label(x, y + lines * 10, prefix + line); lines++; }
        return lines * 10;
    }

    private EditBox text(int x, int y, int w, String value, Consumer<String> onChange) {
        EditBox e = new EditBox(font, x, y, w, 14, Component.empty());
        e.setMaxLength(256);
        e.setValue(value != null ? value : "");
        e.setResponder(s -> { onChange.accept(s); changed(); });
        return addRenderableWidget(e);
    }

    private EditBox intBox(int x, int y, int w, int value, Consumer<Integer> onChange) {
        EditBox e = new EditBox(font, x, y, w, 14, Component.empty());
        e.setMaxLength(7);
        e.setFilter(s -> s.isEmpty() || s.matches("-?\\d*"));
        e.setValue(String.valueOf(value));
        e.setResponder(s -> {
            try { onChange.accept(s.isEmpty() || s.equals("-") ? 0 : Integer.parseInt(s)); changed(); } catch (Exception ignored) {}
        });
        return addRenderableWidget(e);
    }

    private EditBox dblBox(int x, int y, int w, double value, Consumer<Double> onChange) {
        EditBox e = new EditBox(font, x, y, w, 14, Component.empty());
        e.setMaxLength(8);
        e.setFilter(s -> s.isEmpty() || s.matches("\\d*[.,]?\\d*"));
        e.setValue(fmt(value));
        e.setResponder(s -> {
            try { onChange.accept(s.isEmpty() ? 0 : Double.parseDouble(s.replace(',', '.'))); changed(); } catch (Exception ignored) {}
        });
        return addRenderableWidget(e);
    }

    private Button button(int x, int y, int w, String text, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 16).build());
    }

    private Button toggle(int x, int y, int w, String label, JsonObject o, String key, boolean def) {
        boolean on = HordeJson.bool(o, key, def);
        return button(x, y, w, label + (on ? com.wavesurvivor.i18n.WSLang.t("ui.oui_f7a6") : com.wavesurvivor.i18n.WSLang.t("ui.non_0835")), () -> {
            o.addProperty(key, !HordeJson.bool(o, key, def));
            changed();
            init();
        });
    }

    private static String fmt(double v) {
        return Math.abs(v - Math.round(v)) < 1e-9 ? String.valueOf((long) Math.round(v)) : String.valueOf(v);
    }

    private static String pretty(String type) {
        String n = type.contains(":") ? type.substring(type.indexOf(':') + 1) : type;
        n = n.replace('_', ' ');
        return n.isEmpty() ? type : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private static String cycle(List<String> list, String cur, int dir) {
        if (list.isEmpty()) return cur;
        int i = list.indexOf(cur);
        i = i < 0 ? 0 : ((i + dir) % list.size() + list.size()) % list.size();
        return list.get(i);
    }

    // ─── Onglet Général ───

    /** Mode Kingdom actif pour cette horde : libellés et champs des onglets adaptés. */
    /** 1.7 — Mode « invasion de village » (3e état du bouton de mode de l'onglet Général). */
    private boolean invasion() {
        try {
            return "invasion".equalsIgnoreCase(HordeJson.str(cd(), "mode", "waves"));
        } catch (Exception e) {
            return false;
        }
    }

    /** 2.0 — Mode « La Faille » (4e état du bouton de mode de l'onglet Général). */
    private boolean rift() {
        try {
            return "rift".equalsIgnoreCase(HordeJson.str(cd(), "mode", "waves"));
        } catch (Exception e) {
            return false;
        }
    }

    /** 2.0 — Onglets du mode Faille : l'onglet des Pauses devient « La Faille » (réglages). */
    private static final String[] TAB_NAMES_RIFT = {null, null, null, null, "ui.rift.tab", null, null, null};

    /** Clé de texte de l'onglet {@code i} selon le mode (vagues, Kingdom ou invasion). */
    private String tabKey(int i) {
        if (rift() && TAB_NAMES_RIFT[i] != null) return TAB_NAMES_RIFT[i];
        if (conquest() && i == T_MERCH) return "ui.conq.tab";
        if (invasion() && TAB_NAMES_INVASION[i] != null) return TAB_NAMES_INVASION[i];
        if (kingdom() && TAB_NAMES_KINGDOM[i] != null) return TAB_NAMES_KINGDOM[i];
        return TAB_NAMES[i];
    }

    private boolean kingdom() {
        try {
            return "kingdom".equalsIgnoreCase(HordeJson.str(cd(), "mode", "waves"));
        } catch (Exception e) {
            return false;
        }
    }

    /** Libellé classique ou sa version Kingdom. */
    private String kt(String classicKey, String kingdomKey) {
        return com.wavesurvivor.i18n.WSLang.t(kingdom() ? kingdomKey : classicKey);
    }

    /** Noms d'onglets en mode Kingdom (null = inchangé). */
    private static final String[] TAB_NAMES_KINGDOM = {null, null, "ui.kgd.tab_special", "ui.kgd.tab_boss", "ui.kgd.tab_calm", "ui.kgd.tab_chaos", null, null};
    /** 1.7 — Onglets du mode Invasion : Général, Envahisseurs, Vagues spéciales, Chef, Invasion (réglages), Événements, (pas d'autel), Aperçu. */
    private static final String[] TAB_NAMES_INVASION = {null, "ui.inv.tab_mobs", "ui.inv.tab_special", "ui.inv.tab_boss", "ui.inv.tab_settings", "ui.inv.tab_chaos", "ui.inv.tab_altar", null};

    /** Sous-onglet de l'onglet Général en mode Kingdom : 0 = Horde, 1 = Royaume. */
    private int generalSub = 0;
    /** 1.7 — Onglet « Invasion » : 0 = déroulement, 1 = récompenses. */
    private int invSub = 0;

    /** Numéros de Portes d'une unité (« 1,3 » → {1, 3}, triés ; vide = toutes). */
    private static java.util.Set<Integer> parseGates(String s) {
        java.util.Set<Integer> out = new java.util.TreeSet<>();
        if (s == null || s.isBlank()) return out;
        for (String p : s.split(",")) {
            try { out.add(Integer.parseInt(p.trim())); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    /** Nombre de Portes de la horde éditée (coordonnées fixes ou nombre en mode auto), 1 à 8. */
    private int editorGateCount() {
        JsonObject k = HordeJson.obj(cd(), "kingdom");
        if ("fixed".equalsIgnoreCase(HordeJson.str(k, "gatePlacement", "auto"))) {
            int n = HordeJson.arr(k, "gatePoints").size();
            if (n > 0) return Math.min(8, n);
        }
        return Math.max(1, Math.min(8, HordeJson.num(k, "gateCount", 4)));
    }

    // ─── Menu déroulant des couleurs du fond de l'antre ───

    /** Réglages Kingdom dont on choisit la couleur (null = menu fermé) et position du menu. */
    private JsonObject denMenu = null;
    private int denMenuX, denMenuY;
    private static final int DM_W = 170, DM_ROW = 13;

    private int dmH() { return 28 + GreatPortalArt.DEN_HUES.length * DM_ROW + 4; }

    private int dmY() { return Math.max(4, Math.min(denMenuY, height - dmH() - 4)); }

    /** Nom affiché d'une couleur : « Rouge foncé », « Rouge », « Rouge clair », « Auto (thème) ». */
    private String denName(String key) {
        int[] hv = GreatPortalArt.denParse(key);
        if (hv == null) return t("ui.color.auto");
        String n = t("ui.color." + GreatPortalArt.DEN_HUES[hv[0]]);
        return hv[1] == 0 ? n + t("ui.color.v_dark") : hv[1] == 2 ? n + t("ui.color.v_light") : n;
    }

    /** Clé de la couleur sous la souris (« auto » pour la ligne du haut), null en dehors. */
    private String denMenuAt(double mx, double my) {
        int px = denMenuX, py = dmY();
        if (mx >= px + 6 && mx < px + DM_W - 6 && my >= py + 5 && my < py + 19) return "auto";
        for (int i = 0; i < GreatPortalArt.DEN_HUES.length; i++) {
            int ry = py + 26 + i * DM_ROW;
            for (int v = 0; v < 3; v++) {
                int sx = px + 86 + v * 26;
                if (mx >= sx && mx < sx + 22 && my >= ry && my < ry + 11) return GreatPortalArt.denKey(i, v);
            }
        }
        return null;
    }

    private void renderDenMenu(GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        int px = denMenuX, py = dmY();
        String cur = HordeJson.str(denMenu, "denBackground", "auto");
        String hover = denMenuAt(mx, my);
        g.fill(px, py, px + DM_W, py + dmH(), 0xFF1E1E26);
        g.fill(px, py, px + DM_W, py + 1, 0xFFF59E0B);
        boolean autoSel = GreatPortalArt.denParse(cur) == null;
        g.fill(px + 6, py + 5, px + DM_W - 6, py + 19, "auto".equals(hover) ? 0xFF3A3A48 : autoSel ? 0xFF33333F : 0xFF2A2A34);
        g.drawString(font, (autoSel ? "§e▶ " : "") + t("ui.color.auto"), px + 10, py + 8, 0xFFFFFFFF);
        for (int i = 0; i < GreatPortalArt.DEN_HUES.length; i++) {
            int ry = py + 26 + i * DM_ROW;
            g.drawString(font, "§7" + t("ui.color." + GreatPortalArt.DEN_HUES[i]), px + 8, ry + 2, 0xFFFFFFFF);
            for (int v = 0; v < 3; v++) {
                int sx = px + 86 + v * 26;
                String key = GreatPortalArt.denKey(i, v);
                int border = key.equals(cur) ? 0xFFFFFFFF : key.equals(hover) ? 0xFFF59E0B : 0xFF000000;
                g.fill(sx - 1, ry - 1, sx + 23, ry + 12, border);
                g.fill(sx, ry, sx + 22, ry + 11, 0xFF000000 | GreatPortalArt.denRgb(i, v));
            }
        }
        if (hover != null && !"auto".equals(hover)) g.renderTooltip(font, Component.literal(denName(hover)), mx, my);
        g.pose().popPose();
    }

    /** Sous-onglet « 🛤 Chemins » (mode Kingdom) : chemins tracés au Bâton de tracé, suivis par les escouades. */
    private void buildPaths(JsonObject cd, int x, int y) {
        JsonObject k = HordeJson.obj(cd, "kingdom");
        JsonArray paths = HordeJson.arr(k, "paths");
        label(x, y, "§6§l" + t("ui.paths.title"));
        y += 12;
        label(x, y, t("ui.paths.hint1"));
        y += 11;
        label(x, y, t("ui.paths.hint2"));
        y += 16;
        String hordeName = HordeJson.str(horde, "hordeName", "");
        for (int i = 0; i < paths.size() && i < 8; i++) {
            if (!paths.get(i).isJsonObject()) continue;
            JsonObject p = paths.get(i).getAsJsonObject();
            final int idx = i;
            int n = HordeJson.arr(p, "points").size();
            text(x, y, 130, HordeJson.str(p, "name", t("ui.paths.default") + " " + (i + 1)), v -> p.addProperty("name", v));
            label(x + 136, y + 4, (n == 0 ? "§c" : "§a") + n + " §7" + t("ui.paths.points"));
            button(x + 200, y - 1, 90, t("ui.paths.wand"), () -> {
                com.wavesurvivor.network.NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.HordeEditorPackets.GiveWand(hordeName, idx));
                status = t("ui.paths.wand_given");
            });
            button(x + 294, y - 1, 56, t("ui.paths.clear"), () -> {
                p.add("points", new JsonArray());
                changed();
                init();
            });
            button(x + 354, y - 1, 22, "§c✖", () -> {
                paths.remove(idx);
                changed();
                init();
            });
            y += 20;
        }
        if (paths.size() < 8) {
            button(x, y + 2, 120, t("ui.paths.add"), () -> {
                JsonObject np = new JsonObject();
                np.addProperty("name", t("ui.paths.default") + " " + (paths.size() + 1));
                np.add("points", new JsonArray());
                paths.add(np);
                changed();
                init();
            });
        }
        if (paths.size() == 0) label(x + 128, y + 7, t("ui.paths.empty"));
        label(x, y + 28, t("ui.paths.save_first"));
    }

    /** Sous-onglet « 🚪 Portes » (mode Kingdom) : placement automatique (1 à 8 Portes) ou coordonnées fixes (maps custom). */
    private void buildGates(JsonObject cd, int x, int y) {
        JsonObject k = HordeJson.obj(cd, "kingdom");
        boolean fixed = "fixed".equalsIgnoreCase(HordeJson.str(k, "gatePlacement", "auto"));
        label(x, y, "§6§l" + t("ui.gates.sec_place"));
        y += 12;
        // Forme des Portes : arche monumentale ou antre rocheux (ovale tourbillonnant + vrilles)
        boolean den = "den".equalsIgnoreCase(HordeJson.str(k, "gateShape", "arch"));
        button(x, y - 1, 220, t("ui.gates.shape") + t(den ? "ui.gates.shape_den" : "ui.gates.shape_arch"), () -> {
            k.addProperty("gateShape", den ? "arch" : "den");
            changed();
            init();
        });
        label(x + 228, y + 3, t("ui.gates.shape_hint"));
        y += 22;
        // Antre : couleur du fond (portail du Nether recoloré) choisie dans un menu déroulant
        if (den) {
            String cur = HordeJson.str(k, "denBackground", "auto");
            int rgb = GreatPortalArt.denColor(cur, null);
            net.minecraft.network.chat.MutableComponent lbl = Component.literal(t("ui.gates.den_bg"))
                    .append(Component.literal("■ ").withStyle(s -> s.withColor(rgb)))
                    .append(Component.literal(denName(cur) + " §7▼"));
            final int menuY = y + 20;
            addRenderableWidget(Button.builder(lbl, b -> {
                denMenu = k;
                denMenuX = x;
                denMenuY = menuY;
            }).bounds(x, y - 1, 220, 20).build());
            label(x + 228, y + 3, t("ui.gates.den_bg_hint"));
            y += 22;
        }
        button(x, y - 1, 220, t("ui.gates.mode") + t(fixed ? "ui.gates.fixed" : "ui.gates.auto"), () -> {
            k.addProperty("gatePlacement", fixed ? "auto" : "fixed");
            changed();
            init();
        });
        // Orientation générale des Portes (face au Monolithe / dos / côté gauche / droit)
        String gf = HordeJson.str(k, "gateFacing", "monolith");
        button(x + 228, y - 1, 170, t("ui.gates.facing") + t("ui.gates.face." + gf), () -> {
            String[] fs = {"monolith", "away", "left", "right"};
            int fi = java.util.Arrays.asList(fs).indexOf(HordeJson.str(k, "gateFacing", "monolith"));
            k.addProperty("gateFacing", fs[(fi + 1 + fs.length) % fs.length]);
            changed();
            init();
        });
        y += 22;
        if (!fixed) {
            flow(x + 228, y);
            fl(t("ui.gates.count"));
            fInt(22, HordeJson.num(k, "gateCount", 4), v -> k.addProperty("gateCount", Math.max(1, Math.min(8, v))));
            fl(t("ui.gates.count_hint"));
            label(x, y + 26, t("ui.gates.auto_hint"));
            label(x, y + 40, t("ui.gates.theme_hint"));
            return;
        }
        y += 22;
        label(x, y, t("ui.gates.fixed_hint"));
        y += 14;
        JsonArray pts = HordeJson.arr(k, "gatePoints");
        for (int i = 0; i < pts.size() && i < 8; i++) {
            if (!pts.get(i).isJsonObject()) continue;
            JsonObject p = pts.get(i).getAsJsonObject();
            final int idx = i;
            flow(x, y);
            fl("§e" + com.wavesurvivor.i18n.WSLang.t("ui.gates.portal_n", i + 1) + "§7  X");
            fInt(48, HordeJson.num(p, "x", 0), v -> p.addProperty("x", v));
            fl("Y");
            fInt(34, HordeJson.num(p, "y", 64), v -> p.addProperty("y", v));
            fl("Z");
            fInt(48, HordeJson.num(p, "z", 0), v -> p.addProperty("z", v));
            fBtn(84, t("ui.gates.here"), () -> {
                var pl = Minecraft.getInstance().player;
                if (pl == null) return;
                p.addProperty("x", pl.getBlockX());
                p.addProperty("y", pl.getBlockY());
                p.addProperty("z", pl.getBlockZ());
                changed();
                init();
            });
            fBtn(22, "§c✖", () -> {
                pts.remove(idx);
                changed();
                init();
            });
            // Orientation propre à cette Porte (« Global » = réglage général)
            String pf = HordeJson.str(p, "facing", "");
            fBtn(70, "↻ " + (pf.isEmpty() ? t("ui.gates.face.global") : t("ui.gates.face." + pf)), () -> {
                String[] fs = {"", "monolith", "away", "left", "right"};
                int fi = java.util.Arrays.asList(fs).indexOf(HordeJson.str(p, "facing", ""));
                p.addProperty("facing", fs[(fi + 1 + fs.length) % fs.length]);
                changed();
                init();
            });
            y += 19;
        }
        if (pts.size() < 8) {
            button(x, y + 2, 120, t("ui.gates.add"), () -> {
                JsonObject p = new JsonObject();
                var pl = Minecraft.getInstance().player;
                p.addProperty("x", pl != null ? pl.getBlockX() : 0);
                p.addProperty("y", pl != null ? pl.getBlockY() : 64);
                p.addProperty("z", pl != null ? pl.getBlockZ() : 0);
                pts.add(p);
                changed();
                init();
            });
        }
        if (pts.size() == 0) label(x + 128, y + 7, t("ui.gates.empty"));
    }

    private void buildGeneral() {
        JsonObject cd = cd();
        int x = left + 10, y = top + 48;
        // Mode Kingdom : 2 sous-onglets (Horde / Royaume) pour que tout tienne dans le panneau
        if (kingdom()) {
            // 5 sous-onglets (2.1 : Tutoriel) répartis sur la largeur du panneau
            String[] subs = {"ui.kgd.sub_horde", "ui.kgd.sub_kingdom", "ui.kgd.sub_gates", "ui.kgd.sub_paths", "ui.kgd.sub_tuto"};
            int sbw = Math.min(100, (W - 20 - 4 * (subs.length - 1)) / subs.length);
            for (int si = 0; si < subs.length; si++) {
                final int sub = si;
                button(x + si * (sbw + 4), y - 2, sbw, (generalSub == si ? "§e§l" : "§7") + t(subs[si]), () -> { generalSub = sub; init(); });
            }
            y += 24;
            if (generalSub == 4) {
                buildKingdomTuto(cd, x, y);
                return;
            }
            if (generalSub == 1) {
                buildKingdomSettings(cd, x, y);
                return;
            }
            if (generalSub == 2) {
                buildGates(cd, x, y);
                return;
            }
            if (generalSub == 3) {
                buildPaths(cd, x, y);
                return;
            }
        }
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.nom"));
        text(x + 70, y, 200, HordeJson.str(horde, "hordeName", ""), s -> horde.addProperty("hordeName", s));
        // Pendant la horde : bloque l'apparition naturelle des créatures (moins d'entités, aucun monstre sauvage dans le combat)
        toggle(x + 280, y, 190, t("ui.block_natural_spawns"), cd, "blockNaturalSpawns", false);
        y += 20;
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.description"));
        text(x + 70, y, W - 90 - 116, HordeJson.str(horde, "hordeDescription", ""), s -> horde.addProperty("hordeDescription", s));
        // 2.3 — Fiche « Le mode » (textes du créateur, ou générés depuis la config)
        button(x + W - 132, y, 112, "📖 " + t("info.edit.button"), () -> { if (minecraft != null) minecraft.setScreen(new ModeInfoEditScreen(this, horde, this::changed)); });
        y += 24;
        // Difficulté affichée (étoiles) + niveaux de difficulté autorisés au lancement
        flow(x, y);
        fl(t("ui.diff.stars"));
        int stars = HordeJson.num(cd, "stars", 0);
        for (int s = 1; s <= 5; s++) {
            final int ss = s;
            fBtn(14, s <= stars ? "§6★" : "§8☆", () -> {
                cd.addProperty("stars", HordeJson.num(cd, "stars", 0) == ss ? 0 : ss);
                changed();
                init();
            });
        }
        fl("  " + t("ui.diff.allowed"));
        java.util.Set<com.wavesurvivor.horde.difficulty.Difficulty> allowed =
                com.wavesurvivor.horde.difficulty.Difficulty.allowed(HordeJson.str(cd, "difficulties", ""));
        for (com.wavesurvivor.horde.difficulty.Difficulty d : com.wavesurvivor.horde.difficulty.Difficulty.values()) {
            boolean on = allowed.contains(d);
            fBtn(60, (on ? d.color : "§8") + com.wavesurvivor.i18n.WSLang.t("difficulty." + d.id), () -> {
                java.util.Set<com.wavesurvivor.horde.difficulty.Difficulty> a2 = new java.util.LinkedHashSet<>(
                        com.wavesurvivor.horde.difficulty.Difficulty.allowed(HordeJson.str(cd, "difficulties", "")));
                if (a2.contains(d)) { if (a2.size() > 1) a2.remove(d); } else a2.add(d);
                StringBuilder sb = new StringBuilder();
                if (a2.size() < com.wavesurvivor.horde.difficulty.Difficulty.values().length) {
                    for (com.wavesurvivor.horde.difficulty.Difficulty x2 : com.wavesurvivor.horde.difficulty.Difficulty.values()) {
                        if (a2.contains(x2)) sb.append(sb.length() > 0 ? "," : "").append(x2.id);
                    }
                }
                cd.addProperty("difficulties", sb.toString()); // vide = tous autorisés
                changed();
                init();
            });
        }
        y += 22;
        // Déblocage : hordes à terminer (éventuellement à un niveau minimum) avant de pouvoir lancer celle-ci
        JsonArray uReqs = HordeJson.arr(cd, "unlockRequires");
        List<String> uOthers = new ArrayList<>();
        String uSelf = HordeJson.str(horde, "hordeName", "");
        for (HordeEditorPackets.Entry e : parent.entries) if (!e.name().equals(uSelf)) uOthers.add(e.name());
        flow(x, y);
        fl(t("ui.unlock.title"));
        if (uReqs.size() == 0) fl(t("ui.unlock.none"));
        if (uReqs.size() < 4 && !uOthers.isEmpty()) {
            fBtn(90, t("ui.unlock.add"), () -> {
                JsonObject nr = new JsonObject();
                nr.addProperty("horde", uOthers.get(0));
                nr.addProperty("difficulty", "");
                uReqs.add(nr);
                changed();
                init();
            });
        }
        y += 20;
        for (int i = 0; i < uReqs.size() && i < 4; i++) {
            JsonObject ur = at(uReqs, i);
            if (ur == null) continue;
            final int uri = i;
            flow(x + 12, y);
            fl("§7" + t("ui.unlock.finish"));
            String uhn = HordeJson.str(ur, "horde", "");
            fBtn(150, "§f" + (uhn.length() > 22 ? uhn.substring(0, 21) + "…" : uhn), () -> {
                if (uOthers.isEmpty()) return;
                ur.addProperty("horde", cycle(uOthers, HordeJson.str(ur, "horde", ""), hasShiftDown() ? -1 : 1));
                changed();
                init();
            });
            fl("§7" + t("ui.unlock.min"));
            com.wavesurvivor.horde.difficulty.Difficulty udd = com.wavesurvivor.horde.difficulty.Difficulty.byId(HordeJson.str(ur, "difficulty", ""));
            fBtn(70, udd == null ? "§7" + t("ui.unlock.any") : udd.color + com.wavesurvivor.i18n.WSLang.t("difficulty." + udd.id), () -> {
                String[] ids = {"", "easy", "normal", "hard", "nightmare"};
                int k = java.util.Arrays.asList(ids).indexOf(HordeJson.str(ur, "difficulty", ""));
                ur.addProperty("difficulty", ids[(k + 1 + ids.length) % ids.length]);
                changed();
                init();
            });
            fBtn(16, "§c✖", () -> {
                uReqs.remove(uri);
                changed();
                init();
            });
            y += 19;
        }
        flow(x, y);
        fl(kt("ui.vagues_a678", "ui.kgd.tiers"));
        fInt(34, HordeJson.num(cd, "totalWaves", 5), v -> cd.addProperty("totalWaves", Math.max(1, v)));
        if (kingdom()) {
            fl(com.wavesurvivor.i18n.WSLang.t("ui.kgd.tiers_hint"));
        } else {
            fl(com.wavesurvivor.i18n.WSLang.t("ui.pause_entre_vagues_s"));
            fInt(34, HordeJson.num(cd, "delayBetweenWaves", 30), v -> cd.addProperty("delayBetweenWaves", Math.max(0, v)));
            fl(com.wavesurvivor.i18n.WSLang.t("ui.rayon_de_spawn"));
            fInt(30, HordeJson.num(cd, "spawnRadius", 12), v -> cd.addProperty("spawnRadius", Math.max(1, v)));
        }
        y += 20;
        // Fin de vague forcée (hordes classiques et Assauts Kingdom)
        flow(x, y);
        fl(t("ui.force_end"));
        fInt(30, HordeJson.num(cd, "forceEndSeconds", 60), v -> cd.addProperty("forceEndSeconds", Math.max(0, v)));
        fl(t("ui.force_end_hint"));
        y += 20;
        // Prix de consolation en cas de défaite (-1 = réglage général)
        if (!rift()) {
        flow(x, y);
        fl(t("ui.consolation"));
        fInt(30, HordeJson.num(cd, "consolationPercent", -1), v -> cd.addProperty("consolationPercent", Math.max(-1, Math.min(100, v))));
        y += 20;
        // L'explication passe sous le champ (elle est longue : en deux lignes, scindée à la première phrase)
        String ch = t("ui.consolation_hint");
        int cut = ch.indexOf(". ");
        String[] chLines = cut > 0 ? new String[]{ch.substring(0, cut + 1), ch.substring(cut + 2)} : new String[]{ch};
        for (String cl : chLines) {
            flow(x, y);
            fl("§7" + cl);
            y += 12;
        }
        y += 8;
        }
        // Bouton « Prêt » pendant les pauses (pas en Kingdom : le Calme a sa propre logique)
        if (!kingdom()) {
            JsonObject rd = HordeJson.obj(cd, "ready");
            toggle(x, y, 150, t("ui.ready_allow"), rd, "allow", true);
            toggle(x + 156, y, 190, t("ui.ready_prop"), rd, "proportional", true);
            y += 20;
            flow(x, y);
            fl(t("ui.ready_bonus"));
            String rt = HordeJson.str(rd, "bonusType", "coins");
            boolean fx = !rt.equals("coins") && !rt.equals("pr");
            fBtn(110, t("ui.ready_type." + rt), () -> {
                java.util.List<String> types = new java.util.ArrayList<>(java.util.List.of("coins", "pr"));
                types.addAll(com.wavesurvivor.horde.ready.ReadyManager.EFFECTS);
                rd.addProperty("bonusType", types.get((Math.max(0, types.indexOf(rt)) + 1) % types.size()));
                changed();
                init();
            });
            fInt(34, HordeJson.num(rd, "amount", 3), v -> rd.addProperty("amount", Math.max(0, v)));
            fl(t(fx ? "ui.ready_seconds" : rt.equals("pr") ? "ui.ready_unit_pr" : "ui.ready_unit_coins"));
            if (fx) {
                fl(t("ui.ready_level"));
                fInt(24, HordeJson.num(rd, "level", 1), v -> rd.addProperty("level", Math.max(1, Math.min(5, v))));
            }
            y += 20;
            flow(x, y);
            fl(t("ui.ready_hint"));
            y += 20;
        }
        // Bonus si la vague est nettoyée avant la fin du décompte
        if (!rift()) {
            JsonObject fb = HordeJson.obj(cd, "forceEndBonus");
            flow(x, y);
            fl(t("ui.force_end_bonus"));
            if (kingdom()) {
                String[] k = {"money", "wood", "stone", "iron", "essence"};
                int[] def = {5, 5, 5, 2, 1};
                String[] lbl = {"§e◆", "§6" + t("obj.res.wood"), "§7" + t("obj.res.stone"), "§f" + t("obj.res.iron"), "§d" + t("obj.res.essence")};
                for (int i = 0; i < k.length; i++) {
                    final String key = k[i];
                    fl(lbl[i]);
                    fInt(22, HordeJson.num(fb, key, def[i]), v -> fb.addProperty(key, Math.max(0, v)));
                }
            } else {
                fl(t("ui.force_end_emeralds"));
                fInt(24, HordeJson.num(fb, "emeralds", 5), v -> fb.addProperty("emeralds", Math.max(0, v)));
            }
            y += 20;
        }
        if (!kingdom()) {
        if (!rift()) {
        flow(x, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.rayon_de_game_over"));
        fInt(44, HordeJson.num(cd, "gameOverRadius", 0), v -> cd.addProperty("gameOverRadius", Math.max(0, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.en_blocs_0_aucun"));
        y += 20;
        // Arène du boss final (horde classique) : le boss de la dernière vague attend dans sa dimension
        toggle(x, y, 190, t("ui.raid_arena_classic"), cd, "raidArena", false);
        flow(x + 196, y);
        fl(t("ui.kingdom.raid_radius"));
        fInt(24, HordeJson.num(cd, "raidRadius", 18), v -> cd.addProperty("raidRadius", Math.max(10, Math.min(40, v))));
        fl(t("ui.raid_hint_classic"));
        y += 20;
        }
        flow(x, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.spawn_batch"));
        fInt(26, HordeJson.num(cd, "spawnBatchSize", 5), v -> cd.addProperty("spawnBatchSize", Math.max(0, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.spawn_every"));
        fDbl(30, HordeJson.dbl(cd, "spawnBatchInterval", 3.0), v -> cd.addProperty("spawnBatchInterval", Math.max(0.1, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.spawn_batch_hint"));
        }
        y += 24;

        JsonObject ps = HordeJson.obj(cd, "playerScaling");
        flow(x, y + 1);
        toggle(x, y, 140, com.wavesurvivor.i18n.WSLang.t("ui.scaling_joueurs"), ps, "enabled", true);
        fx = x + 148;
        fl(com.wavesurvivor.i18n.WSLang.t("ui.nombre_d9b7"));
        fDbl(34, HordeJson.dbl(ps, "countMultiplier", 0.5), v -> ps.addProperty("countMultiplier", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.stats"));
        fDbl(34, HordeJson.dbl(ps, "statsMultiplier", 0.1), v -> ps.addProperty("statsMultiplier", v));
        y += 24;

        JsonObject msg = HordeJson.obj(cd, "spawnMessages");
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.msg_vague"));
        text(x + 70, y, W - 90, HordeJson.str(msg, "normalWave", ""), s -> msg.addProperty("normalWave", s));
        y += 20;
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.msg_speciale"));
        text(x + 70, y, W - 90, HordeJson.str(msg, "specialWave", ""), s -> msg.addProperty("specialWave", s));
        y += 18;
        label(x + 70, y, com.wavesurvivor.i18n.WSLang.t("ui.variables_wave_total_name_couleurs_avec"));

        // ── Mode de jeu : Vagues / Kingdom ──
        y += 18;
        boolean kingdom = "kingdom".equalsIgnoreCase(HordeJson.str(cd, "mode", "waves"));
        boolean invasionMode = "invasion".equalsIgnoreCase(HordeJson.str(cd, "mode", "waves"));
        boolean riftMode = "rift".equalsIgnoreCase(HordeJson.str(cd, "mode", "waves"));
        boolean conquestMode = "conquest".equalsIgnoreCase(HordeJson.str(cd, "mode", "waves"));
        button(x, y - 1, 150, conquestMode ? t("ui.conq.mode") : riftMode ? t("ui.rift.mode_rift") : invasionMode ? t("ui.inv.mode_invasion") : kingdom ? t("ui.kingdom.mode_kingdom") : t("ui.kingdom.mode_waves"), () -> {
            // Cinq états : Vagues → Kingdom → Invasion de village → La Faille → La Conquête (2.2) → Vagues
            String cur = HordeJson.str(cd, "mode", "waves");
            cd.addProperty("mode", "kingdom".equalsIgnoreCase(cur) ? "invasion" : "invasion".equalsIgnoreCase(cur) ? "rift" : "rift".equalsIgnoreCase(cur) ? "conquest" : "conquest".equalsIgnoreCase(cur) ? "waves" : "kingdom");
            generalSub = 0;
            changed();
            init();
        });
        if (conquestMode) labelWrap(x + 158, y + 3, t("ui.conq.hint"), W - 190);
        else if (riftMode) labelWrap(x + 158, y + 3, t("ui.rift.hint"), W - 190);
        else if (invasionMode) labelWrap(x + 158, y + 3, t("ui.inv.hint"), W - 190);
        else label(x + 158, y + 3, kingdom ? t("ui.kgd.see_sub") : t("ui.kingdom.hint"));
    }

    /** 2.1 — Sous-onglet « Tutoriel » : accompagnement des joueurs qui découvrent ce Kingdom (docs/TUTO_KINGDOM.md). */
    private void buildKingdomTuto(JsonObject cd, int x, int y) {
        JsonObject k = HordeJson.obj(cd, "kingdom");
        label(x, y, "§6§l" + t("ui.kgd.sec_tuto"));
        y += 13;
        toggle(x, y, 200, t("ui.kgd.tuto_on"), k, "tutorial", true);
        y += 16;
        labelWrap(x, y, "§7" + t("ui.kgd.tuto_hint"), W - 30);
        y += 34;
        toggle(x, y, 200, t("ui.kgd.tuto_gentle"), k, "tutorialGentleStart", true);
        flow(x + 210, y);
        fl(t("ui.kgd.tuto_gentle_max"));
        fInt(32, HordeJson.num(k, "tutorialGentleMaxSeconds", 600), v -> k.addProperty("tutorialGentleMaxSeconds", Math.max(60, Math.min(3600, v))));
        fl(t("ui.kgd.tuto_seconds"));
        y += 16;
        labelWrap(x, y, "§7" + t("ui.kgd.tuto_gentle_hint"), W - 30);
    }

    /** Sous-onglet « ♛ Royaume » : tous les réglages du mode Kingdom, en 5 blocs titrés qui tiennent dans le panneau. */
    private void buildKingdomSettings(JsonObject cd, int x, int y) {
        JsonObject k = HordeJson.obj(cd, "kingdom");

        // ── Portes ──
        label(x, y, "§6§l" + t("ui.kgd.sec_gates"));
        y += 11;
        boolean blocks = !"visual".equalsIgnoreCase(HordeJson.str(k, "gateStyle", "blocks"));
        button(x, y - 1, 150, t("ui.kingdom.gate_style") + t(blocks ? "ui.kingdom.gate_blocks" : "ui.kingdom.gate_visual"), () -> {
            k.addProperty("gateStyle", "visual".equalsIgnoreCase(HordeJson.str(k, "gateStyle", "blocks")) ? "blocks" : "visual");
            changed();
            init();
        });
        String[] themes = {"auto", "abyss", "fire", "bone", "end", "ocean", "arcane", "terrain"};
        String th = HordeJson.str(k, "portalTheme", "auto");
        button(x + 156, y - 1, 120, t("ui.kingdom.theme") + t("ui.kingdom.theme." + th), () -> {
            int idx = java.util.Arrays.asList(themes).indexOf(HordeJson.str(k, "portalTheme", "auto"));
            k.addProperty("portalTheme", themes[(idx + (hasShiftDown() ? themes.length - 1 : 1) + themes.length) % themes.length]);
            changed();
            init();
        });
        toggle(x + 282, y, 110, t("ui.kingdom.final_boss"), k, "finalBoss", true);
        y += 20;
        // Arène du Roi : le boss final attend dans sa dimension, accessible par la Porte du Roi une fois l'Assaut final repoussé
        toggle(x, y, 170, t("ui.kingdom.raid_arena"), k, "raidArena", false);
        flow(x + 176, y);
        fl(t("ui.kingdom.raid_radius"));
        fInt(24, HordeJson.num(k, "raidRadius", 18), v -> k.addProperty("raidRadius", Math.max(10, Math.min(40, v))));
        fl(t("ui.kingdom.raid_hint"));
        y += 20;
        flow(x, y);
        fl(t("ui.kingdom.ring"));
        fInt(26, HordeJson.num(k, "ringMin", 64), v -> k.addProperty("ringMin", Math.max(8, v)));
        fl("→");
        fInt(26, HordeJson.num(k, "ringMax", 72), v -> k.addProperty("ringMax", Math.max(8, v)));
        fl(t("ui.kingdom.portal_hp"));
        fInt(36, (int) HordeJson.dbl(k, "portalHealth", 800), v -> k.addProperty("portalHealth", Math.max(10, v)));
        y += 24;

        // ── Rythme des assauts ──
        label(x, y, "§6§l" + t("ui.kgd.sec_rhythm"));
        y += 11;
        flow(x, y);
        fl(t("ui.kingdom.budget"));
        fInt(30, HordeJson.num(k, "assaultBudget", 100), v -> k.addProperty("assaultBudget", Math.max(1, v)));
        fl(t("ui.kingdom.growth"));
        fInt(24, (int) Math.round(HordeJson.dbl(k, "assaultGrowth", 0.2) * 100), v -> k.addProperty("assaultGrowth", Math.max(0, v) / 100.0));
        fl(t("ui.kingdom.cap"));
        fInt(26, HordeJson.num(k, "aliveCap", 80), v -> k.addProperty("aliveCap", Math.max(1, v)));
        fl(t("ui.kingdom.cycles"));
        fInt(24, HordeJson.num(k, "maxCycles", 10), v -> k.addProperty("maxCycles", Math.max(1, v)));
        y += 20;
        flow(x, y);
        fl(t("ui.kingdom.calm"));
        fInt(22, (int) Math.round(HordeJson.dbl(k, "calmPercent", 5)), v -> k.addProperty("calmPercent", Math.max(0, v)));
        fl(t("ui.kingdom.calm_secs"));
        fInt(28, HordeJson.num(k, "calmSeconds", 120), v -> k.addProperty("calmSeconds", Math.max(10, v)));
        fl(t("ui.kgd.breach_moved"));
        y += 24;

        // ── Marche ──
        label(x, y, "§6§l" + t("ui.kgd.sec_march"));
        y += 11;
        flow(x, y);
        fl(t("ui.kingdom.squad"));
        fInt(22, HordeJson.num(k, "squadSize", 8), v -> k.addProperty("squadSize", Math.max(1, Math.min(20, v))));
        fl(t("ui.kingdom.engage"));
        fInt(24, HordeJson.num(k, "engageRadius", 16), v -> k.addProperty("engageRadius", Math.max(4, v)));
        fl(t("ui.kingdom.engage_unit"));
        y += 20;

        // ── Royaume (claim et murs) : même bloc que la marche, une seule ligne ──
        toggle(x, y, 118, t("ui.kingdom.build_claim"), k, "buildOnlyInClaim", true);
        toggle(x + 122, y, 104, t("ui.kingdom.walls"), k, "wallDurability", true);
        toggle(x + 230, y, 104, t("ui.kingdom.claim_markers"), k, "claimMarkers", true);
        flow(x + 338, y);
        fl(t("ui.kingdom.claim_radius"));
        fInt(24, HordeJson.num(k, "claimRadius", 16), v -> k.addProperty("claimRadius", Math.max(4, Math.min(64, v))));
        fl(t("ui.kingdom.wall_hp"));
        fDbl(30, HordeJson.dbl(k, "wallHpMultiplier", 1.0), v -> k.addProperty("wallHpMultiplier", Math.max(0.1, v)));
        y += 20;
        flow(x, y);
        fl(t("ui.kingdom.claim_shape"));
        boolean circleShape = "circle".equalsIgnoreCase(HordeJson.str(k, "claimShape", "square"));
        fBtn(110, circleShape ? t("ui.kingdom.shape_circle") : t("ui.kingdom.shape_square"), () -> {
            k.addProperty("claimShape", circleShape ? "square" : "circle");
            changed();
            init();
        });
        fl(t("ui.kingdom.claim_shape_hint"));
        y += 24;

        // ── Objectifs (Gardiens, Catalyseur, corruption) ──
        label(x, y, "§6§l" + t("ui.kgd.sec_objectives"));
        y += 11;
        flow(x, y);
        fl(t("ui.kingdom.guardians"));
        fInt(18, HordeJson.num(k, "guardiansPerGate", 2), v -> k.addProperty("guardiansPerGate", Math.max(0, Math.min(6, v))));
        fl("×");
        fDbl(24, HordeJson.dbl(k, "guardianHpMult", 3.0), v -> k.addProperty("guardianHpMult", Math.max(1, v)));
        fl(t("ui.kingdom.catalyst"));
        fInt(28, (int) HordeJson.dbl(k, "catalystHealth", 150), v -> k.addProperty("catalystHealth", Math.max(10, v)));
        fl(t("ui.kingdom.breach_pct"));
        fInt(20, (int) Math.round(HordeJson.dbl(k, "breachPercent", 35)), v -> k.addProperty("breachPercent", Math.max(5, Math.min(100, v))));
        y += 20;
        JsonObject cor = HordeJson.obj(k, "corruption");
        flow(x, y);
        fl(t("ui.kingdom.corruption"));
        fInt(24, HordeJson.num(cor, "radius", 0), v -> cor.addProperty("radius", Math.max(0, Math.min(32, v))));
        fBtn(110, t("ui.kingdom.corruption_copy"), () -> {
            if (altar == null) return;
            JsonObject altarZone = HordeJson.obj(altar, "zone");
            for (String corKey : new String[]{"floor", "palette", "pattern"}) {
                if (altarZone.has(corKey)) cor.add(corKey, altarZone.get(corKey).deepCopy());
                else cor.remove(corKey);
            }
            if (HordeJson.num(cor, "radius", 0) <= 0) cor.addProperty("radius", Math.max(1, Math.min(32, HordeJson.num(altarZone, "radius", 8))));
            changed();
            init();
        }).active = altar != null;
        fBtn(84, t("ui.kingdom.corruption_draw"), () ->
                net.minecraft.client.Minecraft.getInstance().setScreen(new FloorPainterScreen(this, cor, this::changed)));
        int nFloor = cor.has("floor") && cor.get("floor").isJsonArray() ? cor.getAsJsonArray("floor").size() : 0;
        boolean drawnCor = cor.has("pattern") && cor.get("pattern").isJsonArray() && cor.getAsJsonArray("pattern").size() > 0;
        fl(HordeJson.num(cor, "radius", 0) <= 0 ? t("ui.kingdom.corruption_off")
                : "§7" + nFloor + " " + t("ui.kingdom.corruption_blocks") + (drawnCor ? " · §a" + t("ui.kingdom.corruption_drawn") : ""));
    }

    // ─── Géométrie commune ───

    private int listX() { return left + 6; }
    private int detailX() { return left + 152; }

    // ─── Mise en page « en flux » : chaque libellé décale le champ suivant selon sa largeur réelle ───

    private int fx, fy;

    /** Début du flux (retour à la ligne) ; retour à la ligne automatique activé (pages de la Faille). */
    private int flowX0;
    private boolean flowWrap;

    private void flow(int x, int y) { fx = x; fy = y; flowX0 = x; }

    /** Passe à la ligne si {@code w} pixels ne tiennent plus avant le bord droit du panneau (seulement si flowWrap). */
    private void wrap(int w) {
        if (flowWrap && fx > flowX0 && fx + w > left + W - 8) { fx = flowX0; fy += 20; }
    }

    private void fl(String t) {
        wrap(font.width(t) + 4 + 48);   // le libellé et (à peu près) son champ restent ensemble
        label(fx, fy + 3, t);
        fx += font.width(t) + 4;
    }

    private void fInt(int w, int v, Consumer<Integer> c) { intBox(fx, fy, w, v, c); fx += w + 8; }

    private void fDbl(int w, double v, Consumer<Double> c) { dblBox(fx, fy, w, v, c); fx += w + 8; }

    private void fText(int w, String v, Consumer<String> c) { text(fx, fy, w, v, c); fx += w + 8; }

    private Button fBtn(int w, String t, Runnable r) {
        wrap(w);
        Button b = button(fx, fy - 1, w, t, r);
        fx += w + 4;
        return b;
    }

    /** Case d'objet (inventaire) dans le flux. */
    private void fIcon(Supplier<String> id, Consumer<String> set) {
        iconSlot(fx, fy - 2, id, set, null);
        fx += 24;
    }

    /** Largeur restante jusqu'au bord droit du panneau. */
    private int restW() { return Math.max(40, left + W - 10 - fx); }

    private static final String NAME_COLORS = "0123456789abcdef";

    /** Nom traduit d'un attribut (« Max Health »), sinon son identifiant. */
    private static String attrName(String id) {
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(id == null ? "" : id.trim());
        if (rl == null || !net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.containsKey(rl)) return id == null || id.isBlank() ? "?" : id;
        String n = Component.translatable(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(rl).getDescriptionId()).getString();
        return n.equals(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(rl).getDescriptionId()) ? id : n;
    }

    /**
     * 2.2 — Boutons de style d'un nom (codes § en tête du nom) : couleur (clic = suivante, les 16 couleurs puis aucune), gras,
     * italique, brouillé (nom illisible qui scintille). Le nom affiché au-dessus du boss et dans sa barre suit.
     */
    private void nameStyle(JsonObject o, String key) {
        String raw = HordeJson.str(o, key, "");
        int i = 0;
        Character color = null;
        boolean bold = false, italic = false, obf = false;
        while (i + 1 < raw.length() && raw.charAt(i) == '§') {
            char c = Character.toLowerCase(raw.charAt(i + 1));
            if (NAME_COLORS.indexOf(c) >= 0) color = c;
            else if (c == 'l') bold = true;
            else if (c == 'o') italic = true;
            else if (c == 'k') obf = true;
            else if (c != 'r') break;
            i += 2;
        }
        final String rest = raw.substring(i);
        final Character col = color;
        final boolean B = bold, I = italic, K = obf;
        java.util.function.BiConsumer<Character, boolean[]> put = (cc, f) -> {
            String s = (cc != null ? "§" + cc : "") + (f[0] ? "§l" : "") + (f[1] ? "§o" : "") + (f[2] ? "§k" : "") + rest;
            if (s.isBlank()) o.remove(key); else o.addProperty(key, s);
            changed();
            init();
        };
        fBtn(18, col != null ? "§" + col + "■" : "§7∅", () -> minecraft.setScreen(new ColorPickerScreen(this, col,
                cc -> put.accept(cc, new boolean[]{B, I, K})))).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.name_color"))));
        fBtn(16, (B ? "§e" : "§8") + "§lB", () -> put.accept(col, new boolean[]{!B, I, K}))
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.name_bold"))));
        fBtn(16, (I ? "§e" : "§8") + "§oI", () -> put.accept(col, new boolean[]{B, !I, K}))
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.name_italic"))));
        fBtn(16, (K ? "§e" : "§8") + "?", () -> put.accept(col, new boolean[]{B, I, !K}))
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.name_obf"))));
    }
    private int rowsFrom(int y) { return Math.max(3, (top + H - 26 - y) / 12); }

    // ─── Onglet Mobs ───

    private void buildMobs() {
        int ly = top + 46;
        if (rift()) { riftPhaseRow(top + 44); ly = top + 68; }
        mobList.place(listX(), ly, 134, rowsFrom(ly));
        int by = mobList.bottom() + 4, bx = listX();
        button(bx, by, 22, "§a+", () -> { mobs().add(HordeJson.newMob()); selMob = mobs().size() - 1; changed(); init(); });
        JsonObject m = at(mobs(), selMob);
        button(bx + 24, by, 22, "📋", () -> { if (m != null) copyJson(m, com.wavesurvivor.i18n.WSLang.t("ui.mob") + HordeJson.displayName(m) + " »"); }).active = m != null;
        button(bx + 48, by, 22, "📥", () -> {
            JsonObject o = clipboard();
            if (!HordeJson.looksLikeMob(o)) { status = com.wavesurvivor.i18n.WSLang.t("ui.le_presse_papiers_ne_contient_pas_de_mob"); return; }
            if (!o.has("base_count") && o.has("count")) o.addProperty("base_count", HordeJson.num(o, "count", 1));
            mobs().add(o);
            selMob = mobs().size() - 1;
            status = com.wavesurvivor.i18n.WSLang.t("ui.mob_3127") + HordeJson.displayName(o) + com.wavesurvivor.i18n.WSLang.t("ui.colle");
            changed();
            init();
        });
        button(bx + 72, by, 22, "§c🗑", () -> { if (m == null) return; mobs().remove(selMob); selMob = Math.min(selMob, mobs().size() - 1); changed(); init(); })
                .active = m != null;
        button(bx + 96, by, 18, "↑", () -> selMob = move(mobs(), selMob, -1)).active = m != null && selMob > 0;
        button(bx + 116, by, 18, "↓", () -> selMob = move(mobs(), selMob, 1)).active = m != null && selMob < mobs().size() - 1;
        // Mode Kingdom : ajoute 3 unités de siège prêtes à l'emploi (modifiables comme n'importe quel monstre)
        if (kingdom()) {
            button(bx, by + 22, 134, com.wavesurvivor.i18n.WSLang.t("ui.kgd.add_siege"), () -> {
                String[] presets = {
                        "{\"entity_type\":\"minecraft:ravager\",\"custom_name\":\"§6§l🐏 Bélier\",\"base_count\":2,\"count_increment\":1,\"min_wave\":2,\"max_wave\":0,\"max_health\":90,\"attack_damage\":8,\"movement_speed\":0.24,\"knockback_resistance\":1.0,\"override_stats\":true,\"siege_role\":\"ram\"}",
                        "{\"entity_type\":\"minecraft:creeper\",\"custom_name\":\"§c§l💣 Sapeur\",\"base_count\":3,\"count_increment\":1,\"min_wave\":2,\"max_wave\":0,\"max_health\":24,\"movement_speed\":0.3,\"override_stats\":true,\"siege_role\":\"sapper\"}",
                        "{\"entity_type\":\"minecraft:spider\",\"custom_name\":\"§a§l🕷 Grimpeur\",\"base_count\":3,\"count_increment\":1,\"min_wave\":2,\"max_wave\":0,\"max_health\":24,\"attack_damage\":4,\"movement_speed\":0.33,\"override_stats\":true,\"siege_role\":\"climber\"}",
                        "{\"entity_type\":\"minecraft:pillager\",\"custom_name\":\"§c§l🚩 Porte-étendard\",\"base_count\":1,\"count_increment\":0,\"min_wave\":3,\"max_wave\":0,\"max_health\":40,\"attack_damage\":4,\"movement_speed\":0.27,\"override_stats\":true,\"siege_role\":\"banner\"}"
                };
                for (String presetJson : presets) mobs().add(com.google.gson.JsonParser.parseString(presetJson).getAsJsonObject());
                selMob = mobs().size() - 1;
                status = com.wavesurvivor.i18n.WSLang.t("ui.kgd.siege_added");
                changed();
                init();
            });
        }

        if (m == null) {
            label(detailX(), ly + 20, com.wavesurvivor.i18n.WSLang.t("ui.selectionne_un_mob_a_gauche_ou_ajoute_en"));
            label(detailX(), ly + 32, com.wavesurvivor.i18n.WSLang.t("ui.colle_un_mob_copie_meme_depuis_une_autre"));
            return;
        }
        buildEntityForm(m, true, detailX(), ly);
    }

    private int move(JsonArray a, int sel, int dir) {
        int j = sel + dir;
        if (sel < 0 || j < 0 || j >= a.size()) return sel;
        JsonElement tmp = a.get(sel);
        a.set(sel, a.get(j));
        a.set(j, tmp);
        changed();
        final int nj = j;
        Minecraft.getInstance().tell(this::init);
        return nj;
    }

    /** Fiche d'un mob (isMob) ou d'une entité de vague spéciale. Hauteur fixe : 78 + équipement 30 + loot. */
    private void buildEntityForm(JsonObject m, boolean isMob, int x, int y) {
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.type_a1fa"));
        text(x + 44, y, 104, HordeJson.str(m, "entity_type", ""), s -> m.addProperty("entity_type", s.trim()));
        listBtn(x + 151, y - 1, HordeJson.str(m, "entity_type", ""), id -> m.addProperty("entity_type", id));
        eggBtn(x + 170, y - 1, id -> m.addProperty("entity_type", id));
        button(x + 198, y - 1, 16, "◀", () -> { cycleType(m, -1); init(); });
        button(x + 216, y - 1, 16, "▶", () -> { cycleType(m, 1); init(); });
        if (customEntities.contains(HordeJson.str(m, "entity_type", ""))) forkButtons(m, "entity_type", x + 236, y - 1);
        y += 18;
        boolean customType = customEntities.contains(HordeJson.str(m, "entity_type", ""));
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.nom"));
        text(x + 44, y, customType ? 118 : 190, HordeJson.str(m, "custom_name", ""), s -> m.addProperty("custom_name", s));
        if (customType) {
            boolean ov = HordeJson.bool(m, "override_stats", false);
            button(x + 166, y - 1, 70, ov ? com.wavesurvivor.i18n.WSLang.t("ui.stats_horde") : com.wavesurvivor.i18n.WSLang.t("ui.stats_entite"), () -> {
                m.addProperty("override_stats", !HordeJson.bool(m, "override_stats", false));
                changed();
                init();
            });
        }
        // 🔗 Synchroniser : même mob ailleurs dans la horde (onglet Mobs + vagues spéciales)
        List<JsonObject> twins = twinsOf(m);
        if (!twins.isEmpty()) {
            button(x + 238, y - 1, 36, "§b🔗 " + twins.size(), () -> {
                for (JsonObject t : twinsOf(m)) syncInto(m, t);
                status = com.wavesurvivor.i18n.WSLang.t("ui.equipement_loot_et_stats_copies_vers") + twins.size() + com.wavesurvivor.i18n.WSLang.t("ui.autre_s") + HordeJson.displayName(m)
                        + com.wavesurvivor.i18n.WSLang.t("ui.nombres_inchanges");
                changed();
                init();
            });
        }
        y += 20;
        if (!entityLite) {
        flow(x, y);
        if (isMob) {
            fl(kt("ui.nombre", "ui.kgd.weight"));
            fInt(26, HordeJson.num(m, "base_count", 1), v -> m.addProperty("base_count", Math.max(0, v)));
            fl(kt("ui.vague_114f", "ui.kgd.per_assault"));
            fInt(24, HordeJson.num(m, "count_increment", 0), v -> m.addProperty("count_increment", v));
            fl(kt("ui.vagues_a678", "ui.kgd.assaults"));
            fInt(24, HordeJson.num(m, "min_wave", 0), v -> m.addProperty("min_wave", Math.max(0, v)));
            fl("→");
            fInt(24, HordeJson.num(m, "max_wave", 0), v -> m.addProperty("max_wave", Math.max(0, v)));
        } else {
            fl(com.wavesurvivor.i18n.WSLang.t("ui.nombre"));
            fInt(26, HordeJson.num(m, "count", 1), v -> m.addProperty("count", Math.max(0, v)));
        }
        y += 18;
        }
        // Mode Kingdom : Gardien des Portes + rôle de siège (Bélier / Sapeur / Grimpeur)
        if (isMob && !entityLite && (kingdom() || (rift() && riftPhase == 1))) {
            flow(x, y);
            boolean isGuardian = HordeJson.bool(m, "kingdom_guardian", false);
            fBtn(74, (isGuardian ? "§6§l⛨ " : "§8⛨ ") + com.wavesurvivor.i18n.WSLang.t("ui.kgd.guardian"), () -> {
                m.addProperty("kingdom_guardian", !HordeJson.bool(m, "kingdom_guardian", false));
                changed();
                init();
            });
            fl(com.wavesurvivor.i18n.WSLang.t("ui.kgd.siege_role"));
            String siegeRoleKey = HordeJson.str(m, "siege_role", "");
            fBtn(96, siegeRoleKey.isEmpty() ? com.wavesurvivor.i18n.WSLang.t("ui.kgd.role_none") : com.wavesurvivor.i18n.WSLang.t("kingdom.role." + siegeRoleKey), () -> {
                String[] roles = {"", "ram", "sapper", "climber", "banner"};
                int roleIdx = java.util.Arrays.asList(roles).indexOf(HordeJson.str(m, "siege_role", ""));
                m.addProperty("siege_role", roles[(roleIdx + 1) % roles.length]);
                changed();
                init();
            });
            y += 18;
        }
        // Mode Kingdom : Portes d'où sort cette unité (toutes, ou une sélection de Portes numérotées)
        if (kingdom() && !entityLite) {
            java.util.Set<Integer> sel = parseGates(HordeJson.str(m, "gates", ""));
            flow(x, y);
            fl(t("ui.kgd.unit_gates"));
            fBtn(54, (sel.isEmpty() ? "§a§l✔ " : "§7") + t("ui.kgd.gates_all"), () -> {
                m.addProperty("gates", "");
                changed();
                init();
            });
            for (int gi = 1; gi <= editorGateCount(); gi++) {
                final int gn = gi;
                fBtn(22, (sel.contains(gi) ? "§e§l" : "§8") + gi, () -> {
                    java.util.Set<Integer> s2 = parseGates(HordeJson.str(m, "gates", ""));
                    if (!s2.remove(gn)) s2.add(gn);
                    StringBuilder sb = new StringBuilder();
                    for (int v : s2) sb.append(sb.length() > 0 ? "," : "").append(v);
                    m.addProperty("gates", sb.toString());
                    changed();
                    init();
                });
            }
            y += 18;
        }
        flow(x, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.pv"));
        fDbl(34, HordeJson.dbl(m, "max_health", 20), v -> m.addProperty("max_health", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.degats_3efd"));
        fDbl(30, HordeJson.dbl(m, "attack_damage", 3), v -> m.addProperty("attack_damage", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.vitesse"));
        fDbl(40, HordeJson.dbl(m, "movement_speed", 0.23), v -> m.addProperty("movement_speed", v));
        // Taille (mod Pehkui, optionnel) : 1 = normale
        fl(t("ui.scale"));
        fDbl(30, HordeJson.dbl(m, "scale", 1.0), v -> m.addProperty("scale", Math.max(0.1, Math.min(10.0, v))));
        if (!com.wavesurvivor.compat.PehkuiCompat.isLoaded()) fl(t("ui.scale_needs_pehkui"));
        y += 22;
        if (!entityLite) {
        // Briseur de Monolithe : ignore les joueurs, ne vise que le Monolithe (sans créer d'entité custom)
        toggle(x, y, 190, t("ui.unit.targets_altar"), m, "targets_altar", false);
        label(x + 196, y + 4, t("ui.unit.targets_altar_hint"));
        y += 20;
        // Bâtiments : frappe le Monolithe / les murs / les tours à portée ; dégâts par coup (et par explosion)
        toggle(x, y, 172, t("ui.unit.attack_buildings"), m, "attack_buildings", false);
        flow(x + 178, y);
        fl(t("ui.unit.building_damage"));
        fDbl(30, HordeJson.dbl(m, "building_damage", 0), v -> m.addProperty("building_damage", Math.max(0, v)));
        fl(t("ui.unit.building_hint"));
        y += 20;
        }
        // Compétences de l'unité : ◀ n/N ▶ ✎ (réglages propres) ✖ · ＋ menu déroulant (recherche + description)
        JsonArray usk = m.has("skills") && m.get("skills").isJsonArray() ? m.getAsJsonArray("skills") : new JsonArray();
        flow(x, y);
        fl(t("ui.unit.skills"));
        String uSel = null;
        if (usk.isEmpty()) {
            fl(t("ui.skillov.none"));
        } else {
            unitSkillSel = Math.max(0, Math.min(unitSkillSel, usk.size() - 1));
            final int ui = unitSkillSel;
            uSel = usk.get(ui).getAsString();
            final String un = uSel;
            boolean uCustom = m.has("skillOverrides") && m.get("skillOverrides").isJsonObject() && m.getAsJsonObject("skillOverrides").has(un);
            fBtn(14, "◀", () -> { unitSkillSel = (unitSkillSel - 1 + usk.size()) % usk.size(); init(); });
            fl("§f" + (ui + 1) + "/" + usk.size());
            fBtn(14, "▶", () -> { unitSkillSel = (unitSkillSel + 1) % usk.size(); init(); });
            String shown = font.width(un) > 96 ? font.plainSubstrByWidth(un, 90) + "…" : un;
            Button ub = fBtn(118, (uCustom ? "§e✎ " : "§d✎ ") + shown, () -> openUnitSkillOverrides(m, un));
            ub.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(unitSkillTip(un))));
            fBtn(16, "§c✖", () -> {
                JsonArray cur = m.getAsJsonArray("skills");
                for (int i = 0; i < cur.size(); i++) if (cur.get(i).getAsString().equals(un)) { cur.remove(i); break; }
                if (m.has("skillOverrides") && m.get("skillOverrides").isJsonObject()) {
                    boolean still = false;
                    for (JsonElement el : cur) if (el.getAsString().equals(un)) still = true;
                    if (!still) m.getAsJsonObject("skillOverrides").remove(un);
                    if (m.getAsJsonObject("skillOverrides").size() == 0) m.remove("skillOverrides");
                }
                if (cur.isEmpty()) m.remove("skills");
                unitSkillSel = Math.max(0, ui - 1);
                changed();
                init();
            });
        }
        if (!skillDefs().isEmpty()) fBtn(150, t("ui.skill.add_pick"), () -> openUnitSkillPicker(m));
        y += 18;
        if (uSel != null) {
            JsonObject def = skillDef(uSel);
            String td = def == null ? "" : CustomEntityEditorScreen.typeDesc(HordeJson.str(def, "skillType", ""));
            if (!td.isEmpty()) {
                String line = "ℹ " + td;
                int maxW = left + W - 14 - x;
                if (font.width(line) > maxW) line = font.plainSubstrByWidth(line, maxW - 6) + "…";
                label(x, y, "§8" + line);
                y += 11;
            }
        }
        setForm(m, "equipment", "loot_table", x, y + 10, customEntities.contains(HordeJson.str(m, "entity_type", "")));
        // Interrupteurs de drop d'équipement (à droite des 6 cases)
        int bx = x + 6 * EQUIP_STEP + 6, byy = formEquipY + 11;
        boolean noWeapon = HordeJson.bool(m, "no_weapon_drop", false);
        boolean noArmor = HordeJson.bool(m, "no_armor_drop", false);
        button(bx, byy, 92, com.wavesurvivor.i18n.WSLang.t("ui.drop_armes") + (noWeapon ? com.wavesurvivor.i18n.WSLang.t("ui.non_0835") : com.wavesurvivor.i18n.WSLang.t("ui.oui_f7a6")), () -> {
            m.addProperty("no_weapon_drop", !HordeJson.bool(m, "no_weapon_drop", false));
            changed();
            init();
        });
        button(bx + 96, byy, 96, com.wavesurvivor.i18n.WSLang.t("ui.drop_armure") + (noArmor ? com.wavesurvivor.i18n.WSLang.t("ui.non_0835") : com.wavesurvivor.i18n.WSLang.t("ui.oui_f7a6")), () -> {
            m.addProperty("no_armor_drop", !HordeJson.bool(m, "no_armor_drop", false));
            changed();
            init();
        });
    }

    private void cycleType(JsonObject m, int dir) {
        String cur = HordeJson.str(m, "entity_type", "");
        String t = cycle(allTypes, cur, dir);
        m.addProperty("entity_type", t);
        String name = HordeJson.str(m, "custom_name", "");
        if (name.isBlank() || name.equalsIgnoreCase(pretty(cur))) m.addProperty("custom_name", pretty(t));
        changed();
    }

    // ─── Bloc équipement + loot (mobs, entités de vague, boss) ───

    private void setForm(JsonObject owner, String equipKey, String lootKey, int x, int equipY, boolean isCustom) {
        formOwner = owner;
        formEquipKey = equipKey;
        formLootKey = lootKey;
        formX = x;
        formEquipY = equipY;
        formLootY = equipY + 30;
        formIsCustom = isCustom;
        buildLoot();
    }

    private int lootRows() { return Math.max(1, (top + H - 8 - (formLootY + 14)) / 17); }

    private void buildLoot() {
        JsonObject m = formOwner;
        int x = formX, y = formLootY, c = x + LOOT_COL;
        button(c + 60, y - 2, 50, com.wavesurvivor.i18n.WSLang.t("ui.loot_ab8d"), () -> openPicker(com.wavesurvivor.i18n.WSLang.t("ui.ajouter_au_loot"), id -> {
            JsonObject l = new JsonObject();
            l.addProperty("item", id);
            l.addProperty("minQty", 1);
            l.addProperty("maxQty", 1);
            l.addProperty("chance", 50);
            HordeJson.arr(m, formLootKey).add(l);
            changed();
            init();
        }));
        JsonArray loot = HordeJson.arr(m, formLootKey);
        int rows = lootRows();
        lootScroll = Math.max(0, Math.min(lootScroll, Math.max(0, loot.size() - rows)));
        for (int i = 0; i < rows && i + lootScroll < loot.size(); i++) {
            final int idx = i + lootScroll;
            JsonObject l = at(loot, idx);
            if (l == null) continue;
            int ly = y + 14 + i * 17;
            intBox(c, ly, 24, HordeJson.num(l, "minQty", 1), v -> l.addProperty("minQty", Math.max(0, v)));
            intBox(c + 34, ly, 24, HordeJson.num(l, "maxQty", 1), v -> l.addProperty("maxQty", Math.max(0, v)));
            dblBox(c + 68, ly, 32, HordeJson.dbl(l, "chance", 50), v -> l.addProperty("chance", Math.min(100, v)));
            button(c + 114, ly - 1, 16, "§c✖", () -> { loot.remove(idx); changed(); init(); });
        }
        if (loot.size() > rows) {
            button(c + 134, y + 14, 14, "▲", () -> { lootScroll--; init(); }).active = lootScroll > 0;
            button(c + 134, y + 14 + (rows - 1) * 17, 14, "▼", () -> { lootScroll++; init(); }).active = lootScroll + rows < loot.size();
        }
    }

    /** Colonne des quantités du loot (le nom de l'objet occupe l'espace avant). */
    private static final int LOOT_COL = 132;
    private static final int EQUIP_STEP = 24;
    private List<Component> formTooltip = null;

    private void renderForm(GuiGraphics g, int mx, int my) {
        formTooltip = null;
        JsonObject m = formOwner;
        if (m == null) return;
        if (formIsCustom) {
            boolean ov = formOwner.has("override_stats") && HordeJson.bool(formOwner, "override_stats", false);
            g.drawString(font, com.wavesurvivor.i18n.WSLang.t("ui.equipement_ici_remplace_loot_s_ajoute") + (ov ? com.wavesurvivor.i18n.WSLang.t("ui.stats_de_la_horde") : com.wavesurvivor.i18n.WSLang.t("ui.stats_de_l_entite")),
                    formX, formEquipY - 10, 0xFFFFFFFF);
        }
        g.drawString(font, com.wavesurvivor.i18n.WSLang.t("ui.equipement_survol_emplacement_clic_chois"), formX, formEquipY, 0xFFFFFFFF);
        JsonObject eq = HordeJson.obj(m, formEquipKey);
        for (int s = 0; s < 6; s++) {
            int ex = formX + s * EQUIP_STEP, ey = formEquipY + 10;
            boolean hov = mx >= ex && mx < ex + 18 && my >= ey && my < ey + 18;
            g.fill(ex, ey, ex + 18, ey + 18, hov ? 0xFF45455A : 0xFF2A2A30);
            g.fill(ex, ey, ex + 18, ey + 1, 0xFF555560);
            JsonObject slot = eq.has(EQUIP_SLOTS[s]) && eq.get(EQUIP_SLOTS[s]).isJsonObject() ? eq.getAsJsonObject(EQUIP_SLOTS[s]) : null;
            String id = slot != null ? HordeJson.str(slot, "item", "") : "";
            ItemStack st = id.isBlank() ? ItemStack.EMPTY : LootItems.resolve(id, 1);
            if (!st.isEmpty()) g.renderItem(st, ex + 1, ey + 1);
            if (hov) {
                formTooltip = new ArrayList<>();
                formTooltip.add(Component.literal("§e" + com.wavesurvivor.i18n.WSLang.t(EQUIP_LABELS[s])));
                formTooltip.add(st.isEmpty() ? Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.vide_b333")) : st.getHoverName());
            }
        }
        g.drawString(font, com.wavesurvivor.i18n.WSLang.t("ui.loot"), formX, formLootY, 0xFFFFFFFF);
        int c = formX + LOOT_COL;
        g.drawString(font, "§8min", c + 2, formLootY, 0xFFFFFFFF);
        g.drawString(font, "§8max", c + 36, formLootY, 0xFFFFFFFF);
        JsonArray loot = HordeJson.arr(m, formLootKey);
        int rows = lootRows();
        for (int i = 0; i < rows && i + lootScroll < loot.size(); i++) {
            JsonObject l = at(loot, i + lootScroll);
            if (l == null) continue;
            int ly = formLootY + 14 + i * 17;
            ItemStack st = LootItems.resolve(HordeJson.str(l, "item", ""), 1);
            if (st.isEmpty()) st = new ItemStack(Items.BARRIER);
            g.renderItem(st, formX, ly - 2);
            String nm = st.getHoverName().getString();
            if (font.width(nm) > LOOT_COL - 26) nm = font.plainSubstrByWidth(nm, LOOT_COL - 30) + "…";
            g.drawString(font, "§f" + nm, formX + 18, ly + 3, 0xFFFFFFFF);
            g.drawString(font, "§8–", c + 27, ly + 3, 0xFFFFFFFF);
            g.drawString(font, "§8%", c + 103, ly + 3, 0xFFFFFFFF);
        }
        if (loot.isEmpty()) g.drawString(font, com.wavesurvivor.i18n.WSLang.t("ui.aucun_loot"), formX, formLootY + 16, 0xFFFFFFFF);
    }

    private boolean clickForm(double mx, double my, int button) {
        JsonObject m = formOwner;
        if (m == null) return false;
        for (int s = 0; s < 6; s++) {
            int ex = formX + s * EQUIP_STEP, ey = formEquipY + 10;
            if (mx >= ex && mx < ex + 18 && my >= ey && my < ey + 18) {
                final String slot = EQUIP_SLOTS[s];
                final String key = formEquipKey;
                if (button == 1) {
                    HordeJson.obj(m, key).remove(slot);
                    changed();
                } else {
                    openPicker(com.wavesurvivor.i18n.WSLang.t("ui.equipement") + com.wavesurvivor.i18n.WSLang.t(EQUIP_LABELS[s]), id -> {
                        JsonObject e = new JsonObject();
                        e.addProperty("item", id);
                        e.addProperty("dropChance", 5);
                        HordeJson.obj(m, key).add(slot, e);
                        changed();
                    });
                }
                return true;
            }
        }
        return false;
    }

    // ─── Onglet Vagues spéciales ───

    private void buildSpecials() {
        JsonObject cd = cd();
        int y0 = top + 46;
        if (rift()) { riftPhaseRow(top + 44); y0 = top + 68; }
        // Faille : la Horde garde ses réglages ; les autres phases ont les leurs (objet « rift »)
        boolean phased = rift() && riftPhase > 0;
        JsonObject spTgt = phased ? HordeJson.obj(cd, "rift") : cd;
        String spOn = phased ? RIFT_PH[riftPhase] + "SpecialOn" : "useSpecialWaves";
        String spCh = phased ? RIFT_PH[riftPhase] + "SpecialChance" : "specialWaveChance";
        toggle(listX(), y0, 134, com.wavesurvivor.i18n.WSLang.t("ui.speciales_5feb"), spTgt, spOn, false);
        String spLbl = rift() ? t("ui.rift.special_chance_" + riftPhase) : kt("ui.chance_qu_une_vague_soit_speciale", "ui.kgd.special_chance");
        label(detailX(), y0 + 4, spLbl);
        int spX = detailX() + Math.max(176, font.width(spLbl) + 6);   // la case suit le texte (libellés longs de la Faille)
        intBox(spX, y0 + 1, 26, HordeJson.num(spTgt, spCh, 35),
                v -> spTgt.addProperty(spCh, Math.max(0, Math.min(100, v))));
        label(spX + 30, y0 + 4, "%");

        int ly = y0 + 22;
        specialList.place(listX(), ly, 134, rowsFrom(ly));
        int by = specialList.bottom() + 4, bx = listX();
        JsonObject s = special();
        button(bx, by, 22, "§a+", () -> {
            JsonObject w = new JsonObject();
            w.addProperty("name", com.wavesurvivor.i18n.WSLang.t("ui.nouvelle_vague"));
            w.addProperty("chance", 10);
            w.addProperty("excludedWaves", "1");
            w.add("entities", new JsonArray());
            specials().add(w);
            selSpecial = specials().size() - 1;
            selSpecialEnt = -1;
            changed();
            init();
        });
        button(bx + 24, by, 22, "📋", () -> { if (s != null) copyJson(s, com.wavesurvivor.i18n.WSLang.t("ui.vague_f938") + HordeJson.str(s, "name", "") + " »"); }).active = s != null;
        button(bx + 48, by, 22, "📥", () -> {
            JsonObject o = clipboard();
            if (o == null || !o.has("entities") || !o.get("entities").isJsonArray()) {
                status = com.wavesurvivor.i18n.WSLang.t("ui.le_presse_papiers_ne_contient_pas_de_vag");
                return;
            }
            specials().add(o);
            selSpecial = specials().size() - 1;
            selSpecialEnt = -1;
            status = com.wavesurvivor.i18n.WSLang.t("ui.vague_a964") + HordeJson.str(o, "name", "") + com.wavesurvivor.i18n.WSLang.t("ui.collee");
            changed();
            init();
        });
        button(bx + 72, by, 22, "§c🗑", () -> {
            if (s == null) return;
            specials().remove(selSpecial);
            selSpecial = Math.min(selSpecial, specials().size() - 1);
            selSpecialEnt = -1;
            changed();
            init();
        }).active = s != null;

        if (s == null) {
            label(detailX(), ly + 20, com.wavesurvivor.i18n.WSLang.t("ui.selectionne_une_vague_speciale_ou_crees"));
            label(detailX(), ly + 32, com.wavesurvivor.i18n.WSLang.t("ui.poids_0_desactivee_plus_le_poids_est_gra"));
            return;
        }

        int x = detailX();
        JsonObject ent = at(specialEnts(), selSpecialEnt);
        if (ent == null) {
            label(x, ly + 3, com.wavesurvivor.i18n.WSLang.t("ui.nom"));
            text(x + 34, ly, 140, HordeJson.str(s, "name", ""), v -> s.addProperty("name", v));
            label(x + 180, ly + 3, com.wavesurvivor.i18n.WSLang.t("ui.poids_ae90"));
            intBox(x + 212, ly, 26, HordeJson.num(s, "chance", 10), v -> s.addProperty("chance", Math.max(0, v)));
            // Vagues où cette vague spéciale ne peut pas tomber (par défaut la 1re)
            label(x, ly + 23, com.wavesurvivor.i18n.WSLang.t("ui.special_excluded"));
            text(x + 92, ly + 20, 70, HordeJson.str(s, "excludedWaves", "1"), v -> s.addProperty("excludedWaves", v.trim()));
            label(x + 168, ly + 23, com.wavesurvivor.i18n.WSLang.t("ui.special_excluded_hint"));
            label(x, ly + 42, com.wavesurvivor.i18n.WSLang.t("ui.composition_clic_editer_une_entite"));
            int ey = ly + 54;
            specialEntList.place(x, ey, 200, Math.max(3, (top + H - 30 - ey) / 12));
            int eb = specialEntList.bottom() + 4;
            button(x, eb, 60, com.wavesurvivor.i18n.WSLang.t("ui.entite_950b"), () -> {
                JsonObject e = HordeJson.newMob();
                e.remove("base_count"); e.remove("count_increment"); e.remove("min_wave"); e.remove("max_wave");
                e.addProperty("count", 3);
                specialEnts().add(e);
                selSpecialEnt = specialEnts().size() - 1;
                changed();
                init();
            });
            button(x + 62, eb, 70, com.wavesurvivor.i18n.WSLang.t("ui.coller_mob"), () -> {
                JsonObject o = clipboard();
                if (!HordeJson.looksLikeMob(o)) { status = com.wavesurvivor.i18n.WSLang.t("ui.le_presse_papiers_ne_contient_pas_de_mob"); return; }
                if (!o.has("count")) o.addProperty("count", Math.max(1, HordeJson.num(o, "base_count", 1)));
                specialEnts().add(o);
                status = "§a📥 « " + HordeJson.displayName(o) + com.wavesurvivor.i18n.WSLang.t("ui.ajoute_a_la_vague");
                changed();
                init();
            });
        } else {
            button(x, ly - 1, 80, com.wavesurvivor.i18n.WSLang.t("ui.composition"), () -> { selSpecialEnt = -1; init(); });
            button(x + 84, ly - 1, 22, "📋", () -> copyJson(ent, com.wavesurvivor.i18n.WSLang.t("ui.entite_e8cc") + HordeJson.displayName(ent) + " »"));
            button(x + 108, ly - 1, 22, "§c🗑", () -> {
                specialEnts().remove(selSpecialEnt);
                selSpecialEnt = -1;
                changed();
                init();
            });
            label(x + 136, ly + 3, "§8" + HordeJson.str(s, "name", "").trim());
            buildEntityForm(ent, false, x, ly + 18);
        }
    }

    // ─── Onglet Boss ───

    // ─── Onglet Chaos › ❄ Tempête (zone de tempête réglable : durée, dégâts, vent, abris, effets) ───

    /** 1.7 — Séisme : rayon, durée, alerte, dégâts, secousses, fissures, éboulis, secousse de caméra. */
    private void buildQuakeForm(JsonObject ev, int x, int fy) {
        flow(x, fy);
        fl(t("ui.storm.radius"));
        fInt(26, (int) HordeJson.dbl(ev, "radius", 40), v -> ev.addProperty("radius", Math.max(4, v)));
        fl(t("ui.storm.duration"));
        fInt(26, HordeJson.num(ev, "quakeDuration", 8), v -> ev.addProperty("quakeDuration", Math.max(3, v)));
        fl(t("ui.storm.warning"));
        fInt(22, HordeJson.num(ev, "quakeWarning", 4), v -> ev.addProperty("quakeWarning", Math.max(0, v)));
        fy += 18;
        flow(x, fy);
        fl(t("ui.quake.damage"));
        fDbl(28, HordeJson.dbl(ev, "quakeDamage", 3.0), v -> ev.addProperty("quakeDamage", Math.max(0, v)));
        fl(t("ui.quake.jolt"));
        fDbl(28, HordeJson.dbl(ev, "quakeJolt", 0.35), v -> ev.addProperty("quakeJolt", Math.max(0, Math.min(2, v))));
        fl(t("ui.quake.shake"));
        fDbl(24, HordeJson.dbl(ev, "quakeShake", 1.0), v -> ev.addProperty("quakeShake", Math.max(0, Math.min(5, v))));
        fy += 18;
        flow(x, fy);
        fl(t("ui.quake.cracks"));
        fInt(22, HordeJson.num(ev, "quakeCracks", 5), v -> ev.addProperty("quakeCracks", Math.max(0, Math.min(50, v))));
        fl(t("ui.quake.rubble"));
        fInt(22, HordeJson.num(ev, "quakeRubble", 6), v -> ev.addProperty("quakeRubble", Math.max(0, Math.min(40, v))));
        fy += 24;
        label(x, fy, t("ui.quake.hint"));
    }

    /** 1.9 — Événements du désert : nombre, rayon, durée, intensité, et phase (Assaut / Calme) en mode Kingdom. */
    private void buildDesertForm(JsonObject ev, String type, int x, int fy) {
        flow(x, fy);
        fl(t("ui.desert.count"));
        fInt(22, HordeJson.num(ev, "count", 3), v -> ev.addProperty("count", Math.max(1, Math.min(40, v))));
        if ("sables_mouvants".equals(type)) {
            fl(t("ui.desert.radius"));
            fInt(22, (int) HordeJson.dbl(ev, "radius", 5), v -> ev.addProperty("radius", Math.max(2, Math.min(12, v))));
        }
        fl(t("ui.desert.duration"));
        fInt(26, HordeJson.num(ev, "desertDuration", 60), v -> ev.addProperty("desertDuration", Math.max(5, v)));
        fy += 18;
        flow(x, fy);
        fl(t("ui.desert.intensity"));
        fDbl(24, HordeJson.dbl(ev, "desertIntensity", 1.0), v -> ev.addProperty("desertIntensity", Math.max(0.2, Math.min(5, v))));
        fl(t("ui.desert.phase"));
        String ph = HordeJson.str(ev, "phase", "");
        fBtn(70, t("ui.desert.phase." + ("assaut".equals(ph) ? "assault" : "calme".equals(ph) ? "calm" : "any")), () -> {
            String cur = HordeJson.str(ev, "phase", "");
            ev.addProperty("phase", "".equals(cur) ? "assaut" : "assaut".equals(cur) ? "calme" : "");
            changed();
            init();
        });
        if ("nuee".equals(type)) {
            fy += 18;
            label(x, fy + 3, t("ui.entite"));
            text(x + 44, fy, 120, HordeJson.str(ev, "entityType", "scarabee"), v -> { ev.addProperty("entityType", v.trim()); ev.addProperty("isCustomEntity", true); });
        }
        fy += 24;
        label(x, fy, t("ui.desert.hint." + type));
    }

    private void buildStormForm(JsonObject ev, int x, int fy) {
        flow(x, fy);
        fl(t("ui.storm.radius"));
        fInt(26, (int) HordeJson.dbl(ev, "radius", 40), v -> ev.addProperty("radius", Math.max(4, v)));
        fl(t("ui.storm.duration"));
        fInt(26, HordeJson.num(ev, "stormDuration", 40), v -> ev.addProperty("stormDuration", Math.max(3, v)));
        fl(t("ui.storm.warning"));
        fInt(22, HordeJson.num(ev, "stormWarning", 5), v -> ev.addProperty("stormWarning", Math.max(0, v)));
        fy += 18;
        flow(x, fy);
        fl(t("ui.storm.damage"));
        fDbl(28, HordeJson.dbl(ev, "stormDamage", 1.0), v -> ev.addProperty("stormDamage", Math.max(0, v)));
        fl(t("ui.storm.wind"));
        fDbl(30, HordeJson.dbl(ev, "stormWind", 0.0), v -> ev.addProperty("stormWind", Math.max(0, Math.min(0.2, v))));
        fl(t("ui.storm.shelter"));
        fDbl(24, HordeJson.dbl(ev, "stormShelterRadius", 4), v -> ev.addProperty("stormShelterRadius", Math.max(0, v)));
        fy += 18;
        toggle(x, fy, 120, t("ui.storm.freeze"), ev, "stormFreeze", true);
        label(x + 126, fy + 4, t("ui.storm.particle"));
        text(x + 176, fy, 130, HordeJson.str(ev, "stormParticle", "minecraft:snowflake"), v -> ev.addProperty("stormParticle", v.trim()));
        fy += 22;
        boolean coverMode = "cover".equalsIgnoreCase(HordeJson.str(ev, "stormShelterMode", "heat"));
        button(x, fy, 150, t(coverMode ? "ui.storm.mode_cover" : "ui.storm.mode_heat"), () -> {
            ev.addProperty("stormShelterMode", "cover".equalsIgnoreCase(HordeJson.str(ev, "stormShelterMode", "heat")) ? "heat" : "cover");
            changed();
            init();
        });
        boolean sandLook = "sand".equalsIgnoreCase(HordeJson.str(ev, "stormLook", "frost"));
        button(x + 154, fy, 74, t(sandLook ? "ui.storm.look_sand" : "ui.storm.look_frost"), () -> {
            ev.addProperty("stormLook", "sand".equalsIgnoreCase(HordeJson.str(ev, "stormLook", "frost")) ? "frost" : "sand");
            changed();
            init();
        });
        fy += 22;
        label(x, fy + 3, t("ui.storm.immune"));
        text(x + 112, fy, 194, HordeJson.str(ev, "stormImmuneItem", ""), v -> ev.addProperty("stormImmuneItem", v.trim()));
        fy += 22;
        label(x, fy + 3, t("ui.storm.shelters"));
        JsonArray sh = HordeJson.arr(ev, "stormShelter");
        StringBuilder csv = new StringBuilder();
        for (JsonElement e : sh) csv.append(csv.length() > 0 ? "," : "").append(e.getAsString());
        text(x + 112, fy, 194, csv.toString(), v -> {
            JsonArray na = new JsonArray();
            for (String s : v.split(",")) if (!s.isBlank()) na.add(s.trim());
            ev.add("stormShelter", na);
        });
        fy += 22;
        // Effets : joueurs exposés ou monstres de la horde
        JsonArray fxs = HordeJson.arr(ev, "effects");
        label(x, fy + 3, fxs.isEmpty() ? t("ui.storm.fx_default") : t("ui.storm.fx"));
        button(x + 230, fy - 1, 58, t("ui.effet"), () -> {
            JsonObject o = new JsonObject();
            o.addProperty("effect", "minecraft:slowness");
            o.addProperty("level", 1);
            o.addProperty("target", "joueurs");
            HordeJson.arr(ev, "effects").add(o);
            totemFxScroll = Math.max(0, HordeJson.arr(ev, "effects").size() - 1);
            changed();
            init();
        });
        int fy0 = fy + 18;
        int frows = Math.max(1, (top + H - 8 - fy0) / 18);
        totemFxScroll = Math.max(0, Math.min(totemFxScroll, Math.max(0, fxs.size() - frows)));
        for (int i = 0; i < frows && i + totemFxScroll < fxs.size(); i++) {
            final int idx = i + totemFxScroll;
            JsonObject o = at(fxs, idx);
            if (o == null) continue;
            int ry = fy0 + i * 18;
            text(x, ry, 118, HordeJson.str(o, "effect", ""), v -> o.addProperty("effect", v.trim()));
            button(x + 120, ry - 1, 14, "◀", () -> { o.addProperty("effect", cycle(List.of(EFFECTS), HordeJson.str(o, "effect", ""), -1)); changed(); init(); });
            button(x + 136, ry - 1, 14, "▶", () -> { o.addProperty("effect", cycle(List.of(EFFECTS), HordeJson.str(o, "effect", ""), 1)); changed(); init(); });
            label(x + 154, ry + 3, t("ui.niv_2bc6"));
            intBox(x + 176, ry, 20, HordeJson.num(o, "level", 1), v -> o.addProperty("level", Math.max(1, Math.min(10, v))));
            boolean onPlayers = !"monstres".equalsIgnoreCase(HordeJson.str(o, "target", "joueurs"));
            button(x + 200, ry - 1, 62, onPlayers ? t("ui.joueurs") : t("ui.monstres_70a5"), () -> {
                o.addProperty("target", "monstres".equalsIgnoreCase(HordeJson.str(o, "target", "joueurs")) ? "joueurs" : "monstres");
                changed();
                init();
            });
            button(x + 264, ry - 1, 16, "§c✖", () -> { fxs.remove(idx); changed(); init(); });
        }
        if (fxs.size() > frows) {
            button(x + 284, fy0 - 1, 14, "▲", () -> { totemFxScroll--; init(); }).active = totemFxScroll > 0;
            button(x + 284, fy0 + Math.max(0, frows - 1) * 18 - 1, 14, "▼", () -> { totemFxScroll++; init(); })
                    .active = totemFxScroll + frows < fxs.size();
        }
    }

    // ─── Onglet Boss › 👑 Boss Rush (réglages de la horde : vies, pause, boss retenus, Gantelet, récompenses…) ───

    private void buildBossRushSettings(int x, int y) {
        JsonObject br = HordeJson.obj(cd(), "bossRush");
        int half = 150;
        toggle(x, y, half, t("ui.br.enabled"), br, "enabled", true);
        toggle(x + half + 4, y, half, t("ui.br.gauntlet"), br, "gauntlet", true);
        y += 22;
        flow(x, y);
        fl(t("ui.br.lives"));
        fInt(26, HordeJson.num(br, "lives", 3), v -> br.addProperty("lives", Math.max(1, Math.min(20, v))));
        fl(t("ui.br.pause"));
        fInt(30, HordeJson.num(br, "pauseSeconds", 20), v -> br.addProperty("pauseSeconds", Math.max(5, Math.min(600, v))));
        fl(t("ui.br.limit"));
        fInt(30, HordeJson.num(br, "maxMinutes", 0), v -> br.addProperty("maxMinutes", Math.max(0, Math.min(600, v))));
        y += 22;
        toggle(x, y, half, t("ui.br.heal"), br, "healBetween", true);
        toggle(x + half + 4, y, half, t("ui.br.blessings"), br, "blessings", true);
        y += 22;
        toggle(x, y, half, t("ui.br.merchants"), br, "merchants", true);
        toggle(x + half + 4, y, half, t("ui.br.chests"), br, "supplyChests", true);
        y += 22;
        flow(x, y);
        fl(t("ui.br.gpct"));
        fDbl(30, HordeJson.dbl(br, "gauntletPercent", 15), v -> br.addProperty("gauntletPercent", Math.max(0, Math.min(200, v))));
        fl("%");
        fl(t("ui.br.top"));
        fInt(26, HordeJson.num(br, "topSize", 10), v -> br.addProperty("topSize", Math.max(1, Math.min(50, v))));
        y += 22;
        flow(x, y);
        fl(t("ui.br.prboss"));
        fInt(26, HordeJson.num(br, "prPerBoss", 3), v -> br.addProperty("prPerBoss", Math.max(0, Math.min(1000, v))));
        fl(t("ui.br.prwin"));
        fInt(30, HordeJson.num(br, "prVictory", 10), v -> br.addProperty("prVictory", Math.max(0, Math.min(10000, v))));
        y += 22;
        toggle(x, y, half, t("ui.br.unlock"), br, "requiresCompletion", true);
        toggle(x + half + 4, y, half, t("ui.br.leaderboard"), br, "leaderboardRewards", false);
        y += 24;
        label(x, y + 3, t("ui.br.waves"));
        text(x, y + 14, 200, HordeJson.str(br, "waves", ""), v -> br.addProperty("waves", v.trim()));
        y += 40;
        label(x, y, t("ui.br.hint"));
    }

    // ─── Onglet « 🏘 Invasion » (1.7) : déroulement et récompenses d'une invasion de village ───

    /** 2.0 — Onglet « La Faille » : réglages de la Faille (jalon 1 : ouverture et île de départ ; les phases s'ajouteront ici). */
    private void buildRiftSettings() {
        int x = left + 10, y = top + 48;
        if (!net.minecraftforge.fml.ModList.get().isLoaded("pehkui")) {
            labelWrap(x, y, t("ui.rift.need_pehkui"), W - 24);
            return;
        }
        flowWrap = true;   // les lignes trop longues passent à la ligne au lieu de déborder du panneau
        JsonObject r = HordeJson.obj(cd(), "rift");
        // 5 sous-onglets de même largeur, sur toute la largeur du panneau
        String[] subs = {"ui.rift.sub_start", "ui.rift.sub_siege", "ui.rift.sub_titan", "ui.rift.sub_champion", "ui.rift.sub_anim", "ui.rift.sub_skills", "ui.rift.sub_battle", "ui.rift.sub_meteors", "ui.rift.sub_islets", "ui.rift.sub_theme"};
        int bw = (W - 20 - 4 * (subs.length - 1)) / subs.length;
        for (int i = 0; i < subs.length; i++) {
            final int k = i;
            String lbl = fitText(t(subs[i]), bw - 8);
            button(x + i * (bw + 4), y - 2, bw, (riftSub == i ? "§e§l" : "§7") + lbl, () -> { riftSub = k; init(); });
        }
        y += 22;
        switch (riftSub) {
            case 1 -> buildRiftSiege(r, x, y);
            case 2 -> buildRiftTitan(r, x, y);
            case 3 -> buildRiftChampion(r, x, y);   // 2.2 : champion invoqué (entité, équipement, butin)
            case 4 -> buildRiftAnims(r, x, y);      // 2.2 : animations d'un Titan venu d'un autre mod
            case 5 -> buildRiftSkills(r, x, y);
            case 6 -> buildRiftBattle(r, x, y);
            case 7 -> buildRiftMeteors(r, x, y);
            case 8 -> buildRiftIslets(r, x, y);
            case 9 -> buildRiftTheme(r, x, y);   // 2.2 : thème de la horde (blocs, plans)
            default -> buildRiftStart(r, x, y);
        }
    }

    // ═══ 2.2 — Onglet « ⚑ Conquête » (mode conquest) : tous les réglages de la Conquête (objet « conquest » de la horde) ═══

    private boolean conquest() {
        try {
            return "conquest".equalsIgnoreCase(HordeJson.str(cd(), "mode", "waves"));
        } catch (Exception e) {
            return false;
        }
    }

    private static int conqSub = 0, conqPage = 0, conqTier = 0, conqTheme = 0, conqSchool = 0;
    private static boolean conqBosses = false;

    private JsonObject conq() { return HordeJson.obj(cd(), "conquest"); }

    /** Champ entier borné dans le flux. */
    private void cInt(JsonObject o, String lblKey, String key, int def, int min, int max, int w) {
        fl(t(lblKey));
        fInt(w, HordeJson.num(o, key, def), v -> o.addProperty(key, Math.max(min, Math.min(max, v))));
    }

    /** Champ décimal borné dans le flux. */
    private void cDbl(JsonObject o, String lblKey, String key, double def, double min, double max, int w) {
        fl(t(lblKey));
        fDbl(w, HordeJson.dbl(o, key, def), v -> o.addProperty(key, Math.max(min, Math.min(max, v))));
    }

    /** Sections de la Conquête (barre principale de l'éditeur pour une horde « conquest »). */
    private static final String[] CONQ_SECTIONS = {"ui.conq.tab.run", "ui.conq.tab.threat", "ui.conq.tab.objectives", "ui.conq.tab.map",
            "ui.conq.tab.events", "ui.conq.tab.banners", "ui.conq.tab.monsters", "ui.conq.tab.themes", "ui.conq.tab.loot", "ui.conq.tab.rooms",
            "ui.conq.tab.bless", "ui.conq.tab.arenas"};
    /** Onglets de la horde encore utiles en Conquête (stats des monstres, boss, autel, aperçu). */
    private static final int[] CONQ_HORDE_TABS = {T_GENERAL, T_MOBS, T_BOSS, T_ALTAR, T_PREVIEW};

    /**
     * Barre principale d'une horde de Conquête : les 11 sections + « ⚙ Horde ▸ » ; dans la partie Horde : « ◂ ⚑ Conquête » + Général,
     * Mobs, Boss, Autel, Aperçu. Largeurs selon le texte (rien de coupé), réduites ensemble si la place manque.
     */
    private void conquestTabBar() {
        boolean inConq = tab == T_MERCH;
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<Runnable> actions = new java.util.ArrayList<>();
        java.util.List<Boolean> current = new java.util.ArrayList<>();
        if (inConq) {
            for (int i = 0; i < CONQ_SECTIONS.length; i++) {
                final int k = i;
                labels.add(t(CONQ_SECTIONS[i]));
                actions.add(() -> { conqSub = k; conqPage = 0; conqKit = -1; conqElites = false; init(); });
                current.add(conqSub == i);
            }
            labels.add("§7" + t("ui.conq.tab.horde"));
            actions.add(() -> switchTab(T_GENERAL));
            current.add(false);
        } else {
            labels.add("§6" + t("ui.conq.tab.back"));
            actions.add(() -> switchTab(T_MERCH));
            current.add(false);
            for (int ht : CONQ_HORDE_TABS) {
                labels.add(com.wavesurvivor.i18n.WSLang.t(tabKey(ht)));
                actions.add(() -> switchTab(ht));
                current.add(tab == ht);
            }
        }
        int avail = W - 12, gap = 2, total = 0;
        int[] ws = new int[labels.size()];
        for (int i = 0; i < ws.length; i++) { ws[i] = font.width(labels.get(i)) + 12; total += ws[i] + gap; }
        double k = total > avail ? (double) avail / total : 1;
        int tx = left + 6;
        for (int i = 0; i < ws.length; i++) {
            int w = Math.max(24, (int) Math.floor(ws[i] * k));
            Runnable a = actions.get(i);
            Button b = addRenderableWidget(Button.builder(Component.literal(fitText(labels.get(i), w - 6)), bt -> a.run()).bounds(tx, top + 24, w, 16).build());
            b.active = !current.get(i);
            tx += w + gap;
        }
    }

    private void buildConquestSettings() {
        int x = left + 10, y = top + 48;
        flowWrap = true;
        JsonObject c = conq();
        String[] subs = {"ui.conq.sub_general", "ui.conq.sub_threat", "ui.conq.sub_objectives", "ui.conq.sub_map", "ui.conq.sub_events",
                "ui.conq.sub_banners", "ui.conq.sub_monsters", "ui.conq.sub_themes", "ui.conq.sub_loot", "ui.conq.sub_rooms", "ui.conq.sub_bless", "ui.conq.sub_arenas"};
        switch (conqSub) {
            case 1 -> conqThreat(c, x, y);
            case 2 -> conqObjectives(c, x, y);
            case 3 -> conqMap(c, x, y);
            case 4 -> conqEvents(c, x, y);
            case 5 -> conqBanners(c, x, y);
            case 6 -> conqMonsters(x, y);
            case 7 -> conqThemes(c, x, y);
            case 8 -> conqLoot(c, x, y);
            case 9 -> conqRooms(c, x, y);
            case 10 -> conqBlessings(c, x, y);
            case 11 -> conqArenas(c, x, y);   // 2.2 : arènes de boss
            default -> conqGeneral(c, x, y);
        }
    }

    // ─── 2.2 — Arènes de boss (structures ou gabarits d'un mod, posés à part, reliés par un portail) ───

    private static String arenaNewSrc = "", arenaNewId = "";
    private static boolean arenaNewTemplate;

    private void conqArenas(JsonObject c, int x, int y) {
        com.google.gson.JsonArray arr = c.has("arenas") && c.get("arenas").isJsonArray() ? c.getAsJsonArray("arenas") : new com.google.gson.JsonArray();
        if (!c.has("arenas")) c.add("arenas", arr);
        labelWrap(x, y, t("ui.conq.arenas_help"), W - 24);
        y += 24;
        colHeads(y, x, "ui.conq.arena_col_id", x + 130, "ui.conq.arena_col_source", x + 400, "ui.conq.arena_col_mod");
        y += 11;
        int rows = Math.max(3, (top + H - 90 - y) / 20), pages = Math.max(1, (arr.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        for (int k = 0; k < rows; k++) {
            int i = conqPage * rows + k;
            if (i >= arr.size()) break;
            JsonObject a = arr.get(i).getAsJsonObject();
            int ry = y + k * 20;
            String id = HordeJson.str(a, "id", "?");
            JsonObject src = a.has("source") && a.get("source").isJsonObject() ? a.getAsJsonObject("source") : new JsonObject();
            String type = HordeJson.str(src, "type", "structure"), sid = HordeJson.str(src, "id", "");
            label(x, ry + 5, "§f" + fitText(id, 124));
            label(x + 130, ry + 5, "§7" + t("ui.conq.arena_type_" + type) + " §f" + fitText(sid, 200));
            String mod = HordeJson.str(a, "requiresMod", "");
            boolean ok = mod.isEmpty() || net.minecraftforge.fml.ModList.get().isLoaded(mod);
            label(x + 400, ry + 5, (ok ? "§a" : "§c") + (mod.isEmpty() ? "—" : mod));
            button(x + 480, ry + 1, 60, "§b" + t("ui.conq.arena_test"), () -> {
                if (minecraft.player != null) minecraft.player.connection.sendCommand("ws conquest arena test " + id);
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.arena_test_tip"))));
            final int idx = i;
            button(x + 544, ry + 1, 18, "§c✖", () -> { arr.remove(idx); changed(); init(); });
        }
        if (pages > 1) {
            int py = y + rows * 20 + 2;
            button(x, py, 18, "◀", () -> { conqPage--; init(); });
            label(x + 24, py + 5, "§7" + (conqPage + 1) + " / " + pages);
            button(x + 60, py, 18, "▶", () -> { conqPage++; init(); });
        }
        // Ajout d'une arène perso
        int ay = top + H - 62;
        label(x, ay + 4, "§7" + t("ui.conq.arena_new"));
        int ax = x + font.width(t("ui.conq.arena_new")) + 6;
        text(ax, ay, 100, arenaNewId, s -> arenaNewId = s).setHint(Component.literal("§8id"));
        button(ax + 104, ay - 1, 80, "§7" + t(arenaNewTemplate ? "ui.conq.arena_type_template" : "ui.conq.arena_type_structure"),
                () -> { arenaNewTemplate = !arenaNewTemplate; init(); });
        text(ax + 188, ay, 190, arenaNewSrc, s -> arenaNewSrc = s).setHint(Component.literal("§8mod:structure"));
        button(ax + 382, ay - 1, 60, "§a+ " + t("ui.conq.arena_add"), () -> {
            String id = arenaNewId.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
            String src = arenaNewSrc.trim();
            if (id.isEmpty() || !src.contains(":")) return;
            JsonObject a = new JsonObject();
            a.addProperty("id", id);
            String ns = src.substring(0, src.indexOf(':'));
            if (!ns.equals("minecraft") && !ns.equals("wavesurvivor")) a.addProperty("requiresMod", ns);
            JsonObject s = new JsonObject();
            s.addProperty("type", arenaNewTemplate ? "template" : "structure");
            s.addProperty("id", src);
            a.add("source", s);
            a.addProperty("playerSpawn", "auto");
            a.addProperty("bossSpawn", "center");
            JsonObject strip = new JsonObject();
            strip.addProperty("containers", true);
            strip.addProperty("spawners", true);
            strip.addProperty("entities", true);
            strip.add("blocks", new com.google.gson.JsonArray());
            a.add("strip", strip);
            arr.add(a);
            arenaNewId = "";
            arenaNewSrc = "";
            changed();
            init();
        });
        hint(x, ay + 20, t("ui.conq.arena_hint"));
    }

    private void conqGeneral(JsonObject c, int x, int y) {
        y = sec(x, y, "ui.conq.sec_run");
        flow(x, y);
        cInt(c, "ui.conq.lives", "lives", 2, 0, 20, 24);
        cInt(c, "ui.conq.revive", "reviveSeconds", 5, 1, 60, 24);
        boolean mus = HordeJson.bool(c, "musicEnabled", true);
        fBtn(110, (mus ? "§a♫ " : "§8♫ ") + t(mus ? "ui.conq.music_on" : "ui.conq.music_off"), () -> { c.addProperty("musicEnabled", !mus); changed(); init(); });
        boolean lead = !"player".equalsIgnoreCase(HordeJson.str(c, "musicMode", "leader"));
        fBtn(170, "§7" + t(lead ? "ui.conq.music_leader" : "ui.conq.music_player"), () -> { c.addProperty("musicMode", lead ? "player" : "leader"); changed(); init(); })
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.music_tip"))));
        if (!com.wavesurvivor.horde.conquest.ConquestManager.missingMods().isEmpty())   // 2.2 : mods obligatoires
            hint(x, next() + 2, "§c" + com.wavesurvivor.i18n.WSLang.t("conquest.err.mods", String.join(", ", com.wavesurvivor.horde.conquest.ConquestManager.missingMods())));
        y = sec(x, next() + 2, "ui.conq.sec_vote");
        flow(x, y);
        cInt(c, "ui.conq.vote_seconds", "voteSeconds", 30, 5, 300, 30);
        boolean host = "host".equalsIgnoreCase(HordeJson.str(c, "voteRule", "majority"));
        fBtn(150, t(host ? "ui.conq.vote_host" : "ui.conq.vote_majority"), () -> {
            c.addProperty("voteRule", host ? "majority" : "host");
            changed();
            init();
        });
        cInt(c, "ui.conq.boss_every", "bossEvery", 5, 2, 30, 24);
        y = sec(x, next() + 2, "ui.conq.sec_pay");
        flow(x, y);
        cInt(c, "ui.conq.pay_cash", "payCashOut", 100, 0, 300, 30);
        cInt(c, "ui.conq.pay_over", "payGameOver", 50, 0, 300, 30);
        cDbl(c, "ui.conq.loot_ratio", "lootPrRatio", 0.333, 0, 5, 36);   // 2.2
        cInt(c, "ui.conq.top_size", "topSize", 10, 1, 50, 24);
        boolean pmmo = !c.has("pmmoIgnoreRequirements") || c.get("pmmoIgnoreRequirements").getAsBoolean();   // 2.2 : compat PMMO
        fBtn(170, t(pmmo ? "ui.conq.pmmo_on" : "ui.conq.pmmo_off"), () -> {
            c.addProperty("pmmoIgnoreRequirements", !pmmo);
            changed();
            init();
        });
        if (com.wavesurvivor.compat.PstCompat.present()) {   // 2.2 : Passive Skill Tree scellé pendant la Conquête
            JsonObject ps = c.has("passiveSkillTree") && c.get("passiveSkillTree").isJsonObject() ? c.getAsJsonObject("passiveSkillTree") : new JsonObject();
            y = sec(x, next() + 2, "ui.conq.sec_pst");
            flow(x, y);
            boolean on = ps.has("suspendInConquest") && ps.get("suspendInConquest").getAsBoolean();
            boolean items = ps.has("suspendItemBonuses") && ps.get("suspendItemBonuses").getAsBoolean();
            boolean notify = !ps.has("notifyPlayer") || ps.get("notifyPlayer").getAsBoolean();
            fBtn(170, t(on ? "ui.conq.pst_on" : "ui.conq.pst_off"), () -> { ps.addProperty("suspendInConquest", !on); c.add("passiveSkillTree", ps); changed(); init(); });
            fBtn(170, t(items ? "ui.conq.pst_items_on" : "ui.conq.pst_items_off"), () -> { ps.addProperty("suspendItemBonuses", !items); c.add("passiveSkillTree", ps); changed(); init(); });
            fBtn(150, t(notify ? "ui.conq.pst_notify_on" : "ui.conq.pst_notify_off"), () -> { ps.addProperty("notifyPlayer", !notify); c.add("passiveSkillTree", ps); changed(); init(); });
            java.util.List<String> cur = new java.util.ArrayList<>();
            if (ps.has("suspendedTrees") && ps.get("suspendedTrees").isJsonArray()) for (var e : ps.getAsJsonArray("suspendedTrees")) cur.add(e.getAsString());
            else if (!ps.has("suspendedTrees")) cur.add("skilltree:main_tree");
            y = next() + 2;
            flow(x, y);
            fl("§7" + t("ui.conq.pst_trees"));
            for (String id : com.wavesurvivor.compat.PstCompat.treeIds()) {   // arbres connus du client (synchronisés par PST)
                boolean has = cur.contains(id);
                fBtn(Math.max(90, font.width(id) + 24), (has ? "§a☑ " : "§8☐ ") + id, () -> {
                    if (has) cur.remove(id); else cur.add(id);
                    com.google.gson.JsonArray a = new com.google.gson.JsonArray();
                    for (String s : cur) a.add(s);
                    ps.add("suspendedTrees", a);
                    c.add("passiveSkillTree", ps);
                    changed();
                    init();
                });
            }
            y = next() + 2;
            flow(x, y);
            fl("§7" + t("ui.conq.pst_ids"));
            fText(300, String.join(", ", cur), s -> {   // saisie libre (arbres non listés)
                com.google.gson.JsonArray a = new com.google.gson.JsonArray();
                for (String part : s.split(",")) if (!part.isBlank()) a.add(part.trim());
                ps.add("suspendedTrees", a);
                c.add("passiveSkillTree", ps);
            });
            hint(x, next() + 2, t("ui.conq.pst_hint"));
        }
        y = sec(x, next() + 2, "ui.conq.sec_end_items");
        flow(x, y);
        cInt(c, "ui.conq.end_relic", "endRelicPerWarlord", 1, 0, 16, 22);
        cInt(c, "ui.conq.end_shard", "endShardPerCursed", 1, 0, 16, 22);
        cInt(c, "ui.conq.end_key", "endKeyPerTreasure", 1, 0, 16, 22);
        hint(x, next() + 4, t("ui.conq.hint_general"));
        hint(x, next() + 2, t("ui.conq.pmmo_hint"));
    }

    private void conqThreat(JsonObject c, int x, int y) {
        y = sec(x, y, "ui.conq.sec_budget");
        flow(x, y);
        cDbl(c, "ui.conq.budget_base", "budgetBase", 20, 1, 1000, 36);
        cDbl(c, "ui.conq.budget_growth", "budgetGrowth", 0.12, 0, 2, 36);
        cDbl(c, "ui.conq.floor_growth", "floorGrowth", 0.15, 0, 2, 36);
        cInt(c, "ui.conq.max_units", "maxUnitsPerFloor", 55, 5, 200, 30);
        y = sec(x, next() + 2, "ui.conq.sec_team");
        flow(x, y);
        cDbl(c, "ui.conq.team_duo", "teamDuo", 1.6, 1, 10, 36);
        cDbl(c, "ui.conq.team_trio", "teamTrio", 2.1, 1, 10, 36);
        cDbl(c, "ui.conq.team_extra", "teamExtra", 0.4, 0, 5, 36);
        y = sec(x, next() + 2, "ui.conq.sec_scaling");
        flow(x, y);
        cDbl(c, "ui.conq.hp_per", "hpPerFortress", 0.08, 0, 2, 36);
        cDbl(c, "ui.conq.dmg_per", "damagePerFortress", 0.05, 0, 2, 36);
        cInt(c, "ui.conq.seal_chance", "sealChance", 35, 0, 100, 26);
        cInt(c, "ui.conq.jar_seal_chance", "jarSealChance", 25, 0, 100, 26);
        y = sec(x, next() + 2, "ui.conq.sec_elites");
        flow(x, y);
        cInt(c, "ui.conq.elite_from", "eliteFrom", 3, 1, 100, 26);
        cDbl(c, "ui.conq.elite_chance", "eliteChance", 4, 0, 100, 30);
        cDbl(c, "ui.conq.elite_per", "eliteChancePerFortress", 1, 0, 50, 30);
        cDbl(c, "ui.conq.elite_max", "eliteChanceMax", 25, 0, 100, 30);
        y = sec(x, next() + 2, "ui.conq.sec_bosses");
        flow(x, y);
        cDbl(c, "ui.conq.promoted_hp", "promotedBossHpMult", 10, 1, 100, 32);
        cDbl(c, "ui.conq.boss_fortress_hp", "bossFortressHp", 2.5, 1, 20, 32);
        boolean taunt = HordeJson.bool(c, "bossTaunt", true);
        fBtn(150, t("ui.conq.taunt") + (taunt ? t("ui.oui_f7a6") : t("ui.non_0835")), () -> { c.addProperty("bossTaunt", !taunt); changed(); init(); })
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.taunt_tip"))));
        hint(x, next() + 4, t("ui.conq.hint_threat"));
    }

    private void conqObjectives(JsonObject c, int x, int y) {
        y = sec(x, y, "ui.conq.sec_obj_weights");
        flow(x, y);
        String[][] w = {{"weightClear", "30", "conquest.obj.clear"}, {"weightAltar", "15", "conquest.obj.altar"}, {"weightPrisoner", "15", "conquest.obj.prisoner"},
                {"weightElite", "15", "conquest.obj.elite"}, {"weightTrap", "10", "conquest.obj.trap"}, {"weightTimed", "15", "conquest.obj.timed"}};
        for (String[] e : w) cInt(c, e[2], e[0], Integer.parseInt(e[1]), 0, 1000, 26);
        y = sec(x, next() + 2, "ui.conq.sec_altar");
        flow(x, y);
        cInt(c, "ui.conq.altar_waves", "altarWaves", 3, 1, 20, 22);
        cDbl(c, "ui.conq.altar_budget", "altarWaveBudget", 0.35, 0.05, 5, 36);
        y = sec(x, next() + 2, "ui.conq.sec_timed");
        flow(x, y);
        cInt(c, "ui.conq.timed_base", "timedBaseSeconds", 90, 10, 1800, 30);
        cInt(c, "ui.conq.timed_room", "timedPerRoomSeconds", 15, 0, 300, 26);
        y = sec(x, next() + 2, "ui.conq.sec_hunt");
        flow(x, y);
        cDbl(c, "ui.conq.hunt_hp", "huntHpMult", 4, 1, 50, 30);
        cDbl(c, "ui.conq.hunt_dmg", "huntDamageMult", 1.5, 1, 10, 30);
        y = sec(x, next() + 2, "ui.conq.sec_nemesis");   // 2.2
        flow(x, y);
        cInt(c, "ui.conq.nem_from", "nemesisFrom", 3, 1, 100, 26);
        cInt(c, "ui.conq.nem_chance", "nemesisChance", 25, 0, 100, 26);
        cDbl(c, "ui.conq.nem_hp", "nemesisHpMult", 6, 1, 100, 30);
        cDbl(c, "ui.conq.nem_dmg", "nemesisDamageMult", 1.6, 1, 10, 30);
        cInt(c, "ui.conq.nem_pr", "nemesisKillPr", 40, 0, 1000, 30);
        cInt(c, "ui.conq.nem_scrap", "nemesisScrapPr", 15, 0, 500, 30);
        y = sec(x, next() + 2, "ui.conq.sec_prisoner");   // 2.2
        flow(x, y);
        cInt(c, "conquest.prisoner.role.merchant", "prisonerMerchant", 25, 0, 1000, 26);
        cInt(c, "conquest.prisoner.role.scout", "prisonerScout", 25, 0, 1000, 26);
        cInt(c, "conquest.prisoner.role.instructor", "prisonerInstructor", 25, 0, 1000, 26);
        cInt(c, "conquest.prisoner.role.bonesetter", "prisonerBonesetter", 25, 0, 1000, 26);
        cInt(c, "ui.conq.pris_xp", "prisonerInstructorXp", 15, 0, 1000, 26);
        y = sec(x, next() + 2, "ui.conq.sec_pacts");   // 2.2
        flow(x, y);
        cInt(c, "ui.conq.pact_choices", "pactChoices", 3, 1, 6, 22);
        cInt(c, "ui.conq.pact_pr_small", "pactPrSmall", 25, 0, 1000, 26);
        cInt(c, "ui.conq.pact_pr_big", "pactPrBig", 40, 0, 1000, 26);
        y = sec(x, next() + 2, "ui.conq.sec_nook");   // 2.2
        flow(x, y);
        cInt(c, "ui.conq.nook_chance", "nookMerchantChance", 70, 0, 100, 26);
        cInt(c, "ui.conq.nook_l2", "nookLevel2", 512, 1, 100000, 36);
        cInt(c, "ui.conq.nook_l3", "nookLevel3", 1536, 1, 100000, 36);
        hint(x, next() + 4, t("ui.conq.hint_objectives"));
    }

    private void conqMap(JsonObject c, int x, int y) {
        y = sec(x, y, "ui.conq.sec_isles");
        flow(x, y);
        String[][] w = {{"weightCombat", "40", "combat"}, {"weightSanctuary", "12", "sanctuary"}, {"weightTreasure", "12", "treasure"},
                {"weightMerchant", "10", "merchant"}, {"weightCursed", "10", "cursed"}, {"weightCamp", "6", "camp"}, {"weightPact", "4", "pact"}, {"weightEvent", "12", "event"}};
        for (String[] e : w) cInt(c, "conquest.type." + e[2], e[0], Integer.parseInt(e[1]), 0, 1000, 26);
        y = sec(x, next() + 2, "ui.conq.sec_types");
        flow(x, y);
        cDbl(c, "ui.conq.merchant_threat", "merchantThreat", 0.4, 0, 5, 32);
        cDbl(c, "ui.conq.cursed_threat", "cursedThreat", 1.4, 0, 5, 32);
        cDbl(c, "ui.conq.cursed_hp", "cursedHp", 1.25, 0.1, 10, 32);
        y = sec(x, next() + 2, "ui.conq.sec_bonuses");
        flow(x, y);
        cDbl(c, "ui.conq.bonus_combat", "bonusCombatPr", 0.03, 0, 5, 32);
        cDbl(c, "ui.conq.bonus_treasure", "bonusTreasurePr", 0.10, 0, 5, 32);
        cDbl(c, "ui.conq.bonus_cursed", "bonusCursedPr", 0.25, 0, 5, 32);
        cInt(c, "ui.conq.bonus_sanctuary", "bonusSanctuaryRerolls", 1, 0, 10, 22);
        cInt(c, "ui.conq.bonus_merchant", "bonusMerchantDiscount", 15, 0, 60, 24);
        cInt(c, "ui.conq.bonus_boss", "bonusBossLives", 1, 0, 10, 22);
        hint(x, next() + 4, t("ui.conq.hint_map"));
    }

    private static final String[] CONQ_EVENTS = {"peddler", "altar", "soldier", "dice", "spring", "forge", "reliquary", "oracle", "camp_deserted", "fountain", "mercenary", "bridge"};
    private static final int[] CONQ_EVENT_MIN = {2, 3, 1, 2, 1, 2, 3, 2, 1, 1, 3, 1};

    private void conqEvents(JsonObject c, int x, int y) {
        JsonObject ev = HordeJson.obj(c, "events");
        int colW = (W - 24) / 2;
        label(x, y, "§6§l" + t("ui.conq.sec_events"));
        y += 14;
        for (int i = 0; i < CONQ_EVENTS.length; i++) {
            String id = CONQ_EVENTS[i];
            JsonObject o = HordeJson.obj(ev, id);
            int cx = x + (i / 6) * (colW + 8), ry = y + (i % 6) * 20;
            boolean on = HordeJson.bool(o, "enabled", true);
            button(cx, ry, 16, on ? "§a✔" : "§c✖", () -> { o.addProperty("enabled", !on); changed(); init(); });
            label(cx + 20, ry + 4, (on ? "§f" : "§8") + fitText(t("conquest.ev." + id + ".title"), colW - 150));
            int fx0 = cx + colW - 124;
            label(fx0, ry + 4, "§7" + t("ui.conq.ev_weight"));
            intBox(fx0 + 22, ry, 24, HordeJson.num(o, "weight", 10), v -> { o.addProperty("weight", Math.max(0, Math.min(1000, v))); changed(); });
            label(fx0 + 50, ry + 4, "§7" + t("ui.conq.ev_min"));
            intBox(fx0 + 66, ry, 22, HordeJson.num(o, "minFortress", CONQ_EVENT_MIN[i]), v -> { o.addProperty("minFortress", Math.max(1, Math.min(999, v))); changed(); });
            if (id.equals("peddler") || id.equals("dice") || id.equals("mercenary")) {
                int def = id.equals("peddler") ? 30 : id.equals("dice") ? 10 : 40;
                intBox(fx0 + 92, ry, 26, HordeJson.num(o, "cost", def), v -> { o.addProperty("cost", Math.max(0, Math.min(999, v))); changed(); });
            }
        }
        int by = y + 6 * 20 + 4;
        JsonObject merc = HordeJson.obj(ev, "mercenary");
        flow(x, by);
        cInt(merc, "ui.conq.ev_merc_elite", "cost2", 80, 0, 999, 28);
        hint(x, next() + 2, t("ui.conq.hint_events"));
    }

    private static final String[] CONQ_BANNERS = {"warrior", "archer", "mage", "raider", "crusader", "alchemist", "veteran", "herald"};   // 2.2 : + Héraut
    private static final String[] CONQ_BANNER_UNLOCK = {"none", "none", "none", "fortress5", "warlord", "cursed", "fortress15", "fortress10"};   // 2.2 : Héraut (même longueur que CONQ_BANNERS)
    private static final List<String> CONQ_UNLOCKS = List.of("none", "fortress5", "fortress10", "fortress15", "fortress25", "warlord", "cursed");
    private static final String[] CONQ_SCHOOLS = {"fire", "ice", "lightning", "ender", "holy", "blood", "nature", "evocation"};
    private static final String[] CONQ_SPELLS = {"firebolt", "icicle", "electrocute", "magic_missile", "wisp", "blood_needles", "poison_arrow", "fang_strike"};

    private void conqBanners(JsonObject c, int x, int y) {
        if (conqKit >= 0) { conqKitEditor(c, x, y); return; }
        y = sec(x, y, "ui.conq.sec_xp");
        flow(x, y);
        cInt(c, "ui.conq.xp_fortress", "xpFortress", 10, 0, 1000, 26);
        cInt(c, "ui.conq.xp_per", "xpPerFortress", 2, 0, 100, 22);
        cInt(c, "ui.conq.xp_warlord", "xpWarlord", 25, 0, 1000, 26);
        cInt(c, "ui.conq.xp_stop", "xpStop", 5, 0, 1000, 22);
        flow(x, next());
        cInt(c, "ui.conq.relief_start", "reliefStart", 1, 0, 10, 20);
        cInt(c, "ui.conq.relief_every", "reliefEvery", 2, 1, 20, 20);
        cInt(c, "ui.conq.relief_max", "reliefMax", 2, 0, 10, 20);
        y = sec(x, next() + 2, "ui.conq.sec_banners");
        JsonObject bs = HordeJson.obj(c, "banners");
        for (int i = 0; i < CONQ_BANNERS.length; i++) {
            String id = CONQ_BANNERS[i];
            JsonObject o = HordeJson.obj(bs, id);
            int ry = y + i * 18;
            boolean on = HordeJson.bool(o, "enabled", true);
            button(x, ry, 16, on ? "§a✔" : "§c✖", () -> { o.addProperty("enabled", !on); changed(); init(); });
            label(x + 20, ry + 4, (on ? "§f" : "§8") + t("conquest.banner." + id));
            String un = HordeJson.str(o, "unlock", CONQ_BANNER_UNLOCK[i]);
            button(x + 90, ry, 150, "§7" + fitText(t("ui.conq.unlock") + " " + t("ui.conq.unlock." + un), 144), () -> {
                o.addProperty("unlock", cycle(CONQ_UNLOCKS, HordeJson.str(o, "unlock", CONQ_BANNER_UNLOCK[0]), 1));
                changed();
                init();
            });
            label(x + 246, ry + 4, "§7" + t("ui.conq.kit_extra"));
            int kw = font.width(t("ui.conq.kit_extra")) + 4;
            text(x + 246 + kw, ry, W - 270 - kw - 66, HordeJson.str(o, "kitExtra", ""), v -> { if (v.isBlank()) o.remove("kitExtra"); else o.addProperty("kitExtra", v); });
            final int bi = i;
            boolean custom = o.has("levels") && o.get("levels").isJsonObject() && o.getAsJsonObject("levels").size() > 0;
            button(x + W - 24 - 62, ry, 62, (custom ? "§a" : "§e") + t("ui.conq.kit_btn"), () -> { conqKit = bi; conqKitLv = 1; conqPage = 0; init(); });
        }
        int my = y + CONQ_BANNERS.length * 18 + 2;
        JsonObject ms = HordeJson.obj(c, "mageSpells");
        String sc = CONQ_SCHOOLS[conqSchool % CONQ_SCHOOLS.length];
        button(x, my, 130, "§b" + t("ui.conq.mage_school") + " " + Component.translatable("school.irons_spellbooks." + sc).getString(), () -> {
            conqSchool = (conqSchool + 1) % CONQ_SCHOOLS.length;
            init();
        });
        label(x + 136, my + 4, "§7" + t("ui.conq.mage_spell"));
        int sw = font.width(t("ui.conq.mage_spell")) + 4;
        text(x + 136 + sw, my, 140, HordeJson.str(ms, sc, CONQ_SPELLS[conqSchool % CONQ_SPELLS.length]), v -> { if (v.isBlank()) ms.remove(sc); else ms.addProperty(sc, v.trim()); });
        hint(x, my + 20, t("ui.conq.hint_banners"));
    }

    // ─── Étendards : kit par niveau (fiche par niveau, valable jusqu'au niveau défini suivant) ───

    private static int conqKit = -1, conqKitLv = 1;
    private static final String[] KIT_SLOTS = {"head", "chest", "legs", "feet", "off"};
    private static final String[] KIT_OPS = {"add", "multiply_base", "multiply_total"};

    /** Kit d'origine d'un étendard à un niveau, sous forme de fiche (vide si indisponible). */
    private static JsonObject builtInKit(String banner, int lv) {
        try {
            return com.wavesurvivor.horde.conquest.ConquestBanner.byId(banner).builtInJson(lv);
        } catch (Throwable ex) {
            return new JsonObject();
        }
    }

    private void conqKitEditor(JsonObject c, int x, int y) {
        String id = CONQ_BANNERS[Math.max(0, Math.min(conqKit, CONQ_BANNERS.length - 1))];
        JsonObject bo = HordeJson.obj(HordeJson.obj(c, "banners"), id);
        JsonObject levels = bo.has("levels") && bo.get("levels").isJsonObject() ? bo.getAsJsonObject("levels") : new JsonObject();
        if (levels.size() == 0) {   // pas encore de fiche : on part du kit actuel de l'étendard (niveaux 1, 2 et 5), rien n'est écrasé ensuite
            for (int s : com.wavesurvivor.horde.conquest.ConquestBanner.BUILT_IN_STEPS) levels.add(String.valueOf(s), builtInKit(id, s));
            bo.add("levels", levels);
            changed();
        }
        int maxLv = com.wavesurvivor.horde.conquest.ConquestRules.MAX_LEVEL;
        conqKitLv = Math.max(1, Math.min(maxLv, conqKitLv));
        button(x, y - 2, 64, "§7◀ " + t("ui.conq.kit_back"), () -> { conqKit = -1; conqPage = 0; init(); });
        label(x + 70, y + 2, "§e§l" + t("conquest.banner." + id));
        int lx = x + 160;
        label(lx, y + 2, "§7" + t("ui.conq.kit_level"));
        lx += font.width(t("ui.conq.kit_level")) + 4;
        for (int lv = 1; lv <= maxLv; lv++) {
            final int L = lv;
            boolean def = levels.has(String.valueOf(lv));
            button(lx + (lv - 1) * 22, y - 2, 20, (conqKitLv == lv ? "§e§l" : def ? "§a" : "§8") + lv, () -> { conqKitLv = L; conqPage = 0; init(); });
        }
        y += 20;
        // Passif de l'étendard (valeur par palier) : le Mage en a deux (régénération de mana, mana max)
        y = passiveRow(bo, id, "passive", 0, x, y);
        if ("mage".equals(id)) y = passiveRow(bo, id, "passive2", 1, x, y);
        String key = String.valueOf(conqKitLv);
        JsonObject e = levels.has(key) && levels.get(key).isJsonObject() ? levels.getAsJsonObject(key) : null;
        int from = 0;
        for (int lv = conqKitLv - 1; lv >= 1; lv--) if (levels.has(String.valueOf(lv))) { from = lv; break; }
        final int inherit = from;
        label(x, y + 2, e == null ? "§7" + (inherit > 0 ? com.wavesurvivor.i18n.WSLang.t("ui.conq.kit_inherit", inherit) : t("ui.conq.kit_builtin"))
                : "§a" + com.wavesurvivor.i18n.WSLang.t("ui.conq.kit_defined", conqKitLv));
        y += 14;
        if (e == null) {
            button(x, y, 170, "§a" + t("ui.conq.kit_define"), () -> {
                JsonObject copy = inherit > 0 ? new JsonObject() : builtInKit(id, conqKitLv);   // au-dessus d'une fiche : vide, tout est hérité
                levels.add(key, copy);
                bo.add("levels", levels);
                changed();
                init();
            });
        } else {
            button(x, y, 170, "§c" + t("ui.conq.kit_remove"), () -> {
                levels.remove(key);
                if (levels.size() == 0) bo.remove("levels");
                changed();
                init();
            });
        }
        y += 22;
        if (e == null) {
            hint(x, y + 4, t("ui.conq.hint_kit"));
            return;
        }
        final JsonObject E = e;
        // Ce que ce niveau hérite des fiches précédentes (affiché en gris ; ✖ = le retirer à partir de ce niveau)
        JsonObject inh = com.wavesurvivor.horde.conquest.ConquestRules.mergedKit(levels, conqKitLv - 1, true);
        // Équipement porté
        label(x, y + 5, "§6" + t("ui.conq.kit_gear"));
        int gx = x + font.width(t("ui.conq.kit_gear")) + 8, slotW = (x + W - 24 - gx) / KIT_SLOTS.length;
        for (int i = 0; i < KIT_SLOTS.length; i++) {
            String k = KIT_SLOTS[i];
            int sx = gx + i * slotW;
            boolean own = E.has(k);
            String inherited = inh != null && inh.has(k) ? HordeJson.str(inh, k, "") : "";
            iconSlot(sx, y, () -> E.has(k) ? HordeJson.str(E, k, "") : inherited, v -> E.addProperty(k, v), () -> E.remove(k));
            String tag = !own && !inherited.isEmpty() ? " §8" + com.wavesurvivor.i18n.WSLang.t("ui.conq.kit_from", HordeJson.num(inh, "_lv_" + k, 1)) : "";
            label(sx + 21, y + 5, "§7" + fitText(t("ui.conq.slot." + k) + tag, slotW - 24));
        }
        y += 22;
        int bookMode = HordeJson.num(E, "spellbook", inh != null ? HordeJson.num(inh, "spellbook", 0) : 0);
        button(x, y, 200, "§b" + fitText(com.wavesurvivor.i18n.WSLang.t("ui.conq.kit_book", t("ui.conq.kit_book" + bookMode)), 194), () -> {
            int nv = (HordeJson.num(E, "spellbook", 0) + 1) % 3;
            if (nv == 0) E.remove("spellbook"); else E.addProperty("spellbook", nv);
            changed();
            init();
        });
        y += 26;
        // Objets (à gauche) et bonus d'attributs (à droite) : d'abord ceux hérités, puis ceux de ce niveau
        int colW = (W - 30) / 2, ax = x + colW + 10;
        label(x, y, "§6" + t("ui.conq.kit_items"));
        label(ax, y, "§6" + t("ui.conq.kit_attrs"));
        y += 12;
        com.google.gson.JsonArray items = HordeJson.arr(E, "items");
        java.util.List<Object[]> shown = new java.util.ArrayList<>();   // {objet, niveau hérité (0 = ce niveau), index dans la fiche}
        if (inh != null) for (var el : HordeJson.arr(inh, "items")) {
            JsonObject o = el.getAsJsonObject();
            String iid = HordeJson.str(o, "item", "");
            String g = com.wavesurvivor.horde.conquest.ConquestRules.weaponGroup(iid);
            boolean over = false;
            for (var el2 : items) {
                String oid = HordeJson.str(el2.getAsJsonObject(), "item", "");
                if (oid.equals(iid) || (g != null && g.equals(com.wavesurvivor.horde.conquest.ConquestRules.weaponGroup(oid)))) { over = true; break; }
            }
            if (!over) shown.add(new Object[]{o, HordeJson.num(o, "_lv", 1), -1});
        }
        for (int i = 0; i < items.size(); i++) shown.add(new Object[]{items.get(i).getAsJsonObject(), 0, i});
        int rows = Math.max(2, (top + H - 44 - y) / 20), pages = Math.max(1, (shown.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        for (int k = 0; k < rows; k++) {
            int si = conqPage * rows + k;
            if (si >= shown.size()) break;
            JsonObject o = (JsonObject) shown.get(si)[0];
            int fromLv = (int) shown.get(si)[1], own = (int) shown.get(si)[2];
            int ry = y + k * 20;
            String nm = HordeJson.str(o, "item", "");
            int br = nm.indexOf('{'), hs = nm.indexOf('#');
            int cut = br > 0 ? br : hs > 0 ? hs : -1;
            String pn = pretty(cut > 0 ? nm.substring(0, cut) : nm) + (cut > 0 ? " *" : "");
            int cnt = HordeJson.num(o, "count", 1);
            if (fromLv > 0) {   // hérité : en gris, ✖ = retiré à partir de ce niveau
                itemIcon(x, ry, nm);
                label(x + 22, ry + 5, "§8" + fitText(pn, colW - 22 - 110) + " §7" + com.wavesurvivor.i18n.WSLang.t("ui.conq.kit_from", fromLv));
                label(x + colW - 44, ry + 5, "§8×" + cnt);
                button(x + colW - 18, ry + 1, 16, "§7✖", () -> {
                    JsonObject rm = new JsonObject();
                    rm.addProperty("item", nm);
                    rm.addProperty("count", 0);
                    items.add(rm);
                    E.add("items", items);
                    changed();
                    init();
                }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.kit_drop_tip"))));
                continue;
            }
            if (cnt <= 0) {   // retrait d'un objet hérité
                itemIcon(x, ry, nm);
                label(x + 22, ry + 5, "§8§m" + fitText(pn, colW - 22 - 90) + "§r §c" + t("ui.conq.kit_removed"));
                button(x + colW - 18, ry + 1, 16, "§a↺", () -> { items.remove(own); changed(); init(); });
                continue;
            }
            iconSlot(x, ry, () -> HordeJson.str(o, "item", ""), v -> o.addProperty("item", v), null);
            label(x + 22, ry + 5, "§f" + fitText(pn, colW - 22 - 60));
            label(x + colW - 56, ry + 5, "§7×");
            intBox(x + colW - 48, ry + 2, 26, cnt, v -> { o.addProperty("count", Math.max(1, Math.min(64, v))); changed(); });
            button(x + colW - 18, ry + 1, 16, "§c✖", () -> { items.remove(own); changed(); init(); });
        }
        int by = y + rows * 20 + 2;
        button(x, by, 80, "§a" + t("ui.conq.kit_add_item"), () -> {
            openPicker(t("ui.rift.m_pick"), pick -> {});
            stackPicker = st -> {
                JsonObject o = new JsonObject();
                o.addProperty("item", idOf(st));
                o.addProperty("count", Math.max(1, st.getCount()));
                items.add(o);
                E.add("items", items);
                conqPage = Math.max(0, (shown.size()) / rows);
                changed();
                init();
            };
        });
        if (pages > 1) {
            button(x + 84, by, 18, "◀", () -> { conqPage--; init(); }).active = conqPage > 0;
            label(x + 106, by + 4, "§7" + (conqPage + 1) + "/" + pages);
            button(x + 128, by, 18, "▶", () -> { conqPage++; init(); }).active = conqPage < pages - 1;
        }
        // Bonus d'attributs : hérités (gris, ✖ = retiré à partir d'ici), puis ceux de ce niveau (même attribut = remplace)
        com.google.gson.JsonArray attrs = HordeJson.arr(E, "attributes");
        int arows = Math.min(16, Math.max(2, (top + H - 44 - y) / 20)), ar = 0;
        if (inh != null) for (var el : HordeJson.arr(inh, "attributes")) {
            if (ar >= arows - 1) break;
            JsonObject o = el.getAsJsonObject();
            String akey = HordeJson.str(o, "attr", "") + "|" + HordeJson.str(o, "op", "add");
            boolean over = false;
            for (var el2 : attrs) {
                JsonObject p = el2.getAsJsonObject();
                if ((HordeJson.str(p, "attr", "") + "|" + HordeJson.str(p, "op", "add")).equals(akey)) { over = true; break; }
            }
            if (over) continue;
            int ry = y + ar++ * 20;
            double am = HordeJson.dbl(o, "amount", 0);
            label(ax, ry + 5, "§8" + fitText(attrName(HordeJson.str(o, "attr", "")), colW - 140) + " §7" + (am >= 0 ? "+" : "") + am + " " + t("ui.conq.op." + HordeJson.str(o, "op", "add"))
                    + " " + com.wavesurvivor.i18n.WSLang.t("ui.conq.kit_from", HordeJson.num(o, "_lv", 1)));
            button(ax + colW - 18, ry, 16, "§7✖", () -> {
                JsonObject rm = new JsonObject();
                rm.addProperty("attr", HordeJson.str(o, "attr", ""));
                rm.addProperty("op", HordeJson.str(o, "op", "add"));
                rm.addProperty("amount", 0);
                attrs.add(rm);
                E.add("attributes", attrs);
                changed();
                init();
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.kit_drop_tip"))));
        }
        for (int i = 0; i < attrs.size() && ar < arows; i++) {
            JsonObject o = attrs.get(i).getAsJsonObject();
            int ry = y + ar++ * 20;
            String aid = HordeJson.str(o, "attr", "");
            button(ax, ry, colW - 140, "§f" + fitText(attrName(aid), colW - 146), () -> minecraft.setScreen(new AttributePickerScreen(this, aid,
                    pick -> { o.addProperty("attr", pick); changed(); })))
                    .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(aid)));
            dblBox(ax + colW - 136, ry + 1, 38, HordeJson.dbl(o, "amount", 0), v -> { o.addProperty("amount", v); changed(); });
            String op = HordeJson.str(o, "op", "add");
            button(ax + colW - 94, ry, 74, "§7" + t("ui.conq.op." + op), () -> {
                o.addProperty("op", cycle(java.util.List.of(KIT_OPS), HordeJson.str(o, "op", "add"), 1));
                changed();
                init();
            });
            final int del = i;
            button(ax + colW - 18, ry, 16, "§c✖", () -> { attrs.remove(del); changed(); init(); });
        }
        if (ar < arows) button(ax, y + ar * 20 + 2, 90, "§a" + t("ui.conq.kit_add_attr"), () -> minecraft.setScreen(new AttributePickerScreen(this, "", pick -> {
            JsonObject o = new JsonObject();
            o.addProperty("attr", pick);
            o.addProperty("amount", 2);
            o.addProperty("op", "add");
            attrs.add(o);
            E.add("attributes", attrs);
            changed();
        })));
        hint(x + 150, by + 4, t("ui.conq.hint_kit_edit"));
    }

    /** Ligne de réglage du passif d'un étendard : une valeur par palier (niveaux 1-3, 4-7, 8-10). */
    private int passiveRow(JsonObject bo, String id, String key, int idx, int x, int y) {
        com.wavesurvivor.horde.conquest.ConquestBanner b = com.wavesurvivor.horde.conquest.ConquestBanner.byId(id);
        double[] def = com.wavesurvivor.horde.conquest.ConquestRules.passiveDefaults(b, idx);
        String head = t("ui.conq.passive_row") + " " + t("ui.conq.passive_unit." + id + (idx > 0 ? "2" : ""));
        label(x, y + 4, "§6" + head);
        int px = x + font.width(head) + 10;
        com.google.gson.JsonArray cur = bo.has(key) && bo.get(key).isJsonArray() ? bo.getAsJsonArray(key) : null;
        for (int ti = 0; ti < 3; ti++) {
            final int T = ti;
            String tl = t("ui.conq.passive_tier" + ti);
            label(px, y + 4, "§7" + tl);
            int lw = font.width(tl) + 3;
            double v0 = cur != null && cur.size() > ti ? cur.get(ti).getAsDouble() : def[ti];
            dblBox(px + lw, y + 1, 34, v0, v -> {
                com.google.gson.JsonArray a = bo.has(key) && bo.get(key).isJsonArray() ? bo.getAsJsonArray(key) : new com.google.gson.JsonArray();
                while (a.size() < 3) a.add(def[a.size()]);
                a.set(T, new com.google.gson.JsonPrimitive(v));
                bo.add(key, a);
                changed();
            });
            px += lw + 42;
        }
        button(px + 4, y, 60, "§7↺ " + t("ui.conq.passive_reset"), () -> { bo.remove(key); changed(); init(); });
        return y + 20;
    }

    /** Monstres (onglet Mobs) ou boss (onglet Boss) : coût dans le budget et thèmes où ils apparaissent. */
    private void conqMonsters(int x, int y) {
        boolean onG = conqBosses && !conqElites && "guardian".equals(conqBossRole), onW = conqBosses && !conqElites && "warlord".equals(conqBossRole);
        button(x, y - 2, 96, (conqBosses || conqElites ? "§7" : "§e§l") + t("ui.conq.mon_units"), () -> { conqBosses = false; conqElites = false; conqPage = 0; init(); });
        button(x + 100, y - 2, 130, (onG ? "§e§l" : "§7") + t("ui.conq.mon_guardians"),
                () -> { conqBosses = true; conqElites = false; conqBossRole = "guardian"; conqBossSkills = -1; conqPage = 0; init(); });
        button(x + 234, y - 2, 130, (onW ? "§e§l" : "§7") + t("ui.conq.mon_warlords"),
                () -> { conqBosses = true; conqElites = false; conqBossRole = "warlord"; conqBossSkills = -1; conqPage = 0; init(); });
        button(x + 368, y - 2, 70, (conqElites && conqEliteSub == 0 ? "§e§l" : "§7") + t("ui.conq.mon_elites_only"),
                () -> { conqElites = true; conqEliteSub = 0; conqPage = 0; init(); });
        if (conqElites) {
            if (conqEliteSub != 0)   // réglages généraux des gardiens / combat du Seigneur, ouverts depuis leur liste
                button(x + 442, y - 2, 110, "§7◀ " + t(conqEliteSub == 1 ? "ui.conq.back_guardians" : "ui.conq.back_warlords"),
                        () -> { conqElites = false; conqBosses = true; conqBossRole = conqEliteSub == 1 ? "guardian" : "warlord"; init(); });
            conqElitesView(x, y + 20);
            return;
        }
        com.google.gson.JsonArray list = HordeJson.arr(cd(), conqBosses ? "bossWaves" : "hordeEntities");
        if (!conqBosses) {
            // Monstres par défaut de la Conquête (par thème, mods installés seulement) ajoutés à la horde : ils deviennent modifiables
            button(x + 442, y - 2, Math.max(60, W - 24 - 442), "§a" + fitText(t("ui.conq.mon_import"), Math.max(54, W - 30 - 442)), () -> {
                java.util.Set<String> have = new java.util.HashSet<>();
                for (var el : list) if (el.isJsonObject()) have.add(monKey(el.getAsJsonObject()));
                int added = 0;
                for (var el : com.wavesurvivor.horde.conquest.ConquestRules.defaultsJson()) {
                    JsonObject o = el.getAsJsonObject();
                    net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(HordeJson.str(o, "entity_type", ""));
                    if (rl == null || !net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(rl)) continue;   // mod absent
                    if (!have.add(monKey(o))) continue;
                    list.add(o);
                    added++;
                }
                cd().add("hordeEntities", list);
                minecraft.player.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.conq.mon_imported", added)), true);
                changed();
                init();
            });
        }
        y += 20;
        String[] themes = {"stone", "nether", "frost", "desert", "rift", "ruins"};
        // Compétences propres d'un gardien (sous-vue)
        if (conqBosses && conqBossSkills >= 0 && conqBossSkills < list.size()) {
            JsonObject bo = list.get(conqBossSkills).getAsJsonObject();
            button(x, y - 2, 70, "§7◀ " + t("ui.conq.kit_back"), () -> { conqBossSkills = -1; init(); });
            label(x + 76, y + 2, "§e§l" + com.wavesurvivor.i18n.WSLang.t("ui.conq.boss_skills_of",
                    entityName(HordeJson.str(bo, "entityType", "?"), HordeJson.str(bo, "bossName", ""))));
            int yy = skillChips(bo, "conquestSkills", java.util.List.of(), x, y + 22, W - 24);
            hint(x, yy + 6, t("ui.conq.hint_boss_skills"));
            return;
        }
        // Filtre par thème : n'affiche que ce qui peut apparaître dans ce thème (multi-thèmes et « partout » compris)
        label(x, y + 4, "§7" + t("ui.conq.filter"));
        int fx = x + font.width(t("ui.conq.filter")) + 6;
        button(fx, y, 40, (conqThemeFilter < 0 ? "§e§l" : "§7") + t("ui.conq.filter_all"), () -> { conqThemeFilter = -1; conqPage = 0; init(); });
        for (int j = 0; j < themes.length; j++) {
            final int fj = j;
            button(fx + 44 + j * 64, y, 62, (conqThemeFilter == j ? "§e§l" : "§7") + fitText(t("conquest.theme." + themes[j]), 56),
                    () -> { conqThemeFilter = fj; conqPage = 0; init(); });
        }
        y += 22;
        java.util.List<Integer> shown = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            JsonObject o = list.get(i).getAsJsonObject();
            if (conqBosses) {
                String role = HordeJson.str(o, "conquestRole", "both");
                if (!role.equals("both") && !role.equals(conqBossRole)) continue;
            }
            if (conqThemeFilter < 0) { shown.add(i); continue; }
            com.google.gson.JsonArray th = o.has("conquestThemes") && o.get("conquestThemes").isJsonArray() ? o.getAsJsonArray("conquestThemes") : null;
            if (th == null || th.isEmpty() || th.contains(new com.google.gson.JsonPrimitive(themes[Math.min(conqThemeFilter, themes.length - 1)]))) shown.add(i);
        }
        int thW = 26, delW = 18;
        int extra = conqBosses ? 154 + 70 + 70 : 118;   // 2.2 : + arène
        int nameW = Math.min(250, W - 24 - extra - themes.length * (thW + 2) - delW - 16);
        int c1 = x + nameW + 6;                       // colonnes de chiffres juste après le nom
        int thX = c1 + extra;                         // thèmes
        // En-têtes
        colHeads(y, x + 20, conqBosses ? ("warlord".equals(conqBossRole) ? "ui.conq.col_warlord" : "ui.conq.col_guardian1") : "ui.conq.col_monster");
        if (conqBosses) colHeads(y, c1, "ui.conq.col_role", c1 + 66, "ui.conq.col_weight1", c1 + 98, "ui.conq.col_forts", c1 + 224, "ui.conq.col_arena");
        else colHeads(y, c1, "ui.conq.col_cost", c1 + 62, "ui.conq.col_from");
        for (int j = 0; j < themes.length; j++) label(thX + j * (thW + 2) + 2, y, "§8" + fitText(t("ui.conq.theme_short." + themes[j]), thW));
        y += 11;
        int rows = Math.max(3, (top + H - 44 - y) / 20), pages = Math.max(1, (shown.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        if (list.isEmpty()) labelWrap(x, y + 4, t(conqBosses ? "ui.conq.mon_no_boss" : "ui.conq.mon_none"), W - 24);
        else if (shown.isEmpty()) label(x, y + 4, "§7" + t("ui.conq.filter_none"));
        for (int k = 0; k < rows; k++) {
            int si = conqPage * rows + k;
            if (si >= shown.size()) break;
            int i = shown.get(si);
            JsonObject o = list.get(i).getAsJsonObject();
            int ry = y + k * 20;
            String type = HordeJson.str(o, "entity_type", HordeJson.str(o, "entityType", "?"));
            String nm = conqBosses ? HordeJson.str(o, "bossName", "") : HordeJson.str(o, "custom_name", "");
            entityIcon(x, ry + 1, type);
            double hp = conqBosses ? HordeJson.dbl(o, "maxHealth", 150) : HordeJson.dbl(o, "max_health", HordeJson.dbl(o, "maxHealth", 20));
            double dmg = conqBosses ? HordeJson.dbl(o, "attackDamage", 8) : HordeJson.dbl(o, "attack_damage", 2);
            String stats = " §c♥" + (int) hp + " §7⚔" + (dmg == Math.floor(dmg) ? String.valueOf((int) dmg) : String.format(java.util.Locale.ROOT, "%.1f", dmg));
            // Clic sur le nom : sa fiche complète (stats, équipement, butin, compétences) dans l'onglet Mobs / Boss
            final int idx = i;
            button(x + 18, ry + 1, nameW - 18, "§f" + fitText(entityName(type, nm), nameW - 30 - font.width(stats.replaceAll("§.", ""))) + stats, () -> {
                if (conqBosses) { selBoss = idx; switchTab(T_BOSS); } else { selMob = idx; switchTab(T_MOBS); }
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t(conqBosses ? "ui.conq.tip_open_boss" : "ui.conq.tip_open_mob"))));
            if (conqBosses) {
                String role = HordeJson.str(o, "conquestRole", "both");
                button(c1, ry + 1, 62, (role.equals("warlord") ? "§5" : role.equals("guardian") ? "§c" : "§7") + fitText(t("ui.conq.role_" + role), 56), () -> {
                    o.addProperty("conquestRole", cycle(java.util.List.of("both", "guardian", "warlord"), HordeJson.str(o, "conquestRole", "both"), 1));
                    changed();
                    init();
                }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.tip_role"))));
                tip(intBox(c1 + 66, ry + 2, 26, HordeJson.num(o, "conquestWeight", 1), v -> { o.addProperty("conquestWeight", Math.max(0, Math.min(999, v))); changed(); }), "ui.conq.tip_boss_weight");
                tip(intBox(c1 + 98, ry + 2, 22, HordeJson.num(o, "conquestFrom", 0), v -> { if (v <= 0) o.remove("conquestFrom"); else o.addProperty("conquestFrom", Math.min(999, v)); changed(); }), "ui.conq.tip_boss_from");
                label(c1 + 122, ry + 5, "§8→");
                tip(intBox(c1 + 130, ry + 2, 22, HordeJson.num(o, "conquestTo", 0), v -> { if (v <= 0) o.remove("conquestTo"); else o.addProperty("conquestTo", Math.min(999, v)); changed(); }), "ui.conq.tip_boss_to");
                int nsk = o.has("conquestSkills") && o.get("conquestSkills").isJsonArray() ? o.getAsJsonArray("conquestSkills").size() : 0;
                button(c1 + 156, ry + 1, 64, (nsk > 0 ? "§d" : "§8") + fitText(com.wavesurvivor.i18n.WSLang.t("ui.conq.boss_skills_btn", nsk), 58),
                        () -> { conqBossSkills = idx; init(); })
                        .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.tip_boss_skills"))));
                // 2.2 — Arène du boss (aucune = sommet de la forteresse) : clic = arène suivante
                java.util.List<String> ar = new java.util.ArrayList<>(java.util.List.of(""));
                JsonObject cq = conq();
                if (cq.has("arenas") && cq.get("arenas").isJsonArray())
                    for (var el : cq.getAsJsonArray("arenas")) if (el.isJsonObject() && el.getAsJsonObject().has("id")) ar.add(el.getAsJsonObject().get("id").getAsString());
                String cur = HordeJson.str(o, "arena", "");
                button(c1 + 224, ry + 1, 66, (cur.isEmpty() ? "§8" + t("ui.conq.arena_none") : "§6" + fitText(cur, 60)), () -> {
                    String nx = cycle(ar, HordeJson.str(o, "arena", ""), 1);
                    if (nx.isEmpty()) o.remove("arena"); else o.addProperty("arena", nx);
                    changed();
                    init();
                }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.tip_boss_arena"))));
            } else {
                int auto = Math.max(1, (int) Math.round(Math.max(1, hp) / 20.0 * (1 + Math.max(0, dmg) / 6.0)));
                tip(intBox(c1, ry + 2, 26, HordeJson.num(o, "conquestCost", 0), v -> { if (v <= 0) o.remove("conquestCost"); else o.addProperty("conquestCost", Math.min(999, v)); changed(); }), "ui.conq.tip_cost");
                label(c1 + 29, ry + 5, "§8(" + auto + ")");
                tip(intBox(c1 + 62, ry + 2, 24, HordeJson.num(o, "min_wave", 0), v -> { if (v <= 0) o.remove("min_wave"); else o.addProperty("min_wave", Math.min(60, v)); changed(); }), "ui.conq.tip_from");
            }
            com.google.gson.JsonArray th = o.has("conquestThemes") && o.get("conquestThemes").isJsonArray() ? o.getAsJsonArray("conquestThemes") : null;
            for (int j = 0; j < themes.length; j++) {
                String tid = themes[j];
                boolean in = th == null || th.isEmpty() || th.contains(new com.google.gson.JsonPrimitive(tid));
                button(thX + j * (thW + 2), ry + 1, thW, (in ? "§a" : "§8") + fitText(t("ui.conq.theme_short." + tid), thW - 4), () -> {
                    com.google.gson.JsonArray cur = o.has("conquestThemes") && o.get("conquestThemes").isJsonArray() ? o.getAsJsonArray("conquestThemes") : null;
                    java.util.List<String> set = new java.util.ArrayList<>();
                    if (cur == null || cur.isEmpty()) set.addAll(java.util.List.of(themes));
                    else for (var e : cur) set.add(e.getAsString());
                    if (set.contains(tid)) set.remove(tid); else set.add(tid);
                    if (set.isEmpty() || set.size() == themes.length) o.remove("conquestThemes");
                    else {
                        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
                        for (String s : set) a.add(s);
                        o.add("conquestThemes", a);
                    }
                    changed();
                    init();
                }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("conquest.theme." + tid) + " — " + t(in ? "ui.conq.theme_in" : "ui.conq.theme_out"))));
            }
            button(thX + themes.length * (thW + 2) + 4, ry + 1, 16, "§c✖", () -> { list.remove(idx); changed(); init(); })
                    .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.tip_remove"))));
        }
        int by = y + rows * 20 + 2;
        // Ajouter : un monstre (liste des créatures) ou un gardien (fiche de boss neuve)
        button(x, by, 120, "§a" + t(conqBosses ? ("warlord".equals(conqBossRole) ? "ui.conq.add_warlord" : "ui.conq.add_guardian") : "ui.conq.add_monster"), () -> {
            if (conqBosses) {
                JsonObject nb = new JsonObject();
                nb.addProperty("waveNumber", 1);
                nb.addProperty("bossName", t("ui.conq.new_guardian"));
                nb.addProperty("entityType", "minecraft:wither_skeleton");
                nb.addProperty("useCustomEntity", false);
                nb.addProperty("customEntityName", "");
                nb.addProperty("maxHealth", 150);
                nb.addProperty("attackDamage", 8);
                nb.addProperty("movementSpeed", 0.25);
                nb.addProperty("knockbackResistance", 0.8);
                nb.add("equipment", new JsonObject());
                nb.addProperty("useMinionSummon", false);
                nb.add("minionConfig", new JsonObject());
                nb.add("lootTable", new com.google.gson.JsonArray());
                nb.addProperty("conquestRole", conqBossRole);
                if ("warlord".equals(conqBossRole)) { nb.addProperty("bossName", t("ui.conq.new_warlord")); nb.addProperty("maxHealth", 400); nb.addProperty("attackDamage", 12); }
                nb.addProperty("conquestWeight", 1);
                list.add(nb);
                cd().add("bossWaves", list);
                conqPage = (list.size() - 1) / rows;
                changed();
                init();
            } else {
                openEntityPicker("", id -> {
                    JsonObject o = new JsonObject();
                    o.addProperty("entity_type", id);
                    o.addProperty("max_health", 20);
                    o.addProperty("attack_damage", 3);
                    o.addProperty("movement_speed", 0.25);
                    o.addProperty("follow_range", 32);
                    list.add(o);
                    cd().add("hordeEntities", list);
                    conqPage = (list.size() - 1) / rows;
                    init();
                });
            }
        });
        pager(x + 126, by, pages);
        if (conqBosses) {   // réglages généraux : compétences tirées par défaut (gardiens), phases et renforts (Seigneur)
            boolean war = "warlord".equals(conqBossRole);
            button(x + 196, by, 170, "§7⚙ " + t(war ? "ui.conq.warlord_fight" : "ui.conq.guardian_settings"),
                    () -> { conqElites = true; conqEliteSub = war ? 2 : 1; init(); });
            hint(x + 372, by + 4, t(war ? "ui.conq.hint_warlords_list" : "ui.conq.hint_guardians_list"));
        } else hint(x + 196, by + 4, t("ui.conq.hint_monsters"));
    }

    // ─── Monstres › Élites & Seigneur de guerre ───

    private static boolean conqElites = false;
    /** Filtre par thème des tableaux Monstres / Gardiens (−1 = tous), gardien dont on édite les compétences (−1 = aucun). */
    private static int conqThemeFilter = -1, conqBossSkills = -1;
    /** Liste de boss affichée : « guardian » (gardiens du sommet) ou « warlord » (Seigneurs de guerre). */
    private static String conqBossRole = "guardian";
    private static int conqEliteSub = 0;

    /** Liste de compétences d'une fiche (puces + ✖, « + », « ↺ ») ; absente = celles d'origine. Renvoie le y suivant. */
    private int skillChips(JsonObject c, String key, java.util.List<String> defaults, int x, int y, int maxW) {
        com.google.gson.JsonArray arr = c.has(key) && c.get(key).isJsonArray() ? c.getAsJsonArray(key) : null;
        java.util.List<String> cur = new java.util.ArrayList<>();
        if (arr != null) for (var el : arr) cur.add(el.getAsString());
        else cur.addAll(defaults);
        String head = t("ui.conq.skills") + (arr == null ? " " + t("ui.conq.skills_default") : "");
        label(x, y + 4, "§7" + head);
        int cx = x + font.width(head) + 6, cy = y;
        Runnable ensure = () -> {
            if (!c.has(key) || !c.get(key).isJsonArray()) {
                com.google.gson.JsonArray a = new com.google.gson.JsonArray();
                for (String s : defaults) a.add(s);
                c.add(key, a);
            }
        };
        for (int i = 0; i < cur.size(); i++) {
            String n = cur.get(i);
            String lbl = fitText(t(n), 110);
            int bw = font.width(lbl) + 10;
            if (cx + bw + 18 > x + maxW) { cx = x; cy += 18; }
            button(cx, cy, bw, "§d" + lbl, () -> {}).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(n + "\n" + unitSkillTip(n))));
            final int idx = i;
            button(cx + bw, cy, 16, "§c✖", () -> {
                ensure.run();
                c.getAsJsonArray(key).remove(idx);
                changed();
                init();
            });
            cx += bw + 20;
        }
        if (cx + 64 > x + maxW) { cx = x; cy += 18; }
        button(cx, cy, 60, "§a" + t("ui.conq.skill_add"), () -> {
            java.util.List<String[]> entries = new java.util.ArrayList<>();
            for (com.google.gson.JsonElement el : skillDefs()) {
                if (!el.isJsonObject()) continue;
                String sn = HordeJson.str(el.getAsJsonObject(), "skillName", "");
                if (sn.isEmpty()) continue;
                String type = HordeJson.str(el.getAsJsonObject(), "skillType", "");
                entries.add(new String[]{sn, (sn.startsWith("conq_") ? "§6" : "§d") + t(sn), CustomEntityEditorScreen.typeLabel(type).replaceAll("§.", "")});
            }
            entries.sort((a, b) -> a[1].compareToIgnoreCase(b[1]));
            minecraft.setScreen(new ListPickerScreen(this, t("ui.conq.skill_pick"), entries, "", sn -> {
                ensure.run();
                com.google.gson.JsonArray a = c.getAsJsonArray(key);
                if (!a.contains(new com.google.gson.JsonPrimitive(sn))) a.add(sn);
                changed();
            }, true, this::unitSkillTip));
        });
        if (arr != null) button(cx + 64, cy, 20, "§e↺", () -> { c.remove(key); changed(); init(); });
        return cy + 20;
    }

    private void conqElitesView(int x, int y) {
        JsonObject c = conq();
        var def = new com.wavesurvivor.config.model.HordeConfigMultiData.ConquestSettings();
        String[] subs = {"ui.conq.el_elites", "ui.conq.el_guardians", "ui.conq.el_warlord"};
        for (int i = 0; i < subs.length; i++) {
            final int k = i;
            button(x + i * 124, y - 2, 120, (conqEliteSub == i ? "§e§l" : "§7") + t(subs[i]), () -> { conqEliteSub = k; init(); });
        }
        y += 22;
        int maxW = W - 24;
        if (conqEliteSub == 0) {
            flow(x, y);
            cDbl(c, "ui.conq.el_hp", "eliteHpMult", 2.5, 0.1, 100, 34);
            cDbl(c, "ui.conq.el_dmg", "eliteDamageMult", 1.4, 0.1, 100, 34);
            cInt(c, "ui.conq.el_skills", "eliteSkillCount", 1, 0, 10, 20);
            cInt(c, "ui.conq.el_skills_late", "eliteSkillCountLate", 2, 0, 10, 20);
            cInt(c, "ui.conq.el_late_from", "eliteSkillLateFrom", 8, 1, 999, 26);
            y = skillChips(c, "eliteSkills", def.eliteSkills, x, next() + 2, maxW);
            hint(x, y + 4, t("ui.conq.hint_elites"));
        } else if (conqEliteSub == 1) {
            flow(x, y);
            cInt(c, "ui.conq.gd_base", "guardianSkillBase", 2, 0, 10, 20);
            cInt(c, "ui.conq.gd_up1", "guardianSkillUp1", 4, 1, 999, 26);
            cInt(c, "ui.conq.gd_up2", "guardianSkillUp2", 10, 1, 999, 26);
            y = skillChips(c, "guardianSkills", def.guardianSkills, x, next() + 2, maxW);
            hint(x, y + 4, t("ui.conq.hint_guardians"));
        } else {
            if (!c.has("warlord") || !c.get("warlord").isJsonObject()) {
                labelWrap(x, y, t("ui.conq.wl_builtin"), maxW);
                button(x, y + 34, 220, "§a" + t("ui.conq.loot_custom"), () -> {
                    c.add("warlord", com.wavesurvivor.horde.conquest.ConquestRun.warlordDefaults());
                    changed();
                    init();
                });
                skillChips(c, "warlordSkills", def.warlordSkills, x, y + 58, maxW);
                return;
            }
            JsonObject w = c.getAsJsonObject("warlord");
            flow(x, y);
            cDbl(w, "ui.conq.wl_scale", "scale", 2.2, 0.5, 6, 30);
            cDbl(w, "ui.conq.wl_kb", "knockback", 0.8, 0, 1, 30);
            cInt(w, "ui.conq.wl_gskills", "guardianSkills", 4, 0, 10, 20);
            cDbl(w, "ui.conq.wl_rhp", "reinforceHp", 2.5, 0.1, 100, 30);
            cDbl(w, "ui.conq.wl_rdmg", "reinforceDamage", 1.4, 0.1, 100, 30);
            y = skillChips(c, "warlordSkills", def.warlordSkills, x, next() + 2, maxW);
            // Phases : seuil de PV, renforts (+ par joueur), effets, compétences gagnées
            com.google.gson.JsonArray phases = HordeJson.arr(w, "phases");
            label(x, y + 2, "§6" + t("ui.conq.wl_phases"));
            label(x + 70, y + 2, "§8" + t("ui.conq.wl_phase_cols"));
            y += 13;
            for (int i = 0; i < phases.size() && i < 5; i++) {
                JsonObject ph = phases.get(i).getAsJsonObject();
                int ry = y + i * 18;
                label(x, ry + 4, "§f" + (i + 1));
                intBox(x + 10, ry, 26, HordeJson.num(ph, "at", 50), v -> { ph.addProperty("at", Math.max(1, Math.min(99, v))); changed(); });
                label(x + 38, ry + 4, "§7%");
                intBox(x + 50, ry, 22, HordeJson.num(ph, "reinforce", 0), v -> { ph.addProperty("reinforce", Math.max(0, Math.min(30, v))); changed(); });
                label(x + 74, ry + 4, "§7+");
                intBox(x + 82, ry, 20, HordeJson.num(ph, "perPlayer", 0), v -> { ph.addProperty("perPlayer", Math.max(0, Math.min(10, v))); changed(); });
                int ew = (maxW - 130) / 2;
                EditBox eff = text(x + 106, ry, ew, effectsText(ph), v -> ph.add("effects", parseEffects(v)));
                eff.setHint(Component.literal("§8speed:0, strength:1"));
                EditBox sk = text(x + 110 + ew, ry, ew, skillsText(ph), v -> ph.add("skills", parseList(v)));
                sk.setHint(Component.literal("§8" + t("ui.conq.wl_skills_hint")));
                final int del = i;
                button(x + maxW - 16, ry, 16, "§c✖", () -> { phases.remove(del); changed(); init(); });
            }
            int by = y + Math.min(5, phases.size()) * 18 + 2;
            if (phases.size() < 5) button(x, by, 90, "§a" + t("ui.conq.wl_add_phase"), () -> {
                JsonObject ph = new JsonObject();
                ph.addProperty("at", 10);
                ph.addProperty("reinforce", 2);
                ph.addProperty("perPlayer", 1);
                ph.add("effects", new com.google.gson.JsonArray());
                ph.add("skills", new com.google.gson.JsonArray());
                phases.add(ph);
                w.add("phases", phases);
                changed();
                init();
            });
            button(x + 94, by, 150, "§e↺ " + t("ui.conq.loot_reset"), () -> { c.remove("warlord"); changed(); init(); });
            hint(x + 250, by + 4, t("ui.conq.hint_warlord"));
        }
    }

    /** « speed:0, strength:1 » ⇄ [{id, amp}] (espace de noms minecraft par défaut). */
    private static String effectsText(JsonObject ph) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (ph.has("effects") && ph.get("effects").isJsonArray()) for (var el : ph.getAsJsonArray("effects")) {
            if (!el.isJsonObject()) continue;
            String id = HordeJson.str(el.getAsJsonObject(), "id", "");
            if (id.startsWith("minecraft:")) id = id.substring(10);
            parts.add(id + ":" + HordeJson.num(el.getAsJsonObject(), "amp", 0));
        }
        return String.join(", ", parts);
    }

    private static com.google.gson.JsonArray parseEffects(String v) {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (String part : v.split(",")) {
            String s = part.trim();
            if (s.isEmpty()) continue;
            int amp = 0, colon = s.lastIndexOf(':');
            if (colon > 0 && s.substring(colon + 1).trim().matches("\\d+")) {
                amp = Integer.parseInt(s.substring(colon + 1).trim());
                s = s.substring(0, colon).trim();
            }
            JsonObject e = new JsonObject();
            e.addProperty("id", s.contains(":") ? s : "minecraft:" + s);
            e.addProperty("amp", Math.min(9, amp));
            a.add(e);
        }
        return a;
    }

    private static String skillsText(JsonObject ph) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (ph.has("skills") && ph.get("skills").isJsonArray()) for (var el : ph.getAsJsonArray("skills")) parts.add(el.getAsString());
        return String.join(", ", parts);
    }

    private static com.google.gson.JsonArray parseList(String v) {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (String part : v.split(",")) if (!part.trim().isEmpty()) a.add(part.trim());
        return a;
    }

    /** Clé d'un monstre pour l'import (type + thèmes) : le même type peut exister pour deux groupes de thèmes. */
    private static String monKey(JsonObject o) {
        String th = o.has("conquestThemes") ? o.get("conquestThemes").toString() : "";
        return HordeJson.str(o, "entity_type", "") + "|" + th;
    }

    /** 2.3 — Grille des rôles du thème : montagne (false) ou habillage des façades (true). */
    private static int conqRoleSet;

    private void conqThemes(JsonObject c, int x, int y) {
        var builtIn = com.wavesurvivor.horde.conquest.gen.FortressTheme.builtIn();
        conqTheme = Math.floorMod(conqTheme, builtIn.size());
        var base = builtIn.get(conqTheme);
        JsonObject all = HordeJson.obj(c, "themes");
        JsonObject o = HordeJson.obj(all, base.id);
        button(x, y - 2, 150, "§e" + t("conquest.theme." + base.id) + " ▶", () -> { conqTheme++; init(); });
        boolean on = HordeJson.bool(o, "enabled", true);
        button(x + 156, y - 2, 110, t("ui.conq.theme_on") + (on ? t("ui.oui_f7a6") : t("ui.non_0835")), () -> { o.addProperty("enabled", !on); changed(); init(); });
        label(x + 272, y + 2, "§7" + t("ui.conq.theme_weight"));
        int ww = font.width(t("ui.conq.theme_weight")) + 4;
        intBox(x + 272 + ww, y - 2, 24, HordeJson.num(o, "weight", 1), v -> { o.addProperty("weight", Math.max(0, Math.min(100, v))); changed(); });
        y += 22;
        String[] roles = com.wavesurvivor.horde.conquest.gen.FortressTheme.ROLES;
        int colW = (W - 24 - 8) / 3, lw = 58;
        for (int i = 0; i < roles.length; i++) {
            String r = roles[i];
            int cx = x + (i / 5) * (colW + 4), ry = y + (i % 5) * 22;
            label(cx, ry + 5, "§7" + fitText(t("ui.conq.role." + r), lw - 4));
            String def = base.roles.getOrDefault(r, ""), val = HordeJson.str(o, r, "");
            String shown = val.isBlank() ? def : val;
            if (!"banner".equals(r)) itemIcon(cx + lw, ry, shown.replaceAll("\\[.*", ""));
            int fw = colW - lw - 22;
            EditBox e = text(cx + lw + 19, ry + 1, fw, val, v -> { if (v.isBlank()) o.remove(r); else o.addProperty(r, v.trim()); });
            e.setHint(Component.literal("§8" + fitText(def.startsWith("minecraft:") ? def.substring(10) : def, fw - 8)));
            e.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.role." + r) + "\n§7" + t("ui.conq.theme_default") + " §f" + def)));
        }
        // 2.3 — Montagne : interrupteur global (toute la horde) et poids des modèles de bâtiment pour ce thème
        int my = y + 5 * 22 + 2;
        boolean mt = HordeJson.bool(c, "mountain", true);
        button(x, my, 110, t("ui.conq.mountain") + (mt ? t("ui.oui_f7a6") : t("ui.non_0835")), () -> { c.addProperty("mountain", !mt); changed(); init(); })
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.mountain_tip"))));
        label(x + 118, my + 5, "§7" + t("ui.conq.models"));
        JsonObject mo = HordeJson.obj(o, "models");
        int mx = x + 122 + font.width(t("ui.conq.models"));
        for (String m : com.wavesurvivor.horde.conquest.gen.FortressTheme.MODELS) {
            if ("pyramid".equals(m) && !com.wavesurvivor.horde.conquest.gen.FortressGen.pyramidAllowed(base.id)) continue;
            label(mx, my + 5, "§f" + t("ui.conq.model." + m));
            mx += font.width(t("ui.conq.model." + m)) + 4;
            intBox(mx, my, 24, HordeJson.num(mo, m, 1), v -> { mo.addProperty(m, Math.max(0, Math.min(100, v))); changed(); });
            mx += 32;
        }
        // 2.3 — Rôles de la montagne ou de l'habillage des façades (même grille 3 × 3, bouton pour basculer) et annexes
        int ry0 = my + 24;
        int set = Math.floorMod(conqRoleSet, 3);   // 0 montagne, 1 façades, 2 murs intérieurs
        boolean fset = set == 1, iset = set == 2;
        String[] setKeys = {"ui.conq.mroles", "ui.conq.froles", "ui.conq.iroles"};
        label(x, ry0 + 2, "§6" + t(setKeys[set]));
        button(x + 8 + font.width(t(setKeys[set])), ry0 - 3, 110, "⇄ " + t(setKeys[(set + 1) % 3]),
                () -> { conqRoleSet = (set + 1) % 3; init(); });
        ry0 += 12;
        String[] mroles = iset ? com.wavesurvivor.horde.conquest.gen.FortressTheme.IROLES : fset ? com.wavesurvivor.horde.conquest.gen.FortressTheme.FROLES : com.wavesurvivor.horde.conquest.gen.FortressTheme.MROLES;
        for (int i = 0; i < mroles.length; i++) {
            String r = mroles[i];
            int cx = x + (i / 3) * (colW + 4), ry = ry0 + (i % 3) * 22;
            label(cx, ry + 5, "§7" + fitText(t("ui.conq.role." + r), lw - 4));
            String def0 = iset ? com.wavesurvivor.horde.conquest.gen.FortressTheme.iDefault(base.id, r, false) : fset ? com.wavesurvivor.horde.conquest.gen.FortressTheme.fDefault(base.id, r) : com.wavesurvivor.horde.conquest.gen.FortressTheme.mDefault(base.id, r);
            String def = def0.isEmpty() ? (fset ? "→ " + com.wavesurvivor.horde.conquest.gen.FortressTheme.fFallback(r) : "—") : def0;
            String val = HordeJson.str(o, r, "");
            String shown = val.isBlank() ? def0 : val;
            if (shown.startsWith("minecraft:")) itemIcon(cx + lw, ry, shown);
            int fw = colW - lw - 22;
            EditBox e = text(cx + lw + 19, ry + 1, fw, val, v -> { if (v.isBlank()) o.remove(r); else o.addProperty(r, v.trim()); });
            e.setHint(Component.literal("§8" + fitText(def.startsWith("minecraft:") ? def.substring(10) : def, fw - 8)));
            e.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.role." + r) + "\n§7" + t("ui.conq.theme_default") + " §f"
                    + def + ("m_tree".equals(r) ? "\n§7" + t("ui.conq.tree_tip") : ""))));
        }
        int ay = ry0 + 3 * 22 + 2;
        label(x, ay + 5, "§7" + t("ui.conq.annexes"));
        JsonObject an = HordeJson.obj(c, "annexes");
        int ax = x + 4 + font.width(t("ui.conq.annexes"));
        java.util.List<String> aids = new java.util.ArrayList<>(com.wavesurvivor.horde.conquest.gen.FortressGen.ANNEXES.keySet());
        aids.add("none");
        for (String id : aids) {
            label(ax, ay + 5, "§f" + t("ui.conq.annex." + id));
            ax += font.width(t("ui.conq.annex." + id)) + 4;
            intBox(ax, ay, 24, HordeJson.num(an, id, "garden".equals(id) ? 1 : 0), v -> { an.addProperty(id, Math.max(0, Math.min(1000, v))); changed(); });
            ax += 32;
        }
        hint(x, ay + 26, t("ui.conq.hint_themes") + " " + t("ui.conq.models_tip") + " " + t("ui.conq.annexes_tip"));
    }

    // ─── Bénédictions en Conquête ───

    private static final String[] RARITY_KEYS = {"ui.conq.rarity0", "ui.conq.rarity1", "ui.conq.rarity2", "ui.conq.rarity3"};

    /** Bouton de rareté minimale (commune → légendaire), cyclique. */
    private void rarityBtn(JsonObject o, String lblKey, String key, int def) {
        fl(t(lblKey));
        int v = Math.max(0, Math.min(3, HordeJson.num(o, key, def)));
        fBtn(80, t(RARITY_KEYS[v]), () -> { o.addProperty(key, (v + 1) % 4); changed(); init(); });
    }

    private void conqBlessings(JsonObject c, int x, int y) {
        JsonObject b = HordeJson.obj(c, "blessings");
        y = sec(x, y, "ui.conq.sec_bless_run");
        flow(x, y);
        boolean floorOn = HordeJson.bool(b, "floorBlessing", true);
        fl(t("ui.conq.bless_floor"));
        fBtn(40, floorOn ? t("ui.oui_f7a6") : t("ui.non_0835"), () -> { b.addProperty("floorBlessing", !floorOn); changed(); init(); });
        cInt(b, "ui.conq.bless_floor_bonus", "floorBonus", 0, 0, 60, 22);
        cInt(b, "ui.conq.bless_captive", "captiveChance", 50, 0, 100, 26);
        cInt(b, "ui.conq.bless_curse", "curseChance", -1, -1, 100, 26);
        y = sec(x, next() + 2, "ui.conq.sec_bless_events");
        flow(x, y);
        rarityBtn(b, "ui.conq.bless_altar", "altarRarity", 3);
        cInt(b, "ui.conq.bless_altar_curses", "altarCurses", 2, 0, 10, 20);
        rarityBtn(b, "ui.conq.bless_pact", "pactRarity", 1);
        rarityBtn(b, "ui.conq.bless_fountain", "fountainRarity", 1);
        y = sec(x, next() + 2, "ui.conq.sec_bless_banned");
        // Catégories de bénédictions (catalogue reçu du serveur) : vert = possible, rouge = interdite dans la Conquête
        java.util.Map<String, com.wavesurvivor.horde.benediction.RogueUpgrade> cats = new java.util.LinkedHashMap<>();
        for (var u : com.wavesurvivor.horde.benediction.RogueUpgradeRegistry.all()) {
            var cur = cats.get(u.category());
            if (cur == null || u.rarity() < cur.rarity()) cats.put(u.category(), u);
        }
        java.util.List<String> ids = new java.util.ArrayList<>(cats.keySet());
        ids.sort((p, q) -> cats.get(p).name().compareToIgnoreCase(cats.get(q).name()));
        com.google.gson.JsonArray banned = HordeJson.arr(b, "banned");
        int cols = 4, colW = (W - 24) / cols, rowsN = Math.max(2, (top + H - 44 - y) / 18), per = cols * rowsN;
        int pages = Math.max(1, (ids.size() + per - 1) / per);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        for (int k = 0; k < per; k++) {
            int i = conqPage * per + k;
            if (i >= ids.size()) break;
            String cat = ids.get(i);
            var u = cats.get(cat);
            boolean ban = banned.contains(new com.google.gson.JsonPrimitive(cat));
            boolean curse = "curse".equalsIgnoreCase(u.family());
            String nm = u.name().replaceAll("\\s+[IVX]+$", "");
            button(x + (k % cols) * colW, y + (k / cols) * 18, colW - 4, (ban ? "§c✖ " : curse ? "§5" : "§a") + fitText(nm, colW - 18), () -> {
                if (ban) banned.remove(new com.google.gson.JsonPrimitive(cat)); else banned.add(cat);
                b.add("banned", banned);
                changed();
                init();
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(u.name() + "\n§8" + cat)));
        }
        int by = y + rowsN * 18 + 2;
        pager(x, by, pages);
        button(x + 70, by, 150, "§e↺ " + t("ui.conq.loot_reset"), () -> { c.remove("blessings"); changed(); init(); });
        hint(x + 226, by + 4, t("ui.conq.hint_bless"));
    }

    // ─── Salles : variants faits à la main et leurs chances ───

    private static int conqRoomKind = 2, conqRoomSize = 13, conqRoomTheme = 0;
    private static java.util.List<String[]> roomList = null;
    private static boolean roomAsked;

    /** Liste des variants reçue du serveur : l'écran se redessine. */
    public static void receiveRooms(java.util.List<String[]> rooms) {
        roomList = rooms;
        if (Minecraft.getInstance().screen instanceof HordeEditorScreen s) s.init();
    }

    private void askRooms() {
        roomAsked = true;
        com.wavesurvivor.network.NetworkHandler.CHANNEL.sendToServer(com.wavesurvivor.network.ConquestRoomsPacket.ask());
    }

    private void roomCommand(String cmd) {
        if (minecraft.player != null) minecraft.player.connection.sendCommand("ws conquest room " + cmd);
    }

    /** Plan des étages : chances des salles du trésor / secrète / utilitaires, leurs sortes, part de monstres par type de salle. */
    private void conqLayout(JsonObject c, int x, int y) {
        JsonObject lo = HordeJson.obj(c, "layout");
        y = sec(x, y, "ui.conq.sec_layout_rooms");
        flow(x, y);
        cInt(lo, "ui.conq.layout_treasure", "treasureChance", 100, 0, 100, 26);
        cInt(lo, "ui.conq.layout_secret", "secretChance", 100, 0, 100, 26);
        cInt(lo, "ui.conq.layout_utility", "utilityChance", 100, 0, 100, 26);
        cInt(lo, "ui.conq.layout_util_count", "utilityCount", 1, 0, 4, 20);
        cInt(lo, "ui.conq.layout_garden", "gardenEvent", 70, 0, 100, 26);
        y = sec(x, next() + 2, "ui.conq.sec_layout_util");
        flow(x, y);
        JsonObject u = HordeJson.obj(lo, "utility");
        String[][] uw = {{"enchant", "30"}, {"chapel_grace", "20"}, {"chapel_taint", "20"}, {"warforge", "30"}};
        for (String[] e : uw) {
            fl(t("conquest.room.kind." + e[0]));
            fInt(26, HordeJson.num(u, e[0], Integer.parseInt(e[1])), v -> u.addProperty(e[0], Math.max(0, Math.min(1000, v))));
        }
        y = sec(x, next() + 2, "ui.conq.sec_layout_monsters");
        flow(x, y);
        JsonObject m = HordeJson.obj(lo, "monsters");
        for (var k : com.wavesurvivor.horde.conquest.ConquestRooms.MONSTER_KINDS) {
            String id = k.name().toLowerCase(java.util.Locale.ROOT);
            double def = k == com.wavesurvivor.horde.conquest.gen.FortressGen.Kind.COMBAT || k == com.wavesurvivor.horde.conquest.gen.FortressGen.Kind.GALLERY
                    || k == com.wavesurvivor.horde.conquest.gen.FortressGen.Kind.STAIRS ? 1 : 0;
            fl(t("conquest.room.kind." + id));
            fDbl(30, HordeJson.dbl(m, id, def), v -> m.addProperty(id, Math.max(0, Math.min(20, v))));
        }
        button(x, next() + 2, 150, "§e↺ " + t("ui.conq.loot_reset"), () -> { c.remove("layout"); changed(); init(); });
        hint(x + 156, next() + 6, t("ui.conq.hint_layout"));
    }

    /** Pose une salle (l'éditeur se ferme pour la voir) : seulement si la horde est enregistrée. */
    private void roomPlace(String cmd) {
        if (dirty) { status = t("ui.conq.room_save_first"); return; }
        roomCommand(cmd);
        onClose();
    }

    private static int conqRoomView = 0;

    private void conqRooms(JsonObject c, int x, int y) {
        button(x, y - 2, 120, (conqRoomView == 0 ? "§e§l" : "§7") + t("ui.conq.room_view_variants"), () -> { conqRoomView = 0; conqPage = 0; init(); });
        button(x + 124, y - 2, 120, (conqRoomView == 1 ? "§e§l" : "§7") + t("ui.conq.room_view_layout"), () -> { conqRoomView = 1; init(); });
        y += 20;
        if (conqRoomView == 1) { conqLayout(c, x, y); return; }
        if (!roomAsked) askRooms();
        com.wavesurvivor.horde.conquest.gen.FortressGen.Kind[] kinds = com.wavesurvivor.horde.conquest.gen.FortressGen.Kind.values();
        conqRoomKind = Math.floorMod(conqRoomKind, kinds.length);
        var kind = kinds[conqRoomKind];
        String kid = kind.name().toLowerCase(java.util.Locale.ROOT);
        button(x, y - 2, 18, "◀", () -> { conqRoomKind--; conqPage = 0; init(); });
        button(x + 20, y - 2, 130, "§e" + fitText(t("conquest.room.kind." + kid), 124), () -> { conqRoomKind++; conqPage = 0; init(); });
        button(x + 152, y - 2, 18, "▶", () -> { conqRoomKind++; conqPage = 0; init(); });
        int bx = x + 176;
        if (kind == com.wavesurvivor.horde.conquest.gen.FortressGen.Kind.COMBAT) {
            button(bx, y - 2, 60, "§7" + conqRoomSize + "×" + conqRoomSize, () -> { conqRoomSize = conqRoomSize == 9 ? 13 : conqRoomSize == 13 ? 17 : 9; init(); });
            bx += 64;
        }
        String[] themes = {"stone", "nether", "frost", "desert", "rift", "ruins"};
        conqRoomTheme = Math.floorMod(conqRoomTheme, themes.length);
        String bt = themes[conqRoomTheme];
        button(bx, y - 2, 90, "§7" + t("ui.conq.room_in") + " §f" + fitText(t("conquest.theme." + bt), 50), () -> { conqRoomTheme++; init(); })
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.room_in_tip"))));
        bx += 94;
        int sizeArg = kind == com.wavesurvivor.horde.conquest.gen.FortressGen.Kind.COMBAT ? conqRoomSize : 13;
        button(bx, y - 2, 150, "§a" + t("ui.conq.room_new"), () -> roomPlace("edit " + kid + " " + sizeArg + " " + bt));
        button(bx + 154, y - 2, 80, "§7↻ " + t("ui.conq.room_refresh"), this::askRooms);
        y += 22;
        JsonObject rooms = HordeJson.obj(c, "rooms");
        JsonObject kc = HordeJson.obj(rooms, kid);
        JsonObject vs = HordeJson.obj(kc, "variants");
        // Familles : version de base + versions par thème (« nom.thème »)
        java.util.Map<String, String[]> fams = new java.util.LinkedHashMap<>();
        java.util.Map<String, java.util.Set<String>> versions = new java.util.HashMap<>();
        if (roomList != null) for (String[] r : roomList) {
            if (!r[0].equals(kid)) continue;
            String base = com.wavesurvivor.horde.conquest.ConquestRooms.baseOf(r[1]), th0 = com.wavesurvivor.horde.conquest.ConquestRooms.themeOf(r[1]);
            if (th0 == null || !fams.containsKey(base)) fams.put(base, new String[]{r[0], base, r[2], r[3]});
            if (th0 != null) versions.computeIfAbsent(base, q -> new java.util.HashSet<>()).add(th0);
        }
        java.util.List<String[]> mine = new java.util.ArrayList<>(fams.values());
        int builtin = HordeJson.num(kc, "builtin", com.wavesurvivor.horde.conquest.ConquestRooms.defaultBuiltin(kind));
        int total = builtin;
        for (String[] r : mine) total += Math.max(0, HordeJson.num(HordeJson.obj(vs, r[1]), "weight", 100));
        label(x, y + 4, "§f" + t("ui.conq.room_builtin"));
        int lw = font.width(t("ui.conq.room_builtin")) + 6;
        intBox(x + lw, y, 30, builtin, v -> { kc.addProperty("builtin", Math.max(0, Math.min(1000, v))); changed(); });
        label(x + lw + 36, y + 4, "§7" + (total > 0 ? Math.round(builtin * 100.0 / total) : 0) + " %");
        y += 20;
        if (roomList == null) { label(x, y + 4, "§7" + t("ui.conq.room_loading")); return; }
        if (mine.isEmpty()) labelWrap(x, y + 4, t("ui.conq.room_none"), W - 24);
        else {
            int hx = x + Math.max(90, W - 24 - 6 * 30 - 300);
            colHeads(y, x, "ui.conq.col_variant", hx, "ui.conq.col_weight1", hx + 70, "ui.conq.col_rot", hx + 124, "ui.conq.col_base",
                    hx + 190, "ui.conq.col_versions");
            y += 11;
        }
        int rows = Math.max(3, (top + H - 44 - y) / 20), pages = Math.max(1, (mine.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        int nameW = Math.max(90, W - 24 - 6 * 30 - 300);
        for (int k = 0; k < rows; k++) {
            int i = conqPage * rows + k;
            if (i >= mine.size()) break;
            String[] r = mine.get(i);
            String name = r[1];
            JsonObject vo = HordeJson.obj(vs, name);
            java.util.Set<String> has = versions.getOrDefault(name, java.util.Set.of());
            int ry = y + k * 20;
            label(x, ry + 4, "§f" + fitText(name, nameW - 40) + " §8" + r[2] + "×" + r[3]);
            int cx = x + nameW;
            int w = HordeJson.num(vo, "weight", 100);
            intBox(cx, ry, 30, w, v -> { vo.addProperty("weight", Math.max(0, Math.min(1000, v))); changed(); });
            label(cx + 34, ry + 4, "§7" + (total > 0 ? Math.round(Math.max(0, w) * 100.0 / total) : 0) + " %");
            cx += 70;
            boolean rot = HordeJson.bool(vo, "rotate", true);
            button(cx, ry, 50, (rot ? "§a" : "§8") + t("ui.conq.room_rotate"), () -> { vo.addProperty("rotate", !rot); changed(); init(); });
            cx += 54;
            boolean everywhere = HordeJson.bool(vo, "baseEverywhere", true);
            button(cx, ry, 62, (everywhere ? "§a" : "§8") + fitText(t("ui.conq.room_base_" + (everywhere ? "on" : "off")), 56), () -> {
                vo.addProperty("baseEverywhere", !everywhere);
                vo.remove("themes");   // ancien réglage par thèmes : remplacé par les versions
                changed();
                init();
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.room_base_tip"))));
            cx += 66;
            for (int j = 0; j < themes.length; j++) {
                String tid = themes[j];
                boolean own = has.contains(tid);
                button(cx + j * 30, ry, 28, (own ? "§6§l" : "§8") + fitText(t("ui.conq.theme_short." + tid), 24),
                        () -> roomPlace("theme " + kid + " " + name + " " + tid))
                        .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(com.wavesurvivor.i18n.WSLang.t(
                                own ? "ui.conq.room_ver_edit" : "ui.conq.room_ver_new", t("conquest.theme." + tid), name + "." + tid))));
            }
            cx += themes.length * 30 + 4;
            button(cx, ry, 60, "§b" + t("ui.conq.room_edit"), () -> roomPlace("load " + kid + " " + name))
                    .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.room_edit_tip"))));
            button(cx + 64, ry, 16, "§c✖", () -> {
                roomCommand("delete " + kid + " " + name);
                for (String tv : has) roomCommand("delete " + kid + " " + name + "." + tv);
                vs.remove(name);
                changed();
                askRooms();
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.room_del_tip"))));
        }
        int by = y + rows * 20 + 2;
        pager(x, by, pages);
        hint(x + 70, by + 4, t("ui.conq.hint_rooms"));
    }

    // ─── Butin : sous-onglets (coffres par palier, tonneaux, chances des coffres, boutiques) ───

    private static int conqLootSub = 0, conqShop = 0;

    private void conqLoot(JsonObject c, int x, int y) {
        String[] subs = {"ui.conq.loot_sub_chests", "ui.conq.loot_sub_barrels", "ui.conq.loot_sub_chances", "ui.conq.loot_sub_shops"};
        for (int i = 0; i < subs.length; i++) {
            final int k = i;
            button(x + i * 104, y - 2, 100, (conqLootSub == i ? "§e§l" : "§7") + fitText(t(subs[i]), 94), () -> { conqLootSub = k; conqPage = 0; conqTier = 0; init(); });
        }
        y += 20;
        switch (conqLootSub) {
            case 1 -> conqBarrels(c, x, y);
            case 2 -> conqChances(c, x, y);
            case 3 -> conqShops(c, x, y);
            default -> conqLootTiers(c, x, y);
        }
    }

    /** Bandeau « réglages d'origine → Personnaliser » ; renvoie vrai si la section n'est pas encore personnalisée. */
    private boolean conqCustomize(JsonObject c, String key, int x, int y, java.util.function.Supplier<JsonObject> defaults) {
        if (c.has(key) && c.get(key).isJsonObject()) return false;
        labelWrap(x, y, t("ui.conq.loot_builtin_" + key), W - 24);
        button(x, y + 34, 220, "§a" + t("ui.conq.loot_custom"), () -> {
            c.add(key, defaults.get());
            conqPage = 0;
            conqTier = 0;
            changed();
            init();
        });
        return true;
    }

    private void conqBarrels(JsonObject c, int x, int y) {
        if (conqCustomize(c, "barrels", x, y, com.wavesurvivor.horde.conquest.ConquestLoot::barrelDefaults)) return;
        JsonObject b = c.getAsJsonObject("barrels");
        flow(x, y);
        cInt(b, "ui.conq.barrel_second", "secondChance", 50, 0, 100, 26);
        cInt(b, "ui.conq.barrel_food", "foodChance", 70, 0, 100, 26);
        cInt(b, "ui.conq.barrel_shard", "shardChance", 8, 0, 100, 26);
        cInt(b, "ui.conq.barrel_breach", "breachChance", 5, 0, 100, 26);
        cInt(b, "ui.conq.barrel_writing", "writingChance", 25, 0, 100, 26);
        cInt(b, "ui.conq.barrel_gear", "gearChance", 8, 0, 100, 26);
        y = next();
        com.google.gson.JsonArray tiers = HordeJson.arr(b, "tiers");
        if (tiers.isEmpty()) tiers.add(new JsonObject());
        conqTier = Math.max(0, Math.min(conqTier, tiers.size() - 1));
        for (int i = 0; i < tiers.size(); i++) {
            final int k = i;
            button(x + i * 86, y - 2, 82, (conqTier == i ? "§e§l" : "§7") + com.wavesurvivor.i18n.WSLang.t("ui.conq.barrel_tier", i + 1), () -> { conqTier = k; conqPage = 0; init(); });
        }
        y += 20;
        com.google.gson.JsonArray items = HordeJson.arr(tiers.get(conqTier).getAsJsonObject(), "items");
        int nameW = W - 24 - 140, cx0 = x + nameW + 4;
        colHeads(y, x + 19, "ui.conq.col_item", cx0, "ui.conq.col_qty_s", cx0 + 52, "ui.conq.col_weight_s", cx0 + 82, "ui.conq.col_pct");
        y += 11;
        int rows = Math.max(3, (top + H - 46 - y) / 20), pages = Math.max(1, (items.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        for (int k = 0; k < rows; k++) {
            int i = conqPage * rows + k;
            if (i >= items.size()) break;
            JsonObject o = items.get(i).getAsJsonObject();
            int ry = y + k * 20;
            lootItemBtn(o, x, ry, nameW);
            int cx = cx0;
            tip(intBox(cx, ry + 1, 20, HordeJson.num(o, "min", 1), v -> { o.addProperty("min", Math.max(1, Math.min(64, v))); changed(); }), "ui.conq.tip_min");
            label(cx + 22, ry + 4, "§8–");
            tip(intBox(cx + 28, ry + 1, 20, HordeJson.num(o, "max", 1), v -> { o.addProperty("max", Math.max(1, Math.min(64, v))); changed(); }), "ui.conq.tip_max");
            tip(intBox(cx + 52, ry + 1, 26, HordeJson.num(o, "weight", 1), v -> { o.addProperty("weight", Math.max(0, Math.min(999, v))); changed(); }), "ui.conq.tip_weight");
            label(cx + 81, ry + 5, "§7" + pct(items, o) + "%");
            final int del = i;
            button(cx + 110, ry + 1, 16, "§c✖", () -> { items.remove(del); changed(); init(); });
        }
        int by = y + rows * 20 + 2;
        button(x, by, 90, "§a+ " + t("ui.rift.m_add"), () -> openPicker(t("ui.rift.m_pick"), pick -> {
            JsonObject o = new JsonObject();
            o.addProperty("item", pick);
            o.addProperty("min", 1);
            o.addProperty("max", 2);
            o.addProperty("weight", 4);
            items.add(o);
            conqPage = (items.size() - 1) / rows;
            changed();
            init();
        }));
        button(x + 94, by, 70, "§b+ " + t("ui.conq.ink_add"), () -> {
            JsonObject o = new JsonObject();
            o.addProperty("item", com.wavesurvivor.horde.conquest.ConquestLoot.INK_BY_TIER);
            o.addProperty("min", 1);
            o.addProperty("max", 1);
            o.addProperty("weight", 3);
            items.add(o);
            conqPage = (items.size() - 1) / rows;
            changed();
            init();
        }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.ink_add_tip"))));
        button(x + 168, by, 150, "§e↺ " + t("ui.conq.loot_reset"), () -> { c.remove("barrels"); changed(); init(); });
        pager(x + 322, by, pages);
    }

    private void conqChances(JsonObject c, int x, int y) {
        JsonObject all = HordeJson.obj(c, "chestChances");
        String[] kinds = com.wavesurvivor.horde.conquest.ConquestLoot.CHEST_KINDS, keys = com.wavesurvivor.horde.conquest.ConquestLoot.CHANCE_KEYS;
        int lw = 90, cw = Math.max(44, (W - 24 - lw) / keys.length);
        for (int j = 0; j < keys.length; j++) label(x + lw + j * cw, y, "§7" + fitText(t("ui.conq.chance." + keys[j]), cw - 4));
        y += 14;
        for (int i = 0; i < kinds.length; i++) {
            String kd = kinds[i];
            int ry = y + i * 20;
            label(x, ry + 4, "§f" + t("ui.conq.chest." + kd));
            for (int j = 0; j < keys.length; j++) {
                String k = keys[j];
                int def = com.wavesurvivor.horde.conquest.ConquestLoot.chanceDefault(kd, k);
                JsonObject o = all.has(kd) && all.get(kd).isJsonObject() ? all.getAsJsonObject(kd) : null;
                int val = o != null && o.has(k) ? o.get(k).getAsInt() : def;
                intBox(x + lw + j * cw, ry, 28, val, v -> {
                    JsonObject oo = HordeJson.obj(all, kd);
                    oo.addProperty(k, Math.max(0, Math.min(k.equals("shardsMax") ? 64 : 100, v)));
                    changed();
                });
            }
        }
        int by = y + kinds.length * 20 + 6;
        button(x, by, 150, "§e↺ " + t("ui.conq.loot_reset"), () -> { c.remove("chestChances"); changed(); init(); });
        hint(x, by + 24, t("ui.conq.hint_chances"));
    }

    private void conqShops(JsonObject c, int x, int y) {
        String[] roles = com.wavesurvivor.horde.conquest.ConquestLoot.SHOP_ROLES;
        conqShop = Math.max(0, Math.min(conqShop, roles.length - 1));
        for (int i = 0; i < roles.length; i++) {
            final int k = i;
            button(x + i * 104, y - 2, 100, (conqShop == i ? "§e§l" : "§7") + net.minecraft.ChatFormatting.stripFormatting(t("conquest.merchant." + roles[i])),
                    () -> { conqShop = k; conqPage = 0; init(); });
        }
        y += 20;
        String role = roles[conqShop];
        JsonObject shops = HordeJson.obj(c, "shops");
        if (!shops.has(role) || !shops.get(role).isJsonObject()) {
            labelWrap(x, y, t("ui.conq.shop_builtin"), W - 24);
            button(x, y + 34, 220, "§a" + t("ui.conq.loot_custom"), () -> {
                shops.add(role, com.wavesurvivor.horde.conquest.ConquestLoot.shopDefaults(role));
                conqPage = 0;
                changed();
                init();
            });
            return;
        }
        JsonObject s = shops.getAsJsonObject(role);
        if (role.equals("armorer")) {
            boolean auto = HordeJson.bool(s, "autoGear", true);
            button(x, y - 2, 220, t("ui.conq.shop_autogear") + (auto ? t("ui.oui_f7a6") : t("ui.non_0835")), () -> { s.addProperty("autoGear", !auto); changed(); init(); });
            flow(x + 226, y - 2);
            cDbl(s, "ui.conq.shop_gear_price", "gearPrice", 2.5, 0.1, 50, 34);
            y += 20;
        } else if (role.equals("mystic")) {
            flow(x, y - 2);
            cInt(s, "ui.conq.shop_scrolls", "scrolls", 3, 0, 12, 22);
            y += 20;
        }
        com.google.gson.JsonArray items = HordeJson.arr(s, "items");
        int nameW = W - 24 - 170, cx0 = x + nameW + 4;
        colHeads(y, x + 19, "ui.conq.col_item", cx0, "ui.conq.col_qty_s", cx0 + 28, "ui.conq.col_price", cx0 + 76, "ui.conq.col_tiers_s");
        y += 11;
        int rows = Math.max(3, (top + H - 46 - y) / 20), pages = Math.max(1, (items.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        for (int k = 0; k < rows; k++) {
            int i = conqPage * rows + k;
            if (i >= items.size()) break;
            JsonObject o = items.get(i).getAsJsonObject();
            int ry = y + k * 20;
            lootItemBtn(o, x, ry, nameW);
            int cx = cx0;
            tip(intBox(cx, ry + 1, 22, HordeJson.num(o, "count", 1), v -> { o.addProperty("count", Math.max(1, Math.min(64, v))); changed(); }), "ui.conq.tip_count");
            tip(intBox(cx + 28, ry + 1, 24, HordeJson.num(o, "price", 1), v -> { o.addProperty("price", Math.max(1, Math.min(64, v))); changed(); }), "ui.conq.tip_price");
            itemIcon(cx + 54, ry + 1, "wavesurvivor:conquest_seal");
            tip(intBox(cx + 76, ry + 1, 20, HordeJson.num(o, "minTier", 1), v -> { o.addProperty("minTier", Math.max(1, Math.min(9, v))); changed(); }), "ui.conq.tip_from_tier");
            label(cx + 98, ry + 4, "§8→");
            tip(intBox(cx + 106, ry + 1, 20, HordeJson.num(o, "maxTier", 0), v -> { o.addProperty("maxTier", Math.max(0, Math.min(9, v))); changed(); }), "ui.conq.tip_to_tier");
            final int del = i;
            button(cx + 132, ry + 1, 16, "§c✖", () -> { items.remove(del); changed(); init(); });
        }
        int by = y + rows * 20 + 2;
        button(x, by, 90, "§a+ " + t("ui.rift.m_add"), () -> openPicker(t("ui.rift.m_pick"), pick -> {
            JsonObject o = new JsonObject();
            o.addProperty("item", pick);
            o.addProperty("count", 1);
            o.addProperty("price", 5);
            o.addProperty("minTier", 1);
            o.addProperty("maxTier", 0);
            items.add(o);
            conqPage = (items.size() - 1) / rows;
            changed();
            init();
        }));
        button(x + 94, by, 150, "§e↺ " + t("ui.conq.loot_reset"), () -> { shops.remove(role); if (shops.size() == 0) c.remove("shops"); changed(); init(); });
        pager(x + 248, by, pages);
        hint(x + 320, by + 4, t("ui.conq.hint_shops"));
    }

    /** Bouton d'objet d'une ligne de butin (clic : choisir dans l'inventaire). */
    private void lootItemBtn(JsonObject o, int x, int y, int w) {
        String id = HordeJson.str(o, "item", "minecraft:stone");
        if (com.wavesurvivor.horde.conquest.ConquestLoot.INK_BY_TIER.equals(id)) {
            ItemStack ink = LootItems.resolve("irons_spellbooks:rare_ink", 1);
            stackIcon(x, y + 1, ink.isEmpty() ? new ItemStack(Items.INK_SAC) : ink);
            StringBuilder odds = new StringBuilder(t("ui.conq.ink_odds"));
            String[] names = {"ui.conq.ink_c", "ui.conq.ink_u", "ui.conq.ink_r", "ui.conq.ink_e", "ui.conq.ink_l"};
            for (int k = 0; k < com.wavesurvivor.horde.conquest.ConquestLoot.INK_ODDS.length; k++) {
                odds.append("\n§7").append(com.wavesurvivor.i18n.WSLang.t("ui.conq.ink_tier", k + 1)).append(" §f");
                int[] row = com.wavesurvivor.horde.conquest.ConquestLoot.INK_ODDS[k];
                for (int j = 0; j < row.length; j++) odds.append(j > 0 ? " · " : "").append(row[j]).append("% ").append(t(names[j]));
            }
            button(x + 19, y, w - 19, "§b" + fitText(t("ui.conq.ink_by_tier"), w - 27), () -> {})
                    .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(odds.toString())));
            return;
        }
        itemIcon(x, y + 1, id);
        ItemStack st = LootItems.resolve(id, 1);
        String name = st.isEmpty() ? pretty(id) : st.getHoverName().getString();
        boolean extra = id.contains("{") || id.contains("#");
        button(x + 19, y, w - 19, "§f" + fitText(name + (extra ? " §8✦" : ""), w - 27),
                () -> openPicker(t("ui.rift.m_pick"), pick -> { o.addProperty("item", pick); changed(); init(); }))
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.conq.tip_item") + "\n§8" + id)));
    }

    /** Part (%) d'une ligne dans le tirage pondéré de sa table. */
    private static int pct(com.google.gson.JsonArray rows, JsonObject o) {
        double tot = 0;
        for (var el : rows) if (el.isJsonObject()) tot += Math.max(0, HordeJson.num(el.getAsJsonObject(), "weight", 1));
        return tot <= 0 ? 0 : (int) Math.round(Math.max(0, HordeJson.num(o, "weight", 1)) * 100 / tot);
    }

    /** Pages ◀ n/N ▶ (si plusieurs). */
    private void pager(int x, int y, int pages) {
        if (pages <= 1) return;
        button(x, y, 18, "◀", () -> { conqPage--; init(); }).active = conqPage > 0;
        label(x + 22, y + 4, "§7" + (conqPage + 1) + "/" + pages);
        button(x + 44, y, 18, "▶", () -> { conqPage++; init(); }).active = conqPage < pages - 1;
    }

    private void conqLootTiers(JsonObject c, int x, int y) {
        if (!c.has("loot") || !c.get("loot").isJsonObject() || !c.getAsJsonObject("loot").has("tiers")) {
            labelWrap(x, y, t("ui.conq.loot_file"), W - 24);
            button(x, y + 34, 220, "§a" + t("ui.conq.loot_custom"), () -> {
                c.add("loot", com.wavesurvivor.horde.conquest.ConquestLoot.defaultsJson());
                conqTier = 0;
                conqPage = 0;
                changed();
                init();
            });
            return;
        }
        JsonObject loot = c.getAsJsonObject("loot");
        com.google.gson.JsonArray tiers = HordeJson.arr(loot, "tiers");
        if (tiers.isEmpty()) return;
        conqTier = Math.max(0, Math.min(conqTier, tiers.size() - 1));
        for (int i = 0; i < tiers.size(); i++) {
            final int k = i;
            int from = HordeJson.num(tiers.get(i).getAsJsonObject(), "from", 1);
            button(x + i * 86, y - 2, 82, (conqTier == i ? "§e§l" : "§7") + com.wavesurvivor.i18n.WSLang.t("ui.conq.loot_tier", i + 1, from), () -> { conqTier = k; conqPage = 0; init(); });
        }
        JsonObject tier = tiers.get(conqTier).getAsJsonObject();
        int fx0 = x + tiers.size() * 86 + 4;
        label(fx0, y + 2, "§7" + t("ui.conq.loot_from"));
        intBox(fx0 + font.width(t("ui.conq.loot_from")) + 4, y - 2, 26, HordeJson.num(tier, "from", 1), v -> { tier.addProperty("from", Math.max(1, Math.min(999, v))); changed(); });
        y += 20;
        com.google.gson.JsonArray items = HordeJson.arr(tier, "items");
        int nameW = W - 24 - 222, cx0 = x + nameW + 4;
        colHeads(y, x + 19, "ui.conq.col_item", cx0, "ui.conq.col_qty_s", cx0 + 52, "ui.conq.col_weight_s", cx0 + 82, "ui.conq.col_pct", cx0 + 108, "ui.conq.col_pr", cx0 + 146, "ui.conq.col_ench");
        y += 11;
        int rows = Math.max(3, (top + H - 46 - y) / 20), pages = Math.max(1, (items.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        for (int k = 0; k < rows; k++) {
            int i = conqPage * rows + k;
            if (i >= items.size()) break;
            JsonObject o = items.get(i).getAsJsonObject();
            int ry = y + k * 20;
            lootItemBtn(o, x, ry, nameW);
            int cx = cx0;
            tip(intBox(cx, ry + 1, 20, HordeJson.num(o, "min", 1), v -> { o.addProperty("min", Math.max(1, Math.min(64, v))); changed(); }), "ui.conq.tip_min");
            label(cx + 22, ry + 4, "§8–");
            tip(intBox(cx + 28, ry + 1, 20, HordeJson.num(o, "max", 1), v -> { o.addProperty("max", Math.max(1, Math.min(64, v))); changed(); }), "ui.conq.tip_max");
            tip(intBox(cx + 52, ry + 1, 26, HordeJson.num(o, "weight", 1), v -> { o.addProperty("weight", Math.max(0, Math.min(999, v))); changed(); }), "ui.conq.tip_weight");
            label(cx + 81, ry + 5, "§7" + pct(items, o) + "%");
            tip(dblBox(cx + 108, ry + 1, 32, HordeJson.dbl(o, "value", 0), v -> { o.addProperty("value", Math.max(0, Math.min(9999, v))); changed(); }), "ui.conq.tip_pr");
            tip(intBox(cx + 146, ry + 1, 24, HordeJson.num(o, "enchant", 0), v -> { if (v <= 0) o.remove("enchant"); else o.addProperty("enchant", Math.min(50, v)); changed(); }), "ui.conq.tip_ench");
            final int del = i;
            button(cx + 176, ry + 1, 16, "§c✖", () -> { items.remove(del); changed(); init(); });
        }
        int by = y + rows * 20 + 2;
        button(x, by, 90, "§a+ " + t("ui.rift.m_add"), () -> openPicker(t("ui.rift.m_pick"), pick -> {
            JsonObject o = new JsonObject();
            o.addProperty("item", pick);
            o.addProperty("weight", 5);
            o.addProperty("value", 1);
            items.add(o);
            conqPage = (items.size() - 1) / rows;
            changed();
            init();
        }));
        button(x + 94, by, 150, "§e↺ " + t("ui.conq.loot_reset"), () -> { c.remove("loot"); changed(); init(); });
        if (pages > 1) {
            button(x + 248, by, 18, "◀", () -> { conqPage--; init(); }).active = conqPage > 0;
            label(x + 270, by + 4, "§7" + (conqPage + 1) + "/" + pages);
            button(x + 292, by, 18, "▶", () -> { conqPage++; init(); }).active = conqPage < pages - 1;
        }
    }

    private static int riftSub = 0;

    /** Coupe un texte trop long pour un bouton (« … » à la fin). */
    private String fitText(String s, int w) {
        if (font.width(s) <= w) return s;
        while (s.length() > 1 && font.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s.trim() + "…";
    }

    /** Titre de section ; renvoie la hauteur où commence son contenu. */
    private int sec(int x, int y, String key) {
        label(x, y, "§6§l" + t(key));
        return y + 13;
    }

    /** Ligne suivante après un flux (tient compte des retours à la ligne). */
    private int next() { return fy + 22; }

    /** Bouton oui / non dans le flux. */
    private void fToggle(int w, String lbl, JsonObject o, String key, boolean def) {
        wrap(w);
        toggle(fx, fy - 1, w, lbl, o, key, def);
        fx += w + 4;
    }

    /** Aide en bas de page : seulement si elle tient dans le panneau. */
    private void hint(int x, int y, String text) {
        int w = Math.max(80, left + W - 10 - x);   // jusqu'au bord droit du panneau, pas au-delà
        int lines = Math.max(1, (font.width(text) + w - 1) / w + 1);
        if (y + lines * 10 <= top + H - 4) labelWrap(x, y, text, w);
    }

    // ─── Aides de mise en page (2.2) : icônes d'objet / de monstre, en-têtes de colonnes, info-bulles ───

    /** Icônes 16 × 16 en lecture seule {x, y, objet}. */
    private final List<Object[]> staticIcons = new ArrayList<>();

    private void stackIcon(int x, int y, ItemStack st) { if (st != null && !st.isEmpty()) staticIcons.add(new Object[]{x, y, st}); }

    private void itemIcon(int x, int y, String id) {
        if (id == null || id.isBlank()) return;
        ItemStack st = LootItems.resolve(id, 1);
        stackIcon(x, y, st.isEmpty() ? new ItemStack(Items.BARRIER) : st);
    }

    /** Œuf d'apparition du monstre (ou rien). */
    private void entityIcon(int x, int y, String entityId) {
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(entityId == null ? "" : entityId);
        var type = rl == null ? null : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(rl);
        var egg = type == null ? null : net.minecraftforge.common.ForgeSpawnEggItem.fromEntityType(type);
        stackIcon(x, y, egg != null ? new ItemStack(egg) : new ItemStack(Items.SPAWNER));
    }

    /** Nom lisible d'un monstre (nom personnalisé, sinon nom du jeu). */
    private String entityName(String entityId, String custom) {
        if (custom != null && !custom.isBlank()) return t(custom);
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(entityId == null ? "" : entityId);
        var type = rl == null ? null : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(rl);
        return type != null && net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(rl) ? type.getDescription().getString()
                : pretty(entityId == null ? "?" : entityId);
    }

    /** En-têtes de colonnes alignés sur les champs : {x, clé}. */
    private void colHeads(int y, Object... xKey) {
        for (int i = 0; i + 1 < xKey.length; i += 2) label((int) xKey[i], y, "§8" + t((String) xKey[i + 1]));
    }

    private <T extends net.minecraft.client.gui.components.AbstractWidget> T tip(T w, String key) {
        w.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t(key))));
        return w;
    }

    /** Faille — page « Départ et Horde ». */
    private void buildRiftStart(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_opening");
        flow(x, y);
        fl(t("ui.rift.speed"));
        fDbl(40, HordeJson.dbl(r, "openingSpeed", 1.0), v -> r.addProperty("openingSpeed", Math.max(0.2, Math.min(3.0, v))));
        fl(t("ui.rift.shake"));
        fDbl(40, HordeJson.dbl(r, "shakeIntensity", 1.0), v -> r.addProperty("shakeIntensity", Math.max(0.0, Math.min(3.0, v))));
        fToggle(120, t("ui.rift.title"), r, "showTitle", true);
        y = sec(x, next() + 2, "ui.rift.sec_island");
        flow(x, y);
        fl(t("ui.rift.radius"));
        fInt(36, HordeJson.num(r, "islandRadius", 16), v -> r.addProperty("islandRadius", Math.max(8, Math.min(48, v))));
        fl(t("ui.rift.waves"));
        JsonObject cdo = cd();
        fInt(36, HordeJson.num(cdo, "totalWaves", 5), v -> cdo.addProperty("totalWaves", Math.max(1, Math.min(60, v))));
        y = sec(x, next() + 2, "ui.rift.sec_flow");
        flow(x, y);
        fl(t("ui.rift.start_delay"));
        fInt(36, HordeJson.num(r, "startDelaySeconds", 20), v -> r.addProperty("startDelaySeconds", Math.max(0, Math.min(300, v))));
        fl(t("ui.rift.revive"));
        fInt(36, HordeJson.num(r, "reviveSeconds", 15), v -> r.addProperty("reviveSeconds", Math.max(3, Math.min(300, v))));
        fl(t("ui.rift.end_pause"));
        fInt(40, HordeJson.num(r, "endPauseSeconds", 240), v -> r.addProperty("endPauseSeconds", Math.max(10, Math.min(1800, v))));
        y = sec(x, next() + 2, "ui.rift.sec_rewards");
        flow(x, y);
        fl(t("ui.rift.titan_pr"));
        fInt(30, HordeJson.num(r, "titanPrBonus", 30), v -> r.addProperty("titanPrBonus", Math.max(0, Math.min(1000, v))));
        fl(t("ui.rift.reliquaries"));
        fInt(24, HordeJson.num(r, "rewardReliquaries", 1), v -> r.addProperty("rewardReliquaries", Math.max(0, Math.min(16, v))));
        fl(t("ui.rift.shards"));
        fInt(24, HordeJson.num(r, "shardsPerPlayer", 2), v -> r.addProperty("shardsPerPlayer", Math.max(0, Math.min(16, v))));
        flow(x, next());
        fl(t("ui.rift.top_pr"));
        fInt(26, HordeJson.num(r, "topPr1", 30), v -> r.addProperty("topPr1", Math.max(0, Math.min(1000, v))));
        fInt(26, HordeJson.num(r, "topPr2", 20), v -> r.addProperty("topPr2", Math.max(0, Math.min(1000, v))));
        fInt(26, HordeJson.num(r, "topPr3", 10), v -> r.addProperty("topPr3", Math.max(0, Math.min(1000, v))));
        fl(t("ui.rift.top_reliq"));
        fInt(20, HordeJson.num(r, "topReliq1", 2), v -> r.addProperty("topReliq1", Math.max(0, Math.min(16, v))));
        fInt(20, HordeJson.num(r, "topReliq2", 1), v -> r.addProperty("topReliq2", Math.max(0, Math.min(16, v))));
        fInt(20, HordeJson.num(r, "topReliq3", 1), v -> r.addProperty("topReliq3", Math.max(0, Math.min(16, v))));
        fl(t("ui.rift.top_shards"));
        fInt(20, HordeJson.num(r, "topShards1", 2), v -> r.addProperty("topShards1", Math.max(0, Math.min(16, v))));
        fInt(20, HordeJson.num(r, "topShards2", 1), v -> r.addProperty("topShards2", Math.max(0, Math.min(16, v))));
        fInt(20, HordeJson.num(r, "topShards3", 1), v -> r.addProperty("topShards3", Math.max(0, Math.min(16, v))));
        flow(x, next());
        fl(t("ui.rift.access"));
        fToggle(104, t("ui.rift.req_horde"), r, "requireHordeWin", true);
        fToggle(110, t("ui.rift.req_kingdom"), r, "requireKingdomWin", true);
        fToggle(110, t("ui.rift.req_invasion"), r, "requireInvasionWin", false);
        hint(x, next() + 2, t("ui.rift.hint_phases"));
    }

    /** Faille — page « Siège et Contre-offensive ». */
    private void buildRiftSiege(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_siege");
        flow(x, y);
        fToggle(120, t("ui.rift.siege_on"), r, "siegeEnabled", true);
        fl(t("ui.rift.assaults"));
        fInt(30, HordeJson.num(r, "siegeAssaults", 4), v -> r.addProperty("siegeAssaults", Math.max(1, Math.min(30, v))));
        fl(t("ui.rift.final_radius"));
        fInt(30, HordeJson.num(r, "siegeRadius", 32), v -> r.addProperty("siegeRadius", Math.max(16, Math.min(48, v))));
        flow(x, next());
        fl(t("ui.rift.interlude"));
        fInt(30, HordeJson.num(r, "interludeSeconds", 10), v -> r.addProperty("interludeSeconds", Math.max(3, Math.min(120, v))));
        fl(t("ui.rift.siege_budget"));
        fInt(30, HordeJson.num(r, "siegeBudget", 40), v -> r.addProperty("siegeBudget", Math.max(5, Math.min(500, v))));
        fl(t("ui.rift.siege_growth"));
        fInt(26, HordeJson.num(r, "siegeGrowthPercent", 25), v -> r.addProperty("siegeGrowthPercent", Math.max(0, Math.min(200, v))));
        fl(t("ui.rift.siege_calm"));
        fInt(30, HordeJson.num(r, "siegeCalmSeconds", 180), v -> r.addProperty("siegeCalmSeconds", Math.max(15, Math.min(900, v))));
        fl(t("ui.rift.chests"));
        fInt(22, HordeJson.num(r, "riftChests", 6), v -> r.addProperty("riftChests", Math.max(0, Math.min(12, v))));
        y = sec(x, next() + 2, "ui.rift.sec_counter");
        flow(x, y);
        fl(t("ui.rift.catalysts"));
        fInt(26, HordeJson.num(r, "catalysts", 3), v -> r.addProperty("catalysts", Math.max(1, Math.min(8, v))));
        fl(t("ui.rift.catalyst_hp"));
        fInt(36, HordeJson.num(r, "catalystHp", 150), v -> r.addProperty("catalystHp", Math.max(10, Math.min(5000, v))));
        fl(t("ui.rift.core_hp"));
        fInt(40, HordeJson.num(r, "coreHp", 500), v -> r.addProperty("coreHp", Math.max(10, Math.min(20000, v))));
        fl(t("ui.rift.reinforce"));
        fInt(30, HordeJson.num(r, "reinforceSeconds", 20), v -> r.addProperty("reinforceSeconds", Math.max(5, Math.min(300, v))));
        flow(x, next());
        fl(t("ui.rift.regen"));
        fDbl(30, HordeJson.dbl(r, "catalystRegenPercent", 2.0), v -> r.addProperty("catalystRegenPercent", Math.max(0.0, Math.min(50.0, v))));
        fl(t("ui.rift.regen_radius"));
        fInt(26, HordeJson.num(r, "catalystRegenRadius", 8), v -> r.addProperty("catalystRegenRadius", Math.max(1, Math.min(60, v))));
        fl(t("ui.rift.guard_min"));
        fInt(26, HordeJson.num(r, "catalystGuardMin", 3), v -> r.addProperty("catalystGuardMin", Math.max(1, Math.min(20, v))));
        fl(t("ui.rift.guard_max"));
        fInt(26, HordeJson.num(r, "catalystGuardMax", 5), v -> r.addProperty("catalystGuardMax", Math.max(1, Math.min(30, v))));
        fl(t("ui.rift.guard_boost"));
        fInt(30, HordeJson.num(r, "catalystGuardBoostPercent", 35), v -> r.addProperty("catalystGuardBoostPercent", Math.max(0, Math.min(300, v))));
        y = next() + 2;
        String fcur = HordeJson.str(r, "fortress", "citadelle");
        boolean fBuilt = java.util.List.of("citadelle", "ruche", "bastion", "ziggurat").contains(fcur.toLowerCase(java.util.Locale.ROOT));
        button(x, y - 2, 260, t("ui.rift.fortress") + ("random".equalsIgnoreCase(fcur) ? t("ui.rift.fortress_random") : fBuilt ? t("rift.fortress." + fcur) : "§b" + fcur), () -> {
            String[] forms = {"citadelle", "ruche", "bastion", "ziggurat", "random"};
            int i = 0;
            for (int k = 0; k < forms.length; k++) if (forms[k].equalsIgnoreCase(fcur)) i = k;
            r.addProperty("fortress", forms[(i + 1) % forms.length]);
            changed();
            init();
        });
        y += 22;
        y += hintH(x, y, t("ui.rift.hint_resources"));
        hint(x, y + 4, t("ui.rift.hint_siege"));
    }

    // ─── 2.2 — Faille › Champion : l'avatar invoqué par le Titan, réglé comme un monstre (œuf, équipement, butin) ───

    private void buildRiftChampion(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_champion");
        flow(x, y);
        fl(t("ui.rift.champion_entity"));
        fText(150, HordeJson.str(r, "titanAvatarEntity", "titan_champion"), v -> r.addProperty("titanAvatarEntity", v.trim()));
        fBtn(16, "§e▼", () -> openEntityPicker(HordeJson.str(r, "titanAvatarEntity", ""), id -> r.addProperty("titanAvatarEntity", id)));
        fBtn(28, t("ui.egg.btn"), () -> openEggPicker(id -> r.addProperty("titanAvatarEntity", id), false));
        flow(x, next());
        fl(t("ui.rift.avatar_hp"));
        fInt(40, HordeJson.num(r, "titanAvatarHp", 250), v -> r.addProperty("titanAvatarHp", Math.max(0, Math.min(20000, v))));
        fl(t("ui.rift.avatar_pct"));
        fInt(26, HordeJson.num(r, "titanAvatarPercent", 8), v -> r.addProperty("titanAvatarPercent", Math.max(0, Math.min(100, v))));
        fl(t("ui.rift.champion_max"));
        fInt(22, HordeJson.num(r, "titanAvatarMax", 4), v -> r.addProperty("titanAvatarMax", Math.max(0, Math.min(20, v))));
        String who = HordeJson.str(r, "titanAvatarEntity", "titan_champion");
        int hy = next() + 4;
        hy += hintH(x, hy, t(who.contains(":") ? "ui.rift.champion_hint_mob" : "ui.rift.champion_hint_catalog"));
        setForm(r, "titanAvatarEquipment", "titanAvatarLoot", x, hy + 16, false);   // même formulaire que les monstres : inventaire pour choisir
    }

    // ─── 2.2 — Faille › Animations : compétence du Titan → animation propre de l'entité (Titan d'un autre mod) ───

    private static final String[] TITAN_SKILL_TYPES = {"titan_meteors", "titan_tracking", "titan_lava", "titan_giant", "titan_stomp", "titan_rock",
            "titan_beam", "titan_roar", "titan_charge", "titan_fist", "titan_building", "titan_avatars"};
    private static final String[][] IGNIS_ANIMS = {{"titan_meteors", "MAGIC_ATTACK"}, {"titan_tracking", "MAGIC_ATTACK"}, {"titan_lava", "MAGIC_ATTACK"},
            {"titan_giant", "ULTIMATE_ATTACK"}, {"titan_stomp", "EARTH_SHUDDERS_ATTACK"}, {"titan_rock", "SMASH_IN_AIR"}, {"titan_beam", "POKE_ATTACK"},
            {"titan_roar", "PHASE_2"}, {"titan_charge", "BODY_CHECK_ATTACK1"}, {"titan_fist", "SMASH"}, {"titan_building", "HORIZONTAL_SWING_ATTACK"},
            {"titan_avatars", "PHASE_3"}};

    private void buildRiftAnims(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_anim");
        JsonObject an = r.has("titanAnimations") && r.get("titanAnimations").isJsonObject() ? r.getAsJsonObject("titanAnimations") : new JsonObject();
        y += hintH(x, y, t("ui.rift.anim_help")) + 4;
        int colW = (W - 30) / 2;
        for (int i = 0; i < TITAN_SKILL_TYPES.length; i++) {
            String ty = TITAN_SKILL_TYPES[i];
            int cx = x + (i % 2) * (colW + 10), cy = y + (i / 2) * 18;
            label(cx, cy + 4, "§7" + fitText(com.wavesurvivor.i18n.WSLang.t("skilltype." + ty), colW - 130));
            text(cx + colW - 124, cy, 120, HordeJson.str(an, ty, ""), s -> {
                JsonObject m = r.has("titanAnimations") && r.get("titanAnimations").isJsonObject() ? r.getAsJsonObject("titanAnimations") : new JsonObject();
                if (s.isBlank()) m.remove(ty); else m.addProperty(ty, s.trim());
                if (m.size() == 0) r.remove("titanAnimations"); else r.add("titanAnimations", m);
            });
        }
        int by = y + ((TITAN_SKILL_TYPES.length + 1) / 2) * 18 + 6;
        button(x, by, 150, "§6" + t("ui.rift.anim_ignis"), () -> {
            JsonObject m = new JsonObject();
            for (String[] p : IGNIS_ANIMS) m.addProperty(p[0], p[1]);
            r.add("titanAnimations", m);
            changed();
            init();
        });
        button(x + 154, by, 90, "§7" + t("ui.rift.anim_clear"), () -> { r.remove("titanAnimations"); changed(); init(); });
        hint(x, by + 24, t("ui.rift.anim_hint"));
    }

    // ─── 2.2 — Faille › Thème : remplacements de blocs, plans de la config ───

    private static String swapFrom = "", swapTo = "";

    private void buildRiftTheme(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_theme_plans");
        label(x, y + 4, "§7" + t("ui.rift.theme_fortress"));
        int tx = x + font.width(t("ui.rift.theme_fortress")) + 6;
        text(tx, y, 140, HordeJson.str(r, "fortress", "citadelle"), s -> r.addProperty("fortress", s.trim().isEmpty() ? "citadelle" : s.trim()));
        label(tx + 150, y + 4, "§7" + t("ui.rift.theme_island"));
        int ix = tx + 156 + font.width(t("ui.rift.theme_island"));
        text(ix, y, 120, HordeJson.str(r, "islandPlan", ""), s -> { if (s.isBlank()) r.remove("islandPlan"); else r.addProperty("islandPlan", s.trim()); });
        y += 20;
        y += hintH(x, y, t("ui.rift.theme_plans_hint")) + 6;
        y = sec(x, y, "ui.rift.sec_theme_swaps");
        JsonObject sw = r.has("blockSwaps") && r.get("blockSwaps").isJsonObject() ? r.getAsJsonObject("blockSwaps") : new JsonObject();
        java.util.List<String> keys = new java.util.ArrayList<>(sw.keySet());
        int rows = Math.max(3, (top + H - 70 - y) / 18), pages = Math.max(1, (keys.size() + rows - 1) / rows);
        conqPage = Math.max(0, Math.min(conqPage, pages - 1));
        if (keys.isEmpty()) label(x, y + 4, "§8" + t("ui.rift.theme_swaps_none"));
        for (int k = 0; k < rows; k++) {
            int i = conqPage * rows + k;
            if (i >= keys.size()) break;
            String from = keys.get(i);
            int ry = y + k * 18;
            label(x, ry + 4, "§f" + fitText(from, 220) + " §7→ §a" + fitText(HordeJson.str(sw, from, ""), 220));
            button(x + 470, ry, 18, "§c✖", () -> {
                sw.remove(from);
                if (sw.size() == 0) r.remove("blockSwaps"); else r.add("blockSwaps", sw);
                changed();
                init();
            });
        }
        if (pages > 1) {
            int py = y + rows * 18 + 2;
            button(x, py, 18, "◀", () -> { conqPage--; init(); });
            label(x + 24, py + 5, "§7" + (conqPage + 1) + " / " + pages);
            button(x + 60, py, 18, "▶", () -> { conqPage++; init(); });
        }
        int ay = top + H - 44;
        text(x, ay, 200, swapFrom, s -> swapFrom = s).setHint(Component.literal("§8minecraft:deepslate_tiles"));
        label(x + 204, ay + 4, "§7→");
        text(x + 216, ay, 200, swapTo, s -> swapTo = s).setHint(Component.literal("§8minecraft:nether_bricks"));
        button(x + 420, ay - 1, 70, "§a+ " + t("ui.rift.theme_add"), () -> {
            String a = swapFrom.trim(), b = swapTo.trim();
            if (a.isEmpty() || b.isEmpty() || !a.contains(":") || !b.contains(":")) return;
            sw.addProperty(a, b);
            r.add("blockSwaps", sw);
            swapFrom = "";
            swapTo = "";
            changed();
            init();
        });
        hint(x, ay + 18, t("ui.rift.theme_swaps_hint"));
    }

    /** Faille — page « Îlots » (2.1) : îlots du Siège, pont, île minière. */
    private static int isletSub = 0;

    /** Faille — page « Îlots » : 5 sous-pages (général / pont / Brise-pont, île minière, île-autel, Marchand, île au coffre). */
    private void buildRiftIslets(JsonObject r, int x, int y) {
        String[] subs = {"ui.rift.isub_general", "ui.rift.isub_mine", "ui.rift.isub_altar", "ui.rift.isub_merchant", "ui.rift.isub_chest"};
        int bw = (W - 20 - 4 * (subs.length - 1)) / subs.length;
        for (int i = 0; i < subs.length; i++) {
            final int k = i;
            button(x + i * (bw + 4), y - 2, bw, (isletSub == i ? "§d§l" : "§8") + fitText(t(subs[i]), bw - 8), () -> { isletSub = k; init(); });
        }
        y += 20;
        switch (isletSub) {
            case 1 -> buildIsletMine(r, x, y);
            case 2 -> buildIsletAltar(r, x, y);
            case 3 -> buildIsletMerchant(r, x, y);
            case 4 -> buildIsletChest(r, x, y);
            default -> buildIsletGeneral(r, x, y);
        }
    }

    /** Bouton « Côté : … » (fait défiler les côtés autorisés : jamais l'est ni le sud). */
    private void sideButton(JsonObject r, String key, String def) {
        String side = HordeJson.str(r, key, def);
        button(fx, fy - 2, 110, t("ui.rift.islet_side") + t("ui.rift.side." + side), () -> {
            String[] sides = {"north", "west", "northwest", "southwest", "northeast"};
            int k = 0;
            for (int j = 0; j < sides.length; j++) if (sides[j].equalsIgnoreCase(side)) k = j;
            r.addProperty(key, sides[(k + 1) % sides.length]);
            changed();
            init();
        });
    }

    private void buildIsletGeneral(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_islets");
        flow(x, y);
        fToggle(120, t("ui.rift.islets_on"), r, "isletsEnabled", true);
        fl(t("ui.rift.islet_gap"));
        fInt(26, HordeJson.num(r, "isletGap", 27), v -> r.addProperty("isletGap", Math.max(8, Math.min(60, v))));
        fl(t("ui.rift.calm_solo"));
        fInt(26, HordeJson.num(r, "calmBonusSolo", 60), v -> r.addProperty("calmBonusSolo", Math.max(0, Math.min(600, v))));
        fl(t("ui.rift.calm_duo"));
        fInt(26, HordeJson.num(r, "calmBonusDuo", 30), v -> r.addProperty("calmBonusDuo", Math.max(0, Math.min(600, v))));
        y = sec(x, next() + 2, "ui.rift.sec_bridge");
        flow(x, y);
        fl(t("ui.rift.bridge_wood"));
        fInt(26, HordeJson.num(r, "bridgeWood", 20), v -> r.addProperty("bridgeWood", Math.max(0, Math.min(999, v))));
        fl(t("ui.rift.bridge_stone"));
        fInt(26, HordeJson.num(r, "bridgeStone", 20), v -> r.addProperty("bridgeStone", Math.max(0, Math.min(999, v))));
        fl(t("ui.rift.bridge_hp"));
        fInt(36, HordeJson.num(r, "bridgeSegmentHp", 300), v -> r.addProperty("bridgeSegmentHp", Math.max(20, Math.min(20000, v))));
        fl(t("ui.rift.bridge_repair"));
        fInt(26, HordeJson.num(r, "bridgeRepairStone", 16), v -> r.addProperty("bridgeRepairStone", Math.max(1, Math.min(64, v))));
        y = sec(x, next() + 2, "ui.rift.sec_breaker");
        flow(x, y);
        fToggle(120, t("ui.rift.breaker_on"), r, "breakerEnabled", true);
        fl(t("ui.rift.breaker_per"));
        fInt(22, HordeJson.num(r, "breakerMin", 1), v -> r.addProperty("breakerMin", Math.max(0, Math.min(6, v))));
        fl("–");
        fInt(22, HordeJson.num(r, "breakerPer", 2), v -> r.addProperty("breakerPer", Math.max(0, Math.min(6, v))));
        fl(t("ui.rift.breaker_max"));
        fInt(22, HordeJson.num(r, "breakerMax", 3), v -> r.addProperty("breakerMax", Math.max(0, Math.min(12, v))));
        flow(x, next());
        fl(t("ui.rift.breaker_gnaw"));
        fInt(26, HordeJson.num(r, "breakerGnawSeconds", 15), v -> r.addProperty("breakerGnawSeconds", Math.max(3, Math.min(120, v))));
        fl(t("ui.rift.breaker_hp"));
        fInt(30, HordeJson.num(r, "breakerHp", 40), v -> r.addProperty("breakerHp", Math.max(4, Math.min(2000, v))));
        hint(x, next() + 4, t("ui.rift.hint_islets"));
    }

    private void buildIsletMine(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_mine");
        flow(x, y);
        fToggle(120, t("ui.rift.mine_on"), r, "isletMine", true);
        sideButton(r, "isletMineSide", "north");
        flow(x, next());
        fl(t("ui.rift.mine_regrow"));
        fInt(26, HordeJson.num(r, "mineRegrow", 50), v -> r.addProperty("mineRegrow", Math.max(0, Math.min(100, v))));
        fl(t("ui.rift.mine_regrow_miner"));
        fInt(26, HordeJson.num(r, "mineRegrowMiner", 75), v -> r.addProperty("mineRegrowMiner", Math.max(0, Math.min(100, v))));
        fl(t("ui.rift.main_share"));
        fInt(26, HordeJson.num(r, "mainDepositShare", 40), v -> r.addProperty("mainDepositShare", Math.max(0, Math.min(100, v))));
        flow(x, next());
        fToggle(110, t("ui.rift.mine_guards"), r, "mineGuards", true);
        fl(t("ui.rift.mine_guards_n"));
        fInt(22, HordeJson.num(r, "mineGuardsPerPoint", 2), v -> r.addProperty("mineGuardsPerPoint", Math.max(0, Math.min(6, v))));
        fl(t("ui.rift.amethyst_chance"));
        fInt(26, HordeJson.num(r, "amethystDropChance", 12), v -> r.addProperty("amethystDropChance", Math.max(0, Math.min(100, v))));
        fl(t("ui.rift.amethyst_max"));
        fInt(22, HordeJson.num(r, "amethystDropMax", 1), v -> r.addProperty("amethystDropMax", Math.max(1, Math.min(16, v))));
        hint(x, next() + 4, t("ui.rift.hint_mine"));
    }

    private void buildIsletAltar(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_altar");
        flow(x, y);
        fToggle(120, t("ui.rift.altar_on"), r, "isletAltar", true);
        sideButton(r, "isletAltarSide", "west");
        flow(x, next());
        fl(t("ui.rift.altar_capture"));
        fInt(26, HordeJson.num(r, "altarCaptureSeconds", 30), v -> r.addProperty("altarCaptureSeconds", Math.max(5, Math.min(600, v))));
        fl(t("ui.rift.altar_retake"));
        fInt(26, HordeJson.num(r, "altarRetakeSeconds", 20), v -> r.addProperty("altarRetakeSeconds", Math.max(5, Math.min(600, v))));
        fl(t("ui.rift.altar_raid"));
        fInt(22, HordeJson.num(r, "altarRaidSize", 6), v -> r.addProperty("altarRaidSize", Math.max(0, Math.min(24, v))));
        flow(x, next());
        fl(t("ui.rift.altar_rampart"));
        fInt(22, HordeJson.num(r, "altarRampartPct", 1), v -> r.addProperty("altarRampartPct", Math.max(0, Math.min(20, v))));
        fl(t("ui.rift.altar_arsenal"));
        fInt(26, HordeJson.num(r, "altarArsenalPct", 20), v -> r.addProperty("altarArsenalPct", Math.max(0, Math.min(200, v))));
        fl(t("ui.rift.altar_prosperity"));
        fInt(26, HordeJson.num(r, "altarProsperityPct", 25), v -> r.addProperty("altarProsperityPct", Math.max(0, Math.min(200, v))));
        hint(x, next() + 4, t("ui.rift.hint_altar"));
    }

    /** Page de la liste des articles du Marchand (sous-page Îlots › Marchand). */
    private int merchantPage = 0;

    /** Articles du Marchand : ceux de la horde, sinon une copie des articles de base (anciens prix / stocks repris). */
    private static com.google.gson.JsonArray merchantItems(JsonObject r) {
        if (r.has("merchantItems") && r.get("merchantItems").isJsonArray()) return r.getAsJsonArray("merchantItems");
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (int i = 0; i < com.wavesurvivor.horde.rift.VoidMerchant.BASE_ITEM.length; i++) {
            JsonObject o = new JsonObject();
            o.addProperty("item", com.wavesurvivor.horde.rift.VoidMerchant.BASE_ITEM[i]);
            o.addProperty("count", com.wavesurvivor.horde.rift.VoidMerchant.BASE_COUNT[i]);
            o.addProperty("price", legacyInt(r, "merchantPrices", i, com.wavesurvivor.horde.rift.VoidMerchant.BASE_PRICE[i]));
            o.addProperty("stock", legacyInt(r, "merchantStock", i, com.wavesurvivor.horde.rift.VoidMerchant.BASE_STOCK[i]));
            a.add(o);
        }
        return a;
    }

    /** Valeur n° i d'un ancien tableau d'entiers de la config (défaut si absent). */
    private static int legacyInt(JsonObject r, String key, int i, int def) {
        if (r.has(key) && r.get(key).isJsonArray()) {
            com.google.gson.JsonArray a = r.getAsJsonArray(key);
            if (i < a.size() && a.get(i).isJsonPrimitive()) return a.get(i).getAsInt();
        }
        return def;
    }

    /** Nom affiché d'un article (articles de base : leur libellé ; sinon le nom de l'objet). */
    private String merchantName(String id) {
        String[] base = com.wavesurvivor.horde.rift.VoidMerchant.BASE_ITEM;
        for (int k = 0; k < base.length; k++) if (base[k].equals(id)) return t("ui.rift.mitem." + k);
        ItemStack st = LootItems.resolve(id, 1);
        return st.isEmpty() ? "§c" + id : st.getHoverName().getString();
    }

    private void buildIsletMerchant(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_merchant");
        flow(x, y);
        fToggle(120, t("ui.rift.merchant_on"), r, "isletMerchant", true);
        sideButton(r, "isletMerchantSide", "northwest");
        flow(x, next());
        fl(t("ui.rift.merchant_calm"));
        fInt(22, HordeJson.num(r, "merchantCalm", 2), v -> r.addProperty("merchantCalm", Math.max(1, Math.min(20, v))));
        fl(t("ui.rift.merchant_limit"));
        fInt(22, HordeJson.num(r, "merchantLimit", 4), v -> r.addProperty("merchantLimit", Math.max(0, Math.min(64, v))));
        y = sec(x, next() + 2, "ui.rift.sec_merchant_items");
        // Liste libre : nom (clic = changer d'objet), quantité, prix (améthyste), stock, retirer. Toute modification écrit la liste
        // dans la horde ; sans liste, le Marchand vend les articles de base.
        com.google.gson.JsonArray items = merchantItems(r);
        final int ROWH = 18, colW = (W - 24) / 2, nameW = colW - 156;
        int rowsFit = Math.max(2, (top + H - 46 - y) / ROWH);
        int perPage = rowsFit * 2, pages = Math.max(1, (items.size() + perPage - 1) / perPage);
        merchantPage = Math.max(0, Math.min(merchantPage, pages - 1));
        Runnable save = () -> { r.add("merchantItems", items); changed(); };
        for (int k = 0; k < perPage; k++) {
            int i = merchantPage * perPage + k;
            if (i >= items.size()) break;
            JsonObject o = items.get(i).getAsJsonObject();
            int cx = x + (k / rowsFit) * (colW + 8), ry = y + (k % rowsFit) * ROWH;
            String nm = merchantName(HordeJson.str(o, "item", ""));
            button(cx, ry, nameW, fitText(nm, nameW - 6), () -> openPicker(t("ui.rift.m_pick"), id -> {
                o.addProperty("item", id);
                save.run();
                init();
            }));
            int fx0 = cx + nameW + 4;
            label(fx0, ry + 4, "§7×");
            intBox(fx0 + 8, ry, 20, HordeJson.num(o, "count", 1), v -> { o.addProperty("count", Math.max(1, Math.min(64, v))); save.run(); });
            label(fx0 + 32, ry + 4, "§d✦");
            intBox(fx0 + 42, ry, 26, HordeJson.num(o, "price", 5), v -> { o.addProperty("price", Math.max(0, Math.min(999, v))); save.run(); });
            label(fx0 + 72, ry + 4, "§7" + t("ui.rift.mstock"));
            int sw = font.width(t("ui.rift.mstock")) + 4;
            intBox(fx0 + 72 + sw, ry, 24, HordeJson.num(o, "stock", 0), v -> { o.addProperty("stock", Math.max(-99, Math.min(99, v))); save.run(); });
            final int del = i;
            button(cx + colW - 16, ry, 16, "§c✖", () -> { items.remove(del); save.run(); init(); });
        }
        int by = y + rowsFit * ROWH + 2;
        if (items.size() < com.wavesurvivor.horde.rift.VoidMerchant.MAX) {
            button(x, by, 90, "§a+ " + t("ui.rift.m_add"), () -> openPicker(t("ui.rift.m_pick"), id -> {
                JsonObject o = new JsonObject();
                o.addProperty("item", id);
                o.addProperty("count", 1);
                o.addProperty("price", 5);
                o.addProperty("stock", 0);
                items.add(o);
                save.run();
                merchantPage = (items.size() - 1) / perPage;
                init();
            }));
        }
        button(x + 94, by, 120, "§e↺ " + t("ui.rift.m_reset"), () -> {
            r.remove("merchantItems");
            r.remove("merchantPrices");
            r.remove("merchantStock");
            merchantPage = 0;
            changed();
            init();
        });
        if (pages > 1) {
            button(x + 218, by, 18, "◀", () -> { merchantPage--; init(); }).active = merchantPage > 0;
            label(x + 240, by + 4, "§7" + (merchantPage + 1) + "/" + pages);
            button(x + 262, by, 18, "▶", () -> { merchantPage++; init(); }).active = merchantPage < pages - 1;
        }
        hintH(x, by + 22, t("ui.rift.hint_merchant"));
    }

    /** Fiche allégée (gardiens de l'île au coffre) : sans nombre, Portes ni options de bâtiments. */
    private boolean entityLite = false;
    /** Île au coffre : fiche affichée (−1 = Gardien du trésor, n = gardien d'élite n). */
    private static int chestSel = -1;

    /** Fiche du Gardien du trésor (créée depuis le défaut si la horde n'en a pas encore). */
    private static JsonObject chestGuardian(JsonObject r) {
        if (!r.has("chestGuardian") || !r.get("chestGuardian").isJsonObject())
            r.add("chestGuardian", com.google.gson.JsonParser.parseString(com.wavesurvivor.horde.rift.ChestIsletDefaults.GUARDIAN).getAsJsonObject());
        return r.getAsJsonObject("chestGuardian");
    }

    /** Fiches des gardiens d'élite (créées depuis les défauts si la horde n'en a pas encore). */
    private static JsonArray chestElites(JsonObject r) {
        if (!r.has("chestElites") || !r.get("chestElites").isJsonArray())
            r.add("chestElites", com.google.gson.JsonParser.parseString(com.wavesurvivor.horde.rift.ChestIsletDefaults.ELITES).getAsJsonArray());
        return r.getAsJsonArray("chestElites");
    }

    private void buildIsletChest(JsonObject r, int x, int y) {
        flow(x, y);
        fToggle(100, t("ui.rift.chest_on"), r, "isletChest", true);
        fl(t("ui.rift.chest_calm"));
        fInt(20, HordeJson.num(r, "chestCalmMin", 2), v -> r.addProperty("chestCalmMin", Math.max(1, Math.min(20, v))));
        fl("–");
        fInt(20, HordeJson.num(r, "chestCalmMax", 4), v -> r.addProperty("chestCalmMax", Math.max(1, Math.min(20, v))));
        fl(t("ui.rift.chest_gap"));
        fInt(24, HordeJson.num(r, "chestGap", 22), v -> r.addProperty("chestGap", Math.max(8, Math.min(60, v))));
        fl(t("ui.rift.chest_guards"));
        fInt(20, HordeJson.num(r, "chestGuardMin", 3), v -> r.addProperty("chestGuardMin", Math.max(0, Math.min(12, v))));
        fl("–");
        fInt(20, HordeJson.num(r, "chestGuardMax", 5), v -> r.addProperty("chestGuardMax", Math.max(0, Math.min(12, v))));
        y = next();
        // Choix de la fiche : Gardien du trésor, gardiens d'élite (un au hasard par place), ajouter / retirer / défauts
        JsonObject guardian = chestGuardian(r);
        JsonArray elites = chestElites(r);
        if (chestSel >= elites.size()) chestSel = -1;
        flow(x, y);
        fBtn(Math.min(118, font.width(HordeJson.displayName(guardian)) + 20), (chestSel < 0 ? "§6§l★ " : "§7★ ") + fitText(HordeJson.displayName(guardian), 96),
                () -> { chestSel = -1; init(); });
        for (int i = 0; i < elites.size(); i++) {
            final int k = i;
            String nm = HordeJson.displayName(elites.get(i).getAsJsonObject());
            fBtn(Math.min(96, font.width(nm) + 14), (chestSel == i ? "§e§l" : "§7") + fitText(nm, 82), () -> { chestSel = k; init(); });
        }
        if (elites.size() < 8) fBtn(22, "§a+", () -> {
            elites.add(HordeJson.newMob());
            chestSel = elites.size() - 1;
            changed();
            init();
        }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.rift.chest_add_elite"))));
        if (chestSel >= 0) fBtn(18, "§c✖", () -> {
            if (chestSel >= 0 && chestSel < elites.size()) elites.remove(chestSel);
            chestSel = -1;
            changed();
            init();
        }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.rift.chest_del_elite"))));
        fBtn(22, "§e↺", () -> {
            r.remove("chestGuardian");
            r.remove("chestElites");
            chestSel = -1;
            changed();
            init();
        }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.rift.chest_reset"))));
        y = next() - 2;
        JsonObject m = chestSel < 0 ? guardian : elites.get(chestSel).getAsJsonObject();
        entityLite = true;
        try {
            buildEntityForm(m, false, x, y);
        } finally {
            entityLite = false;
        }
    }

    /** Aide en bas de page ; renvoie la hauteur utilisée (0 si elle ne tient pas). */
    private int hintH(int x, int y, String text) {
        int lines = Math.max(1, (font.width(text) + W - 25) / (W - 24) + 1);
        if (y + lines * 10 > top + H - 4) return 0;
        return labelWrap(x, y, text, W - 24);
    }

    /** Faille — page « Titan et engins de siège ». */
    private void buildRiftTitan(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_titan");
        flow(x, y);
        fToggle(120, t("ui.rift.titan_on"), r, "titanEnabled", true);
        // Titan : n'importe quelle entité — identifiant tapé, liste déroulante (avec recherche) ou œuf d'apparition pris dans l'inventaire
        fl(t("ui.rift.titan_entity"));
        fText(140, HordeJson.str(r, "titanEntity", "wavesurvivor:devoreur"), v -> r.addProperty("titanEntity", v.trim()));
        fBtn(16, "§e▼", () -> openEntityPicker(HordeJson.str(r, "titanEntity", ""), id -> r.addProperty("titanEntity", id)));
        fBtn(28, t("ui.egg.btn"), () -> openEggPicker(id -> r.addProperty("titanEntity", id), false));
        flow(x, next());
        // Titans sur mesure : un clic règle l'entité et l'échelle (~50 blocs)
        fl(t("ui.rift.titan_quick"));
        fBtn(76, t("ui.rift.titan_devoreur"), () -> { r.addProperty("titanEntity", "wavesurvivor:devoreur"); r.addProperty("titanScale", 5.0); changed(); init(); });
        fBtn(76, t("ui.rift.titan_colosse"), () -> { r.addProperty("titanEntity", "wavesurvivor:colosse"); r.addProperty("titanScale", 5.0); changed(); init(); });
        fBtn(76, t("ui.rift.titan_archonte"), () -> { r.addProperty("titanEntity", "wavesurvivor:archonte"); r.addProperty("titanScale", 5.0); changed(); init(); });
        flow(x, next());
        fl(t("ui.rift.titan_scale"));
        fDbl(36, HordeJson.dbl(r, "titanScale", 5.0), v -> r.addProperty("titanScale", Math.max(2.0, Math.min(250.0, v))));
        fl(t("ui.rift.titan_hp"));
        fInt(44, HordeJson.num(r, "titanHp", 3000), v -> r.addProperty("titanHp", Math.max(100, Math.min(200000, v))));
        fl(t("ui.rift.titan_cap"));
        fInt(26, HordeJson.num(r, "titanDamageCapPercent", 6), v -> r.addProperty("titanDamageCapPercent", Math.max(1, Math.min(100, v))));
        fl(t("ui.rift.titan_gap"));
        fInt(26, HordeJson.num(r, "titanGap", 12), v -> r.addProperty("titanGap", Math.max(4, Math.min(120, v))));
        flow(x, next());
        fl(t("ui.rift.window_s"));
        fInt(26, HordeJson.num(r, "titanWindowSeconds", 8), v -> r.addProperty("titanWindowSeconds", Math.max(0, Math.min(60, v))));
        fl(t("ui.rift.window_cap"));
        fInt(26, HordeJson.num(r, "titanWindowCapPercent", 8), v -> r.addProperty("titanWindowCapPercent", Math.max(1, Math.min(50, v))));
        y = sec(x, next() + 2, "ui.rift.sec_engines");
        flow(x, y);
        fToggle(150, t("ui.rift.engines_on"), r, "engines", true);
        fToggle(200, t("ui.rift.tower_unlimited"), r, "catapultTowerUnlimited", false);
        flow(x, next());
        fl(t("ui.rift.cata_reload"));
        fInt(30, HordeJson.num(r, "catapultReload1", 600), v -> r.addProperty("catapultReload1", Math.max(20, Math.min(6000, v))));
        fInt(30, HordeJson.num(r, "catapultReload2", 480), v -> r.addProperty("catapultReload2", Math.max(20, Math.min(6000, v))));
        fl(t("ui.rift.bal_interval"));
        fInt(26, HordeJson.num(r, "ballistaInterval1", 10), v -> r.addProperty("ballistaInterval1", Math.max(1, Math.min(100, v))));
        fInt(26, HordeJson.num(r, "ballistaInterval2", 8), v -> r.addProperty("ballistaInterval2", Math.max(1, Math.min(100, v))));
        fl(t("ui.rift.bal_reload"));
        fInt(30, HordeJson.num(r, "ballistaReload1", 200), v -> r.addProperty("ballistaReload1", Math.max(20, Math.min(3000, v))));
        fInt(30, HordeJson.num(r, "ballistaReload2", 160), v -> r.addProperty("ballistaReload2", Math.max(20, Math.min(3000, v))));
        hint(x, next() + 2, t("ui.rift.hint_titan"));
    }

    /** Faille — compétences du Titan : défilement de la liste. */
    private static int riftSkillScroll = 0;

    /** Liste des compétences du Titan de cette horde (la liste par défaut si aucune n'est enregistrée). */
    private JsonArray titanSkillList(JsonObject r, boolean materialize) {
        if (r.has("titanSkills") && r.get("titanSkills").isJsonArray()) return r.getAsJsonArray("titanSkills");
        JsonArray def = new com.google.gson.Gson().toJsonTree(com.wavesurvivor.horde.rift.TitanSkills.defaults()).getAsJsonArray();
        if (materialize) r.add("titanSkills", def);
        return def;
    }

    /** Faille — page « Compétences du Titan » : liste pondérée (poids, phase de déblocage), réglages propres (✎), fiche du catalogue (📖). */
    private void buildRiftSkills(JsonObject r, int x, int y) {
        boolean byDefault = !(r.has("titanSkills") && r.get("titanSkills").isJsonArray());
        label(x, y, "§6§l" + t("ui.rift.sec_skills") + (byDefault ? "  §7" + t("ui.rift.skills_default") : ""));
        y += 14;
        int nameW = Math.min(200, W - 200);
        int cx = x + nameW + 4;
        label(cx + 26, y, "§7" + t("ui.rift.skills_weight"));
        label(cx + 66, y, "§7" + t("ui.rift.skills_phase"));
        y += 12;
        JsonArray list = titanSkillList(r, false);
        int rows = Math.max(3, (top + H - 46 - y) / 18);
        riftSkillScroll = Math.max(0, Math.min(riftSkillScroll, Math.max(0, list.size() - rows)));
        JsonObject ovAll = r.has("skillOverrides") && r.get("skillOverrides").isJsonObject() ? r.getAsJsonObject("skillOverrides") : new JsonObject();
        for (int i = riftSkillScroll; i < Math.min(list.size(), riftSkillScroll + rows); i++) {
            final int idx = i;
            JsonObject en = list.get(i).isJsonObject() ? list.get(i).getAsJsonObject() : new JsonObject();
            String name = HordeJson.str(en, "skill", "");
            JsonObject def = skillDef(name);
            String type = def == null ? "" : HordeJson.str(def, "skillType", "");
            String shown = (def == null ? "§c⚠ " : ovAll.has(name) ? "§e✎ " : type.startsWith("titan_") ? "§d✎ " : "§b✎ ") + t(name);
            if (font.width(shown) > nameW - 8) shown = font.plainSubstrByWidth(shown, nameW - 14) + "…";
            Button nb = button(x, y - 1, nameW, shown, () -> { if (def != null) openTitanSkillOverrides(r, name); });
            nb.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(def == null ? "§c" + com.wavesurvivor.i18n.WSLang.t("ui.rift.skills_missing", name)
                    : unitSkillTip(name) + "\n§8" + t("ui.rift.skills_edit_tip"))));
            button(cx, y - 1, 20, "📖", () -> {
                if (dirty) { status = t("ui.rift.skills_save_first"); return; }
                NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.EntityEditorPackets.Open("skill:" + name));
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.rift.skills_catalog_tip"))));
            intBox(cx + 26, y, 30, HordeJson.num(en, "weight", 1), v -> titanSkillList(r, true).get(idx).getAsJsonObject().addProperty("weight", Math.max(0, Math.min(100, v))));
            intBox(cx + 66, y, 22, HordeJson.num(en, "phase", 1), v -> titanSkillList(r, true).get(idx).getAsJsonObject().addProperty("phase", Math.max(1, Math.min(4, v))));
            button(cx + 94, y - 1, 16, "§c✖", () -> {
                titanSkillList(r, true).remove(idx);
                changed();
                init();
            });
            if (TITAN_CHARGE.equals(type)) label(cx + 116, y + 3, "§8" + t("ui.rift.skills_charge_note"));
            y += 18;
        }
        if (list.size() > rows) {
            button(x + W - 40, top + 106, 16, "▲", () -> { riftSkillScroll = Math.max(0, riftSkillScroll - rows); init(); }).active = riftSkillScroll > 0;
            button(x + W - 40, top + 106 + 18 * (rows - 1), 16, "▼", () -> { riftSkillScroll += rows; init(); }).active = riftSkillScroll + rows < list.size();
            label(x + W - 64, top + 106 + 9 * rows, "§7" + (riftSkillScroll / rows + 1) + "/" + ((list.size() + rows - 1) / rows));
        }
        int by = top + H - 40;
        button(x, by, 150, t("ui.rift.skills_add"), () -> openTitanSkillPicker(r));
        button(x + 156, by, 150, t("ui.rift.skills_reset"), () -> {
            r.remove("titanSkills");
            riftSkillScroll = 0;
            changed();
            init();
        }).active = !byDefault;
        labelWrap(x, by + 20, t("ui.rift.hint_skills"), W - 24);
    }

    private static final String TITAN_CHARGE = "titan_charge";

    /** Ajouter une compétence au Titan : celles du Titan d'abord, puis toutes les compétences ordinaires du catalogue. */
    private void openTitanSkillPicker(JsonObject r) {
        List<String[]> entries = new ArrayList<>();
        for (JsonElement el : skillDefs()) {
            if (!el.isJsonObject()) continue;
            String n = HordeJson.str(el.getAsJsonObject(), "skillName", "");
            if (n.isEmpty()) continue;
            String type = HordeJson.str(el.getAsJsonObject(), "skillType", "");
            boolean titan = type.startsWith("titan_");
            entries.add(new String[]{n, (titan ? "§5" : "§d") + t(n), (titan ? "0" : "1") + CustomEntityEditorScreen.typeLabel(type).replaceAll("§.", "")});
        }
        entries.sort((a, b) -> a[2].charAt(0) != b[2].charAt(0) ? Character.compare(a[2].charAt(0), b[2].charAt(0)) : a[1].compareToIgnoreCase(b[1]));
        for (String[] e : entries) e[2] = e[2].substring(1);
        minecraft.setScreen(new ListPickerScreen(this, t("ui.rift.skills_pick_title"), entries, "", n -> {
            JsonObject en = new JsonObject();
            en.addProperty("skill", n);
            en.addProperty("weight", 1);
            en.addProperty("phase", 1);
            titanSkillList(r, true).add(en);
            changed();
        }, true, this::unitSkillTip));
    }

    /** Réglages de la compétence POUR CE TITAN seulement (même fenêtre que pour les unités) : stockés dans « skillOverrides » de la Faille. */
    private void openTitanSkillOverrides(JsonObject r, String name) {
        JsonObject def = skillDef(name);
        if (def == null) return;
        JsonObject cat = parent != null ? parent.skillCatalog : null;
        JsonObject schema = cat != null && cat.has("schema") && cat.get("schema").isJsonObject() ? cat.getAsJsonObject("schema") : new JsonObject();
        String type = HordeJson.str(def, "skillType", "");
        JsonArray fields = schema.has(type) && schema.get(type).isJsonArray() ? schema.getAsJsonArray(type) : new JsonArray();
        minecraft.setScreen(new SkillOverrideScreen(this, r, name, def, fields, this::changed));
    }

    /** Faille — page « Combat du Titan » : points faibles, vagues, bâtiments, île, émeraudes. */
    private void buildRiftBattle(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_titan_more");
        flow(x, y);
        fl(t("ui.rift.crystals"));
        fInt(22, HordeJson.num(r, "titanCrystals", 4), v -> r.addProperty("titanCrystals", Math.max(0, Math.min(8, v))));
        fl(t("ui.rift.crystal_hp"));
        fInt(30, HordeJson.num(r, "titanCrystalHp", 120), v -> r.addProperty("titanCrystalHp", Math.max(10, Math.min(5000, v))));
        fl(t("ui.rift.crystal_pct"));
        fInt(22, HordeJson.num(r, "titanCrystalPercent", 5), v -> r.addProperty("titanCrystalPercent", Math.max(0, Math.min(50, v))));
        fl(t("ui.rift.crystal_stun"));
        fInt(22, HordeJson.num(r, "titanCrystalStunBonus", 2), v -> r.addProperty("titanCrystalStunBonus", Math.max(0, Math.min(30, v))));
        flow(x, next());
        fl(t("ui.rift.wave_base"));
        fInt(22, HordeJson.num(r, "titanWaveBase", 5), v -> r.addProperty("titanWaveBase", Math.max(1, Math.min(50, v))));
        fl(t("ui.rift.wave_interval"));
        fInt(22, HordeJson.num(r, "titanWaveInterval", 10), v -> r.addProperty("titanWaveInterval", Math.max(3, Math.min(120, v))));
        fl(t("ui.rift.wave_cap"));
        fInt(26, HordeJson.num(r, "titanWaveCap", 60), v -> r.addProperty("titanWaveCap", Math.max(5, Math.min(300, v))));
        y = sec(x, next() + 2, "ui.rift.sec_buildings");
        flow(x, y);
        fl(t("ui.rift.ruin_pct"));
        fInt(26, HordeJson.num(r, "ruinRepairPercent", 50), v -> r.addProperty("ruinRepairPercent", Math.max(0, Math.min(200, v))));
        flow(x, next());
        fToggle(260, t("ui.rift.mobs_hit_buildings"), r, "monstersAttackBuildings", true);
        y = sec(x, next() + 2, "ui.rift.sec_loot");
        flow(x, y);
        fl(t("ui.rift.emerald_min"));
        fInt(22, HordeJson.num(r, "emeraldMin", 1), v -> r.addProperty("emeraldMin", Math.max(0, Math.min(64, v))));
        fl(t("ui.rift.emerald_max"));
        fInt(22, HordeJson.num(r, "emeraldMax", 2), v -> r.addProperty("emeraldMax", Math.max(0, Math.min(64, v))));
    }

    /** Faille — page « Cinématiques » (les météores sont maintenant une compétence du Titan, dans le catalogue). */
    private void buildRiftMeteors(JsonObject r, int x, int y) {
        y = sec(x, y, "ui.rift.sec_fcine");
        flow(x, y);
        fToggle(150, t("ui.rift.fcine_on"), r, "fortressCine", true);
        fToggle(110, t("ui.rift.fcine_skip"), r, "fortressCineSkippable", true);
        flow(x, next());
        fl(t("ui.rift.fcine_seconds"));
        fInt(24, HordeJson.num(r, "fortressCineSeconds", 10), v -> r.addProperty("fortressCineSeconds", Math.max(8, Math.min(60, v))));
        fl(t("ui.rift.fcine_speed"));
        fInt(30, HordeJson.num(r, "fortressCineSpeed", 150), v -> r.addProperty("fortressCineSpeed", Math.max(20, Math.min(2000, v))));
        fl(t("ui.rift.fcine_title"));
        fText(Math.min(160, restW()), HordeJson.str(r, "fortressCineTitle", ""), v -> r.addProperty("fortressCineTitle", v));
        y = sec(x, next() + 2, "ui.rift.sec_cine");
        flow(x, y);
        fToggle(120, t("ui.rift.cine_on"), r, "titanCine", true);
        fToggle(120, t("ui.rift.cine_skip"), r, "titanCineSkippable", true);
        fToggle(120, t("ui.rift.cine_sounds"), r, "titanCineSounds", true);
        flow(x, next());
        fl(t("ui.rift.cine_seconds"));
        fInt(24, HordeJson.num(r, "titanCineSeconds", 12), v -> r.addProperty("titanCineSeconds", Math.max(4, Math.min(40, v))));
        fl(t("ui.rift.cine_name"));
        fText(110, HordeJson.str(r, "titanCineName", ""), v -> r.addProperty("titanCineName", v));
        fl(t("ui.rift.cine_sub"));
        fText(Math.min(130, restW()), HordeJson.str(r, "titanCineSub", ""), v -> r.addProperty("titanCineSub", v));
    }

    private void buildInvasionSettings() {
        JsonObject inv = HordeJson.obj(cd(), "invasion");
        int x = left + 10, y = top + 48, half = 150;
        button(x, y - 2, 130, (invSub == 0 ? "§e§l" : "§7") + t("ui.inv.sub_flow"), () -> { invSub = 0; init(); });
        button(x + 134, y - 2, 130, (invSub == 1 ? "§e§l" : "§7") + t("ui.inv.sub_rewards"), () -> { invSub = 1; init(); });
        y += 26;
        if (invSub == 1) {
            flow(x, y);
            fl(t("ui.inv.hero"));
            fInt(30, HordeJson.num(inv, "heroSeconds", 2400), v -> inv.addProperty("heroSeconds", Math.max(0, Math.min(86400, v))));
            fl(t("ui.inv.emeralds"));
            fInt(24, HordeJson.num(inv, "rewardEmeralds", 6), v -> inv.addProperty("rewardEmeralds", Math.max(0, Math.min(500, v))));
            fl(t("ui.inv.keys"));
            fInt(22, HordeJson.num(inv, "rewardKeys", 1), v -> inv.addProperty("rewardKeys", Math.max(0, Math.min(50, v))));
            fl(t("ui.inv.pr"));
            fInt(24, HordeJson.num(inv, "rewardPr", 3), v -> inv.addProperty("rewardPr", Math.max(0, Math.min(1000, v))));
            y += 24;
            label(x, y + 3, t("ui.inv.loot"));
            y += 16;
            text(x, y, 300, HordeJson.str(inv, "lootCsv", ""), v -> inv.addProperty("lootCsv", v.trim()));
            y += 28;
            labelWrap(x, y, t("ui.inv.hint_rewards"), W - 24);
            return;
        }
        toggle(x, y, half, t("ui.inv.enabled"), inv, "enabled", true);
        boolean vanilla = "vanilla".equalsIgnoreCase(HordeJson.str(inv, "composition", "horde"));
        button(x + half + 4, y - 1, 150, t(vanilla ? "ui.inv.comp_vanilla" : "ui.inv.comp_horde"), () -> {
            inv.addProperty("composition", "vanilla".equalsIgnoreCase(HordeJson.str(inv, "composition", "horde")) ? "horde" : "vanilla");
            changed();
            init();
        });
        y += 22;
        flow(x, y);
        fl(t("ui.inv.weight"));
        fInt(26, HordeJson.num(inv, "weight", 50), v -> inv.addProperty("weight", Math.max(0, Math.min(1000, v))));
        fl(t("ui.inv.prep"));
        fInt(26, HordeJson.num(inv, "prepSeconds", 30), v -> inv.addProperty("prepSeconds", Math.max(5, Math.min(600, v))));
        fl(t("ui.inv.delay"));
        fInt(26, HordeJson.num(inv, "waveDelaySeconds", 20), v -> inv.addProperty("waveDelaySeconds", Math.max(5, Math.min(600, v))));
        y += 22;
        flow(x, y);
        fl(t("ui.inv.bonus"));
        fInt(20, HordeJson.num(inv, "bonusWaveOmen", 2), v -> inv.addProperty("bonusWaveOmen", Math.max(0, Math.min(5, v))));
        fl(t("ui.inv.radius"));
        fInt(26, HordeJson.num(inv, "villagerRadius", 72), v -> inv.addProperty("villagerRadius", Math.max(20, Math.min(160, v))));
        fl(t("ui.inv.spawn"));
        fInt(26, HordeJson.num(inv, "spawnDistance", 56), v -> inv.addProperty("spawnDistance", Math.max(24, Math.min(120, v))));
        y += 22;
        flow(x, y);
        fl(t("ui.inv.loss"));
        fInt(26, HordeJson.num(inv, "lossPercent", 50), v -> inv.addProperty("lossPercent", Math.max(1, Math.min(100, v))));
        fl(t("ui.inv.timeout"));
        fInt(30, HordeJson.num(inv, "waveTimeoutSeconds", 360), v -> inv.addProperty("waveTimeoutSeconds", Math.max(0, Math.min(3600, v))));
        y += 22;
        toggle(x, y, half, t("ui.inv.doors_open"), inv, "openDoors", true);
        toggle(x + half + 4, y, half, t("ui.inv.doors_break"), inv, "breakDoors", true);
        y += 22;
        // 2.3 — Biomes : l'invasion n'est tirée que pour les villages de ces biomes (vide = partout)
        label(x, y + 3, t("ui.inv.biomes"));
        java.util.List<String> curB = new java.util.ArrayList<>();
        if (inv.has("biomes") && inv.get("biomes").isJsonArray()) for (var e : inv.getAsJsonArray("biomes")) curB.add(e.getAsString());
        else curB.addAll(com.wavesurvivor.horde.invasion.InvasionBiomes.defaults(HordeJson.str(horde, "hordeName", "")));
        tip(text(x + 60, y, Math.min(330, W - 90), String.join(", ", curB), v -> {
            com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
            for (String part : v.split(",")) if (!part.isBlank()) arr.add(part.trim());
            inv.add("biomes", arr);
            changed();
        }), "ui.inv.biomes_tip");
        y += 22;
        if (vanilla) {
            flow(x, y);
            fl(t("ui.inv.vhp"));
            fDbl(28, HordeJson.dbl(inv, "vanillaHealthMult", 1.0), v -> inv.addProperty("vanillaHealthMult", Math.max(0.1, Math.min(20, v))));
            fl(t("ui.inv.vdmg"));
            fDbl(28, HordeJson.dbl(inv, "vanillaDamageMult", 1.0), v -> inv.addProperty("vanillaDamageMult", Math.max(0.1, Math.min(20, v))));
            y += 20;
            y += labelWrap(x, y, t("ui.inv.hint_vanilla"), W - 24) + 4;
        }
        y += 6;
        labelWrap(x, y, t("ui.inv.hint_flow"), W - 24);
    }

    // ─── Onglet Boss › ♾ Sans fin (1.7 : vies, montée en puissance, retour des boss, déblocage, classement) ───

    private void buildEndlessSettings(int x, int y) {
        JsonObject en = HordeJson.obj(cd(), "endless");
        int half = 150;
        toggle(x, y, half, t("ui.en.enabled"), en, "enabled", true);
        toggle(x + half + 4, y, half, t("ui.en.unlock"), en, "requiresCompletion", true);
        y += 22;
        flow(x, y);
        fl(t("ui.en.lives"));
        fInt(26, HordeJson.num(en, "lives", 5), v -> en.addProperty("lives", Math.max(1, Math.min(50, v))));
        fl(t("ui.en.top"));
        fInt(26, HordeJson.num(en, "topSize", 10), v -> en.addProperty("topSize", Math.max(1, Math.min(50, v))));
        y += 22;
        flow(x, y);
        fl(t("ui.en.count"));
        fDbl(30, HordeJson.dbl(en, "countPercent", 8), v -> en.addProperty("countPercent", Math.max(0, Math.min(100, v))));
        fl("%");
        fl(t("ui.en.hp"));
        fDbl(30, HordeJson.dbl(en, "healthPercent", 6), v -> en.addProperty("healthPercent", Math.max(0, Math.min(100, v))));
        fl("%");
        y += 22;
        flow(x, y);
        fl(t("ui.en.dmg"));
        fDbl(30, HordeJson.dbl(en, "damagePercent", 4), v -> en.addProperty("damagePercent", Math.max(0, Math.min(100, v))));
        fl("%");
        fl(t("ui.en.cap"));
        fDbl(30, HordeJson.dbl(en, "maxCountMultiplier", 4.0), v -> en.addProperty("maxCountMultiplier", Math.max(1, Math.min(20, v))));
        y += 22;
        flow(x, y);
        fl(t("ui.en.boss_every"));
        fInt(26, HordeJson.num(en, "bossEvery", 5), v -> en.addProperty("bossEvery", Math.max(0, Math.min(100, v))));
        fl(t("ui.en.boss_power"));
        fDbl(30, HordeJson.dbl(en, "bossPowerPercent", 15), v -> en.addProperty("bossPowerPercent", Math.max(0, Math.min(200, v))));
        fl("%");
        y += 22;
        flow(x, y);
        fl(t("ui.en.tier_every"));
        fInt(26, HordeJson.num(en, "tierEvery", 10), v -> en.addProperty("tierEvery", Math.max(0, Math.min(1000, v))));
        fl(t("ui.en.cash"));
        fInt(26, HordeJson.num(en, "cashPercent", 90), v -> en.addProperty("cashPercent", Math.max(0, Math.min(100, v))));
        fl("%");
        fl(t("ui.en.vote_s"));
        fInt(26, HordeJson.num(en, "voteSeconds", 20), v -> en.addProperty("voteSeconds", Math.max(5, Math.min(120, v))));
        y += 22;
        toggle(x, y, 200, t("ui.en.host"), en, "hostDecides", false);
        y += 28;
        label(x, y, t("ui.en.hint"));
    }

    private void buildBosses() {
        JsonObject cd = cd();
        int y0 = top + 46;
        if (rift()) { riftPhaseRow(top + 44); y0 = top + 68; }
        boolean bPhased = rift() && riftPhase > 0;
        toggle(listX(), y0, 134, com.wavesurvivor.i18n.WSLang.t("ui.boss_d908"), bPhased ? HordeJson.obj(cd, "rift") : cd,
                bPhased ? RIFT_PH[riftPhase] + "BossOn" : "useBossWaves", false);
        if (rift()) label(detailX(), y0 + 4, t("ui.rift.boss_hint_" + riftPhase));
        if (!invasion() && !rift()) button(detailX(), y0, 150, bossRushView ? t("ui.br.back") : t("ui.br.btn"), () -> { bossRushView = !bossRushView; if (bossRushView) endlessView = false; init(); });
        if (!kingdom() && !invasion() && !rift()) button(detailX() + 154, y0, 130, endlessView ? t("ui.br.back") : t("ui.en.btn"), () -> { endlessView = !endlessView; if (endlessView) bossRushView = false; init(); });
        if (kingdom()) label(detailX() + 156, y0 + 4, com.wavesurvivor.i18n.WSLang.t("ui.kgd.boss_hint"));
        int ly = y0 + 22;
        bossList.place(listX(), ly, 134, rowsFrom(ly));
        int by = bossList.bottom() + 4, bx = listX();
        JsonObject b = at(bosses(), selBoss);
        button(bx, by, 22, "§a+", () -> {
            JsonObject nb = new JsonObject();
            nb.addProperty("waveNumber", Math.max(1, HordeJson.num(cd, "totalWaves", 5)));
            nb.addProperty("bossName", com.wavesurvivor.i18n.WSLang.t("ui.nouveau_boss"));
            nb.addProperty("entityType", "minecraft:zombie");
            nb.addProperty("useCustomEntity", false);
            nb.addProperty("customEntityName", "");
            nb.addProperty("maxHealth", 150);
            nb.addProperty("attackDamage", 8);
            nb.addProperty("movementSpeed", 0.25);
            nb.addProperty("knockbackResistance", 0.8);
            nb.add("equipment", new JsonObject());
            nb.addProperty("useMinionSummon", false);
            nb.add("minionConfig", new JsonObject());
            nb.add("lootTable", new JsonArray());
            nb.addProperty("spawnMessage", com.wavesurvivor.i18n.WSLang.t("ui.boss_name_apparait"));
            nb.addProperty("deathMessage", com.wavesurvivor.i18n.WSLang.t("ui.victoire_name_a_ete_vaincu"));
            bosses().add(nb);
            selBoss = bosses().size() - 1;
            changed();
            init();
        });
        button(bx + 24, by, 22, "📋", () -> { if (b != null) copyJson(b, com.wavesurvivor.i18n.WSLang.t("ui.boss_2a9b") + HordeJson.str(b, "bossName", "") + " »"); }).active = b != null;
        button(bx + 48, by, 22, "📥", () -> {
            JsonObject o = clipboard();
            if (o == null || !o.has("bossName")) { status = com.wavesurvivor.i18n.WSLang.t("ui.le_presse_papiers_ne_contient_pas_de_bos"); return; }
            bosses().add(o);
            selBoss = bosses().size() - 1;
            status = com.wavesurvivor.i18n.WSLang.t("ui.boss_e347") + HordeJson.str(o, "bossName", "") + com.wavesurvivor.i18n.WSLang.t("ui.colle");
            changed();
            init();
        });
        button(bx + 72, by, 22, "§c🗑", () -> {
            if (b == null) return;
            bosses().remove(selBoss);
            selBoss = Math.min(selBoss, bosses().size() - 1);
            changed();
            init();
        }).active = b != null;

        if (bossRushView && !invasion() && !rift()) {
            buildBossRushSettings(detailX(), ly);
            return;
        }
        if (endlessView && !kingdom() && !invasion() && !rift()) {
            buildEndlessSettings(detailX(), ly);
            return;
        }
        if (b == null) {
            label(detailX(), ly + 20, com.wavesurvivor.i18n.WSLang.t("ui.selectionne_un_boss_ou_crees_en_un"));
            return;
        }
        int x = detailX(), y = ly;
        flow(x, y);
        fl(kt("ui.vague_9a6d", "ui.kgd.boss_assault"));
        fInt(26, HordeJson.num(b, "waveNumber", 1), v -> b.addProperty("waveNumber", Math.max(1, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.nom"));
        fText(Math.min(kingdom() ? 120 : 150, restW()), HordeJson.str(b, "bossName", ""), v -> b.addProperty("bossName", v));
        nameStyle(b, "bossName");
        // Mode Kingdom : Porte d'où sort ce boss d'Assaut (Hasard, 1, 2, 3…)
        if (kingdom()) {
            int bg = HordeJson.num(b, "gate", 0);
            fl(t("ui.kgd.boss_gate"));
            fBtn(58, bg <= 0 ? "§7" + t("ui.kgd.gate_random") : "§e" + t("ui.gates.portal_n_short") + bg, () -> {
                int nb = HordeJson.num(b, "gate", 0) + 1;
                b.addProperty("gate", nb > editorGateCount() ? 0 : nb);
                changed();
                init();
            });
        }
        y += 18;
        boolean custom = HordeJson.bool(b, "useCustomEntity", false);
        button(x, y - 1, 64, custom ? com.wavesurvivor.i18n.WSLang.t("ui.custom_0434") : com.wavesurvivor.i18n.WSLang.t("ui.vanilla_58cf"), () -> {
            b.addProperty("useCustomEntity", !HordeJson.bool(b, "useCustomEntity", false));
            if (HordeJson.bool(b, "useCustomEntity", false) && HordeJson.str(b, "customEntityName", "").isBlank() && !customEntities.isEmpty()) {
                b.addProperty("customEntityName", customEntities.get(0));
            }
            changed();
            init();
        });
        String typeKey = custom ? "customEntityName" : "entityType";
        List<String> pool = custom ? customEntities : vanillaTypes;
        text(x + 68, y, 92, HordeJson.str(b, typeKey, ""), v -> b.addProperty(typeKey, v.trim()));
        listBtn(x + 163, y - 1, HordeJson.str(b, typeKey, ""), id -> {
            boolean isCustom = customEntities.contains(id);
            b.addProperty("useCustomEntity", isCustom);
            b.addProperty(isCustom ? "customEntityName" : "entityType", id);
        });
        eggBtn(x + 181, y - 1, id -> { b.addProperty("entityType", id); b.addProperty("useCustomEntity", false); });
        button(x + 208, y - 1, 16, "◀", () -> { b.addProperty(typeKey, cycle(pool, HordeJson.str(b, typeKey, ""), -1)); changed(); init(); });
        button(x + 226, y - 1, 16, "▶", () -> { b.addProperty(typeKey, cycle(pool, HordeJson.str(b, typeKey, ""), 1)); changed(); init(); });
        if (custom && customEntities.contains(HordeJson.str(b, "customEntityName", ""))) forkButtons(b, "customEntityName", x + 244, y - 1);
        y += 18;
        // 2.2 — Boss d'un autre mod en Kingdom / Siège : son IA peut ignorer le chemin (il sera guidé, puis téléporté s'il n'avance pas)
        String bt = HordeJson.str(b, "entityType", "");
        if (!custom && (kingdom() || (rift() && riftPhase == 1)) && bt.contains(":") && !bt.startsWith("minecraft:") && !bt.startsWith("wavesurvivor:")) {
            label(x, y + 1, "§6⚠ §7" + fitText(t("ui.boss_modded_path"), restW() + 200));
            y += 12;
        }
        flow(x, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.pv"));
        fDbl(36, HordeJson.dbl(b, "maxHealth", 150), v -> b.addProperty("maxHealth", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.degats_3efd"));
        fDbl(30, HordeJson.dbl(b, "attackDamage", 8), v -> b.addProperty("attackDamage", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.vitesse"));
        fDbl(34, HordeJson.dbl(b, "movementSpeed", 0.25), v -> b.addProperty("movementSpeed", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.recul"));
        fDbl(28, HordeJson.dbl(b, "knockbackResistance", 0.8), v -> b.addProperty("knockbackResistance", v));
        // Taille du boss (mod Pehkui, optionnel) : 1 = normale, 3 = géant
        fl(t("ui.scale"));
        fDbl(28, HordeJson.dbl(b, "scale", 1.0), v -> b.addProperty("scale", Math.max(0.1, Math.min(10.0, v))));
        if (!com.wavesurvivor.compat.PehkuiCompat.isLoaded()) fl(t("ui.scale_needs_pehkui"));
        // 2.2 — Barre de boss : auto / la nôtre / la sienne
        String bb = HordeJson.str(b, "bossBar", "auto");
        fBtn(120, "§7" + t("ui.bossbar." + bb), () -> { b.addProperty("bossBar", cycle(java.util.List.of("auto", "ours", "theirs"), HordeJson.str(b, "bossBar", "auto"), 1)); changed(); init(); })
                .setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.bossbar.tip"))));
        y += 18;
        JsonObject mc = HordeJson.obj(b, "minionConfig");
        boolean inv = HordeJson.bool(b, "useMinionSummon", false);
        button(x, y - 1, 64, inv ? com.wavesurvivor.i18n.WSLang.t("ui.invoc_oui") : com.wavesurvivor.i18n.WSLang.t("ui.invoc_non"), () -> {
            b.addProperty("useMinionSummon", !HordeJson.bool(b, "useMinionSummon", false));
            if (HordeJson.bool(b, "useMinionSummon", false)) {
                if (!mc.has("triggerType")) mc.addProperty("triggerType", "interval");
                if (!mc.has("triggerValue")) mc.addProperty("triggerValue", 30);
                if (!mc.has("minionType")) mc.addProperty("minionType", "minecraft:zombie");
                if (!mc.has("minionCount")) mc.addProperty("minionCount", 2);
            }
            changed();
            init();
        });
        if (inv) {
            flow(x + 70, y);
            fText(72, HordeJson.str(mc, "minionType", "minecraft:zombie"), v -> mc.addProperty("minionType", v.trim()));
            fBtn(16, "§e▼", () -> openEntityPicker(HordeJson.str(mc, "minionType", ""), id -> mc.addProperty("minionType", id)));
            fBtn(24, t("ui.egg.btn"), () -> openEggPicker(id -> mc.addProperty("minionType", id), false));
            fx -= 4;
            fBtn(14, "◀", () -> { mc.addProperty("minionType", cycle(allTypes, HordeJson.str(mc, "minionType", ""), -1)); changed(); init(); });
            fBtn(14, "▶", () -> { mc.addProperty("minionType", cycle(allTypes, HordeJson.str(mc, "minionType", ""), 1)); changed(); init(); });
            fl("×");
            fInt(22, HordeJson.num(mc, "minionCount", 2), v -> mc.addProperty("minionCount", Math.max(1, v)));
            fl(com.wavesurvivor.i18n.WSLang.t("ui.toutes_les_c0b6"));
            fInt(26, HordeJson.num(mc, "triggerValue", 30), v -> mc.addProperty("triggerValue", Math.max(1, v)));
            fl("s");
        }
        y += 18;
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.message"));
        text(x + 46, y, Math.min(300, left + W - 10 - (x + 46)), HordeJson.str(b, "spawnMessage", ""), v -> b.addProperty("spawnMessage", v));
        y += 20;
        // ── Sous-onglets : Boss / Sbires (si le boss invoque) / Difficulté ──
        if (!inv && bossSub == 1) bossSub = 0;
        button(x, y - 1, 70, (bossSub == 0 ? "§e" : "§7") + t("ui.minion.tab_boss"), () -> { bossSub = 0; init(); });
        int subX = x + 74;
        if (inv) {
            button(subX, y - 1, 90, (bossSub == 1 ? "§e" : "§7") + t("ui.minion.tab_minions"), () -> { bossSub = 1; init(); });
            subX += 94;
        }
        button(subX, y - 1, 96, (bossSub == 2 ? "§e" : "§7") + t("ui.bossdiff.tab"), () -> { bossSub = 2; init(); });
        y += 20;
        if (bossSub == 2) { buildBossDifficulty(b, x, y); return; }
        if (inv && bossSub == 1) {
            // Stats des sbires (l'objet n'est créé qu'à la première modification : sinon stats d'origine du monstre)
            JsonObject ms = mc.has("minionStats") && mc.get("minionStats").isJsonObject() ? mc.getAsJsonObject("minionStats") : new JsonObject();
            flow(x, y);
            fl(t("ui.pv"));
            fDbl(34, HordeJson.dbl(ms, "maxHealth", 20), v -> HordeJson.obj(mc, "minionStats").addProperty("maxHealth", Math.max(1, v)));
            fl(t("ui.minion.dmg"));
            fDbl(28, HordeJson.dbl(ms, "attackDamage", 3), v -> HordeJson.obj(mc, "minionStats").addProperty("attackDamage", Math.max(0, v)));
            fl(t("ui.minion.speed"));
            fDbl(34, HordeJson.dbl(ms, "movementSpeed", 0.25), v -> HordeJson.obj(mc, "minionStats").addProperty("movementSpeed", Math.max(0.05, v)));
            // Taille des sbires (mod Pehkui, optionnel) : 1 = normale
            fl(t("ui.scale"));
            fDbl(28, HordeJson.dbl(ms, "scale", 1.0), v -> HordeJson.obj(mc, "minionStats").addProperty("scale", Math.max(0.1, Math.min(10.0, v))));
            if (!com.wavesurvivor.compat.PehkuiCompat.isLoaded()) fl(t("ui.scale_needs_pehkui"));
            y += 20;
            setForm(mc, "minionEquipment", "minionLoot", x, y + 10, false); // équipement + butin des sbires
            return;
        }
        setForm(b, "equipment", "lootTable", x, y + 10, custom);
    }

    /** Sous-onglet « 🔥 Difficulté » d'un boss (Boss 2.0) : mise à l'échelle, phases, anti-exploitation, bouclier, plafond. */
    private void buildBossDifficulty(JsonObject b, int x, int y) {
        JsonObject d = HordeJson.obj(b, "difficulty");
        toggle(x, y, 150, t("ui.bossdiff.enabled"), d, "enabled", true);
        flow(x + 160, y);
        fl(t("ui.bossdiff.hp_per_player"));
        fInt(28, (int) Math.round(HordeJson.dbl(d, "hpPerExtraPlayer", 0.4) * 100), v -> d.addProperty("hpPerExtraPlayer", Math.max(0, v) / 100.0));
        fl("%");
        y += 22;
        toggle(x, y, 150, t("ui.bossdiff.phases"), d, "phases", true);
        flow(x + 160, y);
        fl(t("ui.bossdiff.speed"));
        fInt(24, (int) Math.round(HordeJson.dbl(d, "phaseSpeedBonus", 0.15) * 100), v -> d.addProperty("phaseSpeedBonus", Math.max(0, v) / 100.0));
        fl(t("ui.bossdiff.dmg"));
        fInt(24, (int) Math.round(HordeJson.dbl(d, "phaseDamageBonus", 0.15) * 100), v -> d.addProperty("phaseDamageBonus", Math.max(0, v) / 100.0));
        fl(t("ui.bossdiff.cooldown"));
        fDbl(30, HordeJson.dbl(d, "phaseCooldownMult", 0.8), v -> d.addProperty("phaseCooldownMult", Math.max(0.2, Math.min(1, v))));
        y += 22;
        toggle(x, y, 150, t("ui.bossdiff.anticheese"), d, "antiCheese", true);
        flow(x + 160, y);
        fl(t("ui.bossdiff.leash"));
        fInt(24, HordeJson.num(d, "leashDistance", 20), v -> d.addProperty("leashDistance", Math.max(6, v)));
        fl(t("ui.bossdiff.leash_delay"));
        fInt(20, HordeJson.num(d, "leashSeconds", 5), v -> d.addProperty("leashSeconds", Math.max(2, v)));
        fl("s");
        y += 22;
        toggle(x, y, 150, t("ui.bossdiff.shield"), d, "reflectShield", true);
        flow(x + 160, y);
        fl(t("ui.bossdiff.every"));
        fInt(24, HordeJson.num(d, "reflectEverySeconds", 30), v -> d.addProperty("reflectEverySeconds", Math.max(5, v)));
        fl(t("ui.bossdiff.during"));
        fInt(20, HordeJson.num(d, "reflectDurationSeconds", 5), v -> d.addProperty("reflectDurationSeconds", Math.max(1, v)));
        fl("s");
        y += 22;
        flow(x, y);
        fl(t("ui.bossdiff.cap"));
        fDbl(30, HordeJson.dbl(d, "damageCapPercent", 8), v -> d.addProperty("damageCapPercent", Math.max(0, Math.min(100, v))));
        fl(t("ui.bossdiff.cap_unit"));
        y += 22;
        toggle(x, y, 150, t("ui.bossdiff.affixes"), d, "affixes", true);
        boolean fixedAff = "fixed".equalsIgnoreCase(HordeJson.str(d, "affixMode", "random"));
        flow(x + 160, y);
        fBtn(84, fixedAff ? t("ui.bossdiff.mode_fixed") : t("ui.bossdiff.mode_random"), () -> {
            d.addProperty("affixMode", "fixed".equalsIgnoreCase(HordeJson.str(d, "affixMode", "random")) ? "random" : "fixed");
            changed();
            init();
        });
        if (!fixedAff) {
            fl(t("ui.bossdiff.affix_count"));
            fInt(18, HordeJson.num(d, "affixMin", 1), v -> d.addProperty("affixMin", Math.max(0, Math.min(14, v))));
            fl("→");
            fInt(18, HordeJson.num(d, "affixMax", 2), v -> d.addProperty("affixMax", Math.max(0, Math.min(14, v))));
        }
        y += 20;
        // Pastilles des 14 affixes : clic = activer / désactiver ; survol = ce que fait l'affixe
        java.util.Set<String> onAff = new java.util.LinkedHashSet<>();
        if (d.has("allowedAffixes") && d.get("allowedAffixes").isJsonArray()) {
            for (JsonElement ae : d.getAsJsonArray("allowedAffixes")) if (ae.isJsonPrimitive()) onAff.add(ae.getAsString());
        }
        String[] affIds = {"vampiric", "armored", "summoner", "swift", "reflector", "volatile", "glacial", "infernal",
                "stormcaller", "blinking", "regenerating", "berserker", "magnetic", "toxic"};
        int cx = x, maxX = left + W - 10;
        for (String id : affIds) {
            String lab = com.wavesurvivor.i18n.WSLang.t("boss.affix." + id);
            String plain = lab.replaceAll("§.", "");
            boolean onA = onAff.contains(id);
            int bw = font.width(plain) + 10;
            if (cx + bw > maxX) { cx = x; y += 18; }
            Button chip = button(cx, y, bw, onA ? lab : "§8" + plain, () -> {
                JsonArray na = new JsonArray();
                for (String other : affIds) {
                    boolean keep = other.equals(id) ? !onAff.contains(id) : onAff.contains(other);
                    if (keep) na.add(other);
                }
                d.add("allowedAffixes", na);
                changed();
                init();
            });
            chip.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(lab + "\n§7"
                    + com.wavesurvivor.i18n.WSLang.t("boss.affix." + id + ".desc"))));
            cx += bw + 3;
        }
        y += 20;
        label(x, y, fixedAff ? (onAff.isEmpty() ? t("ui.bossdiff.chips_fixed_none") : t("ui.bossdiff.chips_fixed")) : t("ui.bossdiff.chips_random"));
        y += 14;
        label(x, y, t("ui.bossdiff.hint1"));
        label(x, y + 11, t("ui.bossdiff.hint2"));
    }

    // ─── 🔗 Synchronisation d'un même mob entre l'onglet Mobs et les vagues spéciales ───

    /** Autres entrées de la horde avec le même type ET le même nom (hors elle-même). */
    private List<JsonObject> twinsOf(JsonObject m) {
        String type = HordeJson.str(m, "entity_type", "");
        String name = HordeJson.displayName(m);
        List<JsonObject> out = new ArrayList<>();
        List<JsonArray> pools = new ArrayList<>();
        pools.add(mobs());
        for (JsonElement e : specials()) if (e.isJsonObject()) pools.add(HordeJson.arr(e.getAsJsonObject(), "entities"));
        for (JsonArray pool : pools) {
            for (JsonElement e : pool) {
                if (!e.isJsonObject()) continue;
                JsonObject o = e.getAsJsonObject();
                if (o == m) continue;
                if (HordeJson.str(o, "entity_type", "").equalsIgnoreCase(type) && HordeJson.displayName(o).equalsIgnoreCase(name)) out.add(o);
            }
        }
        return out;
    }

    // ─── Compétences des unités (onglet Mobs) ───

    /** Compétence sélectionnée dans la liste de l'unité en cours. */
    private int unitSkillSel = 0;

    /** Définitions des compétences (catalogue envoyé par le serveur à l'ouverture de l'éditeur). */
    private JsonArray skillDefs() {
        JsonObject cat = parent != null ? parent.skillCatalog : null;
        return cat != null && cat.has("skills") && cat.get("skills").isJsonArray() ? cat.getAsJsonArray("skills") : new JsonArray();
    }

    private JsonObject skillDef(String name) {
        for (JsonElement el : skillDefs()) {
            if (el.isJsonObject() && HordeJson.str(el.getAsJsonObject(), "skillName", "").equalsIgnoreCase(name)) return el.getAsJsonObject();
        }
        return null;
    }

    /** Infobulle : nom, type, ce que fait le type, description personnalisée. */
    private String unitSkillTip(String name) {
        JsonObject d = skillDef(name);
        if (d == null) return "§d" + name;
        String type = HordeJson.str(d, "skillType", "");
        StringBuilder sb = new StringBuilder("§d§l" + name + "\n§b" + CustomEntityEditorScreen.typeLabel(type));
        String td = CustomEntityEditorScreen.typeDesc(type);
        if (!td.isEmpty()) sb.append("\n§7").append(td);
        String desc = HordeJson.str(d, "description", "");
        if (!desc.isBlank()) sb.append("\n§f« ").append(desc).append(" »");
        return sb.toString();
    }

    /** Menu déroulant (recherche, type, description) : double-clic pour ajouter la compétence à l'unité. */
    private void openUnitSkillPicker(JsonObject m) {
        JsonArray have = m.has("skills") && m.get("skills").isJsonArray() ? m.getAsJsonArray("skills") : new JsonArray();
        List<String[]> entries = new ArrayList<>();
        for (JsonElement el : skillDefs()) {
            if (!el.isJsonObject()) continue;
            String n = HordeJson.str(el.getAsJsonObject(), "skillName", "");
            if (n.isEmpty() || HordeJson.str(el.getAsJsonObject(), "skillType", "").startsWith("titan_")) continue;   // réservées au Titan
            boolean has = false;
            for (JsonElement h : have) if (h.getAsString().equalsIgnoreCase(n)) has = true;
            String type = CustomEntityEditorScreen.typeLabel(HordeJson.str(el.getAsJsonObject(), "skillType", "")).replaceAll("§.", "");
            entries.add(new String[]{n, has ? "§8" + n + " ✔" : "§d" + n, type});
        }
        entries.sort((a, b) -> a[0].compareToIgnoreCase(b[0]));
        minecraft.setScreen(new ListPickerScreen(this, com.wavesurvivor.i18n.WSLang.t("ui.skill.pick_title"), entries, "", n -> {
            JsonArray arr = m.has("skills") && m.get("skills").isJsonArray() ? m.getAsJsonArray("skills") : new JsonArray();
            boolean has = false;
            for (JsonElement h : arr) if (h.getAsString().equalsIgnoreCase(n)) has = true;
            if (!has) {
                arr.add(n);
                m.add("skills", arr);
                unitSkillSel = arr.size() - 1;
                changed();
            }
        }, true, this::unitSkillTip));
    }

    /** Réglages de la compétence POUR CETTE UNITÉ seulement (même fenêtre que l'éditeur d'entités). */
    private void openUnitSkillOverrides(JsonObject m, String name) {
        JsonObject def = skillDef(name);
        if (def == null) return;
        JsonObject cat = parent != null ? parent.skillCatalog : null;
        JsonObject schema = cat != null && cat.has("schema") && cat.get("schema").isJsonObject() ? cat.getAsJsonObject("schema") : new JsonObject();
        String type = HordeJson.str(def, "skillType", "");
        JsonArray fields = schema.has(type) && schema.get(type).isJsonArray() ? schema.getAsJsonArray(type) : new JsonArray();
        minecraft.setScreen(new SkillOverrideScreen(this, m, name, def, fields, this::changed));
    }

    /** Copie équipement, loot, stats (et override) de src vers dst — le nombre de dst n'est pas touché. */
    private static void syncInto(JsonObject src, JsonObject dst) {
        for (String k : new String[]{"equipment", "loot_table"}) {
            if (src.has(k)) dst.add(k, src.get(k).deepCopy()); else dst.remove(k);
        }
        for (String k : new String[]{"max_health", "attack_damage", "movement_speed", "follow_range", "knockback_resistance", "override_stats",
                "no_weapon_drop", "no_armor_drop", "scale", "attack_buildings", "targets_altar", "building_damage", "skills", "skillOverrides"}) {
            if (src.has(k)) dst.add(k, src.get(k).deepCopy());
        }
    }

    // ─── Copie dédiée d'une entité custom (🧬) / édition de l'entité (✎) ───

    private JsonObject forkTarget = null;
    private String forkKey = "entity_type";

    private void forkButtons(JsonObject owner, String key, int x, int y) {
        String ce = HordeJson.str(owner, key, "");
        button(x, y, 18, "🧬", () -> {
            forkTarget = owner;
            forkKey = key;
            status = com.wavesurvivor.i18n.WSLang.t("ui.creation_d_une_copie_de") + ce + com.wavesurvivor.i18n.WSLang.t("ui.pour_cette_horde");
            NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.EntityEditorPackets.Fork(ce, HordeJson.str(horde, "hordeName", "")));
        });
        button(x + 20, y, 18, "✎", () -> NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.EntityEditorPackets.Open(ce)));
    }

    /** Le serveur a créé la copie : cette entrée pointe désormais dessus (l'original reste intact). */
    public void onForked(String source, String newName) {
        if (!customEntities.contains(newName)) customEntities.add(newName);
        if (!allTypes.contains(newName)) allTypes.add(newName);
        if (forkTarget != null && HordeJson.str(forkTarget, forkKey, "").equalsIgnoreCase(source)) {
            forkTarget.addProperty(forkKey, newName);
            changed();
        }
        forkTarget = null;
        status = com.wavesurvivor.i18n.WSLang.t("ui.copie_1f25") + newName + com.wavesurvivor.i18n.WSLang.t("ui.creee_et_utilisee_ici") + source + com.wavesurvivor.i18n.WSLang.t("ui.intacte_pour_la_modifier_puis");
        init();
    }

    // ─── Onglet Autel ───

    private static JsonObject defaultAltar() {
        JsonObject a = new JsonObject();
        JsonArray ing = new JsonArray();
        JsonObject i1 = new JsonObject();
        i1.addProperty("item", "minecraft:iron_ingot");
        i1.addProperty("count", 1);
        ing.add(i1);
        a.add("ingredients", ing);
        JsonObject z = new JsonObject();
        z.addProperty("radius", 8);
        JsonArray floor = new JsonArray();
        JsonObject f = new JsonObject();
        f.addProperty("block", "minecraft:stone_bricks");
        f.addProperty("weight", 100);
        floor.add(f);
        z.add("floor", floor);
        z.addProperty("autoLayout", true);
        z.addProperty("maxChests", 8);
        z.add("excludedChests", new JsonArray());
        z.add("slots", new JsonArray());
        a.add("zone", z);
        JsonObject st = new JsonObject();
        st.addProperty("color", "red");
        st.addProperty("particles", "ames");
        a.add("style", st);
        JsonObject d = new JsonObject();
        d.addProperty("enabled", false);
        a.add("defense", d);
        return a;
    }

    private void buildAltar() {
        int x0 = left + 8, y = top + 46;
        if (altar == null) {
            label(x0, y + 4, com.wavesurvivor.i18n.WSLang.t("ui.cette_horde_n_a_pas_de_config_d_autel_el"));
            button(x0, y + 18, 160, com.wavesurvivor.i18n.WSLang.t("ui.creer_la_config_d_autel"), () -> {
                altar = defaultAltar();
                altarDeleted = false;
                changed();
                init();
            });
            return;
        }
        button(x0, y, 110, (altarSub == 0 ? "§e" : "§7") + com.wavesurvivor.i18n.WSLang.t("ui.liaison_zone"), () -> { altarSub = 0; init(); });
        button(x0 + 114, y, 130, (altarSub == 1 ? "§e" : "§7") + com.wavesurvivor.i18n.WSLang.t("ui.defense_variantes"), () -> { altarSub = 1; init(); });
        button(x0 + 248, y, 132, (altarSub == 2 ? "§e" : "§7") + com.wavesurvivor.i18n.WSLang.t("ui.breches_anomalies"), () -> { altarSub = 2; init(); });
        button(left + W - 124, y, 116, com.wavesurvivor.i18n.WSLang.t("ui.supprimer_l_autel"), () -> {
            altar = null;
            altarDeleted = true;
            changed();
            init();
        });
        if (altarSub == 0) buildAltarZone(x0, y + 22);
        else if (altarSub == 1) buildAltarDefense(x0, y + 22);
        else buildAltarEvents(x0, y + 22);
    }

    /** Sous-onglet « Brèches & Anomalies » : deux vues, chacune avec une LISTE DE TYPES éditable. */
    private void buildAltarEvents(int x0, int y0) {
        button(x0, y0, 90, (eventsSub == 0 ? "§e" : "§7") + com.wavesurvivor.i18n.WSLang.t("ui.ev.tab_breaches"), () -> { eventsSub = 0; init(); });
        button(x0 + 94, y0, 90, (eventsSub == 1 ? "§e" : "§7") + com.wavesurvivor.i18n.WSLang.t("ui.ev.tab_anomalies"), () -> { eventsSub = 1; init(); });
        if (eventsSub == 0) buildBreachesView(x0, y0 + 22);
        else buildAnomaliesView(x0, y0 + 22);
    }

    private static String t(String k) { return com.wavesurvivor.i18n.WSLang.t(k); }

    /** Ancien format de Brèche → un premier type (fait une seule fois, à l'ouverture de l'onglet). */
    private static void ensureBreachTypes(JsonObject b) {
        JsonArray types = HordeJson.arr(b, "types");
        if (!types.isEmpty()) return;
        JsonObject tp = new JsonObject();
        tp.addProperty("name", "");
        tp.addProperty("weight", 1);
        tp.addProperty("style", HordeJson.str(b, "style", "infernale"));
        tp.addProperty("color", HordeJson.num(b, "color", -1));
        tp.addProperty("health", HordeJson.dbl(b, "health", 60));
        tp.addProperty("spawnIntervalSeconds", HordeJson.num(b, "spawnIntervalSeconds", 15));
        tp.addProperty("spawnPerPulse", HordeJson.num(b, "spawnPerPulse", 2));
        tp.addProperty("maxAlive", HordeJson.num(b, "maxAlivePerBreach", 6));
        JsonArray mobs = new JsonArray();
        java.util.Map<String, Integer> w = new java.util.LinkedHashMap<>();
        JsonArray legacy = b.has("spawnEntities") && b.get("spawnEntities").isJsonArray() ? b.getAsJsonArray("spawnEntities") : null;
        if (legacy != null && !legacy.isEmpty()) {
            for (var el : legacy) w.merge(el.getAsString().trim(), 1, Integer::sum);
        } else {
            w.put("minecraft:zombified_piglin", 2); w.put("minecraft:hoglin", 1); w.put("minecraft:blaze", 1);
        }
        w.forEach((id, n) -> { JsonObject m = new JsonObject(); m.addProperty("entity", id); m.addProperty("weight", n); mobs.add(m); });
        tp.add("mobs", mobs);
        JsonArray rewards = new JsonArray();
        JsonObject r = new JsonObject();
        int cnt = HordeJson.num(b, "rewardCount", 4);
        r.addProperty("item", HordeJson.str(b, "rewardItem", "minecraft:emerald"));
        r.addProperty("minQty", cnt);
        r.addProperty("maxQty", cnt);
        r.addProperty("chance", 100);
        rewards.add(r);
        tp.add("rewards", rewards);
        types.add(tp);
    }

    /** Ancien format d'anomalie (lévitation) → un premier type. */
    private static void ensureAnomalyTypes(JsonObject a) {
        JsonArray types = HordeJson.arr(a, "types");
        if (!types.isEmpty()) return;
        JsonObject tp = new JsonObject();
        tp.addProperty("name", "");
        tp.addProperty("weight", 1);
        tp.addProperty("color", 0xD940FF);
        tp.addProperty("warningTicks", HordeJson.num(a, "warningTicks", 40));
        tp.addProperty("durationTicks", HordeJson.num(a, "durationTicks", 60));
        tp.addProperty("radius", HordeJson.dbl(a, "radius", 3.0));
        JsonArray fx = new JsonArray();
        JsonObject e = new JsonObject();
        e.addProperty("effect", "minecraft:levitation");
        e.addProperty("level", HordeJson.num(a, "levitationAmplifier", 1) + 1);
        e.addProperty("duration", 10);
        fx.add(e);
        tp.add("effects", fx);
        tp.addProperty("damagePerSecond", 0);
        tp.addProperty("pull", 0);
        tp.addProperty("burstDamage", 0);
        types.add(tp);
    }

    /** Sélecteur de type : ◀ n/N ▶ · + Type · ⧉ dupliquer · ✖ supprimer. Renvoie le type sélectionné. */
    private JsonObject typeSelector(int x, int y, JsonArray types, int[] idx, java.util.function.Supplier<JsonObject> factory) {
        idx[0] = Math.max(0, Math.min(idx[0], types.size() - 1));
        label(x, y + 3, t("ui.ev.type"));
        button(x + 30, y - 1, 14, "◀", () -> { idx[0] = (idx[0] - 1 + types.size()) % types.size(); init(); });
        label(x + 48, y + 3, "§f" + (idx[0] + 1) + "/" + types.size());
        button(x + 72, y - 1, 14, "▶", () -> { idx[0] = (idx[0] + 1) % types.size(); init(); });
        button(x + 90, y - 1, 50, "§a" + t("ui.ev.add_type"), () -> { types.add(factory.get()); idx[0] = types.size() - 1; changed(); init(); });
        button(x + 142, y - 1, 18, "⧉", () -> {
            types.add(types.get(idx[0]).deepCopy()); idx[0] = types.size() - 1; changed(); init();
        });
        Button del = button(x + 162, y - 1, 18, "§c✖", () -> { types.remove(idx[0]); idx[0] = Math.max(0, idx[0] - 1); changed(); init(); });
        del.active = types.size() > 1;
        return types.get(idx[0]).getAsJsonObject();
    }

    private void buildBreachesView(int x0, int y0) {
        int colW = (W - 24) / 2;
        int xr = x0 + colW + 8;
        JsonObject b = HordeJson.obj(altar, "breaches");
        ensureBreachTypes(b);
        JsonArray types = HordeJson.arr(b, "types");

        // ── Colonne gauche : réglages globaux + type sélectionné ──
        int y = y0;
        toggle(x0, y, 150, t("ui.breches"), b, "enabled", false);
        y += 20;
        flow(x0, y);
        fl(t("ui.toutes_les"));
        fInt(22, HordeJson.num(b, "everyNWaves", 3), v -> b.addProperty("everyNWaves", Math.max(1, v)));
        fl(t("ui.vagues_7e84"));
        fInt(20, HordeJson.num(b, "count", 3), v -> b.addProperty("count", Math.max(1, Math.min(8, v))));
        fl(t("ui.breche_s"));
        y += 18;
        flow(x0, y);
        fl(t("ui.distance"));
        fInt(24, (int) HordeJson.dbl(b, "distance", 0), v -> b.addProperty("distance", Math.max(0, v)));
        fl(t("ui.0_auto"));
        fl(t("ui.ev.buff"));
        fInt(22, (int) Math.round(HordeJson.dbl(b, "buffPerOpen", 0.10) * 100), v -> b.addProperty("buffPerOpen", Math.max(0, v) / 100.0));
        fl("%");
        y += 22;
        JsonObject tp = typeSelector(x0, y, types, breachTypeIdx, () -> {
            JsonObject n = new JsonObject();
            n.addProperty("name", ""); n.addProperty("weight", 1); n.addProperty("style", "infernale"); n.addProperty("color", -1);
            n.addProperty("health", 60); n.addProperty("spawnIntervalSeconds", 15); n.addProperty("spawnPerPulse", 2); n.addProperty("maxAlive", 6);
            n.add("mobs", new JsonArray()); n.add("rewards", new JsonArray());
            return n;
        });
        y += 20;
        flow(x0, y);
        fl(t("ui.ev.name"));
        fText(118, HordeJson.str(tp, "name", ""), v -> tp.addProperty("name", v));
        fl(t("ui.ev.weight"));
        fDbl(28, HordeJson.dbl(tp, "weight", 1), v -> tp.addProperty("weight", Math.max(0, v)));
        y += 18;
        flow(x0, y);
        fl(t("ui.style"));
        String style = HordeJson.str(tp, "style", "infernale");
        fBtn(70, t("ui.ev.style." + switch (style) { case "ames", "end", "abysses" -> style; default -> "infernale"; }), () -> {
            tp.addProperty("style", cycle(List.of("infernale", "ames", "end", "abysses"), HordeJson.str(tp, "style", "infernale"), 1));
            changed();
            init();
        });
        fl(t("ui.couleur"));
        int col = HordeJson.num(tp, "color", -1);
        fText(52, col < 0 ? "" : String.format("%06X", col & 0xFFFFFF), v -> {
            String h = v.trim().replace("#", "");
            try { tp.addProperty("color", h.isEmpty() ? -1 : Integer.parseInt(h, 16)); } catch (NumberFormatException ignored) {}
        });
        y += 18;
        flow(x0, y);
        fl(t("ui.pv"));
        fInt(34, (int) HordeJson.dbl(tp, "health", 60), v -> tp.addProperty("health", Math.max(5, v)));
        y += 18;
        flow(x0, y);
        fl(t("ui.renforts"));
        fInt(20, HordeJson.num(tp, "spawnPerPulse", 2), v -> tp.addProperty("spawnPerPulse", Math.max(0, v)));
        fl(t("ui.toutes_les_c0b6"));
        fInt(22, HordeJson.num(tp, "spawnIntervalSeconds", 15), v -> tp.addProperty("spawnIntervalSeconds", Math.max(2, v)));
        fl(t("ui.s_max"));
        fInt(20, HordeJson.num(tp, "maxAlive", 6), v -> tp.addProperty("maxAlive", Math.max(1, v)));

        // ── Colonne droite : monstres (pondérés) ──
        JsonArray mobs = HordeJson.arr(tp, "mobs");
        int ry = y0;
        label(xr, ry + 3, t("ui.ev.mobs"));
        button(xr + colW - 76, ry - 1, 72, "§a" + t("ui.ev.add_mob"), () -> {
            JsonObject m = new JsonObject(); m.addProperty("entity", "minecraft:zombie"); m.addProperty("weight", 1);
            mobs.add(m); breachMobScroll = Math.max(0, mobs.size() - 5); changed(); init();
        });
        ry += 18;
        int mobRows = 5;
        breachMobScroll = Math.max(0, Math.min(breachMobScroll, Math.max(0, mobs.size() - mobRows)));
        for (int i = 0; i < mobRows && i + breachMobScroll < mobs.size(); i++) {
            final int idx = i + breachMobScroll;
            JsonObject m = at(mobs, idx);
            if (m == null) continue;
            int yy = ry + i * 18;
            text(xr, yy, colW - 122, HordeJson.str(m, "entity", ""), v -> m.addProperty("entity", v.trim()));
            listBtn(xr + colW - 119, yy - 1, HordeJson.str(m, "entity", ""), id -> m.addProperty("entity", id));
            eggBtn(xr + colW - 101, yy - 1, id -> m.addProperty("entity", id));
            label(xr + colW - 74, yy + 3, "×");
            dblBox(xr + colW - 66, yy, 28, HordeJson.dbl(m, "weight", 1), v -> m.addProperty("weight", Math.max(0, v)));
            button(xr + colW - 34, yy - 1, 16, "§c✖", () -> { mobs.remove(idx); changed(); init(); });
        }
        if (mobs.isEmpty()) label(xr, ry + 3, t("ui.ev.none"));
        if (mobs.size() > mobRows) {
            button(xr + colW - 16, ry - 1, 14, "▲", () -> { breachMobScroll--; init(); }).active = breachMobScroll > 0;
            button(xr + colW - 16, ry + (mobRows - 1) * 18 - 1, 14, "▼", () -> { breachMobScroll++; init(); })
                    .active = breachMobScroll + mobRows < mobs.size();
        }

        // ── Colonne droite : récompenses ──
        JsonArray rewards = HordeJson.arr(tp, "rewards");
        ry += mobRows * 18 + 6;
        label(xr, ry + 3, t("ui.ev.rewards"));
        button(xr + colW - 90, ry - 1, 86, "§a" + t("ui.ev.add_reward"), () -> {
            JsonObject r = new JsonObject(); r.addProperty("item", "minecraft:emerald");
            r.addProperty("minQty", 1); r.addProperty("maxQty", 3); r.addProperty("chance", 100);
            rewards.add(r); breachRewardScroll = Math.max(0, rewards.size() - 3); changed(); init();
        });
        ry += 20;
        int rewRows = 3;
        breachRewardScroll = Math.max(0, Math.min(breachRewardScroll, Math.max(0, rewards.size() - rewRows)));
        for (int i = 0; i < rewRows && i + breachRewardScroll < rewards.size(); i++) {
            final int idx = i + breachRewardScroll;
            JsonObject r = at(rewards, idx);
            if (r == null) continue;
            int yy = ry + i * 22;
            flow(xr, yy);
            fIcon(() -> HordeJson.str(r, "item", "minecraft:emerald"), v -> r.addProperty("item", v));
            fInt(24, HordeJson.num(r, "minQty", 1), v -> r.addProperty("minQty", Math.max(0, v)));
            fl("→");
            fInt(24, HordeJson.num(r, "maxQty", 1), v -> r.addProperty("maxQty", Math.max(0, v)));
            fDbl(34, HordeJson.dbl(r, "chance", 100), v -> r.addProperty("chance", Math.max(0, Math.min(100, v))));
            fl("%");
            button(xr + colW - 34, yy - 1, 16, "§c✖", () -> { rewards.remove(idx); changed(); init(); });
        }
        if (rewards.isEmpty()) label(xr, ry + 3, t("ui.ev.none"));
        if (rewards.size() > rewRows) {
            button(xr + colW - 16, ry - 1, 14, "▲", () -> { breachRewardScroll--; init(); }).active = breachRewardScroll > 0;
            button(xr + colW - 16, ry + (rewRows - 1) * 22 - 1, 14, "▼", () -> { breachRewardScroll++; init(); })
                    .active = breachRewardScroll + rewRows < rewards.size();
        }
    }

    private void buildAnomaliesView(int x0, int y0) {
        int colW = (W - 24) / 2;
        int xr = x0 + colW + 8;
        JsonObject a = HordeJson.obj(altar, "anomalies");
        ensureAnomalyTypes(a);
        JsonArray types = HordeJson.arr(a, "types");

        // ── Colonne gauche : réglages globaux + type sélectionné ──
        int y = y0;
        toggle(x0, y, 170, t("ui.anomalies"), a, "enabled", false);
        y += 20;
        flow(x0, y);
        fl(t("ui.des_la_vague"));
        fInt(22, HordeJson.num(a, "fromWave", 1), v -> a.addProperty("fromWave", Math.max(1, v)));
        fl(t("ui.zone_aleatoire"));
        fDbl(28, HordeJson.dbl(a, "zoneRadius", 12), v -> a.addProperty("zoneRadius", Math.max(2, v)));
        y += 18;
        flow(x0, y);
        fl(t("ui.toutes_les"));
        fInt(24, HordeJson.num(a, "intervalSeconds", 20), v -> a.addProperty("intervalSeconds", Math.max(5, v)));
        fl(t("ui.ev.s_dot"));
        fInt(20, HordeJson.num(a, "count", 2), v -> a.addProperty("count", Math.max(1, Math.min(8, v))));
        fl(t("ui.anomalie_s"));
        y += 22;
        JsonObject tp = typeSelector(x0, y, types, anomalyTypeIdx, () -> {
            JsonObject n = new JsonObject();
            n.addProperty("name", ""); n.addProperty("weight", 1); n.addProperty("color", 0xD940FF);
            n.addProperty("warningTicks", 40); n.addProperty("durationTicks", 60); n.addProperty("radius", 3.0);
            n.add("effects", new JsonArray());
            n.addProperty("damagePerSecond", 0); n.addProperty("pull", 0); n.addProperty("burstDamage", 0);
            return n;
        });
        y += 20;
        flow(x0, y);
        fl(t("ui.ev.name"));
        fText(118, HordeJson.str(tp, "name", ""), v -> tp.addProperty("name", v));
        fl(t("ui.ev.weight"));
        fDbl(28, HordeJson.dbl(tp, "weight", 1), v -> tp.addProperty("weight", Math.max(0, v)));
        y += 18;
        flow(x0, y);
        fl(t("ui.couleur"));
        int col = HordeJson.num(tp, "color", 0xD940FF);
        fText(52, String.format("%06X", col & 0xFFFFFF), v -> {
            String h = v.trim().replace("#", "");
            try { if (!h.isEmpty()) tp.addProperty("color", Integer.parseInt(h, 16)); } catch (NumberFormatException ignored) {}
        });
        fl(t("ui.rayon"));
        fDbl(28, HordeJson.dbl(tp, "radius", 3.0), v -> tp.addProperty("radius", Math.max(1, v)));
        y += 18;
        flow(x0, y);
        fl(t("ui.alerte"));
        fDbl(28, HordeJson.num(tp, "warningTicks", 40) / 20.0, v -> tp.addProperty("warningTicks", (int) Math.max(10, Math.round(v * 20))));
        fl(t("ui.s_duree"));
        fDbl(28, HordeJson.num(tp, "durationTicks", 60) / 20.0, v -> tp.addProperty("durationTicks", (int) Math.max(20, Math.round(v * 20))));
        fl(t("ui.ev.s"));
        y += 18;
        flow(x0, y);
        fl(t("ui.ev.dps"));
        fDbl(28, HordeJson.dbl(tp, "damagePerSecond", 0), v -> tp.addProperty("damagePerSecond", Math.max(0, v)));
        fl(t("ui.ev.burst"));
        fDbl(28, HordeJson.dbl(tp, "burstDamage", 0), v -> tp.addProperty("burstDamage", Math.max(0, v)));
        y += 18;
        flow(x0, y);
        fl(t("ui.ev.pull"));
        fDbl(34, HordeJson.dbl(tp, "pull", 0), v -> tp.addProperty("pull", Math.max(-1.5, Math.min(1.5, v))));
        fl(t("ui.ev.pull_hint"));

        // ── Colonne droite : effets libres ──
        JsonArray fxs = HordeJson.arr(tp, "effects");
        int ry = y0;
        label(xr, ry + 3, t("ui.ev.effects"));
        button(xr + colW - 76, ry - 1, 72, "§a" + t("ui.ev.add_effect"), () -> {
            JsonObject e = new JsonObject(); e.addProperty("effect", "minecraft:slowness"); e.addProperty("level", 1); e.addProperty("duration", 40);
            fxs.add(e); anomalyFxScroll = Math.max(0, fxs.size() - 8); changed(); init();
        });
        ry += 18;
        int rows = 8;
        anomalyFxScroll = Math.max(0, Math.min(anomalyFxScroll, Math.max(0, fxs.size() - rows)));
        for (int i = 0; i < rows && i + anomalyFxScroll < fxs.size(); i++) {
            final int idx = i + anomalyFxScroll;
            JsonObject e = at(fxs, idx);
            if (e == null) continue;
            int yy = ry + i * 18;
            int tw = colW - 128;
            text(xr, yy, tw, HordeJson.str(e, "effect", ""), v -> e.addProperty("effect", v.trim()));
            button(xr + tw + 2, yy - 1, 14, "◀", () -> { e.addProperty("effect", cycle(List.of(EFFECTS), HordeJson.str(e, "effect", ""), -1)); changed(); init(); });
            button(xr + tw + 18, yy - 1, 14, "▶", () -> { e.addProperty("effect", cycle(List.of(EFFECTS), HordeJson.str(e, "effect", ""), 1)); changed(); init(); });
            intBox(xr + tw + 36, yy, 20, HordeJson.num(e, "level", 1), v -> e.addProperty("level", Math.max(1, Math.min(10, v))));
            dblBox(xr + tw + 60, yy, 28, HordeJson.num(e, "duration", 40) / 20.0, v -> e.addProperty("duration", (int) Math.max(10, Math.round(v * 20))));
            button(xr + colW - 34, yy - 1, 16, "§c✖", () -> { fxs.remove(idx); changed(); init(); });
        }
        if (fxs.isEmpty()) label(xr, ry + 3, t("ui.ev.none"));
        if (fxs.size() > rows) {
            button(xr + colW - 16, ry - 1, 14, "▲", () -> { anomalyFxScroll--; init(); }).active = anomalyFxScroll > 0;
            button(xr + colW - 16, ry + (rows - 1) * 18 - 1, 14, "▼", () -> { anomalyFxScroll++; init(); })
                    .active = anomalyFxScroll + rows < fxs.size();
        }
    }

    private void buildAltarZone(int x0, int y) {
        JsonObject a = altar;
        // Ingrédients de liaison
        label(x0, y, com.wavesurvivor.i18n.WSLang.t("ui.ingredients_de_liaison_clic_droit_retire"));
        JsonArray ing = HordeJson.arr(a, "ingredients");
        for (int i = 0; i < Math.min(ing.size(), 6); i++) {
            final int idx = i;
            JsonObject o = at(ing, i);
            if (o == null) continue;
            int sx = x0 + i * 30;
            iconSlot(sx, y + 10, () -> HordeJson.str(o, "item", ""), v -> o.addProperty("item", v), () -> ing.remove(idx));
            intBox(sx, y + 30, 22, HordeJson.num(o, "count", 1), v -> o.addProperty("count", Math.max(1, v)));
        }
        if (ing.size() < 6) button(x0 + Math.min(ing.size(), 6) * 30, y + 11, 18, "§a+", () -> openPicker(com.wavesurvivor.i18n.WSLang.t("ui.ingredient"), id -> {
            JsonObject o = new JsonObject();
            o.addProperty("item", id);
            o.addProperty("count", 1);
            HordeJson.arr(altar, "ingredients").add(o);
            changed();
            init();
        }));
        y += 50;

        // Zone
        JsonObject z = HordeJson.obj(a, "zone");
        label(x0, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.rayon"));
        intBox(x0 + 34, y, 24, HordeJson.num(z, "radius", 8), v -> z.addProperty("radius", Math.max(0, Math.min(32, v))));
        y += 20;
        label(x0, y, com.wavesurvivor.i18n.WSLang.t("ui.sol_de_la_zone_poids_clic_droit_retirer"));
        JsonArray floor = HordeJson.arr(z, "floor");
        for (int i = 0; i < Math.min(floor.size(), 7); i++) {
            final int idx = i;
            JsonObject o = at(floor, i);
            if (o == null) continue;
            int sx = x0 + i * 30;
            iconSlot(sx, y + 10, () -> HordeJson.str(o, "block", ""), v -> o.addProperty("block", v), () -> floor.remove(idx));
            intBox(sx, y + 30, 24, HordeJson.num(o, "weight", 10), v -> o.addProperty("weight", Math.max(1, v)));
        }
        if (floor.size() < 7) button(x0 + Math.min(floor.size(), 7) * 30, y + 11, 18, "§a+", () -> openPicker(com.wavesurvivor.i18n.WSLang.t("ui.bloc_du_sol"), id -> {
            JsonObject o = new JsonObject();
            o.addProperty("block", id);
            o.addProperty("weight", 10);
            HordeJson.arr(HordeJson.obj(altar, "zone"), "floor").add(o);
            changed();
            init();
        }));
        y += 50;

        // Sol dessiné à la main (prioritaire sur le tirage pondéré)
        boolean drawn = z.has("pattern") && z.get("pattern").isJsonArray() && z.getAsJsonArray("pattern").size() > 0;
        button(x0, y - 1, 150, com.wavesurvivor.i18n.WSLang.t("ui.painter.open"), () ->
                net.minecraft.client.Minecraft.getInstance().setScreen(new FloorPainterScreen(this, z, this::changed)));
        label(x0 + 158, y + 4, drawn ? com.wavesurvivor.i18n.WSLang.t("ui.painter.has_drawing") : com.wavesurvivor.i18n.WSLang.t("ui.painter.no_drawing"));
        y += 24;

        // Style
        JsonObject st = HordeJson.obj(a, "style");
        net.minecraft.world.item.DyeColor dye = net.minecraft.world.item.DyeColor.byName(HordeJson.str(st, "color", "red"), net.minecraft.world.item.DyeColor.RED);
        label(x0, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.couleur"));
        button(x0 + 42, y - 1, 90, "■ " + com.wavesurvivor.altar.AltarColors.nameFr(dye), () -> {
            net.minecraft.world.item.DyeColor[] all = net.minecraft.world.item.DyeColor.values();
            st.addProperty("color", all[(dye.ordinal() + (hasShiftDown() ? all.length - 1 : 1)) % all.length].getName());
            changed();
            init();
        });
        com.wavesurvivor.altar.AltarParticles part = com.wavesurvivor.altar.AltarParticles.byId(HordeJson.str(st, "particles", "ames"));
        label(x0 + 138, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.particules"));
        button(x0 + 190, y - 1, 78, com.wavesurvivor.i18n.WSLang.t(part.nameFr), () -> {
            com.wavesurvivor.altar.AltarParticles[] all = com.wavesurvivor.altar.AltarParticles.values();
            st.addProperty("particles", all[(part.ordinal() + (hasShiftDown() ? all.length - 1 : 1)) % all.length].id);
            changed();
            init();
        });
        label(x0, y + 18, com.wavesurvivor.i18n.WSLang.t("ui.maj_clic_precedent_applique_a_la_liaison"));

        // Disposition des coffres roulette et des marchands (colonne droite) : écran « 📍 Disposition »
        int cx = left + W - 150, cy = top + 70;
        label(cx, cy, t("ui.layout.section"));
        button(cx, cy + 12, 140, t("ui.layout.open"), () -> {
            java.util.List<String> names = new java.util.ArrayList<>();
            if (cd().has("merchants") && cd().get("merchants").isJsonArray()) {
                for (JsonElement e : cd().getAsJsonArray("merchants")) {
                    if (e.isJsonObject()) names.add(HordeJson.str(e.getAsJsonObject(), "name", ""));
                }
            }
            int rad = Math.max(1, HordeJson.num(z, "radius", 8));
            if (kingdom()) rad = Math.max(rad, Math.max(4, HordeJson.num(HordeJson.obj(cd(), "kingdom"), "claimRadius", 16)));
            net.minecraft.client.Minecraft.getInstance().setScreen(new LayoutPainterScreen(this, z, Math.min(32, rad), parent.chests, names, this::changed));
        });
        int placedChests = 0, placedMerchants = 0;
        for (JsonElement e : HordeJson.arr(z, "slots")) {
            if (!e.isJsonObject()) continue;
            String ty = HordeJson.str(e.getAsJsonObject(), "type", "");
            if ("chest".equals(ty)) placedChests++;
            else if ("merchant".equals(ty)) placedMerchants++;
        }
        label(cx, cy + 34, com.wavesurvivor.i18n.WSLang.t("ui.layout.summary", placedChests, placedMerchants));
        label(cx, cy + 46, HordeJson.bool(z, "autoLayout", true) ? t("ui.layout.others_auto") : t("ui.layout.others_none"));
        // 2.2 : nombre de coffres roulette posés (Faille : 0 = son réglage « coffres » par défaut)
        label(cx, cy + 62, "§7" + t("ui.layout.max_chests"));
        tip(intBox(cx + 104, cy + 58, 30, HordeJson.num(z, "maxChests", 8), v -> { z.addProperty("maxChests", Math.max(0, Math.min(24, v))); changed(); }),
                "ui.layout.max_chests_tip");
    }

    private void buildAltarDefense(int x0, int y) {
        JsonObject d = HordeJson.obj(altar, "defense");
        toggle(x0, y, 150, com.wavesurvivor.i18n.WSLang.t("ui.defense_du_monolithe"), d, "enabled", false);
        y += 22;
        flow(x0, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.pv"));
        fInt(36, HordeJson.num(d, "maxHealth", 500), v -> d.addProperty("maxHealth", Math.max(10, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.reparation"));
        fIcon(() -> HordeJson.str(d, "repairItem", "minecraft:bone_meal"), v -> d.addProperty("repairItem", v));
        fl("+");
        fInt(28, HordeJson.num(d, "repairAmount", 10), v -> d.addProperty("repairAmount", Math.max(1, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.pv"));
        y += 22;
        flow(x0, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.bonus_si"));
        fInt(26, HordeJson.num(d, "bonusThreshold", 75), v -> d.addProperty("bonusThreshold", Math.max(0, Math.min(100, v))));
        fl("% :");
        fIcon(() -> HordeJson.str(d, "bonusItem", ""), v -> d.addProperty("bonusItem", v));
        fl("×");
        fInt(24, HordeJson.num(d, "bonusCount", 1), v -> d.addProperty("bonusCount", Math.max(1, v)));
        y += 22;
        flow(x0, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.degats_des_profanateurs"));
        fDbl(32, HordeJson.dbl(d, "profanerDamageMultiplier", 0.5), v -> d.addProperty("profanerDamageMultiplier", v));
        y += 24;
        flow(x0, y);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.boutique_niveau_max"));
        fInt(22, HordeJson.num(d, "upgradeMaxLevel", 5), v -> d.addProperty("upgradeMaxLevel", Math.max(0, v)));
        fl("monnaie");
        fIcon(() -> HordeJson.str(d, "upgradeCurrency", "minecraft:emerald"), v -> d.addProperty("upgradeCurrency", v));
        y += 22;
        int col = x0 + 64;
        label(x0, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.renfort"));
        flow(col, y);
        fl("+");
        fInt(32, HordeJson.num(d, "hpPerLevel", 100), v -> d.addProperty("hpPerLevel", Math.max(0, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.pv_cout"));
        fInt(26, HordeJson.num(d, "hpCostBase", 8), v -> d.addProperty("hpCostBase", Math.max(0, v)));
        y += 18;
        label(x0, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.regeneration"));
        flow(col, y);
        fl("+");
        fDbl(32, HordeJson.dbl(d, "regenPerLevel", 1.0), v -> d.addProperty("regenPerLevel", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.pv_s_cout"));
        fInt(26, HordeJson.num(d, "regenCostBase", 10), v -> d.addProperty("regenCostBase", Math.max(0, v)));
        y += 18;
        label(x0, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.blindage"));
        flow(col, y);
        fl("-");
        fInt(32, HordeJson.num(d, "armorPerLevel", 10), v -> d.addProperty("armorPerLevel", Math.max(0, Math.min(100, v))));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.cout"));
        fInt(26, HordeJson.num(d, "armorCostBase", 12), v -> d.addProperty("armorCostBase", Math.max(0, v)));
        label(x0, y + 20, com.wavesurvivor.i18n.WSLang.t("ui.cout_du_niveau_n_cout_de_base_n"));

        // Variantes (colonne droite)
        int vx = left + W - 212, vy = top + 70;
        label(vx, vy, com.wavesurvivor.i18n.WSLang.t("ui.variantes_vide_la_horde_seule"));
        JsonArray vars = HordeJson.arr(altar, "variants");
        List<String> hordeNames = new ArrayList<>();
        for (HordeEditorPackets.Entry e : parent.entries) hordeNames.add(e.name());
        String self = HordeJson.str(horde, "hordeName", "");
        if (!hordeNames.contains(self)) hordeNames.add(0, self);
        for (int i = 0; i < Math.min(vars.size(), 6); i++) {
            final int idx = i;
            JsonObject v = at(vars, i);
            if (v == null) continue;
            int ry = vy + 12 + i * 18;
            text(vx, ry, 54, HordeJson.str(v, "label", ""), s -> v.addProperty("label", s));
            String hn = HordeJson.str(v, "horde", "");
            String shown = hn.length() > 16 ? hn.substring(0, 15) + "…" : hn;
            button(vx + 58, ry - 1, 110, "§f" + shown, () -> {
                v.addProperty("horde", cycle(hordeNames, HordeJson.str(v, "horde", ""), hasShiftDown() ? -1 : 1));
                changed();
                init();
            });
            button(vx + 170, ry - 1, 16, "§c✖", () -> { vars.remove(idx); changed(); init(); });
        }
        if (vars.size() < 6) button(vx, vy + 12 + Math.min(vars.size(), 6) * 18, 84, com.wavesurvivor.i18n.WSLang.t("ui.variante"), () -> {
            JsonObject v = new JsonObject();
            v.addProperty("label", vars.isEmpty() ? com.wavesurvivor.i18n.WSLang.t("ui.vanilla") : com.wavesurvivor.i18n.WSLang.t("ui.moddee"));
            v.addProperty("horde", HordeJson.str(horde, "hordeName", ""));
            HordeJson.arr(altar, "variants").add(v);
            changed();
            init();
        });
        label(vx, vy + 30 + Math.min(vars.size() + 1, 7) * 18, com.wavesurvivor.i18n.WSLang.t("ui.clic_sur_la_horde_suivante_maj_prec"));
    }

    // ─── Sélecteur d'item (inventaire) ───

    private void iconSlot(int x, int y, Supplier<String> id, Consumer<String> set, Runnable clear) {
        iconSlots.add(new IconSlot(x, y, id, set, clear));
    }

    private void renderIconSlots(GuiGraphics g, int mx, int my) {
        IconSlot hover = null;
        for (IconSlot s : iconSlots) {
            boolean h = mx >= s.x() && mx < s.x() + 18 && my >= s.y() && my < s.y() + 18;
            if (h) hover = s;
            g.fill(s.x(), s.y(), s.x() + 18, s.y() + 18, h ? 0xFF45455A : 0xFF2A2A30);
            g.fill(s.x(), s.y(), s.x() + 18, s.y() + 1, 0xFF555560);
            String id = s.id().get();
            if (id != null && !id.isBlank()) {
                ItemStack st = LootItems.resolve(id, 1);
                g.renderItem(st.isEmpty() ? new ItemStack(Items.BARRIER) : st, s.x() + 1, s.y() + 1);
            }
        }
        if (hover != null && picker == null) {
            String id = hover.id().get();
            List<Component> tip = new ArrayList<>();
            if (id != null && !id.isBlank()) {
                ItemStack st = LootItems.resolve(id, 1);
                if (st.isEmpty()) {
                    tip.add(Component.literal("§c" + id));
                } else {
                    tip.addAll(getTooltipFromItem(minecraft, st)); // nom + enchantements + données
                }
                int brace = id.indexOf('{');
                tip.add(Component.literal("§8" + (brace > 0 ? id.substring(0, brace) + " {…}" : id)));
            } else {
                tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.vide")));
            }
            tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.clic_choisir_dans_l_inventaire") + (hover.clear() != null ? com.wavesurvivor.i18n.WSLang.t("ui.clic_droit_vider") : "")));
            g.renderComponentTooltip(font, tip, mx, my);
        }
    }

    // ─── Onglet Pauses & Marchands ───

    /** Sous-onglet « 🕳 Brèches » (mode Kingdom) : fréquence, unités par brèche et liste des unités qui en sortent. */
    private void buildBreaches(JsonObject cd, int x0, int y) {
        JsonObject k = HordeJson.obj(cd, "kingdom");
        flow(x0, y);
        fl(t("ui.kgd.breach_every"));
        fInt(28, HordeJson.num(k, "smallBreachSeconds", 30), v -> k.addProperty("smallBreachSeconds", Math.max(0, v)));
        fl(t("ui.kgd.breach_count"));
        fInt(22, HordeJson.num(k, "smallBreachUnits", 4), v -> k.addProperty("smallBreachUnits", Math.max(1, Math.min(12, v))));
        fl(t("ui.kgd.breach_count_unit"));
        y += 22;
        JsonObject ent = at(breachUnits(), selBreach);
        if (ent == null) {
            label(x0, y + 2, breachUnits().size() == 0 ? t("ui.kgd.breach_empty") : t("ui.kgd.breach_list"));
            int ey = y + 14;
            breachList.place(x0, ey, 220, Math.max(3, (top + H - 30 - ey) / 12));
            int eb = breachList.bottom() + 4;
            button(x0, eb, 60, com.wavesurvivor.i18n.WSLang.t("ui.entite_950b"), () -> {
                JsonObject e = HordeJson.newMob();
                e.remove("base_count"); e.remove("count_increment"); e.remove("min_wave"); e.remove("max_wave");
                e.addProperty("count", 1);
                breachUnits().add(e);
                selBreach = breachUnits().size() - 1;
                changed();
                init();
            });
            button(x0 + 62, eb, 70, com.wavesurvivor.i18n.WSLang.t("ui.coller_mob"), () -> {
                JsonObject o = clipboard();
                if (!HordeJson.looksLikeMob(o)) { status = com.wavesurvivor.i18n.WSLang.t("ui.le_presse_papiers_ne_contient_pas_de_mob"); return; }
                if (!o.has("count")) o.addProperty("count", 1);
                breachUnits().add(o);
                status = "§a📥 « " + HordeJson.displayName(o) + " » " + t("ui.kgd.breach_pasted");
                changed();
                init();
            });
        } else {
            button(x0, y - 1, 80, t("ui.kgd.breach_back"), () -> { selBreach = -1; init(); });
            button(x0 + 84, y - 1, 22, "📋", () -> copyJson(ent, com.wavesurvivor.i18n.WSLang.t("ui.entite_e8cc") + HordeJson.displayName(ent) + " »"));
            button(x0 + 108, y - 1, 22, "§c🗑", () -> {
                breachUnits().remove(selBreach);
                selBreach = -1;
                changed();
                init();
            });
            buildEntityForm(ent, false, x0, y + 18);
        }
    }

    // ─── Onglet Calme › Objectifs (convoi, champion, trésor enfoui, purification) ───

    private void buildObjectives(JsonObject cd, int x0, int y) {
        JsonObject o = HordeJson.obj(HordeJson.obj(cd, "kingdom"), "calmObjectives");
        String[] subs = {"ui.obj.general", "ui.obj.convoy", "ui.obj.champion", "ui.obj.treasure", "ui.obj.purify"};
        String[] keys = {null, "convoy", "champion", "treasure", "purify"};
        int bx = x0;
        for (int i = 0; i < subs.length; i++) {
            final int s = i;
            boolean on = keys[i] == null ? HordeJson.bool(o, "enabled", true) : HordeJson.bool(HordeJson.obj(o, keys[i]), "enabled", true);
            String lbl = (objSub == i ? "§e§l" : on ? "§f" : "§8") + t(subs[i]);
            int w = Math.max(60, font.width(t(subs[i])) + 14);
            button(bx, y - 2, w, lbl, () -> { objSub = s; objDropScroll = 0; init(); });
            bx += w + 3;
        }
        y += 22;
        switch (objSub) {
            case 0 -> {
                toggle(x0, y, 170, t("ui.obj.enabled"), o, "enabled", true);
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.every"));
                fInt(22, HordeJson.num(o, "every", 1), v -> o.addProperty("every", Math.max(1, Math.min(10, v))));
                fl(t("ui.obj.every_unit"));
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.delay"));
                fInt(28, HordeJson.num(o, "delaySeconds", 15), v -> o.addProperty("delaySeconds", Math.max(0, v)));
                fl(t("ui.obj.delay_unit"));
                y += 22;
                for (String line : t("ui.obj.hint").split("\n")) { label(x0, y, line); y += 11; }
            }
            case 1 -> {
                JsonObject c = HordeJson.obj(o, "convoy");
                toggle(x0, y, 140, t("ui.obj.active"), c, "enabled", true);
                y += 20;
                objEntityRow(c, "minecraft:wandering_trader", x0, y);
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.hp"));
                fDbl(34, HordeJson.dbl(c, "health", 80), v -> c.addProperty("health", Math.max(1, v)));
                fl(t("ui.obj.speed"));
                fDbl(30, HordeJson.dbl(c, "speed", 0.2), v -> c.addProperty("speed", Math.max(0.05, Math.min(0.6, v))));
                fl(t("ui.obj.attackers"));
                fInt(22, HordeJson.num(c, "attackers", 6), v -> c.addProperty("attackers", Math.max(0, Math.min(30, v))));
                fl(t("ui.obj.seconds"));
                fInt(28, HordeJson.num(c, "seconds", 150), v -> c.addProperty("seconds", Math.max(20, v)));
                y += 20;
                objRewardRow(c, new int[]{15, 10, 10, 5, 1}, x0, y);
                y += 24;
                label(x0, y, t("ui.obj.convoy_hint"));
            }
            case 2 -> {
                JsonObject c = HordeJson.obj(o, "champion");
                toggle(x0, y, 140, t("ui.obj.active"), c, "enabled", true);
                label(x0 + 148, y + 4, t("ui.obj.name"));
                text(x0 + 180, y, 150, HordeJson.str(c, "name", ""), v -> c.addProperty("name", v));
                y += 20;
                objEntityRow(c, "minecraft:vindicator", x0, y);
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.hp"));
                fDbl(34, HordeJson.dbl(c, "health", 200), v -> c.addProperty("health", Math.max(1, v)));
                fl(t("ui.obj.damage"));
                fDbl(28, HordeJson.dbl(c, "damage", 10), v -> c.addProperty("damage", Math.max(0, v)));
                fl(t("ui.obj.guards"));
                fInt(22, HordeJson.num(c, "guards", 4), v -> c.addProperty("guards", Math.max(0, Math.min(20, v))));
                fl(t("ui.obj.seconds"));
                fInt(28, HordeJson.num(c, "seconds", 150), v -> c.addProperty("seconds", Math.max(20, v)));
                y += 20;
                objRewardRow(c, new int[]{0, 0, 0, 0, 3}, x0, y);
                y += 24;
                objDrops(c, new String[][]{{"wavesurvivor:roulette_key", "1", "1", "100"}}, x0, y);
            }
            case 3 -> {
                JsonObject c = HordeJson.obj(o, "treasure");
                toggle(x0, y, 140, t("ui.obj.active"), c, "enabled", true);
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.distance"));
                fInt(26, HordeJson.num(c, "minDistance", 28), v -> c.addProperty("minDistance", Math.max(4, v)));
                fl("–");
                fInt(26, HordeJson.num(c, "maxDistance", 55), v -> c.addProperty("maxDistance", Math.max(8, v)));
                fl(t("ui.obj.blocks"));
                fl(t("ui.obj.seconds"));
                fInt(28, HordeJson.num(c, "seconds", 150), v -> c.addProperty("seconds", Math.max(20, v)));
                y += 20;
                objRewardRow(c, new int[]{20, 0, 0, 0, 1}, x0, y);
                y += 24;
                objDrops(c, new String[][]{{"minecraft:golden_apple", "1", "2", "100"}, {"minecraft:diamond", "1", "2", "60"},
                        {"minecraft:experience_bottle", "3", "6", "100"}}, x0, y);
            }
            case 4 -> {
                JsonObject c = HordeJson.obj(o, "purify");
                toggle(x0, y, 140, t("ui.obj.active"), c, "enabled", true);
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.foyers"));
                fInt(22, HordeJson.num(c, "count", 3), v -> c.addProperty("count", Math.max(1, Math.min(8, v))));
                fl(t("ui.obj.hp"));
                fDbl(30, HordeJson.dbl(c, "health", 40), v -> c.addProperty("health", Math.max(4, v)));
                fl(t("ui.obj.seconds"));
                fInt(28, HordeJson.num(c, "seconds", 120), v -> c.addProperty("seconds", Math.max(20, v)));
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.fail"));
                fDbl(28, HordeJson.dbl(c, "failPercent", 15), v -> c.addProperty("failPercent", Math.max(0, Math.min(200, v))));
                fl("%");
                y += 20;
                flow(x0, y);
                fl(t("ui.obj.success"));
                fDbl(28, HordeJson.dbl(c, "successPercent", 10), v -> c.addProperty("successPercent", Math.max(0, Math.min(90, v))));
                fl("%");
                y += 22;
                label(x0, y, t("ui.obj.purify_hint"));
            }
            default -> {}
        }
    }

    /** Ligne « Créature » d'un objectif (texte + liste + œuf). */
    private void objEntityRow(JsonObject c, String def, int x, int y) {
        if (!c.has("entityType")) c.addProperty("entityType", def);
        label(x, y + 3, t("ui.obj.entity"));
        text(x + 52, y, 150, HordeJson.str(c, "entityType", def), v -> c.addProperty("entityType", v.trim()));
        listBtn(x + 205, y - 1, HordeJson.str(c, "entityType", def), id -> c.addProperty("entityType", id));
        eggBtn(x + 223, y - 1, id -> c.addProperty("entityType", id));
    }

    /** Récompense au trésor commun : ◆ / Bois / Pierre / Fer / Essence. */
    private void objRewardRow(JsonObject c, int[] def, int x, int y) {
        JsonObject r = HordeJson.obj(c, "reward");
        String[] k = {"money", "wood", "stone", "iron", "essence"};
        String[] lbl = {"§e◆", "§6" + t("obj.res.wood"), "§7" + t("obj.res.stone"), "§f" + t("obj.res.iron"), "§d" + t("obj.res.essence")};
        for (int i = 0; i < k.length; i++) if (!r.has(k[i])) r.addProperty(k[i], def[i]);
        flow(x, y);
        fl(t("ui.obj.reward"));
        for (int i = 0; i < k.length; i++) {
            final String key = k[i];
            fl(lbl[i]);
            fInt(24, HordeJson.num(r, key, def[i]), v -> r.addProperty(key, Math.max(0, v)));
        }
    }

    /** Butin personnalisable d'un objectif (prérempli avec le butin par défaut). */
    private void objDrops(JsonObject c, String[][] defaults, int x, int y) {
        if (!c.has("drops")) {
            JsonArray a = new JsonArray();
            for (String[] d : defaults) {
                JsonObject e = new JsonObject();
                e.addProperty("item", d[0]);
                e.addProperty("minQty", Integer.parseInt(d[1]));
                e.addProperty("maxQty", Integer.parseInt(d[2]));
                e.addProperty("chance", Double.parseDouble(d[3]));
                a.add(e);
            }
            c.add("drops", a);
        }
        JsonArray drops = HordeJson.arr(c, "drops");
        label(x, y + 3, t("ui.obj.drops"));
        button(x + 60, y - 1, 54, com.wavesurvivor.i18n.WSLang.t("ui.butin"), () -> openPicker(t("ui.obj.drops"), id -> {
            JsonObject d = new JsonObject();
            d.addProperty("item", id);
            d.addProperty("minQty", 1);
            d.addProperty("maxQty", 1);
            d.addProperty("chance", 100);
            HordeJson.arr(c, "drops").add(d);
            objDropScroll = Math.max(0, HordeJson.arr(c, "drops").size() - 1);
            changed();
            init();
        }));
        label(x + 120, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.min_max"));
        int ry0 = y + 18;
        int rows = Math.max(1, (top + H - 8 - ry0) / 18);
        objDropScroll = Math.max(0, Math.min(objDropScroll, Math.max(0, drops.size() - rows)));
        for (int i = 0; i < rows && i + objDropScroll < drops.size(); i++) {
            final int idx = i + objDropScroll;
            JsonObject d = at(drops, idx);
            if (d == null) continue;
            int ry = ry0 + i * 18;
            iconSlot(x, ry - 2, () -> HordeJson.str(d, "item", ""), v -> d.addProperty("item", v), null);
            intBox(x + 24, ry, 24, HordeJson.num(d, "minQty", 1), v -> d.addProperty("minQty", Math.max(0, v)));
            intBox(x + 54, ry, 24, HordeJson.num(d, "maxQty", 1), v -> d.addProperty("maxQty", Math.max(0, v)));
            dblBox(x + 84, ry, 30, HordeJson.dbl(d, "chance", 100), v -> d.addProperty("chance", Math.max(0, Math.min(100, v))));
            button(x + 120, ry - 1, 16, "§c✖", () -> { drops.remove(idx); changed(); init(); });
        }
        if (drops.isEmpty()) label(x, ry0 + 3, t("ui.obj.no_drops"));
        if (drops.size() > rows) {
            button(x + 142, ry0 - 1, 16, "▲", () -> { objDropScroll--; init(); }).active = objDropScroll > 0;
            button(x + 142, ry0 + (rows - 1) * 18 - 1, 16, "▼", () -> { objDropScroll++; init(); }).active = objDropScroll + rows < drops.size();
        }
    }

    /** Un marchand change de nom : ses emplacements de la Disposition (onglet Autel) le suivent. */
    private void renameMerchantSlots(String oldName, String newName) {
        if (altar == null || oldName == null || oldName.equals(newName)) return;
        JsonObject z = altar.has("zone") && altar.get("zone").isJsonObject() ? altar.getAsJsonObject("zone") : null;
        if (z == null || !z.has("slots") || !z.get("slots").isJsonArray()) return;
        for (JsonElement e : z.getAsJsonArray("slots")) {
            if (!e.isJsonObject()) continue;
            JsonObject s = e.getAsJsonObject();
            if ("merchant".equals(HordeJson.str(s, "type", "")) && oldName.equalsIgnoreCase(HordeJson.str(s, "name", ""))) {
                s.addProperty("name", newName);
            }
        }
    }

    private void buildMerchants() {
        JsonObject cd = cd();
        int x0 = listX(), y = top + 46;
        // Mode Kingdom : 2 sous-onglets (Marchands / Brèches)
        if (kingdom()) {
            button(x0, y - 2, 110, (calmSub == 0 ? "§e§l" : "§7") + t("ui.kgd.sub_merchants"), () -> { calmSub = 0; init(); });
            button(x0 + 114, y - 2, 110, (calmSub == 1 ? "§e§l" : "§7") + t("ui.kgd.sub_breaches"), () -> { calmSub = 1; selBreach = -1; init(); });
            button(x0 + 228, y - 2, 110, (calmSub == 2 ? "§e§l" : "§7") + t("ui.obj.sub"), () -> { calmSub = 2; objDropScroll = 0; init(); });
            y += 24;
            if (calmSub == 1) {
                buildBreaches(cd, x0, y);
                return;
            }
            if (calmSub == 2) {
                buildObjectives(cd, x0, y);
                return;
            }
        }
        // Pauses
        if (kingdom()) label(x0, y + 4, com.wavesurvivor.i18n.WSLang.t("ui.kgd.calm_hint"));
        else toggle(x0, y, 120, com.wavesurvivor.i18n.WSLang.t("ui.pauses"), cd, "useWavePauses", false);
        JsonArray ps = pauses();
        int px = x0 + 126;
        for (int i = 0; i < (kingdom() ? 0 : Math.min(ps.size(), 2)); i++) {
            JsonObject p = at(ps, i);
            if (p == null) continue;
            final int idx = i;
            flow(px, y + i * 18 + 1);
            fl(com.wavesurvivor.i18n.WSLang.t("ui.toutes_les"));
            fInt(24, HordeJson.num(p, "interval", 3), v -> p.addProperty("interval", Math.max(1, v)));
            fl(com.wavesurvivor.i18n.WSLang.t("ui.vagues_pause_de"));
            fInt(34, HordeJson.num(p, "pauseDuration", 60), v -> p.addProperty("pauseDuration", Math.max(1, v)));
            fl("s");
            fBtn(16, "§c✖", () -> { ps.remove(idx); changed(); init(); });
            if (i == ps.size() - 1 && ps.size() < 2) {
                fBtn(60, com.wavesurvivor.i18n.WSLang.t("ui.pause"), () -> {
                    JsonObject np = new JsonObject();
                    np.addProperty("interval", 3);
                    np.addProperty("pauseDuration", 60);
                    pauses().add(np);
                    changed();
                    init();
                });
            }
        }
        if (ps.isEmpty() && !kingdom()) {
            button(px, y, 60, com.wavesurvivor.i18n.WSLang.t("ui.pause"), () -> {
                JsonObject p = new JsonObject();
                p.addProperty("interval", 3);
                p.addProperty("pauseDuration", 60);
                pauses().add(p);
                changed();
                init();
            });
        }
        y += 40;

        // Marchands
        toggle(x0, y, 134, com.wavesurvivor.i18n.WSLang.t("ui.marchands"), cd, "useMerchants", false);
        int ly = y + 20;
        merchantList.place(x0, ly, 134, rowsFrom(ly));
        int by = merchantList.bottom() + 4;
        JsonObject m = at(merchants(), selMerchant);
        button(x0, by, 22, "§a+", () -> {
            JsonObject nm = new JsonObject();
            nm.addProperty("name", com.wavesurvivor.i18n.WSLang.t("ui.marchand"));
            nm.addProperty("entityType", "minecraft:villager");
            nm.addProperty("profession", "cleric");
            JsonObject off = new JsonObject();
            off.addProperty("x", 3); off.addProperty("y", 0); off.addProperty("z", 2);
            nm.add("offset", off);
            nm.addProperty("spawnChance", 1.0);
            nm.add("trades", new JsonArray());
            merchants().add(nm);
            selMerchant = merchants().size() - 1;
            changed();
            init();
        });
        button(x0 + 24, by, 22, "📋", () -> { if (m != null) copyJson(m, com.wavesurvivor.i18n.WSLang.t("ui.marchand_781a") + HordeJson.str(m, "name", "") + " »"); }).active = m != null;
        button(x0 + 48, by, 22, "📥", () -> {
            JsonObject o = clipboard();
            if (o == null || !o.has("trades") || o.has("type")) { status = com.wavesurvivor.i18n.WSLang.t("ui.le_presse_papiers_ne_contient_pas_de_mar"); return; }
            merchants().add(o);
            selMerchant = merchants().size() - 1;
            status = com.wavesurvivor.i18n.WSLang.t("ui.marchand_5f27") + HordeJson.str(o, "name", "") + com.wavesurvivor.i18n.WSLang.t("ui.colle");
            changed();
            init();
        });
        button(x0 + 72, by, 22, "§c🗑", () -> {
            if (m == null) return;
            merchants().remove(selMerchant);
            selMerchant = Math.min(selMerchant, merchants().size() - 1);
            changed();
            init();
        }).active = m != null;

        if (m == null) {
            label(detailX(), ly + 20, com.wavesurvivor.i18n.WSLang.t("ui.selectionne_un_marchand_ou_crees_en_un"));
            label(detailX(), ly + 32, com.wavesurvivor.i18n.WSLang.t("ui.il_apparait_entre_les_vagues_pres_du_poi"));
            return;
        }
        int x = detailX(), fy = ly;
        flow(x, fy);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.nom"));
        fText(120, HordeJson.str(m, "name", ""), v -> {
            String old = HordeJson.str(m, "name", "");
            m.addProperty("name", v);
            renameMerchantSlots(old, v); // la Disposition suit le marchand renommé
        });
        fl(com.wavesurvivor.i18n.WSLang.t("ui.metier"));
        fText(70, HordeJson.str(m, "profession", "none"), v -> m.addProperty("profession", v.trim()));
        fx -= 4;
        fBtn(14, "▶", () -> {
            m.addProperty("profession", cycle(List.of(PROFESSIONS), HordeJson.str(m, "profession", "none"), 1));
            changed();
            init();
        });
        fy += 18;
        JsonObject off = HordeJson.obj(m, "offset");
        flow(x, fy);
        fl(com.wavesurvivor.i18n.WSLang.t("ui.position_x_y_z"));
        fInt(24, HordeJson.num(off, "x", 0), v -> off.addProperty("x", v));
        fx -= 4;
        fInt(24, HordeJson.num(off, "y", 0), v -> off.addProperty("y", v));
        fx -= 4;
        fInt(24, HordeJson.num(off, "z", 0), v -> off.addProperty("z", v));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.chance"));
        fInt(28, (int) Math.round(HordeJson.dbl(m, "spawnChance", 1.0) * 100),
                v -> m.addProperty("spawnChance", Math.max(0, Math.min(100, v)) / 100.0));
        fl("%");
        fl(com.wavesurvivor.i18n.WSLang.t("ui.duree"));
        fInt(28, HordeJson.num(m, "duration", 0), v -> m.addProperty("duration", Math.max(0, v)));
        fl("s");
        fy += 18;
        label(x, fy + 2, com.wavesurvivor.i18n.WSLang.t("ui.position_par_rapport_au_point_de_horde_d"));
        fy += 14;
        buildTrades(HordeJson.arr(m, "trades"), x, fy);
    }

    /** Liste d'échanges (marchands et marchand du chaos) : [in1]×n + [in2]×n → [out]×n  max n  ✖ */
    private void buildTrades(JsonArray trades, int x, int y) {
        label(x, y + 3, com.wavesurvivor.i18n.WSLang.t("ui.echanges_clic_sur_une_case_choisir_l_obj"));
        button(x + 250, y, 64, com.wavesurvivor.i18n.WSLang.t("ui.echange"), () -> {
            JsonObject t = new JsonObject();
            t.addProperty("input1", "minecraft:emerald");
            t.addProperty("input1Count", 1);
            t.addProperty("input2", "");
            t.addProperty("input2Count", 0);
            t.addProperty("output", "minecraft:bread");
            t.addProperty("outputCount", 1);
            t.addProperty("maxUses", 12);
            trades.add(t);
            tradeScroll = Math.max(0, trades.size() - 1);
            changed();
            init();
        });
        int ry0 = y + 20;
        int rows = Math.max(1, (top + H - 8 - ry0) / 20);
        tradeScroll = Math.max(0, Math.min(tradeScroll, Math.max(0, trades.size() - rows)));
        for (int i = 0; i < rows && i + tradeScroll < trades.size(); i++) {
            final int idx = i + tradeScroll;
            JsonObject t = at(trades, idx);
            if (t == null) continue;
            int ry = ry0 + i * 20;
            iconSlot(x, ry, () -> HordeJson.str(t, "input1", ""), v -> t.addProperty("input1", v), null);
            intBox(x + 20, ry + 2, 20, HordeJson.num(t, "input1Count", 1), v -> t.addProperty("input1Count", Math.max(1, v)));
            label(x + 43, ry + 5, "+");
            iconSlot(x + 50, ry, () -> HordeJson.str(t, "input2", ""), v -> {
                t.addProperty("input2", v);
                if (HordeJson.num(t, "input2Count", 0) <= 0) t.addProperty("input2Count", 1);
            }, () -> { t.addProperty("input2", ""); t.addProperty("input2Count", 0); });
            intBox(x + 70, ry + 2, 20, HordeJson.num(t, "input2Count", 0), v -> t.addProperty("input2Count", Math.max(0, v)));
            label(x + 93, ry + 5, "→");
            iconSlot(x + 102, ry, () -> HordeJson.str(t, "output", ""), v -> t.addProperty("output", v), null);
            intBox(x + 122, ry + 2, 20, HordeJson.num(t, "outputCount", 1), v -> t.addProperty("outputCount", Math.max(1, v)));
            label(x + 146, ry + 5, "§8max");
            intBox(x + 166, ry + 2, 22, HordeJson.num(t, "maxUses", 12), v -> t.addProperty("maxUses", Math.max(1, v)));
            button(x + 192, ry + 1, 16, "§c✖", () -> { trades.remove(idx); changed(); init(); });
        }
        if (trades.isEmpty()) label(x, ry0 + 4, com.wavesurvivor.i18n.WSLang.t("ui.aucun_echange"));
        if (trades.size() > rows) {
            button(x + 212, ry0, 14, "▲", () -> { tradeScroll--; init(); }).active = tradeScroll > 0;
            button(x + 212, ry0 + (rows - 1) * 20, 14, "▼", () -> { tradeScroll++; init(); }).active = tradeScroll + rows < trades.size();
        }
    }

    // ─── Onglet Chaos ───

    private void buildChaos() {
        JsonObject cd = cd();
        int x0 = listX(), y = top + 46;
        toggle(x0, y, 134, com.wavesurvivor.i18n.WSLang.t("ui.chaos"), cd, "chaosEnabled", false);
        // Placement « au fil » : les champs suivent la largeur réelle du texte (pas de chevauchement, FR comme EN)
        flow(detailX(), y + 1);
        fl(kt("ui.un_evenement_toutes_les", "ui.kgd.chaos_every"));
        fInt(30, HordeJson.num(cd, "chaosMinInterval", 60), v -> cd.addProperty("chaosMinInterval", Math.max(1, v)));
        fl(com.wavesurvivor.i18n.WSLang.t("ui.chaos_to"));
        fInt(30, HordeJson.num(cd, "chaosMaxInterval", 120), v -> cd.addProperty("chaosMaxInterval", Math.max(1, v)));
        fl("s");

        int ly = y + 22;
        chaosList.place(x0, ly, 134, rowsFrom(ly));
        int by = chaosList.bottom() + 4;
        JsonObject ev = at(chaosEvents(), selChaos);
        button(x0, by, 22, "§a+", () -> {
            JsonObject e = new JsonObject();
            e.addProperty("type", "spawn");
            e.addProperty("message", com.wavesurvivor.i18n.WSLang.t("ui.une_menace_apparait"));
            e.addProperty("sound", "minecraft:entity.lightning_bolt.thunder");
            e.addProperty("entityType", "minecraft:ravager");
            e.addProperty("isCustomEntity", false);
            e.addProperty("count", 1);
            chaosEvents().add(e);
            selChaos = chaosEvents().size() - 1;
            changed();
            init();
        });
        button(x0 + 24, by, 22, "📋", () -> { if (ev != null) copyJson(ev, com.wavesurvivor.i18n.WSLang.t("ui.evenement")); }).active = ev != null;
        button(x0 + 48, by, 22, "📥", () -> {
            JsonObject o = clipboard();
            if (o == null || !o.has("type")) { status = com.wavesurvivor.i18n.WSLang.t("ui.le_presse_papiers_ne_contient_pas_d_even"); return; }
            chaosEvents().add(o);
            selChaos = chaosEvents().size() - 1;
            status = com.wavesurvivor.i18n.WSLang.t("ui.evenement_colle");
            changed();
            init();
        });
        button(x0 + 72, by, 22, "§c🗑", () -> {
            if (ev == null) return;
            chaosEvents().remove(selChaos);
            selChaos = Math.min(selChaos, chaosEvents().size() - 1);
            changed();
            init();
        }).active = ev != null;

        if (ev == null) {
            label(detailX(), ly + 20, com.wavesurvivor.i18n.WSLang.t("ui.selectionne_un_evenement_ou_crees_en_un"));
            label(detailX(), ly + 32, com.wavesurvivor.i18n.WSLang.t("ui.apparition_marchand_mystere_eclairs_sur"));
            return;
        }
        int x = detailX(), fy = ly;
        String type = HordeJson.str(ev, "type", "spawn");
        label(x, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.type_a1fa"));
        button(x + 30, fy - 1, 110, switch (type) {
            case "merchant" -> com.wavesurvivor.i18n.WSLang.t("§a🛒 Marchand mystère");
            case "lightning" -> com.wavesurvivor.i18n.WSLang.t("§e⚡ Éclairs");
            case "spawn" -> com.wavesurvivor.i18n.WSLang.t("§c☠ Apparition");
            case "totem" -> com.wavesurvivor.i18n.WSLang.t("§6⚜ Totems");
            case "gisement" -> com.wavesurvivor.i18n.WSLang.t("§e⛏ Gisement");
            case "arbre" -> com.wavesurvivor.i18n.WSLang.t("chaos.type.arbre");
            case "tempete" -> com.wavesurvivor.i18n.WSLang.t("chaos.type.tempete");
            case "seisme" -> com.wavesurvivor.i18n.WSLang.t("chaos.type.seisme");
            case "sables_mouvants", "soleil", "nuee", "mirage", "crue" -> com.wavesurvivor.i18n.WSLang.t("chaos.type." + type);
            default -> "§8" + type + com.wavesurvivor.i18n.WSLang.t("ui.non_gere");
        }, () -> {
            String next = cycle(List.of(CHAOS_TYPES), HordeJson.str(ev, "type", "spawn"), 1);
            ev.addProperty("type", next);
            // Passage en Tempête : rayon large par défaut (celui du totem est trop petit)
            if (("tempete".equals(next) || "seisme".equals(next)) && HordeJson.dbl(ev, "radius", 8) <= 8) ev.addProperty("radius", 40);
            // Événements du désert : valeurs de départ raisonnables
            if ("sables_mouvants".equals(next) && HordeJson.dbl(ev, "radius", 8) > 12) ev.addProperty("radius", 5);
            if ("nuee".equals(next) && HordeJson.str(ev, "entityType", "").isBlank()) ev.addProperty("entityType", "scarabee");
            if (("nuee".equals(next) || "mirage".equals(next)) && HordeJson.num(ev, "count", 1) < 3) ev.addProperty("count", 8);
            // Passage en Arbre : blocs et butin par défaut (chêne) si rien de personnalisé
            if ("arbre".equals(next)) {
                JsonArray bl = HordeJson.arr(ev, "blocks");
                if (bl.isEmpty() || (bl.size() == 2 && "minecraft:iron_ore".equals(bl.get(0).getAsString()))) {
                    JsonArray nb = new JsonArray();
                    nb.add("minecraft:oak_log");
                    nb.add("minecraft:oak_leaves");
                    ev.add("blocks", nb);
                }
                if (HordeJson.arr(ev, "drops").isEmpty()) {
                    JsonObject d = new JsonObject();
                    d.addProperty("item", "minecraft:oak_log");
                    d.addProperty("minQty", 2);
                    d.addProperty("maxQty", 4);
                    d.addProperty("chance", 100);
                    HordeJson.arr(ev, "drops").add(d);
                }
                if (!ev.has("minTier")) ev.addProperty("minTier", 0);
            }
            changed();
            init();
        });
        // 2.1 — Déclencheur : minuteur du Chaos (hasard), minuteur perso, par Calme, par Assaut / vague ; quantité
        flow(x + 146, fy);
        String trig = HordeJson.str(ev, "trigger", "");
        String[] TRIGS = {"", "timer", "calm", "assault"};
        int ti = Math.max(0, java.util.Arrays.asList(TRIGS).indexOf(trig.toLowerCase(java.util.Locale.ROOT)));
        Button tb = fBtn(104, t("ui.chaos.trig." + (ti == 0 ? "chaos" : TRIGS[ti])), () -> {
            ev.addProperty("trigger", TRIGS[(java.util.Arrays.asList(TRIGS).indexOf(HordeJson.str(ev, "trigger", "").toLowerCase(java.util.Locale.ROOT)) + 1 + TRIGS.length) % TRIGS.length]);
            changed();
            init();
        });
        tb.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(t("ui.chaos.trig.tip"))));
        if (ti == 1) {
            fInt(24, HordeJson.num(ev, "trigMin", 30), v -> ev.addProperty("trigMin", Math.max(5, Math.min(3600, v))));
            fl("–");
            fInt(24, HordeJson.num(ev, "trigMax", 60), v -> ev.addProperty("trigMax", Math.max(5, Math.min(3600, v))));
            fl("s");
        } else if (ti >= 2) {
            fl(t("ui.chaos.trig.every"));
            fInt(20, HordeJson.num(ev, "trigEvery", 1), v -> ev.addProperty("trigEvery", Math.max(1, Math.min(20, v))));
        }
        if (ti >= 1) {
            fl("×");
            fInt(20, HordeJson.num(ev, "trigCount", 1), v -> ev.addProperty("trigCount", Math.max(1, Math.min(10, v))));
        }
        fy += 18;
        label(x, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.message"));
        text(x + 44, fy, 212, HordeJson.str(ev, "message", ""), v -> ev.addProperty("message", v));
        fy += 18;
        label(x, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.son"));
        text(x + 44, fy, 212, HordeJson.str(ev, "sound", ""), v -> ev.addProperty("sound", v.trim()));
        fy += 20;
        switch (type) {
            case "spawn" -> {
                label(x, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.entite"));
                text(x + 44, fy, 96, HordeJson.str(ev, "entityType", ""), v -> {
                    ev.addProperty("entityType", v.trim());
                    ev.addProperty("isCustomEntity", customEntities.contains(v.trim()));
                });
                listBtn(x + 143, fy - 1, HordeJson.str(ev, "entityType", ""), id -> {
                    ev.addProperty("entityType", id);
                    ev.addProperty("isCustomEntity", customEntities.contains(id));
                });
                eggBtn(x + 161, fy - 1, id -> { ev.addProperty("entityType", id); ev.addProperty("isCustomEntity", false); });
                button(x + 188, fy - 1, 16, "◀", () -> setChaosEntity(ev, -1));
                button(x + 206, fy - 1, 16, "▶", () -> setChaosEntity(ev, 1));
                label(x + 226, fy + 3, "×");
                intBox(x + 234, fy, 22, HordeJson.num(ev, "count", 1), v -> ev.addProperty("count", Math.max(1, v)));
                fy += 18;
                label(x, fy + 3, HordeJson.bool(ev, "isCustomEntity", false) ? com.wavesurvivor.i18n.WSLang.t("ui.entite_custom") : com.wavesurvivor.i18n.WSLang.t("ui.mob_vanilla"));
            }
            case "lightning" -> {
                label(x, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.degats_3efd"));
                intBox(x + 44, fy, 26, HordeJson.num(ev, "damage", 5), v -> ev.addProperty("damage", Math.max(0, v)));
                label(x + 76, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.par_joueur_touche"));
            }
            case "merchant" -> {
                label(x, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.duree"));
                intBox(x + 44, fy, 30, HordeJson.num(ev, "lifetime", 60), v -> ev.addProperty("lifetime", Math.max(10, v)));
                label(x + 78, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.s_avant_de_disparaitre"));
                fy += 18;
                buildTrades(HordeJson.arr(ev, "trades"), x, fy);
            }
            case "tempete" -> buildStormForm(ev, x, fy);
            case "seisme" -> buildQuakeForm(ev, x, fy);
            case "sables_mouvants", "soleil", "nuee", "mirage", "crue" -> buildDesertForm(ev, type, x, fy);
            case "totem" -> {
                String aura = HordeJson.str(ev, "aura", "fureur");
                flow(x, fy);
                fl(com.wavesurvivor.i18n.WSLang.t("ui.aura"));
                fBtn(110, switch (aura) {
                    case "soin" -> com.wavesurvivor.i18n.WSLang.t("§a✚ Régénération");
                    case "malediction" -> com.wavesurvivor.i18n.WSLang.t("§5☠ Malédiction");
                    case "invocation" -> com.wavesurvivor.i18n.WSLang.t("§6✦ Invocation");
                    default -> com.wavesurvivor.i18n.WSLang.t("ui.fureur");
                }, () -> {
                    ev.addProperty("aura", cycle(List.of(TOTEM_AURAS), HordeJson.str(ev, "aura", "fureur"), 1));
                    changed();
                    init();
                });
                fl(com.wavesurvivor.i18n.WSLang.t("ui.nombre"));
                fInt(22, HordeJson.num(ev, "count", 1), v -> ev.addProperty("count", Math.max(1, Math.min(6, v))));
                fy += 18;
                flow(x, fy);
                fl(com.wavesurvivor.i18n.WSLang.t("ui.pv"));
                fInt(30, (int) HordeJson.dbl(ev, "totemHealth", 40), v -> ev.addProperty("totemHealth", Math.max(5, v)));
                fl(com.wavesurvivor.i18n.WSLang.t("ui.rayon"));
                fInt(24, (int) HordeJson.dbl(ev, "radius", 8), v -> ev.addProperty("radius", Math.max(2, v)));
                fl(com.wavesurvivor.i18n.WSLang.t("ui.duree"));
                fInt(30, HordeJson.num(ev, "lifetime", 60), v -> ev.addProperty("lifetime", Math.max(10, v)));
                fl("s");
                fy += 18;
                flow(x, fy);
                fl(com.wavesurvivor.i18n.WSLang.t("ui.recompense"));
                fIcon(() -> HordeJson.str(ev, "rewardItem", "minecraft:emerald"), v -> ev.addProperty("rewardItem", v));
                fl("×");
                fInt(22, HordeJson.num(ev, "rewardCount", 3), v -> ev.addProperty("rewardCount", Math.max(0, v)));
                fl(com.wavesurvivor.i18n.WSLang.t("ui.tete"));
                iconSlot(fx, fy - 2, () -> HordeJson.str(ev, "headItem", ""), v -> ev.addProperty("headItem", v),
                        () -> ev.addProperty("headItem", ""));
                fx += 24;
                fl(com.wavesurvivor.i18n.WSLang.t("ui.vide_tete_du_role"));
                fy += 20;
                if ("invocation".equals(aura)) {
                    flow(x, fy);
                    fl(com.wavesurvivor.i18n.WSLang.t("ui.invoque"));
                    fText(78, HordeJson.str(ev, "entityType", "minecraft:zombie"), v -> ev.addProperty("entityType", v.trim()));
                    fBtn(16, "§e▼", () -> openEntityPicker(HordeJson.str(ev, "entityType", ""), id -> ev.addProperty("entityType", id)));
                    fBtn(24, t("ui.egg.btn"), () -> openEggPicker(id -> ev.addProperty("entityType", id), false));
                    fx -= 4;
                    fBtn(14, "▶", () -> {
                        ev.addProperty("entityType", cycle(allTypes, HordeJson.str(ev, "entityType", "minecraft:zombie"), 1));
                        changed();
                        init();
                    });
                    fl("×");
                    fInt(20, HordeJson.num(ev, "summonCount", 2), v -> ev.addProperty("summonCount", Math.max(1, v)));
                    fl(com.wavesurvivor.i18n.WSLang.t("ui.toutes_les_c0b6"));
                    fInt(24, HordeJson.num(ev, "summonInterval", 10), v -> ev.addProperty("summonInterval", Math.max(2, v)));
                    fl(com.wavesurvivor.i18n.WSLang.t("ui.s_max"));
                    fInt(20, HordeJson.num(ev, "summonMax", 6), v -> ev.addProperty("summonMax", Math.max(1, v)));
                    fy += 18;
                }
                if ("soin".equals(aura)) {
                    flow(x, fy);
                    fl(com.wavesurvivor.i18n.WSLang.t("ui.soin_des_monstres"));
                    fDbl(30, HordeJson.dbl(ev, "healPerSecond", 2), v -> ev.addProperty("healPerSecond", Math.max(0, v)));
                    fl(com.wavesurvivor.i18n.WSLang.t("ui.pv_s"));
                    fy += 18;
                }
                // ── Effets de l'aura ──
                JsonArray fxs = HordeJson.arr(ev, "effects");
                label(x, fy + 3, fxs.isEmpty() ? com.wavesurvivor.i18n.WSLang.t("ui.effets_vide_effets_par_defaut") : com.wavesurvivor.i18n.WSLang.t("ui.effets_effet_niveau_cible"));
                button(x + 190, fy - 1, 58, com.wavesurvivor.i18n.WSLang.t("ui.effet"), () -> {
                    JsonArray list = HordeJson.arr(ev, "effects");
                    if (list.isEmpty()) { // on part des effets par défaut pour les modifier
                        for (var d : com.wavesurvivor.horde.chaos.TotemAuraManager.defaults(HordeJson.str(ev, "aura", "fureur"))) {
                            JsonObject o = new JsonObject();
                            o.addProperty("effect", d.effect);
                            o.addProperty("level", d.level);
                            o.addProperty("target", d.target);
                            list.add(o);
                        }
                    }
                    JsonObject o = new JsonObject();
                    o.addProperty("effect", "minecraft:blindness");
                    o.addProperty("level", 1);
                    o.addProperty("target", "joueurs");
                    list.add(o);
                    totemFxScroll = Math.max(0, list.size() - 1);
                    changed();
                    init();
                });
                int fy0 = fy + 18;
                int frows = Math.max(1, (top + H - 8 - fy0) / 18);
                totemFxScroll = Math.max(0, Math.min(totemFxScroll, Math.max(0, fxs.size() - frows)));
                for (int i = 0; i < frows && i + totemFxScroll < fxs.size(); i++) {
                    final int idx = i + totemFxScroll;
                    JsonObject o = at(fxs, idx);
                    if (o == null) continue;
                    int ry = fy0 + i * 18;
                    text(x, ry, 118, HordeJson.str(o, "effect", ""), v -> o.addProperty("effect", v.trim()));
                    button(x + 120, ry - 1, 14, "◀", () -> { o.addProperty("effect", cycle(List.of(EFFECTS), HordeJson.str(o, "effect", ""), -1)); changed(); init(); });
                    button(x + 136, ry - 1, 14, "▶", () -> { o.addProperty("effect", cycle(List.of(EFFECTS), HordeJson.str(o, "effect", ""), 1)); changed(); init(); });
                    label(x + 154, ry + 3, com.wavesurvivor.i18n.WSLang.t("ui.niv_2bc6"));
                    intBox(x + 176, ry, 20, HordeJson.num(o, "level", 1), v -> o.addProperty("level", Math.max(1, Math.min(10, v))));
                    boolean onPlayers = !"monstres".equalsIgnoreCase(HordeJson.str(o, "target", "joueurs"));
                    button(x + 200, ry - 1, 62, onPlayers ? com.wavesurvivor.i18n.WSLang.t("ui.joueurs") : com.wavesurvivor.i18n.WSLang.t("ui.monstres_70a5"), () -> {
                        o.addProperty("target", "monstres".equalsIgnoreCase(HordeJson.str(o, "target", "joueurs")) ? "joueurs" : "monstres");
                        changed();
                        init();
                    });
                    button(x + 264, ry - 1, 16, "§c✖", () -> { fxs.remove(idx); changed(); init(); });
                }
                if (fxs.isEmpty()) {
                    StringBuilder sb = new StringBuilder(com.wavesurvivor.i18n.WSLang.t("ui.par_defaut"));
                    var defs = com.wavesurvivor.horde.chaos.TotemAuraManager.defaults(aura);
                    if (defs.isEmpty()) sb.append(com.wavesurvivor.i18n.WSLang.t("ui.aucun_effet")).append("soin".equals(aura) ? com.wavesurvivor.i18n.WSLang.t("ui.soin_seul") : com.wavesurvivor.i18n.WSLang.t("ui.invocation_seule")).append(")");
                    for (int i = 0; i < defs.size(); i++) {
                        var d = defs.get(i);
                        if (i > 0) sb.append(", ");
                        sb.append(d.effect.replace("minecraft:", "")).append(" ").append(d.level).append(" (").append(d.target).append(")");
                    }
                    label(x, fy0 + 3, sb.toString());
                }
                if (fxs.size() > frows) {
                    button(x + 284, fy0 - 1, 14, "▲", () -> { totemFxScroll--; init(); }).active = totemFxScroll > 0;
                    button(x + 284, fy0 + Math.max(0, frows - 1) * 18 - 1 + (frows < 2 ? 16 : 0), 14, "▼", () -> { totemFxScroll++; init(); })
                            .active = totemFxScroll + frows < fxs.size();
                }
            }
            case "gisement", "arbre" -> {
                boolean treeEv = "arbre".equals(type);
                if (treeEv) {
                    // Arbre : tronc et feuillage séparés, plusieurs blocs chacun (mélangés sur l'arbre) — clic droit : retirer
                    JsonArray old = HordeJson.arr(ev, "blocks");
                    JsonArray tr = HordeJson.arr(ev, "trunkBlocks"), lf = HordeJson.arr(ev, "leafBlocks");
                    if (tr.isEmpty()) tr.add(old.size() > 0 ? old.get(0).getAsString() : "minecraft:oak_log");
                    if (lf.isEmpty()) lf.add(old.size() > 1 ? old.get(1).getAsString() : "minecraft:oak_leaves");
                    treeBlockRow(ev, "trunkBlocks", "ui.tronc", x, fy, 1);
                    treeBlockRow(ev, "leafBlocks", "ui.feuillage", x + 146, fy, 1);
                    fy += 22;
                    // Fruits lumineux (shroomlight par défaut ; tous retirés = arbre sans fruits)
                    if (!ev.has("fruitBlocks")) HordeJson.arr(ev, "fruitBlocks").add("minecraft:shroomlight");
                    treeBlockRow(ev, "fruitBlocks", "ui.fruits", x, fy, 0);
                    fy += 22;
                } else {
                // Blocs visuels (clic droit : retirer)
                label(x, fy + 4, com.wavesurvivor.i18n.WSLang.t("ui.blocs"));
                JsonArray bl = HordeJson.arr(ev, "blocks");
                if (bl.isEmpty()) { bl.add("minecraft:iron_ore"); bl.add("minecraft:stone"); }
                for (int i = 0; i < Math.min(bl.size(), 5); i++) {
                    final int idx = i;
                    iconSlot(x + 34 + i * 22, fy - 1, () -> bl.get(idx).getAsString(), v -> bl.set(idx, new com.google.gson.JsonPrimitive(v)),
                            () -> { if (bl.size() > 1) bl.remove(idx); });
                }
                if (bl.size() < 5) button(x + 34 + Math.min(bl.size(), 5) * 22, fy, 16, "§a+", () -> openPicker(com.wavesurvivor.i18n.WSLang.t("ui.bloc_du_gisement"), id -> {
                    HordeJson.arr(ev, "blocks").add(id);
                    changed();
                    init();
                }));
                fy += 22;
                }
                flow(x, fy);
                fl(com.wavesurvivor.i18n.WSLang.t("ui.solidite"));
                fInt(24, HordeJson.num(ev, "hits", 8), v -> ev.addProperty("hits", Math.max(1, v)));
                fl(com.wavesurvivor.i18n.WSLang.t(treeEv ? "ui.hache" : "ui.pioche"));
                int tier = Math.max(0, Math.min(4, HordeJson.num(ev, "minTier", 1)));
                fBtn(64, "§f" + PICKAXE_TIERS[tier], () -> {
                    ev.addProperty("minTier", (Math.max(0, Math.min(4, HordeJson.num(ev, "minTier", 1))) + 1) % 5);
                    changed();
                    init();
                });
                fl(com.wavesurvivor.i18n.WSLang.t("ui.nombre"));
                fInt(20, HordeJson.num(ev, "count", 1), v -> ev.addProperty("count", Math.max(1, Math.min(5, v))));
                fy += 18;
                flow(x, fy);
                fl(com.wavesurvivor.i18n.WSLang.t("ui.taille"));
                String size = HordeJson.str(ev, "size", "petit");
                fBtn(84, switch (size) {
                    case "moyen" -> com.wavesurvivor.i18n.WSLang.t("§fNormal §8(×2)");
                    case "grand" -> com.wavesurvivor.i18n.WSLang.t("§6Grand §8(×3,5)");
                    case "aleatoire" -> com.wavesurvivor.i18n.WSLang.t("§dAléatoire");
                    default -> com.wavesurvivor.i18n.WSLang.t("ui.petit_1");
                }, () -> {
                    ev.addProperty("size", cycle(List.of("petit", "moyen", "grand", "aleatoire"), HordeJson.str(ev, "size", "petit"), 1));
                    changed();
                    init();
                });
                fl(com.wavesurvivor.i18n.WSLang.t("ui.butin_solidite_1_1_75_2_75"));
                fy += 18;
                flow(x, fy);
                fl(com.wavesurvivor.i18n.WSLang.t("ui.distance"));
                fInt(24, HordeJson.num(ev, "distanceMin", 10), v -> ev.addProperty("distanceMin", Math.max(4, v)));
                fl("→");
                fInt(24, HordeJson.num(ev, "distanceMax", 25), v -> ev.addProperty("distanceMax", Math.max(5, v)));
                fl(com.wavesurvivor.i18n.WSLang.t("ui.blocs_duree"));
                fInt(30, HordeJson.num(ev, "lifetime", 120), v -> ev.addProperty("lifetime", Math.max(20, v)));
                fl("s");
                fy += 18;
                // Apparitions garanties à chaque Calme (Kingdom) / pause entre deux vagues (classique)
                flow(x, fy);
                fl(com.wavesurvivor.i18n.WSLang.t("ui.chaos.guaranteed"));
                fInt(20, HordeJson.num(ev, "guaranteed", 0), v -> ev.addProperty("guaranteed", Math.max(0, Math.min(5, v))));
                fl(com.wavesurvivor.i18n.WSLang.t("ui.chaos.guaranteed_hint"));
                fy += 18;
                // 1.9 — Forme des arbres (Classique / Oasis) ou style des minerais (Classique / Désert)
                flow(x, fy);
                if (treeEv) {
                    fl(com.wavesurvivor.i18n.WSLang.t("ui.tree_shape"));
                    fBtn(110, com.wavesurvivor.i18n.WSLang.t("oasis".equals(HordeJson.str(ev, "treeShape", "classique")) ? "ui.tree_shape.oasis" : "ui.tree_shape.classic"), () -> {
                        ev.addProperty("treeShape", "oasis".equals(HordeJson.str(ev, "treeShape", "classique")) ? "classique" : "oasis");
                        changed();
                        init();
                    });
                } else {
                    fl(com.wavesurvivor.i18n.WSLang.t("ui.ore_style"));
                    fBtn(110, com.wavesurvivor.i18n.WSLang.t("desert".equals(HordeJson.str(ev, "oreStyle", "classique")) ? "ui.ore_style.desert" : "ui.ore_style.classic"), () -> {
                        ev.addProperty("oreStyle", "desert".equals(HordeJson.str(ev, "oreStyle", "classique")) ? "classique" : "desert");
                        changed();
                        init();
                    });
                }
                fy += 18;
                // ── Butin : à la destruction OU par coup (liste défilante) ──
                // Migration : ancien fragment unique → liste « par coup »
                String oldFrag = HordeJson.str(ev, "hitDropItem", "");
                if (!oldFrag.isBlank()) {
                    JsonObject f = new JsonObject();
                    f.addProperty("item", oldFrag);
                    f.addProperty("minQty", 1);
                    f.addProperty("maxQty", 1);
                    f.addProperty("chance", HordeJson.dbl(ev, "hitDropChance", 25));
                    HordeJson.arr(ev, "hitDrops").add(f);
                    ev.remove("hitDropItem");
                    changed();
                }
                final String key = gisLootMode == 0 ? "drops" : "hitDrops";
                button(x, fy - 1, 150, gisLootMode == 0 ? com.wavesurvivor.i18n.WSLang.t("ui.butin_a_la_destruction_3ff3") : com.wavesurvivor.i18n.WSLang.t("ui.butin_a_chaque_coup"), () -> {
                    gisLootMode = 1 - gisLootMode;
                    gisDropScroll = 0;
                    init();
                });
                JsonArray drops = HordeJson.arr(ev, key);
                button(x + 154, fy - 1, 54, com.wavesurvivor.i18n.WSLang.t("ui.butin"), () -> openPicker(gisLootMode == 0 ? com.wavesurvivor.i18n.WSLang.t("ui.butin_a_la_destruction") : com.wavesurvivor.i18n.WSLang.t("ui.butin_par_coup"), id -> {
                    JsonObject d = new JsonObject();
                    d.addProperty("item", id);
                    d.addProperty("minQty", 1);
                    d.addProperty("maxQty", gisLootMode == 0 ? 3 : 1);
                    d.addProperty("chance", gisLootMode == 0 ? 100 : 20);
                    HordeJson.arr(ev, key).add(d);
                    gisDropScroll = Math.max(0, HordeJson.arr(ev, key).size() - 1);
                    changed();
                    init();
                }));
                label(x + 212, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.min_max"));
                int ry0 = fy + 18;
                int rows = Math.max(1, (top + H - 8 - ry0) / 18);
                gisDropScroll = Math.max(0, Math.min(gisDropScroll, Math.max(0, drops.size() - rows)));
                for (int i = 0; i < rows && i + gisDropScroll < drops.size(); i++) {
                    final int idx = i + gisDropScroll;
                    JsonObject d = at(drops, idx);
                    if (d == null) continue;
                    int ry = ry0 + i * 18;
                    iconSlot(x, ry - 2, () -> HordeJson.str(d, "item", ""), v -> d.addProperty("item", v), null);
                    intBox(x + 24, ry, 24, HordeJson.num(d, "minQty", 1), v -> d.addProperty("minQty", Math.max(0, v)));
                    intBox(x + 54, ry, 24, HordeJson.num(d, "maxQty", 1), v -> d.addProperty("maxQty", Math.max(0, v)));
                    dblBox(x + 84, ry, 30, HordeJson.dbl(d, "chance", 100), v -> d.addProperty("chance", Math.max(0, Math.min(100, v))));
                    button(x + 120, ry - 1, 16, "§c✖", () -> { drops.remove(idx); changed(); init(); });
                }
                if (drops.isEmpty()) label(x, ry0 + 3, com.wavesurvivor.i18n.WSLang.t("ui.aucun_butin_butin_pour_en_ajouter"));
                if (drops.size() > rows) {
                    button(x + 142, ry0 - 1, 16, "▲", () -> { gisDropScroll--; init(); }).active = gisDropScroll > 0;
                    button(x + (rows < 2 ? 160 : 142), ry0 + (rows < 2 ? 0 : (rows - 1) * 18) - 1, 16, "▼", () -> { gisDropScroll++; init(); }).active = gisDropScroll + rows < drops.size();
                    label(x + (rows < 2 ? 180 : 162), ry0 + 3, "§8" + (gisDropScroll + 1) + "–" + Math.min(drops.size(), gisDropScroll + rows) + " / " + drops.size());
                }
            }
            default -> label(x, fy + 3, com.wavesurvivor.i18n.WSLang.t("ui.type_non_gere_par_le_moteur_ignore_en_je"));
        }
    }

    private void setChaosEntity(JsonObject ev, int dir) {
        String t = cycle(allTypes, HordeJson.str(ev, "entityType", ""), dir);
        ev.addProperty("entityType", t);
        ev.addProperty("isCustomEntity", customEntities.contains(t));
        changed();
        init();
    }

    // ─── Sélecteur d'item (inventaire) ───

    private void openPicker(String title, Consumer<String> onPick) {
        picker = onPick;
        pickerTitle = title;
    }

    /** Sélecteur d'ŒUF : renvoie l'identifiant de l'entité invoquée par l'œuf cliqué (vanilla ou moddé). */
    private void openEggPicker(Consumer<String> onEntity, boolean retry) {
        openPicker((retry ? t("ui.egg.not_egg") : "") + t("ui.egg.title"), id -> {});
        stackPicker = st -> {
            String ent = SpawnEggs.entityId(st);
            if (ent == null) { openEggPicker(onEntity, true); return; }
            onEntity.accept(ent);
            changed();
            init();
        };
    }

    /** Bouton « Œuf » à côté d'un champ d'entité. */
    private void eggBtn(int x, int y, Consumer<String> onEntity) {
        button(x, y, 24, t("ui.egg.btn"), () -> openEggPicker(onEntity, false));
    }

    /** Liste déroulante avec recherche : entités custom + toutes les créatures du jeu. */
    private void openEntityPicker(String current, Consumer<String> onPick) {
        minecraft.setScreen(new EntityPickerScreen(this, customEntities, current, id -> { onPick.accept(id); changed(); }));
    }

    /** Bouton « ▼ » (liste déroulante) à côté d'un champ d'entité. */
    private void listBtn(int x, int y, String current, Consumer<String> onPick) {
        button(x, y, 16, "§e▼", () -> openEntityPicker(current, onPick));
    }

    private int pickerX() { return width / 2 - 9 * 9 - 6; }
    private int pickerY() { return height / 2 - 44; }

    private int pickerSlotAt(double mx, double my) {
        int gx = pickerX() + 6, gy = pickerY() + 16;
        for (int row = 0; row < 4; row++) {
            int ry = gy + row * 18 + (row == 3 ? 4 : 0);
            for (int col = 0; col < 9; col++) {
                int rx = gx + col * 18;
                if (mx >= rx && mx < rx + 17 && my >= ry && my < ry + 17) return row == 3 ? col : 9 + row * 9 + col;
            }
        }
        return -1;
    }

    private static String idOf(ItemStack st) {
        return LootItems.idOf(st); // potions comprises ("minecraft:potion#...")
    }

    private List<ItemStack> inv() {
        return Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getInventory().items : List.of();
    }

    // ─── Souris / clavier ───

    private List<ListBox> activeLists() {
        return switch (tab) {
            case T_MOBS -> List.of(mobList);
            case T_SPECIAL -> selSpecial >= 0 && selSpecialEnt < 0 ? List.of(specialList, specialEntList) : List.of(specialList);
            case T_BOSS -> List.of(bossList);
            case T_MERCH -> invasion() ? List.of() : kingdom() && calmSub == 2 ? List.of()
                    : kingdom() && calmSub == 1 ? (selBreach < 0 ? List.of(breachList) : List.of()) : List.of(merchantList);
            case T_CHAOS -> invasion() ? List.of() : List.of(chaosList);
            default -> List.of();
        };
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (issues != null) return clickIssues(mx, my);
        // Menu des couleurs de l'antre ouvert : un clic choisit (ou ferme si en dehors)
        if (denMenu != null) {
            String key = denMenuAt(mx, my);
            if (key != null) {
                denMenu.addProperty("denBackground", key);
                changed();
            }
            denMenu = null;
            init();
            return true;
        }
        if (picker != null) {
            int slot = pickerSlotAt(mx, my);
            List<ItemStack> items = inv();
            Consumer<String> cb = picker;
            Consumer<ItemStack> sc = stackPicker;
            picker = null;
            stackPicker = null;
            if (slot >= 0 && slot < items.size() && !items.get(slot).isEmpty()) {
                if (sc != null) sc.accept(items.get(slot));
                else cb.accept(idOf(items.get(slot)));
            }
            return true;
        }
        for (ListBox l : activeLists()) if (l.click(mx, my)) return true;
        for (IconSlot s : iconSlots) {
            if (mx >= s.x() && mx < s.x() + 18 && my >= s.y() && my < s.y() + 18) {
                if (button == 1) {
                    if (s.clear() != null) { s.clear().run(); changed(); init(); }
                } else {
                    openPicker(com.wavesurvivor.i18n.WSLang.t("ui.choisis_l_objet"), id -> { s.set().accept(id); changed(); init(); });
                }
                return true;
            }
        }
        if (clickForm(mx, my, button)) return true;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        for (ListBox l : activeLists()) if (l.contains(mx, my)) { l.scroll(delta); return true; }
        if (tab == T_PREVIEW) {
            previewScroll = Math.max(0, previewScroll - (int) Math.signum(delta));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (issues != null && key == 256) { issues = null; return true; }
        if (picker != null && key == 256) { picker = null; stackPicker = null; return true; }
        return super.keyPressed(key, scan, mods);
    }

    // ─── Rendu ───

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left, top, left + W, top + H, 0xF0101418);
        g.fill(left, top, left + W, top + 2, 0xFFF59E0B);
        String title = HordeJson.str(horde, "hordeName", "?");
        int titleMax = Math.max(50, Math.min(170, W - 360)); // place laissée aux boutons Vérifier / Exporter / Enregistrer / Fermer
        g.drawString(font, "§6§l⚒ " + (font.width(title) > titleMax ? font.plainSubstrByWidth(title, titleMax - 6) + "…" : title)
                + (dirty ? " §e●" : "") + (collab() ? " §b👥" + editors : ""), left + 8, top + 9, 0xFFFFFFFF);

        for (Object[] l : labels) g.drawString(font, (String) l[2], (int) l[0], (int) l[1], 0xFFBBBBBB);
        for (ListBox l : activeLists()) l.render(g, mx, my);
        renderIconSlots(g, mx, my);
        for (Object[] ic : staticIcons) g.renderItem((ItemStack) ic[2], (int) ic[0], (int) ic[1]);
        if (tab == T_MOBS && at(mobs(), selMob) != null) {
            JsonObject m = at(mobs(), selMob);
            if (!rift() && !customEntities.contains(HordeJson.str(m, "entity_type", ""))) {   // Faille : la rangée des phases occupe cette place
                g.drawString(font, "§8vanilla", detailX() + 238, top + 49, 0xFFFFFFFF);
            }
        }
        renderForm(g, mx, my);
        if (tab == T_PREVIEW) renderPreview(g);

        super.render(g, mx, my, pt);
        if (formTooltip != null && picker == null) g.renderComponentTooltip(font, formTooltip, mx, my);

        if (!status.isEmpty()) g.drawCenteredString(font, status, width / 2, Math.min(top + H + 2, height - 10), 0xFFFFFFFF);
        if (picker != null) renderPicker(g, mx, my);
        if (denMenu != null) renderDenMenu(g, mx, my);
        if (issues != null) renderIssues(g, mx, my);
    }

    // ─── Vérification ───

    /** Problèmes affichés (null = fenêtre fermée) ; ouverte par un enregistrement bloqué ? */
    private List<HordeValidator.Issue> issues = null;
    private boolean issuesForSave = false;
    private static final int ISSUE_MAX = 14;

    private void openIssues() {
        List<HordeValidator.Issue> found = HordeValidator.check(horde, customEntities);
        if (found.isEmpty()) {
            status = com.wavesurvivor.i18n.WSLang.t("check.all_good");
            return;
        }
        issues = found;
        issuesForSave = false;
    }

    /** Cadre de la fenêtre : x, y, largeur, hauteur. */
    private int[] issuesBox() {
        int n = Math.min(ISSUE_MAX, issues.size());
        int w = Math.min(W - 20, 400), h = 40 + n * 12 + (issues.size() > ISSUE_MAX ? 12 : 0) + 26;
        return new int[]{(width - w) / 2, (height - h) / 2, w, h};
    }

    private void renderIssues(GuiGraphics g, int mx, int my) {
        int[] b = issuesBox();
        int x = b[0], y = b[1], w = b[2], h = b[3];
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, width, height, 0x80000000);
        g.fill(x, y, x + w, y + h, 0xF8161B22);
        long blocking = issues.stream().filter(HordeValidator.Issue::blocking).count();
        g.fill(x, y, x + w, y + 2, blocking > 0 ? 0xFFEF4444 : 0xFFEAB308);
        g.drawCenteredString(font, com.wavesurvivor.i18n.WSLang.t(issuesForSave ? "check.title_save" : "check.title",
                blocking, issues.size() - blocking), x + w / 2, y + 8, 0xFFFFFFFF);
        g.drawCenteredString(font, com.wavesurvivor.i18n.WSLang.t("check.click_hint"), x + w / 2, y + 20, 0xFF888888);
        int ly = y + 34;
        for (int i = 0; i < Math.min(ISSUE_MAX, issues.size()); i++) {
            HordeValidator.Issue is = issues.get(i);
            boolean hover = mx >= x + 6 && mx < x + w - 6 && my >= ly - 1 && my < ly + 11;
            if (hover) g.fill(x + 6, ly - 1, x + w - 6, ly + 11, 0x30FFFFFF);
            String tabName = com.wavesurvivor.i18n.WSLang.t(tabKey(is.tab()));
            String line = (is.blocking() ? "§c● " : "§e● ") + "§f" + is.text() + " §8[" + tabName.replaceAll("§.", "") + "]";
            g.drawString(font, font.plainSubstrByWidth(line, w - 16), x + 10, ly, 0xFFFFFFFF);
            ly += 12;
        }
        if (issues.size() > ISSUE_MAX) {
            g.drawString(font, com.wavesurvivor.i18n.WSLang.t("check.more", issues.size() - ISSUE_MAX), x + 10, ly, 0xFF888888);
        }
        // Boutons (dessinés ici : la fenêtre passe au-dessus des widgets de l'éditeur)
        drawIssueButton(g, mx, my, issueCloseBtn(), com.wavesurvivor.i18n.WSLang.t("ui.fermer"));
        if (issuesForSave) drawIssueButton(g, mx, my, issueSaveBtn(), com.wavesurvivor.i18n.WSLang.t("check.save_anyway"));
        g.pose().popPose();
    }

    private int[] issueCloseBtn() {
        int[] b = issuesBox();
        return new int[]{b[0] + b[2] - 76, b[1] + b[3] - 22, 70, 16};
    }

    private int[] issueSaveBtn() {
        int[] b = issuesBox();
        return new int[]{b[0] + 6, b[1] + b[3] - 22, 150, 16};
    }

    private void drawIssueButton(GuiGraphics g, int mx, int my, int[] r, String text) {
        boolean hover = mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
        g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], hover ? 0xFF4B5563 : 0xFF374151);
        g.drawCenteredString(font, text, r[0] + r[2] / 2, r[1] + 4, 0xFFFFFFFF);
    }

    private static boolean inside(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    /** Clic dans la fenêtre de vérification : ligne → onglet concerné, boutons, ou fermeture. */
    private boolean clickIssues(double mx, double my) {
        if (inside(mx, my, issueCloseBtn())) { issues = null; return true; }
        if (issuesForSave && inside(mx, my, issueSaveBtn())) {
            issues = null;
            save(true);
            return true;
        }
        int[] b = issuesBox();
        int ly = b[1] + 34;
        for (int i = 0; i < Math.min(ISSUE_MAX, issues.size()); i++) {
            if (mx >= b[0] + 6 && mx < b[0] + b[2] - 6 && my >= ly - 1 && my < ly + 11) {
                int target = issues.get(i).tab();
                issues = null;
                if (!switchTab(target)) init();
                return true;
            }
            ly += 12;
        }
        if (!inside(mx, my, b)) issues = null; // clic en dehors : fermeture
        return true;
    }

    private void renderPreview(GuiGraphics g) {
        JsonObject cd = cd();
        List<HordeJson.WaveLine> lines = HordeJson.preview(horde);
        int x = left + 10, y = top + 48;
        int maxLines = (H - 88) / 11; // place laissée aux outils de test en bas
        g.drawString(font, kt("ui.vague_par_vague_1_joueur_hors_speciales", "ui.kgd.preview_header"), x, y, 0xFFFFFFFF);
        y += 14;
        List<Component> out = new ArrayList<>();
        for (HordeJson.WaveLine wl : lines) {
            int total = 0;
            StringBuilder sb = new StringBuilder();
            for (String p : wl.parts()) {
                if (sb.length() > 0) sb.append("§8, §f");
                sb.append(p);
                try { total += Integer.parseInt(p.substring(0, p.indexOf('×'))); } catch (Exception ignored) {}
            }
            out.add(Component.literal("§6" + (kingdom() ? "A" : "V") + wl.wave() + " §8(" + total + ") §f" + (sb.length() > 0 ? sb.toString() : com.wavesurvivor.i18n.WSLang.t("ui.aucun_mob"))
                    + (wl.bosses().isEmpty() ? "" : "  §c☠ " + String.join(", ", wl.bosses()))));
        }
        // Vagues spéciales : probabilités réelles
        if (HordeJson.bool(cd, "useSpecialWaves", false) && !specials().isEmpty()) {
            int chance = HordeJson.num(cd, "specialWaveChance", 0);
            int totalW = 0;
            for (JsonElement e : specials()) if (e.isJsonObject()) totalW += Math.max(0, HordeJson.num(e.getAsJsonObject(), "chance", 0));
            out.add(Component.literal(""));
            out.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("ui.vagues_speciales") + chance + com.wavesurvivor.i18n.WSLang.t("ui.de_chance_par_vague_hors_boss")));
            for (JsonElement e : specials()) {
                if (!e.isJsonObject()) continue;
                JsonObject s = e.getAsJsonObject();
                int w = Math.max(0, HordeJson.num(s, "chance", 0));
                double p = totalW > 0 ? chance * (double) w / totalW : 0;
                int n = 0;
                for (JsonElement en : HordeJson.arr(s, "entities")) if (en.isJsonObject()) n += HordeJson.num(en.getAsJsonObject(), "count", 1);
                out.add(Component.literal("  " + (w > 0 ? "§f" : "§8") + HordeJson.str(s, "name", "?").trim()
                        + " §8→ §e" + String.format(java.util.Locale.ROOT, "%.1f", p) + "% §8(" + n + com.wavesurvivor.i18n.WSLang.t("ui.mobs_c548")));
            }
        }
        int line = 0;
        for (Component c : out) {
            for (var seq : font.split(c, W - 24)) {
                if (line >= previewScroll && line < previewScroll + maxLines) {
                    g.drawString(font, seq, x, y + (line - previewScroll) * 11, 0xFFFFFFFF);
                }
                line++;
            }
        }
        previewScroll = Math.min(previewScroll, Math.max(0, line - maxLines));
        if (lines.isEmpty()) g.drawString(font, com.wavesurvivor.i18n.WSLang.t("ui.aucune_vague_regle_le_nombre_de_vagues_d"), x, y, 0xFFFFFFFF);
    }

    private void renderPicker(GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        int px = pickerX(), py = pickerY();
        g.fill(0, 0, width, height, 0x88000000);
        g.fill(px, py, px + 9 * 18 + 12, py + 4 * 18 + 28, 0xFF1E1E26);
        g.fill(px, py, px + 9 * 18 + 12, py + 1, 0xFFF59E0B);
        g.drawString(font, "§e" + pickerTitle + com.wavesurvivor.i18n.WSLang.t("ui.clique_un_item_echap_annuler"), px + 6, py + 5, 0xFFFFFFFF);
        List<ItemStack> items = inv();
        int hovered = pickerSlotAt(mx, my);
        for (int row = 0; row < 4; row++) {
            int ry = py + 16 + row * 18 + (row == 3 ? 4 : 0);
            for (int col = 0; col < 9; col++) {
                int slot = row == 3 ? col : 9 + row * 9 + col;
                int rx = px + 6 + col * 18;
                g.fill(rx, ry, rx + 17, ry + 17, slot == hovered ? 0xFF4A4A58 : 0xFF2A2A30);
                if (slot < items.size() && !items.get(slot).isEmpty()) g.renderItem(items.get(slot), rx, ry);
            }
        }
        g.pose().popPose();
        if (hovered >= 0 && hovered < items.size() && !items.get(hovered).isEmpty()) {
            g.renderTooltip(font, List.of(items.get(hovered).getHoverName(), Component.literal("§8" + idOf(items.get(hovered)))),
                    java.util.Optional.empty(), mx, my);
        }
    }

    /** Arbre (onglet Chaos) : une rangée de blocs (tronc, feuillage ou fruits), 4 au plus, clic droit = retirer. */
    private void treeBlockRow(JsonObject ev, String key, String labelKey, int x, int fy, int min) {
        label(x, fy + 4, com.wavesurvivor.i18n.WSLang.t(labelKey));
        JsonArray arr = HordeJson.arr(ev, key);
        int lx = x + 44;
        for (int i = 0; i < Math.min(arr.size(), 4); i++) {
            final int idx = i;
            iconSlot(lx + i * 22, fy - 1, () -> arr.get(idx).getAsString(), v -> { arr.set(idx, new com.google.gson.JsonPrimitive(v)); changed(); },
                    () -> { if (arr.size() > min) { arr.remove(idx); changed(); init(); } });
        }
        if (arr.size() < 4) button(lx + arr.size() * 22, fy, 16, "§a+", () -> openPicker(com.wavesurvivor.i18n.WSLang.t(labelKey), id -> {
            HordeJson.arr(ev, key).add(id);
            changed();
            init();
        }));
    }

    // ─── Enregistrer / fermer ───

    private void save() {
        save(false);
    }

    /** @param force enregistrer malgré des problèmes bloquants (bouton « Enregistrer quand même » de la vérification). */
    private void save(boolean force) {
        String name = HordeJson.str(horde, "hordeName", "").trim();
        if (name.isEmpty()) { status = com.wavesurvivor.i18n.WSLang.t("ui.donne_un_nom_a_la_horde_onglet_general"); return; }
        // Vérification : un problème bloquant ouvre la liste et demande confirmation
        if (!force) {
            List<HordeValidator.Issue> found = HordeValidator.check(horde, customEntities);
            if (found.stream().anyMatch(HordeValidator.Issue::blocking)) {
                issues = found;
                issuesForSave = true;
                return;
            }
        }
        status = com.wavesurvivor.i18n.WSLang.t("ui.enregistrement");
        String altarPayload = altarDeleted && altar == null ? "{\"__delete\":true}" : altar != null ? altar.toString() : "";
        // À plusieurs : seuls les onglets modifiés sont envoyés (le serveur ignore ceux occupés par un autre)
        int mask = com.wavesurvivor.horde.editor.HordeSections.ALL;
        if (collab()) {
            mask = 0;
            for (int t : dirtyTabs) mask |= com.wavesurvivor.horde.editor.HordeSections.bit(t);
            if (mask == 0) mask = com.wavesurvivor.horde.editor.HordeSections.bit(tab);
            if (!com.wavesurvivor.horde.editor.HordeSections.has(mask, T_ALTAR)) altarPayload = "";
        }
        NetworkHandler.CHANNEL.sendToServer(new HordeEditorPackets.Save(oldName,
                new GsonBuilder().disableHtmlEscaping().create().toJson(horde), altarPayload, mask));
    }

    public void onResult(HordeEditorPackets.Result r) {
        status = (r.ok ? "§a✔ " : "§c✘ ") + r.message;
        if (r.ok) {
            dirty = false;
            dirtyTabs.clear();
            if (!r.savedName.isEmpty()) oldName = r.savedName;
            snapshotTab();
            if (revertBtn != null) revertBtn.active = false;
            sendPresence(true); // nouvelle horde ou renommage : présence (re)annoncée sous son nom
        }
    }

    // ─── Édition à plusieurs ───

    /** Vrai si d'autres joueurs éditent la même horde (enregistrement par onglet, verrous). */
    private boolean collab() {
        return editors > 1 && !oldName.isEmpty();
    }

    /** Changement d'onglet : refusé à plusieurs si l'onglet actuel a des modifs non enregistrées ou si la cible est occupée. */
    private boolean switchTab(int t) {
        if (t == tab) return true;
        if (collab()) {
            if (dirtyTabs.contains(tab)) {
                status = com.wavesurvivor.i18n.WSLang.t("collab.save_first");
                return false;
            }
            String who = lockedBy.get(t);
            if (who != null) {
                status = com.wavesurvivor.i18n.WSLang.t("collab.locked", who);
                return false;
            }
        }
        tab = t;
        lootScroll = 0;
        snapshotTab();
        sendPresence(true);
        init();
        return true;
    }

    /** Boutons d'onglets : onglet courant inactif, onglets occupés grisés avec le nom du joueur. */
    private void refreshTabButtons() {
        for (int i = 0; i < tabButtons.size(); i++) {
            Button b = tabButtons.get(i);
            String who = collab() ? lockedBy.get(i) : null;
            String base = com.wavesurvivor.i18n.WSLang.t(tabKey(i));
            b.setMessage(Component.literal(who != null ? "§8🔒 " + base : base));
            b.setTooltip(who != null ? net.minecraft.client.gui.components.Tooltip.create(com.wavesurvivor.i18n.WSLang.c("collab.locked", who)) : null);
            b.active = tab != i && who == null;
        }
    }

    /** Copie de la horde (et de l'autel) à l'entrée dans l'onglet ou après un enregistrement. */
    private void snapshotTab() {
        tabSnapshot = horde.deepCopy();
        altarSnapshot = altar != null ? altar.deepCopy() : null;
        altarDeletedSnapshot = altarDeleted;
    }

    /** « Annuler mes modifs » : l'onglet revient à son état à l'entrée (ou au dernier enregistrement). */
    private void revertTab() {
        if (tabSnapshot == null) return;
        if (tab == T_ALTAR) {
            altar = altarSnapshot != null ? altarSnapshot.deepCopy() : null;
            altarDeleted = altarDeletedSnapshot;
        } else {
            com.wavesurvivor.horde.editor.HordeSections.merge(horde, tabSnapshot, com.wavesurvivor.horde.editor.HordeSections.bit(tab));
        }
        dirtyTabs.remove(tab);
        dirty = !dirtyTabs.isEmpty();
        confirmClose = false;
        status = com.wavesurvivor.i18n.WSLang.t("collab.reverted");
        init();
    }

    private void sendPresence(boolean open) {
        if (oldName.isEmpty()) return; // horde jamais enregistrée : personne d'autre ne peut l'ouvrir
        NetworkHandler.CHANNEL.sendToServer(new com.wavesurvivor.network.HordeCollabPackets.Presence(oldName, tab, open));
    }

    @Override
    public void tick() {
        super.tick();
        // Signe de vie toutes les 30 s (le verrou expire après 5 min sans nouvelles : plantage, perte de connexion)
        if (++heartbeat % 600 == 0) sendPresence(true);
        if (revertBtn != null) revertBtn.active = dirtyTabs.contains(tab);
    }

    /** Verrous reçus du serveur (autres éditeurs de la même horde). */
    public static void onLocks(com.wavesurvivor.network.HordeCollabPackets.Locks pkt) {
        HordeEditorScreen s = ACTIVE;
        if (s == null || !pkt.horde.equalsIgnoreCase(s.oldName.trim())) return;
        boolean wasCollab = s.collab();
        int before = s.editors;
        s.editors = Math.max(1, pkt.editors);
        s.lockedBy.clear();
        for (var l : pkt.locks) s.lockedBy.put(l.tab(), l.player());
        if (s.editors > before && before >= 1 && s.editors > 1) s.status = com.wavesurvivor.i18n.WSLang.t("collab.joined", s.editors);
        boolean current = Minecraft.getInstance().screen == s;
        if (pkt.denied) {
            s.tab = T_PREVIEW;
            s.status = com.wavesurvivor.i18n.WSLang.t("collab.denied");
            s.snapshotTab();
            if (current) s.init();
            return;
        }
        if (wasCollab != s.collab()) { if (current) s.init(); }
        else s.refreshTabButtons();
    }

    /** Un autre joueur a enregistré des onglets : on les reprend (sauf ceux que je modifie). */
    public static void onSectionUpdate(com.wavesurvivor.network.HordeCollabPackets.SectionUpdate pkt) {
        HordeEditorScreen s = ACTIVE;
        if (s == null || !pkt.horde.equalsIgnoreCase(s.oldName.trim())) return;
        JsonObject src = HordeJson.parseObject(pkt.json);
        if (src == null) return;
        int mask = pkt.mask;
        for (int t : s.dirtyTabs) mask &= ~com.wavesurvivor.horde.editor.HordeSections.bit(t);
        com.wavesurvivor.horde.editor.HordeSections.merge(s.horde, src, mask);
        if (s.tabSnapshot != null) com.wavesurvivor.horde.editor.HordeSections.merge(s.tabSnapshot, src, mask);
        if (com.wavesurvivor.horde.editor.HordeSections.has(mask, T_ALTAR)) {
            s.altar = HordeJson.parseObject(pkt.altarJson);
            s.altarDeleted = false;
        }
        s.status = com.wavesurvivor.i18n.WSLang.t("collab.updated", pkt.by);
    }

    @Override
    public void onClose() {
        if (dirty && !confirmClose) {
            confirmClose = true;
            status = com.wavesurvivor.i18n.WSLang.t("ui.modifications_non_enregistrees_fermer_a");
            return;
        }
        HordeEditorListScreen.focusMode(conquest() ? "conquest" : rift() ? "rift" : invasion() ? "invasion" : kingdom() ? "kingdom" : "waves");
        NetworkHandler.CHANNEL.sendToServer(new HordeEditorPackets.Request("", HordeEditorPackets.PURPOSE_LIST));
        sendPresence(false);
        if (ACTIVE == this) ACTIVE = null;
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ─── Liste générique (sélection + défilement) ───

    private final class ListBox {
        private final Supplier<List<String>> labelsSupplier;
        private final IntSupplier selected;
        private final IntConsumer onSelect;
        private int x, y, w, rows, scroll;

        ListBox(Supplier<List<String>> labels, IntSupplier selected, IntConsumer onSelect) {
            this.labelsSupplier = labels;
            this.selected = selected;
            this.onSelect = onSelect;
        }

        void place(int x, int y, int w, int rows) { this.x = x; this.y = y; this.w = w; this.rows = rows; }
        int bottom() { return y + rows * 12; }
        boolean contains(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < bottom(); }

        void scroll(double delta) {
            int max = Math.max(0, labelsSupplier.get().size() - rows);
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(delta)));
        }

        boolean click(double mx, double my) {
            if (!contains(mx, my)) return false;
            int i = (int) ((my - y) / 12) + scroll;
            if (i < labelsSupplier.get().size()) onSelect.accept(i);
            return true;
        }

        void render(GuiGraphics g, int mx, int my) {
            List<String> l = labelsSupplier.get();
            scroll = Math.max(0, Math.min(scroll, Math.max(0, l.size() - rows)));
            g.fill(x, y, x + w, bottom(), 0x40000000);
            for (int i = 0; i < rows && i + scroll < l.size(); i++) {
                int idx = i + scroll, ry = y + i * 12;
                if (idx == selected.getAsInt()) g.fill(x, ry, x + w, ry + 12, 0x60F59E0B);
                else if (mx >= x && mx < x + w && my >= ry && my < ry + 12) g.fill(x, ry, x + w, ry + 12, 0x20FFFFFF);
                String s = l.get(idx);
                if (font.width(s) > w - 6) s = font.plainSubstrByWidth(s, w - 10) + "…";
                g.drawString(font, s, x + 3, ry + 2, 0xFFFFFFFF);
            }
            if (l.isEmpty()) g.drawString(font, com.wavesurvivor.i18n.WSLang.t("ui.vide_b333"), x + 3, y + 2, 0xFFFFFFFF);
            if (l.size() > rows) g.drawString(font, "§8" + (scroll + 1) + "–" + Math.min(l.size(), scroll + rows) + "/" + l.size(),
                    x + w - 40, bottom() - 10, 0xFFFFFFFF);
        }
    }
}
