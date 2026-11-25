package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 2.2 — Objets du Némésis : le Trophée (souvenir sans effet, donné en fin de run quand on l'a abattu, garde son nom, son rang et
 * ses affixes) et le Lambeau (lâché à chaque fuite, vaut des PR). L'identité est dans le tag {@code WSNemesis}.
 */
public class NemesisItem extends Item {

    public static final String NBT = "WSNemesis";

    public enum Kind { TROPHY, SCRAP }

    private final Kind kind;

    public NemesisItem(Kind kind) {
        super(new Item.Properties().stacksTo(kind == Kind.TROPHY ? 1 : 16).rarity(kind == Kind.TROPHY ? Rarity.EPIC : Rarity.RARE).fireResistant());
        this.kind = kind;
    }

    public Kind kind() { return kind; }

    /** Lambeau de {@code name}. */
    static ItemStack scrap(String name) {
        ItemStack st = new ItemStack(com.wavesurvivor.registry.ModItems.NEMESIS_SCRAP.get());
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        st.getOrCreateTag().put(NBT, t);
        return st;
    }

    /** Trophée d'un Némésis abattu (tag : name, rank, n, affixes). */
    static ItemStack trophy(CompoundTag info) {
        ItemStack st = new ItemStack(com.wavesurvivor.registry.ModItems.NEMESIS_TROPHY.get());
        st.getOrCreateTag().put(NBT, info.copy());
        return st;
    }

    private static String nemesisName(ItemStack st) {
        return st.hasTag() && st.getTag().contains(NBT) ? st.getTag().getCompound(NBT).getString("name") : "";
    }

    @Override
    public Component getName(ItemStack st) {
        String n = nemesisName(st);
        if (n.isEmpty()) return super.getName(st);
        return Component.literal(WSLang.t(kind == Kind.TROPHY ? "item.nemesis.trophy_of" : "item.nemesis.scrap_of", n));
    }

    @Override
    public boolean isFoil(ItemStack st) { return kind == Kind.TROPHY; }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        CompoundTag t = st.hasTag() ? st.getTag().getCompound(NBT) : new CompoundTag();
        if (kind == Kind.SCRAP) {
            tip.add(WSLang.c("item.nemesis.scrap_desc").copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }
        if (t.contains("rank")) tip.add(WSLang.c("item.nemesis.trophy_rank", t.getInt("rank"), t.getInt("n")).copy().withStyle(ChatFormatting.DARK_RED));
        var af = t.getList("affixes", Tag.TAG_STRING);
        if (!af.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < af.size(); i++) sb.append(i > 0 ? ", " : "").append(WSLang.t("boss.affix." + af.getString(i)));
            tip.add(WSLang.c("item.nemesis.trophy_affixes", sb.toString()).copy().withStyle(ChatFormatting.GRAY));
        }
        tip.add(WSLang.c("item.nemesis.trophy_desc").copy().withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
    }
}
