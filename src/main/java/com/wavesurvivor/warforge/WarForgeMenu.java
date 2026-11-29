package com.wavesurvivor.warforge;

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

/**
 * 2.2 — Menu de la FORGE DE GUERRE : une case (l'objet à forger, GARDÉ PAR L'ENCLUME : il reste sur la forge quand on ferme le menu),
 * l'inventaire, le bouton « Forger » (0 : paie, ferme le menu et lance l'animation ; on rouvre ensuite pour reprendre l'objet amélioré).
 * Seul celui qui a posé l'objet peut le reprendre.
 */
public class WarForgeMenu extends AbstractContainerMenu {

    public static final int SLOT_X = 80, SLOT_Y = 36, INV_X = 8, INV_Y = 96, HOT_Y = 154;
    private final BlockPos pos;
    private final Inventory inv;
    private final Container item;
    private final Slot slot;
    /** 1 = forge en cours (synchronisé : bouton, case). */
    private final ContainerData forging;

    public WarForgeMenu(int id, Inventory inv, BlockPos pos) {
        super(ModMenus.WAR_FORGE.get(), id);
        this.pos = pos;
        this.inv = inv;
        WarForgeBlockEntity be = inv.player.level().isClientSide ? null
                : inv.player.level().getBlockEntity(pos) instanceof WarForgeBlockEntity f ? f : null;
        item = be == null ? new SimpleContainer(1) : new AnvilSlot(be, inv.player);
        forging = be == null ? new SimpleContainerData(1) : new ContainerData() {
            @Override public int get(int i) { return be.busy() ? 1 : 0; }
            @Override public void set(int i, int v) { }
            @Override public int getCount() { return 1; }
        };
        slot = addSlot(new Slot(item, 0, SLOT_X, SLOT_Y) {
            @Override public boolean mayPlace(ItemStack st) { return !forging() && WarForge.kind(st) != null; }
            @Override public boolean mayPickup(Player p) { return !forging() && (be == null || be.canTake(p)); }
            @Override public int getMaxStackSize() { return 1; }
        });
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, INV_X + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, INV_X + c * 18, HOT_Y));
        addDataSlots(forging);
    }

    public static WarForgeMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
        return new WarForgeMenu(id, inv, buf.readBlockPos());
    }

    public ItemStack item() { return slot.getItem(); }

    public boolean forging() { return forging.get(0) != 0; }

    private WarForgeBlockEntity forge() {
        return inv.player.level().getBlockEntity(pos) instanceof WarForgeBlockEntity be ? be : null;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != 0 || !(player instanceof ServerPlayer sp) || forging()) return false;
        WarForgeBlockEntity be = forge();
        if (be == null || be.busy()) return false;
        ItemStack st = be.stored();
        if (st.isEmpty() || WarForge.kind(st) == null) { say(sp, "warforge.no_item"); return false; }
        if (!be.canTake(sp)) { say(sp, "warforge.not_yours"); return false; }
        int cost = WarForge.cost(st);
        if (!sp.isCreative() && WarForge.seals(sp) < cost) { say(sp, "warforge.need", cost); return false; }
        if (!sp.isCreative()) WarForge.pay(sp, cost);
        be.startForging(sp, sp.isCreative() ? 0 : cost);
        sp.displayClientMessage(Component.literal(WSLang.t("warforge.started")), true);
        sp.getServer().execute(sp::closeContainer);   // on sort du menu : l'animation se joue sous les yeux du joueur
        return true;
    }

    private static void say(ServerPlayer sp, String key, Object... args) {
        sp.displayClientMessage(Component.literal(WSLang.t(key, args)), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (forging()) return ItemStack.EMPTY;
        Slot s = slots.get(index);
        if (!s.hasItem()) return ItemStack.EMPTY;
        ItemStack st = s.getItem(), copy = st.copy();
        if (index == 0) {
            if (!s.mayPickup(player) || !moveItemStackTo(st, 1, 37, true)) return ItemStack.EMPTY;
        } else if (slot.mayPlace(st) && !slot.hasItem()) {
            if (!moveItemStackTo(st, 0, 1, false)) return ItemStack.EMPTY;
        } else if (index < 28) {
            if (!moveItemStackTo(st, 28, 37, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(st, 1, 28, false)) {
            return ItemStack.EMPTY;
        }
        if (st.isEmpty()) s.set(ItemStack.EMPTY); else s.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0
                && player.level().getBlockState(pos).getBlock() instanceof WarForgeBlock;
    }

    /** La case du menu lit et écrit directement l'objet de l'enclume (il y reste à la fermeture). */
    private static final class AnvilSlot implements Container {
        private final WarForgeBlockEntity be;
        private final Player player;

        AnvilSlot(WarForgeBlockEntity be, Player player) {
            this.be = be;
            this.player = player;
        }

        @Override public int getContainerSize() { return 1; }
        @Override public boolean isEmpty() { return be.stored().isEmpty(); }
        @Override public ItemStack getItem(int i) { return be.stored(); }

        @Override
        public ItemStack removeItem(int i, int n) {
            ItemStack st = be.stored();
            if (st.isEmpty() || n <= 0) return ItemStack.EMPTY;
            ItemStack out = st.copy();
            be.put(ItemStack.EMPTY, player);
            return out;
        }

        @Override public ItemStack removeItemNoUpdate(int i) { return removeItem(i, 1); }
        @Override public void setItem(int i, ItemStack st) { be.put(st, player); }
        @Override public void setChanged() { be.setChanged(); }
        @Override public boolean stillValid(Player p) { return true; }
        @Override public void clearContent() { be.put(ItemStack.EMPTY, player); }
    }
}
