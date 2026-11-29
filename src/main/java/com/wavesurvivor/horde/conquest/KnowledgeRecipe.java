package com.wavesurvivor.horde.conquest;

import com.google.gson.JsonObject;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 2.2 — SAVOIR-FAIRE DES ÉTENDARDS : recette d'établi (sans forme) réservée à un étendard à partir d'un niveau, et seulement pendant
 * une Conquête avec cet étendard porté. Les recettes normales des mêmes objets restent actives : c'est un moyen de plus de les obtenir.
 * Fichiers : {@code data/wavesurvivor/recipes/knowledge/*.json}, type {@code wavesurvivor:knowledge} = recette « shapeless » +
 * {@code "banner"} (warrior, archer, mage, raider, crusader, alchemist, veteran) + {@code "level"}.
 *
 * Forge ne dit pas quel joueur fabrique pendant la vérification de la recette : on retient, pour chaque grille d'établi ouverte
 * (et la grille 2 × 2 de l'inventaire), à quel joueur elle appartient.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public class KnowledgeRecipe extends ShapelessRecipe {

    public final ConquestBanner banner;
    public final int level;

    public KnowledgeRecipe(ResourceLocation id, String group, CraftingBookCategory cat, ItemStack result, NonNullList<Ingredient> ings,
                           ConquestBanner banner, int level) {
        super(id, group, cat, result, ings);
        this.banner = banner;
        this.level = level;
    }

    // ─── Qui fabrique ? ───

    private static final Map<Container, UUID> OWNER = new WeakHashMap<>();

    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open e) {
        for (Slot s : e.getContainer().slots) if (s.container instanceof CraftingContainer c) OWNER.put(c, e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof Player p)) return;
        for (Slot s : p.inventoryMenu.slots) if (s.container instanceof CraftingContainer c) OWNER.put(c, p.getUUID());
    }

    @Override
    public boolean matches(CraftingContainer c, Level lvl) {
        if (lvl.isClientSide || !super.matches(c, lvl)) return false;
        UUID id = OWNER.get(c);
        if (id == null || lvl.getServer() == null) return false;
        ServerPlayer p = lvl.getServer().getPlayerList().getPlayer(id);
        return p != null && ConquestStandards.knows(p, banner, level);
    }

    @Override
    public RecipeSerializer<?> getSerializer() { return com.wavesurvivor.registry.ModRecipes.KNOWLEDGE.get(); }

    /** Résultat (sans contexte de registre : la recette ne dépend que de ses objets). */
    public ItemStack result() { return getResultItem(RegistryAccess.EMPTY); }

    // ─── Lecture des fichiers ───

    public static class Serializer implements RecipeSerializer<KnowledgeRecipe> {
        @Override
        public KnowledgeRecipe fromJson(ResourceLocation id, JsonObject json) {
            ShapelessRecipe base = RecipeSerializer.SHAPELESS_RECIPE.fromJson(id, json);
            ConquestBanner b = ConquestBanner.byId(json.has("banner") ? json.get("banner").getAsString() : "warrior");
            int lv = json.has("level") ? json.get("level").getAsInt() : 1;
            return new KnowledgeRecipe(id, base.getGroup(), base.category(), base.getResultItem(RegistryAccess.EMPTY), base.getIngredients(), b, lv);
        }

        @Override
        public KnowledgeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            ShapelessRecipe base = RecipeSerializer.SHAPELESS_RECIPE.fromNetwork(id, buf);
            ConquestBanner b = ConquestBanner.byId(buf.readUtf(32));
            int lv = buf.readVarInt();
            return new KnowledgeRecipe(id, base.getGroup(), base.category(), base.getResultItem(RegistryAccess.EMPTY), base.getIngredients(), b, lv);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, KnowledgeRecipe r) {
            RecipeSerializer.SHAPELESS_RECIPE.toNetwork(buf, r);
            buf.writeUtf(r.banner.id, 32);
            buf.writeVarInt(r.level);
        }
    }
}
