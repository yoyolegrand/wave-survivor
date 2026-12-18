package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wavesurvivor.horde.kingdom.DefenseBlock;
import com.wavesurvivor.horde.kingdom.KingdomDefenses;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.BuildPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 2.3 — POSE PAR HOLOGRAMME (écran Construire) : le contour du bâtiment suit le regard (jusqu'à 24 blocs), avec son cercle de
 * portée au sol ; vert si la pose est possible (place libre, fondations, accès, dans la zone), rouge sinon (raison affichée).
 * Clic droit = poser (le serveur revérifie et prend le paiement) ; clic gauche ou Échap = annuler (une défense déplacée retourne
 * à sa place).
 */
@Mod.EventBusSubscriber(modid = com.wavesurvivor.WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BuildPlacement {

    private BuildPlacement() {}

    private static boolean active, waiting;
    private static String ctx;
    private static DefenseBlock.Kind kind;
    private static boolean move, circle;
    private static BlockPos center;
    private static int radius, range;
    private static BlockPos target;
    private static String reason;

    public static boolean active() { return active; }

    public static void start(String c, int k, boolean mv, long ctr, int r, boolean circ, int rng) {
        ctx = c;
        kind = DefenseBlock.Kind.values()[Math.max(0, Math.min(DefenseBlock.Kind.values().length - 1, k))];
        move = mv;
        center = BlockPos.of(ctr);
        radius = r;
        circle = circ;
        range = rng;
        active = true;
        waiting = false;
        Minecraft.getInstance().setScreen(null);
    }

    public static void onResult(boolean ok) {
        waiting = false;
        if (ok) active = false;
    }

    private static void stop(boolean tellServer) {
        if (active && tellServer) NetworkHandler.CHANNEL.sendToServer(new BuildPackets.Cancel());
        active = false;
        waiting = false;
    }

    /** Case visée et raison d'un refus (null = pose possible). */
    private static void aim(float pt) {
        Minecraft mc = Minecraft.getInstance();
        target = null;
        reason = null;
        if (mc.player == null || mc.level == null) return;
        HitResult hr = mc.player.pick(24.0, pt, false);
        if (!(hr instanceof BlockHitResult bhr) || hr.getType() != HitResult.Type.BLOCK) { reason = "build.aim"; return; }
        BlockPos p = bhr.getBlockPos();
        if (!mc.level.getBlockState(p).canBeReplaced()) p = p.relative(bhr.getDirection());
        target = p;
        double dx = p.getX() + 0.5 - (center.getX() + 0.5), dz = p.getZ() + 0.5 - (center.getZ() + 0.5);
        boolean inZone = circle ? dx * dx + dz * dz <= (double) radius * radius : Math.abs(dx) <= radius + 0.5 && Math.abs(dz) <= radius + 0.5;
        if (!inZone) { reason = "build.err.zone"; return; }
        reason = KingdomDefenses.footprintProblem(mc.level, kind, p);
    }

    @SubscribeEvent
    public static void buildRender(RenderLevelStageEvent e) {
        if (!active || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        aim(e.getPartialTick());
        if (target == null) return;
        boolean ok = reason == null;
        float r = ok ? 0.3f : 1f, g = ok ? 1f : 0.25f, b = 0.3f;
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(RenderType.lines());
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        LevelRenderer.renderLineBox(ps, vc, new AABB(target).deflate(0.002), r, g, b, 1f);
        for (BlockPos c : KingdomDefenses.colliderPositions(kind, target)) LevelRenderer.renderLineBox(ps, vc, new AABB(c).deflate(0.01), r, g, b, 0.45f);
        if (range > 0) {
            double cx = target.getX() + (kind == DefenseBlock.Kind.ARCHER ? 1.0 : 0.5), cz = target.getZ() + (kind == DefenseBlock.Kind.ARCHER ? 1.0 : 0.5);
            double y = target.getY() + 0.05;
            Matrix4f m = ps.last().pose();
            Matrix3f n = ps.last().normal();
            int seg = Math.max(32, range * 4);
            for (int i = 0; i < seg; i++) {
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
                float x0 = (float) (cx + Math.cos(a0) * range), z0 = (float) (cz + Math.sin(a0) * range);
                float x1 = (float) (cx + Math.cos(a1) * range), z1 = (float) (cz + Math.sin(a1) * range);
                float nx = x1 - x0, nz = z1 - z0, nl = (float) Math.max(1e-4, Math.sqrt(nx * nx + nz * nz));
                vc.vertex(m, x0, (float) y, z0).color(1f, 0.85f, 0.35f, 0.9f).normal(n, nx / nl, 0, nz / nl).endVertex();
                vc.vertex(m, x1, (float) y, z1).color(1f, 0.85f, 0.35f, 0.9f).normal(n, nx / nl, 0, nz / nl).endVertex();
            }
        }
        ps.popPose();
        buf.endBatch(RenderType.lines());
    }

    @SubscribeEvent
    public static void buildHud(RenderGuiEvent.Post e) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        var g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        String title = (move ? WSLang.t("build.moving") : WSLang.t("build.placing")) + " " + BuildScreen.kindItem(kind).getHoverName().getString();
        g.drawCenteredString(mc.font, "§6" + title, w / 2, h - 82, 0xFFFFFFFF);
        String line = waiting ? "§7" + WSLang.t("build.waiting") : reason == null ? "§a" + WSLang.t("build.place_hint") : "§c" + WSLang.t(reason).replaceAll("§.", "");
        g.drawCenteredString(mc.font, line, w / 2, h - 71, 0xFFFFFFFF);
        g.drawCenteredString(mc.font, "§8" + WSLang.t("build.cancel_hint"), w / 2, h - 60, 0xFFFFFFFF);
    }

    /** Clic droit = poser, clic gauche = annuler (les actions habituelles sont bloquées pendant la pose). */
    @SubscribeEvent
    public static void buildClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (!active) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (e.isAttack()) { stop(true); return; }
        if (e.isUseItem() && !waiting && target != null && reason == null) {
            waiting = true;
            NetworkHandler.CHANNEL.sendToServer(new BuildPackets.Place(target.asLong()));
        }
    }

    /** Échap pendant la pose : annule au lieu d'ouvrir le menu. */
    @SubscribeEvent
    public static void buildEscape(ScreenEvent.Opening e) {
        if (active && e.getNewScreen() instanceof PauseScreen) {
            e.setCanceled(true);
            stop(true);
        }
    }

    @SubscribeEvent
    public static void buildTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || mc.level == null) stop(mc.player != null);
    }
}
