package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.ModList;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — CONQUÊTE : le joueur entre « comme un nouveau personnage ». Tout ce qu'il possède est mis de côté dans un fichier par joueur
 * ({@code <monde>/wavesurvivor/conquest/stash/<uuid>.dat}), écrit et relu sur disque AVANT de vider quoi que ce soit, puis rendu tel quel à la sortie.
 *
 * Contenu : inventaire vanilla complet (36 cases, armure, main secondaire, NBT compris), Curios (reliques, livre de sorts, sac Sophisticated
 * du dos… — par réflexion, Curios reste facultatif), expérience, effets, vie, faim, mode de jeu, point de retour, plus une copie complète
 * des données du joueur (secours manuel). Le contenu d'un sac Sophisticated est rangé à part par ce mod et retrouvé grâce à l'identifiant
 * gravé dans le sac : garder le sac intact suffit.
 * Ce qui n'est PAS remis à zéro : Héritage, rang de Renaissance (voulu) et les données de progression propres aux autres mods.
 *
 * Sécurité : écriture dans un fichier temporaire puis renommage (jamais de fichier à moitié écrit) ; marque {@link #FLAG} sur le joueur ;
 * à la sortie le fichier devient {@code <uuid>.restored.dat} (gardé tant que le joueur n'a pas été sauvegardé sans la marque).
 * Rendre deux fois ne duplique rien : on vide toujours avant de recharger.
 */
public final class ConquestStash {

    public static final String FLAG = "ws_conquest";
    private static final int VERSION = 1;

    private ConquestStash() {}

    // ─── Fichiers ───

    private static Path dir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("wavesurvivor").resolve("conquest").resolve("stash");
    }

    private static Path file(MinecraftServer server, ServerPlayer p) { return dir(server).resolve(p.getUUID() + ".dat"); }

    private static Path restored(MinecraftServer server, ServerPlayer p) { return dir(server).resolve(p.getUUID() + ".restored.dat"); }

    /**
     * Le joueur a-t-il un inventaire mis de côté ? Marque rangée dans « PlayerPersisted » (la seule partie des données Forge recopiée
     * après une mort), et de toute façon vraie tant qu'un fichier .dat attend d'être rendu.
     */
    public static boolean flagged(ServerPlayer p) { return persisted(p).getBoolean(FLAG) || hasPending(p); }

    private static CompoundTag persisted(ServerPlayer p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
            root.put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
    }

    private static void setFlag(ServerPlayer p, boolean on) {
        if (on) persisted(p).putBoolean(FLAG, true);
        else persisted(p).remove(FLAG);
    }

    /** Une sauvegarde en attente (non rendue) existe-t-elle pour ce joueur ? */
    public static boolean hasPending(ServerPlayer p) {
        return p.getServer() != null && Files.exists(file(p.getServer(), p));
    }

    // ─── Entrée ───

    /**
     * Met de côté tout ce que possède le joueur, puis le remet « à neuf » (inventaire et Curios vides, pas d'expérience ni d'effets,
     * vie et faim pleines, mode Survie). @return faux (et rien n'est vidé) si l'écriture ou la vérification du fichier échoue.
     */
    public static boolean stash(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return false;
        if (flagged(p)) {   // une sauvegarde attend déjà d'être rendue : ne jamais l'écraser (le joueur n'entre pas)
            WaveSurvivorMod.LOGGER.warn("[Conquête] {} a déjà un inventaire mis de côté : pas de nouvelle sauvegarde.", p.getGameProfile().getName());
            return false;
        }
        // Objet tenu sur le curseur, grille d'artisanat 2 × 2, coffre ouvert : tout revient d'abord dans l'inventaire (rien ne se perd)
        p.closeContainer();
        p.inventoryMenu.removed(p);
        CompoundTag t = snapshot(p);
        int expected = t.getInt("count");
        try {
            Path d = dir(server);
            Files.createDirectories(d);
            Path tmp = d.resolve(p.getUUID() + ".tmp");
            NbtIo.writeCompressed(t, tmp.toFile());
            CompoundTag check = NbtIo.readCompressed(tmp.toFile());   // relecture : le fichier doit contenir exactement ce qu'on a écrit
            if (!check.equals(t)) throw new IOException("vérification échouée (contenu relu différent)");
            Files.move(tmp, file(server, p), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.error("[Conquête] Sauvegarde de l'inventaire de {} impossible : {}", p.getGameProfile().getName(), e.toString());
            return false;
        }
        setFlag(p, true);
        wipe(p);
        p.removeAllEffects();
        p.setExperienceLevels(0);
        p.setExperiencePoints(0);
        p.totalExperience = 0;
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5f);
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
        if (p.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) p.setGameMode(GameType.SURVIVAL);
        server.getPlayerList().saveAll();   // données du joueur écrites tout de suite (marque + inventaire vide)
        WaveSurvivorMod.LOGGER.info("[Conquête] Inventaire de {} mis de côté ({} objet(s)).", p.getGameProfile().getName(), expected);
        return true;
    }

    private static CompoundTag snapshot(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.putInt("version", VERSION);
        t.putString("name", p.getGameProfile().getName());
        t.put("inv", p.getInventory().save(new ListTag()));
        ListTag curios = curiosSave(p, false);
        if (curios != null) t.put("curios", curios);
        if (p.getPersistentData().contains(RELIC_TAG)) t.put("relicEquip", p.getPersistentData().get(RELIC_TAG).copy());
        t.putInt("xpLevel", p.experienceLevel);
        t.putFloat("xpProgress", p.experienceProgress);
        t.putInt("xpTotal", p.totalExperience);
        ListTag fx = new ListTag();
        for (MobEffectInstance e : p.getActiveEffects()) fx.add(e.save(new CompoundTag()));
        t.put("effects", fx);
        t.putFloat("health", p.getHealth());
        t.putInt("food", p.getFoodData().getFoodLevel());
        t.putFloat("saturation", p.getFoodData().getSaturationLevel());
        t.putString("gamemode", p.gameMode.getGameModeForPlayer().getName());
        CompoundTag ret = new CompoundTag();
        ret.putString("dim", p.level().dimension().location().toString());
        ret.putDouble("x", p.getX());
        ret.putDouble("y", p.getY());
        ret.putDouble("z", p.getZ());
        ret.putFloat("yaw", p.getYRot());
        ret.putFloat("pitch", p.getXRot());
        t.put("return", ret);
        t.put("full", p.saveWithoutId(new CompoundTag()));   // copie de secours complète (récupération à la main si besoin)
        t.putInt("count", countItems(t));
        return t;
    }

    /** Nombre d'objets de l'inventaire vanilla (pour le journal). */
    private static int countItems(CompoundTag t) {
        return t.getList("inv", Tag.TAG_COMPOUND).size();
    }

    // ─── Sortie ───

    /**
     * Rend au joueur ce qui a été mis de côté (le kit et le butin de la Conquête sont retirés avant). @return la position de retour
     * enregistrée (null si rien à rendre). Le fichier est renommé en .restored.dat, jamais supprimé ici.
     */
    public static CompoundTag restore(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return null;
        Path f = file(server, p), r = restored(server, p);
        Path src = Files.exists(f) ? f : (persisted(p).getBoolean(FLAG) && Files.exists(r) ? r : null);
        if (src == null) {
            if (persisted(p).getBoolean(FLAG)) {
                WaveSurvivorMod.LOGGER.error("[Conquête] {} est marqué mais aucune sauvegarde n'a été trouvée.", p.getGameProfile().getName());
                setFlag(p, false);
            }
            return null;
        }
        CompoundTag t;
        try {
            t = NbtIo.readCompressed(src.toFile());
        } catch (IOException e) {
            WaveSurvivorMod.LOGGER.error("[Conquête] Sauvegarde de {} illisible ({}) : rien n'est vidé.", p.getGameProfile().getName(), e.toString());
            return null;
        }
        wipe(p);
        p.getInventory().load(t.getList("inv", Tag.TAG_COMPOUND));
        if (t.contains("curios")) curiosLoad(p, t.getList("curios", Tag.TAG_COMPOUND));
        if (t.contains("relicEquip")) p.getPersistentData().put(RELIC_TAG, t.get("relicEquip").copy());
        com.wavesurvivor.item.RelicEffects.forgetEquipped(p.getUUID());
        p.removeAllEffects();
        for (Tag e : t.getList("effects", Tag.TAG_COMPOUND)) {
            MobEffectInstance m = MobEffectInstance.load((CompoundTag) e);
            if (m != null) p.addEffect(m);
        }
        p.setExperienceLevels(t.getInt("xpLevel"));
        p.experienceProgress = t.getFloat("xpProgress");
        p.totalExperience = t.getInt("xpTotal");
        p.setHealth(Math.max(1f, Math.min(p.getMaxHealth(), t.getFloat("health"))));
        p.getFoodData().setFoodLevel(t.getInt("food"));
        p.getFoodData().setSaturation(t.getFloat("saturation"));
        GameType gm = GameType.byName(t.getString("gamemode"), GameType.SURVIVAL);
        if (p.gameMode.getGameModeForPlayer() != gm) p.setGameMode(gm);
        p.getInventory().setChanged();
        p.inventoryMenu.broadcastChanges();
        setFlag(p, false);
        try {
            if (src.equals(f)) Files.move(f, r, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Renommage de la sauvegarde de {} impossible : {}", p.getGameProfile().getName(), e.toString());
        }
        server.getPlayerList().saveAll();
        WaveSurvivorMod.LOGGER.info("[Conquête] Inventaire de {} rendu.", p.getGameProfile().getName());
        return t.getCompound("return");
    }

    /** Point de retour de la dernière sauvegarde (en attente ou déjà rendue) ; null s'il n'y en a pas. */
    public static CompoundTag lastReturn(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return null;
        for (Path f : new Path[]{file(server, p), restored(server, p)}) {
            if (!Files.exists(f)) continue;
            try {
                return NbtIo.readCompressed(f.toFile()).getCompound("return");
            } catch (IOException ignored) { }
        }
        return null;
    }

    /** Connexion d'un joueur sans la marque : une ancienne sauvegarde déjà rendue peut être effacée. */
    public static void cleanRestored(ServerPlayer p) {
        if (p.getServer() == null || flagged(p)) return;
        try {
            Files.deleteIfExists(restored(p.getServer(), p));
        } catch (IOException ignored) { }
    }

    /** Vide tout ce que le joueur a sur lui (inventaire, armure, main secondaire, Curios, curseur). */
    public static void wipe(ServerPlayer p) {
        p.getInventory().clearContent();
        p.containerMenu.setCarried(ItemStack.EMPTY);
        curiosSave(p, true);
        p.getPersistentData().remove(RELIC_TAG);   // reliques équipées sans Curios : elles ne viennent pas non plus
        com.wavesurvivor.item.RelicEffects.forgetEquipped(p.getUUID());
        p.inventoryMenu.broadcastChanges();
    }

    /** Point de retour → téléportation (monde principal si la dimension a disparu). */
    public static void sendBack(ServerPlayer p, CompoundTag ret) {
        MinecraftServer server = p.getServer();
        if (server == null) return;
        ServerLevel lvl = null;
        if (ret != null && ret.contains("dim")) {
            ResourceLocation id = ResourceLocation.tryParse(ret.getString("dim"));
            if (id != null) lvl = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        }
        if (lvl == null || lvl.dimension() == ConquestManager.DIM) {
            ServerLevel ow = server.overworld();
            var sp = ow.getSharedSpawnPos();
            p.teleportTo(ow, sp.getX() + 0.5, sp.getY() + 1, sp.getZ() + 0.5, p.getYRot(), p.getXRot());
            return;
        }
        p.teleportTo(lvl, ret.getDouble("x"), ret.getDouble("y"), ret.getDouble("z"), ret.getFloat("yaw"), ret.getFloat("pitch"));
        p.fallDistance = 0;
    }

    // ─── Curios (facultatif, par réflexion) ───

    private static Boolean curios;
    private static Method getInv, save, load;

    private static boolean curiosReady() {
        if (curios != null) return curios;
        curios = false;
        if (!ModList.get().isLoaded("curios")) return false;
        try {
            Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            Class<?> h = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
            getInv = api.getMethod("getCuriosInventory", LivingEntity.class);
            save = h.getMethod("saveInventory", boolean.class);
            load = h.getMethod("loadInventory", ListTag.class);
            curios = true;
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] API Curios incompatible : les emplacements Curios ne seront pas mis de côté ({})", e.toString());
        }
        return curios;
    }

    private static Object handler(ServerPlayer p) throws Exception {
        Object lazy = getInv.invoke(null, p);
        Method resolve = lazy.getClass().getMethod("resolve");
        java.util.Optional<?> o = (java.util.Optional<?>) resolve.invoke(lazy);
        return o.orElse(null);
    }

    /** Objets portés dans les emplacements Curios (sans les retirer) : pour la valeur du butin. */
    public static List<ItemStack> curiosStacks(ServerPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        ListTag l = curiosSave(p, false);
        if (l != null) collect(l, out);
        return out;
    }

    /** Parcourt un NBT et récupère les piles d'objets qu'il contient (sans descendre dans leurs propres données). */
    private static void collect(Tag t, List<ItemStack> out) {
        if (t instanceof CompoundTag c) {
            if (c.contains("id", Tag.TAG_STRING) && c.contains("Count")) {
                ItemStack st = ItemStack.of(c);
                if (!st.isEmpty()) out.add(st);
                return;
            }
            for (String k : c.getAllKeys()) collect(c.get(k), out);
        } else if (t instanceof ListTag l) {
            for (Tag x : l) collect(x, out);
        }
    }

    // ─── Reliques équipées sans Curios (RelicEquip : données du joueur) ───

    private static final String RELIC_TAG = "ws_relic_equip";

    /** Contenu des emplacements Curios ({@code clear} = les vider en même temps). Null sans Curios. */
    /** Reprise de la Conquête : contenu des Curios (sans les vider) et remise en place. */
    public static ListTag curiosSnapshot(ServerPlayer p) { return curiosSave(p, false); }

    public static void curiosRestore(ServerPlayer p, ListTag data) { if (data != null && !data.isEmpty()) curiosLoad(p, data); }

    private static ListTag curiosSave(ServerPlayer p, boolean clear) {
        if (!curiosReady()) return null;
        try {
            Object h = handler(p);
            return h == null ? null : (ListTag) save.invoke(h, clear);
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Curios de {} : {}", p.getGameProfile().getName(), e.toString());
            return null;
        }
    }

    private static void curiosLoad(ServerPlayer p, ListTag data) {
        if (!curiosReady()) return;
        try {
            Object h = handler(p);
            if (h != null) load.invoke(h, data);
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.error("[Conquête] Curios de {} non rendus : {}", p.getGameProfile().getName(), e.toString());
        }
    }

    /** Liste des joueurs dont une sauvegarde attend encore d'être rendue (pour /ws conquest status). */
    public static List<String> pending(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        try (var s = Files.list(dir(server))) {
            s.filter(x -> x.getFileName().toString().endsWith(".dat") && !x.getFileName().toString().endsWith(".restored.dat"))
                    .forEach(x -> out.add(x.getFileName().toString().replace(".dat", "")));
        } catch (IOException ignored) { }
        return out;
    }
}
