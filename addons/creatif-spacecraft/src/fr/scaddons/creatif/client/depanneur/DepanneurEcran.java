package fr.scaddons.creatif.client.depanneur;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * L'écran dessiné sur le verre du modèle en main. Chaque couche a sa profondeur, devant le verre : rien au même plan, rien ne scintille.
 * Mêmes nombres que l'élément « verre » de models/item/depanneur_main.json.
 */
public final class DepanneurEcran implements SpecialModelRenderer<Boolean> {
	private static final float X0 = 2.5F, X1 = 13.5F, Y0 = 12.2F, Y1 = 18.9F, Z = 12.05F, COUCHE = .025F;
	private static final float SX = (X1 - X0) / 16 / EcranMise.LARGEUR, SY = (Y1 - Y0) / 16 / EcranMise.HAUTEUR;
	private static final int PLEINE_LUMIERE = 0xf000f0;

	@Override
	public void submit(@Nullable Boolean argument, PoseStack pile, SubmitNodeCollector noeuds, int lumiere, int overlay, boolean reflet, int contour) {
		List<Dessin.Op> ops = DepanneurClient.dessinEcran();
		pile.pushPose();
		pile.translate(.5F, 10.6F / 16, 11.6F / 16);
		pile.mulPose(Axis.XP.rotationDegrees(-24));
		pile.translate(-.5F, -10.6F / 16, -11.6F / 16);
		noeuds.submitCustomGeometry(pile, RenderTypes.textBackground(), (pose, c) -> {
			for (Dessin.Op o : ops) switch (o) {
				case Dessin.Rect r -> rect(c, pose, r.x(), r.y(), r.l(), r.h(), r.argb(), r.couche());
				case Dessin.Icone i -> {
					String[] l = Dessin.ICONES.get(i.nom());
					float p = i.taille() / 9;
					for (int y = 0; y < 9; y++) for (int x = 0; x < 9; x++) {
						char k = l[y].charAt(x);
						if (k != '.') rect(c, pose, i.x() + x * p, i.y() + y * p, p, p, k == '2' ? Dessin.CYAN : i.argb(), 3);
					}
				}
				case Dessin.Mot m -> {}
			}
		});
		for (Dessin.Op o : ops) if (o instanceof Dessin.Mot m) {
			pile.pushPose();
			pile.translate(X0 / 16 + m.x() * SX, Y1 / 16 - m.y() * SY, (Z + 5 * COUCHE) / 16);
			pile.scale(m.echelle() * SX, -m.echelle() * SY, m.echelle() * SX);
			noeuds.submitText(pile, 0, 0, Component.literal(m.texte()).getVisualOrderText(), false, Font.DisplayMode.NORMAL, PLEINE_LUMIERE, m.argb(), 0, 0);
			pile.popPose();
		}
		pile.popPose();
	}

	private static void rect(VertexConsumer c, PoseStack.Pose pose, float x, float y, float l, float h, int argb, int couche) {
		float g = X0 / 16 + x * SX, d = X0 / 16 + (x + l) * SX, haut = Y1 / 16 - y * SY, bas = Y1 / 16 - (y + h) * SY, z = (Z + (couche + 1) * COUCHE) / 16;
		c.addVertex(pose, g, bas, z).setColor(argb).setLight(PLEINE_LUMIERE);
		c.addVertex(pose, d, bas, z).setColor(argb).setLight(PLEINE_LUMIERE);
		c.addVertex(pose, d, haut, z).setColor(argb).setLight(PLEINE_LUMIERE);
		c.addVertex(pose, g, haut, z).setColor(argb).setLight(PLEINE_LUMIERE);
	}

	@Override
	public void getExtents(Consumer<Vector3fc> c) {
		c.accept(new Vector3f(X0 / 16, Y0 / 16, 8 / 16F));
		c.accept(new Vector3f(X1 / 16, Y1 / 16, 15 / 16F));
	}

	@Override public @Nullable Boolean extractArgument(ItemStack objet) { return Boolean.TRUE; }

	public record Unbaked() implements SpecialModelRenderer.Unbaked<Boolean> {
		public static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());
		@Override public SpecialModelRenderer<Boolean> bake(SpecialModelRenderer.BakingContext c) { return new DepanneurEcran(); }
		@Override public MapCodec<Unbaked> type() { return CODEC; }
	}
}
