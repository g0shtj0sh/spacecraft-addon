package fr.scaddons.smoothships;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiVertexBufferWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeBufferRenderEvent;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3i;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import com.seibel.distanthorizons.common.render.openGl.glObject.buffer.GLVertexBuffer;
import com.seibel.distanthorizons.common.render.openGl.glObject.buffer.GlQuadIndexBuffer;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.coreapi.DependencyInjection.ApiEventInjector;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;

/**
 * Le terrain lointain de Distant Horizons, dessiné avec ses propres tampons, textures et programme, dans le même ordre. Il rebranche
 * tout et recalcule deux matrices inverses pour chaque morceau ; ici, tout est branché une fois, puis chaque morceau ne change que
 * sa place et sa texture. Classe chargée seulement si Distant Horizons est là.
 */
public final class Lointain {
	private Lointain() {}

	/**
	 * Iris écoute toujours chaque morceau, mais n'y fait quelque chose que sous un pack de shaders, où il branche son propre programme.
	 * Avec un pack, ou un autre mod à l'écoute, Distant Horizons garde la main.
	 */
	public static boolean libre() {
		if (!Reglages.lointain || EtatLointain.panne || Packs.actif()) return false;
		for (Object o : ApiEventInjector.INSTANCE.getAll(DhApiBeforeBufferRenderEvent.class))
			if (o != null && !o.getClass().getName().startsWith("net.irisshaders.iris.compat.dh.")) return false;
		return true;
	}

	private static int erreur() {
		int premiere = 0;
		for (int i = 0, e; i < 8 && (e = GL11C.glGetError()) != 0; i++) if (premiere == 0) premiere = e;
		return premiere;
	}

	/** Programme et sommets de Distant Horizons déjà branchés. Rend faux après une panne : Distant Horizons redessine alors tout. */
	public static boolean dessiner(RenderParam vue, EDhApiTerrainRenderPass passe, IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> morceaux, int place, int unite) {
		try {
			boolean controle = EtatLointain.aControler > 0;
			if (controle) erreur(); // celles d'avant ne sont pas les nôtres
			boolean verre = passe == EDhApiTerrainRenderPass.TRANSPARENT, sansOmbre = passe == EDhApiTerrainRenderPass.OPAQUE_WITHOUT_SSAO;
			double x = vue.exactCameraPosition.x, y = vue.exactCameraPosition.y, z = vue.exactCameraPosition.z;
			int n = morceaux.size(), index = 0, dessins = 0, vides = 0;
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unite);
			for (int i = 0; i < n; i++) {
				IDhApiTerrainBufferContainer m = morceaux.get(verre ? n - 1 - i : i);
				IDhApiVertexBufferWrapper[] tampons = verre ? m.getVboTransparentWrappers() : sansOmbre ? m.getVboWithoutSsaoWrappers() : m.getVboOpaqueWrappers();
				boolean pose = false;
				for (IDhApiVertexBufferWrapper t : tampons) {
					if (!(t instanceof GLVertexBuffer v) || v.getVertexCount() == 0) continue;
					GlQuadIndexBuffer q = v.getQuadIBO();
					long a = v.renderStampLock.readLock(), b = q.renderStampLock.readLock();
					try {
						int sommets = v.getVertexCount();
						if (sommets == 0 || v.getId() == 0 || q.getId() == 0) continue;
						if (!pose) {
							DhApiVec3i coin = m.getMinCornerBlockPos();
							GL20C.glUniform3f(place, (float) (coin.x - x), (float) (coin.y - y), (float) (coin.z - z));
							pose = true;
						}
						if (index != q.getId()) GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, index = q.getId());
						GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, v.getRecordTextureId());
						GL11C.glDrawElements(GL11C.GL_TRIANGLES, sommets / 2 * 3, q.getGlType(), 0L);
						dessins++;
					} finally {
						q.renderStampLock.unlockRead(b);
						v.renderStampLock.unlockRead(a);
					}
				}
				if (!pose) vides++;
			}
			if (controle && dessins > 0) {
				EtatLointain.aControler--;
				int e = erreur();
				if (e != 0) throw new IllegalStateException("OpenGL error " + e);
			}
			EtatLointain.compter(passe.ordinal(), n, vides, dessins);
			return true;
		} catch (Throwable e) {
			EtatLointain.panne = true;
			Rapport.prevenir("far", "");
			SmoothShips.LOG.error("Distant Horizons draws its own terrain again", e);
			return false;
		} finally {
			// Comme Distant Horizons les laisse.
			GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, 0);
			GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, 0);
		}
	}
}
