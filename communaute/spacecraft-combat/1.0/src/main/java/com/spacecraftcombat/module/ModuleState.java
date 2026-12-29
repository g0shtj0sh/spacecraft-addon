package com.spacecraftcombat.module;

import com.mojang.serialization.Codec;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.sim.EmpState;
import java.util.List;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Avaries et électronique d'un exemplaire de module (§ 6 et § 7). */
public final class ModuleState {
	private static final String COMPLETED = "combat_completed";
	private static final String EMP = "combat_emp";
	/** Vrai pendant un démontage volontaire : il ne donne jamais le régime des avaries. */
	private static int grinding;

	private final SEBlockEntity block;
	private boolean completed;
	private @Nullable EmpState emp;

	public ModuleState(SEBlockEntity block) {
		this.block = block;
	}

	public static ModuleState of(SEBlockEntity block) {
		return ((CombatModule) block).combat$module();
	}

	public static void beginGrind() {
		grinding++;
	}

	public static void endGrind() {
		grinding--;
	}

	public static boolean isGrinding() {
		return grinding > 0;
	}

	/** Achevé au moins une fois et jamais démonté depuis. */
	public boolean completed() {
		if (!completed && BuildStage.isComplete(block.getBlockState())) {
			completed = true;
		}
		return completed;
	}

	public void forgetCompletion() {
		completed = false;
	}

	/** Le régime des avaries vaut pour un module embarqué, achevé, quand la courbe est active. */
	public boolean damageRules() {
		if (!CombatConfig.options().damageCurve() || !completed()) {
			return false;
		}
		GridContext context = block.gridContext();
		return context != null && context.isShip();
	}

	/** PV actuels sur PV maximaux. */
	public double integrity() {
		if (BuildStage.isComplete(block.getBlockState())) {
			return 1;
		}
		GridContext context = block.gridContext();
		ConstructionDefinition def = ConstructionDefinitions.get(block.getBlockState());
		ConstructionState state = context == null ? null : context.constructionState(block.gridPos());
		return def == null || state == null ? 1 : Math.clamp(state.integrity() / def.maxIntegrity(), 0.0, 1.0);
	}

	/** Coefficient du § 7 ; 1 hors du régime des avaries. */
	public double efficiency() {
		if (BuildStage.isComplete(block.getBlockState()) || !damageRules()) {
			return 1;
		}
		return CombatConfig.catalog().curve().efficiency(integrity());
	}

	public static double efficiency(SEBlockEntity block) {
		return of(block).efficiency();
	}

	/** Vrai si une avarie ou une IEM arrête ce module à cet instant. */
	public boolean stopped() {
		if (emp != null && emp.disabled(now())) {
			return true;
		}
		return !BuildStage.isComplete(block.getBlockState()) && damageRules() && integrity() <= CombatConfig.catalog().offlineFraction() + 1e-6;
	}

	private long now() {
		return block.getLevel() == null ? Long.MIN_VALUE : block.getLevel().getGameTime();
	}

	public @Nullable EmpState emp() {
		return emp;
	}

	public boolean empDisabled() {
		return emp != null && emp.disabled(now());
	}

	public EmpState.Result hitByEmp(double points, long shotId) {
		if (emp == null) {
			emp = new EmpState();
		}
		EmpState.Result result = emp.hit(CombatConfig.catalog().emp(), points, now(), shotId);
		if (result != EmpState.Result.IGNORED) {
			block.setChanged();
		}
		return result;
	}

	public void load(ValueInput input) {
		completed = input.getBooleanOr(COMPLETED, false);
		emp = input.read(EMP, Codec.LONG.listOf()).filter(saved -> saved.size() == 4)
			.map(saved -> EmpState.load(saved.stream().mapToLong(Long::longValue).toArray())).orElse(null);
	}

	public void save(ValueOutput output) {
		if (completed()) {
			output.putBoolean(COMPLETED, true);
		}
		if (emp != null && !emp.expired(CombatConfig.catalog().emp(), now())) {
			long[] saved = emp.save();
			output.store(EMP, Codec.LONG.listOf(), List.of(saved[0], saved[1], saved[2], saved[3]));
		}
	}

	/** Un bloc démonté ne garde ni panne ni historique dans son objet. */
	public static void discard(ValueOutput output) {
		output.discard(COMPLETED);
		output.discard(EMP);
	}
}
