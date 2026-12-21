package fr.spacecraftsuit.client;

import fr.spacecraftsuit.SuitSlot;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;

/** Les os qui portent les pièces : ceux du joueur, ou une pose fixe pour le porte-scaphandre et les vignettes. */
public record SuitBones(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
	public static final SuitBones STANDING = new SuitBones(
		at(0, 0, 0, 0), at(0, 0, 0, 0), at(-5, 2, 0, 0.07F), at(5, 2, 0, -0.07F), at(-1.9F, 12, 0, 0), at(1.9F, 12, 0, 0));

	static SuitBones of(PlayerModel model) {
		return new SuitBones(model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg);
	}

	private static ModelPart at(float x, float y, float z, float zRot) {
		ModelPart part = new ModelPart(List.of(), Map.of());
		part.setPos(x, y, z);
		part.zRot = zRot;
		return part;
	}

	public ModelPart of(SuitSlot slot) {
		return switch (slot) {
			case HELMET -> head;
			case RIGHT_ARM -> rightArm;
			case LEFT_ARM -> leftArm;
			case RIGHT_LEG, RIGHT_BOOT -> rightLeg;
			case LEFT_LEG, LEFT_BOOT -> leftLeg;
			case TORSO, BACKPACK, ACCESSORY -> body;
		};
	}

	/** L'os d'un accessoire, dans l'ordre de SuitModels.accessory. */
	public ModelPart ofAccessory(int accessory) {
		return switch (accessory) {
			case 0, 3, 4, 8, 13 -> head;
			case 5, 12 -> leftArm;
			case 11 -> leftLeg;
			case 7 -> rightLeg;
			default -> body;
		};
	}
}
