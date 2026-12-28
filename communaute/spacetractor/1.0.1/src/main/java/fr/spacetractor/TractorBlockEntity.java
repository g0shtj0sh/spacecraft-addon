package fr.spacetractor;

import com.spacecraft.access.AccessRules;
import com.spacecraft.content.blockentity.SEBlockEntity;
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
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.CarriedEntities;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.attach.ShipAttachment;
import com.spacecraft.ship.dock.ShipCluster;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.ship.physics.GravityField;
import com.spacecraft.survival.impact.PlayerImpacts;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.jspecify.annotations.Nullable;

/** Tire vers lui les objets et un petit vaisseau à la fois, dans un couloir étroit devant le bloc. */
public final class TractorBlockEntity extends SEBlockEntity implements PowerConsumer, Configurable, StatusDetail {
	/** Rayon du couloir, en blocs. */
	static final double RADIUS = 2.5;
	/** Vitesse d'un objet, en blocs par tick. */
	private static final double ITEM_SPEED = 0.45;
	/** Vitesse d'un joueur, en blocs par tick : 7 m/s, un peu plus qu'en courant. */
	public static final double PLAYER_SPEED = 0.35;
	/** Temps de réponse de la traction, en secondes. */
	private static final double RESPONSE = 0.7;
	private static final int MAX_ITEMS = 48, LOOK_EVERY = 10;
	private static final double SEE_DISTANCE = 96.0;
	private static final double IDLE_MW = 0.01, ITEMS_MW = 0.05, PLAYERS_MW = 0.1;

	/** Dans l'état d'écran : la puissance demandée et le poids de ce qui est tenu, en tonnes. */
	public static final String KW = "kw", MASS = "mass";
	public static final int FIELD_PUSH = ConfigSchema.FIRST_BLOCK_FIELD, FIELD_RANGE = FIELD_PUSH + 1, FIELD_STOP = FIELD_PUSH + 2,
		FIELD_SHIPS = FIELD_PUSH + 3, FIELD_ITEMS = FIELD_PUSH + 4, FIELD_PLAYERS = FIELD_PUSH + 5;
	private static final String GUI = "gui.spacetractor.";
	private static final ConfigSchema SCHEMA = ConfigSchema.of(
		ConfigField.choice(FIELD_PUSH, GUI + "mode", List.of(GUI + "mode.pull", GUI + "mode.push")),
		ConfigField.number(FIELD_RANGE, GUI + "range", 4, TractorConfig.tractorMaxRange, 1),
		ConfigField.number(FIELD_STOP, GUI + "stop", 1, 16, 1),
		ConfigField.bool(FIELD_SHIPS, GUI + "ships"),
		ConfigField.bool(FIELD_ITEMS, GUI + "items"),
		ConfigField.bool(FIELD_PLAYERS, GUI + "players"));

	/** Pourquoi le rayon ne tire rien. */
	private enum Refusal {
		NONE(""), HEAVY("heavy"), PARKED("parked"), OWNED("owned"), BLOCKED("blocked");

		final String key;

		Refusal(String key) {
			this.key = key;
		}
	}

	private boolean push, ships = true, items = true, players = true;
	private int range = Math.min(24, TractorConfig.tractorMaxRange), stop = 4;

	private final SuppliedPower supplied = new SuppliedPower();
	private @Nullable ShipEntity target;
	/** Le vaisseau sans pilote dont on a coupé les stabilisateurs : on les lui rend dès qu'il est lâché. */
	private @Nullable UUID braked;
	private List<ItemEntity> caught = List.of();
	private List<ServerPlayer> grabbed = List.of();
	private Refusal refusal = Refusal.NONE;
	private boolean starved;
	private double load;
	private double reach;
	private long restUntil;
	private TractorPayloads.@Nullable Beam shown;
	private final Set<UUID> told = new HashSet<>();

	public TractorBlockEntity(BlockPos pos, BlockState state) {
		super(TractorBlocks.TRACTOR_ENTITY, pos, state);
		setEnabled(false); // coupé à la pose : c'est le joueur qui l'allume
	}

	// ---------------------------------------------------------------- énergie

	@Override
	public PowerPriority priority() {
		return PowerPriority.UTILITY;
	}

	@Override
	public double maxDemand() {
		return Math.max(IDLE_MW, TractorConfig.tractorKw / 1000.0);
	}

	@Override
	public double demand() {
		if (!isWorking()) {
			return 0.0;
		}
		if (target != null) {
			return Math.max(IDLE_MW, TractorConfig.tractorKw / 1000.0 * (0.25 + 0.75 * load));
		}
		return grabbed.isEmpty() && caught.isEmpty() ? IDLE_MW : Math.min(grabbed.isEmpty() ? ITEMS_MW : PLAYERS_MW, maxDemand());
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (level != null) {
			supplied.set(satisfaction, level.getGameTime());
		}
	}

	// ---------------------------------------------------------------- chaque tick

	@Override
	public void serverTick(GridContext context) {
		if (!(context.level() instanceof ServerLevel world)) {
			return;
		}
		long now = world.getGameTime();
		double power = isWorking() ? Math.min(1.0, supplied.get(now)) : 0.0;
		boolean lit = power >= 0.2;
		if (isWorking() && !lit && (target != null || !caught.isEmpty() || !grabbed.isEmpty())) {
			// Réseau trop faible : une pause, sinon le rayon clignoterait.
			restUntil = now + 60;
		}
		starved = isWorking() && (!lit || now < restUntil);
		if (!lit || now < restUntil) {
			let(context);
			caught = List.of();
			grabbed = List.of();
			refusal = Refusal.NONE;
			giveBrakesBack(world);
			show(context, null, lit ? TractorBlock.Beam.IDLE : TractorBlock.Beam.OFF, 0);
			return;
		}
		ShipEntity own = context.ship().orElse(null) instanceof ShipEntity ship ? ship : null;
		Vec3 dir = getBlockState().getValue(TractorBlock.FACING).getUnitVec3();
		Vec3 from = Vec3.atCenterOf(gridPos()).add(dir.scale(0.5));
		if (own != null) {
			ShipTransform pose = own.getTransform();
			from = pose.toWorld(from);
			dir = pose.toWorldDir(dir);
		}
		boolean look = (now + gridPos().asLong()) % LOOK_EVERY == 0;
		if (target != null && !holds(target, own, from, dir, look)) {
			let(context);
		}
		if (look) {
			ShipEntity before = target;
			look(world, own, from, dir);
			if (target != null && before == null) {
				context.playSound(gridPos(), SoundEvents.BEACON_ACTIVATE, 0.6F, 1.5F);
			}
		}
		if (target != null) {
			cutBrakes(target);
			pull(world, target, own, from, dir, power, now);
			if (now % 50 == 0) {
				context.playSound(gridPos(), SoundEvents.BEACON_AMBIENT, 0.9F, 0.7F);
			}
		} else {
			load = 0;
			giveBrakesBack(world);
		}
		double furthest = Math.max(pullItems(context, own, from, dir), pullPlayers(world, own, from, dir));
		boolean small = !caught.isEmpty() || !grabbed.isEmpty();
		show(context, target, target != null || small ? TractorBlock.Beam.ACTIVE : TractorBlock.Beam.IDLE,
			target == null && small ? Math.max(3, furthest + 0.5) : reach);
	}

	private void let(GridContext context) {
		if (target != null) {
			target = null;
			load = 0;
			context.playSound(gridPos(), SoundEvents.BEACON_DEACTIVATE, 0.5F, 1.4F);
		}
	}

	// ---------------------------------------------------------------- vaisseaux

	/** Cherche un vaisseau dans le couloir et jusqu'où va le rayon ; garde celui qu'il tient déjà. */
	private void look(ServerLevel world, @Nullable ShipEntity own, Vec3 from, Vec3 dir) {
		Vec3 end = from.add(dir.scale(range));
		HitResult wall = world.clip(new ClipContext(from.add(dir.scale(0.05)), end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
		reach = wall.getType() == HitResult.Type.MISS ? range : wall.getLocation().distanceTo(from);
		if (own != null && ShipRaycast.clip(own, from.add(dir.scale(0.05)), end) instanceof ShipRaycast.Hit hull) {
			reach = Math.min(reach, hull.location().distanceTo(from));
		}
		collect(world, from, dir);
		boolean none = grabbed.isEmpty();
		grab(world, from, dir);
		if (none && !grabbed.isEmpty()) {
			world.playSound(null, from.x, from.y, from.z, SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.7F);
		}
		if (target != null) {
			return;
		}
		refusal = Refusal.NONE;
		if (!ships) {
			return;
		}
		ShipEntity best = null;
		double nearest = Double.MAX_VALUE;
		for (ShipEntity ship : ShipManager.get(world).intersecting(new AABB(from, end).inflate(RADIUS))) {
			double distance = ship == own || together(ship, own) ? Double.MAX_VALUE : touch(ship, from, dir);
			if (distance < nearest) {
				nearest = distance;
				best = ship;
			}
		}
		if (best == null || push && near(best, from, dir) >= range) {
			return;
		}
		refusal = refusal(world, best, from);
		if (refusal == Refusal.NONE) {
			target = best;
		}
	}

	/** Distance du premier bloc de ce vaisseau dans le couloir. */
	private double touch(ShipEntity ship, Vec3 from, Vec3 dir) {
		Vec3 side = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 u = dir.cross(side).normalize(), v = dir.cross(u);
		double best = Double.MAX_VALUE;
		for (int i = -2; i <= 2; i++) {
			for (int j = -2; j <= 2; j++) {
				if (i * i + j * j <= RADIUS * RADIUS) {
					Vec3 start = from.add(u.scale(i)).add(v.scale(j));
					ShipRaycast.Hit hit = ShipRaycast.clip(ship, start, start.add(dir.scale(range)));
					best = hit == null ? best : Math.min(best, hit.distance());
				}
			}
		}
		return best;
	}

	private Refusal refusal(ServerLevel world, ShipEntity ship, Vec3 from) {
		if (!allowed(world, ship)) {
			return Refusal.OWNED;
		}
		if (ship.isParked() || ship.isAnchored() || ship.isUnreadable()) {
			return Refusal.PARKED;
		}
		if (ship.physicsMass() > TractorConfig.tractorMaxTons * 1000.0) {
			return Refusal.HEAVY;
		}
		return sees(world, from, center(ship)) ? Refusal.NONE : Refusal.BLOCKED;
	}

	/** Un vaisseau possédé, ou piloté, doit être à l'équipe du propriétaire du bloc. */
	private boolean allowed(ServerLevel world, ShipEntity ship) {
		UUID me = AccessRules.ownerOf(this);
		String name = AccessRules.ownerNameOf(this);
		return AccessRules.ownersAllied(world, me, name, ship.owner(), ship.ownerName())
			&& (!(ship.commander() instanceof Player pilot) || AccessRules.ownersAllied(world, me, name, pilot.getUUID(), pilot.getScoreboardName()));
	}

	private static boolean sees(Level world, Vec3 from, Vec3 to) {
		return world.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
	}

	/** Le vaisseau tenu l'est encore : un peu plus de marge que pour l'attraper. */
	private boolean holds(ShipEntity ship, @Nullable ShipEntity own, Vec3 from, Vec3 dir, boolean check) {
		if (!ships || ship.isRemoved() || ship.level() != level || ship.getStorage().bounds() == null || together(ship, own)) {
			return false;
		}
		double near = near(ship, from, dir);
		Vec3 off = center(ship).subtract(from);
		double aside = off.subtract(dir.scale(off.dot(dir))).length();
		if (near > range + (push ? 0 : 3) || off.dot(dir) < 0 || aside > RADIUS + ship.getBoundingRadius()) {
			return false;
		}
		refusal = check ? refusal((ServerLevel) level, ship, from) : refusal;
		return refusal == Refusal.NONE;
	}

	private static boolean together(ShipEntity ship, @Nullable ShipEntity own) {
		ShipCluster cluster = own == null ? null : own.dock().cluster();
		return own == ship || cluster != null && cluster.members().contains(ship);
	}

	static Vec3 center(ShipEntity ship) {
		Vector3dc at = ship.getTransform().position();
		return new Vec3(at.x(), at.y(), at.z());
	}

	/** Distance entre le bloc et le côté le plus proche du vaisseau, le long du rayon. */
	private static double near(ShipEntity ship, Vec3 from, Vec3 dir) {
		BoundingBox box = ship.getStorage().bounds();
		if (box == null) {
			return Double.MAX_VALUE;
		}
		ShipTransform pose = ship.getTransform();
		Vec3 middle = pose.toWorld(new Vec3((box.minX() + box.maxX() + 1) / 2.0, (box.minY() + box.maxY() + 1) / 2.0, (box.minZ() + box.maxZ() + 1) / 2.0));
		Vec3 along = pose.toLocalDir(dir);
		double half = (Math.abs(along.x) * box.getXSpan() + Math.abs(along.y) * box.getYSpan() + Math.abs(along.z) * box.getZSpan()) / 2.0;
		return middle.subtract(from).dot(dir) - half;
	}

	private void pull(ServerLevel world, ShipEntity ship, @Nullable ShipEntity own, Vec3 from, Vec3 dir, double power, long now) {
		double mass = ship.physicsMass();
		double strongest = TractorConfig.tractorForceKn * 1000.0 * power;
		if (mass <= 0 || strongest <= 0) {
			return;
		}
		Vec3 center = center(ship);
		Vec3 off = center.subtract(from);
		Vec3 aside = off.subtract(dir.scale(off.dot(dir)));
		double gap = near(ship, from, dir) - stop;
		// Plus c'est léger, plus ça va vite : 8 m/s jusqu'à 6 tonnes, 4 m/s à 25 tonnes, 2 m/s à 100 tonnes.
		double fastest = Math.clamp(20.0 / Math.sqrt(mass / 1000.0), 1.5, 8.0);
		double speed = push ? fastest : -Math.clamp(gap * 0.6, -fastest, fastest);
		Vec3 recentre = aside.scale(-0.6);
		if (recentre.length() > fastest / 2) {
			recentre = recentre.normalize().scale(fastest / 2);
		}
		Vec3 wanted = dir.scale(speed).add(recentre).add(own == null ? Vec3.ZERO : velocityAt(own, from));
		Vector3dc v = ship.getVelocity();
		// Le poids est compensé d'abord : sur Terre, ce qui est trop lourd reste au sol.
		Vector3d weight = GravityField.at(world, center.x, center.y, center.z, new Vector3d()).add(ship.vehicleGravity().pull());
		Vector3d force = new Vector3d(wanted.x - v.x(), wanted.y - v.y(), wanted.z - v.z()).div(RESPONSE).sub(weight).mul(mass);
		double strength = force.length();
		load = Math.min(1.0, strength / strongest);
		if (strength > strongest) {
			force.mul(strongest / strength);
		}
		// Et il cesse de tourner sur lui-même.
		Vector3d spin = ship.getTransform().worldDirToLocal(ship.getAngularVelocity(), new Vector3d());
		Vector3d torque = ship.physicsInertia(new Matrix3d()).transform(spin).mul(-1.0 / (2 * RESPONSE));
		double twist = torque.length(), mostTwist = strongest * 3.0;
		if (twist > mostTwist) {
			torque.mul(mostTwist / twist);
		}
		ship.getTransform().localDirToWorld(new Vector3d(torque), torque);
		if (ship.isAsleep() && force.length() > mass * 0.05) {
			ship.wakeUp();
		}
		TractorForces.add(ship, force, torque, now);
		if (own != null && !own.isParked() && !own.isAnchored()) {
			// Un rayon monté sur un vaisseau tire aussi son propre vaisseau vers l'autre.
			TractorForces.add(own, force.negate(new Vector3d()), new Vector3d(), now);
			if (own.isAsleep() && force.length() > own.getMass() * 0.05) {
				own.wakeUp();
			}
		}
	}

	private static Vec3 velocityAt(ShipEntity ship, Vec3 point) {
		Vec3 arm = point.subtract(center(ship));
		Vector3d v = new Vector3d(ship.getAngularVelocity()).cross(arm.x, arm.y, arm.z).add(ship.getVelocity());
		return new Vec3(v.x, v.y, v.z);
	}

	/** Un vaisseau vide freine tout seul : ses stabilisateurs lutteraient contre le rayon. */
	private void cutBrakes(ShipEntity ship) {
		if (ship.commander() == null && ship.control().dampeners()) {
			ship.control().setDampeners(false);
			braked = ship.getUUID();
			setChanged();
		} else if (ship.commander() != null && ship.getUUID().equals(braked)) {
			ship.control().setDampeners(true);
			braked = null;
			setChanged();
		}
	}

	private void giveBrakesBack(ServerLevel world) {
		if (braked != null && world.getEntity(braked) instanceof ShipEntity ship) {
			ship.control().setDampeners(true);
			braked = null;
			setChanged();
		}
	}

	@Override
	public void onBlockRemoved() {
		super.onBlockRemoved();
		target = null;
		if (level instanceof ServerLevel world) {
			giveBrakesBack(world);
		}
	}

	// ---------------------------------------------------------------- objets

	private void collect(ServerLevel world, Vec3 from, Vec3 dir) {
		caught = List.of();
		if (!items) {
			return;
		}
		List<ItemEntity> found = new ArrayList<>();
		for (ItemEntity item : world.getEntitiesOfClass(ItemEntity.class, new AABB(from, from.add(dir.scale(range))).inflate(RADIUS), Entity::isAlive)) {
			Vec3 middle = item.getBoundingBox().getCenter();
			if (found.size() < MAX_ITEMS && inBeam(middle.subtract(from), dir) && sees(world, from.add(dir.scale(0.05)), middle)) {
				found.add(item);
			}
		}
		caught = found;
	}

	private boolean inBeam(Vec3 off, Vec3 dir) {
		double along = off.dot(dir);
		return along > -0.3 && along < range && off.subtract(dir.scale(along)).lengthSqr() < RADIUS * RADIUS;
	}

	/** Fait avancer les objets attrapés ; arrivés au bloc, ils partent dans les tubes. Rend la distance du plus éloigné. */
	private double pullItems(GridContext context, @Nullable ShipEntity own, Vec3 from, Vec3 dir) {
		double furthest = 0;
		if (caught.isEmpty()) {
			return furthest;
		}
		Vec3 moving = own == null ? Vec3.ZERO : velocityAt(own, from).scale(0.05);
		Vec3 goal = from.add(dir.scale(0.6));
		boolean arrived = false;
		for (ItemEntity item : caught) {
			if (!item.isAlive()) {
				continue;
			}
			Vec3 off = item.getBoundingBox().getCenter().subtract(goal);
			double along = off.dot(dir);
			furthest = Math.max(furthest, along + 0.6);
			Vec3 way;
			if (push) {
				way = along > range - 1 ? Vec3.ZERO : dir.scale(ITEM_SPEED).subtract(off.subtract(dir.scale(along)).scale(0.1));
			} else {
				double distance = off.length();
				if (distance < 0.9 && store(context, item)) {
					arrived = true;
					continue;
				}
				way = distance < 1.0E-3 ? Vec3.ZERO : off.scale(-Math.min(ITEM_SPEED, distance * 0.3) / distance);
			}
			Vec3 frame = CarriedEntities.isCarried(item) ? Vec3.ZERO : moving;
			Vec3 before = item.getDeltaMovement().subtract(frame);
			item.setDeltaMovement(before.lerp(way, 0.4).add(frame).add(0, item.getGravity(), 0));
			item.needsSync = true;
		}
		if (arrived) {
			context.playSound(gridPos(), SoundEvents.ITEM_PICKUP, 0.25F, 0.8F);
		}
		return furthest;
	}

	// ---------------------------------------------------------------- joueurs

	private void grab(ServerLevel world, Vec3 from, Vec3 dir) {
		grabbed = !players ? List.of() : world.getPlayers(player -> free(world, player) && inBeam(player.getBoundingBox().getCenter().subtract(from), dir)
			&& reaches(world, from.add(dir.scale(0.05)), player.getBoundingBox().getCenter()));
	}

	/** Ni spectateur, ni assis. Sur un serveur sans PvP, seulement le propriétaire du bloc et les siens. */
	private boolean free(ServerLevel world, ServerPlayer player) {
		if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.isSleeping() || player.level() != world) {
			return false;
		}
		UUID me = AccessRules.ownerOf(this);
		return world.isPvpAllowed() || player.getUUID().equals(me) || AccessRules.active(world.getServer())
			&& AccessRules.ownersAllied(world, me, AccessRules.ownerNameOf(this), player.getUUID(), player.getScoreboardName());
	}

	/** Aucun mur ni coque entre les deux : l'équipage d'un vaisseau fermé n'est pas tiré à travers. */
	private static boolean reaches(ServerLevel world, Vec3 from, Vec3 to) {
		if (!sees(world, from, to)) {
			return false;
		}
		for (ShipEntity ship : ShipManager.get(world).intersecting(new AABB(from, to))) {
			if (ShipRaycast.clip(ship, from, to) instanceof ShipRaycast.Hit) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Dit aux joueurs attrapés qu'ils le sont : c'est leur jeu qui les fait bouger (TractorHold), le serveur ne simule pas leur
	 * vitesse. Rend la distance du plus éloigné.
	 */
	private double pullPlayers(ServerLevel world, @Nullable ShipEntity own, Vec3 from, Vec3 dir) {
		double furthest = 0;
		if (!players) {
			grabbed = List.of();
		}
		if (grabbed.isEmpty()) {
			return furthest;
		}
		Vec3 moving = own == null ? Vec3.ZERO : velocityAt(own, from).scale(0.05);
		List<ServerPlayer> still = new ArrayList<>();
		for (ServerPlayer player : grabbed) {
			Vec3 middle = player.getBoundingBox().getCenter(), off = middle.subtract(from);
			if (!free(world, player) || !inBeam(off, dir)) {
				continue;
			}
			still.add(player);
			double along = off.dot(dir);
			furthest = Math.max(furthest, along + 0.5);
			// Debout sur un vaisseau, sa vitesse est comptée par rapport à lui.
			ShipAttachment deck = ShipAttachable.of(player);
			ShipEntity under = deck != null && world.getEntity(deck.shipId) instanceof ShipEntity ship ? ship : null;
			if (deck != null && under == null) {
				continue;
			}
			Vec3 frame = under == null ? moving : moving.subtract(velocityAt(under, middle).scale(0.05));
			if (ServerPlayNetworking.canSend(player, TractorPayloads.Held.TYPE)) {
				ServerPlayNetworking.send(player, new TractorPayloads.Held(from, dir, frame, range, stop, push));
			}
			// Le rayon seul ne blesse pas, et le serveur ne le prend pas pour de la triche.
			PlayerImpacts.excuse(player, PLAYER_SPEED + moving.length());
			player.resetFallDistance();
			player.connection.resetFlyingTicks();
		}
		grabbed = still;
		return furthest;
	}

	/** Vrai si toute la pile est entrée dans les conteneurs reliés. */
	private boolean store(GridContext context, ItemEntity item) {
		var network = context.grid().conveyorNetwork(gridPos());
		if (network == null) {
			return false;
		}
		ItemStack rest = network.push(item.getItem(), null, this);
		if (rest.isEmpty()) {
			item.discard();
			return true;
		}
		if (rest.getCount() != item.getItem().getCount()) {
			item.setItem(rest);
		}
		return false;
	}

	// ---------------------------------------------------------------- ce que voient les joueurs

	private void show(GridContext context, @Nullable ShipEntity held, TractorBlock.Beam beam, double length) {
		BlockState state = getBlockState();
		if (state.getValue(TractorBlock.BEAM) != beam || state.getValue(TractorBlock.PUSH) != push) {
			context.setBlockState(gridPos(), state.setValue(TractorBlock.BEAM, beam).setValue(TractorBlock.PUSH, push), Block.UPDATE_CLIENTS);
		}
		ShipEntity own = context.ship().orElse(null) instanceof ShipEntity on ? on : null;
		var fresh = new TractorPayloads.Beam(own == null ? -1 : own.getId(), gridPos(), held == null ? -1 : held.getId(),
			beam == TractorBlock.Beam.OFF ? 0 : (int) Math.round(length * 2), held == null && beam == TractorBlock.Beam.ACTIVE, push);
		if (!fresh.equals(shown)) {
			shown = fresh;
			told.clear();
		}
		long now = context.level().getGameTime();
		if (!told.isEmpty() && now % 10 != 0) {
			return;
		}
		Vec3 center = Vec3.atCenterOf(gridPos());
		Vec3 place = own == null ? center : own.getTransform().toWorld(center);
		Set<UUID> near = new HashSet<>();
		for (Player player : context.level().players()) {
			if (player instanceof ServerPlayer one && one.distanceToSqr(place) < SEE_DISTANCE * SEE_DISTANCE) {
				near.add(one.getUUID());
				if (told.add(one.getUUID()) && ServerPlayNetworking.canSend(one, TractorPayloads.Beam.TYPE)) {
					ServerPlayNetworking.send(one, fresh);
				}
			}
		}
		told.retainAll(near);
	}

	// ---------------------------------------------------------------- réglages

	@Override
	public Status statusDetail() {
		if (!isWorking()) {
			return Status.NONE;
		}
		if (starved) {
			return new Status(GUI + "status.power", "", true);
		}
		if (target != null) {
			return new Status(GUI + (push ? "status.pushing" : "status.pulling"), "", false);
		}
		if (refusal != Refusal.NONE) {
			return new Status(GUI + "status." + refusal.key, "", true);
		}
		if (!grabbed.isEmpty()) {
			return new Status(GUI + (push ? "status.pushplayer" : "status.pullplayer"), "", false);
		}
		return new Status(GUI + (caught.isEmpty() ? "status.idle" : "status.items"), "", false);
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
		if (target != null) {
			tag.putInt(MASS, (int) Math.ceil(target.physicsMass() / 1000));
		}
		return tag;
	}

	@Override
	public MenuProvider ownScreen() {
		return TractorMenu.provider(this);
	}

	@Override
	public ConfigSchema schema() {
		return SCHEMA;
	}

	@Override
	public boolean configure(ServerPlayer player, int fieldId, ConfigValue value) {
		boolean changed = switch (value) {
			case ConfigValue.Bool on when fieldId == FIELD_SHIPS && on.value() != ships -> {
				ships = on.value();
				yield true;
			}
			case ConfigValue.Bool on when fieldId == FIELD_ITEMS && on.value() != items -> {
				items = on.value();
				yield true;
			}
			case ConfigValue.Bool on when fieldId == FIELD_PLAYERS && on.value() != players -> {
				players = on.value();
				yield true;
			}
			case ConfigValue.Num number when fieldId == FIELD_PUSH && number.value() != (push ? 1 : 0) -> {
				push = number.value() == 1;
				yield true;
			}
			case ConfigValue.Num number when fieldId == FIELD_RANGE && number.value() != range -> {
				range = (int) number.value();
				yield true;
			}
			case ConfigValue.Num number when fieldId == FIELD_STOP && number.value() != stop -> {
				stop = (int) number.value();
				yield true;
			}
			default -> false;
		};
		if (changed) {
			setChanged();
		}
		return changed;
	}

	@Override
	public @Nullable ConfigValue configValue(int fieldId) {
		return switch (fieldId) {
			case FIELD_PUSH -> new ConfigValue.Num(push ? 1 : 0);
			case FIELD_RANGE -> new ConfigValue.Num(range);
			case FIELD_STOP -> new ConfigValue.Num(stop);
			case FIELD_SHIPS -> new ConfigValue.Bool(ships);
			case FIELD_ITEMS -> new ConfigValue.Bool(items);
			case FIELD_PLAYERS -> new ConfigValue.Bool(players);
			default -> null;
		};
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		push = input.getBooleanOr("push", false);
		ships = input.getBooleanOr("ships", true);
		items = input.getBooleanOr("items", true);
		players = input.getBooleanOr("players", true);
		range = Math.clamp(input.getIntOr("range", 24), 4, TractorConfig.tractorMaxRange);
		stop = Math.clamp(input.getIntOr("stop", 4), 1, 16);
		braked = input.read("braked", UUIDUtil.CODEC).orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("push", push);
		output.putBoolean("ships", ships);
		output.putBoolean("items", items);
		output.putBoolean("players", players);
		output.putInt("range", range);
		output.putInt("stop", stop);
		if (braked != null) {
			output.store("braked", UUIDUtil.CODEC, braked);
		}
	}
}
