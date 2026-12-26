package com.wavesurvivor.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.TauntCinePacket;
import com.wavesurvivor.network.TitanCinePackets;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 2.4 — Côté client de la provocation du Boss : une caméra séparée du joueur (entité connue du client seul) part de ses yeux, suit
 * les étapes du paquet, puis revient. Bandes noires, nom du Boss, réplique ; maintenir S'accroupir passe la scène.
 * Option client : config/wavesurvivor/client_options.json › {"conquestTaunt": false} = jamais de scène pour ce joueur (relu à chaque île).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TauntCineClient {

    private static final int HOLD = 12;
    private static TauntCinePacket p;
    private static Cam cam;
    private static CameraType oldType;
    private static int tick, held;
    private static Vec3 fromEye;
    private static float fromYaw, fromPitch;

    private TauntCineClient() {}

    /** Caméra : même hauteur d'yeux qu'un joueur, pour que la vue ne saute ni au départ ni au retour. */
    private static final class Cam extends Display.ItemDisplay {
        Cam(ClientLevel l) { super(EntityType.ITEM_DISPLAY, l); }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions d) { return 1.62f; }

        /** Prochaine position ; l'ancienne reste pour l'interpolation entre deux ticks, sauf changement de plan. */
        void to(Vec3 eye, float yaw, float pitch, boolean cut) {
            xo = getX(); yo = getY(); zo = getZ();
            yRotO = getYRot(); xRotO = getXRot();
            setPos(eye.x, eye.y - 1.62, eye.z);
            setYRot(cut ? yaw : yRotO + Mth.wrapDegrees(yaw - yRotO));
            setXRot(pitch);
            if (cut) {
                xo = getX(); yo = getY(); zo = getZ();
                yRotO = getYRot(); xRotO = pitch;
            }
            xOld = xo; yOld = yo; zOld = zo;
        }
    }

    public static boolean active() { return p != null; }

    public static void onPacket(TauntCinePacket pkt) {
        stop();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (pkt.keys.isEmpty() || me == null || mc.level == null) return;
        if (!enabled()) {
            NetworkHandler.CHANNEL.sendToServer(new TitanCinePackets.Skip());
            return;
        }
        p = pkt;
        tick = 0;
        held = 0;
        fromEye = me.getEyePosition();
        fromYaw = me.getYRot();
        fromPitch = me.getXRot();
        cam = new Cam(mc.level);
        cam.to(fromEye, fromYaw, fromPitch, true);
        oldType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
    }

    /** Rend la vue au joueur (fin, passage, mort, changement de monde). */
    private static void stop() {
        if (p == null) return;
        Minecraft mc = Minecraft.getInstance();
        p = null;
        if (oldType != null) mc.options.setCameraType(oldType);
        oldType = null;
        if (mc.player != null && mc.getCameraEntity() == cam) mc.setCameraEntity(mc.player);
        cam = null;
    }

    private static boolean enabled() {
        Path f = FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("client_options.json");
        try {
            if (Files.exists(f)) {
                JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
                if (o.has("conquestTaunt")) return o.get("conquestTaunt").getAsBoolean();
            }
        } catch (Exception ignored) { }
        return true;
    }

    private static float smooth(float f) { f = Mth.clamp(f, 0f, 1f); return f * f * (3 - 2 * f); }

    private static float yaw(Vec3 d) { return (float) Math.toDegrees(Math.atan2(-d.x, d.z)); }

    private static float pitch(Vec3 d) { return (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())); }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || p == null) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || mc.level == null || cam.level() != mc.level || !me.isAlive() || mc.getCameraEntity() != cam) { stop(); return; }
        if (mc.isPaused()) return;
        tick++;
        held = mc.options.keyShift.isDown() ? held + 1 : 0;
        if (held >= HOLD) {
            NetworkHandler.CHANNEL.sendToServer(new TitanCinePackets.Skip());
            stop();
            return;
        }
        if (tick >= p.total) { stop(); return; }
        move(me);
    }

    /** Position et direction de la caméra à cet instant. */
    private static void move(LocalPlayer me) {
        List<TauntCinePacket.Key> ks = p.keys;
        TauntCinePacket.Key first = ks.get(0), last = ks.get(ks.size() - 1);
        if (tick < first.at()) {   // départ : des yeux du joueur vers la façade, en montant
            float k = tick / (float) first.at(), s = smooth(k);
            Vec3 pos = fromEye.lerp(first.pos(), s).add(0, Math.sin(Math.PI * s) * 3, 0), d = first.look().subtract(pos);
            float t = smooth(k * 1.5f);
            cam.to(pos, Mth.rotLerp(t, fromYaw, yaw(d)), Mth.lerp(t, fromPitch, pitch(d)), false);
            return;
        }
        if (tick >= last.at()) {   // retour dans les yeux du joueur
            float k = (tick - last.at()) / (float) Math.max(1, p.total - 1 - last.at()), s = smooth(k);
            Vec3 pos = last.pos().lerp(me.getEyePosition(), s).add(0, Math.sin(Math.PI * s) * 3, 0), d = last.look().subtract(last.pos());
            cam.to(pos, Mth.rotLerp(s, yaw(d), me.getYRot()), Mth.lerp(s, pitch(d), me.getXRot()), last.cut() && tick == last.at());
            return;
        }
        int i = 0;
        while (i + 1 < ks.size() && ks.get(i + 1).at() <= tick) i++;
        TauntCinePacket.Key a = ks.get(i), b = ks.get(i + 1);
        boolean cut = a.cut() && tick == a.at();
        float s = b.cut() ? 0 : smooth((tick - a.at()) / (float) Math.max(1, b.at() - a.at()));
        Vec3 pos = a.pos().lerp(b.pos(), s), d = a.look().lerp(b.look(), s).subtract(pos);
        cam.to(pos, yaw(d), pitch(d), cut);
    }

    /** Joueur figé pendant la scène. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent ev) {
        if (p == null) return;
        var in = ev.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.jumping = false;
        in.shiftKeyDown = false;
        in.up = in.down = in.left = in.right = false;
    }

    /** Ni frappe ni pose : le viseur est au bout de la caméra, pas devant le joueur. */
    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered ev) {
        if (p == null) return;
        ev.setSwingHand(false);
        ev.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent ev) { if (p != null) ev.setCanceled(true); }

    /** Aucun nom flottant (joueurs, Boss) dans le champ : le Boss a son générique. */
    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent ev) {
        if (p != null) ev.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    /** Seuls le chat et les sous-titres restent à l'écran. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onOverlay(RenderGuiOverlayEvent.Pre ev) {
        if (p == null || ev.getOverlay() == VanillaGuiOverlay.CHAT_PANEL.type() || ev.getOverlay() == VanillaGuiOverlay.SUBTITLES.type()) return;
        ev.setCanceled(true);
    }

    /** Bandes noires, nom du Boss, réplique, indication pour passer. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post ev) {
        if (p == null) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = ev.getGuiGraphics();
        int w = ev.getWindow().getGuiScaledWidth(), h = ev.getWindow().getGuiScaledHeight();
        float t = tick + ev.getPartialTick(), slide = smooth(t / 20f) * (1f - smooth((t - (p.total - 16f)) / 16f));
        int bar = (int) (h * 0.13f * slide);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float a = fade(t, p.nameAt, p.quoteAt);
        if (a > 0.05f) {   // nom : grand, au tiers bas, filet doré et sous-titre
            int alpha = (int) (a * 255) << 24, y = (int) (h * 0.66f), nw = mc.font.width(p.name);
            float sc = Math.min(2.6f, w * 0.8f / Math.max(1, nw));
            g.pose().pushPose();
            g.pose().translate(w / 2f, y, 0);
            g.pose().scale(sc, sc, 1);
            g.drawString(mc.font, p.name, -nw / 2, 0, alpha | 0xFFFFFF, true);
            g.pose().popPose();
            int half = (int) (nw * sc / 2 * smooth((t - p.nameAt) / 14f)) + 10, ly = y + (int) (9 * sc) + 3;
            g.fill(w / 2 - half, ly, w / 2 + half, ly + 1, alpha | 0xD9A441);
            veil(g, w / 2, ly + 6, mc.font.width(p.sub), a);
            g.drawCenteredString(mc.font, p.sub, w / 2, ly + 6, alpha | 0xE8E0D0);
        }
        a = fade(t, p.quoteAt, p.keys.get(p.keys.size() - 1).at());
        if (a > 0.05f) {   // réplique du Boss, juste au-dessus de la bande du bas
            List<FormattedCharSequence> lines = mc.font.split(p.quote, (int) (w * 0.7f));
            int y = h - (int) (h * 0.13f) - 14 - 11 * lines.size();
            for (FormattedCharSequence s : lines) { veil(g, w / 2, y, mc.font.width(s), a); g.drawCenteredString(mc.font, s, w / 2, y, ((int) (a * 255) << 24) | 0xFFE9C0); y += 11; }
        }
        if (slide > 0.5f)
            g.drawCenteredString(mc.font, Component.literal(com.wavesurvivor.i18n.WSLang.t("cine.skip_hint")
                    + (held > 0 ? " §8[§f" + "|".repeat(held * 10 / HOLD) + "§0" + "|".repeat(10 - held * 10 / HOLD) + "§8]" : "")), w / 2, h - bar + 6, 0xFFFFFFFF);
    }

    /** Voile sombre derrière une ligne : lisible sur la neige comme sur le ciel. */
    private static void veil(GuiGraphics g, int cx, int y, int tw, float a) { g.fill(cx - tw / 2 - 5, y - 1, cx + tw / 2 + 5, y + 10, (int) (a * 130) << 24); }

    private static float fade(float t, int from, int to) { return smooth((t - from) / 8f) * (1f - smooth((t - (to - 6f)) / 6f)); }
}
