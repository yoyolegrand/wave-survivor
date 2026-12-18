package com.wavesurvivor.registry;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.altar.AltarBlock;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * DeferredRegister pour les blocks custom du mod.
 * En 1.20.1 Forge, tous les blocks doivent être enregistrés via ce mécanisme sur le mod event bus.
 */
public class ModBlocks {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, WaveSurvivorMod.MODID);

    /** Autel Runique — bell rouge qui déclenche une horde. */
    public static final RegistryObject<Block> ALTAR_RUNIC = BLOCKS.register("altar_runic",
            () -> new AltarBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_RED)
                            .strength(3.0f, 6.0f)          // hardness + resistance
                            .sound(SoundType.DEEPSLATE)
                            .requiresCorrectToolForDrops()
                            .noOcclusion()
                            .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                            // 2.2 : lumière selon le lien (vierge 3, lié 7, horde en cours 12)
                            .lightLevel(state -> state.hasProperty(AltarBlock.LINK) ? state.getValue(AltarBlock.LINK).light : 7),
                    AltarBlock.AltarType.HORDE_TRIGGER
            ));

    /** 2.2 — Milieu et sommet du Monolithe runique : invisibles, collision seulement (le visuel vient de la base). */
    public static final RegistryObject<Block> MONOLITH_PART = BLOCKS.register("monolith_part",
            () -> new com.wavesurvivor.altar.MonolithPartBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_RED)
                            .strength(3.0f, 6.0f)
                            .sound(SoundType.DEEPSLATE)
                            .requiresCorrectToolForDrops()
                            .noOcclusion()
                            .noLootTable()
                            .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));

    /** Autel de Renaissance — ouvre l'écran Sacrifice / Boutique. */
    public static final RegistryObject<Block> RENAISSANCE_ALTAR = BLOCKS.register("renaissance_altar",
            () -> new com.wavesurvivor.horde.renaissance.RenaissanceAltarBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_PURPLE)
                            .strength(3.0f, 1200.0f)
                            .sound(SoundType.AMETHYST)
                            .lightLevel(state -> 10)
            ));

    // ─── Mode Kingdom : défenses (étape 4a) ───

    public static final RegistryObject<Block> KINGDOM_ARCHER_TOWER = BLOCKS.register("kingdom_archer_tower",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(3.0f, 1200.0f).sound(SoundType.WOOD).lightLevel(s -> 6),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.ARCHER));

    public static final RegistryObject<Block> KINGDOM_MAGE_TOWER = BLOCKS.register("kingdom_mage_tower",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(3.0f, 1200.0f).sound(SoundType.AMETHYST).lightLevel(s -> 10),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.MAGE));

    public static final RegistryObject<Block> KINGDOM_REPAIR_SHRINE = BLOCKS.register("kingdom_repair_shrine",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN).strength(3.0f, 1200.0f).sound(SoundType.STONE).lightLevel(s -> 12),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.SHRINE));

    public static final RegistryObject<Block> KINGDOM_BARRACKS = BLOCKS.register("kingdom_barracks",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(3.5f, 1200.0f).sound(SoundType.WOOD).lightLevel(s -> 4),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BARRACKS));

    /** Mode Kingdom : Tour du Glaneur (ramasse les objets au sol dans un stockage de 27 cases). */
    public static final RegistryObject<Block> KINGDOM_COLLECTOR = BLOCKS.register("kingdom_collector",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(3.0f, 1200.0f).sound(SoundType.WOOD).lightLevel(s -> 6),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.COLLECTOR));

    /** Mode Kingdom : Atelier de Réparation (2×1, répare lentement armures, armes et outils déposés). */
    public static final RegistryObject<Block> KINGDOM_WORKSHOP = BLOCKS.register("kingdom_workshop",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(3.0f, 1200.0f).sound(SoundType.ANVIL).noOcclusion().lightLevel(s -> 8),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.WORKSHOP));

    // ─── 2.3 (6b) : nouvelles défenses (Baliste, Mortier, Tour de flammes, Tour de guet, Tour arcanique) ───
    public static final RegistryObject<Block> KINGDOM_BALLISTA = BLOCKS.register("kingdom_ballista",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(3.0f, 1200.0f).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 4),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BALLISTA));

    public static final RegistryObject<Block> KINGDOM_MORTAR = BLOCKS.register("kingdom_mortar",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(3.0f, 1200.0f).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 6),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.MORTAR));

    public static final RegistryObject<Block> KINGDOM_FLAME = BLOCKS.register("kingdom_flame_tower",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE).strength(3.0f, 1200.0f).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 13),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.FLAME));

    public static final RegistryObject<Block> KINGDOM_WATCHTOWER = BLOCKS.register("kingdom_watchtower",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(3.0f, 1200.0f).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 8),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.WATCHTOWER));

    public static final RegistryObject<Block> KINGDOM_ARCANE = BLOCKS.register("kingdom_arcane_tower",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(3.0f, 1200.0f).sound(SoundType.AMETHYST).noOcclusion().lightLevel(s -> 12),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.ARCANE));

    // ─── 2.3 (6c) : Infirmerie, Cloche d'alarme, Bannière de garnison, Scierie, Carrière, Mine, Entrepôt, Marché, Phare, Autel ───
    public static final RegistryObject<Block> KINGDOM_INFIRMARY = BLOCKS.register("kingdom_infirmary",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.SNOW).strength(3.0f, 1200.0f).sound(SoundType.WOOL).noOcclusion().lightLevel(s -> 10),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.INFIRMARY));
    public static final RegistryObject<Block> KINGDOM_ALARM_BELL = BLOCKS.register("kingdom_alarm_bell",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD).strength(3.0f, 1200.0f).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 6),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.ALARM_BELL));
    public static final RegistryObject<Block> KINGDOM_GARRISON_BANNER = BLOCKS.register("kingdom_garrison_banner",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED).strength(3.0f, 1200.0f).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 4),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.GARRISON_BANNER));
    public static final RegistryObject<Block> KINGDOM_SAWMILL = BLOCKS.register("kingdom_sawmill",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(3.0f, 1200.0f).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 4),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.SAWMILL));
    public static final RegistryObject<Block> KINGDOM_QUARRY = BLOCKS.register("kingdom_quarry",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE).strength(3.0f, 1200.0f).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 4),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.QUARRY));
    public static final RegistryObject<Block> KINGDOM_MINE = BLOCKS.register("kingdom_mine",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY).strength(3.0f, 1200.0f).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 6),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.MINE));
    public static final RegistryObject<Block> KINGDOM_WAREHOUSE = BLOCKS.register("kingdom_warehouse",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(3.0f, 1200.0f).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 4),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.WAREHOUSE));
    public static final RegistryObject<Block> KINGDOM_MARKET = BLOCKS.register("kingdom_market",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW).strength(3.0f, 1200.0f).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 6),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.MARKET));
    public static final RegistryObject<Block> KINGDOM_RECALL_BEACON = BLOCKS.register("kingdom_recall_beacon",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN).strength(3.0f, 1200.0f).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 15),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.RECALL_BEACON));
    public static final RegistryObject<Block> KINGDOM_BLESSING_ALTAR = BLOCKS.register("kingdom_blessing_altar",
            () -> new com.wavesurvivor.horde.kingdom.DefenseBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ).strength(3.0f, 1200.0f).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 12),
                    com.wavesurvivor.horde.kingdom.DefenseBlock.Kind.BLESSING_ALTAR));

    /** 2.3 (6b) — Herse : se ferme seule à l'alerte, s'ouvre à la fin. */
    public static final RegistryObject<Block> KINGDOM_PORTCULLIS = BLOCKS.register("kingdom_portcullis",
            () -> new com.wavesurvivor.horde.kingdom.PortcullisBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(25.0f, 1200.0f).sound(SoundType.METAL).noOcclusion()));
    /** 2.3 (6b) — Pieux : ralentissent et blessent les monstres. */
    public static final RegistryObject<Block> KINGDOM_STAKES = BLOCKS.register("kingdom_stakes",
            () -> new com.wavesurvivor.horde.kingdom.StakesBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).noOcclusion().randomTicks()));

    /** 2.3 — Cœur du foyer : fonde un foyer établi (zone, réserve, défenses, menace). Incassable par les explosions. */
    public static final RegistryObject<Block> HEARTH_CORE = BLOCKS.register("hearth_core",
            () -> new com.wavesurvivor.horde.hearth.HearthCoreBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(5.0f, 3600000.0f).sound(SoundType.METAL).lightLevel(s -> 13)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).requiresCorrectToolForDrops()));

    /** Brasier des Offrandes (Kingdom) : on y sacrifie des objets contre des récompenses (emprise 2×2×2). */
    public static final RegistryObject<Block> OFFERING_BRAZIER = BLOCKS.register("offering_brazier",
            () -> new com.wavesurvivor.horde.kingdom.OfferingBrazierBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK).strength(3.0f, 1200.0f).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 12)));

    /** Sanctuaire du Séraphin : statue à trois paires d'ailes (modèle 3D), purifiée ou corrompue par les offrandes. */
    /** 2.2 — Astrolabe de fusion : fusionne deux reliques Curios d'autres mods (forme de l'une, couleurs de l'autre, effets des deux). */
    public static final RegistryObject<Block> FUSION_ASTROLABE = BLOCKS.register("fusion_astrolabe",
            () -> new com.wavesurvivor.fusion.FusionAstrolabeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(3.5f, 6f)
                    .requiresCorrectToolForDrops().sound(SoundType.AMETHYST).noOcclusion().lightLevel(s -> s.getValue(com.wavesurvivor.fusion.FusionAstrolabeBlock.ACTIVE) ? 12 : 7)));
    /** 2.2 — Îlot enchaîné : bloc de lancement de la Conquête (îlot flottant enchaîné, embarquement à 6 blocs). */
    public static final RegistryObject<Block> CONQUEST_LAUNCHER = BLOCKS.register("conquest_launcher",
            () -> new com.wavesurvivor.horde.conquest.ConquestLauncherBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(3.5f, 6f)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion().lightLevel(s -> s.getValue(com.wavesurvivor.horde.conquest.ConquestLauncherBlock.ACTIVE) ? 13 : 6)));
    /** 2.2 — Étendard planté (Croisé, ralliement) aux couleurs de l'étendard personnalisé du joueur. Pas d'objet, ne lâche rien. */
    public static final RegistryObject<Block> STANDARD_BANNER = BLOCKS.register("standard_banner",
            () -> new com.wavesurvivor.horde.conquest.StandardBannerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f)
                    .sound(SoundType.WOOD).noOcclusion().noCollission().noLootTable()));
    /** 2.2 — Forge de guerre (salles de la Conquête) : amélioration aléatoire des statistiques contre des Sceaux. Incassable. */
    public static final RegistryObject<Block> WAR_FORGE = BLOCKS.register("war_forge",
            () -> new com.wavesurvivor.warforge.WarForgeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(-1.0f, 3600000.0f)
                    .sound(SoundType.ANVIL).noOcclusion().lightLevel(s -> 10).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    /** 2.2 — Statues miniatures du Séraphin (chapelles de la Conquête) : bénie / corrompue, incassables. */
    public static final RegistryObject<Block> MINI_SHRINE_GRACE = BLOCKS.register("mini_shrine_grace",
            () -> new com.wavesurvivor.shrine.MiniShrineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE).noOcclusion().lightLevel(s -> 9).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK), 1));
    public static final RegistryObject<Block> MINI_SHRINE_TAINT = BLOCKS.register("mini_shrine_taint",
            () -> new com.wavesurvivor.shrine.MiniShrineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE).noOcclusion().lightLevel(s -> 7).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK), 2));
    public static final RegistryObject<Block> SERAPH_SHRINE = BLOCKS.register("seraph_shrine",
            () -> new com.wavesurvivor.shrine.SeraphShrineBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ).strength(-1.0f, 3600000.0f).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 10)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));

    /** Mode Kingdom : bloc de collision invisible des défenses (corps physique des tours et du baraquement). */
    public static final RegistryObject<Block> KINGDOM_COLLIDER = BLOCKS.register("kingdom_collider",
            () -> new com.wavesurvivor.horde.kingdom.ColliderBlock(BlockBehaviour.Properties.of()
                    .strength(-1.0f, 3600000.0f).noOcclusion().noLootTable()
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)));

    /** Sanctuaire du Séraphin : corps physique invisible de la statue (colonne et socle), voir ShrineColliderBlock. */
    public static final RegistryObject<Block> SHRINE_COLLIDER = BLOCKS.register("shrine_collider",
            () -> new com.wavesurvivor.shrine.ShrineColliderBlock(BlockBehaviour.Properties.of()
                    .strength(-1.0f, 3600000.0f).noOcclusion().noLootTable()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)));

    /** Cristal de la Mairie : bloc d'affichage uniquement (modèle 3D facetté), jamais posé dans le monde. */
    public static final RegistryObject<Block> TOWN_CRYSTAL = BLOCKS.register("town_crystal",
            () -> new Block(BlockBehaviour.Properties.of().strength(-1.0f, 3600000.0f).noOcclusion().noLootTable()));

    /** 2.1 — Cristal blanc de l'île-autel : bloc d'affichage uniquement (même modèle que le cristal de la Mairie). */
    public static final RegistryObject<Block> ALTAR_CRYSTAL = BLOCKS.register("altar_crystal",
            () -> new com.wavesurvivor.horde.rift.AltarCrystalBlock(BlockBehaviour.Properties.of().strength(-1.0f, 3600000.0f).noOcclusion().noLootTable()));

    /** Ruine « Reliquaire scellé » : sceau de la porte (incassable, s'ouvre avec une Clé scellée). */
    public static final RegistryObject<Block> RELIQUARY_SEAL = BLOCKS.register("reliquary_seal",
            () -> new com.wavesurvivor.arena.ReliquarySealBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE)
                    .strength(-1.0f, 3600000.0f).sound(SoundType.DEEPSLATE).noLootTable().lightLevel(s -> 5)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));

    /** Mode Kingdom : rempart — segment de muraille de 3 blocs de haut (base, corps, sommet crénelé), PV partagés. */
    public static final RegistryObject<Block> KINGDOM_RAMPART = BLOCKS.register("kingdom_rampart",
            () -> new com.wavesurvivor.horde.kingdom.RampartBlock(BlockBehaviour.Properties.copy(net.minecraft.world.level.block.Blocks.DEEPSLATE_BRICKS)
                    .noOcclusion().noLootTable()));

    /** 2.0 — Surface du portail de la Faille (ovale tourbillonnant, sans collision, posé par RiftGate). */
    public static final RegistryObject<Block> RIFT_PORTAL = BLOCKS.register("rift_portal",
            () -> new com.wavesurvivor.horde.rift.RiftPortalBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE).strength(-1.0f, 3600000.0f).noCollission().noOcclusion().noLootTable()
                    .lightLevel(st -> 8 + st.getValue(com.wavesurvivor.horde.rift.RiftPortalBlock.GLOW)).isViewBlocking((st, g, pos) -> false).isSuffocating((st, g, pos) -> false)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));

    /** 2.0 — Veines de faille (filaments plaqués contre la roche, comme le lichen luminescent) : vrilles du portail de la Faille. */
    public static final RegistryObject<Block> RIFT_VEIN_TEAL = BLOCKS.register("rift_vein_teal", ModBlocks::riftVein);
    public static final RegistryObject<Block> RIFT_VEIN_VIOLET = BLOCKS.register("rift_vein_violet", ModBlocks::riftVein);

    private static Block riftVein() {
        return new net.minecraft.world.level.block.GlowLichenBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE)
                .replaceable().noCollission().strength(0.2f).sound(SoundType.GLOW_LICHEN).lightLevel(st -> 7).noLootTable()
                .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));
    }

    /** Mode Kingdom : partie de porte de rempart (cadre 3×3, PV partagés). */
    public static final RegistryObject<Block> KINGDOM_GATE_PART = BLOCKS.register("kingdom_gate_part",
            () -> new com.wavesurvivor.horde.kingdom.GatePartBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(3.0f, 1200.0f).sound(SoundType.WOOD).noOcclusion()));

    /** Mode Kingdom : pièges à usage unique. */
    public static final RegistryObject<Block> KINGDOM_TRAP_SPIKES = trap("kingdom_trap_spikes", com.wavesurvivor.horde.kingdom.TrapBlock.Kind.SPIKES, SoundType.METAL);
    public static final RegistryObject<Block> KINGDOM_TRAP_FIRE = trap("kingdom_trap_fire", com.wavesurvivor.horde.kingdom.TrapBlock.Kind.FIRE, SoundType.STONE);
    public static final RegistryObject<Block> KINGDOM_TRAP_FROST = trap("kingdom_trap_frost", com.wavesurvivor.horde.kingdom.TrapBlock.Kind.FROST, SoundType.GLASS);
    public static final RegistryObject<Block> KINGDOM_TRAP_EXPLOSIVE = trap("kingdom_trap_explosive", com.wavesurvivor.horde.kingdom.TrapBlock.Kind.EXPLOSIVE, SoundType.GRASS);
    public static final RegistryObject<Block> KINGDOM_TRAP_SNARE = trap("kingdom_trap_snare", com.wavesurvivor.horde.kingdom.TrapBlock.Kind.SNARE, SoundType.WOOL);

    private static RegistryObject<Block> trap(String id, com.wavesurvivor.horde.kingdom.TrapBlock.Kind kind, SoundType sound) {
        return BLOCKS.register(id, () -> new com.wavesurvivor.horde.kingdom.TrapBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.STONE).strength(0.5f).sound(sound).noCollission().noOcclusion(), kind));
    }

    // ─── Sols de zone "sans gravité" : même rendu que le vanilla, ne tombent jamais, droppent le bloc vanilla ───

    public static final RegistryObject<Block> STABLE_SAND = BLOCKS.register("stable_sand",
            () -> new Block(BlockBehaviour.Properties.copy(net.minecraft.world.level.block.Blocks.SAND)));

    public static final RegistryObject<Block> STABLE_RED_SAND = BLOCKS.register("stable_red_sand",
            () -> new Block(BlockBehaviour.Properties.copy(net.minecraft.world.level.block.Blocks.RED_SAND)));

    public static final RegistryObject<Block> STABLE_GRAVEL = BLOCKS.register("stable_gravel",
            () -> new Block(BlockBehaviour.Properties.copy(net.minecraft.world.level.block.Blocks.GRAVEL)));

    // ─── Coffre Roulette (Reliquaire runique) : remplace le coffre vanilla des roulette chests ───

    public static final RegistryObject<Block> ROULETTE_CHEST = BLOCKS.register("roulette_chest",
            () -> new com.wavesurvivor.horde.roulette.RouletteChestBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.DEEPSLATE)
                            .strength(2.5f, 1200.0f)
                            .sound(SoundType.DEEPSLATE_BRICKS)
                            .lightLevel(state -> 5)
                            .noOcclusion()
            ));

    /** Artisanat sacré et profane : Festin de grâce (bloc posable à 6 parts). */
    public static final RegistryObject<Block> GRACE_FEAST = BLOCKS.register("grace_feast",
            () -> new com.wavesurvivor.craft.GraceFeastBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD).strength(0.5f).sound(SoundType.WOOL).noOcclusion().lightLevel(s -> 6)));

    /** Artisanat sacré et profane : blocs utilitaires (fabriqués dans l'onglet Artisanat du Sanctuaire). */
    public static final RegistryObject<Block> GRACE_LANTERN = BLOCKS.register("grace_lantern",
            () -> new com.wavesurvivor.craft.CraftUtilityBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD)
                    .strength(2.0f, 6.0f).sound(SoundType.LANTERN).lightLevel(s -> 15).noOcclusion(),
                    com.wavesurvivor.craft.CraftUtilityBlock.Kind.LANTERN));
    public static final RegistryObject<Block> HOLY_FOUNTAIN = BLOCKS.register("holy_fountain",
            () -> new com.wavesurvivor.craft.CraftUtilityBlock(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ)
                    .strength(2.0f, 6.0f).sound(SoundType.STONE).lightLevel(s -> 8).noOcclusion().requiresCorrectToolForDrops(),
                    com.wavesurvivor.craft.CraftUtilityBlock.Kind.FOUNTAIN));
    public static final RegistryObject<Block> VOTIVE_CANDLE = BLOCKS.register("votive_candle",
            () -> new com.wavesurvivor.craft.CraftUtilityBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND)
                    .strength(2.0f, 6.0f).sound(SoundType.CANDLE).lightLevel(s -> s.getValue(com.wavesurvivor.craft.CraftUtilityBlock.LIT) ? 7 + 2 * (s.getValue(com.wavesurvivor.craft.CraftUtilityBlock.CANDLES) - 1) : 0).noOcclusion(),
                    com.wavesurvivor.craft.CraftUtilityBlock.Kind.CANDLE));
    public static final RegistryObject<Block> BAIT_TOTEM = BLOCKS.register("bait_totem",
            () -> new com.wavesurvivor.craft.CraftUtilityBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE)
                    .strength(2.0f, 6.0f).sound(SoundType.BONE_BLOCK).lightLevel(s -> 4).noOcclusion().requiresCorrectToolForDrops(),
                    com.wavesurvivor.craft.CraftUtilityBlock.Kind.BAIT));
    public static final RegistryObject<Block> PROFANE_OBELISK = BLOCKS.register("profane_obelisk",
            () -> new com.wavesurvivor.craft.CraftUtilityBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
                    .strength(2.0f, 6.0f).sound(SoundType.DEEPSLATE).lightLevel(s -> 6).noOcclusion().requiresCorrectToolForDrops(),
                    com.wavesurvivor.craft.CraftUtilityBlock.Kind.OBELISK));
    public static final RegistryObject<Block> BLOOD_ALTAR = BLOCKS.register("blood_altar",
            () -> new com.wavesurvivor.craft.CraftUtilityBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED)
                    .strength(2.0f, 6.0f).sound(SoundType.STONE).lightLevel(s -> 5).noOcclusion().requiresCorrectToolForDrops(),
                    com.wavesurvivor.craft.CraftUtilityBlock.Kind.ALTAR));

    public static void register(IEventBus eventBus) {
        com.wavesurvivor.craft.CraftDecor.init(); // blocs de décoration de l'Artisanat
        BLOCKS.register(eventBus);
    }
}
