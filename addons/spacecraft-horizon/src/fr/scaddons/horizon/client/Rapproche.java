package fr.scaddons.horizon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.scaddons.horizon.Horizon;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Util;
import org.joml.Matrix4f;

/**
 * Certains shaders (BSL) suppriment tout ce qui dépasse la distance de vue, coque comprise. On ne touche pas au shader : les
 * points lointains du vaisseau sont rapprochés de la caméra, chacun dans sa propre direction. Même image à l'écran, même ordre
 * devant/derrière, mais tout reste en deçà de la limite. Les points proches ne bougent pas.
 */
public final class Rapproche {
    /** Reste avant la fin de vue : les shaders commencent à effacer 12 blocs avant. */
    private static final float RESTE = 16;
    /** Coupure pour les essais avant/après, et essai sans shader (mod d'essai). */
    public static volatile boolean actif = true, force;
    /** Vrai pour cette image : les points passé « debut » se resserrent avant « limite ». */
    private static boolean enCours;
    private static float debut, marge;

    /** Un « discard » dans les 5 lignes qui suivent une comparaison à « far » (la distance de vue). */
    private static final Pattern EFFACE = Pattern.compile("\\bfar\\b[^\\n]*(?:\\n[^\\n]*){0,5}?\\bdiscard\\b");
    private static final Shaders SHADERS = FabricLoader.getInstance().isModLoaded("iris") ? new Shaders() : null;

    private Rapproche() { }

    /** Le shader en cours efface-t-il au-delà de la vue ? Lu dans son code une fois par shader, hors du fil de rendu ; non = on ne touche à rien. */
    private static final class Shaders {
        private Method enCours, reglages, nom;
        private Object api;
        private String lu = "";
        private volatile boolean efface;

        Shaders() {
            try {
                Class<?> k = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = k.getMethod("getInstance").invoke(null);
                enCours = k.getMethod("isShaderPackInUse");
                reglages = Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig");
                nom = reglages.getReturnType().getMethod("getShaderPackName");
            } catch (Exception | LinkageError e) {
                enCours = null;
                Horizon.LOG.warn("Iris non reconnu : vaisseaux géants non protégés avec un shader ({})", e.toString());
            }
        }

        boolean efface() {
            if (enCours == null) return false;
            try {
                if (!(boolean) enCours.invoke(api)) return false;
                String n = ((Optional<?>) nom.invoke(reglages.invoke(null))).map(Object::toString).orElse("");
                if (!n.equals(lu)) {
                    lu = n;
                    efface = false;
                    Path pack = FabricLoader.getInstance().getGameDir().resolve("shaderpacks").resolve(n);
                    CompletableFuture.runAsync(() -> {
                        boolean oui = lire(pack);
                        if (n.equals(lu)) efface = oui;
                    }, Util.backgroundExecutor());
                }
                return efface;
            } catch (Exception e) {
                enCours = null;
                Horizon.LOG.warn("Shader non lu : vaisseaux géants non protégés ({})", e.toString());
                return false;
            }
        }
    }

    /** Vrai si un programme du pack, hors ceux de Distant Horizons, supprime les pixels au-delà de la distance de vue. */
    static boolean lire(Path pack) {
        try {
            if (Files.isDirectory(pack)) return chercher(pack);
            try (FileSystem zip = FileSystems.newFileSystem(pack)) {
                return chercher(zip.getPath("/"));
            }
        } catch (IOException | RuntimeException e) {
            Horizon.LOG.warn("Shader illisible, laissé tel quel : {}", e.toString());
            return false;
        }
    }

    private static boolean chercher(Path racine) throws IOException {
        try (Stream<Path> l = Files.walk(racine)) {
            for (Path f : (Iterable<Path>) l::iterator) {
                String n = f.getFileName() == null ? "" : f.getFileName().toString().toLowerCase(Locale.ROOT);
                if (n.startsWith("dh") || !n.endsWith(".glsl") && !n.endsWith(".fsh")) continue;
                if (EFFACE.matcher(new String(Files.readAllBytes(f), StandardCharsets.ISO_8859_1)).find()) return true;
            }
        }
        return false;
    }

    /** Une fois par image, avant tout dessin. */
    static void image() {
        float limite = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 - RESTE;
        enCours = actif && (force || SHADERS != null && SHADERS.efface()) && !Boites.auDela(limite).isEmpty();
        debut = limite * 0.55F;
        marge = limite - debut;
    }

    public static boolean enCours() {
        return enCours;
    }

    /** Facteur à appliquer à un point situé à cette distance ; distance x facteur croît toujours et reste sous la limite. */
    private static float facteur(float x, float y, float z) {
        float d2 = x * x + y * y + z * z;
        if (d2 <= debut * debut) return 1;
        float d = (float) Math.sqrt(d2), r = d - debut;
        return (debut + marge * r / (r + marge)) / d;
    }

    public static VertexConsumer sommets(VertexConsumer b) {
        return enCours && !(b instanceof Sommets) ? new Sommets(b) : b;
    }

    /** Pièces mobiles : géométrie point par point ; modèles entiers réduits d'un bloc, vers la caméra. */
    public static SubmitNodeCollector pieces(SubmitNodeCollector c) {
        return enCours ? (SubmitNodeCollector) enveloppe(c, SubmitNodeCollector.class) : c;
    }

    private static Object enveloppe(Object c, Class<?> type) {
        return Proxy.newProxyInstance(Rapproche.class.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> {
            try {
                if (a == null) return m.invoke(c);
                PoseStack pile = null;
                for (int i = 0; i < a.length; i++) {
                    if (a[i] instanceof PoseStack q) pile = q;
                    if (a[i] instanceof SubmitNodeCollector.CustomGeometryRenderer g) {
                        a[i] = (SubmitNodeCollector.CustomGeometryRenderer) (pose, b) -> g.render(pose, sommets(b));
                        return m.invoke(c, a);
                    }
                }
                if (pile == null) {
                    Object r = m.invoke(c, a);
                    return r instanceof OrderedSubmitNodeCollector && m.getReturnType() == OrderedSubmitNodeCollector.class ? enveloppe(r, OrderedSubmitNodeCollector.class) : r;
                }
                pile.pushPose();
                try {
                    Matrix4f t = pile.last().pose();
                    t.scaleLocal(facteur(t.m30(), t.m31(), t.m32()));
                    return m.invoke(c, a);
                } finally {
                    pile.popPose();
                }
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private record Sommets(VertexConsumer b) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            float k = facteur(x, y, z);
            b.addVertex(x * k, y * k, z * k);
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int couleur, float u, float v, int overlay, int lumiere, float nx, float ny, float nz) {
            float k = facteur(x, y, z);
            b.addVertex(x * k, y * k, z * k, couleur, u, v, overlay, lumiere, nx, ny, nz);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int bl, int a) {
            b.setColor(r, g, bl, a);
            return this;
        }

        @Override
        public VertexConsumer setColor(int c) {
            b.setColor(c);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            b.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            b.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            b.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            b.setNormal(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float l) {
            b.setLineWidth(l);
            return this;
        }
    }
}
