package fr.spacedeco.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.ship.AttachedRendering;
import com.spacecraft.client.suit.BodyRendering;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.math.ShipTransform;
import fr.spacedeco.client.mixin.LivingEntityRendererInvoker;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * La silhouette de ce qui traverse, sur une grille dans le plan du voile : la vraie forme du modèle animé pour un être vivant,
 * celle des modèles de blocs, près du voile, pour un vaisseau. Chaque case connaît sa distance à la silhouette (négative dedans).
 */
final class Silhouette {
	/** Une case par pixel de Minecraft ; plus gros seulement si la grille devient immense. */
	private static final double PIXEL = 1.0 / 16.0;
	private static final int MAX_CELLS = 24000;
	private static final int MAX_SHIP_CELLS = 12000;
	/** Pour un vaisseau, jusqu'où on regarde de chaque côté du voile, en blocs. */
	private static final double DEPTH = 12.0;
	/** Décalage maximum vu de biais, par bloc d'épaisseur : au ras du voile, la forme ne s'étire pas à l'infini. */
	private static final double SLANT = 1.2;
	private static final Set<EntityType<?>> ODD = new HashSet<>();

	/** Les formes des blocs d'un vaisseau, rangées une fois pour toutes tant qu'il ne change pas. */
	private static final class Hull {
		long version;
		int x;
		int y;
		int z;
		int nx;
		int ny;
		int nz;
		BlockMask[] blocks = new BlockMask[0];
		/** Les blocs qui débordent de leur case. */
		long[] over = new long[0];
	}

	private static final Map<ShipEntity, Hull> HULLS = new WeakHashMap<>();

	double minU;
	double minV;
	double step;
	int nu;
	int nv;
	/** Où commence et finit ce qui traverse, sur l'axe du voile. */
	double minW;
	double maxW;
	/** Pour un vaisseau, distance entre le voile et sa partie la plus proche. */
	double nearest;
	/** En blocs. */
	float[] distance = new float[0];
	private boolean[] mask = new boolean[0];
	private boolean[] outside = new boolean[0];
	private float[] other = new float[0];
	private int[] stack = new int[0];
	/** La caméra : sa place sur le voile et sa distance signée ; distance 0 pour regarder tout droit. */
	private double eyeU;
	private double eyeV;
	private double eyeW;

	/** Relève la silhouette. @return false si rien n'est à portée du voile */
	boolean trace(Entity entity, FieldPanels.Panel panel, AABB box, float partial, double margin) {
		Direction.Axis uAxis = panel.uAxis;
		Direction.Axis vAxis = panel.vAxis;
		double fromU = Math.max(box.min(uAxis) - margin, panel.box().min(uAxis));
		double toU = Math.min(box.max(uAxis) + margin, panel.box().max(uAxis));
		double fromV = Math.max(box.min(vAxis) - margin, panel.box().min(vAxis));
		double toV = Math.min(box.max(vAxis) + margin, panel.box().max(vAxis));
		nu = 0;
		nv = 0;
		minW = box.min(panel.axis());
		maxW = box.max(panel.axis());
		boolean ship = entity instanceof ShipEntity;
		if (ship) {
			// Un vaisseau est épais : son contour est celui que voit la caméra, sinon sa propre coque le cacherait.
			look(panel, box);
			fromU = Double.MAX_VALUE;
			toU = -Double.MAX_VALUE;
			fromV = Double.MAX_VALUE;
			toV = -Double.MAX_VALUE;
			for (int i = 0; i < 8; i++) {
				double w = Math.clamp((i & 1) == 0 ? minW : maxW, panel.plane - DEPTH, panel.plane + DEPTH) - panel.plane;
				double u = seen((i & 2) == 0 ? box.min(uAxis) : box.max(uAxis), eyeU, w);
				double v = seen((i & 4) == 0 ? box.min(vAxis) : box.max(vAxis), eyeV, w);
				fromU = Math.min(fromU, u - margin);
				toU = Math.max(toU, u + margin);
				fromV = Math.min(fromV, v - margin);
				toV = Math.max(toV, v + margin);
			}
			fromU = Math.max(fromU, panel.box().min(uAxis));
			toU = Math.min(toU, panel.box().max(uAxis));
			fromV = Math.max(fromV, panel.box().min(vAxis));
			toV = Math.min(toV, panel.box().max(vAxis));
		}
		if (toU <= fromU || toV <= fromV) {
			return false;
		}
		step = PIXEL;
		while ((toU - fromU) / step * ((toV - fromV) / step) > (ship ? MAX_SHIP_CELLS : MAX_CELLS)) {
			step *= 2.0;
		}
		// Cases alignées sur les blocs.
		minU = Math.floor(fromU / step) * step;
		minV = Math.floor(fromV / step) * step;
		nu = (int) Math.ceil((toU - minU) / step);
		nv = (int) Math.ceil((toV - minV) / step);
		int size = nu * nv;
		if (mask.length < size) {
			mask = new boolean[size];
			outside = new boolean[size];
			distance = new float[size];
			other = new float[size];
			stack = new int[size];
		}
		Arrays.fill(mask, 0, size, false);
		if (entity instanceof ShipEntity vessel) {
			cast(vessel, panel, partial);
			overhangs(vessel, panel, partial);
			enclose(size);
		} else {
			if (!(entity instanceof LivingEntity living) || !model(living, panel, partial)) {
				round(box.min(uAxis), box.max(uAxis), box.min(vAxis), box.max(vAxis));
			}
			for (int i = 0; i < size; i++) {
				outside[i] = !mask[i];
			}
		}
		spread(distance, false, size);
		spread(other, true, size);
		float half = (float) (step / 2.0);
		for (int i = 0; i < size; i++) {
			distance[i] = outside[i] ? distance[i] - half : half - other[i];
		}
		return true;
	}

	/** Rectangle (centre et demi-côtés) qui contient la silhouette ; {@code from} ne change pas si elle est vide. */
	void bounds(double[] from) {
		int minI = nu;
		int maxI = -1;
		int minJ = nv;
		int maxJ = -1;
		for (int i = 0; i < nu * nv; i++) {
			if (distance[i] < 0.0F) {
				minI = Math.min(minI, i % nu);
				maxI = Math.max(maxI, i % nu);
				minJ = Math.min(minJ, i / nu);
				maxJ = Math.max(maxJ, i / nu);
			}
		}
		if (maxI >= 0) {
			from[0] = minU + (minI + maxI + 1) / 2.0 * step;
			from[1] = minV + (minJ + maxJ + 1) / 2.0 * step;
			from[2] = (maxI - minI + 1) / 2.0 * step;
			from[3] = (maxJ - minJ + 1) / 2.0 * step;
		}
	}

	/** La boîte de ce qui traverse, dans le repère du voile. */
	AABB box(FieldPanels.Panel panel, double[] from) {
		return new AABB(panel.at(from[0] - from[2], from[1] - from[3], minW), panel.at(from[0] + from[2], from[1] + from[3], maxW));
	}

	// ---------------------------------------------------------------- vaisseau : ombre de ses blocs sur le voile

	/** Place le regard. Trop près ou depuis l'intérieur, on regarde tout droit. */
	private void look(FieldPanels.Panel panel, AABB box) {
		Vec3 eye = panel.eye;
		eyeW = eye == null || box.contains(eye) ? 0.0 : eye.get(panel.axis()) - panel.plane;
		if (Math.abs(eyeW) < 0.3) {
			eyeW = 0.0;
		} else {
			eyeU = eye.get(panel.uAxis);
			eyeV = eye.get(panel.vAxis);
		}
	}

	/** Où la caméra voit sur le voile un point situé à {@code w} de lui. */
	private double seen(double at, double eye, double w) {
		if (eyeW == 0.0) {
			return at;
		}
		double limit = SLANT * Math.abs(w);
		double left = 1.0 - w / eyeW;
		double shift = left > 0.01 ? (at - eye) * (1.0 / left - 1.0) : Math.copySign(limit, at - eye);
		return at + Math.clamp(shift, -limit, limit);
	}

	/** Chaque case regarde, des deux côtés du voile, si un bloc du vaisseau est à moins de {@link #DEPTH}. */
	private void cast(ShipEntity ship, FieldPanels.Panel panel, float partial) {
		ShipTransform pose = CrossingEffect.renderPose(ship, partial);
		ShipTransform host = panel.ship() == null ? null : CrossingEffect.renderPose(panel.ship(), partial);
		double w = panel.plane;
		Vec3 origin = local(pose, host, panel.at(minU + step / 2.0, minV + step / 2.0, w));
		Vec3 du = local(pose, host, panel.at(minU + step * 1.5, minV + step / 2.0, w)).subtract(origin);
		Vec3 dv = local(pose, host, panel.at(minU + step / 2.0, minV + step * 1.5, w)).subtract(origin);
		Vec3 dw = local(pose, host, panel.at(minU + step / 2.0, minV + step / 2.0, w + 1.0)).subtract(origin);
		nearest = Double.MAX_VALUE;
		Hull hull = hull(ship);
		origin = origin.subtract(hull.x, hull.y, hull.z);
		for (int j = 0; j < nv; j++) {
			for (int i = 0; i < nu; i++) {
				double x = origin.x + du.x * i + dv.x * j;
				double y = origin.y + du.y * i + dv.y * j;
				double z = origin.z + du.z * i + dv.z * j;
				double ax = dw.x;
				double ay = dw.y;
				double az = dw.z;
				if (eyeW != 0.0) {
					double lu = Math.clamp((eyeU - minU - (i + 0.5) * step) / eyeW, -SLANT, SLANT) / step;
					double lv = Math.clamp((eyeV - minV - (j + 0.5) * step) / eyeW, -SLANT, SLANT) / step;
					ax += du.x * lu + dv.x * lv;
					ay += du.y * lu + dv.y * lv;
					az += du.z * lu + dv.z * lv;
				}
				// Ce qui est derrière la caméra ne compte pas.
				double ahead = ray(hull, x, y, z, ax, ay, az, eyeW > 0.0 ? Math.min(DEPTH, eyeW) : DEPTH);
				double hit = Math.min(ahead, ray(hull, x, y, z, -ax, -ay, -az, Math.min(eyeW < 0.0 ? Math.min(DEPTH, -eyeW) : DEPTH, ahead)));
				if (hit < DEPTH) {
					mask[j * nu + i] = true;
					nearest = Math.min(nearest, hit);
				}
			}
		}
	}

	private static Hull hull(ShipEntity ship) {
		long version = ship.getStorage().modificationCount();
		Hull known = HULLS.get(ship);
		if (known != null && known.version == version) {
			return known;
		}
		Hull hull = new Hull();
		hull.version = version;
		BoundingBox bounds = ship.getStorage().bounds();
		if (bounds != null) {
			hull.x = bounds.minX();
			hull.y = bounds.minY();
			hull.z = bounds.minZ();
			hull.nx = bounds.getXSpan();
			hull.ny = bounds.getYSpan();
			hull.nz = bounds.getZSpan();
			hull.blocks = new BlockMask[hull.nx * hull.ny * hull.nz];
			LongList over = new LongArrayList();
			ship.getStorage().forEachBlock((x, y, z, state) -> {
				BlockMask mask = BlockMask.of(state);
				if (mask != BlockMask.EMPTY) {
					hull.blocks[((y - hull.y) * hull.nz + z - hull.z) * hull.nx + x - hull.x] = mask;
				}
				if (mask.over.length > 0) {
					over.add(BlockPos.asLong(x, y, z));
				}
			});
			hull.over = over.toLongArray();
		}
		HULLS.put(ship, hull);
		return hull;
	}

	/** Ajoute ce qui dépasse des blocs : tuyères des propulseurs, antennes. */
	private void overhangs(ShipEntity ship, FieldPanels.Panel panel, float partial) {
		Hull hull = hull(ship);
		ShipTransform pose = CrossingEffect.renderPose(ship, partial);
		ShipTransform host = panel.ship() == null ? null : CrossingEffect.renderPose(panel.ship(), partial);
		for (long at : hull.over) {
			int x = BlockPos.getX(at);
			int y = BlockPos.getY(at);
			int z = BlockPos.getZ(at);
			Vec3 middle = pose.toWorld(new Vec3(x + 0.5, y + 0.5, z + 0.5));
			if (Math.abs((host == null ? middle : host.toLocal(middle)).get(panel.axis()) - panel.plane) > DEPTH) {
				continue;
			}
			Faces faces = new Faces(panel, host, Vec3.ZERO);
			faces.slanted = true;
			float[] over = hull.blocks[((y - hull.y) * hull.nz + z - hull.z) * hull.nx + x - hull.x].over;
			for (int i = 0; i < over.length; i += 3) {
				faces.add(pose.toWorld(new Vec3(x + over[i], y + over[i + 1], z + over[i + 2])));
			}
			nearest = Math.min(nearest, Math.max(0.0, Math.max(faces.fromW - panel.plane, panel.plane - faces.toW)));
		}
	}

	/** Distance au premier pixel plein dans cette direction. Un bloc vide est sauté d'un coup, comme le vide autour du vaisseau. */
	private static double ray(Hull hull, double x, double y, double z, double ax, double ay, double az, double limit) {
		double t = Math.max(0.0, Math.max(enter(x, ax, hull.nx), Math.max(enter(y, ay, hull.ny), enter(z, az, hull.nz))));
		while (t < limit) {
			double px = x + ax * t;
			double py = y + ay * t;
			double pz = z + az * t;
			int bx = Mth.floor(px);
			int by = Mth.floor(py);
			int bz = Mth.floor(pz);
			if (bx < 0 || by < 0 || bz < 0 || bx >= hull.nx || by >= hull.ny || bz >= hull.nz) {
				return Double.MAX_VALUE;
			}
			BlockMask block = hull.blocks[(by * hull.nz + bz) * hull.nx + bx];
			if (block == null) {
				t += Math.min(leave(px - bx, ax), Math.min(leave(py - by, ay), leave(pz - bz, az))) + 1.0e-4;
			} else if (block.at(px - bx, py - by, pz - bz)) {
				return t;
			} else {
				t += PIXEL;
			}
		}
		return Double.MAX_VALUE;
	}

	/** Quand le rayon entre entre 0 et {@code size} sur cet axe ; jamais s'il s'en éloigne. */
	private static double enter(double at, double speed, int size) {
		if (at >= 0.0 && at < size) {
			return 0.0;
		}
		double far = at < 0.0 ? -at : size - at;
		return Math.abs(speed) < 1.0e-9 || far > 0.0 != speed > 0.0 ? Double.MAX_VALUE : far / speed + 1.0e-6;
	}

	private static double leave(double inside, double speed) {
		return speed > 1.0e-6 ? (1.0 - inside) / speed : speed < -1.0e-6 ? inside / -speed : 1.0e6;
	}

	private static Vec3 local(ShipTransform pose, ShipTransform host, Vec3 point) {
		return pose.toLocal(host == null ? point : host.toWorld(point));
	}

	/** Le dehors est ce qui touche le bord de la grille : l'intérieur d'un vaisseau ne brille pas. */
	private void enclose(int size) {
		int top = 0;
		for (int i = 0; i < size; i++) {
			int x = i % nu;
			outside[i] = (x == 0 || i < nu || x == nu - 1 || i >= size - nu) && !mask[i];
			if (outside[i]) {
				stack[top++] = i;
			}
		}
		while (top > 0) {
			int i = stack[--top];
			int x = i % nu;
			if (x > 0) {
				top = reach(i - 1, top);
			}
			if (x < nu - 1) {
				top = reach(i + 1, top);
			}
			if (i >= nu) {
				top = reach(i - nu, top);
			}
			if (i < size - nu) {
				top = reach(i + nu, top);
			}
		}
	}

	private int reach(int i, int top) {
		if (!outside[i] && !mask[i]) {
			outside[i] = true;
			stack[top++] = i;
		}
		return top;
	}

	// ---------------------------------------------------------------- être vivant : projection de son modèle animé

	@SuppressWarnings({"unchecked", "rawtypes"})
	private boolean model(LivingEntity entity, FieldPanels.Panel panel, float partial) {
		if (ODD.contains(entity.getType()) || entity.hasPose(Pose.SLEEPING)
			|| !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer renderer)) {
			return false;
		}
		try {
			LivingEntityRenderState state = (LivingEntityRenderState) renderer.createRenderState(entity, partial);
			// SpaceCraft ne pose ces deux orientations (vaisseau, vol libre dans l'espace) que pendant l'extraction du niveau.
			if (ShipAttachable.isAttached(entity) && state.getData(AttachedRendering.SHIP_FRAME) == null) {
				AttachedRendering.apply(entity, state, partial);
			}
			if (BodyRendering.has(entity) && state.getData(BodyRendering.BODY) == null) {
				BodyRendering.apply(entity, state, partial);
			}
			Vec3 origin = new Vec3(state.x, state.y, state.z).add(renderer.getRenderOffset(state));
			PoseStack pose = new PoseStack();
			Quaternionf frame = state.getData(AttachedRendering.SHIP_FRAME);
			if (frame != null) {
				pose.mulPose(frame);
			}
			BodyRendering.BodyRender body = state.getData(BodyRendering.BODY);
			if (body != null) {
				pose.translate(0.0F, body.pivot(), 0.0F);
				pose.mulPose(body.rotation());
				pose.translate(0.0F, -body.pivot(), 0.0F);
			}
			pose.scale(state.scale, state.scale, state.scale);
			LivingEntityRendererInvoker placed = (LivingEntityRendererInvoker) renderer;
			placed.spacedeco$setupRotations(state, pose, state.bodyRot, state.scale);
			pose.scale(-1.0F, -1.0F, 1.0F);
			placed.spacedeco$scale(state, pose);
			pose.translate(0.0F, -1.501F, 0.0F);
			EntityModel model = (EntityModel) renderer.getModel();
			model.setupAnim(state);
			Faces faces = new Faces(panel, panel.ship() == null ? null : CrossingEffect.renderPose(panel.ship(), partial), origin);
			model.renderToBuffer(pose, faces, 0, 0, -1);
			if (faces.drawn) {
				minW = faces.fromW;
				maxW = faces.toW;
			}
			return faces.drawn;
		} catch (RuntimeException e) {
			// Un modèle d'un autre mod qui ne se laisse pas faire : forme arrondie, sans insister.
			ODD.add(entity.getType());
			return false;
		}
	}

	/** Reçoit les faces du modèle et remplit la grille. */
	private final class Faces implements VertexConsumer {
		private final FieldPanels.Panel panel;
		private final ShipTransform host;
		private final Vec3 origin;
		private final double[] u = new double[4];
		private final double[] v = new double[4];
		private int count;
		boolean drawn;
		boolean slanted;
		double fromW = Double.MAX_VALUE;
		double toW = -Double.MAX_VALUE;

		Faces(FieldPanels.Panel panel, ShipTransform host, Vec3 origin) {
			this.panel = panel;
			this.host = host;
			this.origin = origin;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			add(new Vec3(origin.x + x, origin.y + y, origin.z + z));
			return this;
		}

		void add(Vec3 point) {
			if (host != null) {
				point = host.toLocal(point);
			}
			double w = point.get(panel.axis());
			fromW = Math.min(fromW, w);
			toW = Math.max(toW, w);
			double pu = point.get(panel.uAxis);
			double pv = point.get(panel.vAxis);
			if (slanted) {
				pu = seen(pu, eyeU, w - panel.plane);
				pv = seen(pv, eyeV, w - panel.plane);
			}
			u[count] = (pu - minU) / step - 0.5;
			v[count] = (pv - minV) / step - 0.5;
			if (++count == 4) {
				count = 0;
				paint();
			}
		}

		private void paint() {
			drawn = true;
			int fromI = Math.max(0, (int) Math.ceil(Math.min(Math.min(u[0], u[1]), Math.min(u[2], u[3])) - 0.3));
			int toI = Math.min(nu - 1, (int) Math.floor(Math.max(Math.max(u[0], u[1]), Math.max(u[2], u[3])) + 0.3));
			int fromJ = Math.max(0, (int) Math.ceil(Math.min(Math.min(v[0], v[1]), Math.min(v[2], v[3])) - 0.3));
			int toJ = Math.min(nv - 1, (int) Math.floor(Math.max(Math.max(v[0], v[1]), Math.max(v[2], v[3])) + 0.3));
			double area = (u[2] - u[0]) * (v[3] - v[1]) - (v[2] - v[0]) * (u[3] - u[1]);
			if (Math.abs(area) < 1.0e-6) {
				return;
			}
			double sign = Math.signum(area);
			for (int j = fromJ; j <= toJ; j++) {
				next:
				for (int i = fromI; i <= toI; i++) {
					if (mask[j * nu + i]) {
						continue;
					}
					for (int k = 0; k < 4; k++) {
						int n = k + 1 & 3;
						double eu = u[n] - u[k];
						double ev = v[n] - v[k];
						// Tolérance d'un tiers de case, pour ne pas laisser de trous entre deux faces.
						if (sign * (eu * (j - v[k]) - ev * (i - u[k])) < -0.3 * Math.hypot(eu, ev)) {
							continue next;
						}
					}
					mask[j * nu + i] = true;
				}
			}
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			return this;
		}

		@Override
		public VertexConsumer setColor(int color) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float x, float y) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int x, int y) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int x, int y) {
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this;
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			return this;
		}
	}

	/** Forme arrondie, pour ce qui n'a pas de modèle d'être vivant (un objet jeté, par exemple). */
	private void round(double fromU, double toU, double fromV, double toV) {
		double cu = (fromU + toU) / 2.0;
		double cv = (fromV + toV) / 2.0;
		double hu = Math.max(0.05, (toU - fromU) / 2.0);
		double hv = Math.max(0.05, (toV - fromV) / 2.0);
		for (int i = 0; i < nu * nv; i++) {
			double x = (minU + (i % nu + 0.5) * step - cu) / hu;
			double y = (minV + (i / nu + 0.5) * step - cv) / hv;
			mask[i] = x * x * x * x + y * y * y * y <= 1.0;
		}
	}

	/** Distance à la case la plus proche où {@code outside == source}, en deux passages. */
	private void spread(float[] d, boolean source, int size) {
		float straight = (float) step;
		float diagonal = (float) (step * Math.sqrt(2.0));
		for (int i = 0; i < size; i++) {
			d[i] = outside[i] == source ? 0.0F : 1.0e6F;
		}
		for (int y = 0, i = 0; y < nv; y++) {
			for (int x = 0; x < nu; x++, i++) {
				float best = d[i];
				if (best == 0.0F) {
					continue;
				}
				if (x > 0) {
					best = Math.min(best, d[i - 1] + straight);
				}
				if (y > 0) {
					best = Math.min(best, d[i - nu] + straight);
					if (x > 0) {
						best = Math.min(best, d[i - nu - 1] + diagonal);
					}
					if (x < nu - 1) {
						best = Math.min(best, d[i - nu + 1] + diagonal);
					}
				}
				d[i] = best;
			}
		}
		for (int y = nv - 1, i = size - 1; y >= 0; y--) {
			for (int x = nu - 1; x >= 0; x--, i--) {
				float best = d[i];
				if (best == 0.0F) {
					continue;
				}
				if (x < nu - 1) {
					best = Math.min(best, d[i + 1] + straight);
				}
				if (y < nv - 1) {
					best = Math.min(best, d[i + nu] + straight);
					if (x < nu - 1) {
						best = Math.min(best, d[i + nu + 1] + diagonal);
					}
					if (x > 0) {
						best = Math.min(best, d[i + nu - 1] + diagonal);
					}
				}
				d[i] = best;
			}
		}
	}
}
