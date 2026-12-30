package fr.scaddons.smoothships;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;
import java.lang.reflect.Field;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.programs.ShaderMap;
import net.minecraft.client.Minecraft;

/**
 * BSL efface ce qui dépasse la distance de vue (uniforme « far ») quand Distant Horizons dessine le lointain. SC Horizon l'évite en
 * rapprochant chaque point du vaisseau, ce qui oblige à tout réécrire à chaque image. Ici, on donne une grande valeur à « far »
 * pour le seul programme des vaisseaux (le terrain de Sodium a les siens) : rien n'est effacé, rien n'est déplacé, et le
 * rapprochement d'Horizon est mis en pause. Les deux vont ensemble, pour toute une image ; au moindre doute, Horizon reprend.
 */
public final class Loin {
	private static final float TRES_LOIN = 65536;
	private static final Pattern BSL = Pattern.compile("(^|[^a-z])bsl", Pattern.CASE_INSENSITIVE);
	private static final boolean POSSIBLE = FabricLoader.getInstance().isModLoaded("iris") && FabricLoader.getInstance().isModLoaded("sc_horizon");
	/** Valable pour toute l'image en cours. */
	private static boolean actif;
	/** Iris nous appelle bien à chaque mise en place d'un programme. */
	private static boolean branche;
	private static boolean perdu, avant;
	private static Field rapproche;

	private Loin() {}

	static boolean actif() { return actif; }

	/** En fin d'image, pour la suivante. « pack » : nom du pack avec lequel nos vaisseaux sont dessinés, sinon "" ou "game". */
	static void finImage(String pack) {
		if (!POSSIBLE || perdu) return;
		try {
			boolean voulu = branche && BSL.matcher(pack).find() && Appel.pret();
			if (voulu && rapproche == null) {
				Field f = Class.forName("fr.scaddons.horizon.client.Rapproche").getField("actif");
				if (f.getType() != boolean.class) throw new NoSuchFieldException("actif");
				rapproche = f;
			}
			if (voulu != actif) {
				if (voulu) avant = rapproche.getBoolean(null);
				else rapproche.setBoolean(null, avant);
				actif = voulu;
				SmoothShips.LOG.info("Far ships under BSL: {}", voulu ? "kept in the graphics card" : "left to SC Horizon");
			}
			if (actif) rapproche.setBoolean(null, false);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			perdu = true;
			rendre();
			SmoothShips.LOG.warn("Far ships under BSL stay with SC Horizon: {}", e.toString());
		}
	}

	private static void rendre() {
		if (actif) try { rapproche.setBoolean(null, avant); } catch (ReflectiveOperationException | RuntimeException e) { SmoothShips.LOG.warn("SC Horizon not restored", e); }
		actif = false;
	}

	/** Iris vient de mettre en place ce programme et ses uniformes. Rend vrai si « far » y est relevé. */
	public static boolean programme(GlProgram p, boolean releve) {
		branche = true;
		if (!actif && !releve || perdu && !releve) return false;
		try {
			boolean oui = actif && Appel.desVaisseaux(p);
			if (oui || releve) Appel.ecrire(p, oui ? TRES_LOIN : Minecraft.getInstance().options.getEffectiveRenderDistance() * 16);
			return oui;
		} catch (RuntimeException | LinkageError e) {
			perdu = true;
			rendre();
			SmoothShips.LOG.warn("Far ships under BSL go back to SC Horizon", e);
			return false;
		}
	}

	private static final class Appel {
		private static ShaderMap programmes() {
			return Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline p ? p.getShaderMap() : null;
		}

		private static boolean pret() {
			ShaderMap m = programmes();
			return m != null && m.getShader(ShaderKey.TERRAIN_SOLID) != null && m.getShader(ShaderKey.TERRAIN_CUTOUT) != null;
		}

		/** Coques et pièces en blocs pleins ou découpés. Leur verre a un autre programme, où BSL n'efface rien. */
		private static boolean desVaisseaux(GlProgram g) {
			ShaderMap m = programmes();
			return m != null && (m.getShader(ShaderKey.TERRAIN_SOLID) == g || m.getShader(ShaderKey.TERRAIN_CUTOUT) == g);
		}

		/** « far » absent du programme : ce pack n'efface rien, il n'y a rien à écrire. */
		private static void ecrire(GlProgram g, float far) {
			int ou = GlStateManager._glGetUniformLocation(g.getProgramId(), "far");
			if (ou >= 0) IrisRenderSystem.uniform1f(ou, far);
		}
	}
}
