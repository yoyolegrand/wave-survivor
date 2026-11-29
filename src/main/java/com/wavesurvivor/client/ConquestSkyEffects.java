package com.wavesurvivor.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 2.2 — Ciel de la Conquête (dimension wavesurvivor:conquest), textures de Claude chat (docs/conquete/ciel, rendu cible planche_finale.jpg).
 * Calques, dans l'ordre : fond en cube (sky_&lt;ambiance&gt;.png, atlas 1152 × 768), mer de nuages sous la caméra (sea_&lt;ambiance&gt;.png,
 * défile lentement, s'efface au loin), anneau d'îles flottantes lointaines teinté par la roche de l'ambiance (islands.png, tourne très
 * lentement), éclairs factices (warlord, orage). L'ambiance vient du serveur ({@link com.wavesurvivor.network.ConquestSkyPacket}) ;
 * fondu de 100 ticks (ciel, mer, teinte des îles, brouillard). Particules d'ambiance autour du joueur.
 * Option client : config/wavesurvivor/client_options.json › {"conquestSky": false} = ambiance « conquete » fixe, sans éclairs ni particules.
 */
@OnlyIn(Dist.CLIENT)
public class ConquestSkyEffects extends DimensionSpecialEffects {

    public static final ResourceLocation ID = new ResourceLocation(WaveSurvivorMod.MODID, "conquest");

    static final String[] MOODS = {"conquete", "sanctuaire", "maudite", "warlord", "orage", "tresor", "campement", "pacte"};
    // Couleurs (docs/conquete/ciel/moods.json) : brouillard, roche des îles
    private static final int[] FOG = {0xE2C4AA, 0xECE8EC, 0x6E785E, 0x8A2A14, 0x5A5E6E, 0xF0D8A8, 0x6A5068, 0x5A2450};
    private static final int[] ROCK = {0x5C5C78, 0x96AABE, 0x281E38, 0x1E0E0E, 0x242834, 0x6A6478, 0x2A2840, 0x1E0E26};
    private static final int WARLORD = 3, ORAGE = 4;

    private static final ResourceLocation[] SKY = new ResourceLocation[MOODS.length], SEA = new ResourceLocation[MOODS.length];
    private static final ResourceLocation ISLANDS = tex("islands"), LIGHTNING = tex("lightning");
    static {
        for (int i = 0; i < MOODS.length; i++) {
            SKY[i] = tex("sky_" + MOODS[i]);
            SEA[i] = tex("sea_" + MOODS[i]);
        }
    }

    private static ResourceLocation tex(String n) {
        return new ResourceLocation(WaveSurvivorMod.MODID, "textures/environment/conquest/" + n + ".png");
    }

    private static final double FADE = 100.0;
    private static final float CUBE = 50f, ISLAND_R = 45f;
    /**
     * Mer de nuages : la fiche la place à y = −20, de −400 à +400, fondu de 150 à 400. Tout le ciel étant centré sur la caméra, on la
     * dessine à l'échelle 1/5 (même image à l'écran) pour rester dans le plan lointain même à petite distance de rendu.
     */
    private static final float SEA_SCALE = 0.2f, SEA_Y = -20f, SEA_HALF = 400f, SEA_NEAR = 150f, SEA_TILE = 60f;
    private static final double SEA_SPEED = 0.0004, ISLAND_TURN = 72000.0;

    // État côté client
    private static int cur = 0, prev = 0;
    private static double changeAt = -1e9;
    private static Boolean animated = null;
    private static ClientLevel lastLevel = null;
    // Éclair en cours : fin, lacet, tangage ; prochain éclair ; tonnerre programmé
    private static double boltUntil = -1, nextBolt = -1, thunderAt = -1, flashUntil = -1;
    private static float boltYaw, boltPitch;

    public ConquestSkyEffects() {
        super(Float.NaN, false, SkyType.NONE, true, false);   // pas de nuages vanilla, éclairage constant
    }

    // ─── Réception de l'ambiance ───

    public static void receive(String mood, boolean instant) {
        int idx = 0;
        for (int i = 0; i < MOODS.length; i++) if (MOODS[i].equalsIgnoreCase(mood)) idx = i;
        ClientLevel l = Minecraft.getInstance().level;
        if (instant || l == null) {
            cur = prev = idx;
            changeAt = -1e9;
            return;
        }
        if (idx == cur) return;
        double now = l.getGameTime();
        prev = fade(now) < 0.5 ? prev : cur;
        cur = idx;
        changeAt = now;
    }

    private static float fade(double now) {
        double x = Math.max(0, Math.min(1, (now - changeAt) / FADE));
        return (float) (x * x * (3 - 2 * x));
    }

    private static boolean animated() {
        Boolean a = animated;
        if (a != null) return a;
        a = true;
        Path f = FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("client_options.json");
        try {
            if (Files.exists(f)) {
                JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
                if (o.has("conquestSky")) a = o.get("conquestSky").getAsBoolean();
            }
        } catch (Exception ignored) { }
        animated = a;
        return a;
    }

    static boolean inConquest() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().location().equals(ID);
    }

    /** Ambiances affichées (sans option : conquete fixe). */
    private static int curMood() { return animated() ? cur : 0; }

    private static int prevMood() { return animated() ? prev : 0; }

    /** Part de l'orage ou du warlord dans l'ambiance affichée (0 … 1, suit le fondu). */
    private static float stormy(double now) {
        if (!animated()) return 0;
        float f = fade(now);
        float a = prev == WARLORD || prev == ORAGE ? 1 : 0, b = cur == WARLORD || cur == ORAGE ? 1 : 0;
        return a + (b - a) * f;
    }

    // ─── Effets de dimension ───

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) { return color; }

    @Override
    public boolean isFoggyAt(int x, int y) { return false; }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera,
                             Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        draw(level, partialTick, poseStack.last().pose());
        drawnByHook = true;
        logPath("renderSky");
        return true;
    }

    /** Ciel déjà dessiné par le crochet de dimension cette image ? Sinon le relais (AFTER_SKY) s'en charge. */
    private static boolean drawnByHook;
    private static String loggedPath;

    private static void logPath(String path) {
        if (path.equals(loggedPath)) return;
        loggedPath = path;
        WaveSurvivorMod.LOGGER.info("[Conquête] Ciel dessiné par : {}", path);
    }

    /** Dessin du ciel (crochet de dimension, ou relais si un autre mod l'a court-circuité). */
    private static void draw(ClientLevel level, float partialTick, Matrix4f m) {
        if (level != lastLevel) {
            lastLevel = level;
            animated = null;
            nextBolt = boltUntil = thunderAt = flashUntil = -1;
        }
        double now = level.getGameTime() + partialTick;
        int pm = prevMood(), cm = curMood();
        float f = animated() ? fade(now) : 1f;
        float flash = now < flashUntil ? 1.4f : 1f;

        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 1. Fond en cube : l'ancien, puis le nouveau par-dessus (éclair : ciel × 1,4)
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        if (f < 1f) cube(m, SKY[pm], 1f, flash);
        cube(m, SKY[cm], f, flash);

        // 2. Mer de nuages : l'ancienne puis la nouvelle (alpha f), défilement lent en x
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        float scroll = (float) ((now * SEA_SPEED) % 1.0);
        if (f < 1f) sea(m, SEA[pm], scroll, 1f, flash);
        sea(m, SEA[cm], scroll, f, flash);

        // 3. Anneau d'îles flottantes : roche de l'ambiance × 1,6 (mêlée pendant le fondu), 1 tour en 72 000 ticks
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        float[] rp = rgb(ROCK[pm]), rc = rgb(ROCK[cm]);
        float k = 1.6f * flash;
        islands(m, Math.min(1f, lerp(rp[0], rc[0], f) * k), Math.min(1f, lerp(rp[1], rc[1], f) * k), Math.min(1f, lerp(rp[2], rc[2], f) * k),
                2 * Math.PI * (now % ISLAND_TURN) / ISLAND_TURN);

        // 4. Éclair (warlord, orage) : panneau fixe dans le ciel, additif
        if (now < boltUntil) {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            bolt(m);
            RenderSystem.defaultBlendFunc();
        }

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static float[] rgb(int c) { return new float[]{(c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f}; }

    // Faces du cube : même disposition que la Faille (haut, bas, nord / sud, est, ouest)
    private static final int[][] FACES = {
            {0, 0, 0, 1, 0, 1, 0, 0, 0, 0, 1},     // haut
            {1, 0, 0, -1, 0, 1, 0, 0, 0, 0, -1},   // bas
            {2, 0, 0, 0, -1, -1, 0, 0, 0, -1, 0},  // nord
            {0, 1, 0, 0, 1, 1, 0, 0, 0, -1, 0},    // sud
            {1, 1, 1, 0, 0, 0, 0, -1, 0, -1, 0},   // est
            {2, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0},   // ouest
    };

    private static void cube(Matrix4f m, ResourceLocation tex, float alpha, float bright) {
        if (alpha <= 0.002f) return;
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShaderColor(bright, bright, bright, alpha);
        float in = 0.5f / 1152f, inV = 0.5f / 768f;   // demi-pixel : pas de couture entre les cases
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        int[][] corners = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
        for (int[] fc : FACES) {
            for (int[] uv : corners) {
                int u = uv[0], v = uv[1];
                float x = (fc[2] + u * fc[5] + v * fc[8]) * CUBE;
                float y = (fc[3] + u * fc[6] + v * fc[9]) * CUBE;
                float z = (fc[4] + u * fc[7] + v * fc[10]) * CUBE;
                float tu = (fc[0] + (u + 1) / 2f) / 3f + (u < 0 ? in : -in);
                float tv = (fc[1] + (v + 1) / 2f) / 2f + (v < 0 ? inV : -inV);
                bb.vertex(m, x, y, z).uv(tu, tv).endVertex();
            }
        }
        BufferUploader.drawWithShader(bb.end());
    }

    /** Mer de nuages : grille horizontale, UV = position / 60 + défilement, alpha 1 jusqu'à 150 puis 0 à 400 (par sommet). */
    private static void sea(Matrix4f m, ResourceLocation tex, float scroll, float alpha, float bright) {
        if (alpha <= 0.002f) return;
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShaderColor(bright, bright, bright, 1f);
        int n = 32;
        float step = 2 * SEA_HALF / n;
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) {
                float x0 = -SEA_HALF + i * step, z0 = -SEA_HALF + j * step, x1 = x0 + step, z1 = z0 + step;
                seaVertex(bb, m, x0, z0, scroll, alpha);
                seaVertex(bb, m, x0, z1, scroll, alpha);
                seaVertex(bb, m, x1, z1, scroll, alpha);
                seaVertex(bb, m, x1, z0, scroll, alpha);
            }
        BufferUploader.drawWithShader(bb.end());
    }

    private static void seaVertex(BufferBuilder bb, Matrix4f m, float x, float z, float scroll, float alpha) {
        double d = Math.sqrt(x * x + z * z);
        float a = (float) Math.max(0, Math.min(1, (SEA_HALF - d) / (SEA_HALF - SEA_NEAR))) * alpha;
        bb.vertex(m, x * SEA_SCALE, SEA_Y * SEA_SCALE, z * SEA_SCALE).uv(x / SEA_TILE + scroll, z / SEA_TILE).color(1f, 1f, 1f, a).endVertex();
    }

    /** Anneau d'îles : cylindre ouvert de −3° à +9° de tangage, texture répétée 3 fois sur 360°, v = 0 en haut. */
    private static void islands(Matrix4f m, float r, float g, float b, double turn) {
        RenderSystem.setShaderTexture(0, ISLANDS);
        RenderSystem.setShaderColor(r, g, b, 1f);
        float yTop = (float) (ISLAND_R * Math.tan(Math.toRadians(9))), yBot = (float) (ISLAND_R * Math.tan(Math.toRadians(-3)));
        int n = 96;
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < n; i++) {
            double a0 = 2 * Math.PI * i / n + turn, a1 = 2 * Math.PI * (i + 1) / n + turn;
            float x0 = (float) (Math.sin(a0) * ISLAND_R), z0 = (float) (Math.cos(a0) * ISLAND_R);
            float x1 = (float) (Math.sin(a1) * ISLAND_R), z1 = (float) (Math.cos(a1) * ISLAND_R);
            float u0 = 3f * i / n, u1 = 3f * (i + 1) / n;
            bb.vertex(m, x0, yTop, z0).uv(u0, 0f).endVertex();
            bb.vertex(m, x0, yBot, z0).uv(u0, 1f).endVertex();
            bb.vertex(m, x1, yBot, z1).uv(u1, 1f).endVertex();
            bb.vertex(m, x1, yTop, z1).uv(u1, 0f).endVertex();
        }
        BufferUploader.drawWithShader(bb.end());
    }

    /** Direction (lacet 0 = sud +Z, 90 = est +X ; tangage vers le haut) × rayon. */
    private static float[] dir(double yawDeg, double pitchDeg, float r) {
        double y = Math.toRadians(yawDeg), p = Math.toRadians(pitchDeg);
        return new float[]{(float) (Math.cos(p) * Math.sin(y) * r), (float) (Math.sin(p) * r), (float) (Math.cos(p) * Math.cos(y) * r)};
    }

    /** Éclair : 6° de large × 24° de haut, fixe dans le ciel (posé sur la sphère). */
    private static void bolt(Matrix4f m) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, LIGHTNING);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        int ny = 6;
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int j = 0; j < ny; j++) {
            float va = (float) j / ny, vb = (float) (j + 1) / ny;
            boltVertex(bb, m, 0, va);
            boltVertex(bb, m, 0, vb);
            boltVertex(bb, m, 1, vb);
            boltVertex(bb, m, 1, va);
        }
        BufferUploader.drawWithShader(bb.end());
    }

    private static void boltVertex(BufferBuilder bb, Matrix4f m, float u, float v) {
        float[] p = dir(boltYaw + (u - 0.5) * 6, boltPitch + (0.5 - v) * 24, CUBE * 0.95f);
        bb.vertex(m, p[0], p[1], p[2]).uv(u, v).endVertex();
    }

    // ─── Enregistrement (bus du mod) ───

    @Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ConquestSkyRegistration {
        private ConquestSkyRegistration() {}

        @SubscribeEvent
        public static void register(RegisterDimensionSpecialEffectsEvent e) {
            e.register(ID, new ConquestSkyEffects());
        }
    }

    // ─── Brouillard, éclairs, particules (bus Forge) ───

    @Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Ambient {
        private Ambient() {}

        /**
         * Relais : si le crochet de dimension n'a pas tourné cette image (un autre mod a court-circuité le ciel), on dessine le ciel ici,
         * juste après l'étape du ciel (rien n'est encore écrit dans le tampon de profondeur).
         */
        @SubscribeEvent
        public static void afterSky(net.minecraftforge.client.event.RenderLevelStageEvent e) {
            if (e.getStage() != net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) return;
            if (drawnByHook) { drawnByHook = false; return; }
            if (!inConquest()) return;
            ClientLevel l = Minecraft.getInstance().level;
            draw(l, e.getPartialTick(), e.getPoseStack().last().pose());
            logPath("AFTER_SKY (relais)");
        }

        @SubscribeEvent
        public static void fogColor(ViewportEvent.ComputeFogColor e) {
            if (!inConquest()) return;
            ClientLevel l = Minecraft.getInstance().level;
            float f = animated() ? fade(l.getGameTime() + e.getPartialTick()) : 1f;
            float[] a = rgb(FOG[prevMood()]), b = rgb(FOG[curMood()]);
            e.setRed(lerp(a[0], b[0], f));
            e.setGreen(lerp(a[1], b[1], f));
            e.setBlue(lerp(a[2], b[2], f));
        }

        /** Warlord et orage : brouillard un peu plus proche (fin × 0,8, suit le fondu). */
        @SubscribeEvent
        public static void fogDistance(ViewportEvent.RenderFog e) {
            if (!inConquest()) return;
            float s = stormy(Minecraft.getInstance().level.getGameTime() + e.getPartialTick());
            if (s <= 0) return;
            e.setFarPlaneDistance(e.getFarPlaneDistance() * (1f - 0.2f * s));
            e.setCanceled(true);
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END || !inConquest()) return;
            Minecraft mc = Minecraft.getInstance();
            ClientLevel l = mc.level;
            LocalPlayer p = mc.player;
            if (l == null || p == null || mc.isPaused() || !animated()) return;
            double now = l.getGameTime();
            RandomSource rng = l.random;
            // Éclairs : toutes les 8 à 20 s, panneau 4 ticks, flash 2 ticks, tonnerre lointain 1 à 2 s après
            boolean storm = cur == WARLORD || cur == ORAGE;
            if (storm) {
                if (nextBolt < 0) nextBolt = now + 160 + rng.nextInt(240);
                if (now >= nextBolt) {
                    boltYaw = rng.nextFloat() * 360f;
                    boltPitch = 10f + rng.nextFloat() * 35f;
                    boltUntil = now + 4;
                    flashUntil = now + 2;
                    thunderAt = now + 20 + rng.nextInt(21);
                    nextBolt = now + 160 + rng.nextInt(241);
                }
            } else nextBolt = -1;
            if (thunderAt > 0 && now >= thunderAt) {
                thunderAt = -1;
                l.playLocalSound(p.getX(), p.getY() + 20, p.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.4f, 0.6f, false);
            }
            particles(l, p, rng);
        }

        /** Quelques particules par tick autour du joueur (rayon 16), selon l'ambiance. */
        private static void particles(ClientLevel l, LocalPlayer p, RandomSource rng) {
            int mood = cur;
            int n = switch (mood) {
                case 1, 2, 7 -> 2;   // sanctuaire, maudite, pacte
                case 3 -> 4;         // warlord : cendres
                case 4 -> 10;        // orage : pluie
                default -> 0;
            };
            for (int i = 0; i < n; i++) {
                double x = p.getX() + (rng.nextDouble() * 2 - 1) * 16, z = p.getZ() + (rng.nextDouble() * 2 - 1) * 16;
                double y = p.getY() + (rng.nextDouble() * 2 - 1) * 6;
                ParticleOptions type;
                double vx = 0, vy = 0, vz = 0;
                switch (mood) {
                    case 1 -> { type = rng.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.WHITE_ASH; vy = 0.005; vx = (rng.nextDouble() - 0.5) * 0.01; }
                    case 2 -> type = rng.nextBoolean() ? ParticleTypes.WITCH : ParticleTypes.PORTAL;
                    case 3 -> {
                        type = rng.nextInt(40) == 0 ? ParticleTypes.LAVA : ParticleTypes.ASH;
                        if (type == ParticleTypes.LAVA) y = p.getY() + rng.nextDouble() * 3;
                    }
                    case 4 -> { type = ParticleTypes.FALLING_WATER; y = p.getY() + 6 + rng.nextDouble() * 8; }
                    case 7 -> type = rng.nextBoolean() ? ParticleTypes.PORTAL : new DustParticleOptions(new Vector3f(0.55f, 0.2f, 0.6f), 1.1f);
                    default -> { continue; }
                }
                l.addParticle(type, x, y, z, vx, vy, vz);
            }
        }
    }
}
