package fr.sctoolui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** Les blocs en grand et nets : dessinés à leur vraie taille, pas agrandis depuis l'icône de 16 pixels. */
final class ItemRenderers {
	private static final float TILT = (float) Math.toRadians(30.0);

	/** Combien de fois une grille a été redessinée (pour les essais). */
	static int drawn;

	private ItemRenderers() {
	}

	/** Un bloc et le centre de sa case, depuis le coin de l'image. */
	record Spot(Item item, float x, float y, float size) {
	}

	private interface Whole extends PictureInPictureRenderState {
		@Override
		default @Nullable ScreenRectangle scissorArea() {
			return null;
		}

		@Override
		default @Nullable ScreenRectangle bounds() {
			return PictureInPictureRenderState.getBounds(x0(), y0(), x1(), y1(), null);
		}

		@Override
		default float scale() {
			return 1.0F;
		}
	}

	private interface Spots extends Whole {
		List<Spot> spots();
	}

	/** Les blocs de la grille éclairés comme des blocs. */
	record GridView(int x0, int y0, int x1, int y1, List<Spot> spots) implements Spots {
	}

	/** Ceux dont le modèle demande l'éclairage à plat : une image n'a qu'un éclairage, ils ont donc la leur. */
	record FlatGridView(int x0, int y0, int x1, int y1, List<Spot> spots) implements Spots {
	}

	record TurningView(int x0, int y0, int x1, int y1, Item item, float size, float turn) implements Whole {
	}

	/** La grille : redessinée seulement quand elle change, sinon la même image resert. */
	private abstract static class Cached<T extends Spots> extends PictureInPictureRenderer<T> {
		private @Nullable List<Spot> last;

		@Override
		protected String getTextureLabel() {
			return "sctoolui grid";
		}

		@Override
		protected boolean textureIsReadyToBlit(T view) {
			return view.spots().equals(last);
		}

		@Override
		protected void renderToTexture(T view, PoseStack pose, SubmitNodeCollector collector) {
			drawn++;
			last = view.spots();
			for (Spot spot : last) {
				item(spot.item, spot.x - (view.x1() - view.x0()) / 2.0F, spot.y - (view.y1() - view.y0()), spot.size, 0.0F, pose, collector);
			}
		}
	}

	static final class Grid extends Cached<GridView> {
		@Override
		public Class<GridView> getRenderStateClass() {
			return GridView.class;
		}
	}

	static final class FlatGrid extends Cached<FlatGridView> {
		@Override
		public Class<FlatGridView> getRenderStateClass() {
			return FlatGridView.class;
		}
	}

	/** Le bloc de la fiche, qui tourne. */
	static final class Turning extends PictureInPictureRenderer<TurningView> {
		@Override
		public Class<TurningView> getRenderStateClass() {
			return TurningView.class;
		}

		@Override
		protected String getTextureLabel() {
			return "sctoolui block";
		}

		@Override
		protected void renderToTexture(TurningView view, PoseStack pose, SubmitNodeCollector collector) {
			item(view.item, 0.0F, -(view.y1 - view.y0) / 2.0F, view.size, view.turn, pose, collector);
		}
	}

	private static ItemStackRenderState model(Item item) {
		Minecraft minecraft = Minecraft.getInstance();
		ItemStackRenderState shown = new ItemStackRenderState();
		minecraft.getItemModelResolver().updateForTopItem(shown, new ItemStack(item), ItemDisplayContext.GUI, minecraft.level, null, 0);
		return shown;
	}

	static boolean flat(Item item) {
		return !model(item).usesBlockLight();
	}

	/** (x, y) depuis le milieu du bas de l'image. */
	private static void item(Item item, float x, float y, float size, float turn, PoseStack pose, SubmitNodeCollector collector) {
		ItemStackRenderState shown = model(item);
		Minecraft.getInstance().gameRenderer.lighting().setupFor(shown.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
		pose.pushPose();
		pose.translate(x, y, 0.0F);
		pose.scale(size, -size, -size);
		if (turn != 0.0F && shown.getModelBoundingBox().getZsize() > 0.2) {
			// Autour de son axe vertical, avec l'inclinaison des icônes. Une simple image, elle, ne tourne pas.
			pose.mulPose(new Quaternionf().rotateX(TILT).rotateY(turn).rotateX(-TILT));
		}
		shown.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}
}
