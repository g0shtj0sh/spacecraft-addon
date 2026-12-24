package fr.spacedeco.client;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.client.suit.BodyRendering;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import fr.spacedeco.Meter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Repère ce qui traverse les voiles, trace la ligne claire autour de sa {@link Silhouette} et lance les ondes ({@link VeilWaves}). */
final class CrossingEffect {
	/** Portée de la lueur autour de la silhouette, en blocs. */
	private static final double MARGIN = 0.4;
	/** Distance à laquelle le voile réagit avant le contact. */
	private static final double APPROACH = 0.35;
	/** Temps entre deux ondes tant qu'on touche le voile. */
	private static final int WAVE_TICKS = 16;
	private static final int FADE_TICKS = 6;
	/** Temps minimum entre deux relevés de la silhouette, en ticks. */
	private static final double TRACE_TICKS = 0.6;
	private static final double SEE_DISTANCE = 96.0;
	/** Au-delà de ce déplacement en un tick, c'est une téléportation. */
	private static final double JUMP = 12.0;

	private record Key(int entity, FieldPanels.Key panel) {
	}

	private static final class Crossing {
		final Entity entity;
		FieldPanels.Panel panel;
		long lastSeen;
		long lastWave;
		double traced = -1000.0;
		/** Traits de la silhouette : u, v, u, v, éclat à la suite. */
		double[] mesh = new double[640];
		int length;

		private Vec3 place = Vec3.ZERO;
		private Vec3 eye = Vec3.ZERO;

		/** Un vaisseau garé dans le voile, regardé sans bouger, n'est relevé que de temps en temps. */
		boolean changed(float partial, double now) {
			if (!(entity instanceof ShipEntity ship)) {
				return true;
			}
			Vec3 place = renderPose(ship, partial).toWorld(new Vec3(8.0, 5.0, 3.0));
			Vec3 eye = panel.eye == null ? Vec3.ZERO : panel.eye;
			if (place.distanceToSqr(this.place) < 1.0e-5 && eye.distanceToSqr(this.eye) < 1.0e-5 && Math.abs(now - traced) < 4.0) {
				return false;
			}
			this.place = place;
			this.eye = eye;
			return true;
		}

		Crossing(Entity entity, FieldPanels.Panel panel) {
			this.entity = entity;
			this.panel = panel;
		}
	}

	private static final Map<Key, Crossing> CROSSINGS = new HashMap<>();
	/** Où était le milieu de chaque passant proche d'un voile au tick d'avant. */
	private static Map<Key, Vec3> centers = new HashMap<>();
	private static List<FieldPanels.Panel> visible = List.of();
	/** Une seule grille de travail pour tous les relevés. */
	private static final Silhouette SHAPE = new Silhouette();

	private CrossingEffect() {
	}

	/** Passages en cours (tests). */
	static int active() {
		return CROSSINGS.size();
	}

	// ---------------------------------------------------------------- qui traverse quoi

	static void tick(Minecraft minecraft) {
		ClientLevel level = minecraft.level;
		if (level == null) {
			CROSSINGS.clear();
			centers.clear();
			VeilWaves.clear();
			visible = List.of();
			return;
		}
		long now = level.getGameTime();
		visible = visible(minecraft, level, now);
		if (visible.isEmpty()) {
			CROSSINGS.clear();
			centers.clear();
			VeilWaves.tick(now);
			return;
		}
		AABB[] around = new AABB[visible.size()];
		for (int i = 0; i < around.length; i++) {
			FieldPanels.Panel panel = visible.get(i);
			around[i] = (panel.ship() == null ? panel.box() : bounds(panel.ship())).inflate(JUMP);
		}
		Map<Key, Vec3> places = new HashMap<>();
		for (Entity entity : level.entitiesForRendering()) {
			AABB bounds = bounds(entity);
			for (int i = 0; i < around.length; i++) {
				FieldPanels.Panel panel = visible.get(i);
				if (entity != panel.ship() && bounds.intersects(around[i]) && moves(entity)) {
					follow(level, entity, panel, boxIn(panel, bounds), places, now);
				}
			}
		}
		centers = places;
		VeilWaves.tick(now);
		CROSSINGS.values().removeIf(crossing -> now - crossing.lastSeen > FADE_TICKS || now < crossing.lastSeen);
	}

	/** La boîte qui contient tout : pour un vaisseau, celle de Minecraft ne fait qu'un bloc. */
	private static AABB bounds(Entity entity) {
		return entity instanceof ShipEntity ship ? ship.getWorldBounds() : entity.getBoundingBox();
	}

	private static List<FieldPanels.Panel> visible(Minecraft minecraft, ClientLevel level, long now) {
		List<FieldPanels.Panel> panels = null;
		Vec3 eye = minecraft.gameRenderer.mainCamera().position();
		for (FieldPanels.Panel panel : FieldPanels.world(level)) {
			if (!panel.cells().isEmpty() && panel.box().distanceToSqr(eye) < SEE_DISTANCE * SEE_DISTANCE) {
				panels = panels == null ? new ArrayList<>() : panels;
				panels.add(panel);
			}
		}
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof ShipEntity ship && ship.getWorldBounds().distanceToSqr(eye) < SEE_DISTANCE * SEE_DISTANCE) {
				for (FieldPanels.Panel panel : FieldPanels.aboard(ship, now)) {
					if (!panel.cells().isEmpty()) {
						panels = panels == null ? new ArrayList<>() : panels;
						panels.add(panel);
					}
				}
			}
		}
		return panels == null ? List.of() : panels;
	}

	private static boolean moves(Entity entity) {
		return entity instanceof ShipEntity || (entity instanceof LivingEntity || entity instanceof ItemEntity) && !entity.isSpectator() && !entity.isInvisible()
			&& !(entity.getVehicle() instanceof ShipEntity);
	}

	private static void follow(ClientLevel level, Entity entity, FieldPanels.Panel panel, AABB box, Map<Key, Vec3> places, long now) {
		Key key = new Key(entity.getId(), panel.key);
		Vec3 center = box.getCenter();
		double[] from = VeilWaves.footprint(panel, box);
		// En vol libre dans l'espace, le corps penche mais pas sa boîte : on se fie au corps.
		boolean tilted = BodyRendering.has(entity);
		if (tilted) {
			AABB reach = boxIn(panel, sphere(entity, 1.0F));
			if (touches(panel, reach) && SHAPE.trace(entity, panel, reach, 1.0F, MARGIN)) {
				SHAPE.bounds(from);
				center = center.with(panel.axis(), (SHAPE.minW + SHAPE.maxW) / 2.0);
				box = SHAPE.box(panel, from);
			}
		}
		places.put(key, center);
		boolean through = through(panel, centers.get(key), center);
		if (!through && !touches(panel, box)) {
			return;
		}
		boolean item = entity instanceof ItemEntity;
		Crossing crossing = CROSSINGS.get(key);
		if (crossing == null) {
			crossing = new Crossing(entity, panel);
			crossing.lastWave = now - WAVE_TICKS;
			CROSSINGS.put(key, crossing);
			boolean ship = entity instanceof ShipEntity;
			Vec3 at = bounds(entity).getCenter();
			level.playLocalSound(at.x, at.y, at.z, ship ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS,
				ship ? 1.2F : item ? 0.15F : 0.5F, ship ? 0.6F : 1.5F, false);
		}
		crossing.panel = panel;
		crossing.lastSeen = now;
		if (!through && now - crossing.lastWave < WAVE_TICKS) {
			return;
		}
		crossing.lastWave = now;
		if (entity instanceof ShipEntity && SHAPE.trace(entity, panel, box, 1.0F, MARGIN)) {
			SHAPE.bounds(from);
		}
		VeilWaves.add(panel, now, from, item ? 0.35 : through ? 1.0 : 0.6, through && !item);
		if (through && !item) {
			level.playLocalSound(entity.getX(), entity.getY(), entity.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.BLOCKS, 0.35F, 1.6F, false);
		}
	}

	/** Tout ce que le corps peut atteindre en tournant autour des yeux. */
	private static AABB sphere(Entity entity, float partial) {
		double reach = Math.max(entity.getEyeHeight(), entity.getBbHeight() - entity.getEyeHeight()) + 0.4;
		Vec3 eye = entity.getPosition(partial).add(0.0, entity.getEyeHeight(), 0.0);
		return new AABB(eye, eye).inflate(reach);
	}

	private static boolean touches(FieldPanels.Panel panel, AABB box) {
		return box.max(panel.axis()) > panel.plane - APPROACH && box.min(panel.axis()) < panel.plane + APPROACH
			&& box.max(panel.uAxis) > panel.box().min(panel.uAxis) && box.min(panel.uAxis) < panel.box().max(panel.uAxis)
			&& box.max(panel.vAxis) > panel.box().min(panel.vAxis) && box.min(panel.vAxis) < panel.box().max(panel.vAxis);
	}

	/** Son milieu vient-il de passer de l'autre côté du voile ? */
	private static boolean through(FieldPanels.Panel panel, @Nullable Vec3 before, Vec3 now) {
		if (before == null) {
			return false;
		}
		double a = before.get(panel.axis()) - panel.plane;
		double b = now.get(panel.axis()) - panel.plane;
		return a > 0.0 != b > 0.0 && before.distanceToSqr(now) < JUMP * JUMP && panel.box().contains(before.lerp(now, a / (a - b)));
	}

	/** Boîte du monde vue dans le repère du voile. */
	private static AABB boxIn(FieldPanels.Panel panel, AABB box) {
		if (panel.ship() == null) {
			return box;
		}
		ShipTransform pose = panel.ship().getTransform();
		Vec3 first = pose.toLocal(box.getMinPosition());
		AABB local = new AABB(first, first);
		for (int i = 1; i < 8; i++) {
			Vec3 corner = pose.toLocal(new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ));
			local = local.minmax(new AABB(corner, corner));
		}
		return local;
	}

	static ShipTransform renderPose(ShipEntity ship, float partial) {
		return ship.getClientExtension() instanceof ClientShipState state ? state.renderTransform(partial) : ship.getTransform();
	}

	// ---------------------------------------------------------------- dessin

	/** L'avancée dans le tick de l'image en cours, la même que celle des vaisseaux. */
	static float partial;

	static void collect(LevelRenderContext context) {
		if (visible.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		double now = level.getGameTime() + partial;
		VeilWaves.collect(context, visible, camera, partial, now);
		for (Crossing crossing : CROSSINGS.values()) {
			double gone = Math.max(0.0, now - crossing.lastSeen - 1.0);
			if (gone <= 0.0 && !crossing.entity.isRemoved() && Math.abs(now - crossing.traced) >= TRACE_TICKS && crossing.changed(partial, now)) {
				crossing.traced = now;
				outline(crossing, partial, now);
			}
			double fade = 1.0 - gone / FADE_TICKS;
			if (crossing.length == 0 || fade <= 0.0) {
				continue;
			}
			FieldPanels.Panel panel = crossing.panel;
			ShipTransform pose = panel.ship() == null ? null : renderPose(panel.ship(), partial);
			Vec3 eye = pose == null ? camera : pose.toLocal(camera);
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FieldLight.TYPE, (matrix, buffer) -> {
				VeilPainter painter = new VeilPainter(matrix, buffer, panel, pose, camera, eye, VeilWaves.LIFT * 3.0);
				double[] mesh = crossing.mesh;
				for (int i = 0; i < crossing.length; i += 5) {
					painter.rect(mesh[i], mesh[i + 1], mesh[i + 2], mesh[i + 3], VeilPainter.light(mesh[i + 4] * fade));
				}
			});
		}
	}

	/** Relève la silhouette et prépare ses traits : les cases voisines de même éclat n'en font qu'un. */
	private static void outline(Crossing crossing, float partial, double now) {
		crossing.length = 0;
		FieldPanels.Panel panel = crossing.panel;
		Entity entity = crossing.entity;
		boolean ship = entity instanceof ShipEntity;
		AABB box = bounds(entity);
		if (ship) {
			// La coque a pu avancer depuis le dernier tick.
			box = box.inflate(0.25);
		} else {
			// Les bras et les jambes dépassent de la boîte.
			box = BodyRendering.has(entity) ? sphere(entity, partial) : box.move(entity.getPosition(partial).subtract(entity.position())).inflate(0.4, 0.15, 0.4);
		}
		box = boxIn(panel, box);
		Silhouette shape = SHAPE;
		long start = Meter.start();
		boolean near = shape.trace(entity, panel, box, partial, MARGIN);
		Meter.stop(ship ? "contour vaisseau" : "contour perso", start);
		if (!near) {
			return;
		}
		// L'éclat monte à l'approche du contact et retombe quand le corps ou la coque a fini de passer.
		double depth = ship ? shape.nearest : Math.max(shape.minW - panel.plane, panel.plane - shape.maxW);
		double power = Mth.smoothstep(Math.clamp(1.0 - depth / APPROACH, 0.0, 1.0));
		if (power < 0.05) {
			return;
		}
		int blink = (int) Math.floor(now / 2.0);
		float pixel = (float) shape.step;
		int perBlock = (int) Math.round(1.0 / shape.step);
		int startU = (int) Math.round(shape.minU / shape.step);
		int startV = (int) Math.round(shape.minV / shape.step);
		for (int j = 0; j < shape.nv; j++) {
			int gv = startV + j;
			float run = 0.0F;
			int from = 0;
			int block = Integer.MIN_VALUE;
			boolean inside = false;
			for (int i = 0; i <= shape.nu; i++) {
				float glow = 0.0F;
				if (i < shape.nu) {
					float d = shape.distance[j * shape.nu + i];
					if (d > -pixel * 1.2F && d < pixel * 6.0F) {
						int gu = startU + i;
						int bu = Math.floorDiv(gu, perBlock);
						if (bu != block) {
							block = bu;
							inside = panel.has(bu, Math.floorDiv(gv, perBlock));
						}
						glow = inside ? glow(d / pixel, gu, gv, blink) : 0.0F;
					}
				}
				if (glow != run) {
					if (run > 0.0F) {
						stroke(crossing, shape, from, i, j, (float) (run * power));
					}
					run = glow;
					from = i;
				}
			}
		}
	}

	private static void stroke(Crossing crossing, Silhouette shape, int from, int to, int row, float glow) {
		if (crossing.mesh.length < crossing.length + 5) {
			crossing.mesh = Arrays.copyOf(crossing.mesh, crossing.mesh.length * 2);
		}
		double[] mesh = crossing.mesh;
		int at = crossing.length;
		mesh[at] = (shape.minU + from * shape.step);
		mesh[at + 1] = (shape.minV + row * shape.step);
		mesh[at + 2] = (shape.minU + to * shape.step);
		mesh[at + 3] = (shape.minV + (row + 1) * shape.step);
		mesh[at + 4] = glow;
		crossing.length = at + 5;
	}

	/** Éclat d'une case à {@code d} pixels de la silhouette : un trait net, une lueur, puis quelques étincelles. */
	private static float glow(float d, int gu, int gv, int blink) {
		if (d < 0.0F) {
			return 0.35F;
		}
		if (d < 1.0F) {
			return 0.9F;
		}
		if (d < 2.0F) {
			return 0.5F;
		}
		if (d < 3.6F) {
			return 0.22F;
		}
		return VeilWaves.noise(gu >> 1, gv >> 1, blink) > 0.8 ? 0.18F : 0.0F;
	}
}
