package fr.spaceaddition.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import com.spacecraft.client.render.ship.ShipMesh;
import com.spacecraft.client.render.ship.ShipMeshSubmitter;
import com.spacecraft.client.render.ship.ShipRenderState;
import com.spacecraft.client.render.ship.ShipSectionMesh;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.Meter;
import fr.spaceaddition.client.mixin.ShipLayerMeshAccessor;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Dessine à la place de SpaceCraft un vaisseau qui disparaît : ses faces sont découpées en carrés de quatre pixels, qui partent les uns
 * après les autres quand la vague passe. Ailleurs qu'autour de la vague, une face reste entière ou n'est pas dessinée du tout.
 *
 * <p>Une fois disparu, il ne coûte plus rien aux autres : de loin rien n'est préparé, de près il ne reste que quelques étincelles,
 * tirées au sort quatre fois par seconde.
 */
public final class CloakRender {
	private static final RenderStateDataKey<Held> HELD = RenderStateDataKey.create(() -> "spaceshield:cloak");
	/** On ne voit plus d'étincelles au-delà, en blocs. */
	static final float NEAR = 24;
	/** L'équipage garde un reflet de son vaisseau ; les autres, un scintillement, et seulement de près. */
	private static final float GHOST = 0.2F, SPARK = 0.6F, CREW = NEAR * 3;
	private static final int EDGE = 0x7CFFD2, BRIGHT = 0xE6FFF6, TINT = 0x9CFFE0;
	private static final float THICK = 0.75F;
	/** Au-delà, les carrés de la vague font huit pixels au lieu de quatre : on ne voit pas la différence. */
	private static final float COARSE = 40;

	/** Ce qui a été retiré de l'image de SpaceCraft, à dessiner ici. */
	private record Held(CloakLook look, List<ShipRenderState.VisibleSection> sections, ShipMesh.@Nullable Inherited inherited, int[] lights, @Nullable Sparks sparks) {
		boolean has(ChunkSectionLayer layer) {
			for (int i = 0; i < sections.size(); i++) {
				if (sections.get(i).mesh().layer(layer) != null) {
					return true;
				}
			}
			for (int i = 0; inherited != null && i < inherited.sections().size(); i++) {
				if (inherited.sections().get(i).layer(layer) != null) {
					return true;
				}
			}
			return false;
		}

		/** Passe sur toutes les faces d'une couche, chacune dans son repère. */
		void each(ChunkSectionLayer layer, Matrix4f pose, float[] shades, Pass pass) {
			Frame at = new Frame(look, pose, look.x(), look.y(), look.z());
			for (int i = 0; i < sections.size(); i++) {
				ShipLayerMesh mesh = sections.get(i).mesh().layer(layer);
				if (mesh != null) {
					pass.mesh((ShipLayerMeshAccessor) (Object) mesh, at, sections.get(i).worldLight(), shades);
				}
			}
			if (inherited == null) {
				return;
			}
			// Les blocs d'un vaisseau qui vient d'être absorbé gardent un instant leur ancien repère.
			var offset = inherited.mapping().offset();
			Matrix4f place = new Matrix4f().translate(offset.getX() + 0.5F, offset.getY() + 0.5F, offset.getZ() + 0.5F).rotate(inherited.rotation()).translate(-0.5F, -0.5F, -0.5F);
			Vector3f from = place.invertAffine(new Matrix4f()).transformPosition(new Vector3f(look.x(), look.y(), look.z()));
			at = new Frame(look, new Matrix4f(pose).mul(place), from.x, from.y, from.z);
			float[] turned = inherited.shades(shades);
			for (int i = 0; i < inherited.sections().size(); i++) {
				ShipLayerMesh mesh = inherited.sections().get(i).layer(layer);
				if (mesh != null) {
					pass.mesh((ShipLayerMeshAccessor) (Object) mesh, at, lights[i], turned);
				}
			}
		}
	}

	private interface Pass {
		void mesh(ShipLayerMeshAccessor mesh, Frame at, int light, float[] shades);
	}

	private CloakRender() {
	}

	/** Juste après que SpaceCraft a préparé l'image d'un vaisseau. */
	public static void extract(ShipEntity ship, ShipRenderState state, float partial) {
		long start = Meter.start();
		take(ship, state, partial);
		Meter.stop("camouflage relevé", start);
	}

	private static void take(ShipEntity ship, ShipRenderState state, float partial) {
		CloakLook look = Cloaks.look(ship, partial);
		if (look == null) {
			if (state.getData(HELD) != null) {
				state.setData(HELD, null);
			}
			return;
		}
		Sparks sparks = null;
		if (look.gone()) {
			Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
			sparks = SPARKS.computeIfAbsent(ship, one -> new Sparks());
			sparks.pick(look, state.sections, ShipPose.of(ship, partial).toLocal(eye));
		}
		// Sans équipage ni vague, les étincelles suffisent : plus besoin des faces.
		boolean faces = !look.gone() || look.crew();
		state.setData(HELD, new Held(look, faces ? state.sections : List.of(), faces ? state.inherited : null, state.inheritedLights, sparks));
		if (!look.inside()) {
			state.sections = List.of();
			state.inherited = null;
			if (look.empty()) {
				state.parts = List.of();
			}
		}
	}

	/** Juste avant que SpaceCraft dessine ce qu'il lui reste. */
	public static void submit(ShipRenderState state, PoseStack stack, SubmitNodeCollector out) {
		Held held = state.getData(HELD);
		if (held == null) {
			return;
		}
		CloakLook look = held.look;
		float[] shades = state.shades;
		ShipMeshSubmitter.pushLocalFrame(stack, state.rotation, state.centerOfMass);
		if (!look.inside() && (look.wave() || look.seen())) {
			for (ChunkSectionLayer layer : ShipSectionMesh.LAYERS) {
				if (held.has(layer)) {
					out.order(layer == ChunkSectionLayer.CUTOUT ? 1 : 0).submitCustomGeometry(stack, ShipMeshSubmitter.renderType(layer), (pose, buffer) -> {
						long start = Meter.start();
						held.each(layer, pose.pose(), shades, (mesh, at, light, shade) -> pieces(mesh, at, light, shade, buffer));
						Meter.stop("camouflage morceaux", start);
					});
				}
			}
		}
		if (look.crew() && !look.inside()) {
			out.order(2).submitCustomGeometry(stack, CloakMesh.GHOST, (pose, buffer) -> {
				long start = Meter.start();
				for (ChunkSectionLayer layer : ShipSectionMesh.LAYERS) {
					held.each(layer, pose.pose(), shades, (mesh, at, light, shade) -> ghost(mesh, at, buffer));
				}
				Meter.stop("camouflage reflet", start);
			});
		}
		if (held.sparks != null && held.sparks.count > 0) {
			out.order(2).submitCustomGeometry(stack, CloakMesh.GHOST, (pose, buffer) -> {
				long start = Meter.start();
				held.sparks.draw(new Frame(look, pose.pose(), 0, 0, 0), look.crew() ? CREW : NEAR, buffer);
				Meter.stop("camouflage étincelles", start);
			});
		}
		if (look.wave()) {
			out.order(3).submitCustomGeometry(stack, CloakMesh.GLOW, (pose, buffer) -> {
				long start = Meter.start();
				for (ChunkSectionLayer layer : ShipSectionMesh.LAYERS) {
					held.each(layer, pose.pose(), shades, (mesh, at, light, shade) -> glow(mesh, at, buffer));
				}
				Meter.stop("camouflage bord", start);
			});
		}
		stack.popPose();
	}

	static int hash(int x, int y, int z) {
		return Mth.murmurHash3Mixer(x * 73856093 ^ y * 19349663 ^ z * 83492791);
	}

	// ---------------------------------------------------------------- une face

	/** Le repère d'un groupe de faces, et la face qu'on y regarde. */
	private static final class Frame {
		final CloakLook look;
		private final float a, b, c, d, e, f, g, h, i, j, k, l;
		/** Le générateur, puis l'œil, dans ce repère. */
		private final float ox, oy, oz, ex, ey, ez;
		private final int fine;
		/** La face : ses sommets, son milieu à {@code far} blocs du générateur et son rayon. */
		private float x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, far, half;

		Frame(CloakLook look, Matrix4f to, float ox, float oy, float oz) {
			this.look = look;
			this.ox = ox;
			this.oy = oy;
			this.oz = oz;
			a = to.m00();
			b = to.m10();
			c = to.m20();
			d = to.m30();
			e = to.m01();
			f = to.m11();
			g = to.m21();
			h = to.m31();
			i = to.m02();
			j = to.m12();
			k = to.m22();
			l = to.m32();
			// Le vaisseau n'est que tourné et déplacé : l'inverse est la rotation inverse.
			ex = -(a * d + e * h + i * l);
			ey = -(b * d + f * h + j * l);
			ez = -(c * d + g * h + k * l);
			float x = ox - ex, y = oy - ey, z = oz - ez;
			fine = x * x + y * y + z * z > COARSE * COARSE ? 2 : 4;
		}

		void read(float[] p, int at) {
			x0 = p[at];
			y0 = p[at + 1];
			z0 = p[at + 2];
			x1 = p[at + 3];
			y1 = p[at + 4];
			z1 = p[at + 5];
			x2 = p[at + 6];
			y2 = p[at + 7];
			z2 = p[at + 8];
			x3 = p[at + 9];
			y3 = p[at + 10];
			z3 = p[at + 11];
		}

		/** Vue de dos, une face ne se voit pas : la moitié d'un vaisseau. */
		boolean turned() {
			float ax = x2 - x0, ay = y2 - y0, az = z2 - z0, bx = x3 - x1, by = y3 - y1, bz = z3 - z1;
			return (ay * bz - az * by) * (ex - x0) + (az * bx - ax * bz) * (ey - y0) + (ax * by - ay * bx) * (ez - z0) <= 0;
		}

		void measure() {
			float x = x2 - x0, y = y2 - y0, z = z2 - z0;
			half = Mth.sqrt(x * x + y * y + z * z) / 2;
			far = distance((x0 + x2) / 2, (y0 + y2) / 2, (z0 + z2) / 2);
		}

		private float distance(float x, float y, float z) {
			x -= ox;
			y -= oy;
			z -= oz;
			return Mth.sqrt(x * x + y * y + z * z);
		}

		/** Le nombre de carrés le long du premier côté, puis du second. */
		int across() {
			return cells(x1 - x0, y1 - y0, z1 - z0);
		}

		int down() {
			return cells(x2 - x1, y2 - y1, z2 - z1);
		}

		private int cells(float x, float y, float z) {
			return Mth.clamp(Math.round(Mth.sqrt(x * x + y * y + z * z) * fine), 1, 12);
		}

		float x(float p, float q) {
			return (x0 * (1 - p) + x1 * p) * (1 - q) + (x3 * (1 - p) + x2 * p) * q;
		}

		float y(float p, float q) {
			return (y0 * (1 - p) + y1 * p) * (1 - q) + (y3 * (1 - p) + y2 * p) * q;
		}

		float z(float p, float q) {
			return (z0 * (1 - p) + z1 * p) * (1 - q) + (z3 * (1 - p) + z2 * p) * q;
		}

		/** Où en est la vague sur ce carré : négatif quand elle est passée. Chacun a sa petite avance au hasard. */
		float wave(float p, float q) {
			float x = x(p, q), y = y(p, q), z = z(p, q);
			int luck = hash(Mth.floor(x * 4 + 0.02F), Mth.floor(y * 4 + 0.02F), Mth.floor(z * 4 + 0.02F)) & 255;
			return distance(x, y, z) - look.front() + luck / 255F * CloakLook.WIDE;
		}

		/** Un sommet simple : place, image, couleur. {@code pull} : un peu plus près de l'œil, pour passer devant la face. */
		void dot(VertexConsumer out, float x, float y, float z, float u, float v, int tint, float pull) {
			out.addVertex((a * x + b * y + c * z + d) * pull, (e * x + f * y + g * z + h) * pull, (i * x + j * y + k * z + l) * pull).setUv(u, v).setColor(tint);
		}

		/** Un sommet comme ceux de SpaceCraft, avec sa lumière. */
		void full(VertexConsumer out, float x, float y, float z, int color, float u, float v, int light) {
			out.addVertex(a * x + b * y + c * z + d, e * x + f * y + g * z + h, i * x + j * y + k * z + l, color, u, v, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
		}
	}

	private static float at(float v0, float v1, float v2, float v3, float p, float q) {
		return (v0 * (1 - p) + v1 * p) * (1 - q) + (v3 * (1 - p) + v2 * p) * q;
	}

	private static int blend(int v0, int v1, int v2, int v3, float p, float q) {
		if (v0 == v1 && v0 == v2 && v0 == v3) {
			return v0;
		}
		int mixed = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			mixed |= (int) (at(v0 >>> shift & 255, v1 >>> shift & 255, v2 >>> shift & 255, v3 >>> shift & 255, p, q) + 0.5F) << shift;
		}
		return mixed;
	}

	/** La lumière d'un sommet : celle des lampes du vaisseau ou du monde, la plus forte, et sa part du ciel. */
	private static int lit(int own, int world) {
		return Math.max(own & 0xFFFF, world & 0xFFFF) | (own >>> 16) * (world >>> 20 & 15) / 15 << 16;
	}

	// ---------------------------------------------------------------- les faces encore visibles

	private static final int[] TONE = new int[4], LIGHT = new int[4];

	private static void pieces(ShipLayerMeshAccessor mesh, Frame at, int world, float[] shades, VertexConsumer out) {
		float[] points = mesh.spaceaddition$positions(), images = mesh.spaceaddition$uvs();
		int[] colors = mesh.spaceaddition$colors(), lights = mesh.spaceaddition$lights();
		byte[] faces = mesh.spaceaddition$shades();
		CloakLook look = at.look;
		float front = look.front(), back = front - CloakLook.WIDE;
		boolean closing = look.closing(), seen = look.seen();
		for (int face = 0; face < faces.length; face++) {
			at.read(points, face * 12);
			boolean whole;
			if (seen) {
				// Touché : des blocs entiers reviennent, puis repartent.
				whole = (hash(Mth.floor((at.x0 + at.x2) / 2 + 0.01F) + look.slot() * 31, Mth.floor((at.y0 + at.y2) / 2 + 0.01F), Mth.floor((at.z0 + at.z2) / 2 + 0.01F)) & 255) < 150;
				if (!whole) {
					continue;
				}
			} else {
				at.measure();
				boolean ahead = at.far - at.half > front, passed = at.far + at.half < back;
				// Pas encore atteinte, elle est comme avant ; dépassée, comme après.
				if (ahead ? !closing : passed && closing) {
					continue;
				}
				whole = ahead || passed;
			}
			float shade = shades[faces[face]];
			for (int n = 0; n < 4; n++) {
				TONE[n] = ARGB.scaleRGB(colors[face * 4 + n], shade);
				LIGHT[n] = lit(lights[face * 4 + n], world);
			}
			int m = face * 8;
			if (whole) {
				at.full(out, at.x0, at.y0, at.z0, TONE[0], images[m], images[m + 1], LIGHT[0]);
				at.full(out, at.x1, at.y1, at.z1, TONE[1], images[m + 2], images[m + 3], LIGHT[1]);
				at.full(out, at.x2, at.y2, at.z2, TONE[2], images[m + 4], images[m + 5], LIGHT[2]);
				at.full(out, at.x3, at.y3, at.z3, TONE[3], images[m + 6], images[m + 7], LIGHT[3]);
				continue;
			}
			int w = at.across(), h = at.down();
			for (int j = 0; j < h; j++) {
				// Les carrés voisins d'une même rangée se dessinent d'un seul tenant.
				for (int i = 0, from = -1; i <= w; i++) {
					boolean kept = i < w && at.wave((i + 0.5F) / w, (j + 0.5F) / h) > 0 == closing;
					if (kept && from < 0) {
						from = i;
					} else if (!kept && from >= 0) {
						for (int n = 0; n < 4; n++) {
							float p = (float) (n == 1 || n == 2 ? i : from) / w, q = (float) (n >= 2 ? j + 1 : j) / h;
							at.full(out, at.x(p, q), at.y(p, q), at.z(p, q), blend(TONE[0], TONE[1], TONE[2], TONE[3], p, q), at(images[m], images[m + 2], images[m + 4], images[m + 6], p, q),
								at(images[m + 1], images[m + 3], images[m + 5], images[m + 7], p, q), blend(LIGHT[0], LIGHT[1], LIGHT[2], LIGHT[3], p, q));
						}
						from = -1;
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- le reflet que garde l'équipage

	private static void ghost(ShipLayerMeshAccessor mesh, Frame at, VertexConsumer out) {
		float[] points = mesh.spaceaddition$positions(), images = mesh.spaceaddition$uvs();
		int faces = mesh.spaceaddition$shades().length, tint = (int) (255 * GHOST) << 24 | TINT;
		CloakLook look = at.look;
		for (int face = 0; face < faces; face++) {
			at.read(points, face * 12);
			if (at.turned()) {
				continue;
			}
			if (look.wave()) {
				at.measure();
				float gone = (look.closing() ? look.front() - at.far : at.far - look.front()) / CloakLook.WIDE;
				if (gone <= 0) {
					continue;
				}
				tint = (int) (255 * GHOST * Math.min(1, gone)) << 24 | TINT;
			}
			int m = face * 8;
			at.dot(out, at.x0, at.y0, at.z0, images[m], images[m + 1], tint, 1);
			at.dot(out, at.x1, at.y1, at.z1, images[m + 2], images[m + 3], tint, 1);
			at.dot(out, at.x2, at.y2, at.z2, images[m + 4], images[m + 5], tint, 1);
			at.dot(out, at.x3, at.y3, at.z3, images[m + 6], images[m + 7], tint, 1);
		}
	}

	// ---------------------------------------------------------------- le bord brillant de la vague

	private static void glow(ShipLayerMeshAccessor mesh, Frame at, VertexConsumer out) {
		float[] points = mesh.spaceaddition$positions();
		int faces = mesh.spaceaddition$shades().length;
		CloakLook look = at.look;
		// Vue du siège, la vague passe tout près : elle éblouit moins.
		float strong = look.inside() ? 0.5F : 1, ahead = look.front() + THICK, behind = look.front() - CloakLook.WIDE - THICK;
		for (int face = 0; face < faces; face++) {
			at.read(points, face * 12);
			at.measure();
			if (at.far - at.half > ahead || at.far + at.half < behind || at.turned()) {
				continue;
			}
			int w = at.across(), h = at.down();
			for (int j = 0; j < h; j++) {
				for (int i = 0, from = 0, last = 0; i <= w; i++) {
					int tint = 0;
					if (i < w) {
						float edge = Math.abs(at.wave((i + 0.5F) / w, (j + 0.5F) / h)) / THICK;
						tint = edge >= 1 ? 0 : (int) ((edge < 0.3F ? 235 : edge < 0.65F ? 165 : 85) * strong) << 24 | (edge < 0.3F ? BRIGHT : EDGE);
					}
					if (tint != last || i == w) {
						if (last != 0) {
							for (int n = 0; n < 4; n++) {
								float p = (float) (n == 1 || n == 2 ? i : from) / w, q = (float) (n >= 2 ? j + 1 : j) / h;
								at.dot(out, at.x(p, q), at.y(p, q), at.z(p, q), CloakMesh.WHITE_U, CloakMesh.WHITE_V, last, 0.998F);
							}
						}
						from = i;
						last = tint;
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- les étincelles d'un vaisseau disparu

	private static final Map<ShipEntity, Sparks> SPARKS = new WeakHashMap<>();

	/** Quelques carrés de quatre pixels pris au hasard sur le vaisseau, les mêmes pendant un quart de seconde. */
	private static final class Sparks {
		private static final int LEAST = 10, MOST = 140;
		private int slot = Integer.MIN_VALUE, count;
		/** Quatre sommets par étincelle : place et image. */
		private float[] data = new float[0];

		void pick(CloakLook look, List<ShipRenderState.VisibleSection> sections, Vec3 eye) {
			if (slot == look.slot() / 2) {
				return;
			}
			slot = look.slot() / 2;
			count = 0;
			int total = 0;
			for (ShipRenderState.VisibleSection section : sections) {
				total += section.mesh().quadCount();
			}
			if (total == 0) {
				return;
			}
			int wanted = Mth.clamp(total / 24, LEAST, MOST);
			float seen = look.crew() ? CREW : NEAR;
			if (data.length < wanted * 20) {
				data = new float[wanted * 20];
			}
			Frame at = new Frame(look, new Matrix4f(), 0, 0, 0);
			for (int n = 0; n < wanted; n++) {
				int luck = hash(n, slot, 91), left = (luck & 0x7FFFFFFF) % total;
				for (ShipRenderState.VisibleSection section : sections) {
					for (ShipLayerMesh mesh : section.mesh().layers()) {
						if (mesh == null || left < 0) {
							continue;
						}
						if (left < mesh.quadCount()) {
							add((ShipLayerMeshAccessor) (Object) mesh, left, at, Mth.murmurHash3Mixer(luck), eye, seen);
						}
						left -= mesh.quadCount();
					}
					if (left < 0) {
						break;
					}
				}
			}
		}

		private void add(ShipLayerMeshAccessor mesh, int face, Frame at, int luck, Vec3 eye, float seen) {
			at.read(mesh.spaceaddition$positions(), face * 12);
			if (eye.distanceToSqr((at.x0 + at.x2) / 2, (at.y0 + at.y2) / 2, (at.z0 + at.z2) / 2) > seen * seen) {
				return;
			}
			float[] images = mesh.spaceaddition$uvs();
			int w = at.across(), h = at.down(), i = (luck & 255) % w, j = (luck >>> 8 & 255) % h, m = face * 8, to = count++ * 20;
			for (int n = 0; n < 4; n++, to += 5) {
				float p = (float) (n == 1 || n == 2 ? i + 1 : i) / w, q = (float) (n >= 2 ? j + 1 : j) / h;
				data[to] = at.x(p, q);
				data[to + 1] = at.y(p, q);
				data[to + 2] = at.z(p, q);
				data[to + 3] = at(images[m], images[m + 2], images[m + 4], images[m + 6], p, q);
				data[to + 4] = at(images[m + 1], images[m + 3], images[m + 5], images[m + 7], p, q);
			}
		}

		void draw(Frame at, float seen, VertexConsumer out) {
			for (int n = 0, m = 0; n < count; n++, m += 20) {
				float x = data[m] - at.ex, y = data[m + 1] - at.ey, z = data[m + 2] - at.ez, near = 1 - Mth.sqrt(x * x + y * y + z * z) / seen;
				if (near <= 0) {
					continue;
				}
				int tint = (int) (255 * SPARK * near) << 24 | TINT;
				for (int k = m; k < m + 20; k += 5) {
					at.dot(out, data[k], data[k + 1], data[k + 2], data[k + 3], data[k + 4], tint, 0.999F);
				}
			}
		}
	}
}
