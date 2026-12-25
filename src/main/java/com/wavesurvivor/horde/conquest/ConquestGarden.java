package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * 2.2 — ÉVÉNEMENTS DU JARDIN de la Conquête (facultatifs, un par forteresse au plus, en plus du coffre caché) :
 * <ul>
 *   <li><b>Esprit égaré</b> : un esprit (Allay) flotte près du bassin ; clic droit → toute l'équipe est soignée et choisit une bénédiction ;</li>
 *   <li><b>Gardiens du jardin</b> : en entrant dans le jardin, des monstres du thème surgissent autour du bassin (dont un élite) ;
 *   vaincus, ils laissent du butin du palier au-dessus et des Sceaux ;</li>
 *   <li><b>Fontaine aux vœux</b> : clic droit sur la colonne du bassin contre 5 Sceaux (3 vœux par forteresse) : soins, objets,
 *   bénédiction… ou rien.</li>
 * </ul>
 * Chance qu'il y ait un événement : réglage « gardenEvent » du plan des étages (70 % par défaut).
 */
final class ConquestGarden {

    private ConquestGarden() {}

    enum Kind { NONE, SPIRIT, AMBUSH, FOUNTAIN }

    private static final Random RNG = new Random();
    private static final String SEAL = "wavesurvivor:conquest_seal";
    private static final int WISH_COST = 5, WISHES = 3;

    private static Kind kind = Kind.NONE;
    private static ConquestFortress fort;
    private static UUID spirit;
    private static final List<UUID> GUARDS = new ArrayList<>();
    private static boolean entered, ambushDone;
    private static int wishes;

    static void clear() {
        fishDone = false;
        kind = Kind.NONE;
        fort = null;
        spirit = null;
        GUARDS.clear();
        entered = ambushDone = false;
        wishes = 0;
    }

    /** Début d'une forteresse : tirage de l'événement du jardin. */
    static void begin(ServerLevel l, ConquestFortress f) {
        clear();
        fort = f;
        if (f.gen.model != null && !"garden".equals(f.gen.annex)) return;   // 2.3 : en montagne, seulement si l'annexe tirée est le jardin
        var lo = ConquestRules.cfg().layout;
        int chance = lo != null && lo.has("gardenEvent") ? lo.get("gardenEvent").getAsInt() : 70;
        if (RNG.nextInt(100) >= chance) return;
        kind = Kind.values()[1 + RNG.nextInt(3)];
        if (kind == Kind.SPIRIT) spawnSpirit(l);
    }

    // ─── Ambiance (2.2) : lucioles la nuit, papillons le jour, poissons dans le bassin, esprit qui flotte ───

    private static long amb;
    private static boolean fishDone;

    private static void ambience(ServerLevel l, List<ServerPlayer> team) {
        if (fort == null) return;
        amb++;
        chestHints(l, team);
        if (amb % 8 == 0) for (ServerPlayer p : team) islandAir(l, p);
        BlockPos c = center();
        if (!fishDone) { fishDone = true; spawnFish(l, c); }
        boolean near = false;
        for (ServerPlayer p : team) if (p.distanceToSqr(c.getX(), c.getY(), c.getZ()) < 50 * 50) { near = true; break; }
        if (!near) return;
        long day = l.getDayTime() % 24000;
        boolean night = day > 12800 && day < 23200;
        if (amb % 4 == 0) {
            for (int k = 0; k < 3; k++) {
                double a = RNG.nextDouble() * Math.PI * 2, rr = Math.sqrt(RNG.nextDouble());
                double x = c.getX() + 0.5 + Math.cos(a) * rr * 17, z = c.getZ() + 0.5 + Math.sin(a) * rr * 23;
                double y = c.getY() + 0.4 + RNG.nextDouble() * 2.6;
                if (!l.getBlockState(BlockPos.containing(x, y, z)).isAir()) continue;
                String th = fort.gen.theme.id;
                if ("rift".equals(th)) {   // 2.3 : lucioles violettes, jour et nuit
                    l.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.78f, 0.56f, 1f), 0.8f), x, y, z, 1, 0.05, 0.05, 0.05, 0);
                    if (RNG.nextInt(5) == 0) l.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.1, 0.1, 0.1, 0.005);
                    continue;
                }
                if ("nether".equals(th)) {   // 2.3 : braises qui montent de la fontaine de lave
                    l.sendParticles(ParticleTypes.LAVA, c.getX() + 0.5 + RNG.nextGaussian() * 2, c.getY() + 0.2, c.getZ() + 0.5 + RNG.nextGaussian() * 2, 1, 0, 0, 0, 0);
                    l.sendParticles(ParticleTypes.SMALL_FLAME, x, y, z, 1, 0.05, 0.2, 0.05, 0.01);
                    continue;
                }
                if (night) {   // luciole : point vert-jaune qui s'allume et s'éteint
                    l.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.8f, 1f, 0.3f), 0.8f), x, y, z, 1, 0.05, 0.05, 0.05, 0);
                    if (RNG.nextInt(6) == 0) l.sendParticles(ParticleTypes.GLOW, x, y, z, 1, 0.1, 0.1, 0.1, 0.005);
                } else if (k == 0) {   // papillon : deux ailes colorées côte à côte qui battent
                    float[][] cols = {{1f, 0.55f, 0.1f}, {0.3f, 0.6f, 1f}, {1f, 1f, 1f}, {1f, 0.85f, 0.2f}, {0.85f, 0.4f, 1f}};
                    float[] col = cols[RNG.nextInt(cols.length)];
                    var wing = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(col[0], col[1], col[2]), 0.7f);
                    double w = (amb / 4) % 2 == 0 ? 0.12 : 0.06;
                    l.sendParticles(wing, x - w, y, z, 1, 0, 0, 0, 0);
                    l.sendParticles(wing, x + w, y, z, 1, 0, 0, 0, 0);
                } else if (RNG.nextInt(3) == 0) {   // pétales qui tombent des arbres
                    l.sendParticles(ParticleTypes.CHERRY_LEAVES, x, y + 2.5, z, 1, 0.3, 0.1, 0.3, 0);
                }
            }
        }
        // L'esprit égaré flotte doucement et tourne sur lui-même
        if (spirit != null && l.getEntity(spirit) instanceof net.minecraft.world.entity.LivingEntity a) {
            double by = c.getY() + 1.2 + 0.3 * Math.sin(amb * 0.08);
            a.setPos(c.getX() + 4.5 + 0.25 * Math.cos(amb * 0.03), by, c.getZ() + 0.5 + 0.25 * Math.sin(amb * 0.03));
            a.setYRot((amb * 2) % 360);
            a.setYHeadRot(a.getYRot());
            if (amb % 6 == 0) l.sendParticles(ParticleTypes.END_ROD, a.getX(), a.getY() + 0.3, a.getZ(), 1, 0.1, 0.1, 0.1, 0.01);
        }
    }

    /** 2.3.1 — Air de l'île : deux ou trois particules discrètes du thème autour d'un joueur à ciel ouvert (rien dans la forteresse). */
    private static void islandAir(ServerLevel l, ServerPlayer p) {
        if (!l.canSeeSky(p.blockPosition().above(2))) return;
        var type = switch (fort.gen.theme.id) {
            case "frost" -> ParticleTypes.SNOWFLAKE;
            case "nether" -> ParticleTypes.CRIMSON_SPORE;
            case "desert" -> ParticleTypes.WHITE_ASH;
            case "rift" -> ParticleTypes.REVERSE_PORTAL;
            default -> ParticleTypes.SPORE_BLOSSOM_AIR;
        };
        for (int k = 0; k < 2 + RNG.nextInt(2); k++)
            l.sendParticles(p, type, false, p.getX() + RNG.nextGaussian() * 9, p.getY() + 2 + RNG.nextDouble() * 6, p.getZ() + RNG.nextGaussian() * 9, 1, 0.4, 0.4, 0.4, 0.01);
    }

    /**
     * 2.3 — Coffre caché du jardin : tant qu'il n'est pas déterré (bloc qui le recouvre encore là), des particules sortent du sol
     * au-dessus : étincelles vertes, une colonne lumineuse qui monte et quelques reflets dorés, visibles de loin.
     */
    private static void chestHints(ServerLevel l, List<ServerPlayer> team) {
        for (int[] c : fort.gen.gardenChests) {
            BlockPos cp = fort.world(c[0], c[1], c[2]), cover = cp.above();
            if (l.getBlockState(cover).isAir()) continue;   // déterré : plus d'indice
            boolean near = false;
            for (ServerPlayer p : team) if (p.distanceToSqr(cp.getX(), cp.getY(), cp.getZ()) < 48 * 48) { near = true; break; }
            if (!near) continue;
            double x = cover.getX() + 0.5, y = cover.getY() + 1.05, z = cover.getZ() + 0.5;
            l.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 4, 0.35, 0.1, 0.35, 0);
            l.sendParticles(ParticleTypes.END_ROD, x, y + 0.2, z, 2, 0.1, 0.4, 0.1, 0.03);
            if (amb % 2 == 0) l.sendParticles(ParticleTypes.WAX_ON, x, y + 0.3, z, 3, 0.3, 0.3, 0.3, 0.05);
        }
    }

    /** Quelques poissons tropicaux dans le bassin, s'il est rempli d'eau. */
    private static void spawnFish(ServerLevel l, BlockPos c) {
        int[][] spots = {{1, 1}, {-1, -1}, {1, -1}, {-1, 1}};
        int n = 0;
        for (int[] s : spots) {
            if (n >= 3) break;
            BlockPos w = c.offset(s[0], -1, s[1]);
            if (!l.getBlockState(w).is(net.minecraft.world.level.block.Blocks.WATER)) continue;
            var fish = EntityType.TROPICAL_FISH.create(l);
            if (fish == null) continue;
            fish.moveTo(w.getX() + 0.5, w.getY() + 0.2, w.getZ() + 0.5, RNG.nextFloat() * 360, 0);
            fish.finalizeSpawn(l, l.getCurrentDifficultyAt(w), net.minecraft.world.entity.MobSpawnType.EVENT, null, null);
            fish.setPersistenceRequired();
            fish.setInvulnerable(true);
            fish.getPersistentData().putBoolean("ws_horde_unit", true);   // retiré avec les restes de partie
            l.addFreshEntity(fish);
            n++;
        }
    }

    /** Test : impose un événement (le jardin est remis à neuf : on peut y rentrer à nouveau). */
    static boolean force(ServerLevel l, ConquestFortress f, String ev) {
        Kind k = switch (ev) {
            case "spirit" -> Kind.SPIRIT;
            case "ambush" -> Kind.AMBUSH;
            case "fountain" -> Kind.FOUNTAIN;
            default -> null;
        };
        if (k == null) return false;
        if (spirit != null && l.getEntity(spirit) != null) l.getEntity(spirit).discard();
        clear();
        fort = f;
        kind = k;
        if (k == Kind.SPIRIT) spawnSpirit(l);
        return true;
    }

    private static BlockPos center() { return fort.world(fort.gen.gardenX, FortressGen.G, fort.gen.gardenZ); }

    /** Le joueur est-il dans le jardin (ellipse autour du bassin, au niveau du sol) ? */
    static boolean inGarden(ServerPlayer p) {
        if (fort == null) return false;
        BlockPos c = center();
        int[] b = fort.gen.gardenBox;   // 2.3 : jardin du thème (enclos rectangulaire)
        if (b != null) {
            BlockPos a = fort.world(b[0], FortressGen.G, b[1]), e = fort.world(b[2], FortressGen.G, b[3]);
            return p.getX() >= a.getX() - 1 && p.getX() <= e.getX() + 2 && p.getZ() >= a.getZ() - 1 && p.getZ() <= e.getZ() + 2
                    && p.getY() > c.getY() - 3 && p.getY() < c.getY() + 14;
        }
        double dx = (p.getX() - c.getX() - 0.5) / 19.0, dz = (p.getZ() - c.getZ() - 0.5) / 26.0;
        return dx * dx + dz * dz <= 1 && p.getY() > c.getY() - 3 && p.getY() < c.getY() + 12;
    }

    // ─── Esprit égaré ───

    private static void spawnSpirit(ServerLevel l) {
        Allay a = EntityType.ALLAY.create(l);
        if (a == null) { kind = Kind.NONE; return; }
        BlockPos c = center();
        a.moveTo(c.getX() + 4.5, c.getY() + 1.2, c.getZ() + 0.5, 270f, 0f);
        a.setNoAi(true);
        a.setInvulnerable(true);
        a.setPersistenceRequired();
        a.setSilent(false);
        a.setCustomName(WSLang.c("conquest.garden.spirit_name"));
        a.setCustomNameVisible(true);
        a.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, false, false));
        a.getPersistentData().putBoolean("ws_conquest_unit", true);
        l.addFreshEntity(a);
        spirit = a.getUUID();
    }

    /** Clic droit sur une entité : l'esprit ? (vrai = géré). */
    static boolean interact(ServerPlayer p, Entity target) {
        if (spirit == null || !target.getUUID().equals(spirit)) return false;
        ServerLevel l = p.serverLevel();
        spirit = null;
        int vw = ConquestRules.virtualWave(fort.n, Math.max(0, ConquestRun.floorIndex())) + 5;
        for (ServerPlayer q : l.players()) {
            if (!ConquestManager.member(q.getUUID()) || !q.isAlive() || q.isSpectator()) continue;
            q.heal(q.getMaxHealth());
            q.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
            com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(q, vw);
        }
        l.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 0.5, target.getZ(), 40, 0.4, 0.6, 0.4, 0.05);
        l.playSound(null, target.blockPosition(), SoundEvents.ALLAY_ITEM_GIVEN, SoundSource.NEUTRAL, 1f, 1.2f);
        target.discard();
        EventFeedPacket.toAll(l.getServer(), WSLang.c("conquest.garden.spirit_freed", p.getGameProfile().getName()), "minecraft:amethyst_shard",
                EventFeedPacket.BLESSING, true);
        return true;
    }

    // ─── Tick : entrée dans le jardin, embuscade ───

    static void tick(ServerLevel l, List<ServerPlayer> team) {
        ambience(l, team);
        if (fort == null || kind == Kind.NONE) return;
        if (!entered) {
            ServerPlayer in = null;
            for (ServerPlayer p : team) if (inGarden(p)) { in = p; break; }
            if (in == null) return;
            entered = true;
            String hint = switch (kind) {
                case SPIRIT -> spirit != null ? "conquest.garden.spirit_hint" : null;
                case AMBUSH -> "conquest.garden.ambush";
                case FOUNTAIN -> "conquest.garden.fountain_hint";
                default -> null;
            };
            if (hint != null) EventFeedPacket.toAll(l.getServer(), WSLang.c(hint, WISH_COST), kind == Kind.AMBUSH ? "minecraft:iron_sword" : "minecraft:flowering_azalea",
                    kind == Kind.AMBUSH ? EventFeedPacket.DANGER : EventFeedPacket.RESOURCE, kind == Kind.AMBUSH);
            if (kind == Kind.AMBUSH) ambush(l, team.size());
            return;
        }
        if (kind == Kind.AMBUSH && !ambushDone && !GUARDS.isEmpty()) {
            GUARDS.removeIf(id -> {
                Entity e = l.getEntity(id);
                return e == null || !e.isAlive();
            });
            if (GUARDS.isEmpty()) ambushWon(l);
        }
    }

    private static void ambush(ServerLevel l, int players) {
        List<HordeEntity> pool = ConquestRules.pool(ConquestRules.virtualWave(fort.n, Math.max(0, ConquestRun.floorIndex())));
        if (pool.isEmpty()) { ambushDone = true; return; }
        BlockPos c = center();
        int n = Math.min(6, 2 + Math.max(1, players));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n + RNG.nextDouble() * 0.4;
            BlockPos at = new BlockPos((int) Math.floor(c.getX() + 0.5 + Math.cos(a) * 7), c.getY(), (int) Math.floor(c.getZ() + 0.5 + Math.sin(a) * 9));
            for (int up = 0; up < 5 && !(l.getBlockState(at).getCollisionShape(l, at).isEmpty() && l.getBlockState(at.above()).getCollisionShape(l, at.above()).isEmpty()); up++)
                at = at.above();   // 2.3.1 : butte, muret ou tombe : on apparaît dessus
            boolean elite = i == 0;
            LivingEntity le = ConquestRun.spawnUnit(l, pool.get(RNG.nextInt(pool.size())), at, elite ? ConquestRules.cfg().eliteHpMult : 1,
                    elite ? ConquestRules.cfg().eliteDamageMult : 1, elite);
            if (le == null) continue;
            GUARDS.add(le.getUUID());
            l.sendParticles(ParticleTypes.LARGE_SMOKE, le.getX(), le.getY() + 1, le.getZ(), 15, 0.4, 0.8, 0.4, 0.02);
        }
        l.playSound(null, c, SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.5f, 0.8f);
        if (GUARDS.isEmpty()) ambushDone = true;
    }

    private static void ambushWon(ServerLevel l) {
        ambushDone = true;
        Vec3 at = Vec3.atCenterOf(center().above(1)).add(3, 0, 0);
        int tier = Math.min(3, ConquestLoot.tier(fort.n) + 1);
        for (int i = 0; i < 2; i++) drop(l, at, ConquestLoot.roll(tier, RNG));
        drop(l, at, ConquestLoot.stack(SEAL, 3 + RNG.nextInt(4)));
        l.playSound(null, BlockPos.containing(at), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f);
        EventFeedPacket.toAll(l.getServer(), WSLang.c("conquest.garden.ambush_won"), "minecraft:chest", EventFeedPacket.HORDE, true);
    }

    private static void drop(ServerLevel l, Vec3 at, ItemStack st) {
        if (st.isEmpty()) return;
        ItemEntity it = new ItemEntity(l, at.x, at.y, at.z, st);
        it.setDefaultPickUpDelay();
        l.addFreshEntity(it);
    }

    // ─── Fontaine aux vœux ───

    /** Clic droit sur un bloc : la colonne du bassin ? (vrai = géré). */
    static boolean useBlock(ServerPlayer p, BlockPos pos) {
        if (fort == null || kind != Kind.FOUNTAIN) return false;
        BlockPos c = center();
        if (pos.getX() != c.getX() || pos.getZ() != c.getZ() || pos.getY() < c.getY() - 1 || pos.getY() > c.getY() + 1) return false;
        if (wishes >= WISHES) {
            p.displayClientMessage(WSLang.c("conquest.garden.fountain_dry"), true);
            return true;
        }
        if (!takeSeals(p, WISH_COST)) {
            p.displayClientMessage(WSLang.c("conquest.garden.fountain_cost", WISH_COST), true);
            return true;
        }
        wishes++;
        ServerLevel l = p.serverLevel();
        Vec3 at = Vec3.atCenterOf(c.above(1));
        l.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 30, 1.2, 0.3, 1.2, 0.1);
        l.playSound(null, c, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.5f, 1f);
        int r = RNG.nextInt(100);
        String key;
        if (r < 35) {   // soins et regain
            p.heal(p.getMaxHealth());
            p.getFoodData().eat(20, 1f);
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 1));
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 1));
            key = "conquest.garden.wish_heal";
        } else if (r < 65) {   // objets du palier au-dessus
            int tier = Math.min(3, ConquestLoot.tier(fort.n) + 1);
            drop(l, at.add(1.5, 0, 0), ConquestLoot.roll(tier, RNG));
            key = "conquest.garden.wish_item";
        } else if (r < 85) {   // bénédiction
            com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, ConquestRules.virtualWave(fort.n, Math.max(0, ConquestRun.floorIndex())) + 8);
            key = "conquest.garden.wish_bless";
        } else if (r < 93) {   // les Sceaux reviennent, doublés
            drop(l, at.add(1.5, 0, 0), ConquestLoot.stack(SEAL, WISH_COST * 2));
            key = "conquest.garden.wish_seals";
        } else key = "conquest.garden.wish_lost";
        p.displayClientMessage(WSLang.c(key), false);
        if (wishes >= WISHES) p.sendSystemMessage(WSLang.c("conquest.garden.fountain_dry"));
        return true;
    }

    private static boolean takeSeals(ServerPlayer p, int n) {
        var inv = p.getInventory();
        int have = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(SEAL)) have += st.getCount();
        }
        if (have < n) return false;
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty() || !BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(SEAL)) continue;
            int k = Math.min(n, st.getCount());
            st.shrink(k);
            n -= k;
        }
        p.inventoryMenu.broadcastChanges();
        return true;
    }
}
