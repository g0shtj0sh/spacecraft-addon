package fr.spacebuilder;

import com.spacecraft.access.BlockOwner;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectedPlan;
import com.spacecraft.blueprint.ProjectionService;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.block.multicell.Footprint;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionRules;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionSettings;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.SuppliedPower;
import com.spacecraft.logic.GridAgent;
import com.spacecraft.logic.GridOwners;
import com.spacecraft.ship.interact.ShipProtection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Le Crafteur de vaisseaux. Il lit le plan du projecteur collé à lui, prend les matériaux dans les
 * conteneurs collés à lui, et construit par grandes étapes :
 *   étape 0 : la carcasse de tous les blocs ;
 *   étape 1 : le premier matériau de la liste de chaque bloc ;
 *   étape 2 : le deuxième, et ainsi de suite.
 * Le temps est celui de la soudeuse à main, multiplié par le réglage timeMultiplier.
 */
public final class ShipCrafterBlockEntity extends SEBlockEntity implements PowerConsumer, MenuProvider {
	private static final int SCAN_INTERVAL = 40;
	private static final int TRIES_PER_TICK = 64;
	/** Assez pour que les blocs très rapides s'enchaînent, sans jamais figer le serveur. */
	private static final int BLOCKS_PER_TICK = 8;
	private static final int RETRY_TICKS = 20;

	private final SuppliedPower supplied = new SuppliedPower();
	private boolean running;
	private int step;
	private CrafterStatus status = CrafterStatus.NO_PROJECTOR;
	private @Nullable BlockPos target;

	// Le travail en cours, recalculé au chargement.
	private @Nullable PlanScan scan;
	private @Nullable ProjectedPlan scanned;
	private long scanTick = Long.MIN_VALUE;
	private final List<BlockPos> todo = new ArrayList<>();
	private boolean todoReady;
	private int cursor;
	private int misses;
	private boolean progressedPass;
	/** La carcasse posée à l'instant, dont la première pièce reste à souder. */
	private @Nullable BlockPos frame;
	private boolean placedThisRound;
	private double budget;
	private long waitUntil;
	private long nextSync;
	private boolean syncNeeded;
	private @Nullable FakePlayer agent;

	public ShipCrafterBlockEntity(BlockPos pos, BlockState state) {
		super(CrafterBlocks.BLOCK_ENTITY, pos, state);
	}

	public boolean isRunning() {
		return running;
	}

	public CrafterStatus status() {
		return status;
	}

	public int step() {
		return step;
	}

	/** Travail restant, en ticks de soudeuse à main ; -1 si le plan n'est pas encore lu. */
	public double remainingWork() {
		return scan == null ? -1.0 : scan.remainingWork;
	}

	/** Le bloc que le bras soude en ce moment, dans le repère de la grille. */
	public @Nullable BlockPos target() {
		return target;
	}

	public void setRunning(boolean wanted) {
		if (running == wanted) {
			return;
		}
		running = wanted;
		restart();
		setChanged();
	}

	private void restart() {
		step = 0;
		todo.clear();
		todoReady = false;
		cursor = 0;
		misses = 0;
		progressedPass = false;
		frame = null;
		placedThisRound = false;
		budget = 0.0;
		waitUntil = 0L;
		scan = null;
		target(null);
	}

	// ---------------------------------------------------------------- autour du Crafteur

	private Set<BlockPos> around() {
		Footprint footprint = ShipCrafterBlock.SPEC.footprint();
		ShapeOrientation orientation = FootprintBlock.orientation(getBlockState());
		Set<BlockPos> own = new LinkedHashSet<>();
		for (int part = 0; part < footprint.parts(); part++) {
			own.add(footprint.cell(gridPos(), orientation, part).immutable());
		}
		Set<BlockPos> around = new LinkedHashSet<>();
		for (BlockPos cell : own) {
			for (Direction direction : Direction.values()) {
				BlockPos next = cell.relative(direction);
				if (!own.contains(next)) {
					around.add(next);
				}
			}
		}
		return around;
	}

	private @Nullable ProjectorBlockEntity projector(GridContext context, Set<BlockPos> around) {
		ProjectorBlockEntity found = null;
		for (BlockPos pos : around) {
			if (context.getBlockEntity(pos) instanceof ProjectorBlockEntity projector) {
				if (projector.plan() != null) {
					return projector;
				}
				found = projector;
			}
		}
		return found;
	}

	// ---------------------------------------------------------------- à chaque tick

	@Override
	public void serverTick(GridContext context) {
		if (!(context.level() instanceof ServerLevel level)) {
			return;
		}
		long now = level.getGameTime();
		List<ServerPlayer> viewers = viewers(level);
		if (!running && viewers.isEmpty()) {
			sync(context, now);
			return;
		}
		Set<BlockPos> around = around();
		ProjectorBlockEntity projector = projector(context, around);
		BlueprintData plan = projector == null ? null : projector.plan();
		ProjectedPlan projection = plan == null || !projector.isProjecting() ? null : projector.projection();
		BlockOwner owner = owner(context);
		NearbySource source = new NearbySource(context, gridPos(), around, owner);

		if (projection == null) {
			target(null);
			scan = null;
			todoReady = false;
			status(projector == null ? CrafterStatus.NO_PROJECTOR : plan == null ? CrafterStatus.NO_PLAN : CrafterStatus.PROJECTOR_OFF);
			if (plan == null && running) {
				setRunning(false);
			}
		} else {
			if (projection != scanned) {
				// Le plan a changé, tourné ou bougé : on repart de la structure.
				scanned = projection;
				boolean was = running;
				restart();
				running = was;
				status(CrafterStatus.READY);
			}
			// Écran ouvert sur un plan de taille normale : le compte suit chaque pièce posée.
			boolean watched = !viewers.isEmpty() && scan != null && scan.blocks < 4000;
			if (scan == null || now - scanTick >= (watched ? 5 : SCAN_INTERVAL)) {
				if (ProjectionService.tryConsumeCompare(level, projection)) {
					scan = PlanScan.of(context, projection);
					scanTick = now;
				}
			}
			if (scan != null) {
				if (running) {
					work(context, level, projector, source, now);
				} else if (status != CrafterStatus.UNREACHABLE || scan.remainingWork <= 0.0) {
					status(scan.missing.isEmpty() && scan.unfinished.isEmpty() ? CrafterStatus.DONE : CrafterStatus.READY);
				}
			}
		}
		if (now % 5L == 0L) {
			for (ServerPlayer viewer : viewers) {
				ServerPlayNetworking.send(viewer, view(viewer.containerMenu.containerId, plan, source));
			}
		}
		sync(context, now);
	}

	private void work(GridContext context, ServerLevel level, ProjectorBlockEntity projector, NearbySource source, long now) {
		if (source.isEmpty()) {
			target(null);
			status(CrafterStatus.NO_CONTAINER);
			return;
		}
		double power = CrafterConfig.powerMW() <= 0.0 ? 1.0 : supplied.get(now);
		if (!isWorking() || power < 0.01) {
			target(null);
			status(CrafterStatus.NO_POWER);
			return;
		}
		if (now < waitUntil) {
			return;
		}
		double gain = power / CrafterConfig.timeMultiplier();
		budget = Math.min(budget + gain, Math.max(4.0, gain * 2.0));
		boolean progressed = false;
		for (int i = 0; i < BLOCKS_PER_TICK && budget > 1.0E-6 && running; i++) {
			if (!todoReady) {
				prepare();
			}
			if (todo.isEmpty()) {
				if (!nextStep(context, projector)) {
					return;
				}
				continue;
			}
			Outcome outcome = step == 0 ? structure(context, level, projector, source) : mount(context, source);
			if (outcome == Outcome.PROGRESS) {
				progressedPass = true;
				progressed = true;
				status(CrafterStatus.BUILDING);
			} else if (outcome == Outcome.MISSING) {
				misses++;
			} else if (outcome == Outcome.STARVED) {
				// Il manque des pièces pour tout ce qui reste de cette étape : on attend sans forcer.
				misses = 0;
				waitUntil = now + RETRY_TICKS;
				target(null);
				status(CrafterStatus.MISSING);
				return;
			} else if (outcome == Outcome.SEARCHING) {
				break;
			}
		}
		if (progressed && target != null && now % 4L == 0L) {
			sparks(context, level);
		}
	}

	/** STARVED : un tour complet de la liste sans une seule pièce disponible. */
	private enum Outcome { PROGRESS, MISSING, DONE, SEARCHING, STARVED }

	/** La liste des blocs de l'étape : du plus proche du projecteur au plus loin, pour que le vaisseau pousse. */
	private void prepare() {
		todo.clear();
		if (step == 0) {
			todo.addAll(scan.missing);
		}
		todo.addAll(scan.unfinished);
		BlockPos home = gridPos();
		todo.sort(step == 0
			? Comparator.comparingInt(pos -> pos.distManhattan(home))
			: Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(pos -> pos.distManhattan(home)));
		cursor = 0;
		misses = 0;
		progressedPass = false;
		frame = null;
		todoReady = true;
	}

	/** Passe à l'étape suivante. false : la construction est finie ou bloquée. */
	private boolean nextStep(GridContext context, ProjectorBlockEntity projector) {
		scan = PlanScan.of(context, projector.projection());
		scanTick = level.getGameTime();
		todoReady = false;
		if (step < scan.groups) {
			step++;
			syncNeeded = true;
			Vec3 at = context.toWorld(Vec3.atCenterOf(gridPos()));
			level.playSound(null, at.x, at.y, at.z, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.6F, 0.7F);
			return true;
		}
		boolean left = !scan.missing.isEmpty() || !scan.unfinished.isEmpty();
		if (left && placedThisRound) {
			// Un bloc gêné par un joueur ou devenu accessible : on refait un tour.
			placedThisRound = false;
			step = 0;
			return true;
		}
		running = false;
		step = 0;
		target(null);
		status(left ? CrafterStatus.UNREACHABLE : CrafterStatus.DONE);
		if (!left) {
			Vec3 at = context.toWorld(Vec3.atCenterOf(gridPos()));
			level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.3F);
		}
		setChanged();
		return false;
	}

	/** Étape 0 : pose la carcasse, puis soude sa première pièce. */
	private Outcome structure(GridContext context, ServerLevel level, ProjectorBlockEntity projector, NearbySource source) {
		if (frame != null) {
			return weld(context, frame, source);
		}
		for (int tries = 0; tries < TRIES_PER_TICK; tries++) {
			if (cursor >= todo.size()) {
				Outcome end = endOfPass();
				if (end != null) {
					return end;
				}
			}
			BlockPos pos = todo.get(cursor);
			if (!scan.missingKeys.contains(pos.asLong())) {
				return weld(context, pos, source);
			}
			ProjectionService.Buildable buildable = ProjectionService.buildableAt(context, pos);
			if (buildable == null || buildable.entry().projector() != projector || !allowed(context, level, pos, buildable)) {
				cursor++;
				continue;
			}
			ConstructionService.PlaceResult placed = ProjectionService.place(
				context, pos, buildable, source, context.isShip() ? null : agent(context), ItemStack.EMPTY);
			source.commit();
			if (placed.placed()) {
				placedThisRound = true;
				scan.missingKeys.remove(pos.asLong());
				frame = pos;
				target(pos);
				return Outcome.PROGRESS;
			}
			cursor++;
			if (placed.missing() != null) {
				return Outcome.MISSING;
			}
			// Refusé (limite de blocs du serveur) : ce bloc ne passera pas.
			todo.remove(cursor - 1);
			cursor--;
			return Outcome.SEARCHING;
		}
		return Outcome.SEARCHING;
	}

	/** Au bout de la liste : null pour refaire un tour, sinon ce qui bloque. */
	private @Nullable Outcome endOfPass() {
		cursor = 0;
		if (progressedPass) {
			progressedPass = false;
			misses = 0;
			return null;
		}
		if (misses > 0) {
			return Outcome.STARVED;
		}
		// Rien à poser : le reste ne touche rien, ou la place est prise.
		todo.clear();
		return Outcome.DONE;
	}

	/** Étapes suivantes : monte le matériau de l'étape sur chaque bloc. */
	private Outcome mount(GridContext context, NearbySource source) {
		if (cursor >= todo.size()) {
			Outcome end = endOfPass();
			if (end != null) {
				return end;
			}
		}
		return weld(context, todo.get(cursor), source);
	}

	private Outcome weld(GridContext context, BlockPos pos, NearbySource source) {
		ConstructionDefinition def = ConstructionDefinitions.get(context.getBlockState(pos));
		ConstructionState state = def == null || !context.isLoaded(pos) ? null : ConstructionService.read(context, pos);
		if (state == null) {
			finished(pos);
			return Outcome.DONE;
		}
		float goal = def.cumulative(Math.min(PlanScan.unitsAfter(def, step), def.unitCount()));
		float need = goal - state.integrity();
		if (need <= ConstructionRules.EPSILON) {
			finished(pos);
			return Outcome.DONE;
		}
		float perTick = def.weldPerTick(ConstructionSettings.welderSpeed);
		double wanted = need / perTick;
		double spent = Math.min(budget, wanted);
		// Juste sous le but : SpaceCraft arrondit au but, sans entamer la pièce d'après.
		float amount = spent >= wanted ? need - ConstructionRules.EPSILON * 0.5F : (float) (spent * perTick);
		target(pos);
		ConstructionRules.WeldResult result = ConstructionService.weld(context, pos, source, amount);
		float gained = result == null ? 0.0F : result.state().integrity() - state.integrity();
		budget -= gained / perTick;
		if (scan != null) {
			scan.remainingWork = Math.max(0.0, scan.remainingWork - gained / perTick);
		}
		if (result != null && result.missing() != null) {
			frame = null;
			cursor++;
			return gained > ConstructionRules.EPSILON ? Outcome.PROGRESS : Outcome.MISSING;
		}
		return Outcome.PROGRESS;
	}

	private void finished(BlockPos pos) {
		frame = null;
		if (cursor < todo.size() && todo.get(cursor).equals(pos)) {
			todo.remove(cursor);
		} else {
			todo.remove(pos);
		}
		progressedPass = true;
	}

	/** Les mêmes règles que la soudeuse de vaisseau : le propriétaire, son équipage et les zones protégées. */
	private boolean allowed(GridContext context, ServerLevel level, BlockPos pos, ProjectionService.Buildable buildable) {
		if (!ProjectionService.mayBuild(level, GridOwners.ownerOf(context, this), GridOwners.ownerNameOf(context, this), buildable)) {
			return false;
		}
		if (context.isShip()) {
			return true;
		}
		FakePlayer player = agent(context);
		return level.mayInteract(player, pos)
			&& ShipProtection.allowUseOnCells(player, context, pos, buildable.state(), null, InteractionHand.MAIN_HAND);
	}

	private FakePlayer agent(GridContext context) {
		if (agent == null || agent.level() != context.level()) {
			agent = GridAgent.of(context, this);
		}
		return agent;
	}

	private @Nullable BlockOwner owner(GridContext context) {
		UUID id = GridOwners.ownerOf(context, this);
		String name = GridOwners.ownerNameOf(context, this);
		return id == null ? null : new BlockOwner(id, name == null ? "" : name);
	}

	private void sparks(GridContext context, ServerLevel level) {
		Vec3 at = context.toWorld(Vec3.atCenterOf(target));
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 8, 0.35, 0.35, 0.35, 0.15);
		if (level.getGameTime() % 12L == 0L) {
			level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.12F, 1.6F + level.getRandom().nextFloat() * 0.3F);
		}
	}

	// ---------------------------------------------------------------- énergie

	@Override
	public PowerPriority priority() {
		return PowerPriority.FACTORY;
	}

	@Override
	public double demand() {
		return running && isWorking() ? CrafterConfig.powerMW() : 0.0;
	}

	/** Le plus que le crafteur peut demander, en marche (terminal de grille de SpaceCraft 0.3.0). */
	@Override
	public double maxDemand() {
		return CrafterConfig.powerMW();
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (level != null) {
			supplied.set(demand() > 0.0 ? satisfaction : 0.0, level.getGameTime());
		}
	}

	// ---------------------------------------------------------------- écran

	@Override
	public Component getDisplayName() {
		return terminalName();
	}

	@Override
	public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
		return new ShipCrafterMenu(containerId, inventory, this);
	}

	private List<ServerPlayer> viewers(ServerLevel level) {
		List<ServerPlayer> viewers = new ArrayList<>();
		for (ServerPlayer player : level.players()) {
			if (player.containerMenu instanceof ShipCrafterMenu menu && menu.crafter() == this) {
				viewers.add(player);
			}
		}
		return viewers;
	}

	private CrafterView view(int containerId, @Nullable BlueprintData plan, NearbySource source) {
		if (scan == null) {
			return new CrafterView(containerId, status.ordinal(), running, plan == null ? "" : plan.name(), 0, 0, 0, 0, 0.0F, 0, List.of());
		}
		Map<Item, Integer> available = source.count();
		List<CrafterView.Line> lines = new ArrayList<>();
		scan.needs.forEach((item, needed) -> lines.add(new CrafterView.Line(item, needed, available.getOrDefault(item, 0))));
		float progress = scan.totalWork <= 0.0 ? 1.0F : (float) (1.0 - scan.remainingWork / scan.totalWork);
		int seconds = (int) Math.ceil(scan.remainingWork * CrafterConfig.timeMultiplier() / 20.0);
		return new CrafterView(containerId, status.ordinal(), running, plan == null ? "" : plan.name(), step, scan.groups + 1,
			scan.done, scan.blocks, progress, seconds, lines);
	}

	// ---------------------------------------------------------------- vers les joueurs (le bras)

	private void status(CrafterStatus next) {
		if (status != next) {
			status = next;
			syncNeeded = true;
		}
	}

	private void target(@Nullable BlockPos next) {
		if (next == null ? target != null : !next.equals(target)) {
			target = next == null ? null : next.immutable();
			syncNeeded = true;
		}
	}

	/** Au plus cinq envois par seconde : le bras lisse le reste. */
	private void sync(GridContext context, long now) {
		if (syncNeeded && now >= nextSync) {
			syncNeeded = false;
			nextSync = now + 4L;
			context.syncBlockEntity(gridPos());
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("running", running);
		tag.putInt("step", step);
		tag.putInt("status", status.ordinal());
		if (target != null) {
			tag.putLong("target", target.asLong());
		}
		return tag;
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		running = input.getBooleanOr("running", false);
		step = input.getIntOr("step", 0);
		status = CrafterStatus.byId(input.getIntOr("status", 0));
		target = input.getLong("target").map(BlockPos::of).orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("running", running);
		output.putInt("step", step);
		output.putInt("status", status.ordinal());
	}
}
