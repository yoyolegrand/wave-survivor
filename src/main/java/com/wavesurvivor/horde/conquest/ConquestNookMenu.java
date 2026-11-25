package com.wavesurvivor.horde.conquest;

import net.minecraft.network.FriendlyByteBuf;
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
 * 2.2 — Offrandes au Colporteur des ombres : 27 cases de dépôt (sacrifiées à la fermeture) + inventaire du joueur.
 * Données synchronisées : jauge, taille de la jauge, niveau, total sacrifié dans la partie, total requis pour le niveau suivant (0 = max).
 */
public class ConquestNookMenu extends AbstractContainerMenu {

    public static final int SLOTS = 27, D_GAUGE = 0, D_SIZE = 1, D_LEVEL = 2, D_TOTAL = 3, D_NEXT = 4;
    /** Position des cases (px dans l'écran). */
    public static final int GRID_X = 8, GRID_Y = 52, INV_Y = 136, HOTBAR_Y = 194;

    public final Container box;
    public final ContainerData data;

    public ConquestNookMenu(int id, Inventory inv, Container box, ContainerData data) {
        super(com.wavesurvivor.registry.ModMenus.CONQUEST_NOOK.get(), id);
        this.box = box;
        this.data = data;
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(box, c + r * 9, GRID_X + c * 18, GRID_Y + r * 18));
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, GRID_X + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, GRID_X + c * 18, HOTBAR_Y));
        addDataSlots(data);
    }

    public static ConquestNookMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
        return new ConquestNookMenu(id, inv, new SimpleContainer(SLOTS), new SimpleContainerData(5));
    }

    /** Objets déposés en ce moment (aperçu de la jauge). */
    public int pending() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) n += box.getItem(i).getCount();
        return n;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot s = slots.get(index);
        if (!s.hasItem()) return ItemStack.EMPTY;
        ItemStack st = s.getItem(), copy = st.copy();
        if (index < SLOTS) {
            if (!moveItemStackTo(st, SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(st, 0, SLOTS, false)) return ItemStack.EMPTY;
        if (st.isEmpty()) s.set(ItemStack.EMPTY);
        else s.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player p) { return p.isAlive(); }

    /** Fermeture : le contenu est sacrifié (serveur). */
    @Override
    public void removed(Player p) {
        super.removed(p);
        if (p instanceof ServerPlayer sp && box instanceof SimpleContainer sc) ConquestNook.sacrifice(sp, sc);
    }
}
