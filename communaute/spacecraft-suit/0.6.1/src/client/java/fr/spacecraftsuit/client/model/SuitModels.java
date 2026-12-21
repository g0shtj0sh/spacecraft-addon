package fr.spacecraftsuit.client.model;

import static fr.spacecraftsuit.client.model.Material.DETAIL;
import static fr.spacecraftsuit.client.model.Material.FABRIC;
import static fr.spacecraftsuit.client.model.Material.GLASS;
import static fr.spacecraftsuit.client.model.Material.GLOW;
import static fr.spacecraftsuit.client.model.Material.MAIN;
import static fr.spacecraftsuit.client.model.Material.METAL;

import com.mojang.blaze3d.platform.NativeImage;
import fr.spacecraftsuit.Finish;
import fr.spacecraftsuit.SpaceCraftSuit;
import fr.spacecraftsuit.SuitLook;
import fr.spacecraftsuit.SuitSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Tous les modèles du scaphandre. Bras, jambes et bottes sont décrits pour le côté droit ; le gauche est son miroir.
 * Les modèles 0.3 sont dans SuitSeries.
 * Pour ajouter un modèle : un « case » de plus ici, +1 dans SuitSlot et son nom dans les fichiers de langue.
 */
public final class SuitModels {
	private static final Identifier[] TEXTURES = new Identifier[Finish.ALL.length];
	private static final NativeImage[] PIXELS = new NativeImage[Finish.ALL.length];
	/** Profondeur des plaques de marquage : une par torse devant, une par choix de module dorsal derrière. */
	private static final float[] CHEST_DEPTH = {
		-3.0F, -3.4F, -3.4F, -3.8F,
		-3.0F, -3.3F, -3.0F, -3.3F, -2.8F, -3.3F, -3.7F, -3.2F};
	private static final float[] CHEST_TOP = {
		6.8F, 6.9F, 7.3F, 8.0F,
		7.1F, 7.3F, 6.6F, 6.8F, 7.0F, 6.5F, 7.2F, 6.7F};
	/** Devant la bandoulière, qui descend jusque-là. */
	private static final float CHEST_DEPTH_OVER_BANDOLIER = -5.15F;
	private static final int BANDOLIER = 6;
	private static final float[] BACK_DEPTH = {
		2.95F, 6.15F, 6.45F, 6.0F, 6.55F,
		6.2F, 6.75F, 7.6F, 6.5F, 4.95F, 6.85F, 6.95F, 3.55F};
	private static final float[] BACK_TOP = {
		2.0F, 5.5F, 4.1F, 2.2F, 2.6F,
		1.3F, 2.2F, 8.0F, 4.3F, 5.2F, 5.0F, 5.4F, 4.0F};
	/** La cape bouge : son marquage doit bouger avec elle. */
	public static final int CAPE_CHOICE = 12;
	private static PieceModel[][] models;
	private static PieceModel[] chestPlates;
	private static PieceModel[] backPlates;
	private static PieceModel[] mannequin;

	private SuitModels() {
	}

	public static PieceModel get(SuitSlot slot, int model) {
		prepare();
		return models[slot.ordinal()][model];
	}

	private static void prepare() {
		if (models == null) {
			build();
		}
	}

	public static Identifier texture(Finish finish) {
		prepare();
		return TEXTURES[finish.ordinal()];
	}

	public static NativeImage pixels(Finish finish) {
		prepare();
		return PIXELS[finish.ordinal()];
	}

	public static PieceModel chestPlate(int torso, boolean overBandolier) {
		prepare();
		return chestPlates[overBandolier ? torso + CHEST_DEPTH.length : torso];
	}

	public static PieceModel backPlate(int backpackChoice) {
		prepare();
		return backPlates[backpackChoice];
	}

	public static float chestDepth(int torso, boolean overBandolier) {
		return overBandolier ? CHEST_DEPTH_OVER_BANDOLIER : CHEST_DEPTH[torso];
	}

	public static float chestTop(int torso) {
		return CHEST_TOP[torso];
	}

	public static boolean wearsBandolier(SuitLook look) {
		return look.wears(BANDOLIER);
	}

	public static float backDepth(int backpackChoice) {
		return BACK_DEPTH[backpackChoice];
	}

	public static float backTop(int backpackChoice) {
		return BACK_TOP[backpackChoice];
	}

	/** Forme sombre qui remplit un scaphandre sans personne dedans : tête, corps, bras, jambe. */
	public static PieceModel mannequin(int part) {
		prepare();
		return mannequin[part];
	}

	private static void build() {
		long start = System.nanoTime();
		SuitAtlas atlas = new SuitAtlas();
		PieceModel[][] built = new PieceModel[SuitSlot.ALL.length][];
		for (SuitSlot slot : SuitSlot.ALL) {
			boolean mirrored = slot == SuitSlot.LEFT_ARM || slot == SuitSlot.LEFT_LEG || slot == SuitSlot.LEFT_BOOT;
			built[slot.ordinal()] = new PieceModel[slot.models()];
			for (int model = 0; model < slot.models(); model++) {
				PieceBuilder b = new PieceBuilder(atlas, mirrored);
				switch (slot) {
					case HELMET -> helmet(b, model);
					case TORSO -> torso(b, model);
					case RIGHT_ARM, LEFT_ARM -> arm(b, model);
					case RIGHT_LEG, LEFT_LEG -> leg(b, model);
					case RIGHT_BOOT, LEFT_BOOT -> boot(b, model);
					case BACKPACK -> backpack(b, model);
					case ACCESSORY -> accessory(b, model);
				}
				built[slot.ordinal()][model] = b.build();
			}
		}
		chestPlates = new PieceModel[CHEST_DEPTH.length * 2];
		for (int i = 0; i < chestPlates.length; i++) {
			int torso = i % CHEST_DEPTH.length;
			float depth = chestDepth(torso, i >= CHEST_DEPTH.length);
			chestPlates[i] = new PieceBuilder(atlas, false).box(FABRIC, -3.3F, CHEST_TOP[torso], depth, 6.6F, 2.2F, 0.9F).build();
		}
		backPlates = new PieceModel[BACK_DEPTH.length];
		for (int i = 0; i < backPlates.length; i++) {
			backPlates[i] = new PieceBuilder(atlas, false).box(FABRIC, -3.4F, BACK_TOP[i], BACK_DEPTH[i] - 0.8F, 6.8F, 2.4F, 0.8F).build();
		}
		mannequin = new PieceModel[]{
			new PieceBuilder(atlas, false).box(FABRIC, -4, -8, -4, 8, 8, 8).build(),
			new PieceBuilder(atlas, false).box(FABRIC, -4, 0, -2, 8, 12, 4).build(),
			new PieceBuilder(atlas, false).box(FABRIC, -2, -2, -2, 3, 12, 4).build(),
			new PieceBuilder(atlas, false).box(FABRIC, -1.9F, 0, -1.9F, 3.8F, 11.9F, 3.8F).build()
		};
		for (Finish finish : Finish.ALL) {
			int i = finish.ordinal();
			TEXTURES[i] = SpaceCraftSuit.id("dynamic/suit_" + i);
			PIXELS[i] = atlas.image(finish);
			Minecraft.getInstance().getTextureManager().register(TEXTURES[i], new DynamicTexture(() -> "SpaceCraft Suit " + finish, PIXELS[i]));
		}
		models = built;
		SpaceCraftSuit.LOGGER.info("Modèles prêts en {} ms, texture remplie jusqu'à {}", (System.nanoTime() - start) / 1_000_000L, atlas.usedHeight());
	}

	// Tête : x -4..4, y -8..0, z -4..4 (4,5 avec la surcouche du skin).
	private static void helmet(PieceBuilder b, int model) {
		switch (model) {
			case 0 -> { // Pionnier : coque ronde, visière panoramique
				b.box(MAIN, -4.9F, -9.3F, -4.8F, 9.8F, 0.8F, 9.8F)
					.box(MAIN, -3.7F, -9.8F, -3.6F, 7.4F, 0.6F, 7.4F)
					.box(DETAIL, -1.0F, -9.95F, -3.9F, 2.0F, 0.6F, 8.2F)
					.box(MAIN, -4.9F, -8.6F, 4.55F, 9.8F, 8.8F, 0.9F)
					.box(DETAIL, -2.4F, -6.8F, 5.3F, 4.8F, 4.0F, 0.5F)
					.pair(MAIN, -5.5F, -8.7F, -1.6F, 0.9F, 8.9F, 6.6F)
					.pair(DETAIL, -6.0F, -6.2F, -1.2F, 0.6F, 3.4F, 3.4F)
					.pair(METAL, -6.2F, -5.3F, -0.3F, 0.4F, 1.6F, 1.6F)
					.box(MAIN, -4.9F, -0.6F, -5.2F, 9.8F, 1.0F, 1.0F)
					.box(FABRIC, -4.6F, 0.1F, -4.6F, 9.2F, 0.7F, 9.4F);
				b.moving()
					.box(GLASS, -5.3F, -7.9F, -5.9F, 10.6F, 7.1F, 0.3F)
					.pair(GLASS, -5.8F, -7.9F, -5.5F, 0.3F, 7.1F, 3.7F)
					.box(DETAIL, -5.9F, -8.7F, -6.1F, 11.8F, 0.9F, 0.7F)
					.box(DETAIL, -5.9F, -0.9F, -6.1F, 11.8F, 0.7F, 0.7F)
					.pair(DETAIL, -5.95F, -8.0F, -6.05F, 0.6F, 7.2F, 0.6F)
					.pair(DETAIL, -6.1F, -8.7F, -5.4F, 0.6F, 0.9F, 3.8F)
					.pair(DETAIL, -6.1F, -0.9F, -5.4F, 0.6F, 0.7F, 3.8F)
					.pair(METAL, -6.3F, -8.4F, -1.9F, 0.5F, 7.9F, 0.8F);
			}
			case 1 -> { // Assaut : masque blindé et fente étroite, tout le masque se relève
				b.box(MAIN, -4.9F, -9.4F, -4.9F, 9.8F, 1.0F, 9.9F)
					.box(DETAIL, -0.7F, -10.2F, -4.4F, 1.4F, 1.0F, 9.6F)
					.pair(MAIN, -4.2F, -9.8F, -3.6F, 2.6F, 0.6F, 7.6F)
					.box(MAIN, -4.9F, -8.6F, 4.55F, 9.8F, 8.9F, 1.0F)
					.box(FABRIC, -3.2F, -3.6F, 5.3F, 6.4F, 3.0F, 0.6F)
					.pair(MAIN, -5.6F, -8.8F, -2.4F, 1.0F, 9.1F, 7.6F)
					.pair(DETAIL, -5.9F, -3.2F, 0.4F, 0.6F, 2.8F, 4.0F)
					.pair(METAL, -6.2F, -6.0F, -1.2F, 0.7F, 2.2F, 2.2F)
					.box(FABRIC, -4.6F, 0.1F, -4.6F, 9.2F, 0.7F, 9.4F);
				b.moving()
					.box(MAIN, -5.2F, -8.7F, -5.9F, 10.4F, 2.4F, 1.0F)
					.box(GLASS, -4.7F, -6.4F, -5.6F, 9.4F, 2.8F, 0.3F)
					.pair(MAIN, -5.8F, -8.7F, -5.8F, 0.7F, 9.0F, 3.3F)
					.box(MAIN, -5.2F, -3.7F, -5.9F, 10.4F, 1.3F, 1.0F)
					.box(DETAIL, -3.9F, -2.5F, -6.3F, 7.8F, 2.8F, 1.4F)
					.pair(MAIN, -5.2F, -2.5F, -5.9F, 1.4F, 2.8F, 1.0F)
					.box(FABRIC, -1.2F, -1.9F, -6.5F, 2.4F, 1.6F, 0.4F)
					.pair(METAL, -3.4F, -1.8F, -6.5F, 1.4F, 1.4F, 0.4F);
			}
			case 2 -> { // Explorateur : grande bulle de verre, lampes latérales
				b.box(MAIN, -4.9F, -9.5F, 0.4F, 9.8F, 0.9F, 4.6F)
					.box(MAIN, -4.9F, -8.7F, 4.4F, 9.8F, 8.9F, 0.8F)
					.pair(MAIN, -5.4F, -8.8F, 0.4F, 0.8F, 9.0F, 4.4F)
					.box(DETAIL, -5.6F, -0.9F, -5.6F, 11.2F, 1.4F, 1.0F)
					.pair(DETAIL, -5.65F, -0.9F, -4.7F, 1.0F, 1.4F, 9.5F)
					.box(DETAIL, -5.0F, -0.8F, 4.7F, 10.0F, 1.3F, 0.7F)
					.pair(METAL, -7.0F, -7.4F, -1.2F, 1.3F, 2.2F, 3.6F)
					.pair(GLOW, -6.85F, -7.2F, -1.4F, 1.0F, 1.8F, 0.3F)
					.pair(FABRIC, -5.9F, -7.0F, 0.6F, 0.6F, 4.4F, 1.4F);
				b.moving()
					.box(GLASS, -5.4F, -9.0F, -6.0F, 10.8F, 8.1F, 0.3F)
					.pair(GLASS, -5.7F, -9.0F, -5.7F, 0.3F, 8.1F, 6.0F)
					.box(GLASS, -5.4F, -10.0F, -5.3F, 10.8F, 0.3F, 5.6F)
					.box(MAIN, -5.6F, -9.9F, -6.1F, 11.2F, 1.0F, 0.9F)
					.pair(MAIN, -5.8F, -9.9F, -5.3F, 0.7F, 1.0F, 5.7F)
					.pair(MAIN, -5.8F, -9.0F, -0.1F, 0.5F, 8.2F, 0.5F);
			}
			case 3 -> { // Titan : lourd, hublot à barreaux
				b.box(MAIN, -5.2F, -9.8F, -5.0F, 10.4F, 1.4F, 10.4F)
					.box(DETAIL, -3.0F, -10.3F, -3.4F, 6.0F, 0.7F, 7.4F)
					.box(MAIN, -5.2F, -8.5F, 4.55F, 10.4F, 8.9F, 1.4F)
					.pair(MAIN, -6.0F, -9.0F, -2.6F, 1.4F, 9.4F, 8.2F)
					.pair(METAL, -6.5F, -6.4F, -1.4F, 0.7F, 3.6F, 3.6F)
					.pair(DETAIL, -6.3F, -1.8F, -2.0F, 0.6F, 1.6F, 6.8F)
					.box(METAL, -4.4F, -7.0F, 5.8F, 8.8F, 1.2F, 0.6F)
					.box(FABRIC, -4.8F, 0.2F, -4.8F, 9.6F, 0.7F, 9.8F);
				b.moving()
					.box(MAIN, -5.8F, -9.2F, -6.4F, 11.6F, 2.0F, 1.4F)
					.box(MAIN, -5.8F, -2.0F, -6.4F, 11.6F, 2.4F, 1.4F)
					.pair(MAIN, -5.8F, -7.3F, -6.3F, 1.8F, 5.4F, 1.3F)
					.pair(MAIN, -6.2F, -9.0F, -5.6F, 0.8F, 9.2F, 3.0F)
					.box(GLASS, -4.1F, -7.3F, -5.7F, 8.2F, 5.4F, 0.3F)
					.pair(METAL, -1.9F, -7.4F, -6.3F, 0.6F, 5.6F, 0.5F)
					.box(METAL, -4.1F, -4.9F, -6.25F, 8.2F, 0.6F, 0.4F)
					.pair(DETAIL, -4.6F, -1.3F, -6.65F, 2.0F, 1.0F, 0.4F);
			}
			case 4 -> { // Pilote : grande visière et masque à oxygène
				b.box(MAIN, -4.8F, -9.4F, -4.6F, 9.6F, 0.9F, 9.6F)
					.box(MAIN, -3.8F, -10.0F, -2.8F, 7.6F, 0.8F, 6.8F)
					.pair(DETAIL, -3.2F, -10.15F, -2.9F, 0.9F, 0.8F, 7.0F)
					.box(MAIN, -4.8F, -8.6F, 4.55F, 9.6F, 8.0F, 0.9F)
					.pair(MAIN, -5.5F, -8.8F, -1.8F, 1.0F, 8.6F, 6.7F)
					.pair(FABRIC, -6.1F, -5.8F, -0.8F, 0.7F, 3.8F, 3.4F)
					.pair(DETAIL, -6.25F, -4.9F, 0.0F, 0.3F, 2.0F, 1.8F)
					.box(FABRIC, -4.6F, -0.4F, -4.6F, 9.2F, 1.1F, 9.4F);
				b.moving()
					.box(GLASS, -5.2F, -8.5F, -5.9F, 10.4F, 5.2F, 0.3F)
					.pair(GLASS, -5.75F, -8.5F, -5.6F, 0.3F, 5.2F, 3.6F)
					.box(DETAIL, -5.4F, -9.2F, -6.0F, 10.8F, 0.8F, 0.9F)
					.box(FABRIC, -4.7F, -3.4F, -5.8F, 9.4F, 3.4F, 0.9F)
					.box(MAIN, -2.3F, -3.6F, -6.9F, 4.6F, 3.6F, 1.4F)
					.box(METAL, -1.0F, -2.6F, -7.3F, 2.0F, 1.7F, 0.6F)
					.pair(FABRIC, -4.4F, -2.4F, -6.5F, 2.2F, 1.3F, 1.2F)
					.pair(METAL, -6.0F, -8.4F, -2.3F, 0.4F, 8.0F, 0.8F);
			}
			case 5 -> { // Mineur : casque de chantier, lampe frontale, grille
				b.box(MAIN, -4.9F, -9.4F, -4.8F, 9.8F, 1.0F, 9.8F)
					.box(MAIN, -3.9F, -10.2F, -3.8F, 7.8F, 1.0F, 7.8F)
					.box(DETAIL, -0.8F, -10.5F, -4.0F, 1.6F, 0.7F, 8.4F)
					.box(MAIN, -5.9F, -8.7F, -7.0F, 11.8F, 0.6F, 2.4F)
					.box(METAL, -1.6F, -10.0F, -5.9F, 3.2F, 1.9F, 1.4F)
					.box(GLOW, -1.2F, -9.7F, -6.1F, 2.4F, 1.3F, 0.4F)
					.box(MAIN, -4.9F, -8.5F, 4.55F, 9.8F, 8.7F, 0.9F)
					.pair(MAIN, -5.5F, -8.7F, -1.6F, 0.9F, 8.9F, 6.6F)
					.pair(DETAIL, -6.4F, -6.4F, -1.0F, 1.0F, 3.8F, 3.4F)
					.box(FABRIC, -4.6F, 0.1F, -4.6F, 9.2F, 0.7F, 9.4F);
				b.moving()
					.box(GLASS, -5.2F, -8.0F, -5.6F, 10.4F, 7.6F, 0.3F)
					.pair(GLASS, -5.75F, -8.0F, -5.3F, 0.3F, 7.6F, 3.5F)
					.box(DETAIL, -5.8F, -0.6F, -5.9F, 11.6F, 0.9F, 0.9F)
					.pair(DETAIL, -6.0F, -0.6F, -5.2F, 0.6F, 0.9F, 3.6F)
					.pair(METAL, -2.6F, -8.0F, -6.0F, 0.5F, 7.5F, 0.4F)
					.box(METAL, -5.3F, -4.4F, -5.95F, 10.6F, 0.5F, 0.3F)
					.pair(METAL, -5.95F, -8.0F, -2.1F, 0.5F, 8.2F, 0.8F);
			}
			case SuitSlot.STAR_LORD -> StarLord.helmet(b);
			default -> SuitSeries.helmet(b, model - 6);
		}
	}

	// Corps : x -4..4, y 0..12, z -2..2.
	private static void torso(PieceBuilder b, int model) {
		switch (model) {
			case 0 -> { // Pionnier : combinaison souple et boîtier de contrôle
				b.box(MAIN, -4.4F, -0.3F, -2.7F, 8.8F, 6.9F, 5.4F)
					.box(FABRIC, -4.25F, 6.5F, -2.45F, 8.5F, 3.3F, 4.9F)
					.box(MAIN, -4.35F, 10.9F, -2.6F, 8.7F, 1.4F, 5.2F)
					.box(DETAIL, -4.45F, 9.6F, -2.8F, 8.9F, 1.5F, 5.6F)
					.box(METAL, -1.1F, 9.5F, -3.1F, 2.2F, 1.7F, 0.5F)
					.box(FABRIC, -3.4F, -0.7F, -3.0F, 6.8F, 1.0F, 6.0F)
					.box(DETAIL, -2.5F, 1.9F, -3.8F, 5.0F, 3.6F, 1.2F)
					.box(GLOW, -2.0F, 2.5F, -3.95F, 2.1F, 1.2F, 0.3F)
					.box(METAL, 0.6F, 2.5F, -4.0F, 0.5F, 0.5F, 0.4F)
					.box(METAL, 1.4F, 2.5F, -4.0F, 0.5F, 0.5F, 0.4F)
					.box(FABRIC, -2.0F, 4.2F, -3.95F, 4.0F, 0.7F, 0.3F)
					.pair(METAL, -3.7F, 0.9F, -3.0F, 0.9F, 5.0F, 0.4F);
			}
			case 1 -> { // Assaut : plastron blindé
				b.box(FABRIC, -4.25F, -0.2F, -2.4F, 8.5F, 12.4F, 4.8F)
					.tilt(0, 3, -2.6F, -6, 0, 0)
					.pair(MAIN, -4.5F, 0.0F, -3.7F, 4.35F, 5.4F, 1.5F)
					.straight()
					.box(DETAIL, -0.5F, 0.3F, -3.6F, 1.0F, 5.0F, 1.2F)
					.box(MAIN, -4.5F, -0.4F, 1.4F, 9.0F, 7.6F, 1.5F)
					.pair(MAIN, -4.7F, 1.2F, -2.5F, 0.6F, 5.6F, 5.0F)
					.box(MAIN, -3.0F, 5.9F, -3.1F, 6.0F, 1.5F, 1.0F)
					.box(DETAIL, -2.6F, 7.6F, -3.0F, 5.2F, 1.3F, 0.9F)
					.box(MAIN, -2.2F, 9.1F, -2.9F, 4.4F, 1.1F, 0.8F)
					.box(METAL, -4.5F, 10.3F, -2.7F, 9.0F, 1.2F, 5.4F)
					.box(DETAIL, -1.5F, 10.1F, -3.1F, 3.0F, 2.2F, 0.6F)
					.pair(MAIN, -4.6F, 10.6F, -2.2F, 0.6F, 1.7F, 4.4F)
					.box(FABRIC, -3.4F, -0.8F, -3.0F, 6.8F, 1.0F, 6.0F)
					.box(GLOW, -3.6F, 1.3F, -4.05F, 1.4F, 0.4F, 0.4F);
			}
			case 2 -> { // Explorateur : combinaison légère, harnais et anneaux
				b.box(MAIN, -4.3F, -0.3F, -2.5F, 8.6F, 12.5F, 5.0F)
					.pair(DETAIL, -3.5F, -0.45F, -2.8F, 1.4F, 9.4F, 5.6F)
					.box(DETAIL, -4.45F, 5.9F, -2.75F, 8.9F, 1.2F, 5.5F)
					.box(FABRIC, -4.4F, 8.9F, -2.7F, 8.8F, 1.6F, 5.4F)
					.box(METAL, -1.7F, 1.6F, -3.0F, 3.4F, 3.4F, 0.7F)
					.box(GLOW, -0.9F, 2.4F, -3.15F, 1.8F, 1.8F, 0.4F)
					.pair(METAL, -3.4F, 5.7F, -3.05F, 1.2F, 1.6F, 0.5F)
					.pair(FABRIC, -4.0F, 8.7F, -3.4F, 2.0F, 2.2F, 0.9F)
					.box(METAL, -3.6F, -0.8F, -3.1F, 7.2F, 1.0F, 6.2F);
			}
			case 3 -> { // Titan : cuirasse épaisse et réacteur ventral
				b.box(FABRIC, -4.25F, -0.2F, -2.4F, 8.5F, 12.4F, 4.8F)
					.box(MAIN, -4.8F, -0.5F, -3.8F, 9.6F, 5.6F, 7.0F)
					.box(DETAIL, -4.95F, 1.9F, -3.95F, 9.9F, 0.8F, 7.3F)
					.box(MAIN, -4.3F, 5.0F, -3.3F, 8.6F, 2.6F, 6.1F)
					.box(METAL, -1.6F, 4.6F, -4.2F, 3.2F, 3.2F, 1.0F)
					.box(GLOW, -1.0F, 5.2F, -4.35F, 2.0F, 2.0F, 0.4F)
					.pair(METAL, -4.5F, 5.4F, -3.0F, 1.0F, 3.4F, 1.0F)
					.box(DETAIL, -4.6F, 8.6F, -3.0F, 9.2F, 1.5F, 6.0F)
					.box(MAIN, -2.0F, 9.0F, -3.5F, 4.0F, 3.2F, 0.9F)
					.pair(MAIN, -4.8F, 9.8F, -2.6F, 1.2F, 2.4F, 5.2F)
					.box(FABRIC, -3.6F, -1.0F, -3.2F, 7.2F, 0.9F, 6.4F);
			}
			default -> SuitSeries.torso(b, model - 4);
		}
	}

	// Bras droit : x -3..1, y -2..10, z -2..2.
	private static void arm(PieceBuilder b, int model) {
		switch (model) {
			case 0 -> { // Pionnier
				b.box(MAIN, -3.4F, -2.45F, -2.45F, 4.75F, 5.3F, 4.9F)
					.box(DETAIL, -3.6F, -0.9F, -1.6F, 0.4F, 2.6F, 3.2F)
					.box(FABRIC, -3.3F, 2.7F, -2.35F, 4.6F, 1.8F, 4.7F)
					.box(MAIN, -3.4F, 4.3F, -2.45F, 4.75F, 3.5F, 4.9F)
					.box(DETAIL, -3.55F, 7.4F, -2.6F, 5.0F, 1.0F, 5.2F)
					.box(FABRIC, -3.3F, 8.2F, -2.35F, 4.6F, 2.1F, 4.7F);
			}
			case 1 -> { // Assaut : grosse épaulière et gantelet
				b.box(FABRIC, -3.3F, -2.3F, -2.35F, 4.6F, 12.5F, 4.7F)
					.tilt(-1, -2, 0, 0, 0, -8)
					.box(MAIN, -4.3F, -3.2F, -3.0F, 5.4F, 3.2F, 6.0F)
					.box(DETAIL, -4.5F, -0.4F, -3.15F, 2.4F, 1.1F, 6.3F)
					.straight()
					.box(MAIN, -3.7F, 0.9F, -1.8F, 0.7F, 2.6F, 3.6F)
					.box(METAL, -3.6F, 3.7F, -1.3F, 0.6F, 1.4F, 2.6F)
					.box(MAIN, -3.8F, 5.1F, -2.7F, 5.2F, 3.4F, 5.4F)
					.box(DETAIL, -4.2F, 5.5F, -1.6F, 0.8F, 2.6F, 3.2F)
					.box(METAL, -3.6F, 8.6F, -2.5F, 0.6F, 1.1F, 5.0F);
			}
			case 2 -> { // Explorateur : manche annelée et ordinateur de poignet
				b.box(MAIN, -3.35F, -2.4F, -2.4F, 4.65F, 11.0F, 4.8F)
					.box(DETAIL, -3.55F, -2.55F, -2.6F, 4.95F, 1.5F, 5.2F)
					.box(DETAIL, -3.5F, 1.3F, -2.55F, 4.9F, 0.8F, 5.1F)
					.box(FABRIC, -3.45F, 2.6F, -2.5F, 4.85F, 1.6F, 5.0F)
					.box(DETAIL, -3.5F, 4.7F, -2.55F, 4.9F, 0.8F, 5.1F)
					.box(METAL, -4.0F, 5.9F, -1.4F, 0.9F, 2.0F, 2.8F)
					.box(GLOW, -4.15F, 6.3F, -0.9F, 0.3F, 1.2F, 1.8F)
					.box(FABRIC, -3.4F, 8.4F, -2.45F, 4.75F, 1.9F, 4.9F);
			}
			case 3 -> { // Titan : épaule sphérique et poing renforcé
				b.box(FABRIC, -3.3F, -2.3F, -2.35F, 4.6F, 12.5F, 4.7F)
					.box(MAIN, -4.6F, -3.0F, -3.2F, 5.8F, 4.6F, 6.4F)
					.box(MAIN, -4.0F, -3.7F, -2.5F, 4.4F, 0.9F, 5.0F)
					.box(DETAIL, -4.8F, -1.2F, -1.6F, 0.4F, 2.0F, 3.2F)
					.box(METAL, -3.7F, 2.2F, -1.4F, 5.2F, 1.8F, 2.8F)
					.box(MAIN, -4.1F, 4.4F, -3.0F, 5.6F, 4.4F, 6.0F)
					.box(DETAIL, -4.25F, 7.4F, -3.15F, 5.8F, 0.8F, 6.3F)
					.box(METAL, -3.7F, 8.9F, -2.7F, 4.9F, 1.5F, 5.4F);
			}
			default -> SuitSeries.arm(b, model - 4);
		}
	}

	// Jambe droite : x -2..2, y 0..12, z -2..2 ; les bottes commencent vers y = 8,6.
	private static void leg(PieceBuilder b, int model) {
		switch (model) {
			case 0 -> { // Pionnier
				b.box(MAIN, -2.45F, -0.1F, -2.45F, 4.5F, 4.4F, 4.9F)
					.box(FABRIC, -2.35F, 4.2F, -2.35F, 4.4F, 1.8F, 4.7F)
					.box(DETAIL, -1.8F, 3.9F, -2.95F, 3.5F, 2.2F, 0.8F)
					.box(MAIN, -2.45F, 5.9F, -2.45F, 4.5F, 3.2F, 4.9F)
					.box(DETAIL, -2.9F, 1.0F, -1.4F, 0.6F, 2.4F, 2.8F);
			}
			case 1 -> { // Assaut : plaques de cuisse et de tibia
				b.box(FABRIC, -2.35F, -0.1F, -2.35F, 4.4F, 9.2F, 4.7F)
					.box(MAIN, -2.2F, 0.4F, -3.0F, 4.1F, 3.2F, 0.9F)
					.box(MAIN, -2.9F, 0.2F, -2.3F, 0.8F, 3.6F, 4.6F)
					.box(DETAIL, -1.9F, 3.9F, -3.3F, 3.6F, 2.0F, 1.1F)
					.box(METAL, -2.7F, 4.4F, -0.8F, 0.5F, 1.5F, 1.6F)
					.box(MAIN, -2.2F, 6.1F, -3.0F, 4.1F, 2.9F, 0.9F)
					.box(MAIN, -2.3F, 5.9F, 1.9F, 4.3F, 3.0F, 0.9F);
			}
			case 2 -> { // Explorateur : bandes et poche de cuisse
				b.box(MAIN, -2.4F, -0.1F, -2.4F, 4.45F, 9.2F, 4.8F)
					.box(DETAIL, -2.55F, 0.7F, -2.55F, 4.6F, 0.8F, 5.1F)
					.box(FABRIC, -3.1F, 1.8F, -1.5F, 0.9F, 2.8F, 3.0F)
					.box(METAL, -3.25F, 2.2F, -0.4F, 0.4F, 0.8F, 0.8F)
					.box(FABRIC, -2.5F, 5.0F, -2.5F, 4.55F, 1.4F, 5.0F)
					.box(DETAIL, -2.55F, 7.0F, -2.55F, 4.6F, 0.8F, 5.1F);
			}
			case 3 -> { // Titan : cuissarde massive et vérin
				b.box(FABRIC, -2.35F, -0.1F, -2.35F, 4.4F, 9.2F, 4.7F)
					.box(MAIN, -2.9F, 0.2F, -3.0F, 4.95F, 3.8F, 6.0F)
					.box(DETAIL, -3.05F, 2.6F, -3.15F, 5.1F, 0.7F, 6.3F)
					.box(METAL, -2.0F, 4.2F, -3.2F, 3.8F, 1.7F, 1.4F)
					.box(METAL, -3.0F, 3.6F, -0.6F, 0.6F, 3.4F, 1.2F)
					.box(MAIN, -2.8F, 6.1F, -2.9F, 4.85F, 2.8F, 5.8F);
			}
			default -> SuitSeries.leg(b, model - 4);
		}
	}

	private static void boot(PieceBuilder b, int model) {
		switch (model) {
			case 0 -> { // Pionnier
				b.box(MAIN, -2.55F, 8.7F, -2.6F, 4.6F, 2.6F, 5.2F)
					.box(DETAIL, -2.65F, 8.5F, -2.7F, 4.7F, 0.7F, 5.4F)
					.box(DETAIL, -2.3F, 9.9F, -3.4F, 4.2F, 1.4F, 1.0F)
					.box(FABRIC, -2.65F, 11.1F, -3.5F, 4.7F, 0.92F, 6.3F);
			}
			case 1 -> { // Assaut : botte magnétique
				b.box(MAIN, -2.7F, 8.2F, -2.75F, 4.75F, 2.9F, 5.5F)
					.box(METAL, -2.3F, 9.6F, -3.8F, 4.2F, 1.7F, 1.3F)
					.box(DETAIL, -3.0F, 8.8F, -1.2F, 0.6F, 1.8F, 2.4F)
					.box(DETAIL, -2.2F, 8.0F, -3.1F, 4.0F, 1.0F, 0.6F)
					.box(METAL, -2.8F, 11.0F, -3.9F, 4.85F, 1.02F, 7.0F);
			}
			case 2 -> { // Explorateur : botte de marche sanglée
				b.box(MAIN, -2.5F, 8.4F, -2.55F, 4.55F, 2.9F, 5.1F)
					.box(FABRIC, -2.6F, 9.0F, -2.65F, 4.65F, 0.6F, 5.3F)
					.box(FABRIC, -2.6F, 10.1F, -2.65F, 4.65F, 0.6F, 5.3F)
					.box(MAIN, -2.1F, 10.2F, -3.3F, 3.9F, 1.1F, 0.9F)
					.box(DETAIL, -2.6F, 11.2F, -3.4F, 4.65F, 0.82F, 6.1F);
			}
			case 3 -> { // Titan : bloc à crampons
				b.box(MAIN, -3.0F, 8.4F, -3.1F, 5.05F, 2.8F, 6.2F)
					.box(DETAIL, -3.15F, 9.2F, -3.25F, 5.2F, 0.8F, 6.5F)
					.box(MAIN, -2.7F, 9.8F, -4.2F, 4.7F, 1.5F, 1.4F)
					.box(FABRIC, -3.1F, 11.1F, -4.3F, 5.15F, 0.6F, 7.6F)
					.box(METAL, -2.9F, 11.6F, -4.1F, 4.8F, 0.42F, 1.6F)
					.box(METAL, -2.9F, 11.6F, -0.6F, 4.8F, 0.42F, 1.6F)
					.box(METAL, -2.9F, 11.6F, 1.8F, 4.8F, 0.42F, 1.4F);
			}
			default -> SuitSeries.boot(b, model - 4);
		}
	}

	// Dos du corps : z à partir de 2,8.
	private static void backpack(PieceBuilder b, int model) {
		switch (model) {
			case 0 -> { // Module de survie
				b.box(MAIN, -3.8F, 0.2F, 2.7F, 7.6F, 9.2F, 3.0F)
					.box(DETAIL, -3.2F, -0.5F, 3.0F, 6.4F, 0.9F, 2.4F)
					.box(DETAIL, -2.6F, 1.4F, 5.5F, 5.2F, 3.0F, 0.5F)
					.box(FABRIC, -2.6F, 5.4F, 5.5F, 5.2F, 2.6F, 0.4F)
					.pair(METAL, -4.2F, 1.4F, 3.4F, 0.6F, 6.4F, 1.4F)
					.box(GLOW, 1.4F, 1.9F, 5.85F, 0.7F, 0.7F, 0.3F);
			}
			case 1 -> { // Bouteilles d'oxygène
				b.box(FABRIC, -3.4F, 0.8F, 2.6F, 6.8F, 8.0F, 1.0F)
					.pair(MAIN, -3.7F, 0.8F, 3.2F, 3.2F, 8.6F, 3.0F)
					.pair(MAIN, -3.2F, 0.2F, 3.7F, 2.2F, 9.8F, 2.0F)
					.pair(METAL, -2.6F, -0.9F, 4.2F, 1.0F, 1.2F, 1.0F)
					.box(METAL, -2.0F, -0.8F, 4.4F, 4.0F, 0.5F, 0.6F)
					.box(DETAIL, -3.9F, 2.4F, 3.0F, 7.8F, 0.9F, 3.4F)
					.box(DETAIL, -3.9F, 6.8F, 3.0F, 7.8F, 0.9F, 3.4F);
			}
			case 2 -> { // Module de propulsion
				b.box(MAIN, -3.0F, 0.0F, 2.7F, 6.0F, 7.6F, 2.6F)
					.box(DETAIL, -1.4F, 0.8F, 5.1F, 2.8F, 5.6F, 0.7F)
					.pair(MAIN, -6.2F, 0.6F, 3.0F, 3.3F, 5.6F, 2.8F)
					.pair(DETAIL, -6.35F, 1.6F, 2.85F, 3.4F, 0.8F, 3.1F)
					.pair(METAL, -5.7F, 6.1F, 3.4F, 2.3F, 1.5F, 2.0F)
					.pair(GLOW, -5.4F, 7.5F, 3.7F, 1.7F, 0.3F, 1.4F)
					.pair(METAL, -5.5F, 0.0F, 3.6F, 1.9F, 0.7F, 1.6F)
					.flames(-5.4F, 7.7F, 3.7F, 1.7F, 1.4F);
			}
			case 3 -> { // Réacteurs jumeaux
				b.box(FABRIC, -2.4F, 1.0F, 2.6F, 4.8F, 6.6F, 1.8F)
					.box(DETAIL, -1.2F, 0.4F, 3.0F, 2.4F, 7.6F, 2.6F)
					.pair(MAIN, -4.4F, -0.6F, 3.0F, 3.4F, 8.4F, 3.4F)
					.pair(DETAIL, -3.9F, -1.7F, 3.5F, 2.4F, 1.2F, 2.4F)
					.pair(METAL, -4.55F, 5.4F, 2.85F, 3.7F, 0.8F, 3.7F)
					.tilt(-5, 4, 4.6F, 0, 0, 14)
					.box(MAIN, -7.4F, 2.0F, 4.3F, 3.2F, 3.8F, 0.7F)
					.tilt(5, 4, 4.6F, 0, 0, -14)
					.box(MAIN, 4.2F, 2.0F, 4.3F, 3.2F, 3.8F, 0.7F)
					.straight()
					.pair(METAL, -4.1F, 7.7F, 3.3F, 2.8F, 1.7F, 2.8F)
					.pair(GLOW, -3.7F, 9.3F, 3.7F, 2.0F, 0.3F, 2.0F)
					.flames(-3.7F, 9.5F, 3.7F, 2.0F, 2.0F);
			}
			default -> SuitSeries.backpack(b, model - 4);
		}
	}

	/** Chaque accessoire a sa place à lui : on peut tous les porter à la fois. */
	private static void accessory(PieceBuilder b, int model) {
		switch (model) {
			// Antenne (sur le casque)
			case 0 -> b.box(DETAIL, 4.9F, -8.9F, 1.6F, 1.6F, 2.2F, 2.0F)
				.tilt(5.7F, -9, 2.6F, -10, 0, 6)
				.box(METAL, 5.4F, -14.6F, 2.3F, 0.5F, 5.9F, 0.5F)
				.box(GLOW, 5.25F, -15.3F, 2.15F, 0.8F, 0.8F, 0.8F);
			// Lampes de poitrine
			case 1 -> b.pair(DETAIL, -4.3F, 0.7F, -4.3F, 1.8F, 2.0F, 1.8F)
				.pair(GLOW, -4.0F, 1.0F, -4.5F, 1.2F, 1.4F, 0.4F);
			// Sacoches de ceinture
			case 2 -> b.pair(DETAIL, -5.5F, 9.4F, -2.0F, 1.4F, 3.2F, 1.9F)
				.pair(DETAIL, -5.5F, 9.4F, 0.2F, 1.4F, 3.2F, 1.9F)
				.pair(FABRIC, -5.65F, 9.2F, -2.15F, 1.6F, 0.9F, 4.4F)
				.pair(METAL, -5.8F, 9.8F, -1.3F, 0.4F, 0.6F, 0.6F)
				.pair(METAL, -5.8F, 9.8F, 0.9F, 0.4F, 0.6F, 0.6F);
			// Gyrophare (sur le casque)
			case 3 -> b.box(METAL, -1.4F, -10.9F, 1.4F, 2.8F, 0.9F, 2.8F)
				.box(GLOW, -1.0F, -12.4F, 1.8F, 2.0F, 1.7F, 2.0F)
				.box(METAL, -1.2F, -12.8F, 1.6F, 2.4F, 0.5F, 2.4F);
			// Caméra (sur le casque, à droite)
			case 4 -> b.box(DETAIL, -7.6F, -9.6F, -3.6F, 1.8F, 1.8F, 4.6F)
				.box(METAL, -7.4F, -9.4F, -4.3F, 1.4F, 1.4F, 0.8F)
				.box(GLOW, -7.1F, -9.1F, -4.5F, 0.8F, 0.8F, 0.3F)
				.box(METAL, -6.4F, -8.2F, -1.6F, 0.9F, 1.4F, 1.4F);
			// Tablette (au poignet gauche)
			case 5 -> b.box(FABRIC, -1.6F, 5.2F, -3.3F, 5.2F, 0.9F, 6.6F)
				.box(DETAIL, 3.4F, 3.8F, -2.0F, 1.2F, 3.6F, 4.0F)
				.box(GLOW, 4.5F, 4.3F, -1.5F, 0.2F, 2.6F, 3.0F);
			// Bandoulière
			case 6 -> b.tilt(0, 5, 0, 0, 0, -38)
				.box(DETAIL, -6.4F, 4.2F, -4.55F, 12.4F, 1.5F, 0.6F)
				.box(METAL, -3.9F, 3.9F, -5.0F, 1.2F, 2.1F, 0.8F)
				.box(METAL, -2.0F, 3.9F, -5.0F, 1.2F, 2.1F, 0.8F)
				.box(METAL, 1.0F, 3.9F, -5.0F, 1.2F, 2.1F, 0.8F)
				.box(METAL, 2.9F, 3.9F, -5.0F, 1.2F, 2.1F, 0.8F);
			// Outil à la cuisse droite
			case 7 -> b.box(FABRIC, -4.2F, 0.8F, -1.4F, 1.3F, 4.8F, 2.8F)
				.box(DETAIL, -4.5F, -0.8F, -1.0F, 1.5F, 2.4F, 2.0F)
				.box(METAL, -4.3F, 5.4F, -0.5F, 1.0F, 2.2F, 1.0F)
				.box(FABRIC, -3.1F, 1.6F, -3.25F, 5.1F, 0.7F, 6.5F);
			// Double antenne (sur le casque)
			case 8 -> b.pair(DETAIL, -7.3F, -8.8F, 3.4F, 1.2F, 2.6F, 1.6F)
				.pair(METAL, -6.9F, -15.4F, 4.0F, 0.4F, 6.8F, 0.4F)
				.pair(GLOW, -7.0F, -16.0F, 3.9F, 0.6F, 0.7F, 0.6F);
			// Écharpe
			case 9 -> b.box(DETAIL, -5.3F, -1.3F, -4.0F, 10.6F, 1.8F, 8.2F)
				.tilt(0, 0, 0, 0, 0, -6)
				.box(DETAIL, -5.6F, -0.2F, -4.4F, 11.0F, 1.5F, 8.8F)
				.tilt(3.4F, 1, -4, -4, 0, -5)
				.box(DETAIL, 2.2F, 0.8F, -4.8F, 2.4F, 6.4F, 0.5F)
				.box(FABRIC, 2.2F, 6.0F, -4.9F, 2.4F, 0.5F, 0.7F)
				.straight();
			// Tuyaux d'air, de la poitrine au dos
			case 10 -> b.pair(METAL, -3.2F, 5.3F, -4.6F, 1.3F, 1.3F, 1.4F)
				.pair(FABRIC, -4.9F, 5.5F, -4.4F, 1.9F, 0.9F, 0.9F)
				.pair(FABRIC, -5.7F, 5.5F, -4.4F, 0.9F, 0.9F, 8.0F)
				.pair(FABRIC, -5.7F, 2.6F, 2.8F, 0.9F, 3.2F, 0.9F)
				.pair(METAL, -5.8F, 5.4F, -1.0F, 1.1F, 1.1F, 0.7F);
			// Sacoche à la cuisse gauche
			case 11 -> b.box(DETAIL, 2.6F, 1.0F, -1.9F, 1.5F, 3.8F, 3.8F)
				.box(FABRIC, 2.5F, 0.8F, -2.0F, 1.8F, 1.3F, 4.0F)
				.box(METAL, 4.2F, 1.8F, -0.5F, 0.3F, 0.7F, 1.0F)
				.box(FABRIC, -2.1F, 2.4F, -3.2F, 5.1F, 0.7F, 6.4F);
			// Écusson (sur l'épaule gauche)
			case 12 -> b.box(FABRIC, 4.6F, -1.7F, -2.1F, 0.4F, 3.0F, 4.2F)
				.box(DETAIL, 4.9F, -1.4F, -1.8F, 0.2F, 0.6F, 3.6F)
				.box(DETAIL, 4.9F, -0.5F, -1.8F, 0.2F, 0.6F, 3.6F)
				.box(DETAIL, 4.9F, 0.4F, -1.8F, 0.2F, 0.6F, 3.6F)
				.box(METAL, 5.0F, -1.5F, 0.2F, 0.2F, 1.6F, 1.7F);
			// Lampes de casque
			case 13 -> b.pair(DETAIL, -7.9F, -4.0F, -4.2F, 1.6F, 2.0F, 3.4F)
				.pair(METAL, -8.0F, -4.1F, -4.7F, 1.8F, 2.2F, 0.7F)
				.pair(GLOW, -7.7F, -3.8F, -4.95F, 1.2F, 1.6F, 0.4F);
			default -> throw new IllegalArgumentException("Accessoire inconnu : " + model);
		}
	}
}
