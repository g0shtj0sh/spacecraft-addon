package fr.spacecrash.wreck;

import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Les blocs de SpaceCraft dont les épaves sont faites. On les cherche par leur nom :
 * l'addon ne copie rien de SpaceCraft, il se sert seulement de ses blocs.
 */
public final class Parts {
	private Parts() {
	}

	public static BlockState sc(String path) {
		return block("spacecraft:" + path);
	}

	public static BlockState block(String id) {
		return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id)).orElse(Blocks.AIR).defaultBlockState();
	}

	public static boolean isSpaceCraft(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("spacecraft");
	}

	/** Donne une valeur à une propriété par son nom, si le bloc l'a. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static BlockState with(BlockState state, String name, String value) {
		Property property = state.getBlock().getStateDefinition().getProperty(name);
		if (property == null) {
			return state;
		}
		Optional parsed = property.getValue(value);
		return parsed.isPresent() ? state.setValue(property, (Comparable) parsed.get()) : state;
	}

	public static String value(BlockState state, String name) {
		Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
		return property == null ? null : valueName(state, property);
	}

	private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
		return property.getName(state.getValue(property));
	}

	/** Tourne un bloc : les blocs de SpaceCraft gardent leur sens grâce à « facing » et « orientation ». */
	public static BlockState rotate(BlockState state, Rotation rotation) {
		if (rotation == Rotation.NONE) {
			return state;
		}
		if (!isSpaceCraft(state)) {
			return state.rotate(rotation);
		}
		BlockState turned = state;
		for (String name : new String[] {"facing", "orientation"}) {
			String current = value(turned, name);
			if (current == null) {
				continue;
			}
			StringBuilder next = new StringBuilder();
			for (String token : current.split("_")) {
				Direction direction = Direction.byName(token);
				if (next.length() > 0) {
					next.append('_');
				}
				next.append(direction == null ? token : rotation.rotate(direction).getSerializedName());
			}
			turned = with(turned, name, next.toString());
		}
		return turned;
	}

	// Les blocs utilisés.
	public static BlockState lightArmor() {
		return sc("light_armor_block");
	}

	public static BlockState heavyArmor() {
		return sc("heavy_armor_block");
	}

	public static BlockState window() {
		return sc("window_block");
	}

	public static BlockState light() {
		return with(sc("interior_light"), "lit", "false");
	}

	public static BlockState cargo(boolean large) {
		return with(sc(large ? "large_cargo_container" : "small_cargo_container"), "facing", "up");
	}

	public static BlockState facing(String path, Direction facing) {
		return with(sc(path), "facing", facing.getSerializedName());
	}

	public static BlockState solarPanel(Direction face, Direction up) {
		return with(sc("solar_panel"), "orientation", face.getSerializedName() + "_" + up.getSerializedName());
	}

	public static BlockState slope(Direction facing, boolean top) {
		BlockState state = with(sc("light_armor_slope"), "facing", facing.getSerializedName());
		return with(state, "half", top ? "top" : "bottom");
	}
}
