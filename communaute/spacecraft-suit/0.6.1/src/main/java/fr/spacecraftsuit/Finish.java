package fr.spacecraftsuit;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Aspect de la peinture d'une pièce. L'ordre est celui de la sauvegarde. */
public enum Finish {
	MATTE, METAL, WORN, CAMO;

	public static final Finish[] ALL = values();

	public static Finish of(int index) {
		return index >= 0 && index < ALL.length ? ALL[index] : MATTE;
	}

	public Component title() {
		return Component.translatable("spacecraft_suit.finish." + name().toLowerCase(Locale.ROOT));
	}
}
