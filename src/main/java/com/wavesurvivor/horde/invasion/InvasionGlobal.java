package com.wavesurvivor.horde.invasion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * RÉGLAGES GÉNÉRAUX DES INVASIONS (1.7) : config/wavesurvivor/invasions.json (créé avec ces valeurs s'il manque,
 * relu par /ws reload). Les réglages propres à chaque invasion se font dans l'éditeur (horde de mode « invasion »).
 */
public final class InvasionGlobal {

    /** Interrupteur général : faux = le Mauvais présage reste 100 % vanilla et /ws invasion est désactivée. */
    public boolean enabled = true;
    /** Le Mauvais présage dans un village lance une roulette (raid vanilla ou invasion du mod). Faux = raid vanilla seul. */
    public boolean omenRoulette = true;
    /** Poids du raid vanilla PUR dans la roulette (les invasions ont le leur, dans l'éditeur). Par défaut 0 : le raid
     *  de Minecraft n'est jamais tiré, seules les invasions du mod le sont (« Invasion de Pillards » reprend la composition du raid vanilla
     *  et se modifie dans l'éditeur). Mettre une valeur > 0 pour rendre le raid classique possible. */
    public int vanillaWeight = 0;
    /** Raid vanilla : récompenses du mod (émeraudes, clés, points de Renaissance), statistiques et succès. */
    public boolean vanillaExtras = true;
    public int vanillaRewardEmeralds = 4;
    public int vanillaRewardKeys = 1;
    public int vanillaRewardPr = 2;
    /** Raid vanilla : les pillards ouvrent les portes (et les brisent). */
    public boolean vanillaOpenDoors = true;
    public boolean vanillaBreakDoors = true;
    /** Délai minimal (secondes) entre deux invasions du mod. */
    public int cooldownSeconds = 300;

    // ─── 2.3 — Invasions 2 : jauge de menace des villages, représailles, Lettre de défi, choix selon le biome ───

    /** Jauge de menace des villages connus (0 → 100 %). */
    public Threat threat = new Threat();
    /** Représailles : bonds de menace sur le village connu le plus proche. */
    public Retaliation retaliation = new Retaliation();
    /** Lettre de défi (clic droit sur une cloche). */
    public ChallengeLetter challengeLetter = new ChallengeLetter();
    /** Toutes les sources (présage, menace, représailles, Lettre) tirent parmi les invasions compatibles avec le biome du lieu. */
    public boolean biomeSelection = true;
    /** Multiplicateur de tous les gains de menace (0,5 = deux fois moins souvent). */
    public double frequencyMultiplier = 1.0;
    /** Niveau de « présage » des invasions lancées par la menace ou la Lettre (vagues en plus, récompenses ×). */
    public int omenLevel = 1;

    public static final class Threat {
        public boolean enabled = true;
        /** Gain par jour de jeu (%), × (1 + rankBonusPct % par rang de Renaissance du joueur connecté le plus haut). */
        public double perDay = 4;
        public double rankBonusPct = 10;
        /** Option modpack (niveau de zone, ex. Auto Leveling) : % par niveau et par jour. Inactif tant que le niveau n'est pas lisible. */
        public double zoneLevelPerDay = 1;
        /** Patrouille de pillards apparue à 128 blocs ou moins : +%. Capitaine de patrouille tué à 128 blocs ou moins : %. */
        public double patrolNearby = 5;
        public double captainKill = -20;
        /** Avant-poste nettoyé : % pour les AUTRES villages à moins du rayon des représailles (le plus proche, lui, subit les représailles). */
        public double outpostCleared = -40;
        /** Seuil de la rumeur et seuil de l'invasion (%). Après une invasion perdue, la menace repart de afterLossReset. */
        public double warnAt = 75;
        public double triggerAt = 100;
        public double afterLossReset = 25;
        /** Rumeur : l'attaque tombe au plus tard 1 à N jours plus tard. */
        public int rumorMinDays = 1;
        public int rumorMaxDays = 3;
        /** Une invasion due ne part que si un joueur est à moins de ce rayon (sinon reportée). */
        public int playerRadius = 64;
        /** Village connu : un joueur reste ce temps (s) à moins de ce rayon (blocs) d'une cloche. */
        public int knownVillageSeconds = 30;
        public int knownVillageRadius = 48;
        /** Report : au-delà de ce nombre de jours sans joueur, la menace redescend au seuil de rumeur sans invasion (0 = sans limite). */
        public int maxPostponeDays = 0;
        /** L'invasion due part seulement de nuit (sinon : dès qu'un joueur est là). */
        public boolean nightOnly = true;
        /** Barre « Menace de … » : durée d'affichage en entrant dans un village (s). */
        public int barSeconds = 6;
    }

    public static final class Retaliation {
        public boolean enabled = true;
        public int radius = 256;
        public double outpostRazed = 60;
        public double hordeLost = 40;
        public double taintedAltar = 50;
    }

    public static final class ChallengeLetter {
        public boolean enabled = true;
        /** Délai par village entre deux Lettres (jours de jeu). */
        public int villageCooldownDays = 1;
        /** Vrai : l'invasion part tout de suite (sinon à la tombée de la nuit). */
        public boolean startImmediately = false;
        /** Prix chez le Marchand ambulant (émeraudes ; 0 = pas en vente). */
        public int traderPrice = 12;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static InvasionGlobal current;

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("invasions.json");
    }

    public static synchronized InvasionGlobal get() {
        if (current == null) reload();
        return current;
    }

    public static synchronized void reload() {
        Path f = file();
        InvasionGlobal loaded = null;
        boolean missingKeys = false;
        try {
            Files.createDirectories(f.getParent());
            // 2.3 — copie de référence des valeurs livrées (réécrite à chaque lecture)
            Files.writeString(f.resolveSibling("invasions.defaults.json"), GSON.toJson(new InvasionGlobal()), StandardCharsets.UTF_8);
            if (Files.exists(f)) {
                String raw = Files.readString(f, StandardCharsets.UTF_8);
                loaded = GSON.fromJson(raw, InvasionGlobal.class);
                var o = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
                for (String k : new String[]{"threat", "retaliation", "challengeLetter", "biomeSelection", "frequencyMultiplier", "omenLevel"})
                    if (!o.has(k)) missingKeys = true;
            }
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Invasion] Lecture de {} impossible : {}", f, e.getMessage());
        }
        if (loaded != null) {
            if (loaded.threat == null) loaded.threat = new Threat();
            if (loaded.retaliation == null) loaded.retaliation = new Retaliation();
            if (loaded.challengeLetter == null) loaded.challengeLetter = new ChallengeLetter();
            if (missingKeys) {   // fichier d'avant la 2.3 : on y ajoute les nouveaux réglages (ses valeurs à lui sont gardées)
                try { Files.writeString(f, GSON.toJson(loaded), StandardCharsets.UTF_8); } catch (Exception ignored) { }
            }
        }
        if (loaded == null) {
            loaded = new InvasionGlobal();
            try {
                Files.createDirectories(f.getParent());
                Files.writeString(f, GSON.toJson(loaded), StandardCharsets.UTF_8);
            } catch (Exception e) {
                WaveSurvivorMod.LOGGER.warn("[Invasion] Écriture de {} impossible : {}", f, e.getMessage());
            }
        }
        current = loaded;
    }
}
