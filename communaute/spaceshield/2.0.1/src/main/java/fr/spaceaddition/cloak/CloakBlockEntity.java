package fr.spaceaddition.cloak;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.gps.GpsEntry;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.link.GridLinkTable;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.SuppliedPower;
import com.spacecraft.logic.ConstructResolver;
import com.spacecraft.logic.StatusDetail;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.attach.ShipAttachment;
import fr.spaceaddition.Meter;
import fr.spaceaddition.Settings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Le générateur de camouflage : tant qu'il est allumé, le vaisseau et tout ce qui y tient sont invisibles. Sa réserve se vide en
 * quelques secondes, puis il s'éteint tout seul et se recharge. Tirer le coupe ; un coup reçu montre le vaisseau un instant.
 */
public final class CloakBlockEntity extends SEBlockEntity implements PowerConsumer, Configurable, StatusDetail {
	/** Ce que fait le camouflage, comme le client le voit. */
	public enum Phase {
		OFF, READY, RECHARGING, STARVED, CLOAKED, SEEN;

		public boolean on() {
			return this == CLOAKED || this == SEEN;
		}
	}

	/** Dans l'état d'écran. */
	public static final String KW = "kw", CHARGE = "charge", BLOCKS = "blocks", LEFT = "left", FULL = "full", PHASE = "phase", SHIP = "ship", USE = "use", MOST = "most";
	private static final String GUI = "gui.spaceshield.cloak.";
	/** Part de la réserve qu'il faut pour disparaître. */
	public static final double START = 0.25;
	private static final int BUSY = 10, CALM = 20;
	/** Le temps que le réseau électrique suive un changement, et la durée d'un refus à l'écran, en ticks. */
	private static final int SETTLE = 10, REFUSED = 60;
	/** Entre deux comptes des blocs, en ticks : caché, puis visible. Les vaisseaux reliés ne sont recherchés que si les attaches ont changé. */
	private static final int COUNT = 20, COUNT_IDLE = 100, SEARCH = 400;
	private static final int DRIFT = 15, REMIND = 600;
	/** Les vaisseaux cachés, et le générateur qui cache chacun. */
	private static final Map<ShipEntity, CloakBlockEntity> COVERED = new WeakHashMap<>();
	/** Faux tant que personne n'est caché : les questions des tourelles, des missiles, des capteurs et du GPS s'arrêtent là. */
	private static boolean some;
	/** Les vaisseaux que le GPS doit taire, relevés au plus une fois par tick pour tous les joueurs. */
	private static final Map<UUID, CloakBlockEntity> SECRET = new HashMap<>();
	private static long secretAt = Long.MIN_VALUE;

	private final SuppliedPower supplied = new SuppliedPower();
	private double charge, power;
	private boolean cloaked, grounded = true, functional, asked;
	private int blocks;
	private @Nullable ShipEntity ship;
	private List<ShipEntity> members = List.of();
	/** Les autres vaisseaux qui disparaissent avec celui-ci, pour les joueurs. */
	private List<Integer> others = List.of();
	private String refusal = "";
	private long refusedUntil, seenUntil, switchedAt, countAt, searchAt;
	private int links = -1;
	private long workAt, workedAt = -1, lastTick = Long.MIN_VALUE;
	private @Nullable CloakPayload shown;
	private long shownAt, lookAt;
	private final Set<UUID> told = new HashSet<>();

	public CloakBlockEntity(BlockPos pos, BlockState state) {
		super(CloakBlocks.CLOAK_ENTITY, pos, state);
		setEnabled(false); // coupé à la pose, comme nos autres blocs
	}

	static void clear() {
		COVERED.clear();
		SECRET.clear();
		some = false;
	}

	// ---------------------------------------------------------------- qui est caché

	/** Le générateur qui cache ce vaisseau en ce moment, même si un coup vient de le montrer. */
	public static @Nullable CloakBlockEntity of(ShipEntity ship) {
		CloakBlockEntity cloak = some ? COVERED.get(ship) : null;
		return cloak != null && cloak.covers(ship.level().getGameTime()) ? cloak : null;
	}

	private boolean covers(long now) {
		return cloaked && !isRemoved() && isWorking() && now - lastTick <= 2;
	}

	/** Personne ne peut le voir, ni les tourelles, ni les missiles, ni les capteurs. */
	public static boolean hidden(ShipEntity ship) {
		if (!some) {
			return false;
		}
		CloakBlockEntity cloak = COVERED.get(ship);
		long now = ship.level().getGameTime();
		return cloak != null && cloak.covers(now) && now >= cloak.seenUntil;
	}

	/** Celui qui est à bord d'un vaisseau caché l'est aussi. */
	public static boolean hidden(Entity entity) {
		if (!some) {
			return false;
		}
		ShipEntity on = carrier(entity);
		return on != null && hidden(on);
	}

	private static @Nullable ShipEntity carrier(Entity entity) {
		if (entity.getVehicle() instanceof ShipEntity seat) {
			return seat;
		}
		ShipAttachment attachment = ShipAttachable.of(entity);
		return attachment != null && entity.level().getEntity(attachment.shipId) instanceof ShipEntity floor ? floor : null;
	}

	/** Les émetteurs GPS que ce joueur peut voir : ceux des vaisseaux cachés manquent, sauf pour l'équipage. */
	public static Collection<GpsEntry> visible(Collection<GpsEntry> entries, ServerPlayer player) {
		if (!some || entries.isEmpty()) {
			return entries;
		}
		long now = player.level().getGameTime();
		if (secretAt != now) {
			secretAt = now;
			SECRET.clear();
			COVERED.entrySet().removeIf(entry -> !entry.getValue().covers(now)); // un vaisseau déchargé ; il se réinscrit s'il revient caché
			some = !COVERED.isEmpty();
			COVERED.forEach((ship, cloak) -> {
				if (now >= cloak.seenUntil) {
					SECRET.put(ship.getUUID(), cloak);
				}
			});
		}
		if (SECRET.isEmpty()) {
			return entries;
		}
		ShipEntity own = carrier(player);
		CloakBlockEntity mine = own == null ? null : of(own);
		List<GpsEntry> left = null;
		int kept = 0;
		for (GpsEntry entry : entries) {
			CloakBlockEntity cloak = entry.ship().isPresent() ? SECRET.get(entry.ship().get()) : null;
			if (cloak == null || cloak == mine) {
				if (left != null) {
					left.add(entry);
				}
				kept++;
			} else if (left == null) { // le premier à taire : on recopie ceux d'avant
				left = new ArrayList<>(entries.size());
				for (GpsEntry before : entries) {
					if (left.size() == kept) {
						break;
					}
					left.add(before);
				}
			}
		}
		return left == null ? entries : left;
	}

	/** Le vaisseau prend un coup : on le voit un instant. */
	public static void struck(ShipEntity ship) {
		CloakBlockEntity cloak = of(ship);
		if (cloak != null) {
			long now = ship.level().getGameTime();
			if (now >= cloak.seenUntil) {
				cloak.workAt = now;
			}
			cloak.seenUntil = now + Math.round(Settings.cloakSeenSeconds * 20);
		}
	}

	/** Le vaisseau tire : le camouflage tombe. */
	public static void fired(ShipEntity ship) {
		CloakBlockEntity cloak = of(ship);
		if (cloak != null) {
			cloak.refuse("status.fired", ship.level().getGameTime());
			cloak.setEnabled(false);
		}
	}

	// ---------------------------------------------------------------- réserve et énergie

	private double useMw() {
		return (Settings.cloakKw + Settings.cloakKwPerBlock * blocks) / 1000.0;
	}

	private double rechargeMw() {
		return (Settings.cloakRechargeKw + Settings.cloakRechargeKwPerBlock * blocks) / 1000.0;
	}

	@Override
	public PowerPriority priority() {
		return PowerPriority.DEFENSE;
	}

	@Override
	public double maxDemand() {
		return Math.max(useMw(), rechargeMw());
	}

	/** Éteint, il demande encore : c'est là qu'il se recharge. */
	@Override
	public double demand() {
		if (!isFunctional() || grounded) {
			return 0.0;
		}
		return cloaked ? useMw() : charge < 1 ? rechargeMw() : 0.0;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (level != null) {
			supplied.set(satisfaction, level.getGameTime());
		}
	}

	/** Part de la réserve gagnée ou perdue en un tick. Mal alimenté, le camouflage s'use jusqu'à trois fois plus vite. */
	private double perTick() {
		return cloaked ? -(1 + 2 * (1 - power)) / (20.0 * Settings.cloakSeconds)
			: charge < 1 && !grounded && functional ? power / (20.0 * Settings.cloakRechargeSeconds) : 0;
	}

	// ---------------------------------------------------------------- chaque tick

	/** Il dort presque tout le temps : un relevé par seconde quand il attend, deux quand il cache le vaisseau. */
	@Override
	public void serverTick(GridContext context) {
		if (level == null) {
			return;
		}
		long now = level.getGameTime();
		lastTick = now;
		if (now < workAt && now >= workedAt && asked == isEnabled() && functional == isFunctional()) {
			return;
		}
		work(context, now);
	}

	private void work(GridContext context, long now) {
		int past = workedAt < 0 ? 1 : (int) Math.clamp(now - workedAt, 0, CALM);
		workedAt = now;
		functional = isFunctional();
		ship = context.ship().orElse(null) instanceof ShipEntity on ? on : null;
		grounded = ship == null;
		if (now >= countAt || isEnabled() != cloaked) {
			count(context, now);
		}
		boolean ready = functional && !grounded;
		// Juste après un changement, l'électricité servie est encore celle d'avant.
		power = now - switchedAt < SETTLE && cloaked ? 1 : Math.min(1.0, supplied.get(now));
		if (ready || cloaked) {
			double before = charge;
			charge = Math.clamp(charge + past * perTick(), 0.0, 1.0);
			if (before < 1 && charge >= 1) {
				context.playSound(gridPos(), SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.7F);
			}
		}
		if (cloaked) {
			if (charge <= 0) {
				setEnabled(false);
			}
			if (!ready || !isEnabled()) {
				appear(context, now);
			}
		} else if (isEnabled()) {
			vanish(context, now, ready);
		}
		asked = isEnabled();
		show(context, now);
		int step = cloaked ? BUSY : CALM;
		workAt = now + step - Math.floorMod(now + gridPos().asLong() + (ship == null ? 0 : ship.getId() * 7L), step);
		// À l'heure juste, pour reparaître ou annoncer qu'il est plein sans retard.
		double each = perTick();
		if (each != 0) {
			workAt = Math.min(workAt, now + Math.max(1, (long) Math.ceil((each < 0 ? charge : 1 - charge) / Math.abs(each))));
		}
		workAt = cloaked && seenUntil > now ? Math.min(workAt, seenUntil) : workAt;
		workAt = refusedUntil > now ? Math.min(workAt, refusedUntil) : workAt;
	}

	/** Compte les blocs de tout ce qui disparaît ensemble, et note qui est caché. */
	private void count(GridContext context, long now) {
		countAt = now + (cloaked || isEnabled() ? COUNT : COUNT_IDLE);
		if (ship == null) {
			members = List.of();
			others = List.of();
			blocks = 0;
			links = -1;
			return;
		}
		GridLinkTable table = GridLinkTable.of(level);
		int version = table == null ? -2 : table.version();
		if (version != links || now >= searchAt || members.getFirst() != ship) {
			links = version;
			searchAt = now + SEARCH;
			search(context);
		} else if (cloaked && COVERED.get(ship) == null) {
			members.forEach(this::cover);
		}
		blocks = 0;
		for (int i = 0; i < members.size(); i++) {
			blocks += members.get(i).getStorage().blockCount();
		}
	}

	private void search(GridContext context) {
		List<ShipEntity> found = new ArrayList<>(1);
		found.add(ship);
		for (GridContext one : ConstructResolver.contexts(context)) {
			if (one.ship().orElse(null) instanceof ShipEntity other && other != ship) {
				found.add(other);
			}
		}
		if (found.equals(members)) {
			return;
		}
		if (cloaked) {
			uncover();
			found.forEach(this::cover);
		}
		members = found;
		others = found.size() == 1 ? List.of() : found.stream().skip(1).limit(64).map(Entity::getId).toList();
	}

	private void cover(ShipEntity other) {
		CloakBlockEntity already = COVERED.get(other);
		if (already == null || !already.covers(lastTick)) {
			COVERED.put(other, this);
		}
		some = true;
		secretAt = Long.MIN_VALUE;
	}

	private void uncover() {
		COVERED.values().removeIf(cloak -> cloak == this);
		some = !COVERED.isEmpty();
		secretAt = Long.MIN_VALUE;
		SECRET.clear();
	}

	private void vanish(GridContext context, long now, boolean ready) {
		String no = !ready ? grounded ? "status.ground" : "status.unbuilt" : charge < START ? "status.low"
			: members.stream().anyMatch(other -> of(other) != null) ? "status.other" : "";
		if (!no.isEmpty()) {
			refuse(no, now);
			setEnabled(false);
			context.playSound(gridPos(), SoundEvents.DISPENSER_FAIL, 0.7F, 0.7F);
			return;
		}
		cloaked = true;
		power = 1;
		switchedAt = now;
		seenUntil = 0;
		refusedUntil = 0;
		members.forEach(this::cover);
		countAt = now + COUNT;
		context.playSound(gridPos(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1.6F, 0.7F);
		setChanged();
	}

	private void appear(GridContext context, long now) {
		cloaked = false;
		switchedAt = now;
		uncover();
		context.playSound(gridPos(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.6F, 0.6F);
		setChanged();
	}

	private void refuse(String why, long now) {
		refusal = why;
		refusedUntil = now + REFUSED;
	}

	private Phase phase() {
		if (grounded || !functional || level == null) {
			return Phase.OFF;
		}
		if (cloaked) {
			return level.getGameTime() < seenUntil ? Phase.SEEN : Phase.CLOAKED;
		}
		return charge >= 1 ? Phase.READY : power < 0.1 && level.getGameTime() - switchedAt > SETTLE ? Phase.STARVED : Phase.RECHARGING;
	}

	/** Prévient les joueurs qui suivent le vaisseau, seulement quand ils ne peuvent pas deviner la suite. */
	private void show(GridContext context, long now) {
		Phase phase = phase();
		BlockState state = getBlockState();
		boolean lit = phase != Phase.OFF;
		if (state.getValue(CloakBlock.LIT) != lit) {
			context.setBlockState(gridPos(), state.setValue(CloakBlock.LIT, lit), Block.UPDATE_CLIENTS);
		}
		if (ship == null) {
			return;
		}
		int charged = (int) Math.ceil(charge * 1000), rate = (int) Math.round(perTick() * 1_200_000);
		if (shown == null || now >= shownAt + REMIND || shown.ship() != ship.getId() || shown.phase() != phase.ordinal() || !shown.others().equals(others)
			|| Math.abs(charged - Math.clamp(shown.charge() + shown.rate() * (now - shownAt) / 1200.0, 0, 1000)) > DRIFT) {
			shown = message(phase, charged, rate, now);
			shownAt = now;
			told.clear();
		} else if (now < lookAt) {
			return;
		}
		lookAt = now + CALM;
		Collection<ServerPlayer> players = PlayerLookup.tracking(ship);
		CloakPayload current = null;
		for (ServerPlayer player : players) {
			if (told.add(player.getUUID()) && ServerPlayNetworking.canSend(player, CloakPayload.TYPE)) {
				current = current == null ? message(phase, charged, rate, now) : current;
				ServerPlayNetworking.send(player, current);
				Meter.stop("envoi cloak", Meter.start());
			}
		}
		if (told.size() > players.size()) {
			told.removeIf(id -> players.stream().noneMatch(player -> player.getUUID().equals(id)));
		}
	}

	private CloakPayload message(Phase phase, int charged, int rate, long now) {
		return new CloakPayload(ship.getId(), gridPos(), phase.ordinal(), charged, rate, (int) Math.clamp(now - switchedAt, 0, 6000), others);
	}

	// ---------------------------------------------------------------- réglages

	@Override
	public Status statusDetail() {
		if (!isFunctional() || level == null) {
			return Status.NONE;
		}
		if (level.getGameTime() < refusedUntil) {
			return new Status(GUI + refusal, "", true);
		}
		return switch (phase()) {
			case OFF -> new Status(GUI + "status.ground", "", true);
			case STARVED -> new Status(GUI + "status.power", "", true);
			case SEEN -> new Status(GUI + "status.seen", "", true);
			case CLOAKED -> new Status(GUI + "status.cloaked", "", false);
			case READY -> new Status(GUI + "status.ready", "", false);
			case RECHARGING -> new Status(GUI + "status.recharging", "", false);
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
		double each = perTick();
		tag.putInt(KW, (int) Math.round(demand() * 1000));
		tag.putInt(USE, (int) Math.round(useMw() * 1000));
		tag.putInt(CHARGE, (int) Math.ceil(charge * 1000));
		tag.putInt(BLOCKS, grounded ? 0 : blocks);
		tag.putInt(PHASE, phase().ordinal());
		tag.putInt(SHIP, ship == null ? -1 : ship.getId());
		// Le temps qu'il reste, ou celui qu'on aurait en partant maintenant.
		tag.putInt(LEFT, (int) Math.ceil(cloaked ? charge / -each / 20 : charge * Settings.cloakSeconds));
		tag.putInt(MOST, (int) Math.round(Settings.cloakSeconds));
		tag.putInt(FULL, cloaked || each <= 0 ? 0 : (int) Math.ceil((1 - charge) / each / 20));
		return tag;
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		if (cloaked) {
			uncover();
		}
	}

	@Override
	public MenuProvider ownScreen() {
		return CloakMenu.provider(this);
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
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putDouble("charge", charge);
	}
}
