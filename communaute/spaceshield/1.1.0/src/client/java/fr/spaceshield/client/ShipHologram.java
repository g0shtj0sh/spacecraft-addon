package fr.spaceshield.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.spacecraft.paint.Paint;
import com.spacecraft.ship.ShipEntity;
import fr.spaceshield.Meter;
import fr.spaceshield.client.mixin.SpriteContentsAccessor;
import fr.spaceshield.ShieldBlockEntity.Phase;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Le vrai vaisseau en miniature, dans sa bulle : ses blocs, leurs textures et leur peinture, dessinés à la main dans une petite
 * image. Le calcul se fait à l'écart de l'affichage, trente fois par seconde au plus.
 */
final class ShipHologram implements AutoCloseable {
	static final int W = 150, H = 112;
	/** Chaque pixel de l'image est la moyenne de quatre. */
	private static final int FINE = 2, CW = W * FINE, CH = H * FINE;
	/** Le bas de l'image est laissé au texte : le vaisseau tient au-dessus. */
	private static final double MIDDLE = (H - 21) * FINE / 2.0;
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("spaceshield", "shield_hologram");
	private static final int BACK = 0x0D1115;

	/** Une texture de bloc : sa première image. */
	private record Skin(int w, int h, int[] pixels) {
	}

	/** Une face d'un modèle : ses coins, sa place dans la texture, sa couleur moyenne et le côté où un voisin plein la cache. */
	private record Face(float[] at, float[] uv, Skin skin, int mean, @Nullable Direction side) {
	}

	private record Shape(List<Face> faces, boolean solid) {
	}

	/** Tout le vaisseau : les faces visibles bout à bout, et la bulle. */
	private record Model(float[] at, float[] uv, Skin[] skin, int[] mean, int[] paint, ShieldShell shell, double x, double y, double z, double reach, double tall) {
	}

	/** Ce que montre une image. */
	record View(double turn, double tilt, Phase phase, double charge, int tint, int cracks, double time, double flash, double gone) {
		/** Sans bulle : {@code gone} dit quelle part du vaisseau est partie en pixels, de 0 à 1. */
		static View cloak(double turn, double tilt, boolean live, int tint, double time, double gone) {
			return new View(turn, tilt, live ? Phase.UP : Phase.OFF, 1, tint, 0, time, 0, gone);
		}

	}

	private final ShipEntity ship;
	private final DynamicTexture texture = new DynamicTexture(() -> "spaceshield shield hologram", W, H, true);
	private final int[] trame = new int[64 * 320];
	private final int[] color = new int[CW * CH];
	private final float[] depth = new float[CW * CH];
	private @Nullable CompletableFuture<Model> building;
	private @Nullable Model model;
	private @Nullable CompletableFuture<int[]> drawing;
	private long shape, drawnAt;
	/** Durée de la dernière image : un très gros vaisseau en demande moins souvent. */
	private volatile long cost;
	private boolean ready;

	ShipHologram(ShipEntity ship) {
		this.ship = ship;
		Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath("spaceshield", "textures/effect/shield.png"));
			NativeImage image = NativeImage.read(in)) {
			for (int y = 0; y < Math.min(320, image.getHeight()); y++) {
				for (int x = 0; x < Math.min(64, image.getWidth()); x++) {
					trame[y * 64 + x] = image.getPixel(x, y) >>> 24;
				}
			}
		} catch (IOException e) {
			Arrays.fill(trame, 60);
		}
		read();
	}

	@Override
	public void close() {
		Minecraft.getInstance().getTextureManager().release(TEXTURE);
	}

	// ---------------------------------------------------------------- le vaisseau

	/** Relève les blocs sur le fil d'affichage ; le reste se fait à côté. */
	private void read() {
		long start = Meter.start();
		shape = ship.getStorage().modificationCount();
		ShieldShell.Cells cells = ShieldShell.Cells.read(ship.getStorage());
		if (cells == null) {
			return;
		}
		Map<BlockState, Shape> shapes = new IdentityHashMap<>();
		Map<SpriteContents, Skin> skins = new IdentityHashMap<>();
		int count = ship.getStorage().blockCount();
		List<Shape> kinds = new ArrayList<>(count);
		int[] where = new int[count * 4 + 256];
		int[] n = {0};
		ship.getStorage().forEachBlock((x, y, z, state) -> {
			if (n[0] + 4 <= where.length) {
				where[n[0]++] = x;
				where[n[0]++] = y;
				where[n[0]++] = z;
				where[n[0]++] = ship.getStorage().getPaint(x, y, z);
				kinds.add(shapes.computeIfAbsent(state, one -> shape(one, skins)));
			}
		});
		building = CompletableFuture.supplyAsync(() -> assemble(kinds, where, ShieldShell.build(cells)));
		Meter.stop("releve", start);
	}

	private static Shape shape(BlockState state, Map<SpriteContents, Skin> skins) {
		List<Face> faces = new ArrayList<>();
		BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		List<BlockStateModelPart> parts = new ArrayList<>();
		try {
			models.get(state).collectParts(RandomSource.create(42L), parts);
			for (BlockStateModelPart part : parts) {
				part.getQuads(null).forEach(quad -> face(faces, quad, null, skins));
				for (Direction side : Direction.values()) {
					part.getQuads(side).forEach(quad -> face(faces, quad, side, skins));
				}
			}
		} catch (RuntimeException e) {
			faces.clear(); // un modèle illisible : ce bloc manquera sur l'hologramme
		}
		return new Shape(faces, state.isSolidRender());
	}

	private static void face(List<Face> faces, BakedQuad quad, @Nullable Direction side, Map<SpriteContents, Skin> skins) {
		TextureAtlasSprite sprite = quad.materialInfo().sprite();
		Skin skin = skins.computeIfAbsent(sprite.contents(), contents -> {
			NativeImage image = ((SpriteContentsAccessor) contents).spaceshield$pixels();
			int w = Math.min(contents.width(), image.getWidth()), h = Math.min(contents.height(), image.getHeight());
			int[] pixels = new int[w * h];
			for (int i = 0; i < pixels.length; i++) {
				pixels[i] = image.getPixel(i % w, i / w);
			}
			return new Skin(w, h, pixels);
		});
		float[] at = new float[12], uv = new float[8];
		float u0 = 1, u1 = 0, v0 = 1, v1 = 0;
		for (int i = 0; i < 4; i++) {
			Vector3fc p = quad.position(i);
			at[i * 3] = p.x();
			at[i * 3 + 1] = p.y();
			at[i * 3 + 2] = p.z();
			float u = (UVPair.unpackU(quad.packedUV(i)) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
			float v = (UVPair.unpackV(quad.packedUV(i)) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
			uv[i * 2] = u * skin.w;
			uv[i * 2 + 1] = v * skin.h;
			u0 = Math.min(u0, u);
			u1 = Math.max(u1, u);
			v0 = Math.min(v0, v);
			v1 = Math.max(v1, v);
		}
		long a = 0, r = 0, g = 0, b = 0, seen = 0;
		for (int y = Mth.clamp((int) (v0 * skin.h), 0, skin.h - 1); y < Math.min(skin.h, Math.max(v1 * skin.h, (int) (v0 * skin.h) + 1)); y++) {
			for (int x = Mth.clamp((int) (u0 * skin.w), 0, skin.w - 1); x < Math.min(skin.w, Math.max(u1 * skin.w, (int) (u0 * skin.w) + 1)); x++) {
				int c = skin.pixels[y * skin.w + x], alpha = c >>> 24;
				seen++;
				a += alpha;
				r += (long) alpha * (c >> 16 & 255);
				g += (long) alpha * (c >> 8 & 255);
				b += (long) alpha * (c & 255);
			}
		}
		if (a > seen * 40) {
			faces.add(new Face(at, uv, skin, (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a), side));
		}
	}

	private static Model assemble(List<Shape> kinds, int[] where, ShieldShell shell) {
		LongOpenHashSet solid = new LongOpenHashSet();
		for (int i = 0; i < kinds.size(); i++) {
			if (kinds.get(i).solid) {
				solid.add(BlockPos.asLong(where[i * 4], where[i * 4 + 1], where[i * 4 + 2]));
			}
		}
		int room = 0;
		for (Shape kind : kinds) {
			room += kind.faces.size();
		}
		float[] at = new float[room * 12], uv = new float[room * 8];
		Skin[] skin = new Skin[room];
		int[] mean = new int[room], paint = new int[room];
		int n = 0;
		for (int i = 0; i < kinds.size(); i++) {
			int x = where[i * 4], y = where[i * 4 + 1], z = where[i * 4 + 2];
			boolean buried = true;
			for (Direction side : Direction.values()) {
				buried &= solid.contains(BlockPos.asLong(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ()));
			}
			if (buried) {
				continue;
			}
			for (Face face : kinds.get(i).faces) {
				if (face.side != null && solid.contains(BlockPos.asLong(x + face.side.getStepX(), y + face.side.getStepY(), z + face.side.getStepZ()))) {
					continue;
				}
				for (int c = 0; c < 4; c++) {
					at[n * 12 + c * 3] = face.at[c * 3] + x;
					at[n * 12 + c * 3 + 1] = face.at[c * 3 + 1] + y;
					at[n * 12 + c * 3 + 2] = face.at[c * 3 + 2] + z;
				}
				System.arraycopy(face.uv, 0, uv, n * 8, 8);
				skin[n] = face.skin;
				mean[n] = face.mean;
				paint[n++] = where[i * 4 + 3];
			}
		}
		float[] low = {1.0E9F, 1.0E9F, 1.0E9F}, high = {-1.0E9F, -1.0E9F, -1.0E9F};
		float[][] shellAt = {shell.px, shell.py, shell.pz};
		for (int k = 0; k < 3; k++) {
			for (float one : shellAt[k]) {
				low[k] = Math.min(low[k], one);
				high[k] = Math.max(high[k], one);
			}
		}
		double x = (low[0] + high[0]) / 2, y = (low[1] + high[1]) / 2, z = (low[2] + high[2]) / 2, reach = 1;
		for (int v = 0; v < shell.px.length; v++) {
			reach = Math.max(reach, Math.hypot(shell.px[v] - x, shell.pz[v] - z));
		}
		return new Model(Arrays.copyOf(at, n * 12), Arrays.copyOf(uv, n * 8), Arrays.copyOf(skin, n), Arrays.copyOf(mean, n), Arrays.copyOf(paint, n), shell, x, y, z,
			reach, (high[1] - low[1]) / 2);
	}

	// ---------------------------------------------------------------- à l'écran

	/** Pose la dernière image prête, et en commande une autre. */
	void draw(GuiGraphicsExtractor g, int x, int y, View view) {
		long start = Meter.start();
		if (building != null && building.isDone()) {
			model = building.isCompletedExceptionally() ? model : building.join();
			building = null;
		}
		if (building == null && ship.getStorage().modificationCount() != shape && drawing == null) {
			read();
		}
		if (drawing != null && drawing.isDone()) {
			if (!drawing.isCompletedExceptionally()) {
				int[] pixels = drawing.join();
				NativeImage image = texture.getPixels();
				for (int i = 0; i < pixels.length; i++) {
					image.setPixel(i % W, i / W, pixels[i]);
				}
				texture.upload();
				ready = true;
			}
			drawing = null;
		}
		long now = System.nanoTime();
		if (drawing == null && model != null && now - drawnAt > Math.max(33_000_000L, cost * 3)) {
			drawnAt = now;
			Model one = model;
			drawing = CompletableFuture.supplyAsync(() -> {
				int[] pixels = image(one, view);
				cost = System.nanoTime() - now;
				return pixels;
			});
		}
		if (ready) {
			g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, W, H, W, H);
		} else {
			g.fill(x, y, x + W, y + H, 0xFF000000 | BACK);
		}
		Meter.stop("affichage", start);
	}

	// ---------------------------------------------------------------- l'image

	/** De quoi placer un point du vaisseau sur l'image. */
	private static final class Eye {
		final double cx, cy, cz, cos, sin, up, over, scale;

		Eye(Model m, View view) {
			cx = m.x;
			cy = m.y;
			cz = m.z;
			cos = Math.cos(view.turn);
			sin = Math.sin(view.turn);
			up = Math.cos(view.tilt);
			over = Math.sin(view.tilt);
			// Toujours la même taille pendant qu'il tourne.
			scale = Math.min((CW / 2.0 - 8) / m.reach, (MIDDLE - 5) / (m.tall * up + m.reach * Math.abs(over)));
		}

		void place(double x, double y, double z, double[] out) {
			double dx = x - cx, dy = y - cy, dz = z - cz, side = dx * cos + dz * sin, near = dz * cos - dx * sin;
			out[0] = CW / 2.0 + side * scale;
			out[1] = MIDDLE - (dy * up - near * over) * scale;
			out[2] = dy * over + near * up;
		}
	}

	private int[] image(Model m, View view) {
		long start = Meter.start();
		boolean live = view.phase != Phase.OFF;
		Eye eye = new Eye(m, view);
		// Le fond : un halo derrière le vaisseau, de la couleur du bouclier.
		int glow = live ? view.tint : 0x3A4450;
		for (int y = 0; y < CH; y++) {
			for (int x = 0; x < CW; x++) {
				double far = Math.hypot((x - CW / 2.0) / CW, (y - MIDDLE) / CH) * 2;
				color[y * CW + x] = mix(BACK, glow, 0.20 * Math.max(0, 1 - far));
			}
		}
		Arrays.fill(depth, -1.0E9F);
		hull(m, eye, live);
		floor(m, eye, glow);
		if (view.gone >= 0) {
			vanish(view, glow);
		} else if (live) {
			bubble(m.shell, eye, view);
		}
		int[] out = new int[W * H];
		double band = view.time * 0.22 % 1 * (H + 30) - 15;
		for (int y = 0; y < H; y++) {
			double shade = (y & 1) == 0 ? 1 : 0.93, lit = live ? 0.10 * Math.max(0, 1 - Math.abs(y - band) / 5) : 0;
			for (int x = 0; x < W; x++) {
				int r = 0, g = 0, b = 0;
				for (int k = 0; k < FINE * FINE; k++) {
					int c = color[(y * FINE + k / FINE) * CW + x * FINE + k % FINE];
					r += c >> 16 & 255;
					g += c >> 8 & 255;
					b += c & 255;
				}
				int k = FINE * FINE, c = (int) (r / k * shade) << 16 | (int) (g / k * shade) << 8 | (int) (b / k * shade);
				out[y * W + x] = 0xFF000000 | (lit > 0 ? mix(c, view.tint, lit) : c);
			}
		}
		Meter.stop("hologramme", start);
		return out;
	}

	/** Le camouflage : le vaisseau part par petits carrés ; il n'en reste qu'une ombre, où quelques pixels scintillent. */
	private void vanish(View view, int glow) {
		int size = FINE * 2, slot = (int) (view.time * 5);
		for (int y = 0; y < CH; y++) {
			for (int x = 0; x < CW; x++) {
				int at = y * CW + x;
				if (depth[at] < -1.0E8F) {
					continue;
				}
				int cx = x / size, cy = y / size;
				double luck = (CloakRender.hash(cx, cy, 11) & 255) / 255.0, left = luck - view.gone * 1.12 + 0.06;
				if (left > 0.06) {
					continue;
				}
				double far = Math.hypot((x - CW / 2.0) / CW, (y - MIDDLE) / CH) * 2;
				int back = mix(BACK, glow, 0.20 * Math.max(0, 1 - far));
				// Celui qui part à l'instant brille.
				color[at] = left > 0 && view.gone < 1 ? mix(view.tint, 0xFFFFFF, 0.5)
					: (CloakRender.hash(cx + slot * 71, cy, 5) & 255) < 5 ? mix(back, view.tint, 0.75) : mix(back, mix(color[at], view.tint, 0.5), 0.17);
			}
		}
	}

	private void hull(Model m, Eye eye, boolean live) {
		double[][] p = new double[4][3];
		// Vers l'œil, puis d'où vient la lumière : d'en haut, un peu à gauche.
		double ex = -eye.sin * eye.up, ey = eye.over, ez = eye.cos * eye.up;
		double lx = ex * 0.55 - eye.cos * 0.35, ly = ey * 0.55 + 0.75, lz = ez * 0.55 - eye.sin * 0.35, size = Math.sqrt(lx * lx + ly * ly + lz * lz);
		boolean plain = eye.scale < 9;
		for (int i = 0; i < m.mean.length; i++) {
			int o = i * 12;
			float[] a = m.at;
			double ux = a[o + 6] - a[o], uy = a[o + 7] - a[o + 1], uz = a[o + 8] - a[o + 2];
			double vx = a[o + 9] - a[o + 3], vy = a[o + 10] - a[o + 4], vz = a[o + 11] - a[o + 5];
			double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, length = Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (length < 1.0E-6) {
				continue;
			}
			if (nx * ex + ny * ey + nz * ez <= 0) {
				continue; // vue de dos
			}
			double light = 0.42 + 0.68 * Math.max(0, (nx * lx + ny * ly + nz * lz) / length / size);
			for (int c = 0; c < 4; c++) {
				eye.place(a[o + c * 3], a[o + c * 3 + 1], a[o + c * 3 + 2], p[c]);
			}
			tile(m, i, p, 0, 1, 2, light, plain, live);
			tile(m, i, p, 0, 2, 3, light, plain, live);
		}
	}

	/** Une moitié de face, texture comprise. */
	private void tile(Model m, int i, double[][] p, int a, int b, int c, double light, boolean plain, boolean live) {
		double[] pa = p[a], pb = p[b], pc = p[c];
		double area = (pb[0] - pa[0]) * (pc[1] - pa[1]) - (pc[0] - pa[0]) * (pb[1] - pa[1]);
		if (Math.abs(area) < 1.0E-4) {
			return;
		}
		Skin skin = m.skin[i];
		int o = i * 8;
		int flat = plain ? shade(m.mean[i], m.paint[i], light, live) : 0;
		int y1 = (int) Math.min(CH - 1, Math.max(pa[1], Math.max(pb[1], pc[1]))), x1 = (int) Math.min(CW - 1, Math.max(pa[0], Math.max(pb[0], pc[0])));
		for (int y = (int) Math.max(0, Math.min(pa[1], Math.min(pb[1], pc[1]))); y <= y1; y++) {
			for (int x = (int) Math.max(0, Math.min(pa[0], Math.min(pb[0], pc[0]))); x <= x1; x++) {
				double sx = x + 0.5, sy = y + 0.5;
				double wb = ((sx - pa[0]) * (pc[1] - pa[1]) - (pc[0] - pa[0]) * (sy - pa[1])) / area;
				double wc = ((pb[0] - pa[0]) * (sy - pa[1]) - (sx - pa[0]) * (pb[1] - pa[1])) / area, wa = 1 - wb - wc;
				if (wa < -0.001 || wb < -0.001 || wc < -0.001) {
					continue;
				}
				float d = (float) (wa * pa[2] + wb * pb[2] + wc * pc[2]);
				int at = y * CW + x;
				if (d <= depth[at]) {
					continue;
				}
				int now = flat;
				if (!plain) {
					int u = Mth.clamp((int) (wa * m.uv[o + a * 2] + wb * m.uv[o + b * 2] + wc * m.uv[o + c * 2]), 0, skin.w - 1);
					int v = Mth.clamp((int) (wa * m.uv[o + a * 2 + 1] + wb * m.uv[o + b * 2 + 1] + wc * m.uv[o + c * 2 + 1]), 0, skin.h - 1);
					int texel = skin.pixels[v * skin.w + u];
					if (texel >>> 24 < 100) {
						continue;
					}
					now = shade(texel, m.paint[i], light, live);
				}
				depth[at] = d;
				color[at] = now;
			}
		}
	}

	private static int shade(int c, int paint, double light, boolean live) {
		int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
		double grey = (r * 0.3 + g * 0.59 + b * 0.11) / 255;
		if (Paint.isPainted(paint)) {
			double full = Math.min(1.15, 0.35 + grey);
			r = (int) ((Paint.rgb(paint) >> 16 & 255) * full);
			g = (int) ((Paint.rgb(paint) >> 8 & 255) * full);
			b = (int) ((Paint.rgb(paint) & 255) * full);
		}
		if (!live) {
			// Bouclier coupé : le vaisseau reste là, gris et éteint.
			double low = 0.22 + 0.5 * (r * 0.3 + g * 0.59 + b * 0.11) / 255;
			r = (int) (low * 150);
			g = (int) (low * 165);
			b = (int) (low * 185);
		}
		return Math.min(255, (int) (r * light)) << 16 | Math.min(255, (int) (g * light)) << 8 | Math.min(255, (int) (b * light));
	}

	/** Le socle de l'hologramme : deux cercles et leurs repères, sous le vaisseau. */
	private void floor(Model m, Eye eye, int tint) {
		double[] p = new double[3];
		double y = m.y - m.tall - 0.02 * m.reach;
		for (int ring = 0; ring < 2; ring++) {
			double radius = m.reach * (ring == 0 ? 0.98 : 0.62);
			int steps = (int) (radius * eye.scale * 7);
			for (int k = 0; k < steps; k++) {
				double turn = k * 2 * Math.PI / steps;
				boolean mark = ring == 0 && k * 24L / steps != (k * 24L - 24 * 3) / steps;
				eye.place(m.x + Math.cos(turn) * radius, y, m.z + Math.sin(turn) * radius, p);
				blend(p[0], p[1], p[2], tint, ring == 0 ? 0.5 : 0.25);
				if (mark) {
					eye.place(m.x + Math.cos(turn) * radius * 0.92, y, m.z + Math.sin(turn) * radius * 0.92, p);
					blend(p[0], p[1], p[2], tint, 0.5);
				}
			}
		}
	}

	private void blend(double x, double y, double d, int tint, double part) {
		if (x >= 0 && y >= 0 && x < CW && y < CH) {
			int at = (int) y * CW + (int) x;
			if (d > depth[at]) {
				color[at] = mix(color[at], tint, part);
			}
		}
	}

	/** La bulle, comme autour du vrai vaisseau : liseré, trame, craquelures. Elle se remplit par le bas avec la réserve. */
	private void bubble(ShieldShell shell, Eye eye, View view) {
		int count = shell.px.length;
		double[][] at = new double[count][3];
		double[] rim = new double[count], part = new double[count];
		double ex = -eye.sin * eye.up, ey = eye.over, ez = eye.cos * eye.up, low = 1.0E9, high = -1.0E9;
		for (int v = 0; v < count; v++) {
			low = Math.min(low, shell.py[v]);
			high = Math.max(high, shell.py[v]);
		}
		for (int v = 0; v < count; v++) {
			eye.place(shell.px[v], shell.py[v], shell.pz[v], at[v]);
			double side = 1 - Math.abs(ex * shell.nx[v] + ey * shell.ny[v] + ez * shell.nz[v]);
			rim[v] = 0.42 + 2.1 * side * side * side;
			part[v] = (shell.py[v] - low) / Math.max(0.01, high - low);
		}
		// Des alvéoles toujours lisibles, même sur un très gros vaisseau.
		double zoom = Math.max(1, 20 / eye.scale);
		boolean broken = view.phase == Phase.BROKEN;
		double flicker = view.phase == Phase.STARVED ? 0.35 + 0.35 * Math.abs(Math.sin(view.time * 9) * Math.sin(view.time * 5.3)) : 1;
		for (int i = 0; i < shell.size(); i++) {
			if (broken) {
				int hash = Mth.murmurHash3Mixer(i / 2 * 31 + 7);
				if ((hash & 255) > 70 || ((hash >> 8 & 255) + (int) (view.time * 60)) % 256 > 150) {
					continue;
				}
			}
			int side = shell.side[i], axis = ShieldShell.AXIS[side];
			double la = axis == 0 ? shell.z[i] : shell.x[i], lb = axis == 1 ? shell.z[i] : shell.y[i];
			int c = i * 4;
			film(at, rim, part, shell.corner[c], shell.corner[c + 1], shell.corner[c + 2], la, lb, la + 1, lb, la + 1, lb + 1, zoom, view, flicker);
			film(at, rim, part, shell.corner[c], shell.corner[c + 2], shell.corner[c + 3], la, lb, la + 1, lb + 1, la, lb + 1, zoom, view, flicker);
		}
	}

	private void film(double[][] at, double[] rim, double[] part, int a, int b, int c, double ua, double va, double ub, double vb, double uc, double vc,
		double zoom, View view, double flicker) {
		double[] pa = at[a], pb = at[b], pc = at[c];
		double area = (pb[0] - pa[0]) * (pc[1] - pa[1]) - (pc[0] - pa[0]) * (pb[1] - pa[1]);
		if (Math.abs(area) < 1.0E-4) {
			return;
		}
		int bright = mix(view.tint, 0xFFFFFF, 0.6);
		int y1 = (int) Math.min(CH - 1, Math.max(pa[1], Math.max(pb[1], pc[1]))), x1 = (int) Math.min(CW - 1, Math.max(pa[0], Math.max(pb[0], pc[0])));
		for (int y = (int) Math.max(0, Math.min(pa[1], Math.min(pb[1], pc[1]))); y <= y1; y++) {
			for (int x = (int) Math.max(0, Math.min(pa[0], Math.min(pb[0], pc[0]))); x <= x1; x++) {
				double sx = x + 0.5, sy = y + 0.5;
				double wb = ((sx - pa[0]) * (pc[1] - pa[1]) - (pc[0] - pa[0]) * (sy - pa[1])) / area;
				double wc = ((pb[0] - pa[0]) * (sy - pa[1]) - (sx - pa[0]) * (pb[1] - pa[1])) / area, wa = 1 - wb - wc;
				int here = y * CW + x;
				if (wa < 0 || wb < 0 || wc < 0 || wa * pa[2] + wb * pb[2] + wc * pc[2] < depth[here]) {
					continue;
				}
				int u = Math.floorMod((int) Math.floor((wa * ua + wb * ub + wc * uc) / zoom * 16), 64);
				int v = 63 - Math.floorMod((int) Math.floor((wa * va + wb * vb + wc * vc) / zoom * 16), 64);
				double edge = wa * rim[a] + wb * rim[b] + wc * rim[c], tall = wa * part[a] + wb * part[b] + wc * part[c];
				boolean full = view.phase == Phase.BROKEN || tall <= view.charge;
				double line = full && view.phase == Phase.CHARGING ? Math.max(0, 1 - (view.charge - tall) / 0.05) : 0;
				double light = (full ? 0.62 : 0.10) * flicker + 0.5 * line + 0.35 * view.flash;
				int now = mix(color[here], view.tint, Math.min(0.95, trame[v * 64 + u] / 255.0 * light * edge + 0.10 * line));
				if (view.cracks > 0 && full) {
					now = mix(now, bright, Math.min(0.95, trame[(view.cracks * 64 + v) * 64 + u] / 255.0 * 0.75 * flicker * Math.max(0.8, edge)));
				}
				color[here] = now;
			}
		}
	}

	private static int mix(int from, int to, double part) {
		int r = from >> 16 & 255, g = from >> 8 & 255, b = from & 255;
		return (int) (r + ((to >> 16 & 255) - r) * part) << 16 | (int) (g + ((to >> 8 & 255) - g) * part) << 8 | (int) (b + ((to & 255) - b) * part);
	}
}
