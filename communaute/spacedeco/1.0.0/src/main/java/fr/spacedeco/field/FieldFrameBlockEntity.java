package fr.spacedeco.field;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.SuppliedPower;
import fr.spacedeco.DecoConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Un bloc de cadre. Pour chaque passage entouré, un seul bloc du tour (le « chef », la plus petite position) paie l'énergie et
 * pose le voile ; les autres suivent.
 */
public final class FieldFrameBlockEntity extends SEBlockEntity implements PowerConsumer {
	private static final int SCAN_TICKS = 20;
	private static final int FOLLOWER_SCAN_TICKS = 40;
	/** Pas de mise à jour des voisins : le voile s'étend anneau par anneau. */
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	/** Un champ dont ce bloc est le chef. */
	private static final class Field {
		FieldPlane plane;
		/** Anneaux de voile posés. */
		int shown;

		Field(FieldPlane plane) {
			this.plane = plane;
		}
	}

	private final SuppliedPower supplied = new SuppliedPower();
	private final List<Field> fields = new ArrayList<>();
	/** Les chefs des champs que ce bloc borde. */
	private final List<BlockPos> leaders = new ArrayList<>();
	private @Nullable BlockPos obstacle;
	private long nextScan;
	private int outage;
	private boolean powered;
	private boolean spread;
	private long litUntil;

	public FieldFrameBlockEntity(BlockPos pos, BlockState state) {
		super(FieldBlocks.FRAME_ENTITY, pos, state);
	}

	// ---------------------------------------------------------------- énergie

	@Override
	public PowerPriority priority() {
		return PowerPriority.LIFE_SUPPORT;
	}

	@Override
	public double maxDemand() {
		int cells = 0;
		for (Field field : fields) {
			cells += field.plane.size();
		}
		return cells * DecoConfig.fieldKwPerBlock / 1000.0;
	}

	@Override
	public double demand() {
		return isWorking() ? maxDemand() : 0.0;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (level != null) {
			supplied.set(demand() > 0.0 ? satisfaction : 0.0, level.getGameTime());
		}
	}

	// ---------------------------------------------------------------- à chaque tick

	@Override
	public void serverTick(GridContext context) {
		long now = context.level().getGameTime();
		if (spread) {
			spread = false;
			spreadSwitch(context);
		}
		if (now >= nextScan) {
			scan(context);
			nextScan = now + (!fields.isEmpty() || leaders.isEmpty() ? SCAN_TICKS : FOLLOWER_SCAN_TICKS);
		}
		if (!fields.isEmpty()) {
			run(context, now);
		}
		boolean lit = now < litUntil && isFunctional();
		BlockState state = getBlockState();
		if (state.getValue(FieldFrameBlock.LIT) != lit) {
			context.setBlockState(gridPos(), state.setValue(FieldFrameBlock.LIT, lit), Block.UPDATE_CLIENTS);
		}
	}

	private void run(GridContext context, long now) {
		boolean fed = isWorking() && (demand() <= 0.0 || supplied.get(now) >= 0.99);
		if (fed) {
			outage = 0;
			powered = true;
		} else if (!isWorking() || !powered || ++outage > DecoConfig.fieldReserveSeconds * 20.0) {
			powered = false;
			outage = 0;
		}
		for (Field field : fields) {
			int total = field.plane.layers().size();
			if (powered) {
				// Panne : le cadre clignote pendant la réserve, pour prévenir.
				if (outage == 0 ? now % 10 == 0 || field.shown < total : outage % 12 < 6) {
					light(context, field.plane, outage == 0 ? now + 25 : now + 2);
				} else if (outage > 0) {
					light(context, field.plane, 0L);
				}
				if (field.shown < total) {
					if (field.shown == 0) {
						context.playSound(gridPos(), SoundEvents.BEACON_ACTIVATE, 0.8F, 1.4F);
					}
					fill(context, field.plane, field.shown++);
				}
			} else if (field.shown > 0) {
				if (field.shown == total) {
					context.playSound(gridPos(), SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.2F);
					light(context, field.plane, 0L);
				}
				empty(context, field.plane, --field.shown);
			}
		}
	}

	/** Allume le tour, coins compris (ils ne touchent pas le voile, mais prolongent le tube). */
	private static void light(GridContext context, FieldPlane plane, long until) {
		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		for (long key : plane.ring()) {
			light(context, next.set(key), until);
			for (Direction side : FieldPlane.sides(plane.axis())) {
				if (!plane.ring().contains(next.set(key).move(side).asLong())) {
					light(context, next, until);
				}
			}
		}
	}

	private static void light(GridContext context, BlockPos pos, long until) {
		if (context.isLoaded(pos) && context.getBlockEntity(pos) instanceof FieldFrameBlockEntity frame) {
			frame.litUntil = until;
		}
	}

	private static void fill(GridContext context, FieldPlane plane, int layer) {
		BlockState veil = FieldBlocks.VEIL.defaultBlockState().setValue(FieldVeilBlock.AXIS, plane.axis());
		for (long key : plane.layers().get(layer)) {
			BlockPos cell = BlockPos.of(key);
			if (context.isLoaded(cell) && context.getBlockState(cell).isAir()) {
				context.setBlockState(cell, veil, QUIET);
			}
		}
	}

	private static void empty(GridContext context, FieldPlane plane, int layer) {
		for (long key : plane.layers().get(layer)) {
			BlockPos cell = BlockPos.of(key);
			if (context.isLoaded(cell) && FieldPlane.isVeil(context.getBlockState(cell), plane.axis())) {
				context.setBlockState(cell, Blocks.AIR.defaultBlockState(), QUIET);
			}
		}
	}

	private static void clear(GridContext context, Field field) {
		for (int layer = 0; layer < field.plane.layers().size(); layer++) {
			empty(context, field.plane, layer);
		}
		light(context, field.plane, 0L);
	}

	// ---------------------------------------------------------------- le tour du passage

	private void scan(GridContext context) {
		link(context);
		BlockPos self = gridPos();
		List<Field> found = new ArrayList<>();
		List<BlockPos> chiefs = new ArrayList<>();
		obstacle = null;
		if (isFunctional()) {
			// Un passage déjà suivi par son chef n'est pas recherché à nouveau par tous les autres blocs du tour.
			List<FieldPlane> seen = new ArrayList<>();
			for (BlockPos pos : leaders) {
				if (!pos.equals(self) && context.isLoaded(pos) && context.getBlockEntity(pos) instanceof FieldFrameBlockEntity leader && leader.isFunctional()) {
					for (Field field : leader.fields) {
						if (field.plane.ring().contains(self.asLong()) && seen.stream().noneMatch(plane -> plane == field.plane)) {
							seen.add(field.plane);
							if (!chiefs.contains(pos)) {
								chiefs.add(pos);
							}
						}
					}
				}
			}
			for (Direction.Axis axis : Direction.Axis.values()) {
				search:
				for (Direction side : FieldPlane.sides(axis)) {
					BlockPos start = self.relative(side);
					for (FieldPlane plane : seen) {
						if (plane.axis() == axis && plane.contains(start)) {
							continue search;
						}
					}
					FieldPlane.Search search = FieldPlane.find(start, axis, DecoConfig.fieldMaxSide, context::isLoaded, context::getBlockState);
					if (search.unloaded() && !fields.isEmpty()) {
						// Un bout du cadre n'est pas chargé : on garde le champ tel quel.
						return;
					}
					if (search.obstacle() != null) {
						obstacle = search.obstacle();
					}
					FieldPlane plane = search.plane();
					if (plane == null) {
						continue;
					}
					seen.add(plane);
					long leader = Long.MAX_VALUE;
					for (long key : plane.ring()) {
						leader = Math.min(leader, key);
					}
					if (!chiefs.contains(BlockPos.of(leader))) {
						chiefs.add(BlockPos.of(leader));
					}
					if (leader == self.asLong()) {
						found.add(adopt(context, plane));
					}
				}
			}
		}
		leaders.clear();
		leaders.addAll(chiefs);
		for (Field old : fields) {
			if (!found.contains(old)) {
				clear(context, old);
			}
		}
		fields.clear();
		fields.addAll(found);
	}

	/** Reprend un champ déjà connu (et rebouche ses trous), ou en crée un. */
	private Field adopt(GridContext context, FieldPlane plane) {
		for (Field old : fields) {
			if (old.plane.axis() == plane.axis() && old.plane.size() == plane.size() && old.plane.contains(BlockPos.of(plane.layers().getFirst()[0]))) {
				old.plane = plane;
				for (int layer = 0; layer < Math.min(old.shown, plane.layers().size()); layer++) {
					fill(context, plane, layer);
				}
				return old;
			}
		}
		Field field = new Field(plane);
		// Rechargement du monde : le voile est déjà là, il ne retombe pas pendant que le réseau redémarre.
		long[] centre = plane.layers().getLast();
		if (FieldPlane.isVeil(context.getBlockState(BlockPos.of(centre[0])), plane.axis())) {
			field.shown = plane.layers().size();
			powered = true;
		}
		return field;
	}

	/** Oriente le bloc et relie son tube aux cadres voisins. */
	private void link(GridContext context) {
		BlockState state = getBlockState();
		Direction.Axis best = state.getValue(FieldFrameBlock.AXIS);
		if (!leaders.isEmpty() && context.getBlockEntity(leaders.getFirst()) instanceof FieldFrameBlockEntity leader && !leader.fields.isEmpty()) {
			for (Field field : leader.fields) {
				if (field.plane.ring().contains(gridPos().asLong())) {
					best = field.plane.axis();
				}
			}
		} else {
			int most = links(context, best);
			for (Direction.Axis axis : Direction.Axis.values()) {
				int count = links(context, axis);
				if (count > most) {
					most = count;
					best = axis;
				}
			}
		}
		BlockState wanted = state.setValue(FieldFrameBlock.AXIS, best);
		Direction[] sides = FieldPlane.sides(best);
		for (int i = 0; i < sides.length; i++) {
			wanted = wanted.setValue(FieldFrameBlock.LINKS[i], context.getBlockState(gridPos().relative(sides[i])).getBlock() instanceof FieldFrameBlock);
		}
		if (wanted != state) {
			context.setBlockState(gridPos(), wanted, Block.UPDATE_CLIENTS);
		}
	}

	private int links(GridContext context, Direction.Axis axis) {
		int count = 0;
		for (Direction side : FieldPlane.sides(axis)) {
			count += context.getBlockState(gridPos().relative(side)).getBlock() instanceof FieldFrameBlock ? 1 : 0;
		}
		return count;
	}

	// ---------------------------------------------------------------- marche / arrêt

	@Override
	protected void onEnabledChanged() {
		spread = true;
	}

	/** Un bouton, un capteur ou un clic sur n'importe quel bloc du tour commande tout le champ. */
	private void spreadSwitch(GridContext context) {
		for (BlockPos pos : List.copyOf(leaders)) {
			if (!(context.getBlockEntity(pos) instanceof FieldFrameBlockEntity leader)) {
				continue;
			}
			for (Field field : leader.fields) {
				if (!field.plane.ring().contains(gridPos().asLong())) {
					continue;
				}
				for (long key : field.plane.ring()) {
					if (context.getBlockEntity(BlockPos.of(key)) instanceof FieldFrameBlockEntity frame && frame != this) {
						frame.setEnabled(isEnabled());
						frame.spread = false;
					}
				}
			}
		}
	}

	void toggle(GridContext context, ServerPlayer player) {
		scan(context);
		if (leaders.isEmpty()) {
			player.sendOverlayMessage(obstacle == null ? Component.translatable("message.spacedeco.field.open")
				: Component.translatable("message.spacedeco.field.blocked", obstacle.getX(), obstacle.getY(), obstacle.getZ()));
			return;
		}
		if (!(context.getBlockEntity(leaders.getFirst()) instanceof FieldFrameBlockEntity leader)) {
			return;
		}
		if (leader != this && leader.fields.isEmpty()) {
			leader.scan(context);
		}
		long now = context.level().getGameTime();
		if (leader.isEnabled() && !leader.powered && leader.isFunctional()) {
			player.sendOverlayMessage(Component.translatable("message.spacedeco.field.no_power", kw(leader.maxDemand())));
			return;
		}
		setEnabled(!leader.isEnabled());
		spreadSwitch(context);
		spread = false;
		player.sendOverlayMessage(isEnabled() ? Component.translatable("message.spacedeco.field.on", kw(leader.maxDemand()))
			: Component.translatable("message.spacedeco.field.off"));
	}

	private static String kw(double megawatts) {
		return String.valueOf(Math.round(megawatts * 1000.0));
	}

	// ---------------------------------------------------------------- casse

	@Override
	public void onBlockRemoved() {
		super.onBlockRemoved();
		GridContext context = gridContext();
		if (context == null || context.level().isClientSide()) {
			return;
		}
		for (Field field : fields) {
			clear(context, field);
		}
		fields.clear();
		for (BlockPos pos : leaders) {
			if (!pos.equals(gridPos()) && context.isLoaded(pos) && context.getBlockEntity(pos) instanceof FieldFrameBlockEntity leader) {
				leader.nextScan = 0L;
			}
		}
	}

	/** Le champ est-il entièrement déployé ? (tests) */
	public boolean isUp() {
		return !fields.isEmpty() && fields.stream().allMatch(field -> field.shown == field.plane.layers().size());
	}
}
