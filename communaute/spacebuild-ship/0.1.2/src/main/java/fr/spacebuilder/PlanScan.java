package fr.spacebuilder;

import com.spacecraft.blueprint.ProjectedPlan;
import com.spacecraft.blueprint.ProjectionCompare;
import com.spacecraft.blueprint.ProjectionService;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionSettings;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.MultiCellBlock;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

/** Le plan comparé au monde : ce qui manque, ce qui est à finir, les matériaux et le temps restants. */
final class PlanScan {
	/** Blocs à poser. */
	final List<BlockPos> missing = new ArrayList<>();
	final LongOpenHashSet missingKeys = new LongOpenHashSet();
	/** Blocs posés mais pas finis. */
	final List<BlockPos> unfinished = new ArrayList<>();
	final Map<Item, Integer> needs = new LinkedHashMap<>();
	int blocks;
	int done;
	/** Nombre de listes de matériaux du bloc le plus complexe. */
	int groups;
	/** En ticks de soudeuse à main, sans le multiplicateur. */
	double totalWork;
	double remainingWork;

	static PlanScan of(GridContext context, ProjectedPlan plan) {
		PlanScan scan = new PlanScan();
		ProjectionCompare.Reader reader = ProjectionService.reader(context);
		ProjectionCompare.Rules rules = ProjectionService.rules(context);
		plan.forEachCell((pos, cell) -> {
			BlockState wanted = cell.projected();
			if (wanted == null || MultiCellBlock.isSecondary(wanted) || !ProjectionService.constructible(wanted)) {
				return;
			}
			ConstructionDefinition def = ConstructionDefinitions.get(wanted);
			if (def == null) {
				return;
			}
			double seconds = def.maxIntegrity() / def.weldPerTick(ConstructionSettings.welderSpeed);
			scan.blocks++;
			scan.groups = Math.max(scan.groups, def.groups().size());
			scan.totalWork += seconds;
			switch (ProjectionCompare.status(cell, pos, reader, rules)) {
				case BUILT -> scan.done++;
				case WELD -> {
					ConstructionState state = ConstructionService.read(context, pos);
					int mounted = state == null ? 0 : state.mounted();
					float integrity = state == null ? 0.0F : state.integrity();
					scan.unfinished.add(pos.immutable());
					scan.remainingWork += (def.maxIntegrity() - integrity) / def.weldPerTick(ConstructionSettings.welderSpeed);
					scan.need(def, mounted);
				}
				default -> {
					scan.missing.add(pos.immutable());
					scan.missingKeys.add(pos.asLong());
					scan.remainingWork += seconds;
					scan.need(def, 0);
				}
			}
		});
		return scan;
	}

	private void need(ConstructionDefinition def, int from) {
		for (int unit = from; unit < def.unitCount(); unit++) {
			needs.merge(def.unit(unit), 1, Integer::sum);
		}
	}

	/** Combien de pièces sont montées à la fin de l'étape donnée (0 : la première pièce de la structure). */
	static int unitsAfter(ConstructionDefinition def, int step) {
		if (step <= 0) {
			return 1;
		}
		int units = 0;
		List<ConstructionDefinition.ComponentGroup> groups = def.groups();
		for (int i = 0; i < groups.size() && i < step; i++) {
			units += groups.get(i).count();
		}
		return Math.max(1, units);
	}
}
