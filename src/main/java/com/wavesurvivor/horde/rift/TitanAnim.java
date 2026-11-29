package com.wavesurvivor.horde.rift;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 2.2 — ANIMATIONS D'UN TITAN VENU D'UN AUTRE MOD. Quand le Titan lance une compétence, on peut lui faire jouer une de SES animations :
 * réglage {@code titanAnimations} (compétence → animation) de la Faille. Formats :
 * <ul>
 *   <li>« NOM » : animation LionfishAPI (bibliothèque des boss de L_Ender's Cataclysm), champ statique de la classe de l'entité
 *   (ex. Ignis : MAGIC_ATTACK, SMASH, EARTH_SHUDDERS_ATTACK…), jouée via {@code AnimationHandler.INSTANCE.sendAnimationMessage} ;</li>
 *   <li>« state:N » : appelle {@code setAttackState(N)} (boss Cataclysm plus récents).</li>
 * </ul>
 * Tout passe par réflexion (aucune dépendance). Sans réglage : préréglage livré pour l'entité (Ignis), sinon rien. Nos Titans (Dévoreur,
 * Colosse, Archonte) gardent leurs propres poses.
 */
final class TitanAnim {

    private TitanAnim() {}

    /** Préréglages livrés (utilisés si la horde n'a rien réglé), par identifiant d'entité. */
    static final Map<String, Map<String, String>> PRESETS = Map.of(
            "cataclysm:ignis", Map.ofEntries(
                    Map.entry(TitanSkills.METEORS, "MAGIC_ATTACK"),
                    Map.entry(TitanSkills.TRACKING, "MAGIC_ATTACK"),
                    Map.entry(TitanSkills.LAVA, "MAGIC_ATTACK"),
                    Map.entry(TitanSkills.GIANT, "ULTIMATE_ATTACK"),
                    Map.entry(TitanSkills.STOMP, "EARTH_SHUDDERS_ATTACK"),
                    Map.entry(TitanSkills.ROCK, "SMASH_IN_AIR"),
                    Map.entry(TitanSkills.BEAM, "POKE_ATTACK"),
                    Map.entry(TitanSkills.ROAR, "PHASE_2"),
                    Map.entry(TitanSkills.CHARGE, "BODY_CHECK_ATTACK1"),
                    Map.entry(TitanSkills.FIST, "SMASH"),
                    Map.entry(TitanSkills.BUILDING, "HORIZONTAL_SWING_ATTACK"),
                    Map.entry(TitanSkills.AVATARS, "PHASE_3")));

    private static final Set<String> WARNED = new HashSet<>();

    /** Réglage actif pour ce Titan : celui de la horde, sinon le préréglage de son entité (null si aucun). */
    static Map<String, String> mapFor(Entity titan, HordeConfigMultiData.RiftSettings rs) {
        if (rs != null && rs.titanAnimations != null && !rs.titanAnimations.isEmpty()) return rs.titanAnimations;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(titan.getType());
        return key == null ? null : PRESETS.get(key.toString());
    }

    /** Le Titan lance la compétence {@code name} (de type {@code type}) : son animation, s'il y en a une. */
    static void play(Entity titan, String type, String name, HordeConfigMultiData.RiftSettings rs) {
        if (titan == null || titan instanceof com.wavesurvivor.entity.RiftTitanEntity) return;
        Map<String, String> map = mapFor(titan, rs);
        if (map == null) return;
        String spec = name != null ? map.get(name) : null;
        if (spec == null || spec.isBlank()) spec = map.get(type);
        if (spec == null || spec.isBlank()) return;
        apply(titan, spec.trim());
    }

    /** Joue une animation (voir les formats). @return vrai si elle a pu être lancée */
    static boolean apply(Entity e, String spec) {
        try {
            if (spec.toLowerCase(java.util.Locale.ROOT).startsWith("state:")) {
                int n = Integer.parseInt(spec.substring(6).trim());
                Method m = find(e.getClass(), "setAttackState", int.class);
                if (m == null) throw new NoSuchMethodException("setAttackState(int)");
                m.invoke(e, n);
                return true;
            }
            Object anim = e.getClass().getField(spec).get(null);   // champ statique public (classe ou parents)
            Class<?> handler = Class.forName("com.github.L_Ender.lionfishapi.server.animation.AnimationHandler", false, e.getClass().getClassLoader());
            Class<?> animCls = Class.forName("com.github.L_Ender.lionfishapi.server.animation.Animation", false, e.getClass().getClassLoader());
            Object inst = handler.getField("INSTANCE").get(null);
            handler.getMethod("sendAnimationMessage", Entity.class, animCls).invoke(inst, e, anim);
            return true;
        } catch (Throwable t) {
            String k = e.getType() + "/" + spec;
            if (WARNED.add(k)) WaveSurvivorMod.LOGGER.warn("[Faille] Animation « {} » impossible sur {} : {}", spec,
                    BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()), t.toString());
            return false;
        }
    }

    private static Method find(Class<?> c, String name, Class<?>... args) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Method m = k.getDeclaredMethod(name, args);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) { }
        }
        return null;
    }
}
