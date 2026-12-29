package com.spacecraftcombat.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraftcombat.client.sound.CombatSounds;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.net.CombatEffects;
import com.spacecraftcombat.net.EffectsPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Tirs, rayons et impacts annoncés par le serveur. Purement visuel : rien ici ne décide d'une touche. */
public final class ShotRenderer {
	private static final int MAX = 1024;
	/** Au-delà, les tirs les plus lointains ne gardent que leur lumière. */
	private static final int MODELS = 192;
	private static final int BLASTS_MAX = 48;
	private static final double BEAM_TICKS = 3;
	private static final double FLASH_TICKS = 7;
	private static final int CYAN = 0x36E7EC;
	private static final int VIOLET = 0xA24BFF;

	private record Flight(String model, ShotLook look, Vec3 start, Vec3 velocity, double birth, double life) {
		Vec3 at(double now) {
			return start.add(velocity.scale(Math.max(0, now - birth) / 20));
		}
	}

	private record Beam(ShotLook look, Vec3 from, Vec3 to, double birth) {
	}

	private record Flash(int color, Vec3 at, double radius, double birth, boolean ring) {
	}

	private static final Map<Long, Flight> FLIGHTS = new HashMap<>();
	private static final List<Beam> BEAMS = new ArrayList<>();
	private static final List<Flash> FLASHES = new ArrayList<>();
	private static final List<Blast> BLASTS = new ArrayList<>();
	/** Compteurs pour les essais client. */
	public static int shotsSeen;
	public static int beamsSeen;
	public static int impactsSeen;
	public static int blastsSeen;
	public static int blastsAboard;
	/** Images dessinées et temps passé ici, en nanosecondes. */
	public static int frames;
	public static long nanos;

	private ShotRenderer() {
	}

	public static void accept(EffectsPayload payload) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return;
		}
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		double now = level.getGameTime() + partial;
		for (EffectsPayload.Effect effect : payload.effects()) {
			if (effect.weapon() >= Catalog.WEAPON_IDS.size()) {
				continue;
			}
			CombatSounds.accept(level, effect);
			ArmMotions.Key arm = new ArmMotions.Key(effect.ship(), effect.other());
			ShotLook look = effect.weapon() < 0 ? ShotLook.INTERCEPTOR : ShotLook.of(Catalog.WEAPON_IDS.get(effect.weapon()));
			switch (effect.kind()) {
				case SHOT, BEAM -> {
					ArmMotions.shot(arm, effect.weapon(), now);
					Vec3 from = world(level, effect.ship(), effect.a(), partial);
					if (from == null) {
						continue;
					}
					if (effect.kind() == EffectsPayload.Kind.BEAM) {
						beamsSeen++;
						BEAMS.add(new Beam(look, from, from.add(effect.b()), now));
						FLASHES.add(new Flash(look.color(), from, look.size() * 4, now, false));
					} else {
						shotsSeen++;
						fly(effect, look, from, now);
						muzzle(level, look, from, effect.b());
					}
				}
				case INTERCEPTOR -> fly(effect, look, effect.a(), now);
				case GONE -> FLIGHTS.remove(effect.id());
				case INTERCEPTED -> {
					FLIGHTS.remove(effect.id());
					FLIGHTS.remove(effect.other());
					FLASHES.add(new Flash(0xF0F6FF, effect.a(), 1.6, now, true));
					FLASHES.add(new Flash(look.color(), effect.a(), 1, now, false));
				}
				case IMPACT -> {
					impactsSeen++;
					Flight ended = FLIGHTS.remove(effect.id());
					impact(level, effect, look, ended, now);
				}
				case AIM -> ArmMotions.aim(new ArmMotions.Key(effect.ship(), BlockPos.containing(effect.a()).asLong()), effect.b(), now);
				case HOLD -> {
					if (effect.weapon() < 0) {
						ArmMotions.shot(arm, -1, now);
					} else if (effect.detail() == 0) {
						ArmMotions.hold(arm, now);
					}
				}
				case DOWN -> ArmMotions.down(arm, now);
			}
		}
	}

	private static void fly(EffectsPayload.Effect effect, ShotLook look, Vec3 from, double now) {
		if (FLIGHTS.size() < MAX) {
			double speed = Math.max(1, effect.b().length());
			// Le serveur annonce la fin ; cette durée ne sert que si le paquet se perd ou sort de portée de vue.
			FLIGHTS.put(effect.id(), new Flight(effect.weapon() < 0 ? "anti_emp" : Catalog.WEAPON_IDS.get(effect.weapon()), look, from, effect.b(), now, effect.range() / speed * 20 * 1.5 + 5));
		}
	}

	public static @Nullable Vec3 world(ClientLevel level, int shipId, Vec3 at, float partial) {
		if (shipId < 0) {
			return at;
		}
		ShipEntity ship = ShipManager.get(level).byId(shipId);
		if (ship == null) {
			return null;
		}
		return (ship.getClientExtension() instanceof ClientShipState client ? client.renderTransform(partial) : ship.getTransform()).toWorld(at);
	}

	private static void muzzle(ClientLevel level, ShotLook look, Vec3 at, Vec3 velocity) {
		Vec3 dir = velocity.normalize();
		switch (look.form()) {
			case TRACER -> level.addParticle(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, dir.x * 0.08, dir.y * 0.08, dir.z * 0.08);
			case MISSILE -> puff(level, ParticleTypes.CLOUD, at, 6, 0.15);
			case ARROW -> puff(level, ParticleTypes.ELECTRIC_SPARK, at, 14, 0.5);
			default -> puff(level, new DustParticleOptions(look.color(), 1), at, 3, 0.1);
		}
		if (look.smoke()) {
			puff(level, ParticleTypes.SMOKE, at, 3, 0.05);
		}
	}

	private static void puff(ClientLevel level, ParticleOptions kind, Vec3 at, int count, double spread) {
		var random = level.getRandom();
		for (int i = 0; i < count; i++) {
			level.addParticle(kind, true, false, at.x, at.y, at.z, (random.nextDouble() - 0.5) * 2 * spread, (random.nextDouble() - 0.5) * 2 * spread,
				(random.nextDouble() - 0.5) * 2 * spread);
		}
	}

	private static void impact(ClientLevel level, EffectsPayload.Effect effect, ShotLook look, @Nullable Flight ended, double now) {
		CombatEffects.Result[] results = CombatEffects.Result.values();
		CombatEffects.Result result = results[Math.clamp(effect.detail(), 0, results.length - 1)];
		Vec3 at = effect.a();
		switch (result) {
			// Bouclier : anneau cyan, distinct des étincelles de la coque.
			case SHIELD -> FLASHES.add(new Flash(CYAN, at, Math.max(1.2, effect.range()), now, true));
			case DENIED -> puff(level, ParticleTypes.SMOKE, at, 4, 0.05);
			case EMP_IGNORED -> FLASHES.add(new Flash(0x8A8FA0, at, 1, now, true));
			case EMP_CHARGED -> {
				FLASHES.add(new Flash(VIOLET, at, 1.4, now, true));
				puff(level, ParticleTypes.ELECTRIC_SPARK, at, 6, 0.3);
			}
			case EMP_DISABLED -> {
				FLASHES.add(new Flash(VIOLET, at, 3, now, true));
				FLASHES.add(new Flash(0xE8D0FF, at, 1.8, now, false));
				puff(level, ParticleTypes.ELECTRIC_SPARK, at, 30, 0.8);
			}
			default -> {
				Blast blast = blast(level, effect, ended, now);
				if (blast != null) {
					blastsSeen++;
					blastsAboard += blast.ship >= 0 ? 1 : 0;
					if (BLASTS.size() >= BLASTS_MAX) {
						BLASTS.removeFirst();
					}
					BLASTS.add(blast);
				} else if (effect.range() > 0) {
					// L'éclair grandit avec la distance : l'explosion se voit de loin.
					FLASHES.add(new Flash(0xFFB347, at, effect.range(), now, false));
					level.addParticle(effect.range() >= 3 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, at.x, at.y, at.z, 0, 0, 0);
					puff(level, ParticleTypes.FLAME, at, 12, 0.2);
				} else {
					FLASHES.add(new Flash(look.color(), at, 0.3 + look.size(), now, false));
					puff(level, look.form() == ShotLook.Form.BALL ? new DustParticleOptions(look.color(), 1) : ParticleTypes.CRIT, at, 4, 0.3);
				}
			}
		}
	}

	/** L'explosion s'ouvre vers l'arrière du tir et suit le vaisseau touché. */
	private static @Nullable Blast blast(ClientLevel level, EffectsPayload.Effect effect, @Nullable Flight ended, double now) {
		if (effect.weapon() < 0) {
			return null;
		}
		boolean aboard = effect.ship() >= 0 && ShipManager.get(level).byId(effect.ship()) != null;
		Vec3 out = ended != null ? ended.velocity().reverse() : Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(effect.a());
		out = out.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : out.normalize();
		return Blast.of(Catalog.WEAPON_IDS.get(effect.weapon()), effect.range(), now, aboard ? effect.b() : effect.a(), aboard ? effect.ship() : -1, out, effect.id() + 1);
	}

	public static void tick(ClientLevel level) {
		double now = level.getGameTime();
		FLIGHTS.values().removeIf(flight -> now - flight.birth() > flight.life() || flight.birth() > now + 20);
		BEAMS.removeIf(beam -> now - beam.birth() > BEAM_TICKS || beam.birth() > now + 20);
		FLASHES.removeIf(flash -> now - flash.birth() > FLASH_TICKS || flash.birth() > now + 20);
		BLASTS.removeIf(blast -> blast.over(now));
		for (Flight flight : FLIGHTS.values()) {
			if (flight.look().smoke() && now > flight.birth()) {
				Vec3 at = flight.at(now);
				level.addParticle(flight.look().form() == ShotLook.Form.MISSILE ? ParticleTypes.CLOUD : ParticleTypes.SMOKE, true, false, at.x, at.y, at.z, 0, 0, 0);
			}
		}
	}

	public static void clear() {
		FLIGHTS.clear();
		BEAMS.clear();
		FLASHES.clear();
		BLASTS.clear();
	}

	// --- Dessin ---------------------------------------------------------------------------------------------------------------

	/** Quadrilatères colorés d'une image, relatifs à la caméra. */
	static final class Paint {
		private final List<float[]> quads = new ArrayList<>();
		private final Vec3 camera;
		/** Hauteur du champ de vision à un bloc de distance, par ligne d'un écran de 1080. */
		private final double line;

		Paint(Vec3 camera, Matrix4f projection) {
			this.camera = camera;
			double zoom = Math.abs(projection.m11());
			line = 2 / (zoom < 1e-3 ? 1.43 : zoom) / 1080;
		}

		/** Longueur qui occupe {@code pixels} lignes à cet endroit. */
		double blocks(Vec3 at, double pixels) {
			return at.distanceTo(camera) * line * pixels;
		}

		/** Disque ou anneau face à la caméra, rapproché de {@code pull} blocs sans changer sa taille apparente. */
		void glow(Vec3 at, double pull, double inner, double outer, int center, int edge) {
			Vec3 c = at.subtract(camera);
			double distance = c.length();
			if (distance > 1e-3) {
				double k = 1 - Math.min(pull, distance / 2) / distance;
				face(c.scale(k), inner * k, outer * k, center, edge);
			}
		}

		/** Sommets en coordonnées du monde ; {@code near} pour a et b, {@code far} pour c et d. */
		void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int near, int far) {
			near(a.subtract(camera), b.subtract(camera), c.subtract(camera), d.subtract(camera), near, far);
		}

		private void near(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int near, int far) {
			quads.add(new float[] {(float) a.x, (float) a.y, (float) a.z, (float) b.x, (float) b.y, (float) b.z, (float) c.x, (float) c.y, (float) c.z,
				(float) d.x, (float) d.y, (float) d.z, Float.intBitsToFloat(near), Float.intBitsToFloat(far)});
		}

		/** Trait de largeur donnée, toujours face à la caméra et un peu élargi au loin. */
		void line(Vec3 from, Vec3 to, double width, int tail, int head) {
			Vec3 t = from.subtract(camera);
			Vec3 h = to.subtract(camera);
			Vec3 middle = t.add(h).scale(0.5);
			Vec3 side = middle.cross(h.subtract(t));
			if (side.lengthSqr() < 1e-10) {
				// Vu exactement dans l'axe : la tête du tir, dessinée à part, suffit.
				return;
			}
			side = side.normalize().scale(width * Math.max(1, nearest(t, h) / 40));
			near(t.subtract(side), t.add(side), h.add(side), h.subtract(side), tail, head);
		}

		private static double nearest(Vec3 a, Vec3 b) {
			Vec3 d = b.subtract(a);
			double k = Math.clamp(-a.dot(d) / Math.max(1e-9, d.lengthSqr()), 0, 1);
			return a.add(d.scale(k)).length();
		}

		/** Disque (inner = 0) ou anneau face à la caméra, {@code edge} vers l'extérieur. */
		void disc(Vec3 at, double inner, double outer, int center, int edge) {
			Vec3 c = at.subtract(camera);
			double grow = Math.max(1, c.length() / 60);
			face(c, inner * grow, outer * grow, center, edge);
		}

		private void face(Vec3 c, double inner, double outer, int center, int edge) {
			Vec3 right = c.cross(new Vec3(0, 1, 0));
			right = right.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : right.normalize();
			Vec3 up = right.cross(c.normalize());
			int sides = 12;
			for (int i = 0; i < sides; i++) {
				Vec3 a = spoke(right, up, i, sides);
				Vec3 b = spoke(right, up, i + 1, sides);
				near(c.add(a.scale(inner)), c.add(b.scale(inner)), c.add(b.scale(outer)), c.add(a.scale(outer)), center, edge);
			}
		}

		private static Vec3 spoke(Vec3 right, Vec3 up, int i, int sides) {
			double angle = 2 * Math.PI * i / sides;
			return right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
		}

		void draw(PoseStack.Pose pose, VertexConsumer buffer) {
			for (float[] q : quads) {
				int near = Float.floatToRawIntBits(q[12]);
				int far = Float.floatToRawIntBits(q[13]);
				// Les deux sens : la face visible ne dépend pas du côté d'où l'on regarde.
				for (int[] order : new int[][] {{0, 3, 6, 9}, {9, 6, 3, 0}}) {
					for (int v : order) {
						buffer.addVertex(pose, q[v], q[v + 1], q[v + 2]).setColor(v < 6 ? near : far);
					}
				}
			}
		}
	}

	static int alpha(int color, double alpha) {
		return (int) Math.round(255 * Math.clamp(alpha, 0, 1)) << 24 | color & 0xFFFFFF;
	}

	public static void collect(LevelRenderContext context) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null || FLIGHTS.isEmpty() && BEAMS.isEmpty() && FLASHES.isEmpty() && BLASTS.isEmpty()) {
			return;
		}
		long started = System.nanoTime();
		double now = level.getGameTime() + minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Paint paint = new Paint(context.levelState().cameraRenderState.pos, context.levelState().cameraRenderState.projectionMatrix);
		double reach = Double.MAX_VALUE;
		if (FLIGHTS.size() > MODELS) {
			double[] distances = FLIGHTS.values().stream().mapToDouble(flight -> flight.at(now).distanceToSqr(paint.camera)).toArray();
			Arrays.sort(distances);
			reach = distances[MODELS];
		}
		Map<ShotModel, List<ShotModel.Placed>> models = new HashMap<>();
		for (Flight flight : FLIGHTS.values()) {
			ShotModel.Placed placed = flight(paint, flight, now, flight.at(now).distanceToSqr(paint.camera) < reach);
			if (placed != null) {
				models.computeIfAbsent(placed.model(), key -> new ArrayList<>()).add(placed);
			}
		}
		for (Beam beam : BEAMS) {
			double fade = 1 - (now - beam.birth()) / BEAM_TICKS;
			if (fade > 0) {
				paint.line(beam.from(), beam.to(), beam.look().size() * 2.4, alpha(beam.look().color(), 0.35 * fade), alpha(beam.look().color(), 0.35 * fade));
				paint.line(beam.from(), beam.to(), beam.look().size(), alpha(beam.look().core(), fade), alpha(beam.look().core(), fade));
			}
		}
		for (Flash flash : FLASHES) {
			double age = (now - flash.birth()) / FLASH_TICKS;
			if (age < 0 || age >= 1) {
				continue;
			}
			double radius = flash.radius() * (0.4 + 0.6 * Math.sqrt(age));
			if (flash.ring()) {
				paint.disc(flash.at(), radius * 0.72, radius, alpha(flash.color(), 0), alpha(flash.color(), 0.9 * (1 - age)));
				paint.disc(flash.at(), radius, radius * 1.12, alpha(flash.color(), 0.9 * (1 - age)), alpha(flash.color(), 0));
			} else {
				paint.disc(flash.at(), 0, radius, alpha(flash.color(), 1 - age), alpha(flash.color(), 0));
			}
		}
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		List<Map.Entry<Blast, Vector3f>> blasts = new ArrayList<>();
		for (Blast blast : BLASTS) {
			Vec3 center = blast.over(now) ? null : world(level, blast.ship, blast.at, partial);
			if (center != null) {
				blast.light(paint, center, now);
				blasts.add(Map.entry(blast, center.subtract(paint.camera).toVector3f()));
			}
		}
		// Avant les coques (rang 0) : une vitre dessinée la première écrit la profondeur et effacerait les tirs derrière elle.
		var before = context.submitNodeCollector().order(-1);
		if (!blasts.isEmpty()) {
			before.submitCustomGeometry(context.poseStack(), RenderTypes.entityCutoutCull(Blast.TEXTURE), (pose, buffer) -> {
				long start = System.nanoTime();
				blasts.forEach(entry -> entry.getKey().solid(pose, buffer, entry.getValue(), now));
				nanos += System.nanoTime() - start;
			});
		}
		models.forEach((model, list) -> {
			before.submitCustomGeometry(context.poseStack(), RenderTypes.entityCutoutCull(model.texture()), (pose, buffer) -> {
				long start = System.nanoTime();
				list.forEach(placed -> placed.solid(buffer));
				nanos += System.nanoTime() - start;
			});
			if (model.translucent()) {
				before.submitCustomGeometry(context.poseStack(), RenderTypes.eyes(model.texture()), (pose, buffer) -> list.forEach(placed -> placed.shell(buffer)));
			}
		});
		frames++;
		nanos += System.nanoTime() - started;
		if (!paint.quads.isEmpty()) {
			context.submitNodeCollector().order(-2).submitCustomGeometry(context.poseStack(), RenderTypes.lightning(), paint::draw);
		}
	}

	/** Modèle, halo, point brillant et traînée d'un projectile ; {@code detailed} faux : la lumière seule. */
	private static ShotModel.@Nullable Placed flight(Paint paint, Flight flight, double now, boolean detailed) {
		ShotLook look = flight.look();
		ShotModel model = ShotModel.of(flight.model());
		Vec3 at = flight.at(now);
		Vec3 dir = flight.velocity().lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : flight.velocity().normalize();
		// Au loin, le tir est grossi pour garder une taille minimale à l'écran.
		double least = paint.blocks(at, model.pixels());
		double scale = Math.max(1, least / model.diameter());
		double size = model.diameter() * scale;
		boolean ring = look.form() == ShotLook.Form.RING;
		double flown = at.distanceTo(flight.start());
		Vec3 back = at.subtract(dir.scale(Math.min(flown, model.length() * scale * 0.4)));
		paint.line(back.subtract(dir.scale(Math.min(flown, Math.max(look.length(), 4) * 1.5))), back, model.diameter() * 0.2, alpha(look.color(), 0), alpha(look.color(), 0.5));
		// Le halo passe derrière le modèle, le point brillant devant ; de près, le modèle se suffit.
		paint.glow(at, -size * 0.6, ring ? size * 0.42 : 0, size * 0.95, alpha(look.color(), 0.8), alpha(look.color(), 0));
		double spot = detailed ? Math.clamp((3 * least - size) / (2 * least), 0, 1) : 1;
		if (!ring && spot > 0) {
			paint.glow(at, size * 0.6, 0, size * 0.3, alpha(look.core(), 0.95 * spot), alpha(look.color(), 0.35 * spot));
		}
		if (!detailed) {
			return null;
		}
		Vec3 c = at.subtract(paint.camera);
		PoseStack stack = new PoseStack();
		stack.translate(c.x, c.y, c.z);
		stack.mulPose(new Quaternionf().rotationTo(0, 0, -1, (float) dir.x, (float) dir.y, (float) dir.z));
		stack.scale((float) scale, (float) scale, (float) scale);
		PoseStack.Pose[] poses = new PoseStack.Pose[model.parts().size()];
		for (int i = 0; i < poses.length; i++) {
			ShotModel.Part part = model.parts().get(i);
			stack.pushPose();
			if (part.spin() != 0) {
				stack.mulPose(new Quaternionf().rotationZ((float) (now % 20 / 20 * 2 * Math.PI * part.spin())));
			} else if (part.flame()) {
				float beat = (float) (1 + 0.12 * Math.sin(now * 2.4 + flight.birth() * 7));
				// La flamme bat depuis la tuyère.
				float root = model.length() / 2;
				stack.translate(0, 0, root);
				stack.scale(1, 1, beat);
				stack.translate(0, 0, -root);
			}
			poses[i] = stack.last().copy();
			stack.popPose();
		}
		return new ShotModel.Placed(model, poses);
	}
}
