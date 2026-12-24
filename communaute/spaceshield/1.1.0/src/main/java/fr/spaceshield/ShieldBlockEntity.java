package fr.spaceshield;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.SuppliedPower;
import com.spacecraft.logic.StatusDetail;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraft.ship.ShipEntity;
import fr.spaceshield.cloak.CloakBlockEntity;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Le générateur de bouclier : une réserve de points qui encaisse les coups à la place de la coque. Plus le vaisseau est grand, plus
 * il en a, et plus il coûte d'énergie. Un seul par vaisseau protège : les autres attendent.
 */
public final class ShieldBlockEntity extends SEBlockEntity implements PowerConsumer, Configurable, StatusDetail {
	/** Ce que fait le bouclier, comme le client le voit. */
	public enum Phase {
		OFF, CHARGING, UP, BROKEN, STARVED
	}

	/** Dans l'état d'écran. */
	public static final String KW = "kw", POINTS = "points", CAPACITY = "capacity", BLOCKS = "blocks", SECONDS = "seconds", SHARE = "share", PHASE = "phase", SHIP = "ship";
	private static final String GUI = "gui.spaceshield.";
	/** Part de la réserve à partir de laquelle le bouclier se lève. */
	private static final double RISE = 0.05;
	/** Pause avant de se recharger, après un coup puis après une rupture, en ticks. */
	private static final int HIT_PAUSE = 80, BREAK_PAUSE = 400;
	private static final int MAX_HITS = 6;
	/** Entre deux relevés complets, en ticks : quand quelque chose bouge, puis quand rien ne bouge. */
	private static final int BUSY = 5, CALM = 20;
	/** Au plus un envoi de coups tous les deux ticks, et un son tous les quatre. */
	private static final int STRIKE_GAP = 2, SOUND_GAP = 4;
	/** L'écart que le client peut avoir sur la charge, en pour mille, et le temps entre deux rappels, en ticks. */
	private static final int DRIFT = 15, REMIND = 200;

	/** Le générateur qui protège chaque vaisseau. */
	private static final Map<ShipEntity, ShieldBlockEntity> LEADERS = new WeakHashMap<>();

	private final SuppliedPower supplied = new SuppliedPower();
	/** Part de la réserve, de 0 à 1 : elle reste la même quand le vaisseau grandit. */
	private double charge;
	private boolean up, broken, alone = true, grounded, starved;
	private int blocks;
	private long pauseUntil, lastTick = Long.MIN_VALUE;
	private double power;
	private @Nullable ShipEntity ship;
	/** Le prochain relevé, le dernier, et si le bloc marchait alors. */
	private long workAt, workedAt = -1;
	private boolean working;
	/** Les coups pas encore montrés : x, y, z et force de chacun. */
	private final float[] hits = new float[MAX_HITS * 4];
	private int hitCount;
	private long struckAt, soundAt;
	private ShieldPayloads.@Nullable State shown;
	private long shownAt, lookAt;
	private final Set<UUID> told = new HashSet<>();

	public ShieldBlockEntity(BlockPos pos, BlockState state) {
		super(ShieldBlocks.SHIELD_ENTITY, pos, state);
		setEnabled(false); // coupé à la pose, comme le rayon tracteur
	}

	/** Le générateur qui protège ce vaisseau en ce moment, s'il y en a un. Camouflé, le vaisseau n'a plus de bouclier. */
	static @Nullable ShieldBlockEntity of(ShipEntity ship) {
		ShieldBlockEntity shield = LEADERS.isEmpty() ? null : LEADERS.get(ship);
		return shield != null && shield.alive(ship.level().getGameTime()) && shield.up && CloakBlockEntity.of(ship) == null ? shield : null;
	}

	static void clear() {
		LEADERS.clear();
	}

	private boolean alive(long now) {
		return !isRemoved() && isWorking() && now - lastTick <= 2;
	}

	// ---------------------------------------------------------------- réserve et énergie

	private double capacity() {
		return ShieldConfig.shieldPoints + ShieldConfig.shieldPointsPerBlock * blocks;
	}

	private double idleMw() {
		return (ShieldConfig.shieldIdleKw + ShieldConfig.shieldIdleKwPerBlock * blocks) / 1000.0;
	}

	private double chargeMw() {
		return (ShieldConfig.shieldChargeKw + ShieldConfig.shieldChargeKwPerBlock * blocks) / 1000.0;
	}

	private boolean charging(long now) {
		return charge < 1 && now >= pauseUntil;
	}

	/** Part d'un coup arrêtée : tout au-dessus de la moitié de la réserve, puis de moins en moins, et moins encore si le courant manque. */
	private double share() {
		return Math.min(1.0, 0.5 + charge) * (0.5 + 0.5 * Math.min(1.0, power));
	}

	@Override
	public PowerPriority priority() {
		return PowerPriority.DEFENSE;
	}

	@Override
	public double maxDemand() {
		return chargeMw();
	}

	@Override
	public double demand() {
		if (!isWorking() || !alone || grounded || level == null) {
			return 0.0;
		}
		return charging(level.getGameTime()) ? chargeMw() : idleMw();
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (level != null) {
			supplied.set(satisfaction, level.getGameTime());
		}
	}

	// ---------------------------------------------------------------- coups

	/**
	 * Encaisse un coup de {@code points}, qui use {@code weight} fois autant de réserve. Rend ce qui passe quand même.
	 * {@code x}, {@code y} et {@code z} : le point touché, dans le repère du vaisseau.
	 */
	double absorb(double points, double weight, double x, double y, double z) {
		if (!(points > 0) || !up || level == null) {
			return points;
		}
		double capacity = capacity(), left = charge * capacity;
		double taken = Math.min(left, points * share() * weight);
		long now = level.getGameTime();
		charge = Math.max(0, (left - taken) / capacity);
		pauseUntil = Math.max(pauseUntil, now + HIT_PAUSE);
		remember((float) x, (float) y, (float) z, (float) (taken / capacity));
		if (charge < 0.002) {
			charge = 0;
			up = false;
			broken = true;
			pauseUntil = now + BREAK_PAUSE;
		}
		workAt = Math.min(workAt, broken ? now : struckAt + STRIKE_GAP);
		return points - taken / weight;
	}

	/** Regroupe les coups voisins du même tick : le dessin n'en a pas besoin de plus. */
	private void remember(float x, float y, float z, float force) {
		for (int i = 0; i < hitCount; i++) {
			float dx = hits[i * 4] - x, dy = hits[i * 4 + 1] - y, dz = hits[i * 4 + 2] - z;
			if (i == MAX_HITS - 1 || dx * dx + dy * dy + dz * dz < 6) {
				hits[i * 4 + 3] += force;
				return;
			}
		}
		int n = hitCount++ * 4;
		hits[n] = x;
		hits[n + 1] = y;
		hits[n + 2] = z;
		hits[n + 3] = force;
	}

	// ---------------------------------------------------------------- chaque tick

	/**
	 * Il dort presque tout le temps : un relevé par seconde quand il est plein ou coupé, quatre quand il se charge, et tout de suite
	 * après un coup ou un réglage. Un vaisseau de plus ne coûte donc presque rien au serveur.
	 */
	@Override
	public void serverTick(GridContext context) {
		if (level == null) {
			return;
		}
		long now = level.getGameTime();
		lastTick = now;
		if (now < workAt && now >= workedAt && working == isWorking()) {
			return;
		}
		work(context, now);
	}

	private void work(GridContext context, long now) {
		// Juste allumé ou éteint : le temps passé dans l'autre état ne compte pas.
		int past = workedAt < 0 || working != isWorking() ? 1 : (int) Math.clamp(now - workedAt, 1, CALM);
		workedAt = now;
		working = isWorking();
		ship = context.ship().orElse(null) instanceof ShipEntity on ? on : null;
		grounded = ship == null;
		if (ship != null) {
			blocks = ship.getStorage().blockCount();
			lead(ship, now);
		} else {
			alone = true;
		}
		boolean on = working && alone && !grounded;
		power = on ? Math.min(1.0, supplied.get(now)) : 0.0;
		starved = on && power < 0.1;
		double before = charge;
		if (!on) {
			charge = Math.max(0, charge - 0.01 * past); // coupé : il se vide en cinq secondes
		} else if (starved) {
			charge = Math.max(0, charge - 0.0025 * past); // sans courant : en vingt secondes
		} else if (charging(now)) {
			broken = false;
			// La pause a pu finir entre deux relevés.
			charge = Math.min(1, charge + Math.min(past, now - pauseUntil + 1) * perTick());
			if (charge >= 1) {
				context.playSound(gridPos(), SoundEvents.BEACON_POWER_SELECT, 0.7F, 1.3F);
			}
		}
		if (!on || charge <= 0) {
			up = false;
			broken &= on;
		} else if (!broken && charge >= RISE && !up) {
			up = true;
			context.playSound(gridPos(), SoundEvents.BEACON_ACTIVATE, 0.8F, 1.2F);
		}
		if (hitCount > 0 && (broken || now >= struckAt + STRIKE_GAP)) {
			strike(context, now, broken);
		}
		if (grounded && charge != before) {
			setChanged(); // à bord, SpaceCraft relit tout à chaque sauvegarde
		}
		show(context, now);
		boolean calm = hitCount == 0 && (on && !starved ? charge >= 1 : charge <= 0);
		int step = calm ? CALM : BUSY;
		// Chacun son tour : les vaisseaux d'une flotte ne travaillent pas tous au même tick.
		workAt = now + step - Math.floorMod(now + gridPos().asLong() + (ship == null ? 0 : ship.getId() * 7L), step);
		if (hitCount > 0) {
			workAt = Math.min(workAt, struckAt + STRIKE_GAP);
		}
	}

	/** Un seul générateur protège le vaisseau : le premier qui marche, jusqu'à ce qu'il s'arrête. */
	private void lead(ShipEntity ship, long now) {
		ShieldBlockEntity leader = LEADERS.get(ship);
		if (!working) {
			alone = true;
			if (leader == this) {
				LEADERS.remove(ship);
			}
			return;
		}
		if (leader != this && (leader == null || !leader.alive(now))) {
			LEADERS.put(ship, this);
			leader = this;
		}
		alone = leader == this;
	}

	/** Part de la réserve gagnée en un tick de charge. */
	private double perTick() {
		return power / (20.0 * Math.max(1.0, ShieldConfig.shieldChargeSeconds));
	}

	private void strike(GridContext context, long now, boolean burst) {
		BlockPos near = BlockPos.containing(hits[0], hits[1], hits[2]);
		if (burst) {
			context.playSound(near, SoundEvents.GLASS_BREAK, 2.0F, 0.6F);
			context.playSound(gridPos(), SoundEvents.BEACON_DEACTIVATE, 1.5F, 0.8F);
		} else if (now >= soundAt) {
			soundAt = now + SOUND_GAP;
			context.playSound(near, SoundEvents.AMETHYST_BLOCK_HIT, 1.6F, (float) (0.6 + 0.5 * charge));
		}
		if (ship != null) {
			List<ShieldPayloads.Hit.Point> points = new ArrayList<>(hitCount);
			for (int i = 0; i < hitCount; i++) {
				points.add(new ShieldPayloads.Hit.Point(hits[i * 4], hits[i * 4 + 1], hits[i * 4 + 2], hits[i * 4 + 3]));
			}
			var hit = new ShieldPayloads.Hit(ship.getId(), gridPos(), permille(), burst, points);
			for (ServerPlayer player : PlayerLookup.tracking(ship)) {
				send(player, hit);
			}
			if (shown != null) { // ce message donne aussi la charge
				shown = new ShieldPayloads.State(shown.ship(), shown.pos(), shown.phase(), hit.charge(), !burst, shown.seconds(), 0);
				shownAt = now;
			}
		}
		hitCount = 0;
		struckAt = now;
	}

	private int permille() {
		return (int) Math.ceil(charge * 1000);
	}

	private Phase phase() {
		if (!isWorking() || !alone || grounded) {
			return Phase.OFF;
		}
		return broken ? Phase.BROKEN : starved ? Phase.STARVED : charge >= 0.999 ? Phase.UP : Phase.CHARGING;
	}

	/** Secondes avant que la réserve soit pleine, ou que la recharge reprenne après une rupture. */
	private int seconds(long now) {
		long pause = Math.max(0, pauseUntil - now);
		return broken ? (int) Math.ceil(pause / 20.0)
			: (int) Math.ceil(pause / 20.0 + (1 - charge) * ShieldConfig.shieldChargeSeconds / Math.max(0.1, power));
	}

	/** La charge gagnée ou perdue, en pour mille par minute : le client continue tout seul entre deux messages. */
	private int rate(long now) {
		double each = !working || !alone || grounded ? -0.01 : starved ? -0.0025 : charging(now) ? perTick() : 0;
		return (int) Math.round(each * 1_200_000);
	}

	/** Prévient les joueurs qui suivent le vaisseau, seulement quand ils ne peuvent pas deviner la suite. */
	private void show(GridContext context, long now) {
		Phase phase = phase();
		BlockState state = getBlockState();
		boolean lit = phase != Phase.OFF;
		if (state.getValue(ShieldBlock.LIT) != lit) {
			context.setBlockState(gridPos(), state.setValue(ShieldBlock.LIT, lit), Block.UPDATE_CLIENTS);
		}
		if (ship == null) {
			return;
		}
		int charged = permille(), rate = rate(now);
		if (shown == null || now >= shownAt + REMIND || shown.ship() != ship.getId() || shown.phase() != phase.ordinal() || shown.up() != up
			|| shown.rate() == 0 != (rate == 0) || Math.abs(charged - Math.clamp(shown.charge() + shown.rate() * (now - shownAt) / 1200.0, 0, 1000)) > DRIFT) {
			shown = new ShieldPayloads.State(ship.getId(), gridPos(), phase.ordinal(), charged, up, broken ? seconds(now) : 0, rate);
			shownAt = now;
			told.clear();
		} else if (now < lookAt) {
			return;
		}
		lookAt = now + CALM;
		Collection<ServerPlayer> players = PlayerLookup.tracking(ship);
		// Un nouveau venu reçoit la charge d'aujourd'hui, pas celle du dernier message.
		ShieldPayloads.State current = shown;
		for (ServerPlayer player : players) {
			if (told.add(player.getUUID())) {
				if (current.charge() != charged) {
					current = new ShieldPayloads.State(ship.getId(), gridPos(), phase.ordinal(), charged, up, broken ? seconds(now) : 0, rate);
				}
				send(player, current);
			}
		}
		if (told.size() > players.size()) {
			told.removeIf(id -> players.stream().noneMatch(player -> player.getUUID().equals(id)));
		}
	}

	private static void send(ServerPlayer player, CustomPacketPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			fr.spaceshield.Meter.stop("envoi " + payload.type().id().getPath(), fr.spaceshield.Meter.start());
			ServerPlayNetworking.send(player, payload);
		}
	}

	// ---------------------------------------------------------------- réglages

	@Override
	public Status statusDetail() {
		if (!isWorking()) {
			return Status.NONE;
		}
		if (grounded) {
			return new Status(GUI + "status.ground", "", true);
		}
		if (!alone) {
			return new Status(GUI + "status.other", "", true);
		}
		return switch (phase()) {
			case BROKEN -> new Status(GUI + "status.broken", "", true);
			case STARVED -> new Status(GUI + "status.power", "", true);
			case UP -> new Status(GUI + "status.up", "", false);
			default -> new Status(GUI + (up ? "status.recharging" : "status.charging"), "", false);
		};
	}

	@Override
	public CompoundTag screenState() {
		Status detail = statusDetail();
		CompoundTag tag = new CompoundTag();
		if (!detail.isEmpty()) {
			tag.putString(BlockConfigService.STATUS, detail.key());
			tag.putBoolean(BlockConfigService.STATUS_BAD, detail.bad());
		}
		tag.putInt(KW, (int) Math.round(demand() * 1000));
		tag.putInt(CAPACITY, (int) Math.round(capacity()));
		tag.putInt(POINTS, (int) Math.round(capacity() * charge));
		tag.putInt(BLOCKS, grounded ? 0 : blocks);
		tag.putInt(PHASE, phase().ordinal());
		tag.putInt(SHIP, ship == null ? -1 : ship.getId());
		tag.putInt(SHARE, up ? (int) Math.round(share() * 100) : 0);
		tag.putInt(SECONDS, level == null || phase() == Phase.UP || phase() == Phase.OFF || phase() == Phase.STARVED ? 0 : seconds(level.getGameTime()));
		return tag;
	}

	@Override
	public MenuProvider ownScreen() {
		return ShieldMenu.provider(this);
	}

	@Override
	public ConfigSchema schema() {
		return ConfigSchema.EMPTY;
	}

	@Override
	public boolean configure(ServerPlayer player, int fieldId, ConfigValue value) {
		return false;
	}

	@Override
	public @Nullable ConfigValue configValue(int fieldId) {
		return null;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		charge = Math.clamp(input.getDoubleOr("charge", 0), 0.0, 1.0);
		up = input.getBooleanOr("up", false);
		broken = input.getBooleanOr("broken", false);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putDouble("charge", charge);
		output.putBoolean("up", up);
		output.putBoolean("broken", broken);
	}
}
