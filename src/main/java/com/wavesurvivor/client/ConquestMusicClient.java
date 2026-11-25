package com.wavesurvivor.client;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — MUSIQUE DE LA CONQUÊTE (côté client) : joue le morceau du contexte envoyé par le serveur, coupe la musique vanilla tant
 * qu'elle est active, fondu enchaîné (2 s) au changement de lieu, courte pause entre deux morceaux. Volume = curseur « Musique ».
 *
 * Morceaux : {@code assets/wavesurvivor/sounds/music/conquest/<contexte>.ogg} (variantes {@code <contexte>_2.ogg} … {@code _4.ogg}),
 * lus directement (pas besoin de sounds.json) ; un pack de ressources peut aussi les fournir. Sans fichier : musique vanilla proche.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ConquestMusicClient {

    private ConquestMusicClient() {}

    private static final int FADE = 40;
    private static String ctx = "";
    private static Track playing;
    private static int gap;
    private static final RandomSource RNG = RandomSource.create();

    public static void set(String c) {
        if (c == null) c = "";
        if (c.equals(ctx)) return;
        ctx = c;
        if (playing != null) playing.fadeOut();   // fondu de sortie, le suivant démarre aussitôt
        playing = null;
        gap = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (ctx.isEmpty() || mc.level == null) return;
        mc.getMusicManager().stopPlaying();   // pas de musique vanilla par-dessus
        if (playing != null && (playing.isStopped() || !mc.getSoundManager().isActive(playing))) {
            if (playing.started) { playing = null; gap = 60 + RNG.nextInt(80); }   // fin du morceau : pause de 3 à 7 s
        }
        if (playing == null) {
            if (gap > 0) { gap--; return; }
            playing = track(ctx);
            if (playing != null) mc.getSoundManager().play(playing);
        } else playing.started = true;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { set(""); }

    // ─── Choix du morceau ───

    private static Track track(String c) {
        List<ResourceLocation> files = new ArrayList<>();
        addFiles(files, c);
        if (files.isEmpty() && c.startsWith("fortress_")) addFiles(files, "fortress");   // thème sans morceau : morceau générique de forteresse
        if (!files.isEmpty()) return new Track(files.get(RNG.nextInt(files.size())), null);
        return new Track(null, vanilla(c));
    }

    private static void addFiles(List<ResourceLocation> out, String c) {
        var rm = Minecraft.getInstance().getResourceManager();
        for (int i = 1; i <= 4; i++) {
            String name = "music/conquest/" + c + (i == 1 ? "" : "_" + i);
            if (rm.getResource(new ResourceLocation(WaveSurvivorMod.MODID, "sounds/" + name + ".ogg")).isPresent())
                out.add(new ResourceLocation(WaveSurvivorMod.MODID, name));
        }
    }

    /** Musique vanilla la plus proche de l'ambiance (en attendant les morceaux du mod). */
    private static SoundEvent vanilla(String c) {
        Holder<SoundEvent> h = switch (c) {
            case "fortress_nether" -> SoundEvents.MUSIC_BIOME_CRIMSON_FOREST;
            case "fortress_frost" -> SoundEvents.MUSIC_BIOME_FROZEN_PEAKS;
            case "fortress_desert" -> SoundEvents.MUSIC_BIOME_DESERT;
            case "fortress_rift", "altar" -> SoundEvents.MUSIC_END;
            case "fortress_ruins" -> SoundEvents.MUSIC_BIOME_LUSH_CAVES;
            case "boss" -> SoundEvents.MUSIC_DRAGON;
            case "warlord" -> SoundEvents.MUSIC_BIOME_SOUL_SAND_VALLEY;
            case "warlord_boss" -> SoundEvents.MUSIC_BIOME_BASALT_DELTAS;
            case "garden" -> SoundEvents.MUSIC_BIOME_CHERRY_GROVE;
            case "trap" -> SoundEvents.MUSIC_BIOME_BASALT_DELTAS;
            case "camp" -> SoundEvents.MUSIC_BIOME_MEADOW;
            default -> c.startsWith("fortress") ? SoundEvents.MUSIC_BIOME_DEEP_DARK : SoundEvents.MUSIC_BIOME_MEADOW;
        };
        return h.value();
    }

    // ─── Piste jouée (fondu d'entrée / de sortie) ───

    private static final class Track extends AbstractTickableSoundInstance {
        private final ResourceLocation file;
        private float target = 1f;
        private boolean out;
        boolean started;

        Track(ResourceLocation file, SoundEvent vanilla) {
            super(vanilla != null ? vanilla : SoundEvent.createVariableRangeEvent(new ResourceLocation(WaveSurvivorMod.MODID, "music.conquest")),
                    SoundSource.MUSIC, RandomSource.create());
            this.file = file;
            this.looping = false;
            this.delay = 0;
            this.volume = 0.01f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        void fadeOut() { out = true; }

        @Override
        public WeighedSoundEvents resolve(SoundManager m) {
            if (file == null) return super.resolve(m);
            this.sound = new Sound(file.toString(), ConstantFloat.of(1f), ConstantFloat.of(1f), 1, Sound.Type.FILE, true, false, 16);
            return new WeighedSoundEvents(getLocation(), null);
        }

        @Override
        public void tick() {
            if (out) {
                volume -= target / FADE;
                if (volume <= 0.01f) stop();
            } else if (volume < target) volume = Math.min(target, volume + target / FADE);
        }
    }
}
