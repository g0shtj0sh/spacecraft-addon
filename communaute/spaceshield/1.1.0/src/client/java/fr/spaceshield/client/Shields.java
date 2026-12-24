package fr.spaceshield.client;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import fr.spaceshield.ShieldBlock;
import fr.spaceshield.ShieldBlockEntity.Phase;
import fr.spaceshield.ShieldPayloads;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Les boucliers vus par ce joueur : le cœur qui tourne dans chaque générateur, et la coque d'énergie, invisible tant que rien ne la touche. */
final class Shields {
	private static final double CORE_DISTANCE = 64.0, SHELL_DISTANCE = 256.0;
	/** Durée d'un coup : l'éclat à l'endroit touché, puis la lueur qui s'attarde sur toute la coque, en secondes. */
	private static final double FLASH = 0.7, GLOW = 1.9, BURST = 0.9;
	/** Un vaisseau perdu de vue est oublié après ce temps ; la forme d'un vaisseau qu'on construit attend qu'il ne change plus. */
	private static final double FORGET = 5.0, SETTLE = 2.0;
	/** Le bourdonnement du générateur : portée et temps entre deux, en secondes. */
	private static final double HUM_DISTANCE = 16.0, HUM = 3.0;
	private static final double WAVE_SPEED = 15.0;
	private static final int MAX_STRIKES = 14;
	/** Au-delà de ce nombre de faces, seules celles proches d'un coup sont dessinées. */
	private static final int MAX_FACES = 14_000;
	private static final double CLOSE = 26.0;
	/** Les tons, du plus vif au plus pâle : le seuil de chacun et son opacité. */
	private static final double[] TONE = {0.8, 0.55, 0.34, 0.19, 0.09, 0.04};
	private static final int[] TONE_ALPHA = {255, 205, 150, 104, 66, 34};

	private record Key(int ship, BlockPos pos) {
	}

	private record Strike(double x, double y, double z, double power, double born) {
	}

	static final class Shield {
		ShieldPayloads.State now;
		/** Intégrité affichée, qui rejoint la vraie en douceur. */
		double charge;
		private double angle, spin, last = Double.NaN, burst = -100, lastHit = -100, heardAt, seenAt, hum = -100;
		private final List<Strike> strikes = new ArrayList<>();
		private @Nullable ShieldShell shell;
		private @Nullable CompletableFuture<ShieldShell> coming;
		/** Le contenu du vaisseau quand la forme a été faite, le dernier vu, et depuis quand. */
		private long shape = Long.MIN_VALUE, latest = Long.MIN_VALUE;
		private double shapeAt = -100, latestAt = -100;
		private final ShieldMesh faces = new ShieldMesh(), core = new ShieldMesh();

		private Shield(ShieldPayloads.State now, double time) {
			this.now = now;
			seenAt = time;
			charge = now.charge() / 1000.0;
		}

		/** La vraie intégrité : celle du dernier message, qui continue sur sa lancée. */
		private double target(double time) {
			return Mth.clamp(now.charge() / 1000.0 + now.rate() / 60_000.0 * Math.max(0, time - heardAt), 0, 1);
		}

		/** Secondes avant de repartir, après une rupture. */
		int seconds() {
			return Double.isNaN(last) ? now.seconds() : Math.max(0, now.seconds() - (int) Math.max(0, last - heardAt));
		}

		Phase phase() {
			return Phase.values()[Mth.clamp(now.phase(), 0, Phase.values().length - 1)];
		}
	}

	private static final Map<Key, Shield> SHIELDS = new HashMap<>();
	private static @Nullable ClientLevel known;

	/** Toujours visible, pour le regarder pendant un essai. */
	static boolean always;
	/** Place de chaque sommet de la coque depuis la caméra, et ses deux couleurs, refaites à chaque image. */
	private static float[] wx = new float[0], wy, wz, rim;
	private static int[] plain, crack;
	private static final Strike[] ACTIVE = new Strike[MAX_STRIKES];
	private static final int[] TONES = new int[16];

	private Shields() {
	}

	private static void follow(@Nullable ClientLevel level) {
		if (known != level) {
			known = level;
			SHIELDS.clear();
		}
	}

	private static double seconds(ClientLevel level) {
		return (level.getGameTime() + ShipPose.partial) / 20.0;
	}

	static void receive(ShieldPayloads.State state) {
		follow(Minecraft.getInstance().level);
		ClientLevel level = known;
		if (level != null) {
			Shield shield = SHIELDS.computeIfAbsent(new Key(state.ship(), state.pos()), key -> new Shield(state, seconds(level)));
			shield.now = state;
			shield.heardAt = seconds(level);
		}
	}

	static void receive(ShieldPayloads.Hit hit) {
		ClientLevel level = Minecraft.getInstance().level;
		follow(level);
		Shield shield = SHIELDS.get(new Key(hit.ship(), hit.pos()));
		if (shield == null || level == null) {
			return;
		}
		double time = seconds(level);
		shield.lastHit = time;
		shield.now = new ShieldPayloads.State(hit.ship(), hit.pos(), hit.burst() ? Phase.BROKEN.ordinal() : shield.now.phase(), hit.charge(), !hit.burst(), shield.now.seconds(), 0);
		shield.heardAt = time;
		if (hit.burst()) {
			// Plus rien à toucher : sinon la bulle reviendrait un instant après l'éclatement.
			shield.burst = time;
			shield.strikes.clear();
			return;
		}
		for (ShieldPayloads.Hit.Point point : hit.points()) {
			if (shield.strikes.size() >= MAX_STRIKES) {
				shield.strikes.removeFirst();
			}
			shield.strikes.add(new Strike(point.x(), point.y(), point.z(), Mth.clamp(0.55 + point.force() * 6, 0.55, 1.25), time));
		}
	}

	/** Le bouclier à montrer au pilote de ce vaisseau : celui qui protège, sinon n'importe lequel. */
	static @Nullable Shield of(ShipEntity ship) {
		Shield best = null;
		for (Map.Entry<Key, Shield> entry : SHIELDS.entrySet()) {
			if (entry.getKey().ship == ship.getId() && (best == null || entry.getValue().phase() != Phase.OFF)) {
				best = entry.getValue();
			}
		}
		return best;
	}

	/** Bleu quand il est entier, puis orange, puis rouge. Entre bleu et orange il passe par un blanc chaud : tout droit, ce serait du gris. */
	static int tint(double charge) {
		return charge > 0.75 ? 0x4AA6FF
			: charge > 0.6 ? mix(0xFFF0C0, 0x4AA6FF, (charge - 0.6) / 0.15)
			: charge > 0.45 ? mix(0xFFA030, 0xFFF0C0, (charge - 0.45) / 0.15)
			: charge > 0.15 ? mix(0xFF3A2C, 0xFFA030, (charge - 0.15) / 0.3) : 0xFF3A2C;
	}

	private static int mix(int from, int to, double part) {
		int out = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int a = from >> shift & 255, b = to >> shift & 255;
			out |= (int) Math.round(a + (b - a) * part) << shift;
		}
		return out;
	}

	static int cracks(double charge) {
		return charge > 0.8 ? 0 : charge > 0.6 ? 1 : charge > 0.4 ? 2 : charge > 0.2 ? 3 : 4;
	}

	// ---------------------------------------------------------------- à chaque image

	static void collect(LevelRenderContext context) {
		if (SHIELDS.isEmpty()) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		follow(level);
		if (level == null) {
			return;
		}
		long start = fr.spaceshield.Meter.start();
		var view = context.levelState().cameraRenderState;
		Vec3 camera = view.pos;
		double time = seconds(level);
		for (Iterator<Map.Entry<Key, Shield>> each = SHIELDS.entrySet().iterator(); each.hasNext();) {
			Map.Entry<Key, Shield> entry = each.next();
			Key key = entry.getKey();
			Shield shield = entry.getValue();
			ShipEntity ship = level.getEntity(key.ship) instanceof ShipEntity found ? found : null;
			BlockState state = ship == null ? null : ship.getBlockState(key.pos);
			if (state == null || !(state.getBlock() instanceof ShieldBlock)) {
				// Le message arrive parfois avant le vaisseau : on lui laisse le temps.
				if (Math.abs(time - shield.seenAt) > FORGET) {
					each.remove();
				}
				continue;
			}
			shield.seenAt = time;
			double dt = Double.isNaN(shield.last) ? 0 : Mth.clamp(time - shield.last, 0, 0.25);
			shield.last = time;
			double target = shield.target(time);
			if (shield.charge != target) {
				shield.charge = Math.abs(target - shield.charge) < 1.0E-4 ? target : shield.charge + (target - shield.charge) * (1 - Math.exp(-dt * 8));
			}
			if (!shield.strikes.isEmpty()) {
				shield.strikes.removeIf(strike -> time - strike.born > GLOW || time < strike.born - 1);
			}
			boolean lit = state.getValue(ShieldBlock.LIT);
			if (!lit) {
				shield.shell = null; // coupé : sa forme ne sert plus à rien
				shield.shape = Long.MIN_VALUE;
				continue;
			}
			if (Cloaks.veiled(ship)) {
				continue; // camouflé : son générateur ne doit pas flotter dans le vide
			}
			ShipTransform pose = ShipPose.of(ship, ShipPose.partial);
			Vec3 heart = pose.toWorld(Vec3.atCenterOf(key.pos));
			double far = heart.distanceToSqr(camera);
			if (far < HUM_DISTANCE * HUM_DISTANCE && Math.abs(time - shield.hum) >= HUM && shield.phase() != Phase.STARVED) {
				shield.hum = time;
				level.playLocalSound(heart.x, heart.y, heart.z, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.6F, 1.4F, false);
			}
			if (far < CORE_DISTANCE * CORE_DISTANCE && (far < 4 || view.cullFrustum.isVisible(around(heart, 0.9)))) {
				core(context, shield, key.pos, pose, camera, time, dt);
			}
			if (far < SHELL_DISTANCE * SHELL_DISTANCE) {
				prepare(shield, ship, time);
				ShieldShell shell = shield.shell;
				if (shell != null && (always && shield.now.up() || !shield.strikes.isEmpty() || time - shield.burst < BURST)
					&& view.cullFrustum.isVisible(around(pose.toWorld(new Vec3(shell.cx, shell.cy, shell.cz)), shell.radius + (time - shield.burst < BURST ? 4 : 0)))) {
					shell(context, shield, shell, pose, camera, time);
				}
			}
		}
		fr.spaceshield.Meter.stop("boucliers image", start);
	}

	private static AABB around(Vec3 middle, double reach) {
		return new AABB(middle.x - reach, middle.y - reach, middle.z - reach, middle.x + reach, middle.y + reach, middle.z + reach);
	}

	/**
	 * Refait la forme quand le vaisseau a changé, sans bloquer l'image. Pendant qu'on construit ou qu'on creuse, elle attend que ça se
	 * calme ; sous les coups, elle suit une fois par seconde.
	 */
	private static void prepare(Shield shield, ShipEntity ship, double time) {
		if (shield.coming != null) {
			if (!shield.coming.isDone()) {
				return;
			}
			shield.shell = shield.coming.isCompletedExceptionally() ? null : shield.coming.join();
			shield.coming = null;
		}
		long shape = ship.getStorage().modificationCount();
		if (shape == shield.shape) {
			return;
		}
		if (shape != shield.latest) {
			shield.latest = shape;
			shield.latestAt = time;
		}
		boolean first = shield.shell == null && shield.shape == Long.MIN_VALUE;
		if (!first && Math.abs(time - shield.shapeAt) < 1 || !first && shield.strikes.isEmpty() && Math.abs(time - shield.latestAt) < SETTLE) {
			return;
		}
		shield.shape = shape;
		shield.shapeAt = time;
		ShieldShell.Cells cells = ShieldShell.Cells.read(ship.getStorage());
		if (cells != null) {
			shield.coming = CompletableFuture.supplyAsync(() -> ShieldShell.build(cells));
		}
	}

	// ---------------------------------------------------------------- la coque

	private static void shell(LevelRenderContext context, Shield shield, ShieldShell shell, ShipTransform pose, Vec3 camera, double time) {
		long start = fr.spaceshield.Meter.start();
		ShieldMesh mesh = shield.faces;
		mesh.clear();
		double age = time - shield.burst;
		// Le coup arrive parfois une fraction de tick en avance sur l'image.
		if (age > -0.1 && age < BURST) {
			place(shell, pose, camera);
			burst(mesh, shell, pose, Math.max(0, age));
		} else {
			place(shell, pose, camera);
			hits(mesh, shell, shield, time);
		}
		fr.spaceshield.Meter.stop("bouclier", start);
		if (!mesh.isEmpty()) {
			// Avant les vitres du vaisseau : elles cacheraient le bouclier au pilote.
			context.submitNodeCollector().order(-1).submitCustomGeometry(context.poseStack(), ShieldMesh.SHELL, mesh::emit);
		}
	}

	/**
	 * Place chaque sommet depuis la caméra, et note à quel point on le voit de profil : les faces n'ont plus qu'à les relire.
	 */
	private static void place(ShieldShell shell, ShipTransform pose, Vec3 camera) {
		int count = shell.px.length;
		if (wx.length < count) {
			int size = count * 5 / 4;
			wx = new float[size];
			wy = new float[size];
			wz = new float[size];
			rim = new float[size];
			plain = new int[size];
			crack = new int[size];
		}
		Vec3 at = pose.toWorld(Vec3.ZERO).subtract(camera), ex = pose.toWorldDir(new Vec3(1, 0, 0)), ey = pose.toWorldDir(new Vec3(0, 1, 0)), ez = pose.toWorldDir(new Vec3(0, 0, 1));
		float ax = (float) at.x, ay = (float) at.y, az = (float) at.z, xx = (float) ex.x, xy = (float) ex.y, xz = (float) ex.z;
		float yx = (float) ey.x, yy = (float) ey.y, yz = (float) ey.z, zx = (float) ez.x, zy = (float) ez.y, zz = (float) ez.z;
		for (int i = 0; i < count; i++) {
			float x = shell.px[i], y = shell.py[i], z = shell.pz[i], nx = shell.nx[i], ny = shell.ny[i], nz = shell.nz[i];
			float px = ax + x * xx + y * yx + z * zx, py = ay + x * xy + y * yy + z * zy, pz = az + x * xz + y * yz + z * zz;
			wx[i] = px;
			wy[i] = py;
			wz[i] = pz;
			float seen = px * (nx * xx + ny * yx + nz * zx) + py * (nx * xy + ny * yy + nz * zy) + pz * (nx * xz + ny * yz + nz * zz);
			float side = 1 - Math.abs(seen) / (float) Math.sqrt(Math.max(1.0E-6F, px * px + py * py + pz * pz));
			rim[i] = 0.42F + 2.1F * side * side * side;
		}
	}

	private static void hits(ShieldMesh mesh, ShieldShell shell, Shield shield, double time) {
		int tint = tint(shield.charge), bright = mix(tint, 0xFFFFFF, 0.6), cracks = cracks(shield.charge);
		double whole = always ? 0.17 : 0;
		// Seuls les coups tout frais éclairent la coque par endroits ; les autres la font luire en entier.
		int active = 0;
		for (Strike strike : shield.strikes) {
			double left = 1 - (time - strike.born) / GLOW;
			whole = Math.max(whole, 0.17 * Math.min(1, strike.power) * Math.min(1, left * 1.6));
			if (time >= strike.born && time - strike.born < FLASH) {
				ACTIVE[active++] = strike;
			}
		}
		int base = tone(whole);
		for (int v = 0; v < shell.px.length && base < TONE.length; v++) {
			plain[v] = (int) Math.min(255, TONE_ALPHA[base] * rim[v]) << 24 | (base == 0 ? bright : tint);
			crack[v] = (int) Math.min(255, Math.min(255, TONE_ALPHA[base] * 3 / 2) * Math.max(0.85F, rim[v])) << 24 | bright;
		}
		boolean all = shell.size() <= MAX_FACES;
		for (int i = 0; i < shell.size(); i++) {
			int side = shell.side[i], axis = ShieldShell.AXIS[side];
			double push = (ShieldShell.SIGN[side] + 1) / 2.0;
			double cx = shell.x[i] + (axis == 0 ? push : 0.5), cy = shell.y[i] + (axis == 1 ? push : 0.5), cz = shell.z[i] + (axis == 2 ? push : 0.5);
			if (!all && !close(shield, cx, cy, cz)) {
				continue;
			}
			int near = 0;
			for (int k = 0; k < active; k++) {
				Strike strike = ACTIVE[k];
				double reach = 3.5 + strike.power * 6, d2 = square(cx - strike.x) + square(cy - strike.y) + square(cz - strike.z);
				if (d2 >= reach * reach) {
					continue;
				}
				// Un coup ne compte que si son onde ou sa tache passe sur cette face ; 0.6 : du milieu au coin.
				double front = 1.2 + (time - strike.born) * WAVE_SPEED, out = front + 1.7, in = Math.max(0, front - 1.7), spot = 2.4 + strike.power * 1.6;
				if (d2 < spot * spot || d2 < out * out && d2 > in * in) {
					near |= 1 << k;
				}
			}
			if (near == 0) {
				if (base < TONE.length) {
					face(mesh, shell, i, 0, plain);
					if (cracks > 0) {
						face(mesh, shell, i, cracks, crack);
					}
				}
				continue;
			}
			// Près d'un coup, la face est découpée en carrés de quatre pixels : l'onde avance de l'un à l'autre.
			boolean same = true;
			for (int n = 0; n < 16; n++) {
				double da = ((n & 3) - 1.5) / 4, db = ((n >> 2) - 1.5) / 4;
				TONES[n] = tone(whole + light(near, time, cx + (axis == 0 ? 0 : da), cy + (axis == 1 ? 0 : db), cz + (axis == 0 ? da : axis == 1 ? db : 0)));
				same &= TONES[n] == TONES[0];
			}
			if (same) {
				patch(mesh, shell, i, 0, 0, 16, 16, TONES[0], tint, bright, cracks);
				continue;
			}
			// Les carrés voisins du même ton n'en font qu'un.
			for (int b = 0; b < 4; b++) {
				for (int a = 0, end; a < 4; a = end) {
					for (end = a + 1; end < 4 && TONES[b * 4 + end] == TONES[b * 4 + a]; end++) { }
					patch(mesh, shell, i, a * 4, b * 4, (end - a) * 4, 4, TONES[b * 4 + a], tint, bright, cracks);
				}
			}
		}
	}

	private static boolean close(Shield shield, double x, double y, double z) {
		for (Strike strike : shield.strikes) {
			if (square(x - strike.x) + square(y - strike.y) + square(z - strike.z) < CLOSE * CLOSE) {
				return true;
			}
		}
		return false;
	}

	/** La lumière que les coups notés dans {@code near} donnent à ce point. */
	private static double light(int near, double time, double x, double y, double z) {
		double light = 0;
		for (int k = 0; near >> k != 0; k++) {
			if ((near >> k & 1) == 0) {
				continue;
			}
			Strike strike = ACTIVE[k];
			double age = time - strike.born, reach = 3.5 + strike.power * 6, d = Math.sqrt(square(x - strike.x) + square(y - strike.y) + square(z - strike.z));
			double front = 1.2 + age * WAVE_SPEED, fade = 1 - age / FLASH;
			double ring = Math.max(0, 1 - Math.abs(d - front) / 1.1) * Math.max(0, 1 - d / reach), spot = Math.max(0, 1 - d / (1.8 + strike.power * 1.6));
			light += strike.power * (ring * 0.9 * fade + spot * fade * fade * 1.5);
		}
		return light;
	}

	private static double square(double v) {
		return v * v;
	}

	private static int tone(double light) {
		int tone = 0;
		while (tone < TONE.length && light < TONE[tone]) {
			tone++;
		}
		return tone;
	}

	/** Une face entière : ses quatre sommets, tels quels. {@code sheet} : l'étage de l'image. */
	private static void face(ShieldMesh mesh, ShieldShell shell, int i, int sheet, int[] colors) {
		float u = shell.u[i], v = shell.v[i] + sheet * 0.2F;
		int p = shell.corner[i * 4], q = shell.corner[i * 4 + 1], r = shell.corner[i * 4 + 2], s = shell.corner[i * 4 + 3];
		mesh.vertex(wx[p], wy[p], wz[p], u, v, colors[p]);
		mesh.vertex(wx[q], wy[q], wz[q], u + 0.25F, v, colors[q]);
		mesh.vertex(wx[r], wy[r], wz[r], u + 0.25F, v - 0.05F, colors[r]);
		mesh.vertex(wx[s], wy[s], wz[s], u, v - 0.05F, colors[s]);
	}

	/** Un morceau de la face, {@code w} pixels sur {@code h} à partir de {@code a} et {@code b}, puis ses craquelures par-dessus. */
	private static void patch(ShieldMesh mesh, ShieldShell shell, int i, int a, int b, int w, int h, int tone, int tint, int bright, int cracks) {
		if (tone == TONE.length) {
			return;
		}
		put(mesh, shell, i, a / 16F, b / 16F, (a + w) / 16F, (b + h) / 16F, 0, 0, 0, 0, TONE_ALPHA[tone], 0, tone == 0 ? bright : tint);
		if (cracks > 0) {
			// Les craquelures restent nettes, même vues de face.
			put(mesh, shell, i, a / 16F, b / 16F, (a + w) / 16F, (b + h) / 16F, cracks, 0, 0, 0, Math.min(255, TONE_ALPHA[tone] * 3 / 2), 0.85F, bright);
		}
	}

	/**
	 * Un morceau de face, de ({@code a0}, {@code b0}) à ({@code a1}, {@code b1}), décalé de ({@code ox}, {@code oy}, {@code oz}).
	 * {@code floor} : l'opacité la plus basse de face, en part de {@code alpha} ; 1 pour la garder partout.
	 */
	private static void put(ShieldMesh mesh, ShieldShell shell, int i, float a0, float b0, float a1, float b1, int sheet, float ox, float oy, float oz, int alpha, float floor, int color) {
		int p = shell.corner[i * 4], q = shell.corner[i * 4 + 1], r = shell.corner[i * 4 + 2], s = shell.corner[i * 4 + 3];
		float u = shell.u[i], v = shell.v[i] + sheet * 0.2F;
		for (int corner = 0; corner < 4; corner++) {
			float fa = corner == 1 || corner == 2 ? a1 : a0, fb = corner >= 2 ? b1 : b0;
			float wp = (1 - fa) * (1 - fb), wq = fa * (1 - fb), wr = fa * fb, ws = (1 - fa) * fb;
			float edge = floor == 1 ? 1 : Math.max(floor, rim[p] * wp + rim[q] * wq + rim[r] * wr + rim[s] * ws);
			mesh.vertex(wx[p] * wp + wx[q] * wq + wx[r] * wr + wx[s] * ws + ox, wy[p] * wp + wy[q] * wq + wy[r] * wr + wy[s] * ws + oy,
				wz[p] * wp + wz[q] * wq + wz[r] * wr + wz[s] * ws + oz, u + fa * 0.25F, v - fb * 0.05F, (int) Math.min(255, alpha * edge) << 24 | color);
		}
	}

	/** Il cède : la coque part en morceaux. */
	private static void burst(ShieldMesh mesh, ShieldShell shell, ShipTransform pose, double age) {
		double part = age / BURST;
		int skip = 1 + shell.size() / MAX_FACES, color = part < 0.12 ? 0xFFFFFF : mix(0xFFB08A, 0xFF3A2C, Math.min(1, part * 2));
		Vec3[] way = {pose.toWorldDir(new Vec3(1, 0, 0)), pose.toWorldDir(new Vec3(0, 1, 0)), pose.toWorldDir(new Vec3(0, 0, 1))};
		for (int i = 0; i < shell.size(); i += skip) {
			int hash = Mth.murmurHash3Mixer(i * 31 + 7);
			double luck = (hash & 255) / 255.0, wait = (hash >> 8 & 255) / 255.0 * 0.35;
			double t = Mth.clamp((part - wait) / (1 - wait), 0, 1);
			int alpha = (int) (230 * (1 - t) * (0.55 + 0.45 * luck));
			if (alpha < 10) {
				continue;
			}
			Vec3 to = way[ShieldShell.AXIS[shell.side[i]]];
			double out = t * (0.6 + luck * 3) * ShieldShell.SIGN[shell.side[i]];
			// Des morceaux toujours plus petits ; l'image garde sa taille.
			float half = (float) (0.98 - 0.73 * t) / 2, ox = (float) (to.x * out), oy = (float) (to.y * out), oz = (float) (to.z * out);
			put(mesh, shell, i, 0.5F - half, 0.5F - half, 0.5F + half, 0.5F + half, 0, ox, oy, oz, alpha, 1, color);
			put(mesh, shell, i, 0.5F - half, 0.5F - half, 0.5F + half, 0.5F + half, 4, ox, oy, oz, alpha, 1, 0xFFE0D4);
		}
	}

	// ---------------------------------------------------------------- le cœur du générateur

	private static void core(LevelRenderContext context, Shield shield, BlockPos pos, ShipTransform pose, Vec3 camera, double time, double dt) {
		Phase phase = shield.phase();
		double goal = switch (phase) {
			case UP -> 3.2;
			case CHARGING -> 1.6 + 3.4 * shield.charge;
			case BROKEN -> 0.35;
			case STARVED -> 0.6;
			default -> 0;
		};
		shield.spin += (goal - shield.spin) * (1 - Math.exp(-dt * 1.6));
		shield.angle += shield.spin * dt;
		double power = switch (phase) {
			case UP -> 1;
			case CHARGING -> 0.6 + 0.4 * shield.charge;
			// Rompu ou sans courant : il clignote, presque éteint.
			case BROKEN -> (int) (time * 7) % 5 == 0 ? 0.75 : 0.3;
			default -> 0.35;
		};
		double flash = Mth.clamp(1 - (time - shield.lastHit) / 0.35, 0, 1);
		int grey = (int) (255 * power), color = 0xFF000000 | mix(grey << 16 | grey << 8 | Math.min(255, grey + 25), 0xFFFFFF, flash);
		ShieldMesh mesh = shield.core;
		mesh.clear();
		rings(mesh, pose, camera, pos, shield.angle, (float) (1 + 0.05 * Math.sin(time * 3) + 0.18 * flash), color);
		pads(mesh, time, (float) power);
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), ShieldMesh.CORE, mesh::emit);
	}

	/** Les pièces du gyroscope, chacune dans son propre repère : place, image et normale de chaque sommet. */
	private static final float[] UPRIGHT = ring(4.2F / 16, 0.6F / 16, 0, 0), FLAT = ring(5.6F / 16, 0.7F / 16, 1, 2), HEART = heart(1.8F / 16);
	/** Le repère du vaisseau vu de la caméra, puis celui de la pièce en cours. */
	private static final float[] SHIP = new float[12], TURN = new float[9];

	/** Le gyroscope : un anneau debout, un anneau couché qui vacille, et le cœur au milieu. Mesures de art/bouclier.py. */
	private static void rings(ShieldMesh mesh, ShipTransform pose, Vec3 camera, BlockPos pos, double angle, float beat, int color) {
		Vec3 at = pose.toWorld(Vec3.atCenterOf(pos)).subtract(camera), ex = pose.toWorldDir(new Vec3(1, 0, 0)), ey = pose.toWorldDir(new Vec3(0, 1, 0)), ez = pose.toWorldDir(new Vec3(0, 0, 1));
		set(SHIP, ex.x, ex.y, ex.z, ey.x, ey.y, ey.z, ez.x, ez.y, ez.z, at.x, at.y, at.z);
		double cos = Math.cos(angle * 0.8), sin = Math.sin(angle * 0.8);
		set(TURN, cos, 0, sin, 0, 1, 0, -sin, 0, cos);
		part(mesh, UPRIGHT, 1, color);
		// Penché de quinze degrés, d'un côté qui change sans cesse.
		double lean = 0.26, way = angle * 0.55, nx = Math.sin(lean) * Math.cos(way), ny = Math.cos(lean), nz = Math.sin(lean) * Math.sin(way);
		double turn = -angle * 1.6, x = Math.cos(turn), z = Math.sin(turn), dot = x * nx + z * nz;
		double ax = x - nx * dot, ay = -ny * dot, az = z - nz * dot, size = Math.sqrt(ax * ax + ay * ay + az * az);
		ax /= size;
		ay /= size;
		az /= size;
		set(TURN, ax, ay, az, ny * az - nz * ay, nz * ax - nx * az, nx * ay - ny * ax, nx, ny, nz);
		part(mesh, FLAT, 1, color);
		cos = Math.cos(-angle * 1.7);
		sin = Math.sin(-angle * 1.7);
		set(TURN, cos, 0, sin, 0, 1, 0, -sin, 0, cos);
		part(mesh, HEART, beat, color);
	}

	private static void set(float[] to, double... values) {
		for (int i = 0; i < values.length; i++) {
			to[i] = (float) values[i];
		}
	}

	/** Pose une pièce tournée par TURN au milieu du bloc. */
	private static void part(ShieldMesh mesh, float[] shape, float size, int color) {
		int tint = 0;
		for (int n = 0, corner = 0; n < shape.length; n += 8, corner = corner + 1 & 3) {
			if (corner == 0) {
				float nx = shape[n + 5], ny = shape[n + 6], nz = shape[n + 7];
				// Éclairé d'en haut, juste assez pour lire le relief.
				double shade = 0.86 + 0.14 * (nx * TURN[1] + ny * TURN[4] + nz * TURN[7]) - 0.08 * Math.abs(nx * TURN[0] + ny * TURN[3] + nz * TURN[6]);
				tint = 0xFF000000 | (int) ((color >> 16 & 255) * shade) << 16 | (int) ((color >> 8 & 255) * shade) << 8 | (int) ((color & 255) * shade);
			}
			float x = shape[n] * size, y = shape[n + 1] * size, z = shape[n + 2] * size;
			dot(mesh, x * TURN[0] + y * TURN[3] + z * TURN[6], x * TURN[1] + y * TURN[4] + z * TURN[7], x * TURN[2] + y * TURN[5] + z * TURN[8], shape[n + 3], shape[n + 4], tint);
		}
	}

	/** Un sommet dans le repère du vaisseau, compté depuis le milieu du bloc. */
	private static void dot(ShieldMesh mesh, float x, float y, float z, float u, float v, int color) {
		mesh.vertex(x * SHIP[0] + y * SHIP[3] + z * SHIP[6] + SHIP[9], x * SHIP[1] + y * SHIP[4] + z * SHIP[7] + SHIP[10], x * SHIP[2] + y * SHIP[5] + z * SHIP[8] + SHIP[11], u, v, color);
	}

	/** Les deux socles de lumière : une vague en fait le tour. Dessinée ici, elle ne coûte rien quand aucun bouclier n'est en vue. */
	private static void pads(ShieldMesh mesh, double time, float power) {
		for (int side = -1; side <= 1; side += 2) {
			for (int corner = 0; corner < 4; corner++) {
				int a = corner == 1 || corner == 2 ? 1 : -1, b = corner >= 2 ? 1 : -1;
				double wave = 0.5 + 0.5 * Math.cos(time * 5.2 - corner * Math.PI / 2);
				int color = 0xFF000000 | mix(mix(0, 0x2474EC, power), mix(0, 0xFFFFFF, power), wave * 0.8);
				dot(mesh, a * 3.4F / 16, side * 4.28F / 16, b * 3.4F / 16, 20.5F / ShieldMesh.CORES_W, 8.5F / ShieldMesh.CORES_H, color);
			}
		}
	}

	/** Huit côtés autour de l'axe z ; {@code even} et {@code odd} : le dessin d'un côté sur deux. Leurs bouts se touchent : pas de face. */
	private static float[] ring(float radius, float half, int even, int odd) {
		float thick = 0.4F / 16, length = (float) (radius * Math.tan(Math.PI / 8));
		float[] to = new float[8 * 4 * 4 * 8];
		int n = 0;
		for (int i = 0; i < 8; i++) {
			float cos = (float) Math.cos(i * Math.PI / 4), sin = (float) Math.sin(i * Math.PI / 4), far = radius - thick;
			float[] out = {cos, sin, 0}, along = {-sin, cos, 0}, axis = {0, 0, 1}, at = {cos * far, sin * far, 0};
			n = plate(to, n, at, axis, half, out, thick, along, length, i % 2 == 0 ? even : odd);
			n = plate(to, n, at, out, thick, along, length, axis, half, i % 2 == 0 ? even : odd);
		}
		return to;
	}

	private static float[] heart(float half) {
		float[] to = new float[6 * 4 * 8], x = {1, 0, 0}, y = {0, 1, 0}, z = {0, 0, 1}, at = {0, 0, 0};
		plate(to, plate(to, plate(to, 0, at, x, half, y, half, z, half, 3), at, y, half, z, half, x, half, 3), at, z, half, x, half, y, half, 3);
		return to;
	}

	/** Les deux faces opposées d'un pavé, tournées vers {@code n} ; {@code tile} : le carré de l'image à y coller. */
	private static int plate(float[] to, int from, float[] at, float[] n, float hn, float[] a, float ha, float[] b, float hb, int tile) {
		for (int sign = -1; sign <= 1; sign += 2) {
			for (int corner = 0; corner < 4; corner++) {
				int sa = corner == 1 || corner == 2 ? 1 : -1, sb = corner >= 2 ? 1 : -1;
				for (int k = 0; k < 3; k++) {
					to[from + k] = at[k] + n[k] * hn * sign + a[k] * ha * sa + b[k] * hb * sb;
					to[from + 5 + k] = n[k] * sign;
				}
				// Le long de la pièce, l'image se lit toujours dans le même sens.
				boolean across = ha > hb;
				to[from + 3] = (tile + ((across ? sa : sb) + 1) / 2F) / 4;
				to[from + 4] = ((across ? sb : sa) + 1) * 8 / ShieldMesh.CORES_H;
				from += 8;
			}
		}
		return from;
	}
}
