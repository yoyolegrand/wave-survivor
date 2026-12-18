package com.wavesurvivor.horde.conquest.gen;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.commands.CommandSourceStack;

import java.util.Locale;

/**
 * 2.3 — /ws conquest gencheck &lt;n&gt; &lt;thème&gt; [modèle] : génère la forteresse N (seed tiré) en classique puis en montagne, sans rien
 * poser, et affiche : plan identique ou non, modèle, temps de génération, nombre de blocs, emprise. Les contrôles du relief (pentes,
 * coque sans trou) s'ajoutent ici aux étapes suivantes.
 */
public final class GenCheck {

    private GenCheck() {}

    /** Ligne du contrôle d'accès (une seule entrée : la porte du bas). */
    static String access(FortressGen g) {
        int[] a = g.accessAudit();
        return a[0] == 0 ? WSLang.t("conquest.gencheck.access_ok")
                : WSLang.t("conquest.gencheck.access_leak", a[0], a[1] + " " + a[2] + " " + a[3], a[4] + 1);
    }

    /**
     * /ws conquest gencheck all : la grille du §8 (n° 1, 5, 10, 15 × 6 thèmes × gradins / falaise / pyramide au givre et au nether),
     * en arrière-plan (le serveur ne gèle pas), résultat ligne par ligne puis un bilan.
     */
    public static int runAll(CommandSourceStack src) {
        var server = src.getServer();
        src.sendSuccess(() -> WSLang.c("conquest.gencheck.all_start"), false);
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            int ok = 0, total = 0;
            long worst = 0;
            java.util.List<String> fails = new java.util.ArrayList<>();
            for (int n : new int[]{1, 5, 10, 15})
                for (FortressTheme th : FortressTheme.builtIn())
                    for (FortressGen.Model m : FortressGen.Model.values()) {
                        if (m == FortressGen.Model.PYRAMID && !FortressGen.pyramidAllowed(th.id)) continue;
                        total++;
                        try {
                            long seed = new java.util.Random().nextLong();
                            int floors = FortressGen.floorsFor(n);
                            FortressGen classic = new FortressGen(n, th, seed, null, floors, false, false);
                            long t0 = System.nanoTime();
                            FortressGen g;
                            synchronized (GenCheck.class) {
                                FortressGen.forceModel = m;
                                try { g = new FortressGen(n, th, seed, null, floors, false, true); } finally { FortressGen.forceModel = null; }
                            }
                            long ms = (System.nanoTime() - t0) / 1_000_000;
                            worst = Math.max(worst, ms);
                            boolean same = classic.planHash().equals(g.planHash());
                            int[] acc = g.accessAudit();
                            var sh = g.mountainShaper;
                            int steep = sh == null ? 0 : sh.steepCells, holes = g.mountainHoles();
                            boolean good = same && acc[0] == 0 && steep == 0 && holes == 0;
                            String line = (good ? "§a✔ " : "§c✘ ") + "§7n°" + n + " " + th.id + " " + m.name().toLowerCase(java.util.Locale.ROOT) + " · " + ms + " ms"
                                    + (same ? "" : " §cplan≠") + (acc[0] == 0 ? "" : " §caccès " + acc[0] + " §7(" + acc[1] + " " + acc[2] + " " + acc[3] + ", ét. " + (acc[4] + 1) + ")") + (steep == 0 ? "" : " §cpentes " + steep) + (holes == 0 ? "" : " §ctrous " + holes);
                            if (good) ok++; else fails.add(line);
                            com.wavesurvivor.WaveSurvivorMod.LOGGER.info("[Conquête] gencheck {}", line.replaceAll("§.", ""));
                        } catch (Throwable ex) {
                            String line = "§c✘ n°" + n + " " + th.id + " " + m.name().toLowerCase(java.util.Locale.ROOT) + " : " + ex;
                            fails.add(line);
                            com.wavesurvivor.WaveSurvivorMod.LOGGER.error("[Conquête] gencheck", ex);
                        }
                    }
            final int fOk = ok, fTotal = total;
            final long fWorst = worst;
            server.execute(() -> {
                for (String f : fails) src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(f), false);
                src.sendSuccess(() -> WSLang.c("conquest.gencheck.all_done", fOk, fTotal, fWorst), false);
            });
        });
        return 1;
    }

    public static int run(CommandSourceStack src, int n, String themeId, String model) {
        FortressTheme th = FortressTheme.byId(themeId);
        if (th == null) {
            for (FortressTheme t : FortressTheme.builtIn()) if (t.id.equalsIgnoreCase(themeId)) th = t;
        }
        if (th == null) { src.sendFailure(WSLang.c("conquest.gencheck.theme", themeId)); return 0; }
        FortressGen.Model forced = null;
        if (model != null) try { forced = FortressGen.Model.valueOf(model.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ignored) { }
        long seed = new java.util.Random().nextLong();
        int floors = FortressGen.floorsFor(n);
        long t0 = System.nanoTime();
        FortressGen classic = new FortressGen(n, th, seed, null, floors, false, false);
        long t1 = System.nanoTime();
        FortressGen.forceModel = forced;
        FortressGen mount;
        try { mount = new FortressGen(n, th, seed, null, floors, false, true); } finally { FortressGen.forceModel = null; }
        long t2 = System.nanoTime();
        boolean same = classic.planHash().equals(mount.planHash());
        int[] b = mount.bounds();
        String msg = WSLang.t("conquest.gencheck.result", n, th.id, Long.toHexString(seed), mount.model == null ? "-" : mount.model.name().toLowerCase(Locale.ROOT),
                same ? WSLang.t("ui.oui_f7a6") : "§c" + WSLang.t("ui.non_0835"),
                (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, classic.blockCount(), mount.blockCount(),
                (b[3] - b[0] + 1) + "×" + (b[4] - b[1] + 1) + "×" + (b[5] - b[2] + 1));
        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(msg), false);
        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(access(mount)), false);
        if (mount.mountainShaper != null) {   // relief : pentes et coque
            var ms = mount.mountainShaper;
            String rel = WSLang.t("conquest.gencheck.relief", ms.steepCells, (int) ms.maxSlope, mount.mountainHoles(), mount.annex);
            src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(rel), false);
            com.wavesurvivor.WaveSurvivorMod.LOGGER.info("[Conquête] gencheck {}", rel.replaceAll("§.", ""));
        }
        com.wavesurvivor.WaveSurvivorMod.LOGGER.info("[Conquête] gencheck {}", msg.replaceAll("§.", ""));
        return same ? 1 : 0;
    }
}
