package com.wavesurvivor.registry;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 2.2 — Recettes sur mesure du mod (fusion des élixirs). */
public final class ModRecipes {

    private ModRecipes() {}

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, WaveSurvivorMod.MODID);

    public static final RegistryObject<RecipeSerializer<com.wavesurvivor.item.ElixirRecipe>> ELIXIR_COMBINE =
            SERIALIZERS.register("elixir_combine", () -> new SimpleCraftingRecipeSerializer<>(com.wavesurvivor.item.ElixirRecipe::new));

    /** 2.2 — Savoir-faire des étendards de la Conquête. */
    public static final RegistryObject<RecipeSerializer<com.wavesurvivor.horde.conquest.KnowledgeRecipe>> KNOWLEDGE =
            SERIALIZERS.register("knowledge", com.wavesurvivor.horde.conquest.KnowledgeRecipe.Serializer::new);

    /** 2.3 — Lettre de défi (exige une vraie bannière d'illager). */
    public static final RegistryObject<RecipeSerializer<com.wavesurvivor.horde.threat.ChallengeLetterRecipe>> CHALLENGE_LETTER =
            SERIALIZERS.register("challenge_letter", com.wavesurvivor.horde.threat.ChallengeLetterRecipe.Serializer::new);

    public static void register(IEventBus bus) { SERIALIZERS.register(bus); }
}
