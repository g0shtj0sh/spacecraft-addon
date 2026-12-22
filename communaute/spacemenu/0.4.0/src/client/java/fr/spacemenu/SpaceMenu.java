package fr.spacemenu;

import net.minecraft.resources.Identifier;

public final class SpaceMenu {
	public static final String MOD_ID = "spacemenu";

	private SpaceMenu() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
