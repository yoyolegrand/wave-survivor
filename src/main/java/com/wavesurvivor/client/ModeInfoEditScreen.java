package com.wavesurvivor.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.difficulty.Difficulty;
import com.wavesurvivor.horde.info.ModeInfo;
import com.wavesurvivor.horde.info.ModeInfoBuilder;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.3 — ÉDITEUR › « LE MODE » : bloc facultatif {@code info} de la horde (résumé, joueurs, équipement, durée, conseils, remplacer ou
 * compléter les conseils automatiques). Un champ vide = texte automatique, calculé depuis la config. « Générer depuis la config »
 * remplit les champs avec ce texte automatique, à corriger ensuite.
 */
@OnlyIn(Dist.CLIENT)
public class ModeInfoEditScreen extends Screen {

    private static final Gson GSON = new Gson();
    private final Screen parent;
    private final JsonObject horde;
    private final Runnable onChanged;
    private EditBox summary, players, gear, minutes;
    private final List<EditBox> tips = new ArrayList<>();
    private boolean append;

    public ModeInfoEditScreen(Screen parent, JsonObject horde, Runnable onChanged) {
        super(Component.literal(WSLang.t("info.edit.title")));
        this.parent = parent;
        this.horde = horde;
        this.onChanged = onChanged;
    }

    private JsonObject cd() {
        if (!horde.has("configData") || !horde.get("configData").isJsonObject()) horde.add("configData", new JsonObject());
        return horde.getAsJsonObject("configData");
    }

    private JsonObject infoObj() {
        JsonObject cd = cd();
        return cd.has("info") && cd.get("info").isJsonObject() ? cd.getAsJsonObject("info") : new JsonObject();
    }

    private static String str(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : ""; }

    @Override
    protected void init() {
        JsonObject in = infoObj();
        int x = width / 2 - 220, w = 440, y = 40;
        summary = box(x, y + 12, w, str(in, "summary"));
        y += 38;
        players = box(x, y + 12, 140, str(in, "recommendedPlayers"));
        gear = box(x + 150, y + 12, 190, str(in, "recommendedGear"));
        minutes = box(x + 350, y + 12, 90, in.has("durationMinutes") && in.get("durationMinutes").getAsInt() > 0 ? String.valueOf(in.get("durationMinutes").getAsInt()) : "");
        y += 40;
        tips.clear();
        List<String> cur = new ArrayList<>();
        if (in.has("tips") && in.get("tips").isJsonArray()) for (var e : in.getAsJsonArray("tips")) cur.add(e.getAsString());
        for (int k = 0; k < 4; k++) tips.add(box(x, y + 12 + k * 22, w, k < cur.size() ? cur.get(k) : ""));
        append = "append".equalsIgnoreCase(str(in, "tipsMode"));
        y += 12 + 4 * 22 + 6;
        addRenderableWidget(Button.builder(Component.literal(WSLang.t(append ? "info.edit.append" : "info.edit.replace")), b -> { save(); append = !append; save(); rebuildWidgets(); })
                .bounds(x, y, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§6" + WSLang.t("info.edit.generate")), b -> generate())
                .bounds(x + w - 200, y, 200, 20).build());
        y += 30;
        addRenderableWidget(Button.builder(Component.literal(WSLang.t("info.edit.clear")), b -> { cd().remove("info"); onChanged.run(); rebuildWidgets(); })
                .bounds(x, y, 140, 20).build());
        addRenderableWidget(Button.builder(Component.literal("§a" + WSLang.t("info.edit.done")), b -> onClose())
                .bounds(x + w - 140, y, 140, 20).build());
    }

    private EditBox box(int x, int y, int w, String v) {
        EditBox b = new EditBox(font, x, y, w, 16, Component.empty());
        b.setMaxLength(600);
        b.setValue(v == null ? "" : v);
        b.setResponder(s -> save());
        addRenderableWidget(b);
        return b;
    }

    /** Écrit les champs dans le bloc info (champ vide = retiré : il redevient automatique). */
    private void save() {
        if (summary == null) return;
        JsonObject in = new JsonObject();
        put(in, "summary", summary.getValue());
        put(in, "recommendedPlayers", players.getValue());
        put(in, "recommendedGear", gear.getValue());
        try {
            int m = Integer.parseInt(minutes.getValue().trim());
            if (m > 0) in.addProperty("durationMinutes", m);
        } catch (NumberFormatException ignored) { }
        JsonArray a = new JsonArray();
        for (EditBox t : tips) if (!t.getValue().isBlank()) a.add(t.getValue().trim());
        if (!a.isEmpty()) in.add("tips", a);
        if (append) in.addProperty("tipsMode", "append");
        if (in.size() == 0) cd().remove("info");
        else cd().add("info", in);
        onChanged.run();
    }

    private static void put(JsonObject o, String k, String v) { if (v != null && !v.isBlank()) o.addProperty(k, v.trim()); }

    /** Remplit les champs avec le texte automatique (calculé sur la config de la horde telle qu'elle est dans l'éditeur). */
    private void generate() {
        try {
            JsonObject copy = horde.deepCopy();
            if (copy.has("configData") && copy.get("configData").isJsonObject()) copy.getAsJsonObject("configData").remove("info");
            HordeConfigMultiData h = GSON.fromJson(copy, HordeConfigMultiData.class);
            if (h.hordeName == null) h.hordeName = "?";
            ModeInfo mi = ModeInfoBuilder.build(h, ClientConfigCache.get(), Difficulty.NORMAL, null, List.of());
            summary.setValue(strip(mi.principle));
            players.setValue(strip(mi.players.isEmpty() ? "" : mi.players.get(0)).replaceAll("^[^0-9]*", "").replaceAll("[^0-9\\-–]+.*$", ""));
            gear.setValue(strip(mi.gear.isEmpty() ? "" : mi.gear.get(0)));
            String d = strip(mi.duration.isEmpty() ? "" : mi.duration.get(0)).replaceAll("[^0-9]", " ").trim();
            minutes.setValue(d.isEmpty() ? "" : d.split("\\s+")[0]);
            for (int k = 0; k < tips.size(); k++) tips.get(k).setValue(k < mi.tips.size() ? strip(mi.tips.get(k)) : "");
            save();
        } catch (Exception e) {
            com.wavesurvivor.WaveSurvivorMod.LOGGER.warn("[Fiche du mode] Génération impossible : {}", e.toString());
        }
    }

    private static String strip(String s) { return s == null ? "" : s.replaceAll("§.", ""); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int x = width / 2 - 220, w = 440;
        UiKit.frame(g, x - 12, 10, x + w + 12, height - 10, UiKit.GOLD_D, 0xF0120E12, UiKit.GOLD);
        UiKit.cz(g, font, WSLang.t("info.edit.title").toUpperCase(java.util.Locale.ROOT), x, 18, 10f, UiKit.GOLD, false);
        g.drawString(font, "§8" + WSLang.t("info.edit.hint"), x, 30, 0xFFFFFFFF, false);
        g.drawString(font, "§7" + WSLang.t("info.edit.summary"), x, 42, 0xFFFFFFFF, false);
        g.drawString(font, "§7" + WSLang.t("info.edit.players"), x, 80, 0xFFFFFFFF, false);
        g.drawString(font, "§7" + WSLang.t("info.edit.gear"), x + 150, 80, 0xFFFFFFFF, false);
        g.drawString(font, "§7" + WSLang.t("info.edit.minutes"), x + 350, 80, 0xFFFFFFFF, false);
        g.drawString(font, "§7" + WSLang.t("info.edit.tips"), x, 120, 0xFFFFFFFF, false);
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        save();
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
