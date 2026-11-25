package com.wavesurvivor.fx;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.2 — Petit moteur d'animations « fantômes » : blocs et objets d'affichage (Display) sans collision, animés par interpolation
 * côté client, avec leur propre planificateur (indépendant des hordes) et une durée de vie. Jamais sauvegardés : un affichage qui
 * réapparaîtrait au rechargement d'un chunk est supprimé. Sert aux grilles et verrous de la Conquête, à l'onde de choc du Seigneur,
 * à l'ouverture du Reliquaire scellé.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ShowFx {

    private ShowFx() {}

    public static final String TAG = "ws_showfx";
    private static final Map<UUID, Display> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> EXPIRE = new HashMap<>();
    private record Step(long at, Runnable r) {}
    private static final List<Step> STEPS = new ArrayList<>();
    private static long tick;

    /** Exécute {@code r} dans {@code delay} ticks (au moins 1). */
    public static void later(int delay, Runnable r) { STEPS.add(new Step(tick + Math.max(1, delay), r)); }

    // ─── Poses ───

    /** Pose d'un bloc : son centre placé à {@code o} (relatif au coin du bloc d'origine), tourné autour de lui-même, mis à l'échelle. */
    public static CompoundTag blockPose(Vector3f o, Quaternionf rot, float sx, float sy, float sz) {
        Vector3f c = rot.transform(new Vector3f(sx / 2f, sy / 2f, sz / 2f));
        return pose(new Vector3f(o).sub(c), rot, sx, sy, sz);
    }

    /** Pose d'un objet : il est déjà centré sur son origine. */
    public static CompoundTag itemPose(Vector3f o, Quaternionf rot, float s) { return pose(o, rot, s, s, s); }

    private static CompoundTag pose(Vector3f t, Quaternionf rot, float sx, float sy, float sz) {
        CompoundTag tag = new CompoundTag();
        tag.put("translation", floats(t.x, t.y, t.z));
        tag.put("left_rotation", floats(rot.x, rot.y, rot.z, rot.w));
        tag.put("scale", floats(sx, sy, sz));
        tag.put("right_rotation", floats(0, 0, 0, 1));
        return tag;
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    // ─── Affichages ───

    /** Bloc fantôme posé exactement à la place du bloc {@code at} (éclairé comme lui), retiré au bout de {@code life} ticks. */
    public static Display.BlockDisplay block(ServerLevel l, BlockPos at, BlockState state, int life) {
        Display.BlockDisplay d = EntityType.BLOCK_DISPLAY.create(l);
        if (d == null) return null;
        d.moveTo(at.getX(), at.getY(), at.getZ(), 0f, 0f);
        CompoundTag tag = d.saveWithoutId(new CompoundTag());
        tag.put("block_state", NbtUtils.writeBlockState(state));
        tag.put("transformation", blockPose(new Vector3f(0.5f, 0.5f, 0.5f), new Quaternionf(), 1, 1, 1));
        CompoundTag light = new CompoundTag();
        light.putInt("sky", l.getBrightness(LightLayer.SKY, at));
        light.putInt("block", Math.max(4, l.getBrightness(LightLayer.BLOCK, at)));
        tag.put("brightness", light);
        d.load(tag);
        return add(l, d, life);
    }

    /** Objet fantôme (toujours lumineux) centré en {@code x, y, z}, retiré au bout de {@code life} ticks. */
    public static Display.ItemDisplay item(ServerLevel l, double x, double y, double z, ItemStack st, float scale, int life) {
        Display.ItemDisplay d = EntityType.ITEM_DISPLAY.create(l);
        if (d == null) return null;
        d.moveTo(x, y, z, 0f, 0f);
        CompoundTag tag = d.saveWithoutId(new CompoundTag());
        tag.put("item", st.copyWithCount(1).save(new CompoundTag()));
        tag.putString("item_display", "fixed");
        tag.put("transformation", itemPose(new Vector3f(), new Quaternionf(), scale));
        CompoundTag light = new CompoundTag();
        light.putInt("sky", 15);
        light.putInt("block", 15);
        tag.put("brightness", light);
        d.load(tag);
        return add(l, d, life);
    }

    private static <T extends Display> T add(ServerLevel l, T d, int life) {
        d.addTag(TAG);
        ACTIVE.put(d.getUUID(), d);
        EXPIRE.put(d.getUUID(), tick + Math.max(1, life));
        l.addFreshEntity(d);
        return d;
    }

    /** Rend un affichage pleinement lumineux (lueur d'alerte, flammes). */
    public static void bright(Display d) {
        if (d == null || d.isRemoved()) return;
        CompoundTag tag = d.saveWithoutId(new CompoundTag());
        CompoundTag light = new CompoundTag();
        light.putInt("sky", 15);
        light.putInt("block", 15);
        tag.put("brightness", light);
        d.load(tag);
    }

    /** Anime vers une nouvelle pose, interpolée côté client sur {@code duration} ticks. */
    public static void animate(Display d, CompoundTag pose, int duration) {
        if (d == null || d.isRemoved()) return;
        CompoundTag tag = d.saveWithoutId(new CompoundTag());
        tag.put("transformation", pose);
        tag.putInt("interpolation_duration", Math.max(0, duration));
        tag.putInt("start_interpolation", 0);
        d.load(tag);
    }

    public static void remove(Display d) {
        if (d == null) return;
        ACTIVE.remove(d.getUUID());
        EXPIRE.remove(d.getUUID());
        if (!d.isRemoved()) d.discard();
    }

    // ─── Boucle et nettoyage ───

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        tick++;
        if (!STEPS.isEmpty()) {
            List<Step> due = new ArrayList<>();
            Iterator<Step> it = STEPS.iterator();
            while (it.hasNext()) {
                Step s = it.next();
                if (s.at <= tick) { due.add(s); it.remove(); }
            }
            for (Step s : due) {
                try { s.r.run(); } catch (Exception ex) { WaveSurvivorMod.LOGGER.warn("[ShowFx] étape d'animation en erreur", ex); }
            }
        }
        if (!EXPIRE.isEmpty()) {
            Iterator<Map.Entry<UUID, Long>> it = EXPIRE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Long> en = it.next();
                if (en.getValue() > tick) continue;
                it.remove();
                Display d = ACTIVE.remove(en.getKey());
                if (d != null && !d.isRemoved()) d.discard();
            }
        }
    }

    /** Un affichage d'animation qui réapparaît (chunk rechargé après un arrêt) est supprimé. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        Entity en = e.getEntity();
        if (e.getLevel().isClientSide || !(en instanceof Display)) return;
        if (en.getTags().contains(TAG) && !ACTIVE.containsKey(en.getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        for (Display d : ACTIVE.values()) if (!d.isRemoved()) d.discard();
        ACTIVE.clear();
        EXPIRE.clear();
        STEPS.clear();
    }
}
