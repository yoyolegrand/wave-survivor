package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — COFFRE DU CAMP : dans la Conquête, un coffre de l'Ender (camps) ouvre une réserve PERSONNELLE de 27 cases, propre à la partie :
 * on y laisse du butin et on le retrouve au camp suivant. Ce n'est PAS le coffre de l'Ender vanilla (rien ne sort de la Conquête par là) :
 * à la sortie, son contenu compte dans le butin converti en PR, puis il est vidé.
 * Stocké dans les données persistantes du joueur (survit à la mort, à la déconnexion et à la reprise).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestCampChest {

    private ConquestCampChest() {}

    private static final String KEY = "ws_conquest_camp_chest";

    private static CompoundTag pers(Player p) {
        CompoundTag root = p.getPersistentData();
        CompoundTag pers = root.getCompound("PlayerPersisted");
        root.put("PlayerPersisted", pers);
        return pers;
    }

    /** Contenu de la réserve (copie). */
    public static List<ItemStack> contents(Player p) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag t : pers(p).getList(KEY, Tag.TAG_COMPOUND)) {
            ItemStack st = ItemStack.of((CompoundTag) t);
            if (!st.isEmpty()) out.add(st);
        }
        return out;
    }

    /** 2.3 — Contenu brut (sauvegarde de reprise). */
    public static ListTag raw(Player p) { return pers(p).getList(KEY, Tag.TAG_COMPOUND).copy(); }

    /** 2.3 — Remet la réserve telle qu'elle était (reprise après une fermeture du monde). */
    public static void setRaw(Player p, ListTag l) {
        if (l == null || l.isEmpty()) pers(p).remove(KEY); else pers(p).put(KEY, l.copy());
    }

    /** Vide la réserve (fin de partie, après conversion en PR). */
    public static void clear(Player p) { pers(p).remove(KEY); }

    private static void save(Player p, SimpleContainer c) {
        ListTag l = new ListTag();
        for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) l.add(c.getItem(i).save(new CompoundTag()));
        pers(p).put(KEY, l);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ConquestManager.inDim(p) || !e.getLevel().getBlockState(e.getPos()).is(Blocks.ENDER_CHEST)) return;
        e.setCanceled(true);
        if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        SimpleContainer c = new SimpleContainer(27) {
            @Override
            public void stopOpen(Player pl) {
                super.stopOpen(pl);
                save(pl, this);
            }
        };
        List<ItemStack> in = contents(p);
        for (int i = 0; i < in.size() && i < 27; i++) c.setItem(i, in.get(i));
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.threeRows(id, inv, c), WSLang.c("conquest.camp_chest")));
        e.getLevel().playSound(null, e.getPos(), net.minecraft.sounds.SoundEvents.ENDER_CHEST_OPEN, net.minecraft.sounds.SoundSource.BLOCKS, 0.6f, 1f);
    }
}
