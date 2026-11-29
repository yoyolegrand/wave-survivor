package com.wavesurvivor.horde.kingdom;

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

import java.util.ArrayList;
import java.util.List;

/**
 * STOCKAGE D'UN GLANEUR (remplace le coffre vanilla) : rangées selon le niveau, filtre de tri, onglets vers les
 * Glaneurs proches (24 blocs). Boutons : 0-5 = cocher / décocher une catégorie ; 100+i = ouvrir l'onglet i.
 * Données synchronisées : 0 = filtre.
 */
public class GleanerMenu extends AbstractContainerMenu {

    public static final int TAB_RANGE = 24;
    public static final int GRID_Y = 38;
    private final BlockPos pos;
    private final int rows, defLevel;
    private final List<BlockPos> tabs;
    private final List<Integer> tabFilters;
    private final ContainerData data;

    public GleanerMenu(int id, Inventory inv, Container storage, BlockPos pos, int rows, int defLevel,
                       List<BlockPos> tabs, List<Integer> tabFilters, ContainerData data) {
        super(com.wavesurvivor.registry.ModMenus.GLEANER.get(), id);
        this.pos = pos;
        this.rows = rows;
        this.defLevel = defLevel;
        this.tabs = tabs;
        this.tabFilters = tabFilters;
        this.data = data;
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < 9; c++)
                addSlot(new Slot(storage, c + r * 9, 8 + c * 18, GRID_Y + r * 18));
        int invY = invY();
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++)
                addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, invY + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, invY + 58));
        addDataSlots(data);
    }

    public int invY() { return GRID_Y + rows * 18 + 14; }
    public int rows() { return rows; }
    public int defLevel() { return defLevel; }
    public BlockPos pos() { return pos; }
    public List<BlockPos> tabs() { return tabs; }
    public int tabFilter(int i) { return i < tabFilters.size() ? tabFilters.get(i) : 0; }
    public int filter() { return data.get(0); }

    /** Ouvre le stockage du Glaneur à cette position (avec ses onglets). */
    public static void open(ServerPlayer sp, BlockPos pos) {
        if (!(sp.level().getBlockEntity(pos) instanceof DefenseBlockEntity be)) return;
        int lvl = Math.max(1, be.getDefLevel());
        int rows = KingdomDefenses.storageRows(lvl);
        List<BlockPos> tabs = KingdomDefenses.nearbyCollectors(pos, TAB_RANGE);
        List<Integer> filters = new ArrayList<>();
        for (BlockPos t : tabs) filters.add(sp.level().getBlockEntity(t) instanceof DefenseBlockEntity tb ? tb.getFilter() : 0);
        ContainerData d = new ContainerData() {
            @Override
            public int get(int i) { return i == 0 ? be.getFilter() : 0; }
            @Override
            public void set(int i, int v) {}
            @Override
            public int getCount() { return 1; }
        };
        Component title = Component.translatable("block.wavesurvivor.kingdom_collector")
                .append(Component.literal(com.wavesurvivor.i18n.WSLang.t("kingdom.collector_title", lvl, KingdomDefenses.collectRadius(lvl))));
        net.minecraftforge.network.NetworkHooks.openScreen(sp, new net.minecraft.world.SimpleMenuProvider(
                (id, inv, pl) -> new GleanerMenu(id, inv, be.getStorage(), pos, rows, lvl, tabs, filters, d), title), buf -> {
            buf.writeBlockPos(pos);
            buf.writeVarInt(rows);
            buf.writeVarInt(lvl);
            buf.writeVarInt(tabs.size());
            for (int i = 0; i < tabs.size(); i++) {
                buf.writeBlockPos(tabs.get(i));
                buf.writeVarInt(filters.get(i));
            }
        });
    }

    /** Côté client. */
    public static GleanerMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int rows = buf.readVarInt(), lvl = buf.readVarInt(), n = buf.readVarInt();
        List<BlockPos> tabs = new ArrayList<>();
        List<Integer> filters = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            tabs.add(buf.readBlockPos());
            filters.add(buf.readVarInt());
        }
        return new GleanerMenu(id, inv, new SimpleContainer(rows * 9), pos, rows, lvl, tabs, filters, new SimpleContainerData(1));
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer sp) || !(sp.level().getBlockEntity(pos) instanceof DefenseBlockEntity be)) return false;
        if (id >= 0 && id < GleanerSort.Category.values().length) {
            be.setFilter(be.getFilter() ^ (1 << id));
            return true;
        }
        if (id == MERGE) {   // 2.2 : regrouper les objets identiques des Glaneurs proches
            int moved = merge(sp, tabs.isEmpty() ? List.of(pos) : tabs);
            sp.displayClientMessage(com.wavesurvivor.i18n.WSLang.c(moved > 0 ? "ui.gleaner.merged" : "ui.gleaner.merged_none", moved), true);
            if (moved > 0) sp.playNotifySound(net.minecraft.sounds.SoundEvents.BUNDLE_INSERT, net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1f);
            return true;
        }
        if (id >= 100 && id - 100 < tabs.size()) {
            BlockPos target = tabs.get(id - 100);
            if (!target.equals(pos) && sp.level().getBlockEntity(target) instanceof DefenseBlockEntity) {
                sp.server.execute(() -> open(sp, target)); // après le traitement du clic : ouvre l'autre Glaneur
            }
            return true;
        }
        return false;
    }

    /** Bouton « Regrouper » (id du clic). */
    public static final int MERGE = 50;

    /**
     * 2.2 — REGROUPER : pour chaque objet (même objet, mêmes données) présent dans plusieurs Glaneurs, tout est transvasé dans un seul :
     * celui qui en a déjà le plus, en priorité parmi ceux dont le filtre l'accepte. S'il est plein, le reste ne bouge pas.
     * @return nombre d'objets déplacés
     */
    static int merge(ServerPlayer sp, List<BlockPos> where) {
        List<SimpleContainer> cs = new ArrayList<>();
        List<Integer> filters = new ArrayList<>();
        for (BlockPos p : where)
            if (sp.level().getBlockEntity(p) instanceof DefenseBlockEntity be && be.getStorage() != null) {
                cs.add(be.getStorage());
                filters.add(be.getFilter());
            }
        if (cs.size() < 2) return 0;
        // Objets distincts présents dans au moins deux Glaneurs
        List<ItemStack> kinds = new ArrayList<>();
        for (SimpleContainer c : cs)
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack s = c.getItem(i);
                if (s.isEmpty()) continue;
                boolean known = false;
                for (ItemStack k : kinds) if (ItemStack.isSameItemSameTags(k, s)) { known = true; break; }
                if (!known) kinds.add(s.copyWithCount(1));
            }
        int moved = 0;
        for (ItemStack kind : kinds) {
            int[] have = new int[cs.size()];
            int holders = 0;
            for (int c = 0; c < cs.size(); c++) {
                have[c] = count(cs.get(c), kind);
                if (have[c] > 0) holders++;
            }
            if (holders < 2) continue;
            int target = -1;
            for (int pass = 0; pass < 2 && target < 0; pass++)   // d'abord parmi les Glaneurs dont le filtre l'accepte
                for (int c = 0; c < cs.size(); c++) {
                    if (have[c] == 0 || (pass == 0 && !GleanerSort.accepts(filters.get(c), kind))) continue;
                    if (target < 0 || have[c] > have[target]) target = c;
                }
            if (target < 0) continue;
            SimpleContainer dst = cs.get(target);
            for (int c = 0; c < cs.size(); c++) {
                if (c == target) continue;
                SimpleContainer src = cs.get(c);
                for (int i = 0; i < src.getContainerSize(); i++) {
                    ItemStack s = src.getItem(i);
                    if (s.isEmpty() || !ItemStack.isSameItemSameTags(s, kind)) continue;
                    int before = s.getCount();
                    ItemStack rest = insert(dst, s.copy());
                    moved += before - rest.getCount();
                    src.setItem(i, rest);
                }
                src.setChanged();
            }
            dst.setChanged();
        }
        return moved;
    }

    private static int count(Container c, ItemStack kind) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (ItemStack.isSameItemSameTags(c.getItem(i), kind)) n += c.getItem(i).getCount();
        return n;
    }

    /** Ajoute la pile au conteneur (piles existantes d'abord, puis cases vides). @return ce qui n'a pas pu entrer */
    private static ItemStack insert(Container c, ItemStack s) {
        for (int i = 0; i < c.getContainerSize() && !s.isEmpty(); i++) {
            ItemStack d = c.getItem(i);
            if (d.isEmpty() || !ItemStack.isSameItemSameTags(d, s)) continue;
            int room = Math.min(d.getMaxStackSize(), c.getMaxStackSize()) - d.getCount();
            if (room <= 0) continue;
            int k = Math.min(room, s.getCount());
            d.grow(k);
            s.shrink(k);
        }
        for (int i = 0; i < c.getContainerSize() && !s.isEmpty(); i++) {
            if (!c.getItem(i).isEmpty()) continue;
            int k = Math.min(s.getCount(), Math.min(s.getMaxStackSize(), c.getMaxStackSize()));
            c.setItem(i, s.split(k));
        }
        return s.isEmpty() ? ItemStack.EMPTY : s;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        int grid = rows * 9;
        if (index < grid) {
            if (!moveItemStackTo(s, grid, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(s, 0, grid, false)) {
            return ItemStack.EMPTY;
        }
        if (s.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 48 * 48
                && player.level().getBlockState(pos).getBlock() instanceof DefenseBlock;
    }
}
