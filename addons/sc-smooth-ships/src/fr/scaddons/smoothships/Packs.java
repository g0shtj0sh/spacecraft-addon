package fr.scaddons.smoothships;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.vertices.ImmediateState;

/** Tout ce qui touche à Iris. Sans Iris, rien d'ici n'est chargé ; si Iris a changé, une erreur de liaison remonte et le rendu d'origine reste. */
final class Packs {
	/** Packs comparés en jeu au rendu d'origine. Les autres gardent le rendu de SpaceCraft si le joueur décoche « Tous les shaders ». */
	private static final Pattern ESSAYES = Pattern.compile("(^|[^a-z])(photon|bsl)", Pattern.CASE_INSENSITIVE);
	private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
	private static Boolean opengl;
	private static String lu;
	private static boolean essaye;

	private Packs() {}

	/** Iris n'existe qu'en OpenGL : sous Vulkan, il est là mais n'installe rien, on ne lui demande rien. */
	static boolean actif() { return present() && Appel.actif(); }

	private static boolean present() {
		if (IRIS && opengl == null) opengl = RenderSystem.getDevice().getDeviceInfo().backendName().equals("OpenGL");
		return IRIS && opengl;
	}

	/** Nom du pack en cours ; à n'appeler que si actif(). */
	static String nom() { return Appel.nom(); }

	/** Vrai si nos vaisseaux peuvent passer par ce pack. */
	static boolean accepte() {
		if (Reglages.tousPacks) return true;
		String n = nom();
		if (!n.equals(lu)) {
			lu = n;
			essaye = ESSAYES.matcher(n).find();
			if (!essaye) SmoothShips.LOG.info("Shader pack not tested with this mod, SpaceCraft draws its ships: {}", n);
		}
		return essaye;
	}

	/** Donne à notre dessin le programme que le pack donne à celui du jeu, pour la vue comme pour les ombres. */
	static void copier(RenderPipeline duJeu, RenderPipeline aNous) { Appel.copier(duJeu, aNous); }

	/** Vrai si, dans la passe en cours, Iris donne bien le même programme aux deux. */
	static boolean memeProgramme(RenderPipeline duJeu, RenderPipeline aNous) { return Appel.memeProgramme(duJeu, aNous); }

	/** Dessine sans que le pack de shaders en cours ne remplace rien. */
	static void sansPack(Runnable r) {
		if (present()) Appel.sansPack(r);
		else r.run();
	}

	private static final class Appel {
		static void sansPack(Runnable r) {
			boolean avant = ImmediateState.bypass;
			ImmediateState.bypass = true;
			try {
				r.run();
			} finally {
				ImmediateState.bypass = avant;
			}
		}

		static boolean actif() { return IrisApi.getInstance().isShaderPackInUse(); }

		static String nom() { return String.valueOf(Iris.getCurrentPackName()); }

		static void copier(RenderPipeline duJeu, RenderPipeline aNous) { IrisPipelines.copyPipeline(duJeu, aNous); }

		static boolean memeProgramme(RenderPipeline duJeu, RenderPipeline aNous) {
			if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline p)) return false;
			var attendu = IrisPipelines.getPipeline(p, duJeu);
			return attendu != null && attendu == IrisPipelines.getPipeline(p, aNous);
		}
	}
}
