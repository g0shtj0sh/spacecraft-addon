package fr.spacecraftsuit.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.spacecraftsuit.Finish;
import fr.spacecraftsuit.SpaceCraftSuit;
import fr.spacecraftsuit.SuitLook;
import fr.spacecraftsuit.SuitSlot;
import fr.spacecraftsuit.client.model.Material;
import fr.spacecraftsuit.client.model.PieceModel;
import fr.spacecraftsuit.client.model.Quad;
import fr.spacecraftsuit.client.model.SuitModels;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Petite image d'une pièce ou d'une tenue, dessinée par le processeur dans une texture et gardée tant que rien ne change.
 * Minecraft ne sait afficher qu'un seul aperçu 3D de chaque sorte à la fois dans un menu : pas assez pour une grille de vignettes.
 */
public final class Thumbnail {
	/** Ce que montre une vignette. Deux sujets égaux donnent la même image. */
	public sealed interface Subject {
	}

	/** Un modèle précis, peint comme la tenue. Pour un accessoire, choice est son numéro. */
	public record Piece(SuitLook look, SuitSlot slot, int choice) implements Subject {
		public Piece {
			// On ne garde que ce qui se voit : inutile de redessiner un casque quand les bottes changent de couleur.
			SuitLook kept = SuitLook.DEFAULT.withPiece(slot, look.piece(slot).withChoice(0)).withLights(look.lights());
			look = slot == SuitSlot.HELMET ? kept.withVisor(look.visor()) : kept;
		}
	}

	public record Outfit(SuitLook look) implements Subject {
	}

	private record Face(Vector3f[] corners, Quad quad, SuitRender.Paint paint, float light) {
	}

	private static final Map<String, Thumbnail> ALL = new HashMap<>();
	private static final int WIDTH = 96;
	private static final long FRAME_BUDGET = 4_000_000L;
	private static long spent;

	private final Identifier id;
	private final int height;
	private final DynamicTexture texture;
	private final float[] depth;
	private @Nullable Subject drawn;

	private Thumbnail(String name, int height) {
		this.id = SpaceCraftSuit.id("dynamic/thumbnail_" + name);
		this.height = height;
		this.texture = new DynamicTexture(() -> "SpaceCraft Suit " + name, WIDTH, height, true);
		this.depth = new float[WIDTH * height];
		Minecraft.getInstance().getTextureManager().register(id, texture);
	}

	/** À appeler une fois par image de jeu : remet le temps de dessin à zéro. */
	public static void newFrame() {
		spent = 0L;
	}

	/**
	 * L'image à jour pour cet emplacement du menu.
	 * Pendant un glissement sur la palette, les vignettes en retard attendent l'image suivante plutôt que de ralentir le jeu.
	 */
	public static Identifier get(String place, Subject subject, int widthRatio, int heightRatio) {
		Thumbnail thumbnail = ALL.computeIfAbsent(place, name -> new Thumbnail(name, WIDTH * heightRatio / widthRatio));
		if (!subject.equals(thumbnail.drawn) && (thumbnail.drawn == null || spent < FRAME_BUDGET)) {
			long start = System.nanoTime();
			thumbnail.draw(subject);
			thumbnail.drawn = subject;
			spent += System.nanoTime() - start;
		}
		return thumbnail.id;
	}

	private void draw(Subject subject) {
		List<Face> faces = new ArrayList<>();
		switch (subject) {
			case Piece piece -> addPiece(piece, faces);
			case Outfit outfit -> addOutfit(outfit.look, faces);
		}
		NativeImage image = texture.getPixels();
		image.fillRect(0, 0, WIDTH, height, 0);
		Arrays.fill(depth, Float.MAX_VALUE);
		fit(faces);
		for (Face face : faces) {
			if (!isGlass(face)) {
				fill(face, image);
			}
		}
		for (Face face : faces) {
			if (isGlass(face)) {
				fill(face, image);
			}
		}
		texture.upload();
	}

	private static boolean isGlass(Face face) {
		return face.quad.material() == Material.GLASS;
	}

	private static void addPiece(Piece piece, List<Face> faces) {
		SuitSlot slot = piece.slot;
		float yaw = switch (slot) {
			case BACKPACK -> 212.0F;
			case LEFT_ARM, LEFT_LEG, LEFT_BOOT -> -32.0F;
			case ACCESSORY -> switch (piece.choice) {
				case 5, 11, 12 -> -48.0F;
				case 6 -> 12.0F;
				default -> 32.0F;
			};
			default -> 32.0F;
		};
		PieceModel model = SuitModels.get(slot, slot == SuitSlot.ACCESSORY ? piece.choice : slot.modelOf(piece.choice));
		SuitRender.Paint paint = SuitRender.paint(SuitRender.State.still(piece.look), slot);
		PoseStack pose = view(yaw, 20.0F);
		add(model.fixed(), pose, paint, faces);
		add(model.moving(), pose, paint, faces);
		add(model.nano(), pose, paint, faces);
	}

	private static void addOutfit(SuitLook look, List<Face> faces) {
		SuitRender.State state = SuitRender.State.still(look);
		SuitBones bones = SuitBones.STANDING;
		PoseStack pose = view(24.0F, 8.0F);
		for (SuitSlot slot : SuitSlot.ALL) {
			int index = slot.modelOf(look.piece(slot).choice());
			if (slot != SuitSlot.ACCESSORY && index >= 0) {
				PieceModel model = SuitModels.get(slot, index);
				SuitRender.Paint paint = SuitRender.paint(state, slot);
				addOn(bones.of(slot), model.fixed(), pose, paint, faces);
				addOn(bones.of(slot), model.moving(), pose, paint, faces);
				addOn(bones.of(slot), model.nano(), pose, paint, faces);
			}
		}
		SuitRender.Paint paint = SuitRender.paint(state, SuitSlot.ACCESSORY);
		for (int i = 0; i < SuitSlot.ACCESSORY.models(); i++) {
			if (look.wears(i)) {
				addOn(bones.ofAccessory(i), SuitModels.get(SuitSlot.ACCESSORY, i).fixed(), pose, paint, faces);
			}
		}
		addOn(bones.head(), SuitModels.mannequin(0).fixed(), pose, paint, faces);
	}

	private static void addOn(ModelPart bone, List<Quad> quads, PoseStack pose, SuitRender.Paint paint, List<Face> faces) {
		pose.pushPose();
		bone.translateAndRotate(pose);
		add(quads, pose, paint, faces);
		pose.popPose();
	}

	/** Regard légèrement plongeant ; à 0°, on voit la pièce de face. */
	private static PoseStack view(float yaw, float pitch) {
		float cy = Mth.cos(yaw * Mth.DEG_TO_RAD);
		float sy = Mth.sin(yaw * Mth.DEG_TO_RAD);
		float cp = Mth.cos(pitch * Mth.DEG_TO_RAD);
		float sp = Mth.sin(pitch * Mth.DEG_TO_RAD);
		PoseStack pose = new PoseStack();
		// JOML remplit colonne par colonne.
		pose.mulPose(new Matrix4f(
			cy, -sp * sy, cp * sy, 0,
			0, cp, sp, 0,
			-sy, -sp * cy, cp * cy, 0,
			0, 0, 0, 1));
		return pose;
	}

	private static void add(List<Quad> quads, PoseStack pose, SuitRender.Paint paint, List<Face> faces) {
		Matrix4f matrix = pose.last().pose();
		for (Quad quad : quads) {
			Vector3f normal = matrix.transformDirection(new Vector3f(quad.normal())).normalize();
			if (normal.z >= 0.0F) {
				continue;
			}
			Vector3f[] corners = new Vector3f[4];
			for (int i = 0; i < 4; i++) {
				corners[i] = matrix.transformPosition(new Vector3f(quad.corners()[i]).div(16.0F));
			}
			float light = SuitRender.shines(quad) ? 1.0F : 0.62F + 0.38F * Math.max(0.0F, -normal.y * 0.7F - normal.z * 0.6F - normal.x * 0.3F);
			faces.add(new Face(corners, quad, paint, Math.min(light, 1.0F)));
		}
	}

	/** Centre le tout et l'agrandit au maximum. */
	private void fit(List<Face> faces) {
		float x0 = Float.MAX_VALUE;
		float y0 = Float.MAX_VALUE;
		float x1 = -Float.MAX_VALUE;
		float y1 = -Float.MAX_VALUE;
		for (Face face : faces) {
			for (Vector3f p : face.corners) {
				x0 = Math.min(x0, p.x);
				x1 = Math.max(x1, p.x);
				y0 = Math.min(y0, p.y);
				y1 = Math.max(y1, p.y);
			}
		}
		float scale = 0.90F * Math.min(WIDTH / (x1 - x0), height / (y1 - y0));
		for (Face face : faces) {
			for (Vector3f p : face.corners) {
				p.x = (p.x - (x0 + x1) / 2.0F) * scale + WIDTH / 2.0F;
				p.y = (p.y - (y0 + y1) / 2.0F) * scale + height / 2.0F;
			}
		}
	}

	/** Chaque face est un parallélogramme : la position dans l'image donne directement celle dans la texture. */
	private void fill(Face face, NativeImage image) {
		Vector3f o = face.corners[0];
		float ax = face.corners[1].x - o.x;
		float ay = face.corners[1].y - o.y;
		float bx = face.corners[3].x - o.x;
		float by = face.corners[3].y - o.y;
		float area = ax * by - ay * bx;
		if (Math.abs(area) < 0.01F) {
			return;
		}
		int x0 = WIDTH;
		int y0 = height;
		int x1 = 0;
		int y1 = 0;
		for (Vector3f p : face.corners) {
			x0 = Math.min(x0, Mth.floor(p.x));
			x1 = Math.max(x1, Mth.ceil(p.x));
			y0 = Math.min(y0, Mth.floor(p.y));
			y1 = Math.max(y1, Mth.ceil(p.y));
		}
		Quad quad = face.quad;
		boolean glass = isGlass(face);
		NativeImage skin = SuitModels.pixels(glass ? Finish.MATTE : face.paint.piece().finish());
		int color = face.paint.of(quad.material());
		for (int y = Math.max(0, y0); y < Math.min(height, y1); y++) {
			for (int x = Math.max(0, x0); x < Math.min(WIDTH, x1); x++) {
				float px = x + 0.5F - o.x;
				float py = y + 0.5F - o.y;
				float s = (px * by - py * bx) / area;
				float t = (ax * py - ay * px) / area;
				if (s < 0.0F || s > 1.0F || t < 0.0F || t > 1.0F) {
					continue;
				}
				float z = o.z + s * (face.corners[1].z - o.z) + t * (face.corners[3].z - o.z);
				int i = y * WIDTH + x;
				if (z >= depth[i]) {
					continue;
				}
				float u = quad.us()[0] + s * (quad.us()[1] - quad.us()[0]) + t * (quad.us()[3] - quad.us()[0]);
				float v = quad.vs()[0] + s * (quad.vs()[1] - quad.vs()[0]) + t * (quad.vs()[3] - quad.vs()[0]);
				int tx = Math.min(skin.getWidth() - 1, (int) (u * skin.getWidth()));
				int ty = Math.min(skin.getHeight() - 1, (int) (v * skin.getHeight()));
				float shade = (skin.getPixel(tx, ty) & 255) / 255.0F * face.light;
				int pixel = ARGB.color(255, (int) (ARGB.red(color) * shade), (int) (ARGB.green(color) * shade), (int) (ARGB.blue(color) * shade));
				float alpha = ARGB.alpha(color) / 255.0F;
				if (glass && alpha < 1.0F) {
					int behind = image.getPixel(x, y);
					pixel = behind == 0 ? ARGB.color(ARGB.alpha(color), pixel) : ARGB.srgbLerp(alpha, behind, pixel);
				} else {
					depth[i] = z;
				}
				image.setPixel(x, y, pixel);
			}
		}
	}
}
