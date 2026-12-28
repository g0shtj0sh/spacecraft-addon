package fr.scaddons.creatif.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.client.mixin.RenderPipelinesAccessor;
import fr.scaddons.creatif.client.mixin.RenderTypeInvoker;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Lumière du bâton : comme l'éclair du jeu, mais sans écrire la profondeur. Avec l'éclair du jeu, les couches superposées se cachent
 * l'une l'autre par triangles (bords en dents de scie, vu en jeu le 28/12).
 */
final class Lueur {
    private Lueur() {}

    private static final RenderPipeline TRAITS = pipeline("baton"), TRAITS_SIMPLES = pipeline("baton_simple");
    private static final RenderType SIMPLE = RenderTypeInvoker.sca$creer("sc_creatif_baton_simple", RenderSetup.builder(TRAITS_SIMPLES).createRenderSetup());
    private static MethodHandle IRIS, OMBRE, MAIN;

    private static RenderPipeline pipeline(String nom) {
        return RenderPipeline.builder(RenderPipelinesAccessor.sca$repere())
        .withLocation(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "pipeline/" + nom))
        .withVertexShader("core/rendertype_lightning")
        .withFragmentShader("core/rendertype_lightning")
        .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
        .build();
    }

    private static final RenderType TYPE = RenderTypeInvoker.sca$creer("sc_creatif_baton", RenderSetup.builder(TRAITS).createRenderSetup());

    /**
     * Avec un pack de shaders : programme « basic », le seul qui garde notre couleur sous BSL et Photon (l'éclair y devient blanc ou bleu,
     * vu en jeu le 28/12). Il ne sait pas faire de dégradé : une couleur par face, d'où {@link Traits#plat}.
     */
    static RenderType type() {
        Traits.plat = shaders();
        return Traits.plat ? SIMPLE : TYPE;
    }

    static boolean shaders() { return lire(IRIS); }

    /** Iris redessine tout le monde vu du soleil pour les ombres : ces positions-là ne valent rien pour nous. */
    static boolean ombre() { return lire(OMBRE); }

    /** La main est en train d'être dessinée par Iris, donc dans le repère de la vue (axes du monde sinon). */
    static boolean mainIris() {
        if (!shaders()) return false;
        if (MAIN == null) MAIN = chercherMain();
        return lire(MAIN);
    }

    /** Au premier dessin seulement : demandée au démarrage, cette classe d'Iris casse pour toute la partie (le jeu n'est pas prêt). */
    private static MethodHandle chercherMain() {
        try {
            Class<?> main = Class.forName("net.irisshaders.iris.pathways.HandRenderer");
            return MethodHandles.publicLookup().findVirtual(main, "isActive", MethodType.methodType(boolean.class)).bindTo(main.getField("INSTANCE").get(null));
        } catch (ReflectiveOperationException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("sc_creatif").warn("Rayon du bâton : main d'Iris introuvable ({})", e.toString());
            return MethodHandles.constant(boolean.class, false);
        }
    }

    private static boolean lire(MethodHandle h) {
        if (h == null) return false;
        try { return (boolean) h.invokeExact(); } catch (Throwable e) { return false; }
    }

    static void init() {
        RenderPipelinesAccessor.sca$inscrire(TRAITS);
        RenderPipelinesAccessor.sca$inscrire(TRAITS_SIMPLES);
        if (!FabricLoader.getInstance().isModLoaded("iris")) return;
        // Avec un pack de shaders, Iris doit savoir quel programme utiliser.
        try {
            Class<?> pipelines = Class.forName("net.irisshaders.iris.pipeline.IrisPipelines"), cle = Class.forName("net.irisshaders.iris.pipeline.programs.ShaderKey");
            pipelines.getMethod("copyPipeline", RenderPipeline.class, RenderPipeline.class).invoke(null, RenderPipelines.LIGHTNING, TRAITS);
            pipelines.getMethod("assignPipeline", RenderPipeline.class, cle).invoke(null, TRAITS_SIMPLES, cle.getField("BASIC_COLOR").get(null));
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object o = api.getMethod("getInstance").invoke(null);
            MethodType oui = MethodType.methodType(boolean.class);
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            OMBRE = l.findVirtual(api, "isRenderingShadowPass", oui).bindTo(o);
            IRIS = l.findVirtual(api, "isShaderPackInUse", oui).bindTo(o);
        } catch (ReflectiveOperationException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("sc_creatif").warn("Rayon du bâton : Iris ne connaît pas notre dessin ({})", e.toString());
        }
    }
}
