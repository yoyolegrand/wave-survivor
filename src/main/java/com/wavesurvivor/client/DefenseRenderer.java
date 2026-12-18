package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wavesurvivor.horde.kingdom.DefenseBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * RENDU 3D DES DÉFENSES du mode Kingdom (blocs vanilla mis à l'échelle et assemblés, comme le Gisement).
 * Le bloc posé sert de socle ; la structure est un décor (sans collision) qui évolue avec le niveau.
 *  - Tour d'archers : tour de guet médiévale (contreforts, créneaux, lanternes, bannières, grand arc qui pivote) ;
 *    niv.2 braseros ; niv.3 toit pointu et flèche dorée.
 *  - Tour de mage « Arcanum en lévitation » : dais runique, 3 blocs qui lévitent et tournent en sens alternés,
 *    2 cercles magiques au sol, livre enchanté flottant ; 1 à 3 anneaux de runes en orbite.
 *  - Sanctuaire « Autel du Renouveau » : sanctuaire de quartz, colonnes coiffées de lanternes marines et d'azalée,
 *    Totem d'immortalité géant flottant dans un rayon vert ; 1 à 3 pommes dorées en orbite.
 *  - Baraquement : garnison 3×3×3 (soubassement en pierre, colombages, double porte, fenêtres éclairées,
 *    toit à deux pans, cheminée, bouclier et épées) ; niv.2 bannières ; niv.3 garnitures dorées et drapeau.
 */
@OnlyIn(Dist.CLIENT)
public class DefenseRenderer implements BlockEntityRenderer<DefenseBlockEntity> {

    private static final int GLOW = LightTexture.FULL_BRIGHT;
    private final BlockRenderDispatcher blocks;
    private final ItemRenderer items;

    public DefenseRenderer(BlockEntityRendererProvider.Context ctx) {
        this.blocks = ctx.getBlockRenderDispatcher();
        this.items = ctx.getItemRenderer();
    }

    @Override
    public boolean shouldRenderOffScreen(DefenseBlockEntity be) { return true; }

    @Override
    public int getViewDistance() { return 96; }

    @Override
    public void render(DefenseBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        Level lvl = be.getLevel();
        if (lvl == null) return;
        int lt = LevelRenderer.getLightColor(lvl, be.getBlockPos().above());
        float t = (lvl.getGameTime() % 24000L) + pt;
        int level = be.getDefLevel();
        boolean ruined = be.isRuined();
        float height = switch (be.kind()) {
            case ARCHER -> 9.6f;
            case MAGE -> 4.3f;
            case SHRINE -> 3.2f;
            case BARRACKS -> 4.3f;
            case COLLECTOR -> 3.9f;
            case WORKSHOP -> 1.9f;
            case BALLISTA -> 2.7f;
            case MORTAR -> 3.4f;
            case FLAME -> 3.9f;
            case WATCHTOWER -> 8.9f;
            case ARCANE -> 4.9f;
            case INFIRMARY -> 4.9f;
            case ALARM_BELL -> 4.4f;
            case GARRISON_BANNER -> 4.5f;
            case SAWMILL -> 3.1f;
            case QUARRY -> 3.4f;
            case MINE -> 3.9f;
            case WAREHOUSE -> 4.8f;
            case MARKET -> 3.3f;
            case RECALL_BEACON -> 4.8f;
            case BLESSING_ALTAR -> 3.4f;
        };
        if (ruined) RuinFilter.begin(be.getBlockPos(), height);   // vestiges : le dessin normal, abîmé
        try {
        boolean low = be.kind().ordinal() >= com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BALLISTA.ordinal();
        if (low) { pose.pushPose(); pose.translate(0f, -1f, 0f); }   // 2.3 : posé au sol, le bloc est caché dans la structure
        try {
        switch (be.kind()) {
            case ARCHER -> archer(pose, buf, lt, level, t, lvl);
            case MAGE -> mage(pose, buf, lt, level, t, lvl);
            case SHRINE -> shrine(pose, buf, lt, level, t, lvl);
            case BARRACKS -> {
                // Bâtiment réduit aux 2/3 depuis son coin (-1 ; -1) : 6×4×5 → 4×~2,7×~3,3 (emprise 4×3 sur 4 de haut)
                pose.pushPose();
                pose.translate(-1f, 0f, -1f);
                pose.scale(2f / 3f, 2f / 3f, 2f / 3f);
                pose.translate(1f, 0f, 1f);
                barracks(pose, buf, lt, level, lvl);
                pose.popPose();
            }
            case COLLECTOR -> collector(pose, buf, lt, level, t);
            case WORKSHOP -> workshop(pose, buf, lt, level, t);
            case BALLISTA -> ballista(pose, buf, lt, level, t, be.getVariant());
            case MORTAR -> mortar(pose, buf, lt, level, t, be.getVariant());
            case FLAME -> flame(pose, buf, lt, level, t, be.getVariant());
            case WATCHTOWER -> watchtower(pose, buf, lt, level, t, lvl, be.getVariant());
            case ARCANE -> arcane(pose, buf, lt, level, t, be.getVariant());
            case INFIRMARY -> infirmary(pose, buf, lt, level, t, be.getVariant());
            case ALARM_BELL -> alarmBell(pose, buf, lt, level, t, be.getVariant());
            case GARRISON_BANNER -> garrisonBanner(pose, buf, lt, level, t, be.getVariant(), lvl);
            case SAWMILL -> sawmill(pose, buf, lt, level, t, be.getVariant());
            case QUARRY -> quarry(pose, buf, lt, level, t, be.getVariant());
            case MINE -> mine(pose, buf, lt, level, t, be.getVariant());
            case WAREHOUSE -> warehouse(pose, buf, lt, level, t, be.getVariant());
            case MARKET -> market(pose, buf, lt, level, t, be.getVariant(), lvl);
            case RECALL_BEACON -> recallBeacon(pose, buf, lt, level, t, be.getVariant());
            case BLESSING_ALTAR -> blessingAltar(pose, buf, lt, level, t, be.getVariant());
        }
        } finally {
            if (low) pose.popPose();
        }
        } finally {
            if (ruined) RuinFilter.end();
        }
        if (ruined) {   // éboulis et poutre calcinée ; ni barre de PV ni emblème
            debris(pose, buf, lt, be.kind());
            return;
        }
        // Barre de PV au-dessus de la structure
        float barY = switch (be.kind()) {
            case ARCHER -> 9.6f;
            case MAGE -> 4.3f;
            case SHRINE -> 3.2f;
            case BARRACKS -> 4.3f;
            case COLLECTOR -> 3.9f;
            case WORKSHOP -> 1.9f;
            case BALLISTA -> 2.7f;
            case MORTAR -> 3.4f;
            case FLAME -> 3.9f;
            case WATCHTOWER -> 8.9f;
            case ARCANE -> 4.9f;
            case INFIRMARY -> 4.9f;
            case ALARM_BELL -> 4.4f;
            case GARRISON_BANNER -> 4.5f;
            case SAWMILL -> 3.1f;
            case QUARRY -> 3.4f;
            case MINE -> 3.9f;
            case WAREHOUSE -> 4.8f;
            case MARKET -> 3.3f;
            case RECALL_BEACON -> 4.8f;
            case BLESSING_ALTAR -> 3.4f;
        };
        if (be.kind().ordinal() >= com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BALLISTA.ordinal()) barY -= 1f;   // posés au sol
        // Centre de la défense : tour d'archers 2×2 (1 ; 1), baraquement 4×3 (1 ; 0,33), atelier 2×1 (1 ; 0,5), autres (0,5 ; 0,5)
        var kk = be.kind();
        boolean wide = kk.ordinal() >= com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BALLISTA.ordinal()   // 6b, 6c : bâtiments 2×2
                && kk != com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.ALARM_BELL && kk != com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.GARRISON_BANNER
                && kk != com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.RECALL_BEACON && kk != com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BLESSING_ALTAR;
        float midX = kk == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.INFIRMARY ? 1.5f
                : wide || be.kind() == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.ARCHER ? 1.0f
                : be.kind() == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BARRACKS ? 1.0f
                : be.kind() == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.WORKSHOP ? 1.0f : 0.5f;
        float midZ = kk == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.INFIRMARY ? 1.5f
                : wide || be.kind() == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.ARCHER ? 1.0f
                : be.kind() == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BARRACKS ? 0.33f : 0.5f;
        crest(be, pose, buf, barY, t, midX, midZ);
        hpBar(be, pose, buf, barY, midX, midZ);
    }

    /** Emblème de spécialisation (niveau 3) : bloc qui flotte et tourne sous la barre de PV, avec 4 éclats en orbite. */
    private void crest(DefenseBlockEntity be, PoseStack pose, MultiBufferSource buf, float y, float t, float midX, float midZ) {
        String v = be.getVariant();
        if (v == null || v.isEmpty()) return;
        BlockState st = switch (v) {
            case "fire", "smelter", "forge" -> Blocks.MAGMA_BLOCK.defaultBlockState();
            case "frost", "glacier" -> Blocks.BLUE_ICE.defaultBlockState();
            case "explosive" -> Blocks.TNT.defaultBlockState();
            case "storm" -> Blocks.LIGHTNING_ROD.defaultBlockState();
            case "curse" -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
            case "life" -> Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState();
            case "blessing", "paladins" -> Blocks.GOLD_BLOCK.defaultBlockState();
            case "berserkers" -> Blocks.REDSTONE_BLOCK.defaultBlockState();
            case "treasury" -> Blocks.EMERALD_BLOCK.defaultBlockState();
            case "armory" -> Blocks.IRON_BLOCK.defaultBlockState();
            case "foundry", "smeltery" -> Blocks.BLAST_FURNACE.defaultBlockState();
            // 2.3 : spécialisations des nouveaux bâtiments
            case "flaming", "incendiary", "napalm", "signal" -> Blocks.MAGMA_BLOCK.defaultBlockState();
            case "chain" -> Blocks.CHAIN.defaultBlockState();
            case "pierce" -> Blocks.DIAMOND_BLOCK.defaultBlockState();
            case "shrapnel", "lance" -> Blocks.IRON_BLOCK.defaultBlockState();
            case "seismic" -> Blocks.DRIPSTONE_BLOCK.defaultBlockState();
            case "blue" -> Blocks.SOUL_LANTERN.defaultBlockState();
            case "beacon", "swift" -> Blocks.SEA_LANTERN.defaultBlockState();
            case "hawkeye" -> Blocks.TARGET.defaultBlockState();
            case "fireball" -> Blocks.MAGMA_BLOCK.defaultBlockState();
            case "lightning" -> Blocks.LIGHTNING_ROD.defaultBlockState();
            case "icicle" -> Blocks.BLUE_ICE.defaultBlockState();
            case "hospital", "triage" -> Blocks.RED_CONCRETE.defaultBlockState();
            case "apothecary" -> Blocks.BREWING_STAND.defaultBlockState();
            case "tocsin", "rally", "quick_recall" -> Blocks.GOLD_BLOCK.defaultBlockState();
            case "bastion" -> Blocks.BLUE_WOOL.defaultBlockState();
            case "fury" -> Blocks.REDSTONE_BLOCK.defaultBlockState();
            case "healing_banner" -> Blocks.LIME_WOOL.defaultBlockState();
            case "yield" -> Blocks.HAY_BLOCK.defaultBlockState();
            case "carpentry" -> Blocks.CRAFTING_TABLE.defaultBlockState();
            case "sap" -> Blocks.HONEY_BLOCK.defaultBlockState();
            case "masonry" -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
            case "geode", "vein", "fervor" -> Blocks.AMETHYST_BLOCK.defaultBlockState();
            case "deep" -> Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState();
            case "silo" -> Blocks.HAY_BLOCK.defaultBlockState();
            case "vault" -> Blocks.IRON_BLOCK.defaultBlockState();
            case "logistics" -> Blocks.RAIL.defaultBlockState();
            case "counter", "caravan", "broker" -> Blocks.EMERALD_BLOCK.defaultBlockState();
            case "portal" -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
            case "escort" -> Blocks.PRISMARINE.defaultBlockState();
            case "double_grace", "persistence" -> Blocks.GOLD_BLOCK.defaultBlockState();
            case "master" -> Blocks.GOLD_BLOCK.defaultBlockState();
            default -> Blocks.IRON_BLOCK.defaultBlockState(); // rempart, gardes, aimant
        };
        float cy = y - 0.6f + Mth.sin(t * 0.08f) * 0.08f;
        spun(pose, buf, GLOW, st, midX, cy, midZ, 0.32f, t * 3f, 45f, 45f);
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(-t * 4f + i * 90f);
            spun(pose, buf, GLOW, st, midX + (float) Math.cos(a) * 0.5f, cy, midZ + (float) Math.sin(a) * 0.5f, 0.1f, t * 6f, 45f, 45f);
        }
    }

    /** Barre de PV (face au joueur) : visible si la défense est abîmée ou si le joueur est à moins de 8 blocs. */
    private void hpBar(DefenseBlockEntity be, PoseStack pose, MultiBufferSource buf, float y, float midX, float midZ) {
        float max = be.getMaxHp();
        if (max <= 0) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) return;
        float hp = Math.max(0, be.getHp());
        boolean damaged = hp < max - 0.5f;
        if (!damaged && mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(be.getBlockPos())) > 64) return;
        float ratio = Mth.clamp(hp / max, 0f, 1f);
        int segs = 20, filled = Math.round(ratio * segs);
        String color = ratio > 0.6f ? "§a" : ratio > 0.3f ? "§6" : "§c";
        String bar = color + "|".repeat(filled) + "§8" + "|".repeat(segs - filled);
        String txt = "§c❤ §f" + Math.round(hp) + "§7/" + Math.round(max);
        pose.pushPose();
        pose.translate(midX, y, midZ);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-0.025f, -0.025f, 0.025f);
        org.joml.Matrix4f m = pose.last().pose();
        net.minecraft.client.gui.Font f = mc.font;
        f.drawInBatch(bar, -f.width(bar) / 2f, 0, 0xFFFFFFFF, false, m, buf, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0x80000000, GLOW);
        f.drawInBatch(txt, -f.width(txt) / 2f, -10, 0xFFFFFFFF, false, m, buf, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0x80000000, GLOW);
        pose.popPose();
    }

    // ─── Vestiges ───

    /** 8 à 12 éboulis autour de la base et une poutre calcinée couchée en travers (positions stables : RuinFilter.rnd). */
    private void debris(PoseStack pose, MultiBufferSource buf, int light, com.wavesurvivor.horde.kingdom.DefenseBlock.Kind kind) {
        float w = switch (kind) {
            case ARCHER -> 2.0f;
            case BARRACKS -> 4.0f;
            case WORKSHOP -> 2.0f;
            default -> 1.0f;
        };
        float d = kind == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BARRACKS ? 3.0f : w;
        float ox = kind == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.ARCHER || kind == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BARRACKS
                || kind == com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.WORKSHOP ? 0.0f : 0.0f;
        int n = 8 + (int) (RuinFilter.rnd(900) * 5);
        BlockState[] mats = {Blocks.COBBLESTONE.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState()};
        for (int i = 0; i < n; i++) {
            float s = 0.2f + 0.3f * RuinFilter.rnd(910 + i);
            float x = ox - 0.5f + (w + 1.0f) * RuinFilter.rnd(930 + i);
            float z = -0.5f + (d + 1.0f) * RuinFilter.rnd(950 + i);
            cube(pose, buf, light, mats[(int) (RuinFilter.rnd(970 + i) * mats.length) % mats.length], x, 1.0f, z, s, s * 0.8f, s);
        }
        spinBox(pose, buf, light, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), ox + w / 2, 1.0f, d / 2, 2.0f, 0.25f, 0.25f, RuinFilter.rnd(990) * 120f - 20f);
    }

    // ─── Outils ───

    /** Bloc mis à l'échelle : coin (x, y, z), tailles (sx, sy, sz), en fractions de bloc. */
    private void cube(PoseStack pose, MultiBufferSource buf, int light, BlockState st,
                      float x, float y, float z, float sx, float sy, float sz) {
        if (RuinFilter.active) {   // vestiges : murs déchiquetés, matériaux fissurés, pièces lumineuses supprimées
            if (light == GLOW) return;
            float lim = RuinFilter.limit();
            if (y >= lim) return;
            if (y + sy > lim) sy = lim - y;
            st = RuinFilter.ruined(st);
            if (st == null) return;
        }
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale(sx, sy, sz);
        blocks.renderSingleBlock(st, pose, buf, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Bloc centré en (cx, cy, cz), taille s, tourné (Y puis X puis Z). */
    private void spun(PoseStack pose, MultiBufferSource buf, int light, BlockState st,
                      float cx, float cy, float cz, float s, float ry, float rx, float rz) {
        if (RuinFilter.active) return;
        pose.pushPose();
        pose.translate(cx, cy, cz);
        pose.mulPose(Axis.YP.rotationDegrees(ry));
        pose.mulPose(Axis.XP.rotationDegrees(rx));
        pose.mulPose(Axis.ZP.rotationDegrees(rz));
        pose.scale(s, s, s);
        pose.translate(-0.5, -0.5, -0.5);
        blocks.renderSingleBlock(st, pose, buf, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Bloc centré, aplati (sx, sy, sz) et tourné autour de Y — pour les disques et segments qui pivotent. */
    private void spinBox(PoseStack pose, MultiBufferSource buf, int light, BlockState st,
                         float cx, float cy, float cz, float sx, float sy, float sz, float ry) {
        if (RuinFilter.active) return;
        pose.pushPose();
        pose.translate(cx, cy, cz);
        pose.mulPose(Axis.YP.rotationDegrees(ry));
        pose.scale(sx, sy, sz);
        pose.translate(-0.5, 0, -0.5);
        blocks.renderSingleBlock(st, pose, buf, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Pyramide en escalier centrée sur (cx, cz) : largeur de départ w0, rétrécie de step à chaque étage. */
    private void stepRoof(PoseStack pose, MultiBufferSource buf, int light, BlockState st,
                          float cx, float y, float cz, float w0, float step, float h, int floors) {
        for (int i = 0; i < floors; i++) {
            float w = w0 - step * i;
            if (w <= 0.05f) break;
            cube(pose, buf, light, st, cx - w / 2, y + h * i, cz - w / 2, w, h, w);
        }
    }

    private void item(PoseStack pose, MultiBufferSource buf, int light, Level lvl, ItemStack st,
                      float x, float y, float z, float scale, float ry, float rz) {
        if (RuinFilter.active) return;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(ry));
        pose.mulPose(Axis.ZP.rotationDegrees(rz));
        pose.scale(scale, scale, scale);
        items.renderStatic(st, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buf, lvl, 0);
        pose.popPose();
    }

    // ─── Tour d'archers : tour de guet médiévale ───

    // ─── Tour d'archers 2×2, 8 blocs de haut : tour de guet élancée (empreinte x/z 0 à 2) ───

    private void archer(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, Level lvl) {
        BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState mossy = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        BlockState dark = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState slit = Blocks.COAL_BLOCK.defaultBlockState();
        BlockState red = Blocks.RED_WOOL.defaultBlockState();
        float top = 6.7f; // plateforme (le corps solide monte jusqu'à 8)

        // Socle 2×2, assise moussue, fût élancé
        cube(pose, buf, lt, mossy, -0.02f, 0f, -0.02f, 2.04f, 1.0f, 2.04f);
        cube(pose, buf, lt, cobble, 0.05f, 1.0f, 0.05f, 1.9f, 0.3f, 1.9f);
        cube(pose, buf, lt, bricks, 0.15f, 1.3f, 0.15f, 1.7f, top - 1.4f, 1.7f);
        // Contreforts au pied de chaque face
        float[][] buttress = {{0.85f, -0.2f, 0.3f, 0.3f}, {0.85f, 1.9f, 0.3f, 0.3f}, {-0.2f, 0.85f, 0.3f, 0.3f}, {1.9f, 0.85f, 0.3f, 0.3f}};
        for (float[] b : buttress) {
            cube(pose, buf, lt, cobble, b[0], 1.0f, b[1], b[2], 1.2f, b[3]);
            cube(pose, buf, lt, cobble, b[0] + 0.03f, 2.2f, b[1] + 0.03f, b[2] - 0.06f, 0.6f, b[3] - 0.06f);
        }
        // Deux étages de meurtrières + bandeau de bois à mi-hauteur
        for (float sy : new float[]{2.4f, 4.6f}) {
            for (float o : new float[]{0.55f, 1.35f}) {
                cube(pose, buf, lt, slit, o, sy, 0.12f, 0.1f, 0.5f, 0.04f);
                cube(pose, buf, lt, slit, o, sy, 1.84f, 0.1f, 0.5f, 0.04f);
                cube(pose, buf, lt, slit, 0.12f, sy, o, 0.04f, 0.5f, 0.1f);
                cube(pose, buf, lt, slit, 1.84f, sy, o, 0.04f, 0.5f, 0.1f);
            }
        }
        cube(pose, buf, lt, dark, 0.1f, 3.8f, 0.1f, 1.8f, 0.12f, 1.8f);
        // Bannières déroulées le long du fût
        cube(pose, buf, lt, red, 0.3f, 3.0f, 0.1f, 0.18f, 1.6f, 0.03f);
        cube(pose, buf, lt, red, 1.52f, 3.0f, 1.87f, 0.18f, 1.6f, 0.03f);
        // Bandeau haut et consoles d'angle
        cube(pose, buf, lt, dark, 0.1f, top - 0.1f, 0.1f, 1.8f, 0.1f, 1.8f);
        for (float[] c : new float[][]{{-0.15f, -0.15f}, {1.95f, -0.15f}, {-0.15f, 1.95f}, {1.95f, 1.95f}}) {
            cube(pose, buf, lt, dark, c[0], top - 0.2f, c[1], 0.2f, 0.25f, 0.2f);
        }
        // Plateforme en surplomb + plancher + créneaux (6 par face)
        cube(pose, buf, lt, bricks, -0.35f, top, -0.35f, 2.7f, 0.15f, 2.7f);
        cube(pose, buf, lt, planks, -0.3f, top + 0.15f, -0.3f, 2.6f, 0.02f, 2.6f);
        for (int i = 0; i < 6; i++) {
            float o = -0.35f + i * 0.488f;
            cube(pose, buf, lt, bricks, o, top + 0.15f, -0.35f, 0.22f, 0.34f, 0.22f);
            cube(pose, buf, lt, bricks, o, top + 0.15f, 2.13f, 0.22f, 0.34f, 0.22f);
            cube(pose, buf, lt, bricks, -0.35f, top + 0.15f, o, 0.22f, 0.34f, 0.22f);
            cube(pose, buf, lt, bricks, 2.13f, top + 0.15f, o, 0.22f, 0.34f, 0.22f);
        }
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        for (float[] c : new float[][]{{-0.33f, -0.33f}, {2.15f, -0.33f}, {-0.33f, 2.15f}, {2.15f, 2.15f}}) {
            cube(pose, buf, GLOW, lantern, c[0], top + 0.49f, c[1], 0.18f, 0.18f, 0.18f);
        }
        item(pose, buf, lt, lvl, new ItemStack(Items.BOW), 1.0f, top + 0.75f, 1.0f, 1.2f, t * 0.8f, -45f);
        if (level >= 2) {
            BlockState fire = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true);
            for (float[] c : new float[][]{{0.0f, 0.0f}, {1.7f, 0.0f}, {0.0f, 1.7f}, {1.7f, 1.7f}}) {
                cube(pose, buf, GLOW, fire, c[0], top + 0.17f, c[1], 0.3f, 0.3f, 0.3f);
            }
        }
        if (level >= 3) {
            for (float[] c : new float[][]{{-0.25f, -0.25f}, {2.13f, -0.25f}, {-0.25f, 2.13f}, {2.13f, 2.13f}}) {
                cube(pose, buf, lt, dark, c[0], top + 0.49f, c[1], 0.12f, 0.6f, 0.12f);
            }
            stepRoof(pose, buf, lt, Blocks.RED_TERRACOTTA.defaultBlockState(), 1.0f, top + 1.07f, 1.0f, 2.9f, 0.35f, 0.14f, 8);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), 0.97f, top + 2.15f, 0.97f, 0.06f, 0.5f, 0.06f);
        }
    }

    /** Tour d'archers 2×2 basse (version précédente, conservée pour référence). */
    private void archerV2(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, Level lvl) {
        BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState mossy = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        BlockState dark = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState slit = Blocks.COAL_BLOCK.defaultBlockState();
        BlockState red = Blocks.RED_WOOL.defaultBlockState();

        // Socle sur toute l'empreinte 2×2 (cache le bloc-socle) puis assise moussue
        cube(pose, buf, lt, mossy, -0.02f, 0f, -0.02f, 2.04f, 1.0f, 2.04f);
        cube(pose, buf, lt, cobble, 0.05f, 1.0f, 0.05f, 1.9f, 0.3f, 1.9f);
        // Fût
        cube(pose, buf, lt, bricks, 0.15f, 1.3f, 0.15f, 1.7f, 1.35f, 1.7f);
        // Contreforts au milieu de chaque face
        float[][] buttress = {{0.85f, -0.2f, 0.3f, 0.3f}, {0.85f, 1.9f, 0.3f, 0.3f}, {-0.2f, 0.85f, 0.3f, 0.3f}, {1.9f, 0.85f, 0.3f, 0.3f}};
        for (float[] b : buttress) {
            cube(pose, buf, lt, cobble, b[0], 1.0f, b[1], b[2], 0.6f, b[3]);
            cube(pose, buf, lt, cobble, b[0] + 0.03f, 1.6f, b[1] + 0.03f, b[2] - 0.06f, 0.4f, b[3] - 0.06f);
        }
        // Meurtrières (2 par face) et bannières
        for (float o : new float[]{0.55f, 1.35f}) {
            cube(pose, buf, lt, slit, o, 1.9f, 0.12f, 0.1f, 0.45f, 0.04f);
            cube(pose, buf, lt, slit, o, 1.9f, 1.84f, 0.1f, 0.45f, 0.04f);
            cube(pose, buf, lt, slit, 0.12f, 1.9f, o, 0.04f, 0.45f, 0.1f);
            cube(pose, buf, lt, slit, 1.84f, 1.9f, o, 0.04f, 0.45f, 0.1f);
        }
        cube(pose, buf, lt, red, 0.3f, 1.4f, 0.1f, 0.16f, 0.55f, 0.03f);
        cube(pose, buf, lt, red, 1.54f, 1.4f, 1.87f, 0.16f, 0.55f, 0.03f);
        // Bandeau de bois et consoles d'angle
        cube(pose, buf, lt, dark, 0.1f, 2.6f, 0.1f, 1.8f, 0.1f, 1.8f);
        for (float[] c : new float[][]{{-0.15f, -0.15f}, {1.95f, -0.15f}, {-0.15f, 1.95f}, {1.95f, 1.95f}}) {
            cube(pose, buf, lt, dark, c[0], 2.5f, c[1], 0.2f, 0.25f, 0.2f);
        }
        // Plateforme en surplomb + plancher + créneaux (6 par face)
        cube(pose, buf, lt, bricks, -0.35f, 2.7f, -0.35f, 2.7f, 0.15f, 2.7f);
        cube(pose, buf, lt, planks, -0.3f, 2.85f, -0.3f, 2.6f, 0.02f, 2.6f);
        for (int i = 0; i < 6; i++) {
            float o = -0.35f + i * 0.488f;
            cube(pose, buf, lt, bricks, o, 2.85f, -0.35f, 0.22f, 0.32f, 0.22f);
            cube(pose, buf, lt, bricks, o, 2.85f, 2.13f, 0.22f, 0.32f, 0.22f);
            cube(pose, buf, lt, bricks, -0.35f, 2.85f, o, 0.22f, 0.32f, 0.22f);
            cube(pose, buf, lt, bricks, 2.13f, 2.85f, o, 0.22f, 0.32f, 0.22f);
        }
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        for (float[] c : new float[][]{{-0.33f, -0.33f}, {2.15f, -0.33f}, {-0.33f, 2.15f}, {2.15f, 2.15f}}) {
            cube(pose, buf, GLOW, lantern, c[0], 3.17f, c[1], 0.18f, 0.18f, 0.18f);
        }
        // Grand arc qui pivote au centre de la plateforme
        item(pose, buf, lt, lvl, new ItemStack(Items.BOW), 1.0f, 3.4f, 1.0f, 1.2f, t * 0.8f, -45f);
        if (level >= 2) {
            BlockState fire = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true);
            for (float[] c : new float[][]{{0.0f, 0.0f}, {1.7f, 0.0f}, {0.0f, 1.7f}, {1.7f, 1.7f}}) {
                cube(pose, buf, GLOW, fire, c[0], 2.87f, c[1], 0.3f, 0.3f, 0.3f);
            }
        }
        if (level >= 3) {
            for (float[] c : new float[][]{{-0.25f, -0.25f}, {2.13f, -0.25f}, {-0.25f, 2.13f}, {2.13f, 2.13f}}) {
                cube(pose, buf, lt, dark, c[0], 3.17f, c[1], 0.12f, 0.6f, 0.12f);
            }
            stepRoof(pose, buf, lt, Blocks.RED_TERRACOTTA.defaultBlockState(), 1.0f, 3.77f, 1.0f, 2.9f, 0.35f, 0.14f, 8);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), 0.97f, 4.85f, 0.97f, 0.06f, 0.5f, 0.06f);
        }
    }

    /** Ancienne tour d'archers 1×1 (conservée pour référence). */
    private void archerV1(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, Level lvl) {
        BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState mossy = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        BlockState dark = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState slit = Blocks.COAL_BLOCK.defaultBlockState();

        cube(pose, buf, lt, mossy, 0.05f, 1.0f, 0.05f, 0.9f, 0.3f, 0.9f);
        cube(pose, buf, lt, bricks, 0.1f, 1.3f, 0.1f, 0.8f, 1.35f, 0.8f);
        float[][] buttress = {{0.38f, -0.18f, 0.24f, 0.28f}, {0.38f, 0.9f, 0.24f, 0.28f}, {-0.18f, 0.38f, 0.28f, 0.24f}, {0.9f, 0.38f, 0.28f, 0.24f}};
        for (float[] b : buttress) {
            cube(pose, buf, lt, cobble, b[0], 1.0f, b[1], b[2], 0.55f, b[3]);
            cube(pose, buf, lt, cobble, b[0] + 0.03f, 1.55f, b[1] + 0.03f, b[2] - 0.06f, 0.35f, b[3] - 0.06f);
        }
        cube(pose, buf, lt, slit, 0.45f, 1.9f, 0.07f, 0.1f, 0.4f, 0.04f);
        cube(pose, buf, lt, slit, 0.45f, 1.9f, 0.89f, 0.1f, 0.4f, 0.04f);
        cube(pose, buf, lt, slit, 0.07f, 1.9f, 0.45f, 0.04f, 0.4f, 0.1f);
        cube(pose, buf, lt, slit, 0.89f, 1.9f, 0.45f, 0.04f, 0.4f, 0.1f);
        BlockState red = Blocks.RED_WOOL.defaultBlockState();
        cube(pose, buf, lt, red, 0.28f, 1.35f, 0.05f, 0.14f, 0.5f, 0.03f);
        cube(pose, buf, lt, red, 0.58f, 1.35f, 0.92f, 0.14f, 0.5f, 0.03f);
        cube(pose, buf, lt, dark, 0.06f, 2.6f, 0.06f, 0.88f, 0.1f, 0.88f);
        float[][] corbels = {{-0.12f, -0.12f}, {0.92f, -0.12f}, {-0.12f, 0.92f}, {0.92f, 0.92f}};
        for (float[] c : corbels) cube(pose, buf, lt, dark, c[0], 2.5f, c[1], 0.2f, 0.25f, 0.2f);
        cube(pose, buf, lt, bricks, -0.3f, 2.7f, -0.3f, 1.6f, 0.15f, 1.6f);
        cube(pose, buf, lt, planks, -0.25f, 2.85f, -0.25f, 1.5f, 0.02f, 1.5f);
        for (int i = 0; i < 4; i++) {
            float o = -0.3f + i * 0.45f;
            cube(pose, buf, lt, bricks, o, 2.85f, -0.3f, 0.22f, 0.32f, 0.22f);
            cube(pose, buf, lt, bricks, o, 2.85f, 1.08f, 0.22f, 0.32f, 0.22f);
            cube(pose, buf, lt, bricks, -0.3f, 2.85f, o, 0.22f, 0.32f, 0.22f);
            cube(pose, buf, lt, bricks, 1.08f, 2.85f, o, 0.22f, 0.32f, 0.22f);
        }
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        for (float[] c : new float[][]{{-0.28f, -0.28f}, {1.1f, -0.28f}, {-0.28f, 1.1f}, {1.1f, 1.1f}}) {
            cube(pose, buf, GLOW, lantern, c[0], 3.17f, c[1], 0.18f, 0.18f, 0.18f);
        }
        item(pose, buf, lt, lvl, new ItemStack(Items.BOW), 0.5f, 3.35f, 0.5f, 0.95f, t * 0.8f, -45f);
        if (level >= 2) {
            BlockState fire = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true);
            cube(pose, buf, GLOW, fire, 0.05f, 2.87f, 0.05f, 0.3f, 0.3f, 0.3f);
            cube(pose, buf, GLOW, fire, 0.65f, 2.87f, 0.65f, 0.3f, 0.3f, 0.3f);
        }
        if (level >= 3) {
            for (float[] c : new float[][]{{-0.2f, -0.2f}, {1.05f, -0.2f}, {-0.2f, 1.05f}, {1.05f, 1.05f}}) {
                cube(pose, buf, lt, dark, c[0], 3.17f, c[1], 0.12f, 0.55f, 0.12f);
            }
            stepRoof(pose, buf, lt, Blocks.RED_TERRACOTTA.defaultBlockState(), 0.5f, 3.72f, 0.5f, 1.7f, 0.3f, 0.14f, 6);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), 0.47f, 4.5f, 0.47f, 0.06f, 0.45f, 0.06f);
        }
    }

    // ─── Tour de mage : « Arcanum en lévitation » ───

    private void mage(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, Level lvl) {
        // Dais runique à 2 gradins
        cube(pose, buf, lt, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), -0.15f, 1.0f, -0.15f, 1.3f, 0.12f, 1.3f);
        cube(pose, buf, lt, Blocks.PURPUR_BLOCK.defaultBlockState(), 0.05f, 1.12f, 0.05f, 0.9f, 0.1f, 0.9f);
        // 4 petits obélisques d'angle avec une pointe lumineuse
        for (float[] c : new float[][]{{-0.15f, -0.15f}, {0.99f, -0.15f}, {-0.15f, 0.99f}, {0.99f, 0.99f}}) {
            cube(pose, buf, lt, Blocks.DEEPSLATE_TILES.defaultBlockState(), c[0], 1.12f, c[1], 0.16f, 0.55f, 0.16f);
            cube(pose, buf, GLOW, Blocks.AMETHYST_BLOCK.defaultBlockState(), c[0] + 0.03f, 1.67f, c[1] + 0.03f, 0.1f, 0.12f, 0.1f);
        }
        // 2 cercles magiques au sol qui tournent en sens inverse
        spinBox(pose, buf, GLOW, Blocks.PURPLE_STAINED_GLASS.defaultBlockState(), 0.5f, 1.23f, 0.5f, 1.25f, 0.02f, 1.25f, t * 1.2f);
        spinBox(pose, buf, GLOW, Blocks.MAGENTA_STAINED_GLASS.defaultBlockState(), 0.5f, 1.25f, 0.5f, 0.8f, 0.02f, 0.8f, -t * 2f);
        // 3 blocs en lévitation, tournant en sens alternés, avec un léger flottement
        float bob = Mth.sin(t * 0.08f) * 0.06f;
        spinBox(pose, buf, lt, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 0.5f, 1.45f + bob, 0.5f, 0.7f, 0.6f, 0.7f, t * 0.6f);
        spinBox(pose, buf, GLOW, Blocks.AMETHYST_BLOCK.defaultBlockState(), 0.5f, 2.2f - bob, 0.5f, 0.55f, 0.5f, 0.55f, -t * 1.0f);
        spinBox(pose, buf, lt, Blocks.PURPUR_PILLAR.defaultBlockState(), 0.5f, 2.85f + bob, 0.5f, 0.4f, 0.4f, 0.4f, t * 1.6f);
        // Livre enchanté flottant au sommet
        item(pose, buf, GLOW, lvl, new ItemStack(Items.ENCHANTED_BOOK), 0.5f, 3.65f + bob * 2, 0.5f, 0.9f, t * 2.5f, 0f);
        // Anneaux de runes (1 par niveau), chacun incliné différemment
        float[] tilt = {0f, 25f, -25f};
        float[] ringY = {2.3f, 2.6f, 1.95f};
        for (int r = 0; r < level; r++) {
            pose.pushPose();
            pose.translate(0.5, ringY[r], 0.5);
            pose.mulPose(Axis.XP.rotationDegrees(tilt[r]));
            pose.mulPose(Axis.YP.rotationDegrees((r % 2 == 0 ? 1 : -1) * t * (2.5f + r)));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45f);
                float ox = (float) Math.cos(a) * 0.95f, oz = (float) Math.sin(a) * 0.95f;
                spun(pose, buf, GLOW, Blocks.AMETHYST_BLOCK.defaultBlockState(), ox, 0f, oz, 0.13f, t * 5f, 45f, 45f);
            }
            pose.popPose();
        }
    }

    // ─── Sanctuaire : « Autel du Renouveau » ───

    private void shrine(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, Level lvl) {
        BlockState quartz = Blocks.QUARTZ_BLOCK.defaultBlockState();
        BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        // Socle moussu + marches de quartz
        cube(pose, buf, lt, Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), -0.2f, 1.0f, -0.2f, 1.4f, 0.12f, 1.4f);
        cube(pose, buf, lt, quartz, -0.05f, 1.12f, -0.05f, 1.1f, 0.1f, 1.1f);
        cube(pose, buf, lt, Blocks.SMOOTH_QUARTZ.defaultBlockState(), 0.1f, 1.22f, 0.1f, 0.8f, 0.08f, 0.8f);
        // 4 colonnes de quartz coiffées d'une lanterne marine et d'azalée en fleurs
        for (float[] c : new float[][]{{-0.15f, -0.15f}, {0.97f, -0.15f}, {-0.15f, 0.97f}, {0.97f, 0.97f}}) {
            cube(pose, buf, lt, pillar, c[0], 1.12f, c[1], 0.18f, 1.25f, 0.18f);
            cube(pose, buf, lt, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState(), c[0] - 0.03f, 2.37f, c[1] - 0.03f, 0.24f, 0.1f, 0.24f);
            cube(pose, buf, GLOW, Blocks.SEA_LANTERN.defaultBlockState(), c[0] + 0.01f, 2.47f, c[1] + 0.01f, 0.16f, 0.16f, 0.16f);
            cube(pose, buf, lt, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), c[0] - 0.06f, 2.63f, c[1] - 0.06f, 0.3f, 0.2f, 0.3f);
        }
        // Piédestal central
        cube(pose, buf, lt, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState(), 0.32f, 1.3f, 0.32f, 0.36f, 0.35f, 0.36f);
        cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), 0.28f, 1.65f, 0.28f, 0.44f, 0.06f, 0.44f);
        // Rayon de lumière vert
        cube(pose, buf, GLOW, Blocks.LIME_STAINED_GLASS.defaultBlockState(), 0.44f, 1.71f, 0.44f, 0.12f, 2.4f, 0.12f);
        // Totem d'immortalité géant qui flotte et tourne
        float bob = Mth.sin(t * 0.07f) * 0.1f;
        item(pose, buf, GLOW, lvl, new ItemStack(Items.TOTEM_OF_UNDYING), 0.5f, 2.35f + bob, 0.5f, 1.3f, t * 2f, 0f);
        // Pommes dorées en orbite (1 par niveau)
        for (int i = 0; i < level; i++) {
            double a = Math.toRadians(-t * 2.5f + i * 120f);
            float ox = 0.5f + (float) Math.cos(a) * 0.75f, oz = 0.5f + (float) Math.sin(a) * 0.75f;
            item(pose, buf, GLOW, lvl, new ItemStack(Items.GOLDEN_APPLE), ox, 2.3f + Mth.sin(t * 0.1f + i) * 0.12f, oz, 0.45f, t * 4f, 0f);
        }
    }

    // ─── Tour du Glaneur : tonneau, trémie, anneaux magnétiques en cuivre, magnétite flottante ───

    /** Atelier de Réparation (prototype) : table de forgeron (bloc principal, modèle du bloc) + enclume, meule et brasero sur le 2e bloc. */
    // ─── 2.3 (6b) : nouvelles défenses, toutes sur une emprise 2×2 (x et z de 0 à 2) ───

    /** Socle commun 2×2 : dalle de pierre et bordure (dorée au niveau 3). */
    private void plinth(PoseStack pose, MultiBufferSource buf, int lt, int level, BlockState st, float h) {
        cube(pose, buf, lt, st, 0f, 1.0f, 0f, 2f, h, 2f);
        if (level >= 3) {
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), -0.03f, 1.0f + h - 0.06f, -0.03f, 2.06f, 0.06f, 0.06f);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), -0.03f, 1.0f + h - 0.06f, 1.97f, 2.06f, 0.06f, 0.06f);
        }
    }

    // ─── 2.3 : textures PixelLab des bâtiments (textures/block/build/) ───

    /** Texture dédiée rendue comme un bloc (modèle cube_all chargé en plus) ; {@code fallback} : bloc vanilla des vestiges. */
    public record Tex(net.minecraft.resources.ResourceLocation model, BlockState fallback) {}

    private static Tex tex(String n, net.minecraft.world.level.block.Block fb) {
        return new Tex(new net.minecraft.resources.ResourceLocation(com.wavesurvivor.WaveSurvivorMod.MODID, "block/build/" + n), fb == null ? null : fb.defaultBlockState());
    }

    public static final Tex AWNING = tex("awning_stripes", Blocks.RED_WOOL), AWNING_GOLD = tex("awning_stripes_gold", Blocks.YELLOW_WOOL),
            BALLISTA_WOOD = tex("ballista_wood", Blocks.DARK_OAK_PLANKS), BRONZE_BARREL = tex("bronze_barrel", Blocks.CUT_COPPER),
            BRONZE_BELL = tex("bronze_bell", Blocks.CUT_COPPER), GOLD_BELL = tex("gold_bell", Blocks.GOLD_BLOCK),
            CANVAS = tex("canvas_white", Blocks.WHITE_WOOL), CRATE = tex("crate", Blocks.SPRUCE_PLANKS),
            CLOTH = tex("garrison_cloth", Blocks.RED_WOOL), CLOTH_BLACK = tex("garrison_cloth_black", Blocks.BLACK_WOOL),
            CLOTH_BLUE = tex("garrison_cloth_blue", Blocks.BLUE_WOOL), CLOTH_GREEN = tex("garrison_cloth_green", Blocks.LIME_WOOL),
            INF_WALL = tex("infirmary_wall", Blocks.WHITE_CONCRETE), RED_CROSS = tex("red_cross_sign", Blocks.RED_CONCRETE),
            ROOF_RED = tex("roof_tiles_red", Blocks.RED_TERRACOTTA), RUNE = tex("rune_stone", Blocks.CRYING_OBSIDIAN),
            RUNE_E = tex("rune_stone_e", null), SANDBAG = tex("sandbag", Blocks.BROWN_WOOL);

    /** Tous les modèles à charger (ClientModEvents › ModelEvent.RegisterAdditional). */
    public static final java.util.List<Tex> ALL_TEX = java.util.List.of(AWNING, AWNING_GOLD, BALLISTA_WOOD, BRONZE_BARREL, BRONZE_BELL, GOLD_BELL, CANVAS, CRATE,
            CLOTH, CLOTH_BLACK, CLOTH_BLUE, CLOTH_GREEN, INF_WALL, RED_CROSS, ROOF_RED, RUNE, RUNE_E, SANDBAG);

    private void drawTex(PoseStack pose, MultiBufferSource buf, int light, Tex t) {
        var m = net.minecraft.client.Minecraft.getInstance().getModelManager().getModel(t.model());
        blocks.getModelRenderer().renderModel(pose.last(), buf.getBuffer(net.minecraft.client.renderer.Sheets.cutoutBlockSheet()), null, m,
                1f, 1f, 1f, light, OverlayTexture.NO_OVERLAY, net.minecraftforge.client.model.data.ModelData.EMPTY, net.minecraft.client.renderer.Sheets.cutoutBlockSheet());
    }

    /** Comme {@link #cube} mais avec une texture dédiée (vestiges : le bloc de repli, abîmé). */
    private void cube(PoseStack pose, MultiBufferSource buf, int light, Tex t, float x, float y, float z, float sx, float sy, float sz) {
        if (RuinFilter.active) {
            if (t.fallback() != null) cube(pose, buf, light, t.fallback(), x, y, z, sx, sy, sz);
            return;
        }
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale(sx, sy, sz);
        drawTex(pose, buf, light, t);
        pose.popPose();
    }

    private void spun(PoseStack pose, MultiBufferSource buf, int light, Tex t, float cx, float cy, float cz, float s, float ry, float rx, float rz) {
        if (RuinFilter.active) return;
        pose.pushPose();
        pose.translate(cx, cy, cz);
        pose.mulPose(Axis.YP.rotationDegrees(ry));
        pose.mulPose(Axis.XP.rotationDegrees(rx));
        pose.mulPose(Axis.ZP.rotationDegrees(rz));
        pose.scale(s, s, s);
        pose.translate(-0.5, -0.5, -0.5);
        drawTex(pose, buf, light, t);
        pose.popPose();
    }

    private void stepRoof(PoseStack pose, MultiBufferSource buf, int light, Tex t, float cx, float y, float cz, float w0, float step, float h, int floors) {
        for (int i = 0; i < floors; i++) {
            float w = w0 - step * i;
            if (w <= 0.05f) break;
            cube(pose, buf, light, t, cx - w / 2, y + h * i, cz - w / 2, w, h, w);
        }
    }

    // ─── 2.3 : outils des nouveaux bâtiments (paliers de niveau bien visibles) ───

    private static BlockState bs(net.minecraft.world.level.block.Block b) { return b.defaultBlockState(); }

    /** Liseré doré (niveau 3) autour d'un rectangle, à la hauteur y. */
    private void goldRim(PoseStack pose, MultiBufferSource buf, int lt, float x0, float y, float z0, float w, float d) {
        BlockState g = bs(Blocks.GOLD_BLOCK);
        cube(pose, buf, lt, g, x0 - 0.03f, y, z0 - 0.03f, w + 0.06f, 0.06f, 0.06f);
        cube(pose, buf, lt, g, x0 - 0.03f, y, z0 + d - 0.03f, w + 0.06f, 0.06f, 0.06f);
        cube(pose, buf, lt, g, x0 - 0.03f, y, z0 - 0.03f, 0.06f, 0.06f, d + 0.06f);
        cube(pose, buf, lt, g, x0 + w - 0.03f, y, z0 - 0.03f, 0.06f, 0.06f, d + 0.06f);
    }

    /** Braseros aux 4 coins d'une emprise 2×2 (niveau 3) : pilier, coupe dorée, braise lumineuse. */
    private void cornerBraziers(PoseStack pose, MultiBufferSource buf, int lt, float y, float t, BlockState pillar, BlockState fire) {
        for (float[] c : new float[][]{{-0.1f, -0.1f}, {1.85f, -0.1f}, {-0.1f, 1.85f}, {1.85f, 1.85f}}) {
            cube(pose, buf, lt, pillar, c[0], y, c[1], 0.25f, 0.7f, 0.25f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), c[0] - 0.03f, y + 0.7f, c[1] - 0.03f, 0.31f, 0.06f, 0.31f);
            float f = 0.16f + Mth.sin(t * 0.3f + c[0] * 3 + c[1]) * 0.02f;
            cube(pose, buf, GLOW, fire, c[0] + 0.125f - f / 2, y + 0.76f, c[1] + 0.125f - f / 2, f, f, f);
        }
    }

    /** Lanterne suspendue. */
    private void lantern(PoseStack pose, MultiBufferSource buf, float x, float y, float z, float s) {
        cube(pose, buf, GLOW, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), x, y, z, s, s, s);
    }

    /** Fanion sur un mât : mât de sapin de hauteur h posé en (x, y, z), drapeau qui ondule (laine). */
    private void pennant(PoseStack pose, MultiBufferSource buf, int lt, float t, float x, float y, float z, float h, BlockState wool, boolean gold) {
        cube(pose, buf, lt, bs(Blocks.SPRUCE_LOG), x, y, z, 0.08f, h, 0.08f);
        if (gold) cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), x - 0.02f, y + h, z - 0.02f, 0.12f, 0.12f, 0.12f);
        pose.pushPose();
        pose.translate(x + 0.08f, y + h, z + 0.04f);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(t * 0.15f + x) * 12f));
        cube(pose, buf, lt, wool, 0f, -0.35f, -0.015f, 0.45f, 0.3f, 0.03f);
        pose.popPose();
    }

    /** Bannière plate suspendue (laine) : sur la face nord (z) ou ouest (side). */
    private void hang(PoseStack pose, MultiBufferSource buf, int lt, BlockState wool, float x, float yTop, float z, float w, float h, boolean side) {
        if (side) cube(pose, buf, lt, wool, x, yTop - h, z, 0.03f, h, w);
        else cube(pose, buf, lt, wool, x, yTop - h, z, w, h, 0.03f);
        cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), side ? x - 0.01f : x + w / 2 - 0.05f, yTop - h * 0.45f, side ? z + w / 2 - 0.05f : z - 0.01f,
                side ? 0.05f : 0.1f, 0.1f, side ? 0.1f : 0.05f);
    }

    // ─── 6b : défenses ───

    /** Poutre fine (horizontale) entre deux points (x0, z0) → (x1, z1), à la hauteur y. */
    private void beam(PoseStack pose, MultiBufferSource buf, int lt, BlockState st, float x0, float y, float z0, float x1, float z1, float th) {
        float dx = x1 - x0, dz = z1 - z0, len = (float) Math.sqrt(dx * dx + dz * dz);
        pose.pushPose();
        pose.translate(x0, y, z0);
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(-dz, dx)));
        cube(pose, buf, lt, st, 0f, -th / 2, -th / 2, len, th, th);
        pose.popPose();
    }

    /**
     * Baliste : un vrai engin de siège qui pivote. Affût sur plateau tournant, arbrier incliné, deux bras recourbés, corde tendue,
     * carreau sur sa glissière, treuil à l'arrière. Niveau 1 bois ; 2 parapet de pierre, bras de fer, bannières ; 3 grande baliste dorée,
     * braseros aux coins.
     */
    private void ballista(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        plinth(pose, buf, lt, level, bs(Blocks.SPRUCE_PLANKS), 0.3f);
        BlockState stone = bs(Blocks.STONE_BRICKS);
        if (level >= 2) {
            cube(pose, buf, lt, stone, 0f, 1.3f, 0f, 2f, 0.3f, 0.15f);
            cube(pose, buf, lt, stone, 0f, 1.3f, 1.85f, 2f, 0.3f, 0.15f);
            cube(pose, buf, lt, stone, 0f, 1.3f, 0.15f, 0.15f, 0.3f, 1.7f);
            cube(pose, buf, lt, stone, 1.85f, 1.3f, 0.15f, 0.15f, 0.3f, 1.7f);
            hang(pose, buf, lt, bs(Blocks.RED_WOOL), 0.35f, 1.6f, -0.04f, 0.35f, 0.9f, false);
            hang(pose, buf, lt, bs(Blocks.RED_WOOL), 1.3f, 1.6f, -0.04f, 0.35f, 0.9f, false);
            for (int i = 0; i < 3; i++)   // râtelier de carreaux
                cube(pose, buf, lt, bs(Blocks.IRON_BARS), 1.6f + i * 0.07f, 1.3f, 0.35f, 0.05f, 0.05f, 1.2f);
        }
        if (level >= 3) cornerBraziers(pose, buf, lt, 1.6f, t, stone, bs(Blocks.MAGMA_BLOCK));
        else if (level == 2) for (float[] c : new float[][]{{0f, 0f}, {1.7f, 0f}, {0f, 1.7f}, {1.7f, 1.7f}})
            cube(pose, buf, lt, stone, c[0], 1.6f, c[1], 0.3f, 0.22f, 0.3f);   // merlons
        float s = level >= 3 ? 1.3f : level == 2 ? 1.12f : 1f;
        BlockState wood = bs(Blocks.SPRUCE_PLANKS), dark = bs(Blocks.DARK_OAK_PLANKS), log = bs(Blocks.DARK_OAK_LOG);
        BlockState arm = level >= 3 ? bs(Blocks.GOLD_BLOCK) : level == 2 ? bs(Blocks.IRON_BLOCK) : bs(Blocks.SPRUCE_LOG);
        BlockState trim = level >= 3 ? bs(Blocks.GOLD_BLOCK) : bs(Blocks.IRON_BLOCK);
        pose.pushPose();
        pose.translate(1f, 1.3f, 1f);
        pose.mulPose(Axis.YP.rotationDegrees((t * 0.6f) % 360f));
        pose.scale(s, s, s);
        cube(pose, buf, lt, level >= 2 ? trim : wood, -0.32f, 0f, -0.32f, 0.64f, 0.07f, 0.64f);   // plateau tournant
        cube(pose, buf, lt, log, -0.12f, 0.07f, -0.12f, 0.24f, 0.3f, 0.24f);                       // pivot
        cube(pose, buf, lt, BALLISTA_WOOD, -0.3f, 0.07f, -0.28f, 0.08f, 0.42f, 0.56f);             // flasques de l'affût
        cube(pose, buf, lt, BALLISTA_WOOD, 0.22f, 0.07f, -0.28f, 0.08f, 0.42f, 0.56f);
        pose.translate(0f, 0.46f, 0f);
        pose.mulPose(Axis.XP.rotationDegrees(-8f));   // nez légèrement levé
        cube(pose, buf, lt, BALLISTA_WOOD, -0.1f, 0f, -0.75f, 0.2f, 0.13f, 1.55f);                          // arbrier
        cube(pose, buf, lt, bs(Blocks.STRIPPED_DARK_OAK_LOG), -0.04f, 0.13f, -0.6f, 0.08f, 0.025f, 1.3f);   // glissière
        cube(pose, buf, lt, trim, -0.12f, -0.01f, 0.5f, 0.24f, 0.15f, 0.08f);                     // collier des bras
        // bras recourbés vers l'arrière, pointes, corde tendue jusqu'à la noix
        float tipX = 0.08f + 0.75f * (float) Math.cos(Math.toRadians(18)), tipZ = 0.6f - 0.75f * (float) Math.sin(Math.toRadians(18));
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(side * 0.08f, 0.07f, 0.6f);
            pose.mulPose(Axis.YP.rotationDegrees(side * 18f));
            cube(pose, buf, lt, arm, side > 0 ? 0f : -0.75f, -0.05f, -0.05f, 0.75f, 0.1f, 0.1f);
            cube(pose, buf, lt, trim, side > 0 ? 0.68f : -0.76f, -0.07f, -0.07f, 0.08f, 0.14f, 0.14f);
            pose.popPose();
            beam(pose, buf, lt, bs(Blocks.WHITE_WOOL), side * tipX, 0.07f, tipZ, 0f, -0.32f, 0.025f);
        }
        cube(pose, buf, lt, trim, -0.05f, 0.1f, -0.36f, 0.1f, 0.08f, 0.08f);                        // noix
        // carreau sur sa glissière (pointe selon la spécialisation)
        BlockState shaft = "chain".equals(v) ? bs(Blocks.CHAIN) : bs(Blocks.STRIPPED_SPRUCE_LOG);
        cube(pose, buf, lt, shaft, -0.03f, 0.155f, -0.3f, 0.06f, 0.06f, 1.25f);
        BlockState head = switch (v == null ? "" : v) {
            case "flaming" -> bs(Blocks.MAGMA_BLOCK);
            case "pierce" -> bs(Blocks.DIAMOND_BLOCK);
            case "chain" -> bs(Blocks.IRON_BLOCK);
            default -> bs(Blocks.IRON_BLOCK);
        };
        cube(pose, buf, "flaming".equals(v) || "pierce".equals(v) ? GLOW : lt, head, -0.06f, 0.13f, 0.95f, 0.12f, 0.11f, 0.16f);
        for (int i = 0; i < 2; i++) cube(pose, buf, lt, bs(Blocks.WHITE_WOOL), -0.07f + i * 0.1f, 0.17f, -0.32f, 0.04f, 0.06f, 0.12f);   // empennage
        // treuil à l'arrière avec ses manivelles
        cube(pose, buf, lt, log, -0.26f, -0.02f, -0.74f, 0.52f, 0.12f, 0.12f);
        float crank = (t * 3f) % 360f;
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(side * 0.3f, 0.04f, -0.68f);
            pose.mulPose(Axis.XP.rotationDegrees(crank));
            cube(pose, buf, lt, trim, -0.03f, -0.15f, -0.03f, 0.06f, 0.3f, 0.06f);
            pose.popPose();
        }
        pose.popPose();
    }

    /** Mortier : niveau 1 fût de basalte ; 2 sacs de sable, boulets, fût cerclé de fer ; 3 gros fût de bronze cerclé d'or, caisse de poudre, fanion. */
    private void mortar(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        plinth(pose, buf, lt, level, bs(Blocks.POLISHED_ANDESITE), 0.5f);
        if (level >= 2) {
            Tex sand = SANDBAG;
            cube(pose, buf, lt, sand, 0f, 1.5f, 0f, 2f, 0.22f, 0.25f);
            cube(pose, buf, lt, sand, 0f, 1.5f, 1.75f, 2f, 0.22f, 0.25f);
            cube(pose, buf, lt, sand, 0f, 1.5f, 0.25f, 0.25f, 0.22f, 1.5f);
            cube(pose, buf, lt, sand, 1.75f, 1.5f, 0.25f, 0.25f, 0.22f, 1.5f);
            cube(pose, buf, lt, bs(Blocks.SAND), 0.1f, 1.72f, 0.05f, 0.5f, 0.12f, 0.15f);
            cube(pose, buf, lt, bs(Blocks.SAND), 1.3f, 1.72f, 1.8f, 0.5f, 0.12f, 0.15f);
            BlockState ball = bs(Blocks.COAL_BLOCK);   // pile de boulets
            spun(pose, buf, lt, ball, 1.5f, 1.82f, 0.45f, 0.17f, 20f, 45f, 45f);
            spun(pose, buf, lt, ball, 1.32f, 1.82f, 0.45f, 0.17f, 0f, 45f, 45f);
            spun(pose, buf, lt, ball, 1.41f, 1.96f, 0.45f, 0.17f, 10f, 45f, 45f);
        }
        if (level >= 3) {
            cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.25f, 1.5f, 1.25f, 0.45f, 0.35f, 0.45f);   // caisse de poudre
            cube(pose, buf, GLOW, bs(Blocks.TNT), 0.33f, 1.85f, 1.33f, 0.29f, 0.2f, 0.29f);
            pennant(pose, buf, lt, t, 1.85f, 1.72f, 1.85f, 1.5f, bs(Blocks.RED_WOOL), true);
        }
        float recoil = Math.max(0, Mth.sin(t * 0.05f)) * 0.08f;
        pose.pushPose();
        pose.translate(1f, 1.5f, 1f);
        pose.mulPose(Axis.YP.rotationDegrees(t * 0.3f));
        BlockState band = level >= 3 ? bs(Blocks.GOLD_BLOCK) : level == 2 ? bs(Blocks.IRON_BLOCK) : bs(Blocks.DARK_OAK_PLANKS);
        cube(pose, buf, lt, level >= 3 ? bs(Blocks.CUT_COPPER) : bs(Blocks.STONE_BRICKS), -0.45f, 0f, -0.45f, 0.9f, 0.18f, 0.9f);   // affût tournant
        cube(pose, buf, lt, band, -0.48f, 0.12f, -0.48f, 0.96f, 0.05f, 0.96f);
        cube(pose, buf, lt, bs(Blocks.DARK_OAK_LOG), -0.42f, 0.18f, -0.12f, 0.12f, 0.45f, 0.24f);   // tourillons
        cube(pose, buf, lt, bs(Blocks.DARK_OAK_LOG), 0.30f, 0.18f, -0.12f, 0.12f, 0.45f, 0.24f);
        pose.translate(0f, 0.5f, 0f);
        pose.mulPose(Axis.XP.rotationDegrees(-30f));
        pose.translate(0f, -recoil, 0f);
        float r = level >= 3 ? 0.34f : level == 2 ? 0.3f : 0.26f, h = level >= 3 ? 1.15f : level == 2 ? 0.95f : 0.8f;
        BlockState body = level >= 3 ? bs(Blocks.CUT_COPPER) : level == 2 ? bs(Blocks.DEEPSLATE_TILES) : bs(Blocks.POLISHED_BASALT);
        if (level >= 3) cube(pose, buf, lt, BRONZE_BARREL, -r, -0.25f, -r, 2 * r, h, 2 * r);
        else cube(pose, buf, lt, body, -r, -0.25f, -r, 2 * r, h, 2 * r);
        float[] bands = level >= 2 ? new float[]{0.05f, h * 0.45f, h - 0.3f} : new float[]{0.1f, h - 0.3f};
        for (float by : bands) cube(pose, buf, lt, band, -r - 0.03f, -0.25f + by, -r - 0.03f, 2 * r + 0.06f, 0.08f, 2 * r + 0.06f);
        cube(pose, buf, lt, band, -r - 0.06f, -0.25f + h - 0.1f, -r - 0.06f, 2 * r + 0.12f, 0.12f, 2 * r + 0.12f);   // bouche
        BlockState mouth = switch (v == null ? "" : v) {
            case "incendiary" -> bs(Blocks.MAGMA_BLOCK);
            case "shrapnel" -> bs(Blocks.IRON_BLOCK);
            case "seismic" -> bs(Blocks.DRIPSTONE_BLOCK);
            default -> bs(Blocks.COAL_BLOCK);
        };
        cube(pose, buf, "incendiary".equals(v) ? GLOW : lt, mouth, -r + 0.06f, -0.25f + h - 0.02f, -r + 0.06f, 2 * r - 0.12f, 0.04f, 2 * r - 0.12f);
        pose.popPose();
    }

    /** Tour de flammes : niveau 1 colonne et brasier ; 2 cage de fer, évents rougeoyants ; 3 colonne cerclée d'or, couronne dorée, braseros aux coins. */
    private void flame(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        plinth(pose, buf, lt, level, bs(Blocks.POLISHED_BLACKSTONE_BRICKS), 0.4f);
        boolean blue = "blue".equals(v), napalm = "napalm".equals(v), lance = "lance".equals(v);
        BlockState fire = blue ? bs(Blocks.SOUL_LANTERN) : bs(Blocks.MAGMA_BLOCK);
        cube(pose, buf, lt, bs(Blocks.POLISHED_BLACKSTONE), 0.55f, 1.4f, 0.55f, 0.9f, 1.6f, 0.9f);
        cube(pose, buf, lt, bs(Blocks.BLACKSTONE), 0.35f, 3.0f, 0.35f, 1.3f, 0.2f, 1.3f);
        if (level >= 2) {
            for (int i = 0; i < 4; i++) {   // tiges de la cage
                double a = Math.toRadians(i * 90 + 45);
                cube(pose, buf, lt, bs(Blocks.LIGHTNING_ROD), 1f + (float) Math.cos(a) * 0.62f - 0.08f, 1.4f, 1f + (float) Math.sin(a) * 0.62f - 0.08f, 0.16f, 1.65f, 0.16f);
            }
            cube(pose, buf, lt, bs(Blocks.IRON_BLOCK), 0.38f, 2.2f, 0.38f, 1.24f, 0.06f, 1.24f);
            float pulse = 0.5f + Mth.sin(t * 0.25f) * 0.1f;
            for (float[] f : new float[][]{{0.52f, 0.85f}, {1.42f, 0.85f}}) {   // évents
                cube(pose, buf, GLOW, fire, f[0], 1.9f, f[1], 0.06f, pulse * 0.6f, 0.3f);
            }
            cube(pose, buf, GLOW, fire, 0.85f, 1.9f, 0.52f, 0.3f, pulse * 0.6f, 0.06f);
        }
        if (level >= 3) {
            for (float y : new float[]{1.55f, 2.6f}) goldRim(pose, buf, lt, 0.55f, y, 0.55f, 0.9f, 0.9f);
            goldRim(pose, buf, lt, 0.35f, 3.17f, 0.35f, 1.3f, 1.3f);
            for (int i = 0; i < 8; i++) {   // couronne dentelée
                double a = Math.toRadians(i * 45);
                cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 1f + (float) Math.cos(a) * 0.6f - 0.06f, 3.2f, 1f + (float) Math.sin(a) * 0.6f - 0.06f, 0.12f, 0.25f, 0.12f);
            }
            cornerBraziers(pose, buf, lt, 1.4f, t, bs(Blocks.POLISHED_BLACKSTONE_BRICKS), fire);
        }
        float g = (level >= 3 ? 0.9f : 0.7f) + Mth.sin(t * 0.3f) * 0.08f;
        cube(pose, buf, GLOW, fire, 1f - g / 2, 3.2f, 1f - g / 2, g, level >= 3 ? 0.5f : 0.35f, g);
        if (lance) spinBox(pose, buf, lt, bs(Blocks.IRON_BLOCK), 1f, 3.35f, 1f, 0.16f, 0.16f, 2.2f, t * 1.2f);   // longue buse
        if (napalm) for (float[] p : new float[][]{{0.1f, 0.2f}, {1.5f, 0.1f}, {0.3f, 1.6f}})   // flaques au pied
            cube(pose, buf, GLOW, bs(Blocks.SHROOMLIGHT), p[0], 1.41f, p[1], 0.35f, 0.02f, 0.3f);
    }

    /** Tour de guet : niveau 1 tour de bois ; 2 croisillons, échelle, bannière ; 3 pied de pierre, flèche dorée et feu de signal. */
    private void watchtower(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, Level lvl, String v) {
        for (float[] c : new float[][]{{0f, 0f}, {1.8f, 0f}, {0f, 1.8f}, {1.8f, 1.8f}}) {
            cube(pose, buf, lt, bs(Blocks.SPRUCE_LOG), c[0], 1.0f, c[1], 0.2f, 5.0f, 0.2f);
            if (level >= 3) {
                cube(pose, buf, lt, bs(Blocks.STONE_BRICKS), c[0] - 0.08f, 1.0f, c[1] - 0.08f, 0.36f, 1.2f, 0.36f);
                cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), c[0] - 0.1f, 2.2f, c[1] - 0.1f, 0.4f, 0.06f, 0.4f);
            }
        }
        for (float y : new float[]{2.2f, 3.8f}) {
            cube(pose, buf, lt, bs(Blocks.STRIPPED_SPRUCE_LOG), 0.2f, y, 0.05f, 1.6f, 0.12f, 0.1f);
            cube(pose, buf, lt, bs(Blocks.STRIPPED_SPRUCE_LOG), 0.2f, y, 1.85f, 1.6f, 0.12f, 0.1f);
            if (level >= 2) {
                cube(pose, buf, lt, bs(Blocks.STRIPPED_SPRUCE_LOG), 0.05f, y, 0.2f, 0.1f, 0.12f, 1.6f);
                cube(pose, buf, lt, bs(Blocks.STRIPPED_SPRUCE_LOG), 1.85f, y, 0.2f, 0.1f, 0.12f, 1.6f);
            }
        }
        if (level >= 2) {
            for (float z : new float[]{0.05f, 1.85f}) for (int s = -1; s <= 1; s += 2) {   // croisillons en X sur deux faces
                pose.pushPose();
                pose.translate(1f, 3.0f, z + 0.05f);
                pose.mulPose(Axis.ZP.rotationDegrees(s * 42f));
                cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), -1.05f, -0.05f, -0.04f, 2.1f, 0.1f, 0.08f);
                pose.popPose();
            }
            cube(pose, buf, lt, bs(Blocks.LADDER), 0.7f, 1.0f, -0.05f, 0.6f, 5.0f, 0.05f);
            hang(pose, buf, lt, bs(Blocks.BLUE_WOOL), 0.25f, 5.95f, -0.2f, 0.45f, 1.1f, false);
            hang(pose, buf, lt, bs(Blocks.BLUE_WOOL), 1.3f, 5.95f, -0.2f, 0.45f, 1.1f, false);
        }
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), -0.15f, 6.0f, -0.15f, 2.3f, 0.15f, 2.3f);
        cube(pose, buf, lt, bs(Blocks.SPRUCE_FENCE), -0.15f, 6.15f, -0.15f, 2.3f, 0.45f, 0.1f);
        cube(pose, buf, lt, bs(Blocks.SPRUCE_FENCE), -0.15f, 6.15f, 2.05f, 2.3f, 0.45f, 0.1f);
        stepRoof(pose, buf, lt, bs(Blocks.DARK_OAK_PLANKS), 1f, 6.9f, 1f, 2.4f, 0.6f, 0.2f, 4);
        cube(pose, buf, GLOW, bs(Blocks.LANTERN), 0.8f, 6.15f, 0.8f, 0.4f, 0.45f, 0.4f);
        item(pose, buf, lt, lvl, new ItemStack(Items.SPYGLASS), 1f, 6.6f, 1f, "hawkeye".equals(v) ? 1.1f : 0.7f, t * 1.5f, 90f);
        if (level >= 3) {
            goldRim(pose, buf, lt, -0.15f, 6.12f, -0.15f, 2.3f, 2.3f);
            pennant(pose, buf, lt, t, 0.96f, 7.7f, 0.96f, 0.6f, bs(Blocks.YELLOW_WOOL), true);   // flèche et fanion
            BlockState beacon = "signal".equals(v) ? bs(Blocks.MAGMA_BLOCK) : "beacon".equals(v) ? bs(Blocks.SEA_LANTERN) : bs(Blocks.GLOWSTONE);
            float b = 0.3f + Mth.sin(t * 0.2f) * 0.04f;
            cube(pose, buf, GLOW, beacon, 1f - b / 2, 8.45f, 1f - b / 2, b, b, b);
        } else if (level >= 2) item(pose, buf, GLOW, lvl, new ItemStack(Items.GLOW_INK_SAC), 1f, 7.9f, 1f, 0.5f, -t * 2f, 0f);
    }

    /** Tour arcanique : niveau 1 pilier et cristal ; 2 pierres runiques en orbite, tentures violettes ; 3 anneaux dorés, couronne de lumière, grand cristal. */
    private void arcane(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        plinth(pose, buf, lt, level, bs(Blocks.PURPUR_BLOCK), 0.3f);
        cube(pose, buf, lt, bs(Blocks.PURPUR_PILLAR), 0.6f, 1.3f, 0.6f, 0.8f, 2.0f, 0.8f);
        cube(pose, buf, lt, bs(Blocks.CHISELED_QUARTZ_BLOCK), 0.45f, 3.3f, 0.45f, 1.1f, 0.2f, 1.1f);
        float bob = Mth.sin(t * 0.07f) * 0.12f;
        if (level >= 2) {
            hang(pose, buf, lt, bs(Blocks.PURPLE_WOOL), 0.75f, 3.25f, 0.57f, 0.5f, 1.3f, false);
            hang(pose, buf, lt, bs(Blocks.PURPLE_WOOL), 0.57f, 3.25f, 0.75f, 0.5f, 1.3f, true);
            for (int i = 0; i < 4; i++) {   // pierres runiques
                double a = Math.toRadians(-t * 1.5f + i * 90);
                spun(pose, buf, lt, RUNE, 1f + (float) Math.cos(a) * 1.35f, 2.0f + Mth.sin(t * 0.05f + i) * 0.15f, 1f + (float) Math.sin(a) * 1.35f, 0.25f, t * 2f, 0f, 0f);
                spun(pose, buf, GLOW, RUNE_E, 1f + (float) Math.cos(a) * 1.35f, 2.0f + Mth.sin(t * 0.05f + i) * 0.15f, 1f + (float) Math.sin(a) * 1.35f, 0.253f, t * 2f, 0f, 0f);   // rune lumineuse
            }
        }
        if (level >= 3) {
            for (float y : new float[]{1.6f, 2.5f}) goldRim(pose, buf, lt, 0.6f, y, 0.6f, 0.8f, 0.8f);
            goldRim(pose, buf, lt, 0.45f, 3.47f, 0.45f, 1.1f, 1.1f);
            for (int i = 0; i < 6; i++) {   // couronne de lumière
                double a = Math.toRadians(t * 1.2f + i * 60);
                cube(pose, buf, GLOW, bs(Blocks.END_ROD), 1f + (float) Math.cos(a) * 0.5f - 0.04f, 3.5f, 1f + (float) Math.sin(a) * 0.5f - 0.04f, 0.08f, 0.5f, 0.08f);
            }
        }
        BlockState core = switch (v == null ? "" : v) {
            case "fireball" -> bs(Blocks.MAGMA_BLOCK);
            case "lightning" -> bs(Blocks.SEA_LANTERN);
            case "icicle" -> bs(Blocks.BLUE_ICE);
            default -> bs(Blocks.AMETHYST_BLOCK);
        };
        spun(pose, buf, GLOW, core, 1f, 4.1f + bob, 1f, level >= 3 ? 0.75f : 0.55f, t * 2.5f, 45f, 35f);
        for (int i = 0; i < 2 + level; i++) {
            double a = Math.toRadians(t * 3f + i * (360.0 / (2 + level)));
            spun(pose, buf, GLOW, bs(Blocks.AMETHYST_CLUSTER), 1f + (float) Math.cos(a) * 0.9f, 3.9f + bob, 1f + (float) Math.sin(a) * 0.9f, 0.3f, t * 4f, 0f, 0f);
        }
    }

    // ─── 2.3 (6c) : soutien, économie, utilitaires ───

    /**
     * Infirmerie (3×3) : maison de soins blanche, colombages de bouleau, grande croix rouge, toit rouge à deux pans, porche couvert.
     * Niveau 2 : lits de camp sous le porche, alambic, lanternes, fanion à croix ; niveau 3 : clocheton à croix lumineuse, faîte doré,
     * cheminée.
     */
    private void infirmary(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        BlockState log = bs(Blocks.BIRCH_LOG), red = bs(Blocks.RED_CONCRETE);
        Tex wall = INF_WALL, roof = ROOF_RED;
        BlockState glass = bs(Blocks.LIGHT_BLUE_STAINED_GLASS);
        cube(pose, buf, lt, bs(Blocks.SMOOTH_STONE), 0f, 1.0f, 0f, 3f, 0.1f, 3f);
        float z0 = 0.95f, z1 = 2.85f, x0 = 0.15f, x1 = 2.85f, top = 2.6f, cz = (z0 + z1) / 2;
        cube(pose, buf, lt, wall, x0, 1.1f, z0, x1 - x0, top - 1.1f, z1 - z0);
        for (float[] c : new float[][]{{x0 - 0.05f, z0 - 0.05f}, {x1 - 0.13f, z0 - 0.05f}, {x0 - 0.05f, z1 - 0.13f}, {x1 - 0.13f, z1 - 0.13f}, {1.42f, z0 - 0.05f}})
            cube(pose, buf, lt, log, c[0], 1.1f, c[1], 0.18f, top - 1.0f, 0.18f);
        cube(pose, buf, lt, log, x0 - 0.05f, top - 0.05f, z0 - 0.05f, x1 - x0 + 0.1f, 0.12f, z1 - z0 + 0.1f);
        cube(pose, buf, lt, log, x0 - 0.03f, 1.75f, z0 - 0.04f, x1 - x0 + 0.06f, 0.08f, 0.04f);   // lisse
        // façade : double porte, fenêtres, grande croix
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 1.15f, 1.1f, z0 - 0.03f, 0.27f, 0.95f, 0.04f);
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 1.6f, 1.1f, z0 - 0.03f, 0.27f, 0.95f, 0.04f);
        for (float x : new float[]{0.4f, 2.2f}) cube(pose, buf, lt, glass, x, 1.3f, z0 - 0.02f, 0.4f, 0.4f, 0.02f);
        cube(pose, buf, lt, RED_CROSS, 1.2f, 1.86f, z0 - 0.045f, 0.6f, 0.6f, 0.035f);   // panneau à croix rouge
        for (float z : new float[]{1.3f, 2.1f}) {   // fenêtres des côtés et de l'arrière
            cube(pose, buf, lt, glass, x0 - 0.02f, 1.45f, z, 0.02f, 0.4f, 0.45f);
            cube(pose, buf, lt, glass, x1, 1.45f, z, 0.02f, 0.4f, 0.45f);
        }
        cube(pose, buf, lt, glass, 0.6f, 1.45f, z1, 0.5f, 0.4f, 0.02f);
        cube(pose, buf, lt, glass, 1.9f, 1.45f, z1, 0.5f, 0.4f, 0.02f);
        // toit à deux pans (faîtage selon X) et pignons blancs
        float ry = top + 0.07f;
        for (int i = 0; i < 7; i++) {
            float d = 1.2f - i * 0.18f;
            if (d <= 0.05f) break;
            cube(pose, buf, lt, roof, 0.0f, ry + i * 0.15f, cz - d, 3.0f, 0.15f, d * 2);
            float g = d - 0.2f;
            if (g > 0.05f) {
                cube(pose, buf, lt, wall, x0 + 0.02f, ry + i * 0.15f, cz - g, 0.05f, 0.15f, g * 2);
                cube(pose, buf, lt, wall, x1 - 0.07f, ry + i * 0.15f, cz - g, 0.05f, 0.15f, g * 2);
            }
        }
        float ridge = ry + 6 * 0.15f + 0.15f;
        // porche couvert sur toute la façade
        for (float x : new float[]{0.08f, 2.78f}) cube(pose, buf, lt, log, x, 1.1f, 0.05f, 0.14f, 1.25f, 0.14f);
        cube(pose, buf, lt, log, 0.05f, 2.33f, 0.03f, 2.9f, 0.1f, 0.18f);
        cube(pose, buf, lt, CANVAS, 0.0f, 2.43f, 0.0f, 3.0f, 0.07f, z0);
        cube(pose, buf, lt, red, 0.0f, 2.36f, -0.01f, 3.0f, 0.07f, 0.03f);
        cube(pose, buf, lt, bs(Blocks.OAK_PLANKS), 0.3f, 1.1f, 0.35f, 0.7f, 0.25f, 0.25f);   // banc
        if (level >= 2) {
            for (float x : new float[]{2.0f}) {   // lit de camp
                cube(pose, buf, lt, CANVAS, x, 1.1f, 0.1f, 0.7f, 0.22f, 0.45f);
                cube(pose, buf, lt, bs(Blocks.RED_WOOL), x + 0.45f, 1.32f, 0.12f, 0.23f, 0.04f, 0.41f);
            }
            cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.25f, 1.1f, 2.95f, 0.5f, 0.45f, 0.35f);   // établi d'apothicaire (arrière)
            cube(pose, buf, lt, bs(Blocks.BREWING_STAND), 0.33f, 1.55f, 2.97f, 0.35f, 0.35f, 0.3f);
            cube(pose, buf, lt, bs(Blocks.WATER_CAULDRON), 2.2f, 1.1f, 2.9f, 0.45f, 0.45f, 0.45f);
            lantern(pose, buf, 0.6f, 2.05f, 0.2f, 0.25f);
            lantern(pose, buf, 2.2f, 2.05f, 0.2f, 0.25f);
            pennant(pose, buf, lt, t, -0.15f, 1.1f, 0.1f, 1.9f, bs(Blocks.WHITE_WOOL), false);
            cube(pose, buf, lt, red, -0.03f, 2.75f, 0.12f, 0.15f, 0.05f, 0.04f);
        }
        if (level >= 3) {
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.0f, ridge - 0.02f, cz - 0.06f, 3.0f, 0.06f, 0.12f);
            goldRim(pose, buf, lt, x0 - 0.05f, top + 0.05f, z0 - 0.05f, x1 - x0 + 0.1f, z1 - z0 + 0.1f);
            // clocheton au centre du faîte, croix lumineuse qui palpite
            cube(pose, buf, lt, wall, 1.2f, ridge - 0.15f, cz - 0.3f, 0.6f, 0.6f, 0.6f);
            stepRoof(pose, buf, lt, roof, 1.5f, ridge + 0.45f, cz, 0.8f, 0.25f, 0.12f, 3);
            float p = 0.85f + Mth.sin(t * 0.15f) * 0.15f;
            BlockState glowRed = bs(Blocks.RED_STAINED_GLASS);
            cube(pose, buf, GLOW, glowRed, 1.45f, ridge + 0.85f, cz - 0.03f, 0.1f, 0.45f * p, 0.06f);
            cube(pose, buf, GLOW, glowRed, 1.33f, ridge + 1.0f, cz - 0.03f, 0.34f, 0.1f, 0.06f);
            cube(pose, buf, lt, bs(Blocks.BRICKS), 2.35f, ridge - 0.6f, 2.2f, 0.3f, 0.9f, 0.3f);   // cheminée
            if ("hospital".equals(v)) {   // second lit
                cube(pose, buf, lt, CANVAS, 1.1f, 1.1f, 0.1f, 0.7f, 0.22f, 0.45f);
                cube(pose, buf, lt, bs(Blocks.RED_WOOL), 1.55f, 1.32f, 0.12f, 0.23f, 0.04f, 0.41f);
            }
            if ("apothecary".equals(v)) cube(pose, buf, GLOW, bs(Blocks.BREWING_STAND), 0.95f, 1.55f, 2.97f, 0.35f, 0.35f, 0.3f);
            if ("triage".equals(v)) cube(pose, buf, lt, bs(Blocks.ANVIL), 1.1f, 1.1f, 0.15f, 0.45f, 0.35f, 0.4f);
        }
    }

    /** Cloche d'alarme : vrai beffroi. Niveau 1 cloche de bronze ; 2 socle de pierre, cloche dorée, tentures ; 3 grande cloche, flèche dorée, lanternes. */
    private void alarmBell(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        BlockState post = bs(Blocks.DARK_OAK_LOG), plank = bs(Blocks.DARK_OAK_PLANKS);
        float base = level >= 2 ? 0.35f : 0.15f;
        cube(pose, buf, lt, level >= 2 ? bs(Blocks.STONE_BRICKS) : bs(Blocks.COBBLESTONE), -0.05f, 1.0f, -0.05f, 1.1f, base, 1.1f);
        float y0 = 1.0f + base, top = y0 + 1.5f;
        for (float[] c : new float[][]{{0f, 0f}, {0.86f, 0f}, {0f, 0.86f}, {0.86f, 0.86f}})
            cube(pose, buf, lt, post, c[0], y0, c[1], 0.14f, top - y0, 0.14f);
        cube(pose, buf, lt, plank, -0.05f, top, -0.05f, 1.1f, 0.12f, 1.1f);
        cube(pose, buf, lt, post, 0.0f, top - 0.2f, 0.45f, 1.0f, 0.1f, 0.1f);   // poutre de la cloche
        stepRoof(pose, buf, lt, level >= 3 ? bs(Blocks.DEEPSLATE_TILES) : plank, 0.5f, top + 0.12f, 0.5f, 1.25f, 0.24f, 0.14f, 5);
        float sw = Mth.sin(t * 0.12f) * ("tocsin".equals(v) ? 22f : 12f);
        float bw = level >= 3 ? 0.5f : level == 2 ? 0.42f : 0.36f, bh = bw * 1.15f;
        Tex bell = level >= 2 ? GOLD_BELL : BRONZE_BELL;
        pose.pushPose();
        pose.translate(0.5f, top - 0.15f, 0.5f);
        pose.mulPose(Axis.XP.rotationDegrees(sw));
        cube(pose, buf, lt, bell, -bw * 0.35f, -0.12f, -bw * 0.35f, bw * 0.7f, 0.12f, bw * 0.7f);   // couronne
        cube(pose, buf, lt, bell, -bw / 2, -0.12f - bh, -bw / 2, bw, bh, bw);                       // corps
        cube(pose, buf, lt, bell, -bw / 2 - 0.05f, -0.12f - bh, -bw / 2 - 0.05f, bw + 0.1f, 0.08f, bw + 0.1f);   // lèvre
        cube(pose, buf, lt, bs(Blocks.IRON_BLOCK), -0.05f, -0.2f - bh, -0.05f, 0.1f, 0.12f, 0.1f);  // battant
        cube(pose, buf, lt, bs(Blocks.WHITE_WOOL), -0.02f, -0.12f - bh - 0.3f, -0.02f, 0.04f, 0.3f, 0.04f);   // corde (courte)
        pose.popPose();
        if (level >= 2) {
            hang(pose, buf, lt, bs(Blocks.RED_WOOL), 0.18f, top - 0.05f, -0.04f, 0.25f, 0.7f, false);
            hang(pose, buf, lt, bs(Blocks.RED_WOOL), 0.57f, top - 0.05f, -0.04f, 0.25f, 0.7f, false);
        }
        if (level >= 3) {
            goldRim(pose, buf, lt, -0.05f, top + 0.09f, -0.05f, 1.1f, 1.1f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.45f, top + 0.82f, 0.45f, 0.1f, 0.45f, 0.1f);
            spun(pose, buf, GLOW, bs(Blocks.GOLD_BLOCK), 0.5f, top + 1.32f, 0.5f, 0.14f, t * 3f, 45f, 45f);
            lantern(pose, buf, -0.15f, top - 0.35f, -0.15f, 0.26f);
            lantern(pose, buf, 0.89f, top - 0.35f, 0.89f, 0.26f);
        }
    }

    /** Bannière de garnison : niveau 1 mât et bannière ; 2 deux bannières croisées, socle de pierre ; 3 aigle doré, liseré d'or, braseros. */
    private void garrisonBanner(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v, Level lvl) {
        // râtelier d'armes au pied du mât : c'est le point de ralliement de la garnison
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.05f, 1.0f, 0.88f, 0.9f, 0.08f, 0.1f);
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.05f, 1.55f, 0.88f, 0.9f, 0.06f, 0.1f);
        for (float x : new float[]{0.05f, 0.87f}) cube(pose, buf, lt, bs(Blocks.SPRUCE_LOG), x, 1.0f, 0.86f, 0.08f, 0.7f, 0.12f);
        item(pose, buf, lt, lvl, new ItemStack(Items.IRON_SWORD), 0.3f, 1.35f, 0.95f, 0.55f, 0f, 135f);
        item(pose, buf, lt, lvl, new ItemStack(level >= 3 ? Items.GOLDEN_SWORD : Items.IRON_SWORD), 0.55f, 1.35f, 0.95f, 0.55f, 0f, 135f);
        item(pose, buf, lt, lvl, new ItemStack(Items.IRON_AXE), 0.75f, 1.35f, 0.95f, 0.5f, 0f, 135f);
        if (level >= 2) {
            item(pose, buf, lt, lvl, new ItemStack(Items.SHIELD), 0.05f, 1.35f, 0.5f, 0.5f, 90f, 0f);
            item(pose, buf, lt, lvl, new ItemStack(Items.SHIELD), 0.95f, 1.35f, 0.5f, 0.5f, -90f, 0f);
        }
        Tex cloth = "fury".equals(v) ? CLOTH_BLACK : "healing_banner".equals(v) ? CLOTH_GREEN : "bastion".equals(v) ? CLOTH_BLUE : CLOTH;
        cube(pose, buf, lt, bs(Blocks.STONE_BRICKS), level >= 2 ? 0.05f : 0.2f, 1.0f, level >= 2 ? 0.05f : 0.2f, level >= 2 ? 0.9f : 0.6f, level >= 2 ? 0.3f : 0.2f, level >= 2 ? 0.9f : 0.6f);
        float y0 = level >= 2 ? 1.3f : 1.2f, h = level >= 3 ? 2.6f : 2.0f;
        cube(pose, buf, lt, bs(Blocks.SPRUCE_LOG), 0.44f, y0, 0.44f, 0.12f, h, 0.12f);
        float barY = y0 + h - 0.15f;
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.1f, barY, 0.45f, 0.8f, 0.08f, 0.1f);
        float wave = Mth.sin(t * 0.15f) * 6f;
        pose.pushPose();
        pose.translate(0.5f, barY, 0.5f);
        pose.mulPose(Axis.XP.rotationDegrees(wave));
        cube(pose, buf, lt, cloth, -0.35f, -1.25f, -0.03f, 0.7f, 1.2f, 0.04f);
        cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), -0.1f, -0.75f, -0.05f, 0.2f, 0.2f, 0.08f);
        if (level >= 3) {   // liseré d'or et franges
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), -0.37f, -1.27f, -0.035f, 0.74f, 0.05f, 0.05f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), -0.37f, -1.25f, -0.035f, 0.04f, 1.2f, 0.05f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.33f, -1.25f, -0.035f, 0.04f, 1.2f, 0.05f);
        }
        pose.popPose();
        if (level >= 2) {   // seconde bannière, sur un mât incliné
            pose.pushPose();
            pose.translate(0.5f, y0 + 0.2f, 0.5f);
            pose.mulPose(Axis.ZP.rotationDegrees(-25f));
            cube(pose, buf, lt, bs(Blocks.SPRUCE_LOG), -0.04f, 0f, -0.04f, 0.08f, 1.7f, 0.08f);
            cube(pose, buf, lt, cloth, 0.04f, 1.05f, -0.02f, 0.45f, 0.6f, 0.03f);
            pose.popPose();
            pose.pushPose();
            pose.translate(0.5f, y0 + 0.2f, 0.5f);
            pose.mulPose(Axis.ZP.rotationDegrees(25f));
            cube(pose, buf, lt, bs(Blocks.SPRUCE_LOG), -0.04f, 0f, -0.04f, 0.08f, 1.7f, 0.08f);
            cube(pose, buf, lt, cloth, -0.49f, 1.05f, -0.02f, 0.45f, 0.6f, 0.03f);
            pose.popPose();
        }
        if (level >= 3) {   // aigle doré au sommet, braseros
            float ty = y0 + h;
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.4f, ty, 0.42f, 0.2f, 0.25f, 0.16f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.15f, ty + 0.12f, 0.46f, 0.7f, 0.08f, 0.08f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.45f, ty + 0.25f, 0.4f, 0.1f, 0.12f, 0.12f);
            for (float x : new float[]{-0.1f, 0.85f}) {
                cube(pose, buf, lt, bs(Blocks.STONE_BRICKS), x, 1.3f, 0.85f, 0.25f, 0.5f, 0.25f);
                float f = 0.16f + Mth.sin(t * 0.3f + x) * 0.02f;
                cube(pose, buf, GLOW, bs(Blocks.MAGMA_BLOCK), x + 0.125f - f / 2, 1.8f, 0.975f - f / 2, f, f, f);
            }
        }
    }

    /** Scierie : niveau 1 plancher, rondins, lame ; 2 abri sur poteaux, tas de sciure ; 3 roue à aubes qui tourne, liseré d'or. */
    private void sawmill(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        cube(pose, buf, lt, bs(Blocks.OAK_PLANKS), 0f, 1.0f, 0f, 2f, 0.2f, 2f);
        int logs = "yield".equals(v) ? 4 : 3;
        for (int i = 0; i < logs; i++) cube(pose, buf, lt, bs(Blocks.OAK_LOG), 0.1f, 1.2f + i * 0.35f, 1.1f, 1.8f, 0.35f, 0.35f);
        cube(pose, buf, lt, bs(Blocks.STRIPPED_OAK_LOG), 0.2f, 1.2f, 0.2f, 0.25f, 1.2f, 0.25f);
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.8f, 1.2f, 0.25f, 0.9f, 0.4f, 0.5f);   // table de sciage
        spun(pose, buf, lt, bs(Blocks.STONECUTTER), 1.25f, 1.85f, 0.5f, level >= 2 ? 0.75f : 0.6f, 0f, 0f, t * 8f);
        if (level >= 2) {
            for (float[] c : new float[][]{{0.05f, 0.05f}, {1.83f, 0.05f}, {0.05f, 1.83f}, {1.83f, 1.83f}})
                cube(pose, buf, lt, bs(Blocks.OAK_LOG), c[0], 1.2f, c[1], 0.12f, 1.35f, 0.12f);
            stepRoof(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 1f, 2.55f, 1f, 2.2f, 0.5f, 0.12f, 3);
            cube(pose, buf, lt, bs(Blocks.SAND), 1.5f, 1.2f, 0.85f, 0.35f, 0.12f, 0.25f);   // sciure
        }
        if (level >= 3) {   // roue à aubes (côté ouest), tourne autour de l'axe X
            pose.pushPose();
            pose.translate(-0.15f, 1.75f, 1.0f);
            pose.mulPose(Axis.XP.rotationDegrees(t * 2f));
            for (int i = 0; i < 6; i++) {
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(i * 30f));
                cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), -0.08f, -0.7f, -0.05f, 0.16f, 1.4f, 0.1f);
                pose.popPose();
            }
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), -0.1f, -0.12f, -0.12f, 0.2f, 0.24f, 0.24f);
            pose.popPose();
            goldRim(pose, buf, lt, 0f, 2.53f, 0f, 2f, 2f);
            if ("carpentry".equals(v)) cube(pose, buf, lt, bs(Blocks.CRAFTING_TABLE), 1.45f, 1.2f, 1.5f, 0.4f, 0.4f, 0.4f);
            if ("sap".equals(v)) cube(pose, buf, GLOW, bs(Blocks.HONEY_BLOCK), 1.5f, 1.2f, 1.55f, 0.3f, 0.3f, 0.3f);
        }
    }

    /** Carrière : niveau 1 blocs taillés et pioche ; 2 grue de bois avec un bloc qui se balance ; 3 grue cerclée d'or, palettes de briques, lanterne. */
    private void quarry(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        cube(pose, buf, lt, bs(Blocks.COBBLESTONE), 0f, 1.0f, 0f, 2f, 0.15f, 2f);
        cube(pose, buf, lt, bs(Blocks.STONE), 0.1f, 1.15f, 0.1f, 0.7f, 0.7f, 0.7f);
        cube(pose, buf, lt, bs(Blocks.STONE_BRICKS), 1.0f, 1.15f, 0.2f, 0.8f, 0.4f, 0.8f);
        cube(pose, buf, lt, bs(Blocks.STONECUTTER), 0.3f, 1.15f, 1.1f, 0.7f, 0.5f, 0.7f);
        spun(pose, buf, lt, bs(Blocks.IRON_BLOCK), 1.45f, 1.7f + Mth.sin(t * 0.2f) * 0.05f, 1.45f, 0.15f, t, 30f, 0f);
        if (level >= 2) {   // grue
            BlockState mast = level >= 3 ? bs(Blocks.STRIPPED_SPRUCE_LOG) : bs(Blocks.SPRUCE_LOG);
            cube(pose, buf, lt, mast, 1.75f, 1.15f, 1.75f, 0.18f, 2.0f, 0.18f);
            cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.45f, 3.1f, 1.78f, 1.5f, 0.12f, 0.12f);
            float sw = Mth.sin(t * 0.08f) * 8f;
            pose.pushPose();
            pose.translate(0.6f, 3.1f, 1.84f);
            pose.mulPose(Axis.ZP.rotationDegrees(sw));
            cube(pose, buf, lt, bs(Blocks.CHAIN), -0.05f, -0.9f, -0.05f, 0.1f, 0.9f, 0.1f);
            cube(pose, buf, lt, "geode".equals(v) ? bs(Blocks.AMETHYST_BLOCK) : bs(Blocks.STONE_BRICKS), -0.2f, -1.25f, -0.2f, 0.4f, 0.35f, 0.4f);
            pose.popPose();
        }
        if (level >= 3) {
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 1.72f, 3.0f, 1.72f, 0.24f, 0.08f, 0.24f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.43f, 3.22f, 1.76f, 1.54f, 0.04f, 0.16f);
            lantern(pose, buf, 1.85f, 2.75f, 1.5f, 0.25f);
            BlockState brick = "masonry".equals(v) ? bs(Blocks.CHISELED_STONE_BRICKS) : bs(Blocks.POLISHED_ANDESITE);
            for (int i = 0; i < 3; i++) cube(pose, buf, lt, brick, 1.05f + (i % 2) * 0.05f, 1.55f + i * 0.25f, 0.25f, 0.7f, 0.25f, 0.7f);
            goldRim(pose, buf, lt, 0f, 1.12f, 0f, 2f, 2f);
            if ("geode".equals(v)) spun(pose, buf, GLOW, bs(Blocks.AMETHYST_CLUSTER), 0.45f, 2.1f, 0.45f, 0.35f, t * 2f, 0f, 0f);
        }
    }

    /** Mine : niveau 1 entrée boisée, rails, wagonnet ; 2 lanternes, 2e wagonnet de charbon, étais renforcés ; 3 chevalement à roue qui tourne, or. */
    private void mine(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        cube(pose, buf, lt, bs(Blocks.DEEPSLATE_BRICKS), 0f, 1.0f, 0.6f, 2f, 1.6f, 1.4f);
        cube(pose, buf, lt, bs(Blocks.BLACK_CONCRETE), 0.6f, 1.0f, 0.58f, 0.8f, 1.1f, 0.05f);
        BlockState beam = level >= 3 ? bs(Blocks.STRIPPED_DARK_OAK_LOG) : bs(Blocks.SPRUCE_LOG);
        cube(pose, buf, lt, beam, 0.45f, 1.0f, 0.5f, 0.15f, 1.3f, 0.15f);
        cube(pose, buf, lt, beam, 1.4f, 1.0f, 0.5f, 0.15f, 1.3f, 0.15f);
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.4f, 2.25f, 0.45f, 1.2f, 0.15f, 0.2f);
        cube(pose, buf, lt, bs(Blocks.RAIL), 0.6f, 1.0f, 0f, 0.8f, 0.1f, 0.6f);
        BlockState ore = "deep".equals(v) ? bs(Blocks.DEEPSLATE_DIAMOND_ORE) : level >= 3 ? bs(Blocks.GOLD_ORE) : bs(Blocks.IRON_ORE);
        cube(pose, buf, lt, bs(Blocks.IRON_BLOCK), 0.7f, 1.05f, 0.05f, 0.6f, 0.35f, 0.4f);
        cube(pose, buf, lt, ore, 0.8f, 1.4f, 0.12f, 0.4f, 0.15f, 0.25f);
        if (level >= 2) {
            cube(pose, buf, lt, beam, 0.3f, 1.0f, 0.42f, 0.12f, 1.45f, 0.12f);
            cube(pose, buf, lt, beam, 1.58f, 1.0f, 0.42f, 0.12f, 1.45f, 0.12f);
            cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.25f, 2.4f, 0.38f, 1.5f, 0.12f, 0.22f);
            lantern(pose, buf, 0.27f, 2.05f, 0.18f, 0.25f);
            lantern(pose, buf, 1.48f, 2.05f, 0.18f, 0.25f);
            cube(pose, buf, lt, bs(Blocks.IRON_BLOCK), -0.1f, 1.0f, 0.05f, 0.5f, 0.3f, 0.35f);
            cube(pose, buf, lt, bs(Blocks.COAL_ORE), -0.02f, 1.3f, 0.1f, 0.34f, 0.12f, 0.25f);
        }
        if (level >= 3) {   // chevalement : deux montants inclinés et une roue
            for (float z : new float[]{1.0f, 1.7f}) {
                cube(pose, buf, lt, beam, 0.9f, 2.6f, z, 0.12f, 1.1f, 0.12f);
            }
            cube(pose, buf, lt, beam, 0.88f, 3.65f, 1.0f, 0.16f, 0.12f, 0.82f);
            pose.pushPose();
            pose.translate(0.96f, 3.55f, 1.41f);
            pose.mulPose(Axis.XP.rotationDegrees(t * 3f));
            for (int i = 0; i < 4; i++) {
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(i * 45f));
                cube(pose, buf, lt, bs(Blocks.IRON_BLOCK), -0.03f, -0.35f, -0.03f, 0.06f, 0.7f, 0.06f);
                pose.popPose();
            }
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), -0.06f, -0.08f, -0.08f, 0.12f, 0.16f, 0.16f);
            pose.popPose();
            goldRim(pose, buf, lt, 0.4f, 2.4f, 0.45f, 1.2f, 0.2f);
            if ("smeltery".equals(v)) cube(pose, buf, GLOW, bs(Blocks.BLAST_FURNACE), 1.5f, 2.6f, 1.4f, 0.45f, 0.45f, 0.45f);
        }
        if ("vein".equals(v)) spun(pose, buf, GLOW, bs(Blocks.AMETHYST_BLOCK), 0.4f, 2.85f, 1.3f, 0.3f, t * 3f, 45f, 45f);
    }

    /** Entrepôt : niveau 1 grange ; 2 appentis, palan et caisse ; 3 lanterneau à girouette dorée, bannières. */
    private void warehouse(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0f, 1.0f, 0f, 2f, 1.8f, 2f);
        for (float[] c : new float[][]{{0f, 0f}, {1.85f, 0f}, {0f, 1.85f}, {1.85f, 1.85f}})
            cube(pose, buf, lt, bs(Blocks.DARK_OAK_LOG), c[0] - 0.02f, 1.0f, c[1] - 0.02f, 0.19f, 1.85f, 0.19f);
        cube(pose, buf, lt, "vault".equals(v) ? bs(Blocks.IRON_BLOCK) : bs(Blocks.DARK_OAK_PLANKS), 0.6f, 1.0f, -0.03f, 0.8f, 1.2f, 0.05f);
        stepRoof(pose, buf, lt, bs(Blocks.DARK_OAK_PLANKS), 1f, 2.8f, 1f, 2.3f, 0.55f, 0.25f, 4);
        cube(pose, buf, lt, bs(Blocks.BARREL), -0.45f, 1.0f, 0.2f, 0.4f, 0.5f, 0.4f);
        cube(pose, buf, lt, CRATE, -0.45f, 1.0f, 0.7f, 0.4f, 0.4f, 0.4f);
        for (int i = 0; i < Math.min(3, level); i++) cube(pose, buf, lt, bs(Blocks.CHEST), 2.05f, 1.0f + i * 0.45f, 0.6f, 0.4f, 0.4f, 0.4f);
        if (level >= 2) {
            cube(pose, buf, lt, bs(Blocks.DARK_OAK_LOG), 0.95f, 2.25f, -0.55f, 0.1f, 0.1f, 0.6f);   // potence du palan
            float sw = Mth.sin(t * 0.07f) * 6f;
            pose.pushPose();
            pose.translate(1.0f, 2.3f, -0.45f);
            pose.mulPose(Axis.XP.rotationDegrees(sw));
            cube(pose, buf, lt, bs(Blocks.CHAIN), -0.04f, -0.55f, -0.04f, 0.08f, 0.55f, 0.08f);
            cube(pose, buf, lt, CRATE, -0.17f, -0.85f, -0.17f, 0.34f, 0.3f, 0.34f);
            pose.popPose();
            cube(pose, buf, lt, bs(Blocks.SPRUCE_SLAB), -0.5f, 1.55f, 0.1f, 0.5f, 0.5f, 1.1f);   // appentis
        }
        if (level >= 3) {
            cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.75f, 3.8f, 0.75f, 0.5f, 0.35f, 0.5f);   // lanterneau
            cube(pose, buf, lt, bs(Blocks.DARK_OAK_PLANKS), 0.68f, 4.15f, 0.68f, 0.64f, 0.08f, 0.64f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.97f, 4.23f, 0.97f, 0.06f, 0.4f, 0.06f);
            spinBox(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 1f, 4.55f, 1f, 0.06f, 0.1f, 0.5f, Mth.sin(t * 0.02f) * 90f);   // girouette
            hang(pose, buf, lt, bs(Blocks.GREEN_WOOL), 0.15f, 2.7f, -0.05f, 0.35f, 0.9f, false);
            hang(pose, buf, lt, bs(Blocks.GREEN_WOOL), 1.5f, 2.7f, -0.05f, 0.35f, 0.9f, false);
            goldRim(pose, buf, lt, 0f, 2.75f, 0f, 2f, 2f);
        }
        if ("silo".equals(v)) {   // silo rond (côté nord-est)
            for (int i = 0; i < 2; i++) spinBox(pose, buf, lt, bs(Blocks.SMOOTH_STONE), 2.25f, 1.0f, 1.55f, 0.55f, 2.4f, 0.55f, 45f * i);
            cube(pose, buf, lt, bs(Blocks.DARK_OAK_PLANKS), 1.95f, 3.4f, 1.25f, 0.6f, 0.15f, 0.6f);
        }
        if ("logistics".equals(v)) {
            cube(pose, buf, lt, bs(Blocks.RAIL), 0.6f, 1.0f, -0.8f, 0.8f, 0.05f, 0.7f);
            cube(pose, buf, lt, bs(Blocks.IRON_BLOCK), 0.7f, 1.05f, -0.75f, 0.6f, 0.3f, 0.45f);
        }
    }

    /** Marché : vrai étal. Niveau 1 comptoir et auvent rayé ; 2 table d'appoint, tonneaux, bannière ; 3 auvent or et rouge, balance dorée, coffre d'émeraudes. */
    private void market(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v, Level lvl) {
        BlockState post = bs(Blocks.SPRUCE_LOG);
        cube(pose, buf, lt, bs(Blocks.OAK_PLANKS), 0.1f, 1.0f, 0.1f, 1.8f, 0.75f, 0.55f);   // comptoir (façade nord)
        cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 0.05f, 1.75f, 0.0f, 1.9f, 0.08f, 0.7f);
        if (level >= 3) goldRim(pose, buf, lt, 0.05f, 1.8f, 0.0f, 1.9f, 0.7f);
        for (float x : new float[]{0.05f, 1.83f}) {
            cube(pose, buf, lt, post, x, 1.0f, 0.02f, 0.12f, 1.45f, 0.12f);   // poteaux avant
            cube(pose, buf, lt, post, x, 1.0f, 1.8f, 0.12f, 1.95f, 0.12f);    // poteaux arrière (plus hauts)
        }
        // auvent incliné : 6 bandes, de l'avant (y 2,45) à l'arrière (y 2,95)
        pose.pushPose();
        pose.translate(0f, 2.45f, -0.25f);
        pose.mulPose(Axis.XP.rotationDegrees(-12.5f));
        Tex aw = level >= 3 ? AWNING_GOLD : AWNING;
        for (int i = 0; i < 2; i++) cube(pose, buf, lt, aw, i * 1.0f, 0f, 0f, 1.0f, 0.08f, 2.25f);
        for (int i = 0; i < 8; i++) cube(pose, buf, lt, aw, i * 0.25f + 0.02f, -0.16f, 0f, 0.21f, 0.16f, 0.04f);   // lambrequin
        pose.popPose();
        lantern(pose, buf, 0.85f, 2.15f, 0.35f, 0.3f);
        // marchandises
        cube(pose, buf, lt, bs(Blocks.MELON), 0.2f, 1.83f, 0.15f, 0.32f, 0.32f, 0.32f);
        cube(pose, buf, lt, bs(Blocks.PUMPKIN), 0.6f, 1.83f, 0.15f, 0.32f, 0.32f, 0.32f);
        cube(pose, buf, lt, bs(Blocks.HAY_BLOCK), 1.3f, 1.0f, 1.3f, 0.5f, 0.5f, 0.45f);
        cube(pose, buf, lt, CRATE, 0.3f, 1.0f, 1.3f, 0.45f, 0.45f, 0.45f);
        spun(pose, buf, GLOW, bs(Blocks.EMERALD_BLOCK), 1.5f, 2.0f + Mth.sin(t * 0.1f) * 0.05f, 0.35f, 0.22f, t * 3f, 45f, 45f);
        if (level >= 2) {
            cube(pose, buf, lt, bs(Blocks.SPRUCE_PLANKS), 2.05f, 1.0f, 0.3f, 0.5f, 0.6f, 1.2f);   // table d'appoint
            cube(pose, buf, lt, CRATE, 2.1f, 1.6f, 0.35f, 0.4f, 0.4f, 0.4f);
            cube(pose, buf, lt, bs(Blocks.COMPOSTER), 2.1f, 1.6f, 0.95f, 0.4f, 0.4f, 0.4f);
            hang(pose, buf, lt, bs(Blocks.GREEN_WOOL), 1.86f, 2.9f, 0.6f, 0.45f, 1.0f, true);
            item(pose, buf, lt, lvl, new ItemStack(Items.APPLE), 1.05f, 1.95f, 0.3f, 0.35f, t, 0f);
            item(pose, buf, lt, lvl, new ItemStack(Items.BREAD), 1.25f, 1.95f, 0.3f, 0.35f, -t, 0f);
        }
        if (level >= 3) {
            // balance dorée sur le comptoir
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 1.17f, 1.83f, 0.3f, 0.06f, 0.4f, 0.06f);
            float tilt = Mth.sin(t * 0.06f) * 0.04f;
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.95f, 2.21f, 0.31f, 0.5f, 0.03f, 0.04f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.92f, 2.02f + tilt, 0.24f, 0.16f, 0.03f, 0.18f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 1.32f, 2.02f - tilt, 0.24f, 0.16f, 0.03f, 0.18f);
            cube(pose, buf, lt, bs(Blocks.CHEST), 1.35f, 1.5f, 1.35f, 0.4f, 0.4f, 0.4f);
            item(pose, buf, GLOW, lvl, new ItemStack(Items.EMERALD), 1.55f, 2.05f, 1.55f, 0.4f, t * 2f, 0f);
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.95f, 3.05f, 0.95f, 0.1f, 0.1f, 0.1f);
        }
        if ("counter".equals(v)) item(pose, buf, lt, lvl, new ItemStack(Items.WRITABLE_BOOK), 0.4f, 1.86f, 0.4f, 0.4f, 0f, 0f);
        if ("caravan".equals(v)) {   // roue de charrette contre le flanc ouest
            spinBox(pose, buf, lt, bs(Blocks.SPRUCE_TRAPDOOR), -0.1f, 1.0f, 1.0f, 0.06f, 0.7f, 0.7f, 0f);
            cube(pose, buf, lt, bs(Blocks.IRON_BLOCK), -0.14f, 1.3f, 0.95f, 0.06f, 0.1f, 0.1f);
        }
        if ("broker".equals(v)) for (int i = 0; i < 3; i++) cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), 0.35f + i * 0.08f, 1.55f + i * 0.12f, 1.4f, 0.25f, 0.12f, 0.15f);
    }

    /** Phare de rappel : niveau 1 colonne et foyer ; 2 quatre bornes à lanterne ; 3 colonne plus haute, anneau de lumière qui tourne, or. */
    private void recallBeacon(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        float lift = level >= 3 ? 0.5f : 0f;
        cube(pose, buf, lt, bs(Blocks.PRISMARINE_BRICKS), 0.1f, 1.0f, 0.1f, 0.8f, 2.0f + lift, 0.8f);
        cube(pose, buf, lt, bs(Blocks.DARK_PRISMARINE), 0.0f, 3.0f + lift, 0.0f, 1.0f, 0.2f, 1.0f);
        float g = 0.45f + Mth.sin(t * 0.2f) * 0.05f;
        cube(pose, buf, GLOW, bs(Blocks.SEA_LANTERN), 0.5f - g / 2, 3.2f + lift, 0.5f - g / 2, g, g, g);
        spun(pose, buf, GLOW, "portal".equals(v) ? bs(Blocks.CRYING_OBSIDIAN) : bs(Blocks.LIGHT_BLUE_STAINED_GLASS), 0.5f, 3.9f + lift, 0.5f, 0.35f, t * 4f, 45f, 45f);
        if (level >= 2) {
            for (float[] c : new float[][]{{-0.45f, -0.45f}, {1.2f, -0.45f}, {-0.45f, 1.2f}, {1.2f, 1.2f}}) {
                cube(pose, buf, lt, bs(Blocks.PRISMARINE), c[0], 1.0f, c[1], 0.25f, 0.7f, 0.25f);
                cube(pose, buf, GLOW, bs(Blocks.SEA_LANTERN), c[0] + 0.05f, 1.7f, c[1] + 0.05f, 0.15f, 0.15f, 0.15f);
            }
        }
        if (level >= 3) {
            goldRim(pose, buf, lt, 0.0f, 3.17f + lift, 0.0f, 1.0f, 1.0f);
            goldRim(pose, buf, lt, 0.1f, 1.6f, 0.1f, 0.8f, 0.8f);
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(t * 2f + i * 45);
                cube(pose, buf, GLOW, bs(Blocks.END_ROD), 0.5f + (float) Math.cos(a) * 0.85f - 0.04f, 3.55f + lift, 0.5f + (float) Math.sin(a) * 0.85f - 0.04f, 0.08f, 0.35f, 0.08f);
            }
        }
    }

    /** Autel de bénédiction : niveau 1 autel et livre ; 2 tapis et bougies ; 3 arche dorée et halo qui tourne. */
    private void blessingAltar(PoseStack pose, MultiBufferSource buf, int lt, int level, float t, String v) {
        if (level >= 2) cube(pose, buf, lt, bs(Blocks.RED_CARPET), -0.35f, 1.0f, -0.35f, 1.7f, 0.06f, 1.7f);
        cube(pose, buf, lt, bs(Blocks.QUARTZ_PILLAR), 0.2f, 1.0f, 0.2f, 0.6f, 0.8f, 0.6f);
        cube(pose, buf, lt, bs(Blocks.CHISELED_QUARTZ_BLOCK), 0.05f, 1.8f, 0.05f, 0.9f, 0.15f, 0.9f);
        cube(pose, buf, lt, bs(Blocks.LECTERN), 0.25f, 1.95f, 0.25f, 0.5f, 0.25f, 0.5f);
        if (level >= 2) for (float[] c : new float[][]{{-0.3f, -0.3f}, {1.18f, -0.3f}, {-0.3f, 1.18f}, {1.18f, 1.18f}}) {   // bougies
            cube(pose, buf, lt, bs(Blocks.WHITE_WOOL), c[0], 1.06f, c[1], 0.12f, 0.35f, 0.12f);
            float f = 0.05f + Mth.sin(t * 0.4f + c[0] * 5 + c[1]) * 0.01f;
            cube(pose, buf, GLOW, bs(Blocks.SHROOMLIGHT), c[0] + 0.06f - f / 2, 1.42f, c[1] + 0.06f - f / 2, f, f * 1.6f, f);
        }
        int n = 2 + level + ("double_grace".equals(v) ? 2 : 0);
        BlockState shard = "fervor".equals(v) ? bs(Blocks.AMETHYST_BLOCK) : bs(Blocks.GOLD_BLOCK);
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians(t * 4f + i * (360.0 / n));
            spun(pose, buf, GLOW, shard, 0.5f + (float) Math.cos(a) * 0.6f, 2.3f, 0.5f + (float) Math.sin(a) * 0.6f, 0.1f, t * 6f, 45f, 45f);
        }
        if (level >= 3) {   // arche dorée et halo
            for (float x : new float[]{-0.35f, 1.15f}) {
                cube(pose, buf, lt, bs(Blocks.QUARTZ_PILLAR), x, 1.0f, 0.4f, 0.2f, 2.0f, 0.2f);
                cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), x - 0.02f, 2.95f, 0.38f, 0.24f, 0.08f, 0.24f);
            }
            cube(pose, buf, lt, bs(Blocks.GOLD_BLOCK), -0.35f, 3.0f, 0.42f, 1.7f, 0.12f, 0.16f);
            for (int i = 0; i < 10; i++) {
                double a = Math.toRadians(-t * 2f + i * 36);
                spun(pose, buf, GLOW, bs(Blocks.GLOWSTONE), 0.5f + (float) Math.cos(a) * 0.32f, 2.72f, 0.5f + (float) Math.sin(a) * 0.32f, 0.07f, 0f, 0f, 0f);
            }
        }
        if ("persistence".equals(v)) cube(pose, buf, GLOW, bs(Blocks.SOUL_LANTERN), 0.38f, 2.2f, 0.38f, 0.24f, 0.24f, 0.24f);
    }

    private void workshop(PoseStack pose, MultiBufferSource buf, int lt, int level, float t) {
        // 2e bloc (vers l'est) : socle de pierre, enclume, petite meule
        cube(pose, buf, lt, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 1.0f, 0.0f, 0.0f, 1.0f, 0.12f, 1.0f);
        cube(pose, buf, lt, Blocks.ANVIL.defaultBlockState(), 1.08f, 0.12f, 0.12f, 0.84f, 0.62f, 0.76f);
        cube(pose, buf, lt, Blocks.GRINDSTONE.defaultBlockState(), 1.62f, 0.12f, 0.62f, 0.34f, 0.34f, 0.34f);
        // Brasero sur la table : rougeoie et palpite
        float glow = 0.22f + Mth.sin(t * 0.25f) * 0.03f;
        cube(pose, buf, lt, Blocks.BLACKSTONE.defaultBlockState(), 0.32f, 1.0f, 0.32f, 0.36f, 0.08f, 0.36f);
        cube(pose, buf, 0xF000F0, Blocks.MAGMA_BLOCK.defaultBlockState(), 0.5f - glow / 2, 1.08f, 0.5f - glow / 2, glow, 0.1f, glow);
        // Niveau : rivets dorés sur l'enclume (1 par niveau)
        for (int i = 0; i < Math.min(3, level); i++) {
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), 1.2f + i * 0.22f, 0.75f, 0.45f, 0.1f, 0.06f, 0.1f);
        }
    }

    private void collector(PoseStack pose, MultiBufferSource buf, int lt, int level, float t) {
        cube(pose, buf, lt, Blocks.STONE_BRICKS.defaultBlockState(), 0.0f, 1.0f, 0.0f, 1.0f, 0.15f, 1.0f);
        cube(pose, buf, lt, Blocks.BARREL.defaultBlockState(), 0.12f, 1.15f, 0.12f, 0.76f, 0.75f, 0.76f);
        for (float[] c : new float[][]{{0.0f, 0.0f}, {0.88f, 0.0f}, {0.0f, 0.88f}, {0.88f, 0.88f}}) {
            cube(pose, buf, lt, Blocks.DARK_OAK_LOG.defaultBlockState(), c[0], 1.15f, c[1], 0.12f, 1.55f, 0.12f);
        }
        cube(pose, buf, lt, Blocks.HOPPER.defaultBlockState(), 0.1f, 1.9f, 0.1f, 0.8f, 0.8f, 0.8f);
        cube(pose, buf, lt, Blocks.CUT_COPPER.defaultBlockState(), -0.05f, 2.7f, -0.05f, 1.1f, 0.1f, 1.1f);
        // Anneaux magnétiques en cuivre (1 par niveau), sens alternés
        for (int r = 0; r < level; r++) {
            float ry = 2.05f + r * 0.32f;
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians((r % 2 == 0 ? 1 : -1) * t * (3f + r) + i * 45f);
                spun(pose, buf, lt, Blocks.WAXED_COPPER_BLOCK.defaultBlockState(), 0.5f + (float) Math.cos(a) * 0.85f, ry,
                        0.5f + (float) Math.sin(a) * 0.85f, 0.15f, t * 4f, 45f, 45f);
            }
        }
        // Magnétite flottante au sommet
        float bob = Mth.sin(t * 0.08f) * 0.08f;
        spun(pose, buf, lt, Blocks.LODESTONE.defaultBlockState(), 0.5f, 3.2f + bob, 0.5f, 0.42f, t * 2f, 0f, 0f);
    }

    // ─── Baraquement : garnison 3×3×3 (de -1 à +2 autour du socle) ───

    // ─── Baraquement 6×4, 5 blocs de haut (empreinte x de -1 à 5, z de -1 à 3) ───

    private void barracks(PoseStack pose, MultiBufferSource buf, int lt, int level, Level lvl) {
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState stone = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState wall = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState roof = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState glowWin = Blocks.SHROOMLIGHT.defaultBlockState();
        float x0 = -1f, z0 = -1f, lx = 6f, lz = 4f, cx = 2f, cz = 1f, wallTop = 3.3f;

        // Fondation, soubassement, murs sur 2 étages (plancher à mi-hauteur)
        cube(pose, buf, lt, cobble, x0 - 0.05f, 0.0f, z0 - 0.05f, lx + 0.1f, 0.2f, lz + 0.1f);
        cube(pose, buf, lt, stone, x0 + 0.05f, 0.2f, z0 + 0.05f, lx - 0.1f, 0.6f, lz - 0.1f);
        cube(pose, buf, lt, wall, x0 + 0.1f, 0.8f, z0 + 0.1f, lx - 0.2f, wallTop - 0.8f, lz - 0.2f);
        cube(pose, buf, lt, log, x0, 2.0f, z0, lx, 0.12f, lz);
        // Poteaux d'angle et colombages
        for (float[] p : new float[][]{{x0, z0}, {x0 + lx - 0.22f, z0}, {x0, z0 + lz - 0.22f}, {x0 + lx - 0.22f, z0 + lz - 0.22f}}) {
            cube(pose, buf, lt, log, p[0], 0.2f, p[1], 0.22f, wallTop - 0.2f, 0.22f);
        }
        for (int i = 1; i < 6; i++) {
            float f = x0 + i;
            cube(pose, buf, lt, log, f - 0.07f, 0.8f, z0 + 0.05f, 0.14f, wallTop - 0.8f, 0.06f);
            cube(pose, buf, lt, log, f - 0.07f, 0.8f, z0 + lz - 0.11f, 0.14f, wallTop - 0.8f, 0.06f);
        }
        for (int i = 1; i < 4; i++) {
            float f = z0 + i;
            cube(pose, buf, lt, log, x0 + 0.05f, 0.8f, f - 0.07f, 0.06f, wallTop - 0.8f, 0.14f);
            cube(pose, buf, lt, log, x0 + lx - 0.11f, 0.8f, f - 0.07f, 0.06f, wallTop - 0.8f, 0.14f);
        }
        cube(pose, buf, lt, log, x0, wallTop, z0, lx, 0.15f, lz);
        // Grande double porte au centre de la façade
        cube(pose, buf, lt, log, cx - 0.65f, 0.2f, z0 + 0.02f, 1.3f, 1.7f, 0.06f);
        cube(pose, buf, lt, roof, cx - 0.57f, 0.2f, z0 - 0.01f, 0.55f, 1.6f, 0.05f);
        cube(pose, buf, lt, roof, cx + 0.02f, 0.2f, z0 - 0.01f, 0.55f, 1.6f, 0.05f);
        // Fenêtres éclairées sur 2 étages (façade, arrière, côtés)
        for (float wy : new float[]{1.1f, 2.4f}) {
            for (float wx : new float[]{x0 + 0.5f, x0 + lx - 0.95f}) {
                cube(pose, buf, GLOW, glowWin, wx, wy, z0 + 0.06f, 0.45f, 0.5f, 0.03f);
                cube(pose, buf, GLOW, glowWin, wx, wy, z0 + lz - 0.09f, 0.45f, 0.5f, 0.03f);
            }
            if (wy > 2f) cube(pose, buf, GLOW, glowWin, cx - 0.22f, wy, z0 + 0.06f, 0.45f, 0.5f, 0.03f);
            cube(pose, buf, GLOW, glowWin, x0 + 0.06f, wy, cz - 0.22f, 0.03f, 0.5f, 0.45f);
            cube(pose, buf, GLOW, glowWin, x0 + lx - 0.09f, wy, cz - 0.22f, 0.03f, 0.5f, 0.45f);
        }
        // Toit à deux pans (faîtage selon la longueur), pignons
        for (int i = 0; i < 8; i++) {
            float d = 2.15f - i * 0.3f;
            if (d <= 0.05f) break;
            cube(pose, buf, lt, roof, x0 - 0.15f, wallTop + 0.15f + i * 0.2f, cz - d, lx + 0.3f, 0.2f, d * 2);
            float g = d - 0.2f;
            if (g > 0.05f) {
                cube(pose, buf, lt, wall, x0 + 0.1f, wallTop + 0.15f + i * 0.2f, cz - g, 0.06f, 0.2f, g * 2);
                cube(pose, buf, lt, wall, x0 + lx - 0.16f, wallTop + 0.15f + i * 0.2f, cz - g, 0.06f, 0.2f, g * 2);
            }
        }
        // Cheminée haute, lanternes, bouclier et épées croisées au-dessus de la porte
        cube(pose, buf, lt, cobble, x0 + lx - 0.9f, 2.6f, z0 + lz - 0.8f, 0.45f, 3.2f, 0.45f);
        BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        cube(pose, buf, GLOW, lantern, cx - 1.0f, 1.6f, z0 - 0.25f, 0.3f, 0.3f, 0.3f);
        cube(pose, buf, GLOW, lantern, cx + 0.7f, 1.6f, z0 - 0.25f, 0.3f, 0.3f, 0.3f);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        item(pose, buf, lt, lvl, sword, cx, 2.25f, z0 - 0.06f, 0.85f, 0f, 45f);
        item(pose, buf, lt, lvl, sword, cx, 2.25f, z0 - 0.06f, 0.85f, 0f, -45f);
        item(pose, buf, lt, lvl, new ItemStack(Items.SHIELD), cx, 2.25f, z0 - 0.1f, 0.65f, 180f, 0f);
        if (level >= 2) {
            BlockState redW = Blocks.RED_WOOL.defaultBlockState();
            cube(pose, buf, lt, redW, x0 + 0.3f, 0.4f, z0 - 0.02f, 0.45f, 2.6f, 0.03f);
            cube(pose, buf, lt, redW, x0 + lx - 0.75f, 0.4f, z0 - 0.02f, 0.45f, 2.6f, 0.03f);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 + 0.46f, 1.3f, z0 - 0.04f, 0.13f, 0.13f, 0.02f);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 + lx - 0.59f, 1.3f, z0 - 0.04f, 0.13f, 0.13f, 0.02f);
        }
        if (level >= 3) {
            float ridge = wallTop + 0.15f + 7 * 0.2f + 0.2f;
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 - 0.15f, ridge, cz - 0.08f, lx + 0.3f, 0.08f, 0.16f);
            cube(pose, buf, lt, log, x0 + 0.2f, ridge + 0.05f, cz - 0.04f, 0.08f, 1.1f, 0.08f);
            cube(pose, buf, lt, Blocks.RED_WOOL.defaultBlockState(), x0 + 0.28f, ridge + 0.75f, cz - 0.03f, 0.6f, 0.35f, 0.03f);
        }
    }

    /** Baraquement 4×4 (version précédente, conservée pour référence). */
    private void barracksV2(PoseStack pose, MultiBufferSource buf, int lt, int level, Level lvl) {
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState stone = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState wall = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState roof = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState glowWin = Blocks.SHROOMLIGHT.defaultBlockState();
        float x0 = -1f, z0 = -1f, w = 4f, c = 1f;

        // Fondation, soubassement de pierre, murs de sapin (plus hauts)
        cube(pose, buf, lt, cobble, x0 - 0.05f, 0.0f, z0 - 0.05f, w + 0.1f, 0.2f, w + 0.1f);
        cube(pose, buf, lt, stone, x0 + 0.05f, 0.2f, z0 + 0.05f, w - 0.1f, 0.6f, w - 0.1f);
        cube(pose, buf, lt, wall, x0 + 0.1f, 0.8f, z0 + 0.1f, w - 0.2f, 1.3f, w - 0.2f);
        // Poteaux d'angle et colombages (3 par face)
        for (float[] p : new float[][]{{x0, z0}, {x0 + w - 0.22f, z0}, {x0, z0 + w - 0.22f}, {x0 + w - 0.22f, z0 + w - 0.22f}}) {
            cube(pose, buf, lt, log, p[0], 0.2f, p[1], 0.22f, 2.0f, 0.22f);
        }
        for (float f : new float[]{1.0f, 2.0f, 3.0f}) {
            cube(pose, buf, lt, log, x0 + f - 0.07f, 0.8f, z0 + 0.05f, 0.14f, 1.3f, 0.06f);
            cube(pose, buf, lt, log, x0 + f - 0.07f, 0.8f, z0 + w - 0.11f, 0.14f, 1.3f, 0.06f);
            cube(pose, buf, lt, log, x0 + 0.05f, 0.8f, z0 + f - 0.07f, 0.06f, 1.3f, 0.14f);
            cube(pose, buf, lt, log, x0 + w - 0.11f, 0.8f, z0 + f - 0.07f, 0.06f, 1.3f, 0.14f);
        }
        cube(pose, buf, lt, log, x0, 2.1f, z0, w, 0.15f, w);
        // Grande double porte (au centre de la façade)
        cube(pose, buf, lt, log, c - 0.6f, 0.2f, z0 + 0.02f, 1.2f, 1.6f, 0.06f);
        cube(pose, buf, lt, roof, c - 0.52f, 0.2f, z0 - 0.01f, 0.5f, 1.5f, 0.05f);
        cube(pose, buf, lt, roof, c + 0.02f, 0.2f, z0 - 0.01f, 0.5f, 1.5f, 0.05f);
        // 6 fenêtres éclairées
        cube(pose, buf, GLOW, glowWin, x0 + 0.35f, 1.2f, z0 + 0.06f, 0.45f, 0.5f, 0.03f);
        cube(pose, buf, GLOW, glowWin, x0 + w - 0.8f, 1.2f, z0 + 0.06f, 0.45f, 0.5f, 0.03f);
        cube(pose, buf, GLOW, glowWin, x0 + 0.06f, 1.2f, c - 0.22f, 0.03f, 0.5f, 0.45f);
        cube(pose, buf, GLOW, glowWin, x0 + w - 0.09f, 1.2f, c - 0.22f, 0.03f, 0.5f, 0.45f);
        cube(pose, buf, GLOW, glowWin, x0 + 0.6f, 1.2f, z0 + w - 0.09f, 0.45f, 0.5f, 0.03f);
        cube(pose, buf, GLOW, glowWin, x0 + w - 1.05f, 1.2f, z0 + w - 0.09f, 0.45f, 0.5f, 0.03f);
        // Toit à deux pans profond (faîtage selon X, centré en Z) et pignons
        for (int i = 0; i < 8; i++) {
            float d = 2.15f - i * 0.3f;
            if (d <= 0.05f) break;
            cube(pose, buf, lt, roof, x0 - 0.15f, 2.25f + i * 0.2f, c - d, w + 0.3f, 0.2f, d * 2);
            float g = d - 0.2f;
            if (g > 0.05f) {
                cube(pose, buf, lt, wall, x0 + 0.1f, 2.25f + i * 0.2f, c - g, 0.06f, 0.2f, g * 2);
                cube(pose, buf, lt, wall, x0 + w - 0.16f, 2.25f + i * 0.2f, c - g, 0.06f, 0.2f, g * 2);
            }
        }
        // Cheminée haute, lanternes, bouclier et épées croisées au-dessus de la porte
        cube(pose, buf, lt, cobble, x0 + w - 0.8f, 1.6f, z0 + w - 0.8f, 0.4f, 2.6f, 0.4f);
        BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        cube(pose, buf, GLOW, lantern, c - 0.95f, 1.5f, z0 - 0.25f, 0.3f, 0.3f, 0.3f);
        cube(pose, buf, GLOW, lantern, c + 0.65f, 1.5f, z0 - 0.25f, 0.3f, 0.3f, 0.3f);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        item(pose, buf, lt, lvl, sword, c, 2.15f, z0 - 0.06f, 0.8f, 0f, 45f);
        item(pose, buf, lt, lvl, sword, c, 2.15f, z0 - 0.06f, 0.8f, 0f, -45f);
        item(pose, buf, lt, lvl, new ItemStack(Items.SHIELD), c, 2.15f, z0 - 0.1f, 0.6f, 180f, 0f);
        if (level >= 2) {
            BlockState red = Blocks.RED_WOOL.defaultBlockState();
            cube(pose, buf, lt, red, x0 + 0.3f, 0.35f, z0 - 0.02f, 0.4f, 1.3f, 0.03f);
            cube(pose, buf, lt, red, x0 + w - 0.7f, 0.35f, z0 - 0.02f, 0.4f, 1.3f, 0.03f);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 + 0.44f, 0.85f, z0 - 0.04f, 0.12f, 0.12f, 0.02f);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 + w - 0.56f, 0.85f, z0 - 0.04f, 0.12f, 0.12f, 0.02f);
        }
        if (level >= 3) {
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 - 0.15f, 3.75f, c - 0.08f, w + 0.3f, 0.08f, 0.16f);
            cube(pose, buf, lt, log, x0 + 0.2f, 3.8f, c - 0.04f, 0.08f, 1.1f, 0.08f);
            cube(pose, buf, lt, Blocks.RED_WOOL.defaultBlockState(), x0 + 0.28f, 4.5f, c - 0.03f, 0.6f, 0.35f, 0.03f);
        }
    }

    /** Ancien baraquement 3×3 (conservé pour référence). */
    private void barracksV1(PoseStack pose, MultiBufferSource buf, int lt, int level, Level lvl) {
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState stone = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState wall = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState roof = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState glowWin = Blocks.SHROOMLIGHT.defaultBlockState();
        float x0 = -1f, z0 = -1f, w = 3f;

        cube(pose, buf, lt, cobble, x0 - 0.05f, 0.0f, z0 - 0.05f, w + 0.1f, 0.2f, w + 0.1f);
        cube(pose, buf, lt, stone, x0 + 0.05f, 0.2f, z0 + 0.05f, w - 0.1f, 0.6f, w - 0.1f);
        cube(pose, buf, lt, wall, x0 + 0.1f, 0.8f, z0 + 0.1f, w - 0.2f, 1.1f, w - 0.2f);
        for (float[] c : new float[][]{{x0, z0}, {x0 + w - 0.22f, z0}, {x0, z0 + w - 0.22f}, {x0 + w - 0.22f, z0 + w - 0.22f}}) {
            cube(pose, buf, lt, log, c[0], 0.2f, c[1], 0.22f, 1.75f, 0.22f);
        }
        for (float f : new float[]{0.95f, 2.05f}) {
            cube(pose, buf, lt, log, x0 + f - 0.07f, 0.8f, z0 + 0.05f, 0.14f, 1.1f, 0.06f);
            cube(pose, buf, lt, log, x0 + f - 0.07f, 0.8f, z0 + w - 0.11f, 0.14f, 1.1f, 0.06f);
            cube(pose, buf, lt, log, x0 + 0.05f, 0.8f, z0 + f - 0.07f, 0.06f, 1.1f, 0.14f);
            cube(pose, buf, lt, log, x0 + w - 0.11f, 0.8f, z0 + f - 0.07f, 0.06f, 1.1f, 0.14f);
        }
        cube(pose, buf, lt, log, x0, 1.85f, z0, w, 0.15f, w);
        cube(pose, buf, lt, log, 0.05f, 0.2f, z0 + 0.02f, 0.9f, 1.4f, 0.06f);
        cube(pose, buf, lt, roof, 0.12f, 0.2f, z0 - 0.01f, 0.36f, 1.28f, 0.05f);
        cube(pose, buf, lt, roof, 0.52f, 0.2f, z0 - 0.01f, 0.36f, 1.28f, 0.05f);
        cube(pose, buf, GLOW, glowWin, x0 + 0.35f, 1.05f, z0 + 0.06f, 0.4f, 0.45f, 0.03f);
        cube(pose, buf, GLOW, glowWin, x0 + 2.25f, 1.05f, z0 + 0.06f, 0.4f, 0.45f, 0.03f);
        cube(pose, buf, GLOW, glowWin, x0 + 0.06f, 1.05f, 0.3f, 0.03f, 0.45f, 0.4f);
        cube(pose, buf, GLOW, glowWin, x0 + w - 0.09f, 1.05f, 0.3f, 0.03f, 0.45f, 0.4f);
        cube(pose, buf, GLOW, glowWin, 0.3f, 1.05f, z0 + w - 0.09f, 0.4f, 0.45f, 0.03f);
        for (int i = 0; i < 6; i++) {
            float d = 1.65f - i * 0.27f;
            if (d <= 0.05f) break;
            cube(pose, buf, lt, roof, x0 - 0.15f, 2.0f + i * 0.2f, 0.5f - d, w + 0.3f, 0.2f, d * 2);
            float g = d - 0.2f;
            if (g > 0.05f) {
                cube(pose, buf, lt, wall, x0 + 0.1f, 2.0f + i * 0.2f, 0.5f - g, 0.06f, 0.2f, g * 2);
                cube(pose, buf, lt, wall, x0 + w - 0.16f, 2.0f + i * 0.2f, 0.5f - g, 0.06f, 0.2f, g * 2);
            }
        }
        cube(pose, buf, lt, cobble, x0 + 2.3f, 1.4f, z0 + 2.2f, 0.35f, 2.1f, 0.35f);
        BlockState lantern = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        cube(pose, buf, GLOW, lantern, -0.32f, 1.25f, z0 - 0.25f, 0.3f, 0.3f, 0.3f);
        cube(pose, buf, GLOW, lantern, 1.02f, 1.25f, z0 - 0.25f, 0.3f, 0.3f, 0.3f);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        item(pose, buf, lt, lvl, sword, 0.5f, 1.85f, z0 - 0.06f, 0.7f, 0f, 45f);
        item(pose, buf, lt, lvl, sword, 0.5f, 1.85f, z0 - 0.06f, 0.7f, 0f, -45f);
        item(pose, buf, lt, lvl, new ItemStack(Items.SHIELD), 0.5f, 1.85f, z0 - 0.1f, 0.55f, 180f, 0f);
        if (level >= 2) {
            BlockState red = Blocks.RED_WOOL.defaultBlockState();
            cube(pose, buf, lt, red, x0 + 0.3f, 0.35f, z0 - 0.02f, 0.35f, 1.1f, 0.03f);
            cube(pose, buf, lt, red, x0 + 2.35f, 0.35f, z0 - 0.02f, 0.35f, 1.1f, 0.03f);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 + 0.42f, 0.75f, z0 - 0.04f, 0.11f, 0.11f, 0.02f);
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 + 2.47f, 0.75f, z0 - 0.04f, 0.11f, 0.11f, 0.02f);
        }
        if (level >= 3) {
            cube(pose, buf, lt, Blocks.GOLD_BLOCK.defaultBlockState(), x0 - 0.15f, 3.2f, 0.42f, w + 0.3f, 0.08f, 0.16f);
            cube(pose, buf, lt, log, x0 + 0.2f, 3.25f, 0.46f, 0.08f, 1.0f, 0.08f);
            cube(pose, buf, lt, Blocks.RED_WOOL.defaultBlockState(), x0 + 0.28f, 3.9f, 0.47f, 0.5f, 0.3f, 0.03f);
        }
    }
}
