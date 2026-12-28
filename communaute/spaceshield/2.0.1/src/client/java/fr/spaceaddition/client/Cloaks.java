package fr.spaceaddition.client;

import com.spacecraft.client.ship.PilotView;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.attach.ShipAttachment;
import com.spacecraft.ship.math.ShipTransform;
import fr.spaceaddition.cloak.CloakBlock;
import fr.spaceaddition.cloak.CloakBlockEntity.Phase;
import fr.spaceaddition.cloak.CloakPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Les camouflages connus de ce joueur : qui est caché, où en est la vague de pixels, et le cube qui se défait dans chaque générateur. */
public final class Cloaks {
	private static final double CORE_DISTANCE = 64.0, FORGET = 5.0;
	/** La plus longue des vagues est finie après ce temps, en secondes. */
	private static final double DONE = 6;
	/** Le temps que la vague met à traverser le plus long du vaisseau, en secondes, et sa vitesse la plus basse, en blocs par seconde. */
	private static final double CROSS = 0.9, SLOWEST = 11.0;
	/** Les dernières secondes d'invisibilité, comptées à voix haute pour l'équipage. */
	private static final int WARNING = 5;

	private record Key(int ship, BlockPos pos) {
	}

	static final class Cloak {
		CloakPayload now;
		/** La réserve affichée, qui rejoint la vraie en douceur. */
		double charge;
		private double heardAt, changedAt, seenAt, last = Double.NaN;
		private boolean on;
		private int warned;
		/** La dernière réponse de {@link #look} : on la demande plusieurs fois par image pour le même vaisseau. */
		private int askedShip = -1;
		private double askedAt = Double.NaN;
		private @Nullable CloakLook asked;
		private final CloakCube cube = new CloakCube();

		private Cloak(CloakPayload now, double time) {
			this.now = now;
			charge = now.charge() / 1000.0;
			seenAt = time;
		}

		private double target(double time) {
			return Mth.clamp(now.charge() / 1000.0 + now.rate() / 60_000.0 * Math.max(0, time - heardAt), 0, 1);
		}

		Phase phase() {
			return Phase.values()[Mth.clamp(now.phase(), 0, Phase.values().length - 1)];
		}

		/** Secondes d'invisibilité qui restent, ou secondes avant que la réserve soit pleine. */
		int seconds() {
			return now.rate() == 0 ? 0 : (int) Math.ceil((now.rate() < 0 ? charge : 1 - charge) * 60_000 / Math.abs(now.rate()) - 0.05);
		}

		private boolean covers(int ship) {
			return now.ship() == ship || now.others().contains(ship);
		}
	}

	private static final Map<Key, Cloak> CLOAKS = new HashMap<>();
	/** Pour chaque vaisseau, celui qui le cache, sinon le dernier qui l'a laissé reparaître. Refait quand un message arrive. */
	private static final Int2ObjectOpenHashMap<Cloak> OVER = new Int2ObjectOpenHashMap<>();
	/** Faux tant qu'aucun vaisseau n'est caché ni en train de changer : toutes les questions s'arrêtent là. */
	private static boolean some;
	private static @Nullable ClientLevel known;

	private Cloaks() {
	}

	private static void follow(@Nullable ClientLevel level) {
		if (known != level) {
			known = level;
			CLOAKS.clear();
			index();
			some = false;
		}
	}

	private static void index() {
		OVER.clear();
		for (Cloak cloak : CLOAKS.values()) {
			index(cloak.now.ship(), cloak);
			for (int other : cloak.now.others()) {
				index(other, cloak);
			}
		}
	}

	private static void index(int ship, Cloak cloak) {
		Cloak best = OVER.get(ship);
		if (best == null || cloak.on != best.on ? best == null || cloak.on : cloak.changedAt > best.changedAt) {
			OVER.put(ship, cloak);
		}
	}

	private static double seconds(ClientLevel level, float partial) {
		return (level.getGameTime() + partial) / 20.0;
	}

	static void receive(CloakPayload state) {
		ClientLevel level = Minecraft.getInstance().level;
		follow(level);
		if (level == null) {
			return;
		}
		double time = seconds(level, ShipPose.partial);
		Cloak cloak = CLOAKS.computeIfAbsent(new Key(state.ship(), state.pos()), key -> new Cloak(state, time));
		cloak.now = state;
		cloak.heardAt = time;
		if (cloak.on != cloak.phase().on() || Double.isNaN(cloak.last)) {
			cloak.on = cloak.phase().on();
			cloak.changedAt = time - state.age() / 20.0;
			cloak.warned = WARNING + 1;
			some = true;
		}
		cloak.askedAt = Double.NaN;
		index();
	}

	/** Le générateur à montrer au pilote de ce vaisseau. */
	static @Nullable Cloak of(ShipEntity ship) {
		Cloak best = null;
		for (Cloak cloak : CLOAKS.values()) {
			if (cloak.covers(ship.getId()) && cloak.phase() != Phase.OFF && (best == null || cloak.on || !best.on && cloak.now.ship() == ship.getId())) {
				best = cloak;
			}
		}
		return best;
	}

	/** Ce vaisseau est-il camouflé en ce moment ? */
	static boolean cloaked(ShipEntity ship) {
		Cloak cloak = some ? OVER.get(ship.getId()) : null;
		return cloak != null && cloak.on;
	}

	/** Le joueur est-il à bord, ou aux commandes à distance ? L'équipage voit toujours son vaisseau. */
	private static boolean crew(Cloak cloak) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return false;
		}
		int on = carrier(minecraft.player);
		if (on >= 0 && cloak.covers(on)) {
			return true;
		}
		ShipEntity flown = PilotView.commandedShip();
		return flown != null && cloak.covers(flown.getId());
	}

	private static int carrier(Entity entity) {
		if (entity.getVehicle() instanceof ShipEntity seat) {
			return seat.getId();
		}
		ShipAttachment attachment = ShipAttachable.of(entity);
		return attachment == null ? -1 : attachment.shipId;
	}

	// ---------------------------------------------------------------- ce qu'on voit d'un vaisseau

	/** Comment dessiner ce vaisseau dans cette image ; null : comme d'habitude. */
	static @Nullable CloakLook look(ShipEntity ship, float partial) {
		if (!some) {
			return null;
		}
		ClientLevel level = Minecraft.getInstance().level;
		follow(level);
		Cloak cloak = level == null ? null : OVER.get(ship.getId());
		if (cloak == null) {
			return null;
		}
		double time = seconds(level, partial);
		if (cloak.askedAt != time || cloak.askedShip != ship.getId()) {
			cloak.asked = cloak.on || time - cloak.changedAt < DONE ? look(cloak, ship, level, partial, time) : null;
			cloak.askedAt = time;
			cloak.askedShip = ship.getId();
		}
		return cloak.asked;
	}

	private static @Nullable CloakLook look(Cloak cloak, ShipEntity ship, ClientLevel level, float partial, double time) {
		double age = time - cloak.changedAt;
		Vec3 heart = Vec3.atCenterOf(cloak.now.pos()), from = heart;
		ShipEntity main = ship;
		if (cloak.now.ship() != ship.getId()) {
			if (!(level.getEntity(cloak.now.ship()) instanceof ShipEntity other)) {
				return null;
			}
			main = other;
			from = ShipPose.of(ship, partial).toLocal(ShipPose.of(other, partial).toWorld(heart));
		}
		double reach = reach(ship, from), front = Math.max(0, age) * Math.max(SLOWEST, reach(main, heart) / CROSS);
		boolean wave = front < reach + CloakLook.WIDE + 1;
		if (!cloak.on && !wave) {
			return null;
		}
		boolean crew = crew(cloak), inside = crew && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		if (inside && !wave) {
			return null;
		}
		boolean seen = cloak.phase() == Phase.SEEN && !wave;
		return new CloakLook((float) from.x, (float) from.y, (float) from.z, (float) front, (float) reach, cloak.on, wave, inside, crew, seen, (int) Math.floor(time * 8));
	}

	/** La distance du coin le plus loin du vaisseau. */
	private static double reach(ShipEntity ship, Vec3 from) {
		BoundingBox box = ship.getStorage().bounds();
		if (box == null) {
			return 1;
		}
		double x = Math.max(from.x - box.minX(), box.maxX() + 1 - from.x), y = Math.max(from.y - box.minY(), box.maxY() + 1 - from.y);
		double z = Math.max(from.z - box.minZ(), box.maxZ() + 1 - from.z);
		return Math.sqrt(x * x + y * y + z * z);
	}

	/** Rien à dessiner de cette entité : à bord d'un vaisseau camouflé, ou un vaisseau disparu, trop loin pour en voir les étincelles. */
	public static boolean hides(Entity entity) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!some || entity == minecraft.player) {
			return false;
		}
		if (entity instanceof ShipEntity ship) {
			CloakLook look = look(ship, ShipPose.partial);
			return look != null && look.gone() && !look.crew()
				&& ship.getWorldBounds().distanceToSqr(minecraft.gameRenderer.mainCamera().position()) > CloakRender.NEAR * CloakRender.NEAR;
		}
		int on = carrier(entity);
		if (on < 0 || !OVER.containsKey(on) || !(minecraft.level.getEntity(on) instanceof ShipEntity ship)) {
			return false;
		}
		CloakLook look = look(ship, ShipPose.partial);
		return look != null && !look.crew() && look.empty();
	}

	/** Ce vaisseau est-il vide pour ce joueur ? Ses pièces animées et ses lumières ne doivent pas flotter dans le vide. */
	public static boolean veiled(ShipEntity ship) {
		CloakLook look = look(ship, ShipPose.partial);
		return look != null && look.empty();
	}

	// ---------------------------------------------------------------- à chaque image

	static void collect(LevelRenderContext context) {
		if (CLOAKS.isEmpty()) {
			return;
		}
		long start = fr.spaceaddition.Meter.start();
		cubes(context);
		fr.spaceaddition.Meter.stop("camouflage image", start);
	}

	private static void cubes(LevelRenderContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		follow(level);
		if (level == null) {
			return;
		}
		var view = context.levelState().cameraRenderState;
		Vec3 camera = view.pos;
		double time = seconds(level, ShipPose.partial);
		boolean busy = false;
		for (Iterator<Map.Entry<Key, Cloak>> each = CLOAKS.entrySet().iterator(); each.hasNext();) {
			Map.Entry<Key, Cloak> entry = each.next();
			BlockPos pos = entry.getKey().pos;
			Cloak cloak = entry.getValue();
			busy |= cloak.on || time - cloak.changedAt < DONE;
			ShipEntity ship = level.getEntity(entry.getKey().ship) instanceof ShipEntity found ? found : null;
			BlockState state = ship == null ? null : ship.getBlockState(pos);
			if (state == null || !(state.getBlock() instanceof CloakBlock)) {
				// Bloc détruit : le vaisseau reparaît. Le message arrive aussi parfois avant le vaisseau, on lui laisse le temps.
				if (cloak.on && ship != null && time - cloak.heardAt > 1) {
					cloak.on = false;
					cloak.changedAt = time;
					index();
				}
				if (Math.abs(time - cloak.seenAt) > FORGET) {
					each.remove();
					index();
				}
				continue;
			}
			cloak.seenAt = time;
			double dt = Double.isNaN(cloak.last) ? 0 : Mth.clamp(time - cloak.last, 0, 0.25);
			cloak.last = time;
			double target = cloak.target(time);
			cloak.charge = Math.abs(target - cloak.charge) < 1.0E-4 ? target : cloak.charge + (target - cloak.charge) * (1 - Math.exp(-dt * 8));
			warn(cloak);
			if (!state.getValue(CloakBlock.LIT)) {
				continue;
			}
			ShipTransform pose = ShipPose.of(ship, ShipPose.partial);
			Vec3 heart = pose.toWorld(Vec3.atCenterOf(pos));
			double far = heart.distanceToSqr(camera);
			if (far < CORE_DISTANCE * CORE_DISTANCE && !veiled(ship) && (far < 4 || view.cullFrustum.isVisible(new AABB(heart, heart).inflate(0.9)))) {
				cloak.cube.draw(context, cloak.phase(), cloak.charge, pos, pose, camera, time, dt);
			}
		}
		some = busy;
	}

	/** Un bip par seconde pour l'équipage, juste avant de reparaître. */
	private static void warn(Cloak cloak) {
		if (!cloak.on) {
			return;
		}
		int left = cloak.seconds();
		if (left > 0 && left <= WARNING && left < cloak.warned && crew(cloak)) {
			cloak.warned = left;
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), left == 1 ? 1.0F : 1.4F, 0.5F));
		}
	}
}
