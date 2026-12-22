package fr.spacemenu.space;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** Le modèle du joueur, bras et jambes qui flottent lentement ; le paramètre est le temps en secondes. */
public final class FloatingPlayerModel extends Model<Float> {
	private final ModelPart head;
	private final ModelPart rightArm;
	private final ModelPart leftArm;
	private final ModelPart rightLeg;
	private final ModelPart leftLeg;

	public FloatingPlayerModel(ModelPart root) {
		super(root, RenderTypes::entityTranslucent);
		head = root.getChild("head");
		rightArm = root.getChild("right_arm");
		leftArm = root.getChild("left_arm");
		rightLeg = root.getChild("right_leg");
		leftLeg = root.getChild("left_leg");
	}

	@Override
	public void setupAnim(Float time) {
		super.setupAnim(time);
		float t = time;
		// Mouvements lents et décalés, comme en apesanteur.
		head.xRot = -0.12F + Mth.sin(t * 0.7F) * 0.08F;
		head.yRot = Mth.sin(t * 0.45F) * 0.25F;
		rightArm.xRot = -0.35F + Mth.sin(t * 0.8F) * 0.18F;
		rightArm.zRot = 0.55F + Mth.sin(t * 0.6F + 1.0F) * 0.12F;
		leftArm.xRot = 0.25F + Mth.sin(t * 0.7F + 2.0F) * 0.18F;
		leftArm.zRot = -0.45F - Mth.sin(t * 0.5F) * 0.12F;
		rightLeg.xRot = 0.30F + Mth.sin(t * 0.65F + 0.5F) * 0.20F;
		rightLeg.zRot = 0.10F;
		leftLeg.xRot = -0.25F - Mth.sin(t * 0.55F + 1.5F) * 0.20F;
		leftLeg.zRot = -0.12F;
	}
}
