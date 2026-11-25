package com.wavesurvivor.fusion;

import com.wavesurvivor.horde.renaissance.RenaissanceStore;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import static com.wavesurvivor.fusion.FusionAstrolabeBlockEntity.*;

/**
 * 2.2 — Menu de l'ASTROLABE DE FUSION. Deux jeux de cases (coordonnées de docs/fusion/layout_fusion_astrolabe.json) activés selon
 * l'onglet ({@link Slot#isActive()}). Boutons (clickMenuButton) : 0 onglet Fusionner, 1 onglet Séparer, 2 fusionner, 3 séparer.
 * Données synchronisées : onglet, animation en cours, PR du joueur (2 × 15 bits), coûts, catalyseur exigé.
 */
public class FusionAstrolabeMenu extends AbstractContainerMenu {

    public static final int TAB_FUSE = 0, TAB_SEPARATE = 1;
    public static final int[][] POS = {{19, 33}, {19, 67}, {83, 24}, {83, 52}, {25, 49}, {87, 31}, {87, 67}};
    public static final int INV_X = 8, INV_Y = 104, HOT_Y = 162;

    private final BlockPos pos;
    private final Container box;
    private final ContainerData data;
    private int tab = TAB_FUSE;

    public FusionAstrolabeMenu(int id, Inventory inv, BlockPos pos) {
        super(ModMenus.FUSION_ASTROLABE.get(), id);
        this.pos = pos;
        Player player = inv.player;
        FusionAstrolabeBlockEntity be = !player.level().isClientSide && player.level().getBlockEntity(pos) instanceof FusionAstrolabeBlockEntity f ? f : null;
        box = be != null ? be.items : new SimpleContainer(SIZE);
        data = be == null ? new SimpleContainerData(7) : new ContainerData() {
            @Override
            public int get(int i) {
                int pr = RenaissanceStore.getPoints(player);
                return switch (i) {
                    case 0 -> tab;
                    case 1 -> be.busy() ? 1 : 0;
                    case 2 -> pr & 0x7FFF;
                    case 3 -> (pr >> 15) & 0x7FFF;
                    case 4 -> FusionConfig.costFuse();
                    case 5 -> FusionConfig.costSeparate();
                    case 6 -> FusionConfig.catalystRequired() ? 1 : 0;
                    default -> 0;
                };
            }
            @Override public void set(int i, int v) { if (i == 0) tab = v; }
            @Override public int getCount() { return 7; }
        };
        for (int i = 0; i < SIZE; i++) {
            final int idx = i;
            final boolean fuseTab = i <= RESULT;
            addSlot(new Slot(box, i, POS[i][0], POS[i][1]) {
                @Override public boolean isActive() { return tab() == (fuseTab ? TAB_FUSE : TAB_SEPARATE); }
                @Override public boolean mayPlace(ItemStack st) {
                    if (busy()) return false;
                    return switch (idx) {
                        case SHAPE, COLOURS -> !FusedRelic.isFused(st) && FusionRules.isRelic(st, player.level().isClientSide);
                        case CATALYST -> FusionRules.isCatalyst(st);
                        case FUSED -> FusedRelic.isFused(st);
                        default -> false;
                    };
                }
                @Override public boolean mayPickup(Player p) { return !busy(); }
                @Override public int getMaxStackSize() { return idx == CATALYST ? 64 : 1; }
            });
        }
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, INV_X + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, INV_X + c * 18, HOT_Y));
        addDataSlots(data);
    }

    public static FusionAstrolabeMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) { return new FusionAstrolabeMenu(id, inv, buf.readBlockPos()); }

    public int tab() { return data.get(0); }
    public boolean busy() { return data.get(1) != 0; }
    public int points() { return data.get(2) | (data.get(3) << 15); }
    public int costFuse() { return data.get(4); }
    public int costSeparate() { return data.get(5); }
    public boolean catalystRequired() { return data.get(6) != 0; }
    public ItemStack item(int i) { return box.getItem(i); }
    public BlockPos pos() { return pos; }

    /** Côté client, l'onglet change tout de suite (le serveur confirme par les données). */
    public void setTabLocal(int t) { tab = t; data.set(0, t); }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == 0 || id == 1) { tab = id; return true; }
        if (!(player instanceof ServerPlayer sp) || !(sp.level().getBlockEntity(pos) instanceof FusionAstrolabeBlockEntity be) || be.busy()) return false;
        if (!FusionRules.curios()) { say(sp, "fusion.need_curios"); return false; }
        if (id == 2) return fuse(sp, be);
        if (id == 3) return separate(sp, be);
        return false;
    }

    private boolean fuse(ServerPlayer sp, FusionAstrolabeBlockEntity be) {
        ItemStack a = be.get(SHAPE), b = be.get(COLOURS), cat = be.get(CATALYST);
        if (a.isEmpty() || b.isEmpty()) { say(sp, "fusion.need_two"); return false; }
        if (!be.get(RESULT).isEmpty()) { say(sp, "fusion.take_result"); return false; }
        if (FusionConfig.blocked(a) || FusionConfig.blocked(b)) { say(sp, "fusion.blocked"); return false; }
        if (!FusionRules.neverFused(a, b)) { say(sp, "fusion.already"); return false; }
        if (!FusionRules.different(a, b)) { say(sp, "fusion.identical"); return false; }
        String slot = FusionRules.sameSlot(a, b, false);
        if (slot == null) { say(sp, "fusion.no_slot"); return false; }
        boolean needCat = FusionConfig.catalystRequired() && !sp.isCreative();
        if (needCat && !FusionRules.isCatalyst(cat)) { say(sp, "fusion.need_catalyst"); return false; }
        int cost = sp.isCreative() ? 0 : FusionConfig.costFuse();
        if (RenaissanceStore.getPoints(sp) < cost) { say(sp, "fusion.need_pr", cost); return false; }
        if (cost > 0) RenaissanceStore.addPoints(sp, -cost);
        if (needCat) be.items.removeItem(CATALYST, 1);
        be.startFuse(slot);
        return true;
    }

    private boolean separate(ServerPlayer sp, FusionAstrolabeBlockEntity be) {
        ItemStack f = be.get(FUSED);
        if (!FusedRelic.isFused(f)) { say(sp, "fusion.need_fused"); return false; }
        if (!be.get(OUT_A).isEmpty() || !be.get(OUT_B).isEmpty()) { say(sp, "fusion.take_outputs"); return false; }
        int cost = sp.isCreative() ? 0 : FusionConfig.costSeparate();
        if (RenaissanceStore.getPoints(sp) < cost) { say(sp, "fusion.need_pr", cost); return false; }
        if (cost > 0) RenaissanceStore.addPoints(sp, -cost);
        be.startSeparate();
        return true;
    }

    private static void say(ServerPlayer p, String key, Object... args) { p.displayClientMessage(Component.literal(WSLang.t(key, args)), true); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot s = slots.get(index);
        if (!s.hasItem() || busy()) return ItemStack.EMPTY;
        ItemStack st = s.getItem(), copy = st.copy();
        int invStart = SIZE, end = SIZE + 36;
        if (index < SIZE) {
            if (!moveItemStackTo(st, invStart, end, true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            if (tab() == TAB_FUSE) {
                if (FusionRules.isCatalyst(st)) moved = moveItemStackTo(st, CATALYST, CATALYST + 1, false);
                else if (slots.get(SHAPE).mayPlace(st)) moved = moveItemStackTo(st, SHAPE, COLOURS + 1, false);
            } else if (FusedRelic.isFused(st)) moved = moveItemStackTo(st, FUSED, FUSED + 1, false);
            if (!moved) return ItemStack.EMPTY;
        }
        if (st.isEmpty()) s.set(ItemStack.EMPTY); else s.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.level().getBlockEntity(pos) instanceof FusionAstrolabeBlockEntity && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }
}
