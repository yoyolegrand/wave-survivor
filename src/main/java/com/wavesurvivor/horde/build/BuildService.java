package com.wavesurvivor.horde.build;

import com.wavesurvivor.horde.hearth.HearthData.Hearth;
import com.wavesurvivor.horde.hearth.HearthService;
import com.wavesurvivor.horde.kingdom.DefenseBlock;
import com.wavesurvivor.horde.kingdom.KingdomCosts;
import com.wavesurvivor.horde.kingdom.KingdomDefenses;
import com.wavesurvivor.horde.kingdom.KingdomManager;
import com.wavesurvivor.horde.kingdom.KingdomTreasury;
import com.wavesurvivor.horde.kingdom.KingdomTreasury.Res;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.BuildPackets;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.3 — ÉCRAN « CONSTRUIRE » (Lot 6a), commun au Kingdom (onglet Défense de la boutique du Monolithe) et aux Foyers (onglet
 * Construire du Cœur). Le serveur décrit tout ce que l'écran affiche (cartes, coûts réels, verrous, bâtiments posés) et revérifie
 * chaque action : achat d'objets, pose par hologramme (paiement à la pose), déplacement, réparation, réarmement des pièges.
 * Contexte : « kingdom » ou « hearth:&lt;uuid&gt; ».
 */
public final class BuildService {

    private BuildService() {}

    /** Pose en cours (hologramme côté client) : contexte, type, défense déplacée (null = achat). */
    private record Pending(String ctx, DefenseBlock.Kind kind, KingdomDefenses.Carried carried) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    /** Portée affichée par l'hologramme, par type (archers, mage, sanctuaire, caserne, Glaneur, atelier). */
    private static final int[] RANGE = {24, 10, 16, 0, 16, 0, 40, 36, 8, 16, 28, 6, 0, 12, 0, 0, 0, 0, 0, 0, 0};   // 6b, 6c

    private static Hearth hearthOf(ServerPlayer p, String ctx) {
        if (ctx == null || !ctx.startsWith("hearth:")) return null;
        try {
            Hearth h = HearthService.byId(p.getServer(), UUID.fromString(ctx.substring(7)));
            return h != null && h.isMember(p.getUUID()) ? h : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean kingdomOk(ServerPlayer p) {
        return KingdomManager.isActive() && KingdomManager.level() != null && p.level() == KingdomManager.level();
    }

    private static String itemId(Item it) { return String.valueOf(ForgeRegistries.ITEMS.getKey(it)); }

    private static ItemStack kindItem(DefenseBlock.Kind k) {
        return new ItemStack(KingdomDefenses.defenseBlock(k).asItem());
    }

    // ─── État affiché ───

    public static void open(ServerPlayer p, String ctx) {
        CompoundTag t = state(p, ctx);
        if (t == null) return;
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new BuildPackets.State(t, true));
    }

    private static void refresh(ServerPlayer p, String ctx) {
        CompoundTag t = state(p, ctx);
        if (t != null) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new BuildPackets.State(t, false));
    }

    private static CompoundTag cost(Res r, int n, int have) {
        CompoundTag c = new CompoundTag();
        c.putInt("r", r.ordinal());
        c.putInt("n", n);
        c.putInt("have", have);
        return c;
    }

    private static CompoundTag card(String id, String cat, String icon, int kind, int code, ListTag cost, int count, String lock, int lockArg) {
        CompoundTag c = new CompoundTag();
        c.putString("id", id);
        c.putString("cat", cat);
        c.putString("icon", icon);
        c.putInt("kind", kind);
        c.putInt("code", code);
        c.put("cost", cost);
        c.putInt("count", count);
        if (lock != null) {
            c.putString("lock", lock);
            c.putInt("lockArg", lockArg);
        }
        return c;
    }

    private static CompoundTag state(ServerPlayer p, String ctx) {
        CompoundTag t = new CompoundTag();
        t.putString("ctx", ctx);
        ListTag cards = new ListTag(), built = new ListTag();
        int[] res = new int[Res.values().length];
        if ("kingdom".equals(ctx)) {
            if (!kingdomOk(p)) { p.displayClientMessage(WSLang.c("kingdom.defense_only_kingdom"), true); return null; }
            for (Res r : Res.values()) res[r.ordinal()] = KingdomTreasury.get(r);
            int money = res[Res.MONEY.ordinal()];
            boolean creative = p.isCreative();
            t.putString("title", WSLang.t("build.title.kingdom"));
            t.putString("levelLine", WSLang.t("build.town_level", com.wavesurvivor.horde.kingdom.KingdomTownHall.tier()));
            t.putString("slotLine", WSLang.t("build.archers", KingdomDefenses.kingdomCount(DefenseBlock.Kind.ARCHER), KingdomDefenses.archerLimit()));
            for (DefenseBlock.Kind k : DefenseBlock.Kind.values()) {
                if (KingdomDefenses.hearthOnly(k)) continue;   // 6c : économie, infirmerie, phare, autel : foyers seulement
                int price = KingdomDefenses.defensePriceFor(p, k);
                ListTag cl = new ListTag();
                cl.add(cost(Res.MONEY, price, creative ? price : money));
                String lock = KingdomDefenses.kingdomLock(k);
                int arg = k == DefenseBlock.Kind.ARCANE ? 4 : k == DefenseBlock.Kind.WATCHTOWER ? 1 : KingdomDefenses.archerLimit();
                if (k.ordinal() >= DefenseBlock.Kind.BALLISTA.ordinal()) {   // 6b : prix du catalogue en plusieurs ressources
                    cl = new ListTag();
                    for (KingdomCosts.Cost c : KingdomDefenses.kingdomCosts(p, k)) cl.add(cost(c.res(), c.count(), creative ? c.count() : res[c.res().ordinal()]));
                }
                cards.add(card(KingdomCosts.id(k), category(k), itemId(kindItem(k).getItem()), k.ordinal(), 10 + k.ordinal(), cl, KingdomDefenses.kingdomCount(k), lock, arg));
            }
            itemCard(cards, p, "rampart", "walls", ModItems.KINGDOM_RAMPART_ITEM.get(), 20, money, null, 0);
            itemCard(cards, p, "gate", "walls", ModItems.KINGDOM_GATE_ITEM.get(), 21, money, null, 0);
            catalogCard(cards, "portcullis", "walls", ModItems.KINGDOM_PORTCULLIS_ITEM.get(), 40, res, creative, 1.0);
            catalogCard(cards, "stakes", "walls", ModItems.KINGDOM_STAKES_ITEM.get(), 41, res, creative, 1.0);
            for (int i = 0; i < 5; i++) itemCard(cards, p, KingdomCosts.TRAP_IDS[i], "walls", HearthService.trapItem(i), 30 + i, money, null, 0);
            boolean rift = com.wavesurvivor.horde.rift.RiftManager.isActive();
            itemCard(cards, p, "siege_catapult", "defense", ModItems.SIEGE_CATAPULT_ITEM.get(), 25, money, rift ? null : "build.lock.rift", 0);
            itemCard(cards, p, "siege_ballista", "defense", ModItems.SIEGE_BALLISTA_ITEM.get(), 26, money, rift ? null : "build.lock.rift", 0);
            // Brasier : Monnaie + Bois + Pierre
            ListTag bl = new ListTag();
            int bp = KingdomDefenses.itemPriceFor(p, 24);
            bl.add(cost(Res.MONEY, bp, creative ? bp : money));
            bl.add(cost(Res.WOOD, KingdomDefenses.brazierWood(), creative ? 9999 : res[Res.WOOD.ordinal()]));
            bl.add(cost(Res.STONE, KingdomDefenses.brazierStone(), creative ? 9999 : res[Res.STONE.ordinal()]));
            cards.add(card("offering_brazier", "utility", itemId(ModItems.OFFERING_BRAZIER_ITEM.get()), -1, 24, bl, 0, null, 0));
            boolean builder = com.wavesurvivor.horde.kingdom.KingdomRoles.has(p, com.wavesurvivor.horde.kingdom.KingdomRoles.Role.BUILDER);
            itemCard(cards, p, "demolition_charge", "utility", ModItems.DEMOLITION_CHARGE.get(), 22, money, builder ? null : "build.lock.builder", 0);
            itemCard(cards, p, "kingdom_compass", "utility", ModItems.KINGDOM_COMPASS.get(), 23, money, null, 0);
            int unit = KingdomDefenses.repairUnitFor(p);
            for (KingdomDefenses.Built b : KingdomDefenses.kingdomBuilt()) built.add(builtTag(b));
            int[] q = KingdomDefenses.kingdomRepairQuote(p);
            t.putInt("repairAll", q[1]);
            t.putInt("repairUnit", unit);
            BlockPos c = KingdomManager.center();
            if (c != null) t.putLong("zoneCenter", c.asLong());
            t.putInt("zoneRadius", com.wavesurvivor.horde.kingdom.KingdomClaim.radius());
            t.putBoolean("zoneCircle", com.wavesurvivor.horde.kingdom.KingdomClaim.isCircle());
        } else {
            Hearth h = hearthOf(p, ctx);
            if (h == null) return null;
            int[] r = h.reserve.toArray();
            System.arraycopy(r, 0, res, 0, Math.min(r.length, res.length));
            double m = BuildingCatalog.hearthMultiplier();
            boolean creative = p.isCreative();
            int[] s = HearthService.slots(h);
            t.putString("title", h.name);
            t.putString("levelLine", WSLang.t("build.hearth_level", h.level));
            t.putString("slotLine", WSLang.t("build.slots", s[0], s[1]));
            t.putString("garrisonLine", WSLang.t("build.garrison", KingdomDefenses.hearthBarracks(h.buildingOwner()).stream().mapToInt(KingdomDefenses.HearthBarracks::soldiers).sum(),
                    HearthService.cfg().level(h.level).garrison));
            Map<DefenseBlock.Kind, Integer> counts = new HashMap<>();
            for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) counts.merge(d.kind(), 1, Integer::sum);
            for (DefenseBlock.Kind k : DefenseBlock.Kind.values()) {
                ListTag cl = new ListTag();
                for (KingdomCosts.Cost c : KingdomCosts.cost(KingdomCosts.id(k), m)) cl.add(cost(c.res(), c.count(), creative ? c.count() : h.reserve.get(c.res())));
                String lock = HearthService.refusal(h, k);
                int arg = HearthService.ownMax(k) > 0 ? HearthService.ownMax(k) : k == DefenseBlock.Kind.COLLECTOR ? s[3]
                        : k == DefenseBlock.Kind.BARRACKS ? 2 : k == DefenseBlock.Kind.ARCANE ? 4 : k == DefenseBlock.Kind.WATCHTOWER ? 1 : s[1];
                cards.add(card(KingdomCosts.id(k), category(k), itemId(kindItem(k).getItem()), k.ordinal(), 10 + k.ordinal(), cl, counts.getOrDefault(k, 0), lockKey(lock), arg));
            }
            hearthItemCard(cards, h, "rampart", "walls", ModItems.KINGDOM_RAMPART_ITEM.get(), 20, m, creative);
            hearthItemCard(cards, h, "portcullis", "walls", ModItems.KINGDOM_PORTCULLIS_ITEM.get(), 40, m, creative);
            hearthItemCard(cards, h, "stakes", "walls", ModItems.KINGDOM_STAKES_ITEM.get(), 41, m, creative);
            for (int i = 0; i < 5; i++) hearthItemCard(cards, h, KingdomCosts.TRAP_IDS[i], "walls", HearthService.trapItem(i), 30 + i, m, creative);
            for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
                built.add(builtTag(new KingdomDefenses.Built(d.pos(), d.kind(), d.level(), d.variant(),
                        HearthService.defenseHp(h, d.pos(), d.kind(), d.level()), HearthService.defenseMaxHp(d.kind(), d.level()))));
            }
            t.putInt("repairAll", HearthService.repairAllQuote(h));
            t.putInt("repairUnit", HearthService.repairChunkCost());
            t.putInt("spentTraps", h.spentTraps.size());
            t.putInt("rearmCost", HearthService.rearmCost(h));
            t.putLong("zoneCenter", h.core.asLong());
            t.putInt("zoneRadius", HearthService.radius(h));
            t.putBoolean("zoneCircle", true);
        }
        t.putIntArray("res", res);
        t.put("cards", cards);
        t.put("built", built);
        return t;
    }

    private static String lockKey(String refusal) {
        if (refusal == null) return null;
        return switch (refusal) {
            case "hearth.err.slots", "hearth.err.gleaners" -> "build.lock.max";
            case "hearth.err.barracks", "hearth.err.arcane" -> "build.lock.level";
            case "hearth.err.watch_one", "hearth.err.own_max" -> "build.lock.max";
            default -> refusal;
        };
    }

    private static String category(DefenseBlock.Kind k) {
        return switch (k) {
            case ARCHER, MAGE -> "defense";
            case SHRINE, BARRACKS, WORKSHOP -> "support";
            case COLLECTOR -> "economy";
            case BALLISTA, MORTAR, FLAME, WATCHTOWER, ARCANE -> "defense";
            case INFIRMARY, ALARM_BELL, GARRISON_BANNER -> "support";
            case SAWMILL, QUARRY, MINE, MARKET -> "economy";
            case WAREHOUSE, RECALL_BEACON, BLESSING_ALTAR -> "utility";
        };
    }

    private static CompoundTag builtTag(KingdomDefenses.Built b) {
        CompoundTag e = new CompoundTag();
        e.putLong("pos", b.pos().asLong());
        e.putInt("kind", b.kind().ordinal());
        e.putInt("level", b.level());
        e.putString("variant", b.variant());
        e.putFloat("hp", b.hp());
        e.putFloat("max", b.max());
        return e;
    }

    private static void itemCard(ListTag cards, ServerPlayer p, String id, String cat, Item it, int code, int money, String lock, int arg) {
        int price = KingdomDefenses.itemPriceFor(p, code);
        ListTag cl = new ListTag();
        cl.add(cost(Res.MONEY, price, p.isCreative() ? price : money));
        CompoundTag c = card(id, cat, itemId(it), -1, code, cl, 0, lock, arg);
        if (code == 20) c.putInt("qty", KingdomCosts.count("rampart"));
        cards.add(c);
    }

    /** Carte d'objet payé au prix du catalogue (plusieurs ressources) : Herse, Pieux. */
    private static void catalogCard(ListTag cards, String id, String cat, Item it, int code, int[] res, boolean creative, double m) {
        ListTag cl = new ListTag();
        for (KingdomCosts.Cost c : KingdomCosts.cost(id)) cl.add(cost(c.res(), c.count(), creative ? c.count() : res[c.res().ordinal()]));
        CompoundTag c = card(id, cat, itemId(it), -1, code, cl, 0, null, 0);
        c.putInt("qty", KingdomCosts.count(id));
        cards.add(c);
    }

    private static void hearthItemCard(ListTag cards, Hearth h, String id, String cat, Item it, int code, double m, boolean creative) {
        ListTag cl = new ListTag();
        for (KingdomCosts.Cost c : KingdomCosts.cost(id, m)) cl.add(cost(c.res(), c.count(), creative ? c.count() : h.reserve.get(c.res())));
        CompoundTag c = card(id, cat, itemId(it), -1, code, cl, 0, null, 0);
        if (code == 20 || code == 40) c.putInt("qty", KingdomCosts.count(id));
        cards.add(c);
    }

    // ─── Actions ───

    public static void action(ServerPlayer p, String ctx, String action, String arg, long posLong) {
        boolean kingdom = "kingdom".equals(ctx);
        Hearth h = kingdom ? null : hearthOf(p, ctx);
        if (kingdom ? !kingdomOk(p) : h == null) return;
        BlockPos pos = BlockPos.of(posLong);
        switch (action) {
            case "buy" -> {
                int code;
                try { code = Integer.parseInt(arg); } catch (NumberFormatException e) { return; }
                if (kingdom) KingdomDefenses.buy(p, code);
                else HearthService.buyItem(p, h, code);
            }
            case "start" -> {   // choisir une défense à poser : l'hologramme s'ouvre côté client
                DefenseBlock.Kind k;
                try { k = DefenseBlock.Kind.values()[Integer.parseInt(arg)]; } catch (Exception e) { return; }
                String why = kingdom ? KingdomDefenses.kingdomLock(k) : HearthService.refusal(h, k);
                if (why != null) { p.displayClientMessage(Component.literal(WSLang.t(lockKey(why), kingdom ? KingdomDefenses.archerLimit() : HearthService.slots(h)[1])), true); break; }
                startPlacement(p, ctx, k, null);
                return;
            }
            case "move" -> {
                KingdomDefenses.Carried c;
                if (kingdom) c = KingdomDefenses.kingdomPickUp(p, pos);
                else {
                    if (h.id.equals(com.wavesurvivor.horde.invasion.InvasionManager.activeHearth())) { p.displayClientMessage(Component.literal(WSLang.t("hearth.repair_during_assault")), true); break; }
                    c = KingdomDefenses.hearthPickUp((ServerLevel) p.level(), pos, h.buildingOwner());
                }
                if (c == null) { p.displayClientMessage(Component.literal(WSLang.t("build.err.move")), true); break; }
                if (h != null) HearthService.changed(p.getServer(), h);
                startPlacement(p, ctx, c.kind(), c);
                return;
            }
            case "repair" -> {
                if (kingdom) KingdomDefenses.repairFromBuild(p, pos);
                else for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner()))
                    if (d.pos().equals(pos)) HearthService.repairOne(p, h, pos, d.kind(), d.level());
            }
            case "repair_all" -> {
                if (kingdom) KingdomDefenses.repairAll(p);
                else HearthService.repairAllFrom(p, h);
            }
            case "sheet" -> { KingdomDefenses.sendSheet(p, pos); return; }
            case "rearm" -> { if (h != null) HearthService.rearm(p.getServer(), h, p); }
            default -> { return; }
        }
        refresh(p, ctx);
    }

    private static void startPlacement(ServerPlayer p, String ctx, DefenseBlock.Kind k, KingdomDefenses.Carried carried) {
        PENDING.put(p.getUUID(), new Pending(ctx, k, carried));
        long center;
        int radius;
        boolean circle;
        if ("kingdom".equals(ctx)) {
            BlockPos c = KingdomManager.center();
            center = c == null ? p.blockPosition().asLong() : c.asLong();
            radius = com.wavesurvivor.horde.kingdom.KingdomClaim.radius();
            circle = com.wavesurvivor.horde.kingdom.KingdomClaim.isCircle();
        } else {
            Hearth h = hearthOf(p, ctx);
            center = h.core.asLong();
            radius = HearthService.radius(h);
            circle = true;
        }
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new BuildPackets.StartPlace(ctx, k.ordinal(), carried != null, center, radius, circle, RANGE[k.ordinal()]));
    }

    /** Clic de pose (hologramme) : tout est revérifié ; la défense déplacée reprend son niveau. */
    public static void place(ServerPlayer p, long posLong) {
        Pending pd = PENDING.get(p.getUUID());
        if (pd == null) return;
        BlockPos pos = BlockPos.of(posLong);
        if (p.blockPosition().distSqr(pos) > 24 * 24) { result(p, false, "build.err.far"); return; }
        String err;
        if ("kingdom".equals(pd.ctx())) err = KingdomDefenses.kingdomPlace(p, pd.kind(), pos, pd.carried());
        else {
            Hearth h = hearthOf(p, pd.ctx());
            err = h == null ? "hearth.not_member" : HearthService.place(p, h, pd.kind(), pos, pd.carried());
        }
        if (err != null) { result(p, false, err); return; }
        PENDING.remove(p.getUUID());
        p.level().playSound(null, pos, net.minecraft.sounds.SoundEvents.ANVIL_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 0.7f, 1.2f);
        result(p, true, null);
    }

    private static void result(ServerPlayer p, boolean ok, String err) {
        if (err != null && !err.isEmpty()) p.displayClientMessage(Component.literal(WSLang.t(err)), true);
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new BuildPackets.PlaceResult(ok));
    }

    /** Pose annulée (Échap, clic droit, déconnexion) : une défense déplacée retourne à sa place (sinon elle est rendue en objet). */
    public static void cancel(ServerPlayer p) {
        Pending pd = PENDING.remove(p.getUUID());
        if (pd == null || pd.carried() == null) return;
        KingdomDefenses.Carried c = pd.carried();
        String err;
        if ("kingdom".equals(pd.ctx())) err = KingdomDefenses.kingdomPlace(p, c.kind(), c.from(), c);
        else {
            Hearth h = hearthOf(p, pd.ctx());
            err = h == null ? "x" : HearthService.place(p, h, c.kind(), c.from(), c);
        }
        if (err != null) {
            ItemStack it = kindItem(c.kind());
            if (!p.getInventory().add(it)) p.drop(it, false);
            p.displayClientMessage(Component.literal(WSLang.t("build.moved_back_item")), true);
        }
    }

    public static void logout(ServerPlayer p) { cancel(p); }

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.wavesurvivor.WaveSurvivorMod.MODID)
    public static final class BuildEvents {
        private BuildEvents() {}

        /** Déconnexion pendant une pose : la défense déplacée retourne à sa place. */
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void buildLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
            if (e.getEntity() instanceof ServerPlayer sp) logout(sp);
        }
    }
}
