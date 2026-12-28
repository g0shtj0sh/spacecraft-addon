package fr.spacebounty;

import com.spacecraft.space.slice.SpaceSliceLevels;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/** Les mondes vus par le palet. L'espace est une pile de dimensions : pour la traque, c'est un seul monde très haut. */
public final class Worlds {
	public static final String SPACE = "space";
	/** Hauteur d'une tranche de l'espace. */
	private static final int SLICE = 4064;
	/** La hauteur de la cible n'est donnée qu'à ce pas près. */
	public static final int STEP = 500;

	private Worlds() {
	}

	public static String of(Level level) {
		return SpaceSliceLevels.isSlice(level.dimension()) ? SPACE : level.dimension().identifier().toString();
	}

	public static double height(Level level, double y) {
		return y + SpaceSliceLevels.indexOf(level.dimension()).orElse(0) * (double) SLICE;
	}

	public static Component name(String world) {
		String key = switch (world) {
			case SPACE -> "space";
			case "minecraft:overworld" -> "earth";
			case "minecraft:the_nether" -> "nether";
			case "minecraft:the_end" -> "end";
			default -> "other";
		};
		return Component.translatable("gui.spacebounty.world." + key);
	}
}
