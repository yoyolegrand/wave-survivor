package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 2.2 — BUTIN PAR JOUEUR (comme Lootr, sans en dépendre) : chaque coffre de la Conquête (salles, salle secrète, bonus, jardin, coffre
 * du gardien) donne à CHAQUE joueur sa propre part, copie du butin tiré pour ce coffre ; ce qu'il y laisse reste à lui. Le coffre réel
 * garde son contenu d'origine sans jamais être vidé : si le suivi est perdu (redémarrage du serveur), il redevient un coffre normal.
 * Les tonneaux restent partagés.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestChests {

    private ConquestChests() {}

    private static final Map<BlockPos, List<ItemStack>> TEMPLATE = new HashMap<>();
    /** 2.2 — Table de chaque coffre (sorte, forteresse, doublé par la Razzia) : chaque joueur fait SON propre tirage. */
    private record Roll(ConquestLoot.Chest kind, int n, boolean doubled) {}
    private static final Map<BlockPos, Roll> ROLL = new HashMap<>();
    private static final Map<BlockPos, Map<UUID, SimpleContainer>> OWN = new HashMap<>();
    private static final Random RNG = new Random();

    /**
     * Le coffre vient d'être rempli : chaque joueur tirera son propre butin dans la même table ({@code kind}, forteresse {@code n},
     * {@code doubled} = coffre du gardien doublé par la Razzia). Le contenu réel sert de repli si le suivi est perdu.
     */
    public static void track(Container ct, BlockPos pos, ConquestLoot.Chest kind, int n, boolean doubled) {
        ROLL.put(pos.immutable(), new Roll(kind, n, doubled));
        track(ct, pos);
    }

    public static void track(Container ct, BlockPos pos) {
        List<ItemStack> l = new ArrayList<>();
        for (int i = 0; i < ct.getContainerSize(); i++) l.add(ct.getItem(i).copy());
        TEMPLATE.put(pos.immutable(), l);
        OWN.remove(pos.immutable());
    }

    public static boolean tracked(BlockPos pos) { return TEMPLATE.containsKey(pos); }

    /** Forteresse suivante / fin de partie : on oublie tout. */
    public static void clear() {
        TEMPLATE.clear();
        ROLL.clear();
        OWN.clear();
    }

    /** Petit scintillement doré, visible seulement par les joueurs qui n'ont pas encore ouvert ce coffre. */
    @SubscribeEvent
    public static void onTick(net.minecraftforge.event.TickEvent.ServerTickEvent e) {
        if (e.phase != net.minecraftforge.event.TickEvent.Phase.END || TEMPLATE.isEmpty()) return;
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getTickCount() % 15 != 0) return;
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        if (l == null) return;
        for (BlockPos pos : TEMPLATE.keySet()) {
            Map<UUID, SimpleContainer> mine = OWN.get(pos);
            for (ServerPlayer p : l.players()) {
                if (p.isSpectator() || (mine != null && mine.containsKey(p.getUUID()))) continue;
                if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 20 * 20) continue;
                l.sendParticles(p, net.minecraft.core.particles.ParticleTypes.WAX_ON, true, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 2, 0.3, 0.15, 0.3, 0);
                if (RNG.nextInt(3) == 0)
                    l.sendParticles(p, net.minecraft.core.particles.ParticleTypes.END_ROD, true, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 1, 0.2, 0.1, 0.2, 0.005);
            }
        }
    }

    /** Après le verrou du coffre du gardien (ConquestRun) : priorité la plus basse, et rien si l'ouverture a été refusée. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUse(PlayerInteractEvent.RightClickBlock e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        BlockPos pos = e.getPos();
        List<ItemStack> tpl = TEMPLATE.get(pos);
        if (tpl == null) return;
        if (p.isShiftKeyDown() && !p.getMainHandItem().isEmpty()) return;   // poser un bloc contre le coffre
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        Map<UUID, SimpleContainer> mine = OWN.computeIfAbsent(pos.immutable(), k -> new HashMap<>());
        SimpleContainer c = mine.get(p.getUUID());
        if (c == null) {
            int size = Math.min(54, Math.max(27, (tpl.size() + 8) / 9 * 9));
            c = new SimpleContainer(size);
            Roll r = ROLL.get(pos);
            if (r != null) {   // tirage personnel dans la table du coffre
                ConquestLoot.fill(c, r.n(), r.kind(), RNG);
                if (r.doubled()) {
                    List<ItemStack> keep = new ArrayList<>();
                    for (int i = 0; i < size; i++) if (!c.getItem(i).isEmpty()) keep.add(c.getItem(i).copy());
                    ConquestLoot.fill(c, r.n(), r.kind(), RNG);
                    for (ItemStack st : keep) for (int i = 0; i < size; i++) if (c.getItem(i).isEmpty()) { c.setItem(i, st); break; }
                }
            } else for (int i = 0; i < tpl.size() && i < size; i++) c.setItem(i, tpl.get(i).copy());
            if (ConquestStandards.fatLoot(p)) {   // Butin gras (Pillard) : un objet de plus dans SA part
                ConquestFortress f = ConquestRun.fortress();
                ItemStack st = ConquestLoot.roll(ConquestLoot.tier(f != null ? f.n : 1), RNG);
                for (int i = 0; i < size && !st.isEmpty(); i++) if (c.getItem(i).isEmpty()) { c.setItem(i, st); st = ItemStack.EMPTY; }
            }
            mine.put(p.getUUID(), c);
        }
        final SimpleContainer box = c;
        int rows = box.getContainerSize() / 9;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> rows > 3 ? ChestMenu.sixRows(id, inv, box) : ChestMenu.threeRows(id, inv, box),
                WSLang.c("conquest.chest.mine")));
        // Couvercle qui s'ouvre puis se referme (le coffre réel n'est pas ouvert)
        ServerLevel l = p.serverLevel();
        BlockState st = l.getBlockState(pos);
        l.blockEvent(pos, st.getBlock(), 1, 1);
        l.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5f, 0.95f + RNG.nextFloat() * 0.1f);
        com.wavesurvivor.fx.ShowFx.later(30, () -> {
            if (!l.getBlockState(pos).is(st.getBlock())) return;
            l.blockEvent(pos, st.getBlock(), 1, 0);
            l.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f, 0.95f + RNG.nextFloat() * 0.1f);
        });
    }
}
