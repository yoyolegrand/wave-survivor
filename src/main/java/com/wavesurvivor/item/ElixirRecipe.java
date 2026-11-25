package com.wavesurvivor.item;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 2.2 — Fusion des ÉLIXIRS (résistance, force) à l'établi : deux élixirs identiques, de même niveau et pleins (3 charges) →
 * un élixir du niveau suivant (II puis III au plus), 3 charges. Niveau II : effet II pendant 4 min ; niveau III : effet III, 6 min.
 */
public class ElixirRecipe extends CustomRecipe {

    public ElixirRecipe(ResourceLocation id, CraftingBookCategory cat) { super(id, cat); }

    /** Les deux élixirs de la grille (ou null si la grille ne convient pas). */
    private static ItemStack[] pair(CraftingContainer inv) {
        ItemStack a = ItemStack.EMPTY, b = ItemStack.EMPTY;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            if (!VoidMerchantItem.isElixir(st)) return null;
            if (a.isEmpty()) a = st;
            else if (b.isEmpty()) b = st;
            else return null;
        }
        if (a.isEmpty() || b.isEmpty() || a.getItem() != b.getItem()) return null;
        int la = VoidMerchantItem.level(a), lb = VoidMerchantItem.level(b);
        if (la != lb || la >= VoidMerchantItem.MAX_LEVEL) return null;
        if (VoidMerchantItem.charges(a) < VoidMerchantItem.MAX_CHARGES || VoidMerchantItem.charges(b) < VoidMerchantItem.MAX_CHARGES) return null;
        return new ItemStack[]{a, b};
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) { return pair(inv) != null; }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        ItemStack[] p = pair(inv);
        if (p == null) return ItemStack.EMPTY;
        ItemStack out = new ItemStack(p[0].getItem());
        VoidMerchantItem.setLevel(out, VoidMerchantItem.level(p[0]) + 1);
        return out;   // charges pleines (absentes = 3)
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) { return w * h >= 2; }

    @Override
    public RecipeSerializer<?> getSerializer() { return com.wavesurvivor.registry.ModRecipes.ELIXIR_COMBINE.get(); }
}
