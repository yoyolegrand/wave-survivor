package com.wavesurvivor.horde.conquest;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.AABB;

/** 2.2 — Étendard planté : étendard (ordinal), niveau et design de son porteur, synchronisés avec le client. */
public class StandardBannerBlockEntity extends BlockEntity {

    public int banner, level = 1;
    public BannerDesign design = BannerDesign.defaults();

    public StandardBannerBlockEntity(BlockPos pos, BlockState state) {
        super(com.wavesurvivor.registry.ModBlockEntities.STANDARD_BANNER.get(), pos, state);
    }

    public ConquestBanner bannerType() {
        ConquestBanner[] all = ConquestBanner.values();
        return all[Math.max(0, Math.min(all.length - 1, banner))];
    }

    /** Plante l'étendard de {@code p} (son étendard de la partie, son niveau, son design) en {@code at}, tourné face à lui. */
    public static void place(ServerLevel l, BlockPos at, ServerPlayer p) {
        BlockState st = com.wavesurvivor.registry.ModBlocks.STANDARD_BANNER.get().defaultBlockState()
                .setValue(StandardBannerBlock.ROTATION, RotationSegment.convertToSegment(p.getYRot() + 180));
        l.setBlock(at, st, 3);
        if (l.getBlockEntity(at) instanceof StandardBannerBlockEntity be) {
            ConquestBanner b = ConquestStandards.bannerOf(p);
            if (b == null) b = ConquestProfile.chosen(p);
            be.banner = b.ordinal();
            be.level = ConquestProfile.rank(p, b);   // 2.2 : rang (10 + étoiles de Renommée)
            be.design = ConquestProfile.design(p, b);
            be.setChanged();
            l.sendBlockUpdated(at, st, st, 3);
        }
    }

    /** Un étendard planté (le nôtre, ou une bannière vanilla d'une ancienne version). */
    public static boolean is(BlockState s) {
        return s.is(com.wavesurvivor.registry.ModBlocks.STANDARD_BANNER.get()) || s.is(net.minecraft.world.level.block.Blocks.RED_BANNER)
                || s.is(net.minecraft.world.level.block.Blocks.WHITE_BANNER);
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.putInt("Banner", banner);
        t.putInt("Level", level);
        t.put("Design", design.toNbt());
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        banner = t.getInt("Banner");
        level = Math.max(1, t.getInt("Level"));
        design = BannerDesign.fromNbt(t.getCompound("Design"));
    }

    @Override
    public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public AABB getRenderBoundingBox() { return new AABB(worldPosition).inflate(1, 0, 1).expandTowards(0, 2, 0); }
}
