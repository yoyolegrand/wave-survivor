package com.wavesurvivor.registry;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.altar.AltarBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** DeferredRegister des BlockEntities du mod. */
public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, WaveSurvivorMod.MODID);

    /** Autel Runique (base du Monolithe runique) : parties, lien, préréglage de particules, rendu des cristaux. */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<AltarBlockEntity>> ALTAR_RUNIC =
            BLOCK_ENTITIES.register("altar_runic",
                    () -> BlockEntityType.Builder.of(AltarBlockEntity::new, ModBlocks.ALTAR_RUNIC.get()).build(null));

    /** Coffre Roulette : porte le nom (config) du coffre, synchronisé au client pour la teinte. */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.horde.roulette.RouletteChestBlockEntity>> ROULETTE_CHEST =
            BLOCK_ENTITIES.register("roulette_chest",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.horde.roulette.RouletteChestBlockEntity::new,
                            ModBlocks.ROULETTE_CHEST.get()).build(null));

    /** 2.2 — Astrolabe de fusion : objets posés et animation de fusion. */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.fusion.FusionAstrolabeBlockEntity>> FUSION_ASTROLABE =
            BLOCK_ENTITIES.register("fusion_astrolabe",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.fusion.FusionAstrolabeBlockEntity::new, ModBlocks.FUSION_ASTROLABE.get()).build(null));
    /** 2.2 — Îlot enchaîné : animation de lancement de la Conquête. */
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.horde.conquest.ConquestLauncherBlockEntity>> CONQUEST_LAUNCHER =
            BLOCK_ENTITIES.register("conquest_launcher",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.horde.conquest.ConquestLauncherBlockEntity::new, ModBlocks.CONQUEST_LAUNCHER.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.horde.conquest.StandardBannerBlockEntity>> STANDARD_BANNER =
            BLOCK_ENTITIES.register("standard_banner",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.horde.conquest.StandardBannerBlockEntity::new, ModBlocks.STANDARD_BANNER.get()).build(null));
    /** 2.2 — Forge de guerre : arme affichée et animation de forge. */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.warforge.WarForgeBlockEntity>> WAR_FORGE =
            BLOCK_ENTITIES.register("war_forge",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.warforge.WarForgeBlockEntity::new, ModBlocks.WAR_FORGE.get()).build(null));

    /** 2.2 — Statues miniatures du Séraphin (rendu seulement). */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.shrine.MiniShrineBlockEntity>> MINI_SHRINE =
            BLOCK_ENTITIES.register("mini_shrine",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.shrine.MiniShrineBlockEntity::new,
                            ModBlocks.MINI_SHRINE_GRACE.get(), ModBlocks.MINI_SHRINE_TAINT.get()).build(null));

    /** Sanctuaire du Séraphin : étape de corruption (0 à 4) synchronisée, rendu 3D animé. */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.shrine.SeraphShrineBlockEntity>> SERAPH_SHRINE =
            BLOCK_ENTITIES.register("seraph_shrine",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.shrine.SeraphShrineBlockEntity::new,
                            ModBlocks.SERAPH_SHRINE.get()).build(null));

    /** Artisanat sacré et profane : les 6 blocs utilitaires (zones, recharges). */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.craft.CraftUtilityBlockEntity>> CRAFT_UTILITY =
            BLOCK_ENTITIES.register("craft_utility",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.craft.CraftUtilityBlockEntity::new,
                            ModBlocks.GRACE_LANTERN.get(), ModBlocks.HOLY_FOUNTAIN.get(), ModBlocks.VOTIVE_CANDLE.get(),
                            ModBlocks.BAIT_TOTEM.get(), ModBlocks.PROFANE_OBELISK.get(), ModBlocks.BLOOD_ALTAR.get()).build(null));

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }

    /** Mode Kingdom : défenses (niveau synchronisé + rendu 3D). */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.horde.kingdom.DefenseBlockEntity>> DEFENSE =
            BLOCK_ENTITIES.register("kingdom_defense",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.horde.kingdom.DefenseBlockEntity::new,
                            ModBlocks.KINGDOM_ARCHER_TOWER.get(), ModBlocks.KINGDOM_MAGE_TOWER.get(),
                            ModBlocks.KINGDOM_REPAIR_SHRINE.get(), ModBlocks.KINGDOM_BARRACKS.get(), ModBlocks.KINGDOM_COLLECTOR.get(),
                            ModBlocks.KINGDOM_WORKSHOP.get(), ModBlocks.KINGDOM_BALLISTA.get(), ModBlocks.KINGDOM_MORTAR.get(),
                            ModBlocks.KINGDOM_FLAME.get(), ModBlocks.KINGDOM_WATCHTOWER.get(), ModBlocks.KINGDOM_ARCANE.get(),
                            ModBlocks.KINGDOM_INFIRMARY.get(), ModBlocks.KINGDOM_ALARM_BELL.get(), ModBlocks.KINGDOM_GARRISON_BANNER.get(), ModBlocks.KINGDOM_SAWMILL.get(), ModBlocks.KINGDOM_QUARRY.get(), ModBlocks.KINGDOM_MINE.get(), ModBlocks.KINGDOM_WAREHOUSE.get(), ModBlocks.KINGDOM_MARKET.get(), ModBlocks.KINGDOM_RECALL_BEACON.get(), ModBlocks.KINGDOM_BLESSING_ALTAR.get()).build(null));

    /** Kingdom : Brasier des Offrandes (grille d'offrandes, total, jauge, spécialisation). */
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<com.wavesurvivor.horde.kingdom.OfferingBrazierBlockEntity>> OFFERING_BRAZIER =
            BLOCK_ENTITIES.register("offering_brazier",
                    () -> BlockEntityType.Builder.of(com.wavesurvivor.horde.kingdom.OfferingBrazierBlockEntity::new,
                            ModBlocks.OFFERING_BRAZIER.get()).build(null));
}
