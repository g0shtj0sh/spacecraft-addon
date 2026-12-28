package fr.spaceradar;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.comms.TransmitterBlockEntity;
import com.spacecraft.gps.TransmitterKind;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.SuppliedPower;
import com.spacecraft.logic.StatusDetail;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraft.logic.config.CopyableSettings;
import com.spacecraft.ship.ShipEntity;
import fr.spaceradar.RadarPayloads.Contact;
import fr.spaceradar.RadarPayloads.Sweep;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Le radar cherche les autres grilles une fois par tour de parabole, et montre ce qu'il trouve aux joueurs de sa grille. Entre deux tours il
 * ne fait rien : il ne coûte presque rien au serveur. Il écoute par l'antenne de sa grille : sans antenne allumée, il ne marche pas.
 */
public final class RadarBlockEntity extends SEBlockEntity implements PowerConsumer, Configurable, StatusDetail {
	public static final int FIELD_RANGE = ConfigSchema.FIRST_BLOCK_FIELD, FIELD_COCKPIT = FIELD_RANGE + 1, FIELD_ORES = FIELD_RANGE + 2, FIELD_SPEED = FIELD_RANGE + 3;
	/** Dans l'état d'écran. */
	public static final String KW = "kw", KEY = "key", ON = "on";
	/** La vitesse de la parabole, en tours par minute. */
	public static final int MIN_SPEED = 10, MAX_SPEED = 60, SPEED_STEP = 10, SPEED = 20;
	/** Un tour de parabole à la vitesse normale, en ticks. */
	public static final int TURN = 1200 / SPEED;
	/** Le radar ne change pas d'état plus vite, quand le courant va et vient. */
	private static final int SETTLE = 10;
	/** Le radar regarde si sa grille a une antenne, en ticks. */
	private static final int LOOK = 20;
	private static final String GUI = "gui.spaceradar.";

	private final SuppliedPower supplied = new SuppliedPower();
	private int range = 1000, speed = SPEED;
	private boolean cockpit = true;
	/** Faux : il cherche les grilles. Vrai : les gros filons de minerai. */
	private boolean ores;
	private @Nullable CompletableFuture<List<Contact>> search;
	private long sweepAt, changedAt, lookAt;
	/** Une antenne allumée et alimentée est sur la même grille. */
	private boolean antenna;
	private List<Contact> contacts = List.of();

	public RadarBlockEntity(BlockPos pos, BlockState state) {
		super(RadarBlocks.RADAR_ENTITY, pos, state);
	}

	// ---------------------------------------------------------------- énergie

	/** Les minerais se voient à un kilomètre au plus. */
	private int reach() {
		return ores ? Math.min(range, OreScan.MAX_RANGE) : range;
	}

	/** Un tour de parabole, en ticks. */
	private int turn() {
		return 1200 / speed;
	}

	/** En mégawatts : de 9 kW à 250 m jusqu'à 120 kW à 2 km, à la vitesse normale. Trois fois plus vite, presque cinq fois plus. */
	private double power() {
		double part = (double) reach() / RadarScan.MAX_RANGE;
		return 0.12 * Math.pow(part, 1.25) * Math.pow((double) speed / SPEED, 1.4);
	}

	@Override
	public PowerPriority priority() {
		return PowerPriority.UTILITY;
	}

	@Override
	public double maxDemand() {
		return power();
	}

	@Override
	public double demand() {
		return isWorking() && antenna ? power() : 0.0;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (level != null) {
			supplied.set(demand() > 0.0 ? satisfaction : 0.0, level.getGameTime());
		}
	}

	private boolean running() {
		return getBlockState().getValue(RadarBlock.LIT);
	}

	// ---------------------------------------------------------------- antenne

	/** Au chargement, l'antenne n'a pas encore fait son premier tick : le radar garde son état jusqu'au premier regard. */
	private void look(GridContext context, long now) {
		if (lookAt == 0) {
			antenna = running();
			lookAt = now + LOOK;
		} else if (now >= lookAt || now < lookAt - LOOK) {
			lookAt = now + LOOK;
			antenna = isWorking() && hasAntenna(context);
		}
	}

	private static boolean hasAntenna(GridContext context) {
		for (SEBlockEntity block : context.grid().blockEntities()) {
			if (block instanceof TransmitterBlockEntity other && other.kind() == TransmitterKind.ANTENNA && !other.isRemoved() && other.isActive()) {
				return true;
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- recherche

	@Override
	public void serverTick(GridContext context) {
		if (!(context.level() instanceof ServerLevel level)) {
			return;
		}
		long now = level.getGameTime();
		look(context, now);
		boolean lit = running(), on = isWorking() && antenna && supplied.get(now) >= 0.99;
		if (on != lit && (now >= changedAt + SETTLE || now < changedAt)) {
			changedAt = now;
			context.setBlockState(gridPos(), getBlockState().setValue(RadarBlock.LIT, on), Block.UPDATE_CLIENTS);
			dress(context);
			context.playSound(gridPos(), on ? RadarBlocks.START : RadarBlocks.STOP, 1.0F, 1.0F);
			if (on) {
				sweepAt = now + TURN / 3; // le temps de prendre son élan
			} else {
				contacts = List.of();
				search = null;
				show(context, level, false);
			}
			return;
		}
		if (lit && ores) {
			OreScan.tick(level);
			if (search != null && search.isDone()) {
				contacts = search.isCompletedExceptionally() ? List.of() : search.join();
				search = null;
				show(context, level, true);
			}
		}
		if (!lit || now < sweepAt && now > sweepAt - 2 * turn()) {
			return;
		}
		sweepAt = now + turn();
		RadarPayloads.Pace.tell(level, origin(context), key(context), speed);
		dress(context);
		if (!ores) {
			contacts = RadarScan.scan(context, this, origin(context), range);
		} else if (search == null) {
			search = OreScan.start(level, origin(context), reach());
		}
		show(context, level, true);
	}

	/** Tout le socle s'allume et s'éteint avec la case principale. */
	private void dress(GridContext context) {
		BlockState state = getBlockState();
		for (var cell : ((RadarBlock) RadarBlocks.RADAR).secondaryCells(state, gridPos())) {
			BlockState now = context.getBlockState(cell.pos());
			if (now.is(RadarBlocks.RADAR) && now.getValue(RadarBlock.LIT) != state.getValue(RadarBlock.LIT)) {
				context.setBlockState(cell.pos(), now.setValue(RadarBlock.LIT, state.getValue(RadarBlock.LIT)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	private Vec3 origin(GridContext context) {
		return context.toWorld(Vec3.atLowerCornerOf(gridPos()).add(1, 2, 1));
	}

	private long key(GridContext context) {
		return RadarPayloads.key(context.ship().orElse(null) instanceof ShipEntity ship ? ship.getUUID() : null, gridPos());
	}

	private Sweep sweep(GridContext context, boolean on) {
		return new Sweep(key(context), on, cockpit, reach(), speed, origin(context), contacts);
	}

	/** Seuls ceux qui le regardent le reçoivent : son écran est ouvert, ou ils sont assis dans son vaisseau. */
	private void show(GridContext context, ServerLevel level, boolean on) {
		ShipEntity ship = context.ship().orElse(null) instanceof ShipEntity found ? found : null;
		Sweep sweep = null;
		for (ServerPlayer player : level.players()) {
			if (player.containerMenu instanceof RadarMenu menu && menu.configTarget() == this || ship != null && player.getVehicle() == ship) {
				if (ServerPlayNetworking.canSend(player, Sweep.TYPE)) {
					sweep = sweep == null ? sweep(context, on) : sweep;
					ServerPlayNetworking.send(player, sweep);
				}
			}
		}
	}

	/** L'écran vient de s'ouvrir : il n'attend pas la fin du tour. */
	void greet(ServerPlayer player, GridContext context) {
		if (running() && ServerPlayNetworking.canSend(player, Sweep.TYPE)) {
			ServerPlayNetworking.send(player, sweep(context, true));
		}
	}

	// ---------------------------------------------------------------- réglages

	@Override
	public Status statusDetail() {
		if (!isWorking()) {
			return Status.NONE;
		}
		return running() ? new Status(GUI + "status.on", "", false) : new Status(GUI + (antenna ? "status.power" : "status.antenna"), "", true);
	}

	@Override
	public CompoundTag screenState() {
		Status detail = statusDetail();
		CompoundTag tag = new CompoundTag();
		if (!detail.isEmpty()) {
			tag.putString(BlockConfigService.STATUS, detail.key());
			tag.putBoolean(BlockConfigService.STATUS_BAD, detail.bad());
		}
		GridContext context = gridContext();
		tag.putInt(KW, (int) Math.round(power() * 1000));
		tag.putLong(KEY, RadarPayloads.key(context != null && context.ship().orElse(null) instanceof ShipEntity ship ? ship.getUUID() : null, gridPos()));
		tag.putBoolean(ON, running());
		return tag;
	}

	@Override
	public MenuProvider ownScreen() {
		return RadarMenu.provider(this);
	}

	@Override
	public ConfigSchema schema() {
		return ConfigSchema.of(ConfigField.number(FIELD_RANGE, GUI + "range", RadarScan.MIN_RANGE, RadarScan.MAX_RANGE, RadarScan.RANGE_STEP),
			ConfigField.bool(FIELD_COCKPIT, GUI + "cockpit"), ConfigField.bool(FIELD_ORES, GUI + "ores"),
			ConfigField.number(FIELD_SPEED, GUI + "sweep", MIN_SPEED, MAX_SPEED, SPEED_STEP));
	}

	@Override
	public CopyableSettings copyable() {
		return CopyableSettings.own(List.of(FIELD_RANGE, FIELD_COCKPIT, FIELD_ORES, FIELD_SPEED));
	}

	@Override
	public boolean configure(ServerPlayer player, int fieldId, ConfigValue value) {
		if (fieldId == FIELD_RANGE && value instanceof ConfigValue.Num number) {
			range = clean((int) Math.round(number.value()));
		} else if (fieldId == FIELD_SPEED && value instanceof ConfigValue.Num number) {
			speed = cleanSpeed((int) Math.round(number.value()));
		} else if (fieldId == FIELD_COCKPIT && value instanceof ConfigValue.Bool shown) {
			cockpit = shown.value();
		} else if (fieldId == FIELD_ORES && value instanceof ConfigValue.Bool mode) {
			if (ores != mode.value()) {
				ores = mode.value();
				contacts = List.of();
				search = null;
			}
		} else {
			return false;
		}
		sweepAt = Math.min(sweepAt, level == null ? 0 : level.getGameTime() + 5);
		setChanged();
		return true;
	}

	@Override
	public @Nullable ConfigValue configValue(int fieldId) {
		return fieldId == FIELD_RANGE ? new ConfigValue.Num(range) : fieldId == FIELD_COCKPIT ? new ConfigValue.Bool(cockpit)
			: fieldId == FIELD_ORES ? new ConfigValue.Bool(ores) : fieldId == FIELD_SPEED ? new ConfigValue.Num(speed) : null;
	}

	private static int cleanSpeed(int speed) {
		return Math.clamp(Math.round((float) speed / SPEED_STEP) * SPEED_STEP, MIN_SPEED, MAX_SPEED);
	}

	private static int clean(int range) {
		return Math.clamp(Math.round((float) range / RadarScan.RANGE_STEP) * RadarScan.RANGE_STEP, RadarScan.MIN_RANGE, RadarScan.MAX_RANGE);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		range = clean(input.getIntOr("range", 1000));
		cockpit = input.getBooleanOr("cockpit", true);
		ores = input.getBooleanOr("ores", false);
		speed = cleanSpeed(input.getIntOr("speed", SPEED));
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("range", range);
		output.putBoolean("cockpit", cockpit);
		output.putBoolean("ores", ores);
		output.putInt("speed", speed);
	}
}
