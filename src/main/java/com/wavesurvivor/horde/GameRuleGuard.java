package com.wavesurvivor.horde;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.3 — RÈGLES DE JEU CHANGÉES LE TEMPS D'UNE PARTIE (cycle jour / nuit, keepInventory), avec leur valeur d'origine
 * ENREGISTRÉE DANS LE MONDE.
 * Avant, la valeur d'origine n'était gardée qu'en mémoire : quitter le jeu (ou un plantage) pendant un Kingdom ou une horde
 * « Nuit éternelle » laissait {@code doDaylightCycle} à false pour toujours. Le temps ne passait plus, dormir ne faisait plus
 * passer la nuit, et la production quotidienne des foyers ne tombait plus. Au démarrage du serveur, toute règle encore
 * suspendue reprend sa valeur d'origine (une partie reprise la suspend de nouveau, avec la bonne valeur d'origine).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class GameRuleGuard extends SavedData {

    private static final String NAME = "wavesurvivor_rule_guard";
    /** Règle → valeur d'origine (présente = règle actuellement modifiée par le mod). */
    private final CompoundTag saved = new CompoundTag();

    private static GameRuleGuard data(MinecraftServer srv) {
        return srv.overworld().getDataStorage().computeIfAbsent(GameRuleGuard::load, GameRuleGuard::new, NAME);
    }

    private static GameRuleGuard load(CompoundTag t) {
        GameRuleGuard g = new GameRuleGuard();
        g.saved.merge(t.getCompound("saved"));
        return g;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("saved", saved.copy());
        return t;
    }

    /** Fixe une règle pour la partie ; la valeur d'origine n'est notée qu'une fois (pas écrasée par une 2e suspension). */
    public static void set(MinecraftServer srv, GameRules.Key<GameRules.BooleanValue> key, boolean value) {
        if (srv == null) return;
        GameRuleGuard g = data(srv);
        var rule = srv.getGameRules().getRule(key);
        if (!g.saved.contains(key.getId())) {
            g.saved.putBoolean(key.getId(), rule.get());
            g.setDirty();
        }
        rule.set(value, srv);
    }

    /** Rend sa valeur d'origine à une règle fixée par {@link #set} (sans effet si elle n'a pas été fixée). */
    public static void restore(MinecraftServer srv, GameRules.Key<GameRules.BooleanValue> key) {
        if (srv == null) return;
        GameRuleGuard g = data(srv);
        if (!g.saved.contains(key.getId())) return;
        srv.getGameRules().getRule(key).set(g.saved.getBoolean(key.getId()), srv);
        g.saved.remove(key.getId());
        g.setDirty();
    }

    /** Démarrage : aucune partie n'est en cours, les règles restées suspendues (jeu quitté en pleine partie) sont rendues. */
    @SubscribeEvent
    public static void onRuleGuardServerStarted(ServerStartedEvent e) {
        MinecraftServer srv = e.getServer();
        GameRuleGuard g = data(srv);
        if (g.saved.isEmpty()) return;
        for (var key : java.util.List.of(GameRules.RULE_DAYLIGHT, GameRules.RULE_KEEPINVENTORY, GameRules.RULE_NATURAL_REGENERATION)) {
            if (!g.saved.contains(key.getId())) continue;
            WaveSurvivorMod.LOGGER.info("[Règles] {} remis à {} (partie interrompue)", key.getId(), g.saved.getBoolean(key.getId()));
            restore(srv, key);
        }
    }
}
