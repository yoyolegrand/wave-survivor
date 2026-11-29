package com.wavesurvivor.horde.rift;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 2.2 — THÈME PAR HORDE DE LA FAILLE.
 * <ul>
 *   <li>{@code blockSwaps} (réglages {@code rift} de la horde) : « bloc → bloc » appliqué au moment de poser l'île, la forteresse, le pont et
 *   les îlots. Les propriétés du bloc d'origine (facing, half, type, lit…) sont gardées quand le bloc d'arrivée les a. Une clé avec état
 *   (« minecraft:end_rod[facing=up] ») ne remplace que cet état exact. Absent ou vide : rien ne change. Les plans du jar ne sont jamais modifiés.</li>
 *   <li>Plans supplémentaires lus dans {@code config/wavesurvivor/rift/} (fortress_&lt;id&gt;.json, island_&lt;nom&gt;.json), seulement pour de
 *   nouveaux identifiants (un fichier qui porte le nom d'un plan du jar est ignoré, avec un avertissement).</li>
 * </ul>
 */
public final class RiftSwaps {

    private RiftSwaps() {}

    private static Map<String, String> source;
    private static final Map<Block, Block> BLOCKS = new HashMap<>();
    private static final Map<BlockState, BlockState> EXACT = new HashMap<>();

    /** Prend les remplacements de la horde Faille active (appelé à l'ouverture et à la reprise). */
    static void load(HordeConfigMultiData.RiftSettings rs) {
        Map<String, String> m = rs != null ? rs.blockSwaps : null;
        if (m == source) return;
        source = m;
        BLOCKS.clear();
        EXACT.clear();
        if (m == null) return;
        for (Map.Entry<String, String> e : m.entrySet()) {
            try {
                ResourceLocation to = ResourceLocation.tryParse(e.getValue().trim());
                if (to == null || !BuiltInRegistries.BLOCK.containsKey(to)) { warn(e.getValue()); continue; }
                Block target = BuiltInRegistries.BLOCK.get(to);
                String k = e.getKey().trim();
                if (k.contains("[")) {
                    BlockState from = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), k, false).blockState();
                    EXACT.put(from, carry(from, target.defaultBlockState()));
                } else {
                    ResourceLocation fr = ResourceLocation.tryParse(k);
                    if (fr == null || !BuiltInRegistries.BLOCK.containsKey(fr)) { warn(k); continue; }
                    BLOCKS.put(BuiltInRegistries.BLOCK.get(fr), target);
                }
            } catch (Exception ex) {
                warn(e.getKey() + " → " + e.getValue());
            }
        }
        WaveSurvivorMod.LOGGER.info("[Faille] Remplacements de blocs : {} bloc(s), {} état(s).", BLOCKS.size(), EXACT.size());
    }

    private static void warn(String what) {
        WaveSurvivorMod.LOGGER.warn("[Faille] blockSwaps : bloc inconnu « {} » (ignoré).", what);
    }

    /** Le bloc à poser à la place de {@code st} (lui-même s'il n'est pas remplacé). */
    public static BlockState sw(BlockState st) {
        if (st == null || (BLOCKS.isEmpty() && EXACT.isEmpty())) return st;
        BlockState ex = EXACT.get(st);
        if (ex != null) return ex;
        Block to = BLOCKS.get(st.getBlock());
        return to == null ? st : carry(st, to.defaultBlockState());
    }

    /** Recopie les propriétés de {@code from} que {@code to} possède aussi (même nom, valeur acceptée). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState carry(BlockState from, BlockState to) {
        for (Property<?> p : from.getProperties()) {
            Property q = to.getBlock().getStateDefinition().getProperty(p.getName());
            if (q == null) continue;
            String v = ((Property) p).getName(from.getValue(p));
            var val = q.getValue(v);
            if (val.isPresent()) to = to.setValue(q, (Comparable) val.get());
        }
        return to;
    }

    // ─── Plans de la config ───

    private static final Set<String> WARNED = new HashSet<>();

    public static Path dir() { return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("rift"); }

    /**
     * Ouvre un plan : celui du jar s'il porte un nom du mod ({@code builtin}), sinon celui de config/wavesurvivor/rift/. Un fichier de la
     * config qui porte le nom d'un plan du jar est ignoré (avertissement une fois). null si introuvable.
     */
    static InputStream open(String file, boolean builtin) throws java.io.IOException {
        Path f = dir().resolve(file);
        if (builtin) {
            if (Files.exists(f) && WARNED.add(file))
                WaveSurvivorMod.LOGGER.warn("[Faille] config/wavesurvivor/rift/{} porte le nom d'un plan du mod : ignoré (choisis un autre identifiant).", file);
            return RiftSwaps.class.getResourceAsStream("/data/wavesurvivor/rift/" + file);
        }
        return Files.exists(f) ? Files.newInputStream(f) : null;
    }
}
