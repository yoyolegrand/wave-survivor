package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.4 — BOUSSOLE DES PROFONDEURS : l'aiguille mène à l'entrée des lieux cachés dans la montagne de la forteresse en cours, le Repaire
 * (tant que son gardien n'est pas vaincu) et la grotte secrète (tant que personne n'y est entré). Elle ne s'use pas.
 * À l'arrivée dans une forteresse qui cache quelque chose, elle s'éveille et dit quoi. Clic droit : distance et hauteur.
 * Accroupi + clic droit : passe d'un lieu à l'autre. Sans rien à trouver, l'aiguille tourne au hasard.
 * Un nouveau lieu s'ajoute dans {@link #places()} avec ses textes {@code conquest.depths.<sorte>.at|below|above} et {@code conquest.depths.wake.<sortes réunies par _>}.
 */
public class DepthsCompassItem extends Item {

    private static final String T_KIND = "ws_depths_kind", T_X = "ws_depths_x", T_Y = "ws_depths_y", T_Z = "ws_depths_z", T_TOLD = "ws_depths_told";

    /** Un lieu caché : sa sorte et son entrée. */
    private record Place(String kind, BlockPos pos) { }

    public DepthsCompassItem() { super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)); }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        for (String line : WSLang.t("conquest.depths.tip").split("\n")) tip.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
    }

    /** Lieux encore à trouver dans la forteresse en cours. */
    private static List<Place> places() {
        List<Place> out = new ArrayList<>();
        BlockPos lair = ConquestLair.toFind(), cave = ConquestCave.toFind(), crypt = ConquestCrypt.toFind();
        if (lair != null) out.add(new Place("lair", lair));
        if (cave != null) out.add(new Place("cave", cave));
        if (crypt != null) out.add(new Place("crypt", crypt));
        return out;
    }

    private static Place aimed(ItemStack st, List<Place> all) {
        if (st.hasTag()) for (Place t : all) if (t.kind.equals(st.getTag().getString(T_KIND))) return t;
        return null;
    }

    private static void aim(ItemStack st, @Nullable Place t) {
        if (t == null) {
            if (!st.hasTag() || !st.getTag().contains(T_KIND)) return;
            for (String k : new String[]{T_KIND, T_X, T_Y, T_Z}) st.removeTagKey(k);
            return;
        }
        CompoundTag tag = st.getOrCreateTag();
        if (t.kind.equals(tag.getString(T_KIND)) && target(tag).equals(t.pos)) return;   // rien de neuf : pas de renvoi au client
        tag.putString(T_KIND, t.kind);
        tag.putInt(T_X, t.pos.getX());
        tag.putInt(T_Y, t.pos.getY());
        tag.putInt(T_Z, t.pos.getZ());
    }

    private static BlockPos target(CompoundTag tag) { return new BlockPos(tag.getInt(T_X), tag.getInt(T_Y), tag.getInt(T_Z)); }

    /** Cible de l'aiguille (client), ou null : l'aiguille tourne au hasard. */
    @Nullable
    public static GlobalPos needle(ItemStack st) {
        return st.hasTag() && st.getTag().contains(T_KIND) ? GlobalPos.of(ConquestManager.DIM, target(st.getTag())) : null;
    }

    /** Garde la cible choisie tant qu'elle existe, sinon vise le lieu le plus proche. */
    private static List<Place> refresh(ItemStack st, ServerPlayer p) {
        List<Place> all = ConquestManager.inDim(p) ? places() : List.of();
        Place t = aimed(st, all);
        if (t == null) for (Place q : all) if (t == null || q.pos.distSqr(p.blockPosition()) < t.pos.distSqr(p.blockPosition())) t = q;
        aim(st, t);
        return all;
    }

    @Override
    public void inventoryTick(ItemStack st, Level level, Entity e, int slot, boolean selected) {
        if (level.isClientSide || level.getGameTime() % 10 != 0 || !(e instanceof ServerPlayer p)) return;
        List<Place> all = refresh(st, p);
        ConquestFortress f = ConquestRun.fortress();
        if (all.isEmpty() || f == null || st.getOrCreateTag().getLong(T_TOLD) == f.origin.asLong()) return;
        // Première fois dans cette forteresse : la boussole s'éveille et dit ce qui s'y cache
        st.getOrCreateTag().putLong(T_TOLD, f.origin.asLong());
        p.sendSystemMessage(WSLang.c("conquest.depths.wake." + String.join("_", all.stream().map(Place::kind).toList())));
        level.playSound(null, p.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1f, 0.7f);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (level.isClientSide || !(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
        List<Place> all = refresh(st, p);
        Place t = aimed(st, all);
        if (t == null) {
            p.displayClientMessage(WSLang.c(ConquestManager.inDim(p) ? "conquest.depths.none" : "conquest.depths.outside"), true);
            return InteractionResultHolder.success(st);
        }
        if (p.isShiftKeyDown() && all.size() > 1) {
            t = all.get((all.indexOf(t) + 1) % all.size());
            aim(st, t);
            level.playSound(null, p.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1f, 1.2f);
        }
        int d = (int) Math.round(Math.sqrt(t.pos.distSqr(p.blockPosition()))), dy = t.pos.getY() - p.blockPosition().getY();
        p.displayClientMessage(WSLang.c("conquest.depths." + t.kind + (dy < -3 ? ".below" : dy > 3 ? ".above" : ".at"), d), true);
        return InteractionResultHolder.success(st);
    }

    /** L'objet ne « saute » pas dans la main quand sa cible change. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) { return slotChanged || !old.is(now.getItem()); }
}
