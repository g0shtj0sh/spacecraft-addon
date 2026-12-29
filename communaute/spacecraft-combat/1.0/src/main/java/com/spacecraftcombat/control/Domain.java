package com.spacecraftcombat.control;

import com.spacecraft.seat.SeatRights;
import com.spacecraft.seat.SeatSession;
import com.spacecraftcombat.bridge.ShieldBridge;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.power.PowerView;
import com.spacecraftcombat.sim.GroupSequencer;
import com.spacecraftcombat.weapon.CombatArm;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** Un vaisseau et ses parties articulées, dans un niveau. Un vaisseau seulement amarré garde son propre domaine. */
public final class Domain {
	/** Sans battement de la gâchette pendant ce délai, le tir cesse. */
	private static final int TRIGGER_TICKS = 6;

	private final ServerLevel level;
	private final UUID id;
	private final ShipPrefs prefs;
	ShipEntity root;
	final List<CombatArm> arms = new ArrayList<>();
	final List<AntiEmpBlockEntity> turrets = new ArrayList<>();
	final List<DeviceBlockEntity> devices = new ArrayList<>();
	private final Map<Integer, GroupSequencer> sequencers = new HashMap<>();
	private @Nullable UUID shooter;
	private long shooterTick = Long.MIN_VALUE;
	private @Nullable UUID forcer;
	private long forcerTick = Long.MIN_VALUE;
	private final Map<UUID, Designation> designations = new HashMap<>();
	private @Nullable DeviceBlockEntity computer;
	private PowerView power = PowerView.EMPTY;
	long seenTick;

	Domain(ServerLevel level, ShipEntity root) {
		this.level = level;
		this.root = root;
		this.id = root.getUUID();
		this.prefs = ShipCombatData.get(level.getServer()).read(id);
	}

	public UUID id() {
		return id;
	}

	public ShipEntity root() {
		return root;
	}

	public ShipPrefs prefs() {
		return prefs;
	}

	/** À appeler après tout changement des réglages. */
	public void changed() {
		ShipCombatData.get(level.getServer()).write(id, prefs);
	}

	public List<CombatArm> arms() {
		return arms;
	}

	public List<AntiEmpBlockEntity> turrets() {
		return turrets;
	}

	public List<DeviceBlockEntity> devices() {
		return devices;
	}

	public PowerView power() {
		return power;
	}

	public void power(PowerView power) {
		this.power = power;
	}

	GroupSequencer sequencer(int group, int weapon) {
		return sequencers.computeIfAbsent(group * 64 + weapon, key -> new GroupSequencer());
	}

	// --- Poste -----------------------------------------------------------------------------------------------------------------

	/** Session du joueur s'il commande légitimement ce domaine depuis un poste, sinon null. Un siège passager ne donne rien. */
	public @Nullable SeatSession command(ServerPlayer player) {
		SeatSession session = SeatSession.of(player);
		if (session == null || !player.isAlive() || !(session.ship() instanceof ShipEntity ship) || ship.isRemoved()
			|| ShieldBridge.root(ship) != root || ship.seats().isPassengerSeat(session.seat())
			|| !SeatRights.mayOccupy(player, session)) {
			return null;
		}
		return ship.commander() == player || ShipOwnership.mayModify(player, ship) ? session : null;
	}

	void hold(ServerPlayer player, boolean held) {
		if (held) {
			shooter = player.getUUID();
			shooterTick = level.getGameTime();
		} else if (player.getUUID().equals(shooter)) {
			shooter = null;
		}
	}

	/** Joueur qui tient la commande de tir, revalidé à chaque tick. */
	@Nullable ServerPlayer trigger() {
		ServerPlayer player = holder(shooter, shooterTick);
		if (player == null) {
			shooter = null;
		}
		return player;
	}

	void force(ServerPlayer player, boolean held) {
		if (held) {
			forcer = player.getUUID();
			forcerTick = level.getGameTime();
		} else if (player.getUUID().equals(forcer)) {
			forcer = null;
		}
	}

	/** Vrai tant qu'un pilote maintient « Forcer la recharge ». */
	public boolean forced() {
		if (holder(forcer, forcerTick) == null) {
			forcer = null;
		}
		return forcer != null;
	}

	private @Nullable ServerPlayer holder(@Nullable UUID player, long tick) {
		long now = level.getGameTime();
		if (player == null || now < tick || now - tick > TRIGGER_TICKS) {
			return null;
		}
		ServerPlayer online = level.getServer().getPlayerList().getPlayer(player);
		return online != null && command(online) != null ? online : null;
	}

	// --- Ordinateur et cible ------------------------------------------------------------------------------------------------------

	/** Un seul ordinateur en service : le choix du pilote, sinon le meilleur modèle, puis l'identifiant de bloc. */
	void chooseComputer() {
		DeviceBlockEntity best = null;
		int bestLevel = -1;
		for (DeviceBlockEntity device : devices) {
			Catalog.Computer model = device.computer();
			if (model == null || !CombatConfig.catalog().features().computers() || !device.isWorking()) {
				continue;
			}
			int rank = device.blockId() == prefs.computer() ? 100 : rank(model);
			if (rank > bestLevel || rank == bestLevel && best != null && device.blockId() < best.blockId()) {
				best = device;
				bestLevel = rank;
			}
		}
		for (DeviceBlockEntity device : devices) {
			device.select(device == best);
		}
		computer = best;
	}

	private static int rank(Catalog.Computer model) {
		return CombatConfig.catalog().targeting().computers().indexOf(model);
	}

	/** Ordinateur en service et alimenté, ou null. */
	public Catalog.@Nullable Computer computer() {
		return computer != null && computer.isPowered() ? computer.computer() : null;
	}

	public @Nullable DeviceBlockEntity computerBlock() {
		return computer;
	}

	public @Nullable Designation designation(ServerPlayer player) {
		return designations.get(player.getUUID());
	}

	/** Cible de n'importe quel poste autorisé, pour les conditions de tir facultatives. */
	@Nullable Designation designation() {
		return shooter == null ? null : designations.get(shooter);
	}

	void designate(ServerPlayer player, @Nullable Designation target) {
		if (target == null) {
			designations.remove(player.getUUID());
		} else {
			designations.put(player.getUUID(), target);
		}
	}

	/** Une cible perdue ne revient jamais seule : le pilote la désigne de nouveau. */
	void checkDesignations() {
		designations.entrySet().removeIf(entry -> {
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
			SeatSession session = player == null ? null : command(player);
			return session == null || computer() == null || !entry.getValue().visible(level, session, root);
		});
	}

	// --- Disrupteur -------------------------------------------------------------------------------------------------------------------

	void announce() {
		long now = level.getGameTime();
		if (now == prefs.disruption().resumeAt()) {
			tell(Component.translatable("message.spacecraft_combat.disruption.resume"));
		}
		if (now == prefs.disruption().nextAllowed()) {
			tell(Component.translatable("message.spacecraft_combat.disruption.end"));
		}
	}

	private void tell(Component message) {
		for (ServerPlayer player : level.players()) {
			if (command(player) != null) {
				player.sendOverlayMessage(message);
			}
		}
	}
}
