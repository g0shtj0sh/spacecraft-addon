package fr.spacecraftsuit;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Emplacements du scaphandre. L'ordre est celui de la sauvegarde : ajouter à la fin, ne jamais réordonner. */
public enum SuitSlot {
	HELMET(15, false),
	TORSO(12, false),
	RIGHT_ARM(12, false),
	LEFT_ARM(12, false),
	RIGHT_LEG(12, false),
	LEFT_LEG(12, false),
	RIGHT_BOOT(12, false),
	LEFT_BOOT(12, false),
	BACKPACK(12, true),
	/** Plusieurs à la fois : ils sont dans SuitLook.accessories, cette pièce ne porte que leur peinture. */
	ACCESSORY(14, true);

	/** Numéro du casque de Star-Lord, le seul qui se replie au lieu de relever une visière. */
	public static final int STAR_LORD = 14;

	public static final SuitSlot[] ALL = values();

	private final int models;
	private final boolean optional;

	SuitSlot(int models, boolean optional) {
		this.models = models;
		this.optional = optional;
	}

	/** Nombre de choix ; pour une pièce facultative, le choix 0 est « aucun ». */
	public int choices() {
		return optional ? models + 1 : models;
	}

	public int models() {
		return models;
	}

	/** Indice du modèle 3D pour ce choix, ou -1 si rien n'est porté. */
	public int modelOf(int choice) {
		return optional ? choice - 1 : choice;
	}

	/** Les pièces gauche et droite partagent les mêmes modèles, en miroir. */
	public String family() {
		return switch (this) {
			case RIGHT_ARM, LEFT_ARM -> "arm";
			case RIGHT_LEG, LEFT_LEG -> "leg";
			case RIGHT_BOOT, LEFT_BOOT -> "boot";
			default -> name().toLowerCase(Locale.ROOT);
		};
	}

	public static Component accessoryTitle(int accessory) {
		return Component.translatable("spacecraft_suit.model.accessory." + accessory);
	}

	public Component title() {
		return Component.translatable("spacecraft_suit.slot." + name().toLowerCase(Locale.ROOT));
	}

	public Component choiceTitle(int choice) {
		int model = modelOf(choice);
		return Component.translatable(model < 0 ? "spacecraft_suit.none" : "spacecraft_suit.model." + family() + "." + model);
	}
}
