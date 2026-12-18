package com.wavesurvivor.horde.hearth;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 2.3 (6c) — PIERRE DE RAPPEL, liée à un foyer qui a un Phare de rappel : la tenir 5 s (sans prendre de coup) ramène au phare,
 * pour 2 Essence de la réserve ; recharge 10 min. Interdite pendant une horde, une Faille, une Conquête ou une invasion.
 */
public class RecallStoneItem extends Item {

    public static final String TAG = "ws_hearth";

    public RecallStoneItem(Properties props) { super(props); }

    public static ItemStack bound(UUID hearth) {
        ItemStack st = new ItemStack(com.wavesurvivor.registry.ModItems.RECALL_STONE.get());
        st.getOrCreateTag().putUUID(TAG, hearth);
        return st;
    }

    @Override
    public int getUseDuration(ItemStack st) { return 100; }

    @Override
    public UseAnim getUseAnimation(ItemStack st) { return UseAnim.BOW; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack st = p.getItemInHand(hand);
        if (!level.isClientSide && p instanceof ServerPlayer sp) {
            String why = HearthService.recallProblem(sp, st);
            if (why != null) {
                sp.displayClientMessage(Component.literal(WSLang.t(why)), true);
                return InteractionResultHolder.fail(st);
            }
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(st);
    }

    @Override
    public void onUseTick(Level level, LivingEntity e, ItemStack st, int left) {
        if (level instanceof ServerLevel sl && left % 5 == 0)
            sl.sendParticles(ParticleTypes.PORTAL, e.getX(), e.getY() + 1, e.getZ(), 12, 0.4, 0.6, 0.4, 0.4);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack st, Level level, LivingEntity e) {
        if (!level.isClientSide && e instanceof ServerPlayer sp) HearthService.recall(sp, st);
        return st;
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        for (String line : WSLang.t("hearth.recall.tip").split("\n")) tip.add(Component.literal("§7" + line));
    }
}
