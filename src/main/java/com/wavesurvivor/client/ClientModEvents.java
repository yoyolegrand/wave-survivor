package com.wavesurvivor.client;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.altar.AltarBlock;
import com.wavesurvivor.altar.AltarColors;
import com.wavesurvivor.registry.ModBlockEntities;
import com.wavesurvivor.registry.ModBlocks;
import com.wavesurvivor.registry.ModItems;
import net.minecraft.world.item.DyeColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Enregistrements CLIENT sur le mod event bus (renderers de BlockEntity, teintes de blocs/items...).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientModEvents {

    /** Écrans des menus personnalisés (Atelier de Réparation). */
    @SubscribeEvent
    public static void onClientSetupMenus(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.WORKSHOP.get(), WorkshopScreen::new);
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.SERAPH_SHRINE.get(), SeraphShrineScreen::new);
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.WAR_FORGE.get(), WarForgeScreen::new);   // 2.2
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.FUSION_ASTROLABE.get(), FusionAstrolabeScreen::new);   // 2.2
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.CONQUEST_NOOK.get(), ConquestNookScreen::new);   // 2.2 : Colporteur des ombres
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.OFFERING_BRAZIER.get(), OfferingBrazierScreen::new);
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.RAMPART.get(), RampartScreen::new);
            net.minecraft.client.gui.screens.MenuScreens.register(com.wavesurvivor.registry.ModMenus.GLEANER.get(), GleanerScreen::new);
            // Clé de roulette : forme (tête × panneton) choisie par propriété d'objet → 32 modèles
            net.minecraft.client.renderer.item.ItemProperties.register(com.wavesurvivor.registry.ModItems.ROULETTE_KEY.get(),
                    new net.minecraft.resources.ResourceLocation("wavesurvivor", "key_shape"),
                    (stack, level, entity, seed) -> com.wavesurvivor.horde.roulette.RouletteKeyItem.shapeIndex(stack));
            // 2.1 — Armure de la Faille : icône selon le palier / la branche (0 / 0,25 / 0,5 / 0,75 bénie / 1 corrompue)
            for (var ro : java.util.List.of(com.wavesurvivor.registry.ModItems.RIFT_HELMET, com.wavesurvivor.registry.ModItems.RIFT_CHESTPLATE,
                    com.wavesurvivor.registry.ModItems.RIFT_LEGGINGS, com.wavesurvivor.registry.ModItems.RIFT_BOOTS))
                net.minecraft.client.renderer.item.ItemProperties.register(ro.get(), new net.minecraft.resources.ResourceLocation("wavesurvivor", "rift_look"),
                        (stack, level, entity, seed) -> com.wavesurvivor.item.RiftArmor.look(stack));
            // Boussole des Vestiges : même aiguille que la boussole vanilla (image 00 = cible droit devant), cible reçue du serveur
            // 2.2 — Boussole de butin : l'aiguille pointe le coffre visé (gardé dans l'objet activé), sinon elle tourne
            net.minecraft.client.renderer.item.ItemProperties.register(com.wavesurvivor.registry.ModItems.LOOT_COMPASS.get(),
                    new net.minecraft.resources.ResourceLocation("angle"),
                    new net.minecraft.client.renderer.item.CompassItemPropertyFunction((level, stack, entity) ->
                            com.wavesurvivor.horde.conquest.ConquestConsumableItem.lootTarget(stack)));
            // 2.4 — Boussole des profondeurs : Repaire et grotte secrète
            net.minecraft.client.renderer.item.ItemProperties.register(com.wavesurvivor.registry.ModItems.DEPTHS_COMPASS.get(),
                    new net.minecraft.resources.ResourceLocation("angle"),
                    new net.minecraft.client.renderer.item.CompassItemPropertyFunction((level, stack, entity) ->
                            com.wavesurvivor.horde.conquest.DepthsCompassItem.needle(stack)));
            net.minecraft.client.renderer.item.ItemProperties.register(com.wavesurvivor.registry.ModItems.VESTIGE_COMPASS.get(),
                    new net.minecraft.resources.ResourceLocation("angle"),
                    new net.minecraft.client.renderer.item.CompassItemPropertyFunction((level, stack, entity) -> VestigeClient.target));
            // Boussole du Royaume : aiguille native des boussoles liées, vers la cible choisie sur la carte (sinon elle tourne)
            net.minecraft.client.renderer.item.ItemProperties.register(com.wavesurvivor.registry.ModItems.KINGDOM_COMPASS.get(),
                    new net.minecraft.resources.ResourceLocation("angle"),
                    new net.minecraft.client.renderer.item.CompassItemPropertyFunction(
                            (level, stack, entity) -> com.wavesurvivor.horde.kingdom.KingdomCompassItem.target(stack)));
        });
    }

    /** Flamme dorée : même rendu que la petite flamme vanilla, avec notre texture. */
    @SubscribeEvent
    public static void onParticleProviders(net.minecraftforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(com.wavesurvivor.registry.ModParticles.GOLD_FLAME.get(), net.minecraft.client.particle.FlameParticle.SmallFlameProvider::new);
        event.registerSpriteSet(com.wavesurvivor.registry.ModParticles.MONOLITH_MOTE.get(), MonolithMoteParticle.Provider::new); // 2.2 : Monolithe runique
    }

    /** Coffre roulette : le modèle et les médaillons composés sont reconstruits après un rechargement des ressources (F3 + T, pack de textures). */
    @SubscribeEvent
    public static void onReloadListeners(net.minecraftforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm -> {
            com.wavesurvivor.client.roulette.RouletteChestModel.reset();
            com.wavesurvivor.client.roulette.MedallionTextures.clear();
        });
    }

    /** Fil d'événements (notifications à gauche de l'écran). */
    @SubscribeEvent
    public static void onFeedOverlay(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("ws_conquest_hud", ConquestHud.INSTANCE);   // 2.2 : encart de la Conquête (au-dessus du fil)
        event.registerAboveAll("ws_event_feed", EventFeedOverlay.INSTANCE);
        event.registerAboveAll("ws_threat_bar", ThreatBarOverlay.INSTANCE);   // 2.3 : menace des villages
        event.registerAboveAll("ws_recall_stone", RecallStoneOverlay.INSTANCE);   // 2.3 : Pierre de rappel (barre de progression)
        event.registerAboveAll("ws_quest_banner", QuestBannerOverlay.INSTANCE);   // 2.4 : annonce des quêtes de l'ermite
        event.registerAboveAll("ws_conquest_minimap", ConquestMinimap.INSTANCE);   // 2.2 : carte de l'étage (sous le fil)
    }

    // Boussole du Royaume : texture PixelLab fixe (2.3), plus de cadran vanilla teinté.

    /** 2.2 — Anneaux et cœur de l'Astrolabe de fusion (rendus par son BER). */
    @SubscribeEvent
    public static void onRegisterModels(net.minecraftforge.client.event.ModelEvent.RegisterAdditional event) {
        for (DefenseRenderer.Tex t : DefenseRenderer.ALL_TEX) event.register(t.model());   // 2.3 : textures PixelLab des bâtiments
        event.register(FusionAstrolabeRenderer.RING_OUTER);
        event.register(FusionAstrolabeRenderer.RING_INNER);
        event.register(FusionAstrolabeRenderer.CORE);
        event.register(ConquestLauncherRenderer.ISLAND);        // 2.2 : Îlot enchaîné
        event.register(ConquestLauncherRenderer.RING_TEAL);
        event.register(ConquestLauncherRenderer.RING_VIOLET);
        event.register(ConquestLauncherRenderer.ISLAND_GLOW);    // 2.2 : Îlot enchaîné HD
        event.register(ConquestLauncherRenderer.DAIS_GLOW);
        event.register(ConquestLauncherRenderer.CHAIN_LINK);
        event.register(MonolithRenderer.CRYSTALS);              // 2.2 : Monolithe runique (cristaux, fissures, rune)
        event.register(MonolithRenderer.GLOW);
        event.register(MonolithRenderer.RUNE);
    }

    @SubscribeEvent
    public static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(com.wavesurvivor.client.armor.SeraphArmorModel.LAYER, com.wavesurvivor.client.armor.SeraphArmorModel::createBodyLayer); // Armure du Séraphin
        event.registerLayerDefinition(com.wavesurvivor.client.armor.RiftArmorModel.LAYER, com.wavesurvivor.client.armor.RiftArmorModel::createBodyLayer); // 2.1 : Armure de la Faille
        event.registerLayerDefinition(DjinnModel.LAYER, DjinnModel::createBodyLayer); // Djinn : turban et queue de fumée
        event.registerLayerDefinition(ScarabModel.LAYER, ScarabModel::createBodyLayer); // Scarabée (modèle sur mesure)
        event.registerLayerDefinition(ScorpionModel.LAYER, ScorpionModel::createBodyLayer); // Scorpion (modèle sur mesure)
        event.registerLayerDefinition(JackalModel.LAYER, JackalModel::createBodyLayer); // Chacal maudit (modèle sur mesure)
        event.registerLayerDefinition(SandstoneGolemModel.LAYER, SandstoneGolemModel::createBodyLayer); // Colosse de grès (modèle sur mesure)
        event.registerLayerDefinition(RoyalGuardModel.LAYER, RoyalGuardModel::createBodyLayer); // Garde royal momifié (modèle sur mesure)
        event.registerLayerDefinition(RootlingModel.LAYER, RootlingModel::createBodyLayer); // Rootling (Corrompus, modèle sur mesure)
        event.registerLayerDefinition(StoneBruteModel.MODEL_LAYER, StoneBruteModel::createBodyLayer); // Stone Brute (Corrompus, haute résolution)
        event.registerLayerDefinition(NeantideModel.MODEL_LAYER, NeantideModel::createBodyLayer); // Néantide (haute résolution)
        event.registerLayerDefinition(BrisePontModel.MODEL_LAYER, BrisePontModel::createBodyLayer);   // 2.1 : Brise-pont
        event.registerLayerDefinition(GeodonModel.MODEL_LAYER, GeodonModel::createBodyLayer);   // 2.0 : monstres de la Faille (Claude chat)
        event.registerLayerDefinition(AncreurModel.MODEL_LAYER, AncreurModel::createBodyLayer);
        event.registerLayerDefinition(BolideModel.MODEL_LAYER, BolideModel::createBodyLayer);
        event.registerLayerDefinition(DevoreurModel.MODEL_LAYER, DevoreurModel::createBodyLayer); // 2.0 : le Dévoreur (Titan de la Faille)
        event.registerLayerDefinition(ColosseModel.MODEL_LAYER, ColosseModel::createBodyLayer);   // 2.0 : le Colosse de la Faille
        event.registerLayerDefinition(ArchonteModel.MODEL_LAYER, ArchonteModel::createBodyLayer); // 2.0 : l'Archonte du Néant
        event.registerLayerDefinition(SeraphShrineModel.MODEL_LAYER, SeraphShrineModel::createBodyLayer); // Sanctuaire du Séraphin (bloc, HD)
    }

    /** 2.0 : calque lumineux des armures du Séraphin (joueurs, supports d'armure). */
    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        com.wavesurvivor.client.armor.SeraphGlowLayer.addLayers(event);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.ALTAR_RUNIC.get(), MonolithRenderer::new); // 2.2 : Monolithe runique (le livre flottant est retiré)
        // Mode Kingdom : structures 3D des défenses (tours, sanctuaire, baraquement)
        event.registerBlockEntityRenderer(ModBlockEntities.DEFENSE.get(), DefenseRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SERAPH_SHRINE.get(), SeraphShrineRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MINI_SHRINE.get(), MiniShrineRenderer::new);   // 2.2 : statues miniatures
        event.registerBlockEntityRenderer(ModBlockEntities.WAR_FORGE.get(), WarForgeRenderer::new);   // 2.2 : forge de guerre (arme animée)
        event.registerBlockEntityRenderer(ModBlockEntities.FUSION_ASTROLABE.get(), FusionAstrolabeRenderer::new);   // 2.2 : astrolabe de fusion
        event.registerBlockEntityRenderer(ModBlockEntities.CONQUEST_LAUNCHER.get(), ConquestLauncherRenderer::new);   // 2.2 : Îlot enchaîné
        event.registerBlockEntityRenderer(ModBlockEntities.STANDARD_BANNER.get(), StandardBannerRenderer::new);     // 2.2 : étendard planté
        event.registerBlockEntityRenderer(ModBlockEntities.CRAFT_UTILITY.get(), ObeliskCrystalRenderer::new); // cristal tournant de l'Obélisque profane
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.DIABLOTIN.get(), DiablotinRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.SIEGE_ENGINE.get(), SiegeEngineRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.TITAN_HITBOX.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.BRECHE.get(), BrecheRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.ECLAT_NEANT.get(),
                ctx -> new DiablotinRenderer(ctx, 0.72f, 0.36f, 1.0f)); // violet du Néant
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.XALTOR.get(), XaltorRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.TOTEM.get(), TotemRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.GISEMENT.get(), GisementRenderer::new);
        // Soldat du royaume : humanoïde propre au mod (corps humain + armure + arme)
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.KINGDOM_SOLDIER.get(), KingdomSoldierRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.FROST_GOLEM.get(), FrostGolemRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.SNOW_SORCERER.get(), SnowSorcererRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.FROST_RAVAGER.get(), FrostRavagerRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.DJINN.get(), DjinnRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.DJINN_SPIRIT.get(), DjinnSpiritRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.DJINN_FANGS.get(), DjinnFangsRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.SCARAB.get(), ScarabRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.SCORPION.get(), ScorpionRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.JACKAL.get(), JackalRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.SANDSTONE_GOLEM.get(), SandstoneGolemRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.ROYAL_GUARD.get(), RoyalGuardRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.ROOTLING.get(), RootlingRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.STONE_BRUTE.get(), StoneBruteRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.NEANTIDE.get(), NeantideRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.GEODON.get(), FailleRenderers.Geodon::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.BRISE_PONT.get(), BrisePontRenderer::new);   // 2.1
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.ANCREUR.get(), FailleRenderers.Ancreur::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.BOLIDE.get(), FailleRenderers.Bolide::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.DEVOREUR.get(), DevoreurRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.COLOSSE.get(), ColosseRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.ARCHONTE.get(), ArchonteRenderer::new);
        event.registerBlockEntityRenderer(com.wavesurvivor.registry.ModBlockEntities.ROULETTE_CHEST.get(), com.wavesurvivor.client.roulette.RouletteChestRenderer::new);
        event.registerEntityRenderer(com.wavesurvivor.registry.ModEntities.XALTOR_CRYSTAL.get(),
                net.minecraft.client.renderer.entity.EndCrystalRenderer::new);
    }

    /** 2.2 : le Monolithe runique n'a plus de teinte de bloc (ses cristaux sont teintés par MonolithRenderer). */
    @SubscribeEvent
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        // Coffre Roulette : runes + gemme (tintindex 0) = couleur du type de coffre (nom synchronisé)
        event.register((state, level, pos, tintIndex) -> {
            if (tintIndex != 0) return -1;
            if (level != null && pos != null
                    && level.getBlockEntity(pos) instanceof com.wavesurvivor.horde.roulette.RouletteChestBlockEntity be) {
                if (be.getColor() >= 0) return be.getColor();
                if (be.getCustomName() != null)
                    return com.wavesurvivor.horde.roulette.RouletteKeyItem.colorForName(be.getCustomName().getString());
            }
            return com.wavesurvivor.horde.roulette.RouletteKeyItem.colorForName("");
        }, ModBlocks.ROULETTE_CHEST.get());
    }

    /** Item de l'autel : cristaux améthyste (couleur par défaut à la pose), éclaircis comme en jeu. */
    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> {
                    if (tintIndex != 0) return -1;
                    int c = AltarColors.rgb(DyeColor.PURPLE);
                    int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                    r += (255 - r) / 4; g += (255 - g) / 4; b += (255 - b) / 4;
                    return (r << 16) | (g << 8) | b;
                },
                ModItems.ALTAR_RUNIC_ITEM.get());
        // Clé de roulette : corps (calque 0) = matériau · gemme (calque 1) = couleur du type de clé
        // Calques : 0 contour (non teinté) · 1 tige, 2 panneton, 3 tête = matière · 4 gemme = couleur des gemmes du coffre
        event.register((stack, tintIndex) -> tintIndex >= 1 && tintIndex <= 3
                        ? com.wavesurvivor.horde.roulette.RouletteKeyItem.bodyColor(stack)
                        : tintIndex == 4 ? com.wavesurvivor.horde.roulette.RouletteKeyItem.gemColor(stack) : -1,
                ModItems.ROULETTE_KEY.get());
        // Coffre Roulette en item : couleur d'après son nom
        event.register((stack, tintIndex) -> {
                    if (tintIndex != 0) return -1;
                    var tag = stack.getTag();
                    if (tag != null && tag.contains("rouletteColor")) return tag.getInt("rouletteColor");
                    return com.wavesurvivor.horde.roulette.RouletteKeyItem.colorForName(
                            stack.hasCustomHoverName() ? stack.getHoverName().getString() : "");
                },
                ModItems.ROULETTE_CHEST_ITEM.get());
    }
}
