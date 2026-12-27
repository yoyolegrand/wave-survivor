package com.wavesurvivor.registry;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.roulette.RouletteChestConfig;
import com.wavesurvivor.horde.roulette.RouletteChestManager;
import com.wavesurvivor.horde.roulette.RouletteChestRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Items du mod + onglet créatif dédié "Wave Survivor" :
 * autels, une clé par coffre roulette (NBT prêt), et les coffres roulette eux-mêmes.
 */
public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, WaveSurvivorMod.MODID);

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, WaveSurvivorMod.MODID);

    /** BlockItem pour l'Autel Runique (Monolithe). */
    public static final RegistryObject<Item> ALTAR_RUNIC_ITEM = ITEMS.register("altar_runic",
            () -> new BlockItem(ModBlocks.ALTAR_RUNIC.get(), new Item.Properties()));

    /** BlockItem pour l'Autel de Renaissance. */
    public static final RegistryObject<Item> RENAISSANCE_ALTAR_ITEM = ITEMS.register("renaissance_altar",
            () -> new BlockItem(ModBlocks.RENAISSANCE_ALTAR.get(), new Item.Properties()));

    /** Mode Kingdom : défenses (achetées à la boutique du Monolithe). */
    public static final RegistryObject<Item> KINGDOM_ARCHER_TOWER_ITEM = ITEMS.register("kingdom_archer_tower",
            () -> new BlockItem(ModBlocks.KINGDOM_ARCHER_TOWER.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_MAGE_TOWER_ITEM = ITEMS.register("kingdom_mage_tower",
            () -> new BlockItem(ModBlocks.KINGDOM_MAGE_TOWER.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_REPAIR_SHRINE_ITEM = ITEMS.register("kingdom_repair_shrine",
            () -> new BlockItem(ModBlocks.KINGDOM_REPAIR_SHRINE.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_BARRACKS_ITEM = ITEMS.register("kingdom_barracks",
            () -> new BlockItem(ModBlocks.KINGDOM_BARRACKS.get(), new Item.Properties().stacksTo(16)));
    /** Mode Kingdom (éditeur) : Bâton de tracé des chemins des escouades. Donné par l'éditeur, absent de l'onglet créatif. */
    public static final RegistryObject<Item> PATH_WAND = ITEMS.register("path_wand",
            () -> new com.wavesurvivor.horde.kingdom.PathWandItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> KINGDOM_COLLECTOR_ITEM = ITEMS.register("kingdom_collector",
            () -> new BlockItem(ModBlocks.KINGDOM_COLLECTOR.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_WORKSHOP_ITEM = ITEMS.register("kingdom_workshop",
            () -> new BlockItem(ModBlocks.KINGDOM_WORKSHOP.get(), new Item.Properties().stacksTo(16)));
    // 2.3 (6b) : nouvelles défenses, Herse, Pieux
    public static final RegistryObject<Item> KINGDOM_BALLISTA_ITEM = ITEMS.register("kingdom_ballista",
            () -> new BlockItem(ModBlocks.KINGDOM_BALLISTA.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_MORTAR_ITEM = ITEMS.register("kingdom_mortar",
            () -> new BlockItem(ModBlocks.KINGDOM_MORTAR.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_FLAME_ITEM = ITEMS.register("kingdom_flame_tower",
            () -> new BlockItem(ModBlocks.KINGDOM_FLAME.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_WATCHTOWER_ITEM = ITEMS.register("kingdom_watchtower",
            () -> new BlockItem(ModBlocks.KINGDOM_WATCHTOWER.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_ARCANE_ITEM = ITEMS.register("kingdom_arcane_tower",
            () -> new BlockItem(ModBlocks.KINGDOM_ARCANE.get(), new Item.Properties().stacksTo(16)));
    // 2.3 (6c) : soutien, économie, utilitaires ; Pierre de rappel
    public static final RegistryObject<Item> KINGDOM_INFIRMARY_ITEM = ITEMS.register("kingdom_infirmary",
            () -> new BlockItem(ModBlocks.KINGDOM_INFIRMARY.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_ALARM_BELL_ITEM = ITEMS.register("kingdom_alarm_bell",
            () -> new BlockItem(ModBlocks.KINGDOM_ALARM_BELL.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_GARRISON_BANNER_ITEM = ITEMS.register("kingdom_garrison_banner",
            () -> new BlockItem(ModBlocks.KINGDOM_GARRISON_BANNER.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_SAWMILL_ITEM = ITEMS.register("kingdom_sawmill",
            () -> new BlockItem(ModBlocks.KINGDOM_SAWMILL.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_QUARRY_ITEM = ITEMS.register("kingdom_quarry",
            () -> new BlockItem(ModBlocks.KINGDOM_QUARRY.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_MINE_ITEM = ITEMS.register("kingdom_mine",
            () -> new BlockItem(ModBlocks.KINGDOM_MINE.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_WAREHOUSE_ITEM = ITEMS.register("kingdom_warehouse",
            () -> new BlockItem(ModBlocks.KINGDOM_WAREHOUSE.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_MARKET_ITEM = ITEMS.register("kingdom_market",
            () -> new BlockItem(ModBlocks.KINGDOM_MARKET.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_RECALL_BEACON_ITEM = ITEMS.register("kingdom_recall_beacon",
            () -> new BlockItem(ModBlocks.KINGDOM_RECALL_BEACON.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_BLESSING_ALTAR_ITEM = ITEMS.register("kingdom_blessing_altar",
            () -> new BlockItem(ModBlocks.KINGDOM_BLESSING_ALTAR.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> RECALL_STONE = ITEMS.register("recall_stone",
            () -> new com.wavesurvivor.horde.hearth.RecallStoneItem(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> KINGDOM_PORTCULLIS_ITEM = ITEMS.register("kingdom_portcullis",
            () -> new BlockItem(ModBlocks.KINGDOM_PORTCULLIS.get(), new Item.Properties().stacksTo(64)));
    public static final RegistryObject<Item> KINGDOM_STAKES_ITEM = ITEMS.register("kingdom_stakes",
            () -> new com.wavesurvivor.horde.kingdom.StakesItem(ModBlocks.KINGDOM_STAKES.get(), new Item.Properties().stacksTo(16)));
    /** Kingdom : Brasier des Offrandes. */
    public static final RegistryObject<Item> OFFERING_BRAZIER_ITEM = ITEMS.register("offering_brazier",
            () -> new BlockItem(ModBlocks.OFFERING_BRAZIER.get(), new Item.Properties().stacksTo(16)));
    /** Sanctuaire du Séraphin (bloc posable, modèle 3D). */
    public static final RegistryObject<Item> SERAPH_SHRINE_ITEM = ITEMS.register("seraph_shrine",
            () -> new BlockItem(ModBlocks.SERAPH_SHRINE.get(), new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));

    /** 2.2 — Bandage (papier + ficelle) : soin rapide. */
    public static final RegistryObject<Item> BANDAGE = ITEMS.register("bandage", () -> new com.wavesurvivor.item.BandageItem(new Item.Properties()));
    /** 2.2 — Astrolabe de fusion, Catalyseur de fusion (consommé à chaque fusion), relique fusionnée. */
    public static final RegistryObject<Item> CONQUEST_LAUNCHER_ITEM = ITEMS.register("conquest_launcher",   // 2.2 : Îlot enchaîné
            () -> new BlockItem(ModBlocks.CONQUEST_LAUNCHER.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> FUSION_ASTROLABE_ITEM = ITEMS.register("fusion_astrolabe",
            () -> new BlockItem(ModBlocks.FUSION_ASTROLABE.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> FUSION_CATALYST = ITEMS.register("fusion_catalyst",
            () -> new Item(new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.UNCOMMON)) {
                @Override
                public void appendHoverText(ItemStack st, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level lvl,
                                            java.util.List<Component> tip, net.minecraft.world.item.TooltipFlag flag) {
                    tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("fusion.catalyst.tip")).withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            });
    public static final RegistryObject<Item> FUSED_RELIC = ITEMS.register("fused_relic",
            () -> new com.wavesurvivor.fusion.FusedRelic(new Item.Properties()));
    /** 2.2 — Forge de guerre (salles de la Conquête). */
    public static final RegistryObject<Item> WAR_FORGE_ITEM = ITEMS.register("war_forge",
            () -> new BlockItem(ModBlocks.WAR_FORGE.get(), new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));
    /** 2.2 — Statues miniatures du Séraphin (chapelles de la Conquête). */
    public static final RegistryObject<Item> MINI_SHRINE_GRACE_ITEM = ITEMS.register("mini_shrine_grace",
            () -> new BlockItem(ModBlocks.MINI_SHRINE_GRACE.get(), new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> MINI_SHRINE_TAINT_ITEM = ITEMS.register("mini_shrine_taint",
            () -> new BlockItem(ModBlocks.MINI_SHRINE_TAINT.get(), new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));

    /** Fragments du Sanctuaire du Séraphin : grâce (bénédiction) et souillure (corruption), 3 niveaux. Fusion 9 → 1. */
    public static final RegistryObject<Item> GRACE_SHARD = ITEMS.register("grace_shard",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> GRACE_FRAGMENT = ITEMS.register("grace_fragment",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> GRACE_HEART = ITEMS.register("grace_heart",
            () -> new Item(new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC)) {
                @Override public boolean isFoil(ItemStack stack) { return true; }   // reflet scintillant
            });
    public static final RegistryObject<Item> TAINT_SHARD = ITEMS.register("taint_shard",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> TAINT_FRAGMENT = ITEMS.register("taint_fragment",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> TAINT_HEART = ITEMS.register("taint_heart",
            () -> new Item(new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC)) {
                @Override public boolean isFoil(ItemStack stack) { return true; }
            });
    // ─── Artisanat sacré et profane : nourriture (config : crafting_fragments.json) ───
    public static final RegistryObject<Item> SURVIVOR_NOTEBOOK = ITEMS.register("survivor_notebook",
            () -> new com.wavesurvivor.carnet.CarnetItem(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> KEY_POUCH = ITEMS.register("key_pouch",
            () -> new com.wavesurvivor.horde.roulette.KeyPouch(new Item.Properties()));
    /** Boussole des Vestiges : pointe vers la structure du mod non réclamée la plus proche. */
    public static final RegistryObject<Item> VESTIGE_COMPASS = ITEMS.register("vestige_compass",
            () -> new com.wavesurvivor.vestige.VestigeCompassItem(new Item.Properties()));
    /** Objets du marché du désert (Oracle des sables) : voir DesertUtilityItem. */
    public static final RegistryObject<Item> GOURDE_FRAICHE = ITEMS.register("gourde_fraiche",
            () -> new com.wavesurvivor.item.DesertUtilityItem(com.wavesurvivor.item.DesertUtilityItem.Kind.GOURDE, new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> FIOLE_MIRAGE = ITEMS.register("fiole_mirage",
            () -> new com.wavesurvivor.item.DesertUtilityItem(com.wavesurvivor.item.DesertUtilityItem.Kind.FIOLE, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> TABLETTE_RECONNAISSANCE = ITEMS.register("tablette_reconnaissance",
            () -> new com.wavesurvivor.item.DesertUtilityItem(com.wavesurvivor.item.DesertUtilityItem.Kind.TABLETTE, new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> BLESSED_BREAD = ITEMS.register("blessed_bread",
            () -> new com.wavesurvivor.craft.CraftFoodItem("blessed_bread", false, new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> SANCTIFIED_APPLE = ITEMS.register("sanctified_apple",
            () -> new com.wavesurvivor.craft.CraftFoodItem("sanctified_apple", false, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> CELESTIAL_MEAD = ITEMS.register("celestial_mead",
            () -> new com.wavesurvivor.craft.CraftFoodItem("celestial_mead", true, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> TAINTED_MEAT = ITEMS.register("tainted_meat",
            () -> new com.wavesurvivor.craft.CraftFoodItem("tainted_meat", false, new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> VOID_FRUIT = ITEMS.register("void_fruit",
            () -> new com.wavesurvivor.craft.CraftFoodItem("void_fruit", false, new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final RegistryObject<Item> BLACK_WINE = ITEMS.register("black_wine",
            () -> new com.wavesurvivor.craft.CraftFoodItem("black_wine", true, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> RAW_HEART = ITEMS.register("raw_heart",
            () -> new com.wavesurvivor.craft.CraftFoodItem("raw_heart", false, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> GRACE_FEAST_ITEM = ITEMS.register("grace_feast",
            () -> new BlockItem(ModBlocks.GRACE_FEAST.get(), new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)) {
                @Override public void appendHoverText(ItemStack st, net.minecraft.world.level.Level lv, List<Component> tip, net.minecraft.world.item.TooltipFlag fl) {
                    // Description lue dans la config : ce que rend CHAQUE part (faim, saturation, soin, effets)
                    int nut = com.wavesurvivor.craft.CraftConfig.feastNutrition();
                    tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("craft.food.grace_feast.head", com.wavesurvivor.craft.GraceFeastBlock.PORTIONS)));
                    tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("craft.food.grace_feast.food",
                            nut % 2 == 0 ? String.valueOf(nut / 2) : String.valueOf(nut / 2.0), Math.round(com.wavesurvivor.craft.CraftConfig.feastSaturation() * 100))));
                    float heal = com.wavesurvivor.craft.CraftConfig.feastHeal();
                    if (heal > 0) tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("craft.food.grace_feast.heal", heal % 2 == 0 ? String.valueOf((int) heal / 2) : String.valueOf(heal / 2f))));
                    String[] roman = {"I", "II", "III", "IV", "V"};
                    for (com.wavesurvivor.craft.CraftConfig.FoodEffect fe : com.wavesurvivor.craft.CraftConfig.feastEffects()) {
                        net.minecraft.world.effect.MobEffect eff = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(fe.effect());
                        if (eff == null) continue;
                        String lvl = roman[Math.min(fe.amplifier(), roman.length - 1)];
                        int sec = fe.seconds();
                        String dur = sec >= 120 && sec % 60 == 0 ? (sec / 60) + " min" : sec + " s";
                        tip.add(Component.literal("§a").append(Component.translatable(eff.getDescriptionId())).append(Component.literal(" " + lvl + " §7(" + dur + ")")));
                    }
                    tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("craft.food.grace_feast.team")));
                }
            });

    public static final RegistryObject<Item> GRACE_LANTERN_ITEM = ITEMS.register("grace_lantern",
            () -> new BlockItem(ModBlocks.GRACE_LANTERN.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> HOLY_FOUNTAIN_ITEM = ITEMS.register("holy_fountain",
            () -> new BlockItem(ModBlocks.HOLY_FOUNTAIN.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> VOTIVE_CANDLE_ITEM = ITEMS.register("votive_candle",
            () -> new BlockItem(ModBlocks.VOTIVE_CANDLE.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> BAIT_TOTEM_ITEM = ITEMS.register("bait_totem",
            () -> new BlockItem(ModBlocks.BAIT_TOTEM.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> PROFANE_OBELISK_ITEM = ITEMS.register("profane_obelisk",
            () -> new BlockItem(ModBlocks.PROFANE_OBELISK.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> RELIQUARY_SEAL_ITEM = ITEMS.register("reliquary_seal",
            () -> new BlockItem(ModBlocks.RELIQUARY_SEAL.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> BLOOD_ALTAR_ITEM = ITEMS.register("blood_altar",
            () -> new BlockItem(ModBlocks.BLOOD_ALTAR.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));

    // ─── Artisanat sacré et profane : équipement ───
    public static final RegistryObject<Item> DAWN_BLADE = ITEMS.register("dawn_blade",
            () -> new com.wavesurvivor.craft.CraftGearItems.DawnBlade(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> BLESSED_ARROW = ITEMS.register("blessed_arrow",
            () -> new com.wavesurvivor.craft.CraftGearItems.MarkedArrow("blessed", new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> GRACE_TOTEM = ITEMS.register("grace_totem",
            () -> new com.wavesurvivor.craft.CraftGearItems.CraftTotem("grace_totem", new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> TAINT_SCYTHE = ITEMS.register("taint_scythe",
            () -> new com.wavesurvivor.craft.CraftGearItems.TaintScythe(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> TAINTED_ARROW = ITEMS.register("tainted_arrow",
            () -> new com.wavesurvivor.craft.CraftGearItems.MarkedArrow("tainted", new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> TAINT_TOTEM = ITEMS.register("taint_totem",
            () -> new com.wavesurvivor.craft.CraftGearItems.CraftTotem("taint_totem", new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));

    // ─── Armure du Séraphin ───
    public static final RegistryObject<Item> SERAPH_HELMET = ITEMS.register("seraph_helmet",
            () -> new com.wavesurvivor.item.SeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.HELMET, new Item.Properties()));
    public static final RegistryObject<Item> SERAPH_CHESTPLATE = ITEMS.register("seraph_chestplate",
            () -> new com.wavesurvivor.item.SeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, new Item.Properties()));
    public static final RegistryObject<Item> SERAPH_LEGGINGS = ITEMS.register("seraph_leggings",
            () -> new com.wavesurvivor.item.SeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, new Item.Properties()));
    public static final RegistryObject<Item> SERAPH_BOOTS = ITEMS.register("seraph_boots",
            () -> new com.wavesurvivor.item.SeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.BOOTS, new Item.Properties()));
    /** 2.0 — Armure du Séraphin déchu (variante corrompue ; modèle et textures de Claude chat). */
    public static final RegistryObject<Item> FALLEN_SERAPH_HELMET = ITEMS.register("fallen_seraph_helmet",
            () -> new com.wavesurvivor.item.FallenSeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.HELMET, new Item.Properties()));
    public static final RegistryObject<Item> FALLEN_SERAPH_CHESTPLATE = ITEMS.register("fallen_seraph_chestplate",
            () -> new com.wavesurvivor.item.FallenSeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, new Item.Properties()));
    public static final RegistryObject<Item> FALLEN_SERAPH_LEGGINGS = ITEMS.register("fallen_seraph_leggings",
            () -> new com.wavesurvivor.item.FallenSeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, new Item.Properties()));
    public static final RegistryObject<Item> FALLEN_SERAPH_BOOTS = ITEMS.register("fallen_seraph_boots",
            () -> new com.wavesurvivor.item.FallenSeraphArmorItem(net.minecraft.world.item.ArmorItem.Type.BOOTS, new Item.Properties()));
    // 2.1 — Armure de la Faille (évolutive : paliers I à III, puis Bénie ou Corrompue ; état dans le NBT « RiftArmor »)
    public static final RegistryObject<Item> RIFT_HELMET = ITEMS.register("rift_helmet",
            () -> new com.wavesurvivor.item.RiftArmorItem(net.minecraft.world.item.ArmorItem.Type.HELMET, new Item.Properties()));
    public static final RegistryObject<Item> RIFT_CHESTPLATE = ITEMS.register("rift_chestplate",
            () -> new com.wavesurvivor.item.RiftArmorItem(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, new Item.Properties()));
    public static final RegistryObject<Item> RIFT_LEGGINGS = ITEMS.register("rift_leggings",
            () -> new com.wavesurvivor.item.RiftArmorItem(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, new Item.Properties()));
    public static final RegistryObject<Item> RIFT_BOOTS = ITEMS.register("rift_boots",
            () -> new com.wavesurvivor.item.RiftArmorItem(net.minecraft.world.item.ArmorItem.Type.BOOTS, new Item.Properties()));

    /** Kingdom : Boussole du Royaume (réglée depuis la carte de la Mairie). */
    /** 2.1 — Objets du Marchand du Néant (îlot de la Faille). */
    public static final RegistryObject<Item> FIOLE_NEANT = ITEMS.register("fiole_neant",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.FIOLE));
    public static final RegistryObject<Item> ELIXIR_RESISTANCE = ITEMS.register("elixir_resistance",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.RESISTANCE));
    public static final RegistryObject<Item> ELIXIR_FORCE = ITEMS.register("elixir_force",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.FORCE));
    public static final RegistryObject<Item> PIERRE_RAPPEL = ITEMS.register("pierre_rappel",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.RAPPEL));
    public static final RegistryObject<Item> KIT_PONT = ITEMS.register("kit_pont",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.KIT_PONT));
    public static final RegistryObject<Item> KIT_ENGIN = ITEMS.register("kit_engin",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.KIT_ENGIN));
    public static final RegistryObject<Item> LANTERNE_VIGIE = ITEMS.register("lanterne_vigie",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.VIGIE));
    public static final RegistryObject<Item> RELANCE_BENEDICTION = ITEMS.register("relance_benediction",
            () -> new com.wavesurvivor.item.VoidMerchantItem(com.wavesurvivor.item.VoidMerchantItem.Kind.RELANCE));
    /** 2.2 — Objets de la Conquête (§7 bis). */
    public static final RegistryObject<Item> CONQUEST_ANKH = ITEMS.register("conquest_ankh",
            () -> new com.wavesurvivor.horde.conquest.ConquestItem(com.wavesurvivor.horde.conquest.ConquestItem.Kind.ANKH));
    public static final RegistryObject<Item> CONQUEST_VIAL = ITEMS.register("conquest_vial",
            () -> new com.wavesurvivor.horde.conquest.ConquestItem(com.wavesurvivor.horde.conquest.ConquestItem.Kind.VIAL));
    public static final RegistryObject<Item> CONQUEST_RALLY_BANNER = ITEMS.register("conquest_rally_banner",
            () -> new com.wavesurvivor.horde.conquest.ConquestItem(com.wavesurvivor.horde.conquest.ConquestItem.Kind.RALLY));
    /** 2.2 — Étendard du Croisé : bannière rouge plantée comme une compétence (toutes les 30 s). */
    public static final RegistryObject<Item> CRUSADER_STANDARD = ITEMS.register("crusader_standard",
            () -> new com.wavesurvivor.horde.conquest.CrusaderStandardItem(new Item.Properties()));
    /** 2.2 — Cor du Héraut (objet de kit de l'étendard Héraut). */
    public static final RegistryObject<Item> HERALD_HORN = ITEMS.register("herald_horn", com.wavesurvivor.horde.conquest.HeraldHornItem::new);
    // 2.2 — Consommables de la Conquête (savoir-faire des étendards ; Boussole de butin : boutique du mystique)
    public static final RegistryObject<Item> WHETSTONE = ITEMS.register("whetstone", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.WHETSTONE));
    public static final RegistryObject<Item> MANA_CRYSTAL = ITEMS.register("mana_crystal", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.MANA_CRYSTAL));
    public static final RegistryObject<Item> RUNIC_INK = ITEMS.register("runic_ink", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.RUNIC_INK));
    public static final RegistryObject<Item> SMOKE_BOMB = ITEMS.register("smoke_bomb", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.SMOKE_BOMB));
    public static final RegistryObject<Item> TRANSFUSION_VIAL = ITEMS.register("transfusion_vial", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.TRANSFUSION));
    public static final RegistryObject<Item> REPAIR_KIT = ITEMS.register("repair_kit", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.REPAIR_KIT));
    public static final RegistryObject<Item> HOLY_OIL = ITEMS.register("holy_oil", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.HOLY_OIL));
    public static final RegistryObject<Item> WAR_SCORE = ITEMS.register("war_score", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.WAR_SCORE));
    public static final RegistryObject<Item> LOOT_COMPASS = ITEMS.register("loot_compass", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.LOOT_COMPASS));
    public static final RegistryObject<Item> EXPLOSIVE_ARROW = ITEMS.register("explosive_arrow", com.wavesurvivor.horde.conquest.ExplosiveArrowItem::new);
    /** 2.4 — Boussole des profondeurs : mène au Repaire et à la grotte secrète de la forteresse. */
    public static final RegistryObject<Item> DEPTHS_COMPASS = ITEMS.register("depths_compass", com.wavesurvivor.horde.conquest.DepthsCompassItem::new);
    public static final RegistryObject<Item> LOCKPICK = ITEMS.register("lockpick", () -> new com.wavesurvivor.horde.conquest.ConquestConsumableItem(com.wavesurvivor.horde.conquest.ConquestConsumableItem.Kind.LOCKPICK));
    public static final RegistryObject<Item> ACID_GRENADE = ITEMS.register("acid_grenade", com.wavesurvivor.horde.conquest.AcidGrenadeItem::new);
    public static final RegistryObject<Item> CAMPAIGN_RATION = ITEMS.register("campaign_ration", () -> new Item(new Item.Properties().stacksTo(16)
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(6).saturationMod(0.5f)
                    .effect(() -> new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 200, 0), 1f).build())));
    /** 2.2 — Némésis : trophée (souvenir de fin de run) et lambeau (lâché à chaque fuite). */
    public static final RegistryObject<Item> NEMESIS_TROPHY = ITEMS.register("nemesis_trophy",
            () -> new com.wavesurvivor.horde.conquest.NemesisItem(com.wavesurvivor.horde.conquest.NemesisItem.Kind.TROPHY));
    public static final RegistryObject<Item> NEMESIS_SCRAP = ITEMS.register("nemesis_scrap",
            () -> new com.wavesurvivor.horde.conquest.NemesisItem(com.wavesurvivor.horde.conquest.NemesisItem.Kind.SCRAP));
    public static final RegistryObject<Item> CONQUEST_SEAL = ITEMS.register("conquest_seal",
            () -> new com.wavesurvivor.horde.conquest.ConquestItem(com.wavesurvivor.horde.conquest.ConquestItem.Kind.SEAL));
    public static final RegistryObject<Item> CONQUEST_BREACH_CHARGE = ITEMS.register("conquest_breach_charge",
            () -> new com.wavesurvivor.horde.conquest.ConquestItem(com.wavesurvivor.horde.conquest.ConquestItem.Kind.BREACH));
    public static final RegistryObject<Item> CONQUEST_GUARDIAN_KEY = ITEMS.register("conquest_guardian_key",
            () -> new com.wavesurvivor.horde.conquest.ConquestItem(com.wavesurvivor.horde.conquest.ConquestItem.Kind.KEY));
    /** 2.0 — Éclat de Faille (Titan vaincu) : monte une relique au niveau IV à la Forge. */
    public static final RegistryObject<Item> RIFT_SHARD = ITEMS.register("rift_shard",
            () -> new com.wavesurvivor.item.RiftShardItem(new Item.Properties()));
    public static final RegistryObject<Item> RELIQUAIRE_SCELLE = ITEMS.register("reliquaire_scelle",
            () -> new com.wavesurvivor.item.RelicCacheItem(new Item.Properties()));
    /** 2.3 — Cœur du foyer (bloc). */
    public static final RegistryObject<Item> HEARTH_CORE_ITEM = ITEMS.register("hearth_core",
            () -> new BlockItem(ModBlocks.HEARTH_CORE.get(), new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));
    /** 2.3 — Lettre de défi : clic droit sur la cloche d'un village → invasion à la tombée de la nuit. */
    public static final RegistryObject<Item> CHALLENGE_LETTER = ITEMS.register("challenge_letter",
            () -> new com.wavesurvivor.horde.threat.ChallengeLetterItem(new Item.Properties().stacksTo(16)
                    .rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    /** Kingdom : Boussole du Royaume (réglée depuis la carte de la Mairie). */
    public static final RegistryObject<Item> KINGDOM_COMPASS = ITEMS.register("kingdom_compass",
            () -> new com.wavesurvivor.horde.kingdom.KingdomCompassItem(new Item.Properties().stacksTo(1)
                    .rarity(net.minecraft.world.item.Rarity.RARE)));
    /** Faille (2.0) : engins de siège achetés à la boutique du Monolithe. */
    public static final RegistryObject<Item> SIEGE_CATAPULT_ITEM = ITEMS.register("siege_catapult",
            () -> new com.wavesurvivor.horde.rift.SiegeEngineItem(new Item.Properties().stacksTo(8), false));
    public static final RegistryObject<Item> SIEGE_BALLISTA_ITEM = ITEMS.register("siege_ballista",
            () -> new com.wavesurvivor.horde.rift.SiegeEngineItem(new Item.Properties().stacksTo(8), true));
    public static final RegistryObject<Item> KINGDOM_RAMPART_ITEM = ITEMS.register("kingdom_rampart",
            () -> new com.wavesurvivor.horde.kingdom.RampartItem(ModBlocks.KINGDOM_RAMPART.get(), new Item.Properties()));
    public static final RegistryObject<Item> KINGDOM_GATE_ITEM = ITEMS.register("kingdom_gate",
            () -> new com.wavesurvivor.horde.kingdom.GateItem(new Item.Properties().stacksTo(8)));
    /** Charge de démolition du Bâtisseur (mode Kingdom). */
    public static final RegistryObject<Item> DEMOLITION_CHARGE = ITEMS.register("demolition_charge",
            () -> new com.wavesurvivor.horde.kingdom.DemolitionChargeItem(new Item.Properties().stacksTo(1)));
    /** Cor de ralliement du Commandant (mode Kingdom). */
    public static final RegistryObject<Item> COMMANDER_HORN = ITEMS.register("commander_horn",
            () -> new com.wavesurvivor.horde.kingdom.CommanderHornItem(new Item.Properties().stacksTo(1)));
    /** Fiole d'alchimiste (Alchimiste, mode Kingdom) : potion jetable empilable par 16. */
    public static final RegistryObject<Item> ALCHEMY_FLASK = ITEMS.register("alchemy_flask",
            () -> new com.wavesurvivor.horde.kingdom.AlchemyFlaskItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_TRAP_SPIKES_ITEM = ITEMS.register("kingdom_trap_spikes",
            () -> new BlockItem(ModBlocks.KINGDOM_TRAP_SPIKES.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_TRAP_FIRE_ITEM = ITEMS.register("kingdom_trap_fire",
            () -> new BlockItem(ModBlocks.KINGDOM_TRAP_FIRE.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_TRAP_FROST_ITEM = ITEMS.register("kingdom_trap_frost",
            () -> new BlockItem(ModBlocks.KINGDOM_TRAP_FROST.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_TRAP_EXPLOSIVE_ITEM = ITEMS.register("kingdom_trap_explosive",
            () -> new BlockItem(ModBlocks.KINGDOM_TRAP_EXPLOSIVE.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> KINGDOM_TRAP_SNARE_ITEM = ITEMS.register("kingdom_trap_snare",
            () -> new BlockItem(ModBlocks.KINGDOM_TRAP_SNARE.get(), new Item.Properties().stacksTo(16)));

    /** Clé de roulette chest (remplace l'ancien name_tag). Identité = NBT. */
    public static final RegistryObject<Item> ROULETTE_KEY = ITEMS.register("roulette_key",
            () -> new com.wavesurvivor.horde.roulette.RouletteKeyItem(
                    new Item.Properties().stacksTo(64).rarity(net.minecraft.world.item.Rarity.UNCOMMON)));

    /** Coffre Roulette (Reliquaire runique). Le nom de l'item = le coffre (config). */
    public static final RegistryObject<Item> ROULETTE_CHEST_ITEM = ITEMS.register("roulette_chest",
            () -> new com.wavesurvivor.horde.roulette.RouletteChestItem(ModBlocks.ROULETTE_CHEST.get(), new Item.Properties()));

    /** Œuf d'apparition du Diablotin. */
    public static final RegistryObject<Item> DIABLOTIN_SPAWN_EGG = ITEMS.register("diablotin_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.DIABLOTIN, 0x7A1208, 0xFFB31A, new Item.Properties()));

    /** Œuf d'apparition de l'Éclat du Néant. */
    public static final RegistryObject<Item> ECLAT_NEANT_SPAWN_EGG = ITEMS.register("eclat_neant_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.ECLAT_NEANT, 0x160A24, 0xB04DFF, new Item.Properties()));

    /** Œuf d'apparition du Golem de Givre (horde des Pics Gelés). */
    public static final RegistryObject<Item> FROST_GOLEM_SPAWN_EGG = ITEMS.register("frost_golem_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.FROST_GOLEM, 0x4F8FC8, 0xE6F8FF, new Item.Properties()));

    /** Œuf d'apparition du Sorcier des Neiges (horde des Pics Gelés). */
    public static final RegistryObject<Item> SNOW_SORCERER_SPAWN_EGG = ITEMS.register("snow_sorcerer_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.SNOW_SORCERER, 0xDDEEFA, 0x1E3A6E, new Item.Properties()));

    /** Œuf d'apparition du Ravageur de givre (base d'Aurvang). */
    public static final RegistryObject<Item> FROST_RAVAGER_SPAWN_EGG = ITEMS.register("frost_ravager_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.FROST_RAVAGER, 0xB0CCE4, 0x3492C4, new Item.Properties()));

    /** Œufs d'apparition du Djinn et de son Esprit (horde des Sables Ardents). */
    public static final RegistryObject<Item> DJINN_SPAWN_EGG = ITEMS.register("djinn_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.DJINN, 0x1E9BA0, 0xE8C040, new Item.Properties()));
    public static final RegistryObject<Item> DJINN_SPIRIT_SPAWN_EGG = ITEMS.register("djinn_spirit_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.DJINN_SPIRIT, 0x5ED8D0, 0xF0D060, new Item.Properties()));
    /** Œufs d'apparition du Scarabée et du Scorpion (horde des Sables Ardents). */
    public static final RegistryObject<Item> SCARAB_SPAWN_EGG = ITEMS.register("scarab_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.SCARAB, 0x1A4F8C, 0xE0B040, new Item.Properties()));
    public static final RegistryObject<Item> SCORPION_SPAWN_EGG = ITEMS.register("scorpion_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.SCORPION, 0xC8924A, 0x7A2A18, new Item.Properties()));
    /** Œufs d'apparition du Chacal maudit et du Colosse de grès (horde des Sables Ardents). */
    public static final RegistryObject<Item> JACKAL_SPAWN_EGG = ITEMS.register("jackal_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.JACKAL, 0x8C6840, 0x2A1E18, new Item.Properties()));
    public static final RegistryObject<Item> SANDSTONE_GOLEM_SPAWN_EGG = ITEMS.register("sandstone_golem_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.SANDSTONE_GOLEM, 0xD8B880, 0x46E0D8, new Item.Properties()));
    /** Œuf d'apparition du Garde royal momifié (horde des Sables Ardents). */
    public static final RegistryObject<Item> ROYAL_GUARD_SPAWN_EGG = ITEMS.register("royal_guard_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.ROYAL_GUARD, 0xE0B040, 0x1A3A78, new Item.Properties()));
    /** Œuf d'apparition du Rootling (horde des Corrompus). */
    public static final RegistryObject<Item> ROOTLING_SPAWN_EGG = ITEMS.register("rootling_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.ROOTLING, 0x4A2E18, 0xFF3CC8, new Item.Properties()));
    /** Œufs d'apparition du Stone Brute (Corrompus) et du Néantide. */
    public static final RegistryObject<Item> STONE_BRUTE_SPAWN_EGG = ITEMS.register("stone_brute_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.STONE_BRUTE, 0x8A7A66, 0xFF46C8, new Item.Properties()));
    public static final RegistryObject<Item> NEANTIDE_SPAWN_EGG = ITEMS.register("neantide_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.NEANTIDE, 0x1A1030, 0xBA5CFF, new Item.Properties()));
    /** 2.0 — Œufs d'apparition des monstres de la Faille. */
    public static final RegistryObject<Item> BRISE_PONT_SPAWN_EGG = ITEMS.register("brise_pont_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.BRISE_PONT, 0x231A33, 0x45F2FF, new Item.Properties()));
    public static final RegistryObject<Item> GEODON_SPAWN_EGG = ITEMS.register("geodon_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.GEODON, 0x1B1428, 0xC37BFF, new Item.Properties()));
    public static final RegistryObject<Item> ANCREUR_SPAWN_EGG = ITEMS.register("ancreur_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.ANCREUR, 0x14101E, 0x3CE6D2, new Item.Properties()));
    public static final RegistryObject<Item> BOLIDE_SPAWN_EGG = ITEMS.register("bolide_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(ModEntities.BOLIDE, 0x2A1626, 0xFF5AB4, new Item.Properties()));

    /** Relique : Anneau d'Ancrage du Néant (immunité à la Lévitation, compatible Curios « bague »). */
    public static final RegistryObject<Item> ANNEAU_ANCRAGE = ITEMS.register("anneau_ancrage",
            com.wavesurvivor.item.AnneauAncrageItem::new);

    // ─── Reliques R1 (hordes) ───
    public static final RegistryObject<Item> AMULETTE_BRASIER = ITEMS.register("amulette_brasier",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique des Terres Brûlées", "Collier",
                    "Le feu reconnaît son maître.", "Immunité au feu et à la lave", "Ne brûle jamais"));
    public static final RegistryObject<Item> CHARME_PHYLACTERE = ITEMS.register("charme_phylactere",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique de la Nécropole", "Charme",
                    "Un fragment d'âme que la mort ne peut ronger.", "Immunité au Wither", "Immunité au Poison"));
    public static final RegistryObject<Item> OEIL_VEILLEUR = ITEMS.register("oeil_veilleur",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique du Néant", "Tête",
                    "Rien ne se cache à l'Œil qui ne dort jamais.", "Immunité à la Cécité et aux Ténèbres",
                    "Révèle les monstres à moins de 16 blocs"));
    public static final RegistryObject<Item> CEINTURE_PLOMB = ITEMS.register("ceinture_plomb",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique des Terres Brûlées", "Ceinture",
                    "Ni charge ni vortex ne te déplaceront.", "Aucun recul (coups, charges, puits, attractions)"));

    // ─── Reliques R2 (combat) ───
    public static final RegistryObject<Item> OS_SACRE = ITEMS.register("os_sacre",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique de la Nécropole", "Charme",
                    "Béni contre ce qui refuse de mourir.", "+{25} % de dégâts contre les morts-vivants"));
    public static final RegistryObject<Item> ECLAT_BRECHE = ITEMS.register("eclat_breche",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique des Terres Brûlées", "Bague",
                    "Une faille se referme mieux de l'intérieur.", "Dégâts ×{1+1} contre les Brèches",
                    "Chaque Brèche détruite te soigne de {4} PV"));
    public static final RegistryObject<Item> MARQUE_CHASSEUR = ITEMS.register("marque_chasseur",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique du Chasseur", "Bracelet",
                    "Ce que tu touches ne peut plus se cacher.", "Tes coups font briller la cible pendant {5} s"));
    public static final RegistryObject<Item> COEUR_ASSOIFFE = ITEMS.register("coeur_assoiffe",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique du Bastion", "Collier",
                    "Chaque victoire te nourrit.", "Chaque monstre tué te soigne de {1} PV"));

    // ─── Reliques R3 (survie) ───
    public static final RegistryObject<Item> TALISMAN_SOUFFLE = ITEMS.register("talisman_souffle",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique légendaire", "Charme",
                    "Pas encore. Pas cette fois.", "Une fois par vague : un coup fatal te laisse à 1 PV",
                    "+ {3} s d'invulnérabilité (hors horde : toutes les 5 min)"));
    public static final RegistryObject<Item> SCEAU_GARDIEN = ITEMS.register("sceau_gardien",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique du Monolithe", "Ceinture",
                    "Tant que tu veilles, la pierre tient.", "À moins de 8 blocs du Monolithe : il subit −{30} % de dégâts"));
    public static final RegistryObject<Item> BANNIERE_RALLIEMENT = ITEMS.register("banniere_ralliement",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique de l'équipe", "Dos",
                    "Ensemble, jusqu'à la dernière vague.", "Joueurs à moins de 8 blocs (toi compris) : +{2} armure",
                    "Régénération I pendant {5} s, toutes les 10 s"));

    // ─── Reliques R4 (économie) ───
    public static final RegistryObject<Item> ANNEAU_PROSPECTEUR = ITEMS.register("anneau_prospecteur",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique du Prospecteur", "Bague",
                    "La roche s'ouvre à qui sait l'écouter.", "Gisements : chaque coup de pioche compte ×{1+1}",
                    "+{50} % de butin à la destruction d'un gisement"));
    public static final RegistryObject<Item> CLE_GARDIEN = ITEMS.register("cle_gardien",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique légendaire", "Charme",
                    "Chaque serrure finit par céder.", "Pendant une horde : {10} % de chance qu'un monstre tué",
                    "lâche une clé de Reliquaire"));
    public static final RegistryObject<Item> LANGUE_ARGENT = ITEMS.register("langue_argent",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique du Marchand", "Collier",
                    "Chaque prix est une proposition.", "−{25} % sur les prix des marchands de la horde"));

    // ─── Reliques 1.5 (familles : Rempart, Traque, Abîme, Éléments, Fortune) ───
    public static final RegistryObject<Item> PIERRE_FONDATION = ITEMS.register("pierre_fondation",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique du Rempart", "Ceinture",
                    "Ce qui est bâti avec soin ne cède pas.", "Kingdom : constructions et défenses +{15} % de PV",
                    "Réparations des défenses −{25} %"));
    public static final RegistryObject<Item> CROC_ALPHA = ITEMS.register("croc_alpha",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique de la Traque", "Collier",
                    "Le chef de meute tombe toujours le premier.", "+{30} % de dégâts aux élites, champions, gardiens et boss"));
    public static final RegistryObject<Item> PRISME_CATALYSEUR = ITEMS.register("prisme_catalyseur",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique de l'Abîme", "Tête",
                    "La lumière révèle ce que l'abîme cache.", "Dégâts ×{1+1} aux Catalyseurs",
                    "Une colonne de lumière révèle chaque Catalyseur"));
    public static final RegistryObject<Item> FRAGMENT_PORTE = ITEMS.register("fragment_porte",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique de l'Abîme", "Bracelet",
                    "Un éclat arraché à sa propre Porte.", "+{25} % de dégâts aux Portes"));
    public static final RegistryObject<Item> CRISTAL_GIVRE = ITEMS.register("cristal_givre",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique des Éléments", "Bague",
                    "Le froid ne mord pas celui qui le porte.", "Immunité à la Lenteur et au gel"));
    public static final RegistryObject<Item> VOILE_DESERT = ITEMS.register("voile_desert",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique des Éléments", "Tête",
                    "Le sable glisse sur celui qui sait le lire.", "Immunité à la tempête de sable et aux sables mouvants",
                    "+{6} % de vitesse, +{14} % de plus sur le sable"));
    public static final RegistryObject<Item> BOURSE_COLPORTEUR = ITEMS.register("bourse_colporteur",
            () -> new com.wavesurvivor.item.RelicItem(net.minecraft.world.item.Rarity.EPIC, "Relique de la Fortune", "Ceinture",
                    "Une pièce de plus, toujours.", "+{15} % de monnaie lâchée par tes victimes",
                    "Marchands : chaque offre épuisée se recharge d'un achat"));

    // ─── Reliques légendaires 1.5 (fusions de la Forge) ───
    private static RegistryObject<Item> legendary(String id, String slot, String quote, String... effects) {
        return ITEMS.register(id, () -> new com.wavesurvivor.item.LegendaryRelicItem("Relique légendaire", slot, quote, effects));
    }

    public static final RegistryObject<Item> CLE_VOUTE = legendary("cle_voute", "Ceinture",
            "La pierre qui tient toutes les autres.", "Effets du Sceau du Gardien et de la Pierre de Fondation (niv. {P})",
            "Unique : le Sceau protège le Monolithe où que tu sois");
    public static final RegistryObject<Item> ETENDARD_BASTION = legendary("etendard_bastion", "Dos",
            "Tant qu'il flotte, personne ne recule.", "Effets du Sceau du Gardien et de la Bannière de Ralliement (niv. {P})",
            "Unique : aura de la Bannière à {16} blocs, avec Résistance I");
    public static final RegistryObject<Item> TROPHEE_VENEUR = legendary("trophee_veneur", "Collier",
            "La proie désignée n'a plus nulle part où fuir.", "Effets de la Marque du Chasseur et du Croc de l'Alpha (niv. {P})",
            "Unique : tes cibles marquées subissent +{20} % de toute l'équipe");
    public static final RegistryObject<Item> CALICE_SANG = legendary("calice_sang", "Charme",
            "Chaque victoire remplit la coupe.", "Effets de l'Os Sacré et du Cœur Assoiffé (niv. {P})",
            "Unique : +{2} PV par kill, le surplus devient de l'Absorption ({8} max)");
    public static final RegistryObject<Item> OEIL_FAILLE = legendary("oeil_faille", "Tête",
            "Ce qu'il voit, l'équipe le voit.", "Effets de l'Éclat de Brèche et du Prisme du Catalyseur (niv. {P})",
            "Unique : Catalyseurs révélés à toute l'équipe");
    public static final RegistryObject<Item> CLE_PORTES = legendary("cle_portes", "Bracelet",
            "Chaque serrure de l'Abîme a sa clé.", "Effets du Prisme du Catalyseur et du Fragment de Porte (niv. {P})",
            "Unique : un Catalyseur détruit arrache {10} % de PV à la Porte la plus proche");
    public static final RegistryObject<Item> EGIDE_FLEAUX = legendary("egide_fleaux", "Collier",
            "Aucun fléau ne franchit ce bouclier.", "Effets de l'Amulette du Brasier et du Charme de Phylactère (niv. {P})",
            "Unique : immunité à la Faiblesse et à la Nausée");
    public static final RegistryObject<Item> COEUR_SAISONS = legendary("coeur_saisons", "Charme",
            "Le feu de l'été, la morsure de l'hiver.", "Effets de l'Amulette du Brasier et du Cristal de Givre (niv. {P})",
            "Unique : tes coups brûlent et gèlent en alternance");
    public static final RegistryObject<Item> ANCRE_COLOSSE = legendary("ancre_colosse", "Ceinture",
            "Rien ne déplace le colosse.", "Effets de l'Anneau d'Ancrage et de la Ceinture de Plomb (niv. {P})",
            "Unique : aucun dégât de chute");
    public static final RegistryObject<Item> REGARD_VEILLEUR = legendary("regard_veilleur", "Tête",
            "Il a vu la mort et l'a regardée en face.", "Effets de l'Œil du Veilleur et du Talisman du Dernier Souffle (niv. {P})",
            "Unique : sauvé de la mort → {5} s d'invulnérabilité et monstres révélés à {32} blocs");
    public static final RegistryObject<Item> SCEAU_MARCHAND_ROI = legendary("sceau_marchand_roi", "Bague",
            "Le roi ne paie jamais deux fois.", "Effets de la Langue d'Argent et de la Bourse du Colporteur (niv. {P})",
            "Unique : {20} % de chance qu'un achat chez un marchand soit remboursé");
    public static final RegistryObject<Item> TROUSSEAU_PILLEUR = legendary("trousseau_pilleur", "Charme",
            "Une clé pour chaque trésor.", "Effets de la Clé du Gardien et de l'Anneau du Prospecteur (niv. {P})",
            "Unique : un gisement détruit lâche une clé de Reliquaire ({25} %)");

    // ─── 2.0 — Famille « Faille » (Coffre du Titan uniquement) : effets dans RiftRelics ───
    public static final RegistryObject<Item> DE_FAILLE = ITEMS.register("de_faille",
            () -> new com.wavesurvivor.item.RiftRelicItem("de_faille", "Charme"));
    public static final RegistryObject<Item> SCEAU_TITAN = ITEMS.register("sceau_titan",
            () -> new com.wavesurvivor.item.RiftRelicItem("sceau_titan", "Charme"));
    public static final RegistryObject<Item> TROPHEE_TITAN = ITEMS.register("trophee_titan",
            () -> new com.wavesurvivor.item.RiftRelicItem("trophee_titan", "Charme"));
    public static final RegistryObject<Item> COEUR_TITAN = ITEMS.register("coeur_titan",
            () -> new com.wavesurvivor.item.RiftRelicItem("coeur_titan", "Dos"));
    /** 2.0 — Légendaires de la Faille (fusion à la Forge) : Destin de la Faille (Dé + Sceau), Couronne du Titan (Trophée + Cœur). */
    public static final RegistryObject<Item> DESTIN_FAILLE = ITEMS.register("destin_faille",
            () -> new com.wavesurvivor.item.RiftLegendaryItem("Charme ou Bague", "relic.destin_faille.quote",
                    "relic.destin_faille.parents", "relic.destin_faille.unique"));
    public static final RegistryObject<Item> COURONNE_TITAN = ITEMS.register("couronne_titan",
            () -> new com.wavesurvivor.item.RiftLegendaryItem("Tête", "relic.couronne_titan.quote",
                    "relic.couronne_titan.parents", "relic.couronne_titan.unique", "relic.couronne_titan.giant"));
    /** 2.0 — Poussière de Faille (Coffre du Titan) : 48 → 1 Éclat de Faille à la Forge. */
    public static final RegistryObject<Item> POUSSIERE_FAILLE = ITEMS.register("poussiere_faille",
            () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)) {
                @Override
                public void appendHoverText(ItemStack st, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level lvl,
                                            java.util.List<Component> tip, net.minecraft.world.item.TooltipFlag flag) {
                    tip.add(Component.literal(com.wavesurvivor.i18n.WSLang.t("item.poussiere_faille.tip")).withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            });

    /**
     * Onglets créatifs (2.2) : « Wave Survivor » (autels, objets, consommables, équipement, clés et coffres), « Monstres » (œufs),
     * « Reliques » (toutes les reliques + Reliquaire scellé), « Construction & Kingdom » (défenses, remparts, pièges, engins, blocs
     * décoratifs et utilitaires).
     */
    public static final RegistryObject<CreativeModeTab> WAVE_SURVIVOR_TAB = TABS.register("wave_survivor",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.wavesurvivor"))
                    .icon(() -> new ItemStack(ALTAR_RUNIC_ITEM.get()))
                    .displayItems((params, output) -> {
                        output.accept(ALTAR_RUNIC_ITEM.get());
                        output.accept(RENAISSANCE_ALTAR_ITEM.get());
                        output.accept(POUSSIERE_FAILLE.get());
                        output.accept(SURVIVOR_NOTEBOOK.get());
                        output.accept(KEY_POUCH.get());
                        output.accept(com.wavesurvivor.horde.roulette.SealedKey.create(1));
                        output.accept(VESTIGE_COMPASS.get());
                        output.accept(GRACE_SHARD.get());
                        output.accept(GRACE_FRAGMENT.get());
                        output.accept(GRACE_HEART.get());
                        output.accept(TAINT_SHARD.get());
                        output.accept(TAINT_FRAGMENT.get());
                        output.accept(TAINT_HEART.get());
                        output.accept(GOURDE_FRAICHE.get());
                        output.accept(FIOLE_MIRAGE.get());
                        output.accept(TABLETTE_RECONNAISSANCE.get());
                        output.accept(BLESSED_BREAD.get());
                        output.accept(SANCTIFIED_APPLE.get());
                        output.accept(CELESTIAL_MEAD.get());
                        output.accept(TAINTED_MEAT.get());
                        output.accept(VOID_FRUIT.get());
                        output.accept(BLACK_WINE.get());
                        output.accept(RAW_HEART.get());
                        output.accept(GRACE_FEAST_ITEM.get());
                        output.accept(DAWN_BLADE.get());
                        output.accept(BLESSED_ARROW.get());
                        output.accept(GRACE_TOTEM.get());
                        output.accept(TAINT_SCYTHE.get());
                        output.accept(TAINTED_ARROW.get());
                        output.accept(TAINT_TOTEM.get());
                        output.accept(SERAPH_HELMET.get());
                        output.accept(SERAPH_CHESTPLATE.get());
                        output.accept(SERAPH_LEGGINGS.get());
                        output.accept(SERAPH_BOOTS.get());
                        output.accept(FALLEN_SERAPH_HELMET.get());
                        output.accept(FALLEN_SERAPH_CHESTPLATE.get());
                        output.accept(FALLEN_SERAPH_LEGGINGS.get());
                        output.accept(FALLEN_SERAPH_BOOTS.get());
                        output.accept(RIFT_HELMET.get());
                        output.accept(RIFT_CHESTPLATE.get());
                        output.accept(RIFT_LEGGINGS.get());
                        output.accept(RIFT_BOOTS.get());
                        output.accept(KINGDOM_COMPASS.get());
                        output.accept(CHALLENGE_LETTER.get());
                        output.accept(HEARTH_CORE_ITEM.get());
                        output.accept(RIFT_SHARD.get());
                        output.accept(FIOLE_NEANT.get());
                        output.accept(ELIXIR_RESISTANCE.get());
                        output.accept(ELIXIR_FORCE.get());
                        output.accept(PIERRE_RAPPEL.get());
                        output.accept(KIT_PONT.get());
                        output.accept(KIT_ENGIN.get());
                        output.accept(LANTERNE_VIGIE.get());
                        output.accept(RELANCE_BENEDICTION.get());
                        output.accept(CONQUEST_ANKH.get());
                        output.accept(CONQUEST_VIAL.get());
                        output.accept(CONQUEST_RALLY_BANNER.get());
                        output.accept(CRUSADER_STANDARD.get());
                        output.accept(HERALD_HORN.get());
                        for (var it : List.of(WHETSTONE, EXPLOSIVE_ARROW, MANA_CRYSTAL, RUNIC_INK, SMOKE_BOMB, ACID_GRENADE, TRANSFUSION_VIAL,
                                CAMPAIGN_RATION, REPAIR_KIT, HOLY_OIL, WAR_SCORE, LOOT_COMPASS, DEPTHS_COMPASS, LOCKPICK)) output.accept(it.get());   // 2.2 : consommables
                        output.accept(NEMESIS_TROPHY.get());
                        output.accept(NEMESIS_SCRAP.get());
                        output.accept(CONQUEST_SEAL.get());
                        output.accept(CONQUEST_BREACH_CHARGE.get());
                        output.accept(CONQUEST_GUARDIAN_KEY.get());
                        output.accept(BANDAGE.get());

                        // Une clé + un coffre par config de roulette chest (triés par nom)
                        List<RouletteChestConfig> configs = new ArrayList<>();
                        try {
                            for (String k : RouletteChestRegistry.allKeys()) {
                                RouletteChestConfig c = RouletteChestRegistry.get(k);
                                if (c != null) configs.add(c);
                            }
                        } catch (Exception ignored) {}
                        configs.sort((a, b) -> String.valueOf(a.chestName()).compareToIgnoreCase(String.valueOf(b.chestName())));

                        Set<String> seen = new HashSet<>(); // l'onglet refuse deux stacks identiques
                        if (configs.isEmpty()) {
                            output.accept(ROULETTE_KEY.get()); // aucune config chargée : clé vierge
                        }
                        for (RouletteChestConfig c : configs) {
                            ItemStack key = RouletteChestManager.createKeyItem(c);
                            if (seen.add("k|" + key.getTag())) output.accept(key);
                        }
                        for (RouletteChestConfig c : configs) {
                            ItemStack chest = RouletteChestManager.createChestItem(c);
                            if (!chest.isEmpty() && seen.add("c|" + chest.getItem() + "|" + chest.getTag())) output.accept(chest);
                        }
                    })
                    .build());


    public static final RegistryObject<CreativeModeTab> MONSTERS_TAB = TABS.register("wave_survivor_monsters",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.wavesurvivor.monsters"))
                    .icon(() -> new ItemStack(FROST_GOLEM_SPAWN_EGG.get()))
                    .withTabsBefore(WAVE_SURVIVOR_TAB.getKey())
                    .displayItems((params, output) -> {
                        output.accept(DIABLOTIN_SPAWN_EGG.get());
                        output.accept(FROST_GOLEM_SPAWN_EGG.get());
                        output.accept(SNOW_SORCERER_SPAWN_EGG.get());
                        output.accept(FROST_RAVAGER_SPAWN_EGG.get());
                        output.accept(DJINN_SPAWN_EGG.get());
                        output.accept(DJINN_SPIRIT_SPAWN_EGG.get());
                        output.accept(SCARAB_SPAWN_EGG.get());
                        output.accept(SCORPION_SPAWN_EGG.get());
                        output.accept(JACKAL_SPAWN_EGG.get());
                        output.accept(SANDSTONE_GOLEM_SPAWN_EGG.get());
                        output.accept(ROYAL_GUARD_SPAWN_EGG.get());
                        output.accept(ROOTLING_SPAWN_EGG.get());
                        output.accept(STONE_BRUTE_SPAWN_EGG.get());
                        output.accept(NEANTIDE_SPAWN_EGG.get());
                        output.accept(GEODON_SPAWN_EGG.get());
                        output.accept(BRISE_PONT_SPAWN_EGG.get());
                        output.accept(ANCREUR_SPAWN_EGG.get());
                        output.accept(BOLIDE_SPAWN_EGG.get());
                        output.accept(ECLAT_NEANT_SPAWN_EGG.get());
                    })
                    .build());

    public static final RegistryObject<CreativeModeTab> RELICS_TAB = TABS.register("wave_survivor_relics",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.wavesurvivor.relics"))
                    .icon(() -> new ItemStack(COURONNE_TITAN.get()))
                    .withTabsBefore(MONSTERS_TAB.getKey())
                    .displayItems((params, output) -> {
                        output.accept(ANNEAU_ANCRAGE.get());
                        output.accept(AMULETTE_BRASIER.get());
                        output.accept(CHARME_PHYLACTERE.get());
                        output.accept(OEIL_VEILLEUR.get());
                        output.accept(CEINTURE_PLOMB.get());
                        output.accept(OS_SACRE.get());
                        output.accept(ECLAT_BRECHE.get());
                        output.accept(MARQUE_CHASSEUR.get());
                        output.accept(COEUR_ASSOIFFE.get());
                        output.accept(TALISMAN_SOUFFLE.get());
                        output.accept(SCEAU_GARDIEN.get());
                        output.accept(BANNIERE_RALLIEMENT.get());
                        output.accept(ANNEAU_PROSPECTEUR.get());
                        output.accept(CLE_GARDIEN.get());
                        output.accept(LANGUE_ARGENT.get());
                        output.accept(PIERRE_FONDATION.get());
                        output.accept(CROC_ALPHA.get());
                        output.accept(PRISME_CATALYSEUR.get());
                        output.accept(FRAGMENT_PORTE.get());
                        output.accept(CRISTAL_GIVRE.get());
                        output.accept(VOILE_DESERT.get());
                        output.accept(BOURSE_COLPORTEUR.get());
                        output.accept(CLE_VOUTE.get());
                        output.accept(ETENDARD_BASTION.get());
                        output.accept(TROPHEE_VENEUR.get());
                        output.accept(CALICE_SANG.get());
                        output.accept(OEIL_FAILLE.get());
                        output.accept(CLE_PORTES.get());
                        output.accept(EGIDE_FLEAUX.get());
                        output.accept(COEUR_SAISONS.get());
                        output.accept(ANCRE_COLOSSE.get());
                        output.accept(REGARD_VEILLEUR.get());
                        output.accept(SCEAU_MARCHAND_ROI.get());
                        output.accept(TROUSSEAU_PILLEUR.get());
                        output.accept(DE_FAILLE.get());
                        output.accept(SCEAU_TITAN.get());
                        output.accept(TROPHEE_TITAN.get());
                        output.accept(COEUR_TITAN.get());
                        output.accept(DESTIN_FAILLE.get());
                        output.accept(COURONNE_TITAN.get());
                        output.accept(RELIQUAIRE_SCELLE.get());
                        output.accept(FUSION_CATALYST.get());
                    })
                    .build());

    public static final RegistryObject<CreativeModeTab> BUILDING_TAB = TABS.register("wave_survivor_building",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.wavesurvivor.building"))
                    .icon(() -> new ItemStack(KINGDOM_ARCHER_TOWER_ITEM.get()))
                    .withTabsBefore(RELICS_TAB.getKey())
                    .displayItems((params, output) -> {
                        output.accept(KINGDOM_ARCHER_TOWER_ITEM.get());
                        output.accept(KINGDOM_MAGE_TOWER_ITEM.get());
                        output.accept(KINGDOM_REPAIR_SHRINE_ITEM.get());
                        output.accept(KINGDOM_BARRACKS_ITEM.get());
                        output.accept(KINGDOM_COLLECTOR_ITEM.get());
                        output.accept(KINGDOM_WORKSHOP_ITEM.get());
                        output.accept(KINGDOM_BALLISTA_ITEM.get());
                        output.accept(KINGDOM_MORTAR_ITEM.get());
                        output.accept(KINGDOM_FLAME_ITEM.get());
                        output.accept(KINGDOM_WATCHTOWER_ITEM.get());
                        output.accept(KINGDOM_ARCANE_ITEM.get());
                        output.accept(KINGDOM_INFIRMARY_ITEM.get());
                        output.accept(KINGDOM_ALARM_BELL_ITEM.get());
                        output.accept(KINGDOM_GARRISON_BANNER_ITEM.get());
                        output.accept(KINGDOM_SAWMILL_ITEM.get());
                        output.accept(KINGDOM_QUARRY_ITEM.get());
                        output.accept(KINGDOM_MINE_ITEM.get());
                        output.accept(KINGDOM_WAREHOUSE_ITEM.get());
                        output.accept(KINGDOM_MARKET_ITEM.get());
                        output.accept(KINGDOM_RECALL_BEACON_ITEM.get());
                        output.accept(KINGDOM_BLESSING_ALTAR_ITEM.get());
                        output.accept(KINGDOM_PORTCULLIS_ITEM.get());
                        output.accept(KINGDOM_STAKES_ITEM.get());
                        output.accept(OFFERING_BRAZIER_ITEM.get());
                        output.accept(SERAPH_SHRINE_ITEM.get());
                        output.accept(FUSION_ASTROLABE_ITEM.get());
                        output.accept(CONQUEST_LAUNCHER_ITEM.get());
                        for (RegistryObject<Item> d : com.wavesurvivor.craft.CraftDecor.ITEMS) output.accept(d.get());
                        output.accept(GRACE_LANTERN_ITEM.get());
                        output.accept(HOLY_FOUNTAIN_ITEM.get());
                        output.accept(VOTIVE_CANDLE_ITEM.get());
                        output.accept(BAIT_TOTEM_ITEM.get());
                        output.accept(PROFANE_OBELISK_ITEM.get());
                        output.accept(BLOOD_ALTAR_ITEM.get());
                        output.accept(RELIQUARY_SEAL_ITEM.get());
                        output.accept(SIEGE_CATAPULT_ITEM.get());
                        output.accept(SIEGE_BALLISTA_ITEM.get());
                        output.accept(KINGDOM_RAMPART_ITEM.get());
                        output.accept(KINGDOM_GATE_ITEM.get());
                        output.accept(KINGDOM_TRAP_SPIKES_ITEM.get());
                        output.accept(KINGDOM_TRAP_FIRE_ITEM.get());
                        output.accept(KINGDOM_TRAP_FROST_ITEM.get());
                        output.accept(KINGDOM_TRAP_EXPLOSIVE_ITEM.get());
                        output.accept(KINGDOM_TRAP_SNARE_ITEM.get());
                    })
                    .build());

    public static void register(IEventBus eventBus) {
        com.wavesurvivor.craft.CraftDecor.init();
        ITEMS.register(eventBus);
        TABS.register(eventBus);
    }
}
