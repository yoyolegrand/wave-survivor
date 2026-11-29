package com.wavesurvivor;

import org.junit.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * 2.2 — L'EventBus de Forge génère pour chaque @SubscribeEvent une classe nommée
 * {@code <paquet du gestionnaire>.__<NomSimpleDeClasse>_<méthode>_<Événement>}. Deux gestionnaires du même paquet avec le même nom simple
 * de classe (ex. deux classes internes « Events »), la même méthode et le même type d'événement obtiennent la MÊME classe générée : le
 * second reçoit celle du premier → ClassCastException au premier événement (crash « PstCompat$Events cannot be cast to
 * PmmoCompat$Events »). Ce test lit le bytecode compilé (rien n'est chargé ni initialisé) et échoue s'il trouve une telle collision.
 */
public class EventHandlerNameCollisionTest {

    private static final String SUBSCRIBE = "Lnet/minecraftforge/eventbus/api/SubscribeEvent;";

    /** Collisions trouvées dans un dossier de classes : clé générée → gestionnaires (classe#méthode). */
    public static Map<String, List<String>> scan(Path classes) throws IOException {
        Map<String, List<String>> byKey = new TreeMap<>();
        try (Stream<Path> files = Files.walk(classes)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                try (InputStream in = Files.newInputStream(p)) {
                    new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                        String owner;

                        @Override
                        public void visit(int version, int access, String name, String sig, String sup, String[] itf) { owner = name; }

                        @Override
                        public MethodVisitor visitMethod(int access, String mName, String desc, String sig, String[] exc) {
                            return new MethodVisitor(Opcodes.ASM9) {
                                @Override
                                public AnnotationVisitor visitAnnotation(String ad, boolean visible) {
                                    Type[] args = Type.getArgumentTypes(desc);
                                    if (SUBSCRIBE.equals(ad) && args.length == 1) {
                                        String pkg = owner.contains("/") ? owner.substring(0, owner.lastIndexOf('/')) : "";
                                        String key = pkg.replace('/', '.') + ".__" + simple(owner) + "_" + mName + "_" + simple(args[0].getInternalName());
                                        byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(owner.replace('/', '.') + "#" + mName);
                                    }
                                    return null;
                                }
                            };
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
            }
        }
        byKey.values().removeIf(l -> l.size() < 2);
        return byKey;
    }

    /** Nom simple comme Class.getSimpleName() : après le dernier « / » et le dernier « $ ». */
    private static String simple(String internal) {
        String s = internal.substring(internal.lastIndexOf('/') + 1);
        return s.substring(s.lastIndexOf('$') + 1);
    }

    @Test
    public void noGeneratedListenerNameCollision() throws IOException {
        Path classes = Paths.get("build", "classes", "java", "main");
        assertTrue("Classes compilées introuvables : " + classes.toAbsolutePath(), Files.isDirectory(classes));
        Map<String, List<String>> c = scan(classes);
        if (!c.isEmpty()) {
            StringBuilder sb = new StringBuilder("Gestionnaires d'événements en collision (renommer la classe, ex. Events → PstEvents) :");
            c.forEach((k, v) -> sb.append("\n  ").append(k).append(" ← ").append(v));
            fail(sb.toString());
        }
    }

    /** Lancement manuel : java ... EventHandlerNameCollisionTest <dossier de classes>. */
    public static void main(String[] a) throws IOException {
        Map<String, List<String>> c = scan(Paths.get(a.length > 0 ? a[0] : "build/classes/java/main"));
        c.forEach((k, v) -> System.out.println(k + " <- " + v));
        System.out.println("collisions: " + c.size());
    }
}
