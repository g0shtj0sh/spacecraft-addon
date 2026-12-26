// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture;

import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.MultiCellBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Ce que l'addon ajoute à la peinture de SpaceCraft : les blocs du tag {@link #PEIGNABLES}, peints en entier. */
public final class Peinture {
	public static final String ID = "spacecraft_peinture_machines";
	/** Machines, réacteurs et propulseurs qui se peignent ; un pack de données peut en ajouter ou en retirer. */
	public static final TagKey<Block> PEIGNABLES = TagKey.create(Registries.BLOCK, id("peignables"));

	private Peinture() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	/** Toutes les cases de la machine qui occupe {@code pos} ; {@code pos} seule pour un autre bloc ou une machine incomplète. */
	public static List<BlockPos> cases(GridContext grid, BlockPos pos) {
		BlockState state = grid.getBlockState(pos);
		if (!state.is(PEIGNABLES)) {
			return List.of(pos);
		}
		BlockPos main = MultiCellBlock.mainOf(state, pos);
		BlockState mainState = grid.getBlockState(main);
		if (!mainState.is(state.getBlock())) {
			return List.of(pos);
		}
		List<BlockPos> cells = new ArrayList<>();
		cells.add(main);
		for (MultiCellBlock.Cell cell : MultiCellBlock.secondaries(mainState, main)) {
			if (grid.getBlockState(cell.pos()).is(state.getBlock())) {
				cells.add(cell.pos());
			}
		}
		return cells;
	}
}
