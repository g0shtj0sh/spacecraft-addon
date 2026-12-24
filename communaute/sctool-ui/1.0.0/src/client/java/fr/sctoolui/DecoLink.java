package fr.sctoolui;

import java.lang.reflect.Field;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Les trappes de SpaceDeco, s'il est installé : leur taille sur la case, et le clic droit qui ouvre leurs styles. */
final class DecoLink {
	private static @Nullable Class<?> trap;
	private static @Nullable Field size;
	private static @Nullable Component styles;

	static {
		if (FabricLoader.getInstance().isModLoaded("spacedeco")) {
			try {
				Class<?> found = Class.forName("fr.spacedeco.trap.TrapBlock");
				size = found.getField("size");
				styles = Component.translatable("gui.spacedeco.styles.open", Class.forName("fr.spacedeco.trap.TrapStyle").getEnumConstants().length);
				trap = found;
			} catch (ReflectiveOperationException older) {
				trap = null;
			}
		}
	}

	private DecoLink() {
	}

	static @Nullable String size(Block block) {
		try {
			return trap != null && trap.isInstance(block) ? size.getInt(block) + "x" + size.getInt(block) : null;
		} catch (IllegalAccessException changed) {
			return null;
		}
	}

	static @Nullable Component styles(Block block) {
		return trap != null && trap.isInstance(block) ? styles : null;
	}
}
