package fr.spacedeco.client.neon;

import com.mojang.blaze3d.platform.Transparency;
import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.BuildStage;
import fr.spacedeco.SpaceDeco;
import fr.spacedeco.neon.BigNeonBlock;
import fr.spacedeco.neon.Neon;
import fr.spacedeco.neon.NeonLinks;
import fr.spacedeco.neon.NeonMount;
import fr.spacedeco.neon.NeonShape;
import fr.spacedeco.neon.SignWords;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Un néon dans le monde. Chaque dessin n'est fait que la première fois qu'on le voit, puis partagé ; les néons automatiques regardent
 * leurs voisins seulement quand le jeu redessine le morceau de monde.
 */
public final class NeonModel implements BlockStateModel {
	/** Les textures : du blanc à teinter, la lueur de chaque forme à plat, et l'image de celles qui sont rondes ou en biais. */
	private record Look(Material.Baked plain, Material.Baked ramp, Map<NeonShape, Material.Baked> halos, Map<NeonShape, Material.Baked> pictures,
		Map<Paint, BakedQuad.MaterialInfo> paints) {
		/** Toutes les faces d'une même matière partagent leur fiche. */
		BakedQuad.MaterialInfo paint(Material.Baked material, Transparency transparency, int tint, int emission) {
			return paints.computeIfAbsent(new Paint(material, transparency, tint, emission),
				key -> BakedQuad.MaterialInfo.of(material, transparency, tint, emission == 0, emission));
		}
	}

	private record Paint(Material.Baked material, Transparency transparency, int tint, int emission) {
	}

	/** À quel point il est allumé : pas fini, abîmé, ou complet. */
	private enum Power {
		OFF(0), DIM(6), ON(15);

		final int emission;

		Power(int emission) {
			this.emission = emission;
		}

		static Power of(BlockState state) {
			return BuildStage.isComplete(state) ? ON : BuildStage.isOperational(state) ? DIM : OFF;
		}
	}

	/** La lueur est posée un cheveu au-dessus du mur. */
	private static final float LIFT = 0.2F;

	private final Neon neon;
	private final Look look;
	private final ShapeOrientation orientation;
	private final Direction[] sides;
	private final int column, row;
	private final Power power;
	/** De combien la lueur déborde de la case, là où le mur continue sans autre néon. */
	private static final int SPREAD = 16;
	/** Ce qui change le dessin autour d'un néon : raccords ou embouts, puis les côtés où la lueur déborde, le dos visible, et pas de mur. */
	private static final int FREE = 8, BACK = 1 << 12, BARE = 1 << 13;
	/** Dans la réserve de dessins : c'est la lueur, pas le tube. */
	private static final int LIGHT = 1 << 14;

	/**
	 * Les dessins déjà faits : le tube selon ses raccords, et la lueur à part selon la place autour, pour ne pas refaire l'un quand
	 * l'autre change. Rien tant qu'on n'a pas vu ce néon.
	 */
	private @Nullable Int2ObjectMap<BlockStateModelPart> made;
	/** Les côtés de cette case où un tube arrive au bord. */
	private final int open;
	/** Un grand néon n'a qu'une lueur, dessinée par sa case principale. */
	private final boolean glows;

	/** Une enseigne : ce qui l'entoure et ce qu'elle dit. */
	private record Written(int around, SignWords words) {
	}

	/** Les derniers dessins de cette case d'enseigne ; rien pour les autres néons. */
	private @Nullable Map<Written, BlockStateModelPart> written;
	private final boolean sign;
	/** La colonne de la case principale, celle qui retient le texte. */
	private final int keeper;

	private NeonModel(Neon neon, Look look, ShapeOrientation orientation, int column, int row, Power power, boolean main) {
		this.neon = neon;
		this.look = look;
		this.orientation = orientation;
		this.column = column;
		this.row = row;
		this.power = power;
		this.open = neon.shape().openSides(column, row) & (neon.shape().kind == NeonShape.Kind.OUTER ? 4 : 15);
		this.glows = main && power == Power.ON;
		this.sign = neon.shape().kind == NeonShape.Kind.SIGN;
		this.sides = NeonLinks.sides(orientation);
		this.keeper = sign && neon instanceof BigNeonBlock big ? big.spec().footprint().x(big.spec().footprint().mainPart()) : 0;
	}

	static void register() {
		CustomUnbakedBlockStateModel.register(Unbaked.ID, Unbaked.CODEC);
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
		collect(BACK | BARE, SignWords.NEW, output);
	}

	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
		Predicate<@Nullable Direction> cullTest) {
		int around = around(level, pos);
		SignWords words = words(level, pos);
		tube(around, words).emitQuads(emitter, cullTest);
		if (shines(around)) {
			light(around, words).emitQuads(emitter, cullTest);
		}
	}

	/** À bord d'un vaisseau : pareil, sous la forme d'un modèle ordinaire. */
	public BlockStateModel in(BlockAndTintGetter level, BlockPos pos) {
		List<BlockStateModelPart> parts = new ArrayList<>(2);
		collect(around(level, pos), words(level, pos), parts);
		return parts.size() == 1 ? new SingleVariant(parts.getFirst()) : new Aboard(parts, this);
	}

	/** Le tube et sa lueur, pour ce qui ne sait dessiner que des modèles ordinaires. */
	private record Aboard(List<BlockStateModelPart> parts, NeonModel neon) implements BlockStateModel {
		@Override
		public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
			output.addAll(parts);
		}

		@Override
		public Material.Baked particleMaterial() {
			return neon.particleMaterial();
		}

		@Override
		@BakedQuad.MaterialFlags
		public int materialFlags() {
			return neon.materialFlags();
		}
	}

	private void collect(int around, SignWords words, List<BlockStateModelPart> output) {
		output.add(tube(around, words));
		if (shines(around)) {
			output.add(light(around, words));
		}
	}

	/** Le texte d'une enseigne : dans la case principale au sol, envoyé à part pour un vaisseau. */
	private SignWords words(BlockAndTintGetter level, BlockPos pos) {
		if (!sign || level == BlockAndTintGetter.EMPTY) {
			return SignWords.NEW;
		}
		BlockPos main = pos.relative(sides[0], keeper - column);
		return level instanceof ShipSigns ship ? ship.spacedeco$sign(main) : level.getBlockEntityRenderData(main) instanceof SignWords words ? words : SignWords.NEW;
	}

	/** Tout ce que le dessin doit savoir de l'entourage, en un nombre. */
	private int around(BlockAndTintGetter level, BlockPos pos) {
		if (level == BlockAndTintGetter.EMPTY) {
			return BACK | BARE;
		}
		Direction base = orientation.base(), up = base.getOpposite();
		int around = neon.shape().auto() ? NeonLinks.of(level, pos, base, sides, neon.mount()) : NeonLinks.loose(level, pos, base, sides, neon.mount(), open);
		BlockPos behind = pos.relative(base);
		BlockState wall = level.getBlockState(behind);
		if (!wall.isSolidRender()) {
			around |= BACK;
		}
		if (!glows) {
			return around;
		}
		if (!wall.isFaceSturdy(level, behind, up)) {
			return around | BARE;
		}
		NeonShape shape = neon.shape();
		for (int side = 0; side < 4; side++) {
			// Un grand néon regarde tout le long du côté.
			boolean flat = side % 2 == 0, free = true;
			for (int i = 0; i < (flat ? shape.h : shape.w) && free; i++) {
				int u = side == 0 ? shape.w : side == 2 ? -1 : i, v = side == 1 ? shape.h : side == 3 ? -1 : i;
				free = free(level, pos.relative(sides[0], u - column).relative(sides[1], v - row), base);
			}
			around |= free ? 1 << FREE + side : 0;
		}
		return around;
	}

	/** Le mur continue-t-il ici, sans rien dessus qui aurait sa propre lueur ? */
	private static boolean free(BlockAndTintGetter level, BlockPos pos, Direction base) {
		BlockState there = level.getBlockState(pos);
		if (there.isSolidRender() || there.getBlock() instanceof Neon && FootprintBlock.orientation(there).base() == base) {
			return false;
		}
		BlockPos wall = pos.relative(base);
		return level.getBlockState(wall).isFaceSturdy(level, wall, base.getOpposite());
	}

	private boolean shines(int around) {
		return glows && (around & BARE) == 0;
	}

	/** Le tube, son rail et ses pattes : ils ne dépendent que des raccords et du dos. */
	private BlockStateModelPart tube(int around, SignWords words) {
		return keep(around & (255 | BACK), words);
	}

	/** La lueur sur le mur : elle ne dépend que de sa forme et de la place autour. */
	private BlockStateModelPart light(int around, SignWords words) {
		return keep((neon.shape().auto() ? around & 255 : 0) | around & 15 << FREE | LIGHT, words);
	}

	/** Un dessin déjà fait, sinon on le fait maintenant. Plusieurs fils dessinent le monde en même temps. */
	private synchronized BlockStateModelPart keep(int key, SignWords words) {
		if (!sign) {
			if (made == null) {
				made = new Int2ObjectOpenHashMap<>(4);
			}
			BlockStateModelPart part = made.get(key);
			if (part == null) {
				part = make(key, words);
				made.put(key, part);
			}
			return part;
		}
		if (written == null) {
			written = new LinkedHashMap<>(4, 0.75F, true) {
				@Override
				protected boolean removeEldestEntry(Map.Entry<Written, BlockStateModelPart> eldest) {
					return size() > 32;
				}
			};
		}
		Written now = new Written(key, words);
		BlockStateModelPart part = written.get(now);
		if (part == null) {
			part = make(key, words);
			written.put(now, part);
		}
		return part;
	}

	@Override
	public Material.Baked particleMaterial() {
		return look.plain;
	}

	@Override
	@BakedQuad.MaterialFlags
	public int materialFlags() {
		return glows ? BakedQuad.FLAG_TRANSLUCENT : 0;
	}

	private BlockStateModelPart make(int key, SignWords words) {
		NeonShape shape = neon.shape();
		QuadCollection.Builder quads = new QuadCollection.Builder();
		if ((key & LIGHT) != 0) {
			if (sign) {
				shine(SignLayout.of(words, shape.w), key >> FREE & 15, quads);
			} else {
				shine(key & 255, key >> FREE & 15, quads);
			}
			return new SimpleModelWrapper(quads.build(), false, look.plain);
		}
		boolean back = (key & BACK) != 0;
		int links = key & 255;
		List<NeonMesh.Face> faces = sign ? NeonMesh.written(SignLayout.of(words, shape.w), neon.mount(), column, back)
			: shape.auto() ? NeonMesh.joined(links, shape.round, neon.mount(), back) : NeonMesh.of(shape, neon.mount(), column, row, links, back);
		for (NeonMesh.Face face : faces) {
			boolean picture = face.picture() != null;
			quads.addUnculledFace(quad(face.at(), picture ? face.uv() : FULL, face.toward(), picture ? look.pictures.get(face.picture()) : look.plain,
				picture ? Transparency.TRANSPARENT : Transparency.NONE, face.matter(), face.matter() <= NeonMesh.CORE ? power.emission : 0));
		}
		return new SimpleModelWrapper(quads.build(), false, look.plain);
	}

	private static final float[] FULL = {0, 0, 1, 0, 1, 1, 0, 1};

	/** La lueur d'un néon ordinaire : une image sur le mur, et une autre là où le tube monte sur le mur d'en face. */
	private void shine(int links, int free, QuadCollection.Builder quads) {
		NeonShape shape = neon.shape();
		NeonLinks.Joint joint = shape.auto() ? NeonLinks.joint(links, shape.round)
			: new NeonLinks.Joint(shape.kind == NeonShape.Kind.FLAT ? shape : shape.kind == NeonShape.Kind.PLUG ? NeonShape.END : NeonShape.LINE, 0);
		quads.addUnculledFace(halo(joint, free));
		for (int side = 0; side < 4; side++) {
			if (shape.kind == NeonShape.Kind.INNER ? side == 0 : shape.auto() && NeonLinks.side(links, side) == NeonLinks.INNER) {
				quads.addUnculledFace(wallHalo(side));
			}
		}
	}

	/** De combien la lueur d'une enseigne peut s'écarter de la vraie dans un grand carré. */
	private static final float CLOSE = 0.045F;

	/** La lueur d'une enseigne : des rectangles aussi grands que possible, tant que la lumière y change régulièrement. */
	private void shine(SignLayout layout, int free, QuadCollection.Builder quads) {
		int cell = SignLayout.CELL, spill = SignLayout.SPILL;
		int i0 = (free & 4) != 0 ? -spill : 0, j0 = (free & 8) != 0 ? -spill : 0;
		int i1 = neon.shape().w * NeonShape.P / cell + ((free & 1) != 0 ? spill : 0), j1 = NeonShape.P / cell + ((free & 2) != 0 ? spill : 0);
		boolean[] done = new boolean[(i1 - i0) * (j1 - j0)];
		for (int j = j0; j < j1; j++) {
			for (int i = i0; i < i1; i++) {
				if (done[(j - j0) * (i1 - i0) + i - i0]) {
					continue;
				}
				int wide = 1, high = 1;
				boolean wider = true, higher = true;
				while (wider || higher) {
					wider = wider && i + wide < i1 && clear(done, i + wide, j, i + wide + 1, j + high, i0, j0, i1) && even(layout, i, j, i + wide + 1, j + high);
					wide += wider ? 1 : 0;
					higher = higher && j + high < j1 && clear(done, i, j + high, i + wide, j + high + 1, i0, j0, i1) && even(layout, i, j, i + wide, j + high + 1);
					high += higher ? 1 : 0;
				}
				for (int y = j; y < j + high; y++) {
					java.util.Arrays.fill(done, (y - j0) * (i1 - i0) + i - i0, (y - j0) * (i1 - i0) + i + wide - i0, true);
				}
				float[] light = {layout.glow(i, j), layout.glow(i + wide, j), layout.glow(i + wide, j + high), layout.glow(i, j + high)};
				if (Math.max(Math.max(light[0], light[1]), Math.max(light[2], light[3])) * strength() > UNSEEN) {
					quads.addUnculledFace(shine(i * cell - column * NeonShape.P, j * cell, wide * cell, high * cell, light));
				}
			}
		}
	}

	private static boolean clear(boolean[] done, int i, int j, int iEnd, int jEnd, int i0, int j0, int i1) {
		for (int y = j; y < jEnd; y++) {
			for (int x = i; x < iEnd; x++) {
				if (done[(y - j0) * (i1 - i0) + x - i0]) {
					return false;
				}
			}
		}
		return true;
	}

	/** La lumière dans ce rectangle est-elle celle qu'on obtient à partir de ses quatre coins ? */
	private boolean even(SignLayout layout, int i0, int j0, int i1, int j1) {
		float a = layout.glow(i0, j0), b = layout.glow(i1, j0), c = layout.glow(i1, j1), d = layout.glow(i0, j1);
		if (Math.min(Math.min(a, b), Math.min(c, d)) * strength() < FAINT) {
			// Au bord de la lueur, l'image est faite de pixels espacés : étirés, ils feraient des traînées.
			return false;
		}
		for (int j = j0; j <= j1; j++) {
			float y = (j - j0) / (float) (j1 - j0);
			for (int i = i0; i <= i1; i++) {
				float x = (i - i0) / (float) (i1 - i0);
				// Comme le jeu : deux triangles, coupés entre les coins qui se ressemblent.
				float light = Math.abs(a - c) > Math.abs(b - d) ? x + y < 1 ? a + (b - a) * x + (d - a) * y : c + (d - c) * (1 - x) + (b - c) * (1 - y)
					: x > y ? a + (b - a) * x + (c - b) * y : a + (d - a) * y + (c - d) * x;
				if (Math.abs(layout.glow(i, j) - light) > CLOSE) {
					return false;
				}
			}
		}
		return true;
	}

	/** Un carré de lueur : l'image va du noir au plus fort, chaque coin y prend sa force. Dans l'autre sens, la trame des bords. */
	private BakedQuad shine(int u, int v, int wide, int high, float[] light) {
		float[] at = new float[12], uv = new float[8];
		float across = Math.abs(light[1] + light[2] - light[0] - light[3]), along = Math.abs(light[3] + light[2] - light[0] - light[1]);
		// Le carré est dessiné en deux triangles : coupé entre les deux coins qui se ressemblent le plus, la coupe ne se voit pas.
		int first = Math.abs(light[0] - light[2]) > Math.abs(light[1] - light[3]) ? 1 : 0;
		for (int n = 0; n < 4; n++) {
			int i = n + first & 3;
			boolean right = i == 1 || i == 2, top = i >= 2;
			at[n * 3] = right ? u + wide : u;
			at[n * 3 + 1] = top ? v + high : v;
			at[n * 3 + 2] = LIFT;
			float alpha = light[i] * strength();
			uv[n * 2] = (alpha < FAINT ? 0.5F + alpha / FAINT * 7.5F : 8 + (alpha - FAINT) / (STRONG - FAINT) * 55.5F) / 64;
			uv[n * 2 + 1] = 0.25F + ((along > across ? right : top) ? 0.5F : 0);
		}
		return quad(at, uv, Direction.UP, look.ramp, Transparency.TRANSLUCENT, NeonMesh.GLOW, 15);
	}

	/** Les deux bouts de l'image de lueur ; le jeu efface tout ce qui est plus faible que le premier. */
	private static final float FAINT = 0.108F, STRONG = 0.62F;
	/** En dessous, l'image de lueur est vide : rien à dessiner. */
	private static final float UNSEEN = FAINT * 0.45F;

	private float strength() {
		return neon.mount() == NeonMount.SPACED ? 0.6F : 0.5F;
	}

	/** La lueur sur le mur ; elle déborde des côtés {@code free}. */
	private BakedQuad halo(NeonLinks.Joint joint, int free) {
		NeonShape shape = joint.shape();
		int p = NeonShape.P, w = shape.w * p, h = shape.h * p;
		int u0 = (free & 4) != 0 ? -SPREAD : 0, v0 = (free & 8) != 0 ? -SPREAD : 0, u1 = w + ((free & 1) != 0 ? SPREAD : 0), v1 = h + ((free & 2) != 0 ? SPREAD : 0);
		float[] at = {u0, v0, LIFT, u1, v0, LIFT, u1, v1, LIFT, u0, v1, LIFT}, uv = new float[8];
		for (int i = 0; i < 4; i++) {
			float u = at[i * 3], v = at[i * 3 + 1];
			// Le dessin est tourné : on lit l'image dans l'autre sens.
			for (int turn = 0; turn < joint.turns(); turn++) {
				float t = u;
				u = v;
				v = w - t;
			}
			uv[i * 2] = (u + SPREAD) / (w + 2 * SPREAD);
			uv[i * 2 + 1] = 1 - (v + SPREAD) / (h + 2 * SPREAD);
			at[i * 3] -= column * p;
			at[i * 3 + 1] -= row * p;
		}
		return quad(at, uv, Direction.UP, look.halos.get(shape), Transparency.TRANSLUCENT, NeonMesh.GLOW, 15);
	}

	/** La lueur sur le mur d'en face, là où le tube monte. */
	private BakedQuad wallHalo(int side) {
		int p = NeonShape.P;
		float near = side == 0 || side == 1 ? p - LIFT : LIFT;
		float[] at = side % 2 == 0 ? new float[] {near, 0, 0, near, 0, p, near, p, p, near, p, 0} : new float[] {0, near, 0, 0, near, p, p, near, p, p, near, 0};
		return quad(at, new float[] {0.25F, 0.75F, 0.75F, 0.75F, 0.75F, 0.25F, 0.25F, 0.25F}, Neon.SIDES[side].getOpposite(), look.halos.get(NeonShape.LINE), Transparency.TRANSLUCENT, NeonMesh.GLOW, 15);
	}

	/** Quatre coins (u, v, n) en pixels, tournés dans le monde, dans le bon sens pour être vus du côté de {@code normal}. */
	private BakedQuad quad(float[] at, float[] uv, Direction normal, Material.Baked material, Transparency transparency, int tint, int emission) {
		Vector3fc[] turned = new Vector3fc[4];
		long[] packed = new long[4];
		Vector3d point = new Vector3d();
		for (int i = 0; i < 4; i++) {
			orientation.rotation().transform(at[i * 3] / NeonShape.P - 0.5, at[i * 3 + 2] / NeonShape.P - 0.5, 0.5 - at[i * 3 + 1] / NeonShape.P, point);
			turned[i] = new Vector3f((float) point.x + 0.5F, (float) point.y + 0.5F, (float) point.z + 0.5F);
			packed[i] = UVPair.pack(material.sprite().getU(uv[i * 2]), material.sprite().getV(uv[i * 2 + 1]));
		}
		Direction facing = orientation.rotation().apply(normal);
		Vector3f across = new Vector3f(turned[1]).sub(turned[0]).cross(new Vector3f(turned[2]).sub(turned[1]));
		int a = across.dot(facing.getStepX(), facing.getStepY(), facing.getStepZ()) < 0 ? 3 : 1, c = 4 - a;
		return new BakedQuad(turned[0], turned[a], turned[2], turned[c], packed[0], packed[a], packed[2], packed[c], facing,
			look.paint(material, transparency, tint, emission));
	}

	/** Une ligne par bloc dans son fichier d'états : tout le reste se déduit de l'état. */
	private static final class Unbaked implements CustomUnbakedBlockStateModel, BlockStateModel.UnbakedRoot {
		static final Identifier ID = SpaceDeco.id("neon");
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(Unbaked::new);

		private record Key(ShapeOrientation orientation, int column, int row, Power power, boolean main) {
		}

		private record LooksKey(String mount) implements ModelBaker.SharedOperationKey<Look> {
			@Override
			public Look compute(ModelBaker baker) {
				Map<NeonShape, Material.Baked> halos = new EnumMap<>(NeonShape.class), pictures = new EnumMap<>(NeonShape.class);
				for (NeonShape shape : NeonShape.values()) {
					if (shape.kind == NeonShape.Kind.FLAT) {
						halos.put(shape, material(baker, "halo_" + mount + "_" + shape.getSerializedName()));
					}
				}
				for (NeonShape shape : NeonMesh.PICTURED) {
					pictures.put(shape, material(baker, "tube_" + shape.getSerializedName()));
				}
				return new Look(material(baker, "plain"), material(baker, "ramp"), halos, pictures, new ConcurrentHashMap<>());
			}
		}

		private final Map<Object, BlockStateModel> made = new ConcurrentHashMap<>();

		@Override
		public MapCodec<Unbaked> codec() {
			return CODEC;
		}

		@Override
		public void resolveDependencies(Resolver resolver) {
			// Les squelettes de SpaceCraft, qu'on ne copie pas : on les cite.
			for (int mask = 1; mask < 64; mask++) {
				resolver.markDependency(cage(mask));
			}
		}

		private static Identifier cage(int mask) {
			return Identifier.fromNamespaceAndPath("spacecraft", "block/construction_frame_cage_" + mask);
		}

		@Override
		public BlockStateModel.UnbakedRoot asRoot() {
			return this;
		}

		@Override
		public BlockStateModel bake(ModelBaker baker) {
			throw new UnsupportedOperationException("un néon se dessine selon son état");
		}

		@Override
		public BlockStateModel bake(BlockState state, ModelBaker baker) {
			if (!(state.getBlock() instanceof Neon neon)) {
				return new SingleVariant(baker.missingBlockModelPart());
			}
			ShapeOrientation orientation = FootprintBlock.orientation(state);
			if (BuildStage.of(state) == BuildStage.FRAME) {
				int mask = neon instanceof BigNeonBlock big ? big.spec().footprint().cageMask(orientation, big.part(state)) : 63;
				return made.computeIfAbsent(mask, key -> new SingleVariant(SimpleModelWrapper.bake(baker, cage(mask), BlockModelRotation.IDENTITY)));
			}
			Look look = baker.compute(new LooksKey(neon.mount().id()));
			return made.computeIfAbsent(new Key(orientation, neon.column(state), neon.row(state), Power.of(state), !(neon instanceof BigNeonBlock big) || big.isMain(state)),
				key -> new NeonModel(neon, look, orientation, ((Key) key).column, ((Key) key).row, ((Key) key).power, ((Key) key).main));
		}

		private static Material.Baked material(ModelBaker baker, String name) {
			return baker.materials().get(new Material(SpaceDeco.id("block/neon/" + name)), () -> "spacedeco:neon");
		}

		/** Deux états qui se ressemblent n'obligent pas à refaire le morceau de monde. */
		@Override
		public Object visualEqualityGroup(BlockState state) {
			Neon neon = (Neon) state.getBlock();
			return List.of(this, BuildStage.of(state), FootprintBlock.orientation(state), neon.column(state), neon.row(state));
		}
	}
}
