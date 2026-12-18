package com.wavesurvivor.horde.threat;

import com.google.gson.JsonObject;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.level.Level;

/**
 * 2.3 — Recette de la Lettre de défi : recette sans forme ordinaire, mais la bannière blanche doit être une vraie
 * BANNIÈRE D'ILLAGER (même objet et mêmes données que celle des capitaines). Type {@code wavesurvivor:challenge_letter}.
 */
public class ChallengeLetterRecipe extends ShapelessRecipe {

    public ChallengeLetterRecipe(ResourceLocation id, String group, CraftingBookCategory cat, ItemStack result, NonNullList<Ingredient> ings) {
        super(id, group, cat, result, ings);
    }

    @Override
    public boolean matches(CraftingContainer c, Level lvl) {
        if (!super.matches(c, lvl)) return false;
        ItemStack banner = Raid.getLeaderBannerInstance();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.is(banner.getItem()) && !ItemStack.isSameItemSameTags(s, banner)) return false;
        }
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() { return com.wavesurvivor.registry.ModRecipes.CHALLENGE_LETTER.get(); }

    public static class Serializer implements RecipeSerializer<ChallengeLetterRecipe> {
        @Override
        public ChallengeLetterRecipe fromJson(ResourceLocation id, JsonObject json) {
            ShapelessRecipe b = RecipeSerializer.SHAPELESS_RECIPE.fromJson(id, json);
            return new ChallengeLetterRecipe(id, b.getGroup(), b.category(), b.getResultItem(RegistryAccess.EMPTY), b.getIngredients());
        }

        @Override
        public ChallengeLetterRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            ShapelessRecipe b = RecipeSerializer.SHAPELESS_RECIPE.fromNetwork(id, buf);
            return new ChallengeLetterRecipe(id, b.getGroup(), b.category(), b.getResultItem(RegistryAccess.EMPTY), b.getIngredients());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ChallengeLetterRecipe r) {
            RecipeSerializer.SHAPELESS_RECIPE.toNetwork(buf, r);
        }
    }
}
