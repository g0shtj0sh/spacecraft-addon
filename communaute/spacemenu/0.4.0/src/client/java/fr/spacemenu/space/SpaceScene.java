package fr.spacemenu.space;

import fr.spacemenu.SpaceMenu;
import fr.spacemenu.mixin.GuiGraphicsExtractorAccessor;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Le décor de l'écran titre : fond, étoiles qui scintillent, halos, puis planètes et joueur en 3D. */
public final class SpaceScene {
	public static final Identifier WHITE = SpaceMenu.id("textures/gui/white.png");
	private static final Identifier BACKGROUND = SpaceMenu.id("textures/gui/space.png");
	private static final Identifier HALO = SpaceMenu.id("textures/gui/halo.png");
	private static final long START = Util.getMillis();

	/** Planètes, puis petits astéroïdes carrés qui dérivent. Les plus lointains d'abord. */
	public static final List<Planet> PLANETS = buildPlanets();
	/** Champ d'étoiles : x, y, profondeur, taille, rythme du scintillement. */
	private static final float[][] STARS = buildStars();
	private static final float SHOOTING_PERIOD = 6.5F;

	private static List<Planet> buildPlanets() {
		List<Planet> list = new java.util.ArrayList<>(List.of(
			Planet.of(0.585F, 0.10F, 0.018F, 0.9F, 0xAA6EFF, 0.13F, 0.17F, 0.6F, 4L, 0x783CB4, 0x9655D2, 0xB982EB),
			Planet.of(0.40F, 0.86F, 0.03F, 0.8F, 0x3CE6B4, 0.09F, 0.12F, -0.5F, 21L, 0x1E8C6E, 0x2DB48C, 0x5AD7AF, 0x9BF0D2),
			Planet.of(0.70F, 0.13F, 0.026F, 0.8F, 0xFF6EA0, 0.1F, 0.15F, 0.2F, 17L, 0xB43C64, 0xD25A82, 0xEB8CAA),
			Planet.of(0.915F, 0.20F, 0.07F, 0.55F, 0xFF8232, 0.08F, 0.14F, -0.3F, 8L, 0xBE5023, 0xDC732D, 0xF5A046, 0xFFC878),
			Planet.of(0.83F, 0.43F, 0.034F, 0.7F, 0xC8D2FF, 0.11F, 0.2F, 0.4F, 11L, 0x969BAF, 0xB4B9C8, 0xD2D7E4),
			Planet.of(0.84F, 0.80F, 0.14F, 0.25F, 0x4696FF, 0.05F, 0.09F, 0.25F, 3L, 0x285AC8, 0x3778E1, 0x50A0F0, 0x82CDFA)
		));
		java.util.Random random = new java.util.Random(42L);
		for (int i = 0; i < 11; i++) {
			int grey = 0x6E645F + random.nextInt(3) * 0x0A0A0A;
			float size = 0.006F + random.nextFloat() * 0.012F;
			list.add(i % 2 == 0 ? 0 : list.size() - 1, Planet.of(0.38F + random.nextFloat() * 0.6F, 0.05F + random.nextFloat() * 0.9F, size, 0.6F,
					0x8C96B4, 0.3F + random.nextFloat() * 0.5F, 0.4F + random.nextFloat() * 0.6F, random.nextFloat() * 3.0F, 100L + i,
					grey, grey + 0x141414, grey + 0x282828)
				.drifting(-0.004F - random.nextFloat() * 0.01F, (random.nextFloat() - 0.5F) * 0.004F));
		}
		return List.copyOf(list);
	}

	private static float[][] buildStars() {
		java.util.Random random = new java.util.Random(7L);
		float[][] stars = new float[170][];
		for (int i = 0; i < stars.length; i++) {
			stars[i] = new float[]{random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat() < 0.15F ? 2 : 1,
				0.6F + random.nextFloat() * 2.2F};
		}
		return stars;
	}

	private SpaceScene() {
	}

	/** Horloge imposée, pour filmer image par image ; NaN = temps réel. */
	public static float filmTime = Float.NaN;

	static float time() {
		return Float.isNaN(filmTime) ? (Util.getMillis() - START) / 1000.0F : filmTime;
	}

	/** Centre et demi-côté d'une planète, en unités d'interface ; elle suit un peu la souris, plus si elle est proche. */
	static float[] planetPosition(Planet planet, SpaceSceneState state, int width, int height) {
		float bob = Mth.sin(state.time() * 0.35F + planet.x() * 9.0F) * 0.006F;
		// Les astéroïdes traversent l'écran et reviennent de l'autre côté.
		float baseX = Mth.positiveModulo(planet.x() + planet.driftX() * state.time() + 0.05F, 1.1F) - 0.05F;
		float baseY = Mth.positiveModulo(planet.y() + planet.driftY() * state.time() + 0.05F, 1.1F) - 0.05F;
		float x = (baseX - state.lookX() * 0.012F * (1.2F - planet.depth())) * width;
		float y = (baseY + bob - state.lookY() * 0.012F * (1.2F - planet.depth())) * height;
		return new float[]{x, y, planet.size() * height};
	}

	/** Centre du joueur et sa taille (unités d'interface par bloc). */
	static float[] playerPosition(SpaceSceneState state, int width, int height) {
		float t = state.time();
		float x = (0.62F - state.lookX() * 0.02F) * width + Mth.sin(t * 0.25F) * 6.0F;
		float y = (0.42F - state.lookY() * 0.02F) * height + Mth.sin(t * 0.5F) * 4.0F;
		return new float[]{x, y, height * 0.21F};
	}

	/** De temps en temps, une étoile filante traverse le haut de l'écran. */
	private static void shootingStar(GuiGraphicsExtractor graphics, int width, int height, float time) {
		int cycle = (int) (time / SHOOTING_PERIOD);
		float progress = (time - cycle * SHOOTING_PERIOD) / 1.1F;
		if (progress > 1.0F) {
			return;
		}
		java.util.Random random = new java.util.Random(cycle * 7919L);
		float startX = (0.45F + random.nextFloat() * 0.5F) * width;
		float startY = (0.02F + random.nextFloat() * 0.3F) * height;
		float length = width * 0.25F;
		float headX = startX - progress * length;
		float headY = startY + progress * length * 0.45F;
		for (int i = 0; i < 18; i++) {
			float back = i * 3.0F;
			int x = (int) (headX + back);
			int y = (int) (headY - back * 0.45F);
			int alpha = (int) (230 * (1.0F - i / 18.0F) * Math.min(1.0F, (1.0F - progress) * 3.0F));
			graphics.fill(x, y, x + (i == 0 ? 2 : 1), y + (i == 0 ? 2 : 1), ARGB.color(alpha, 0xFFFFFF));
		}
	}

	public static void extract(GuiGraphicsExtractor graphics, int width, int height, int mouseX, int mouseY) {
		extract(graphics, width, height, mouseX, mouseY, true);
	}

	/** withPlayer : le joueur qui flotte, seulement sur l'écran titre. Les autres menus ont l'espace seul. */
	public static void extract(GuiGraphicsExtractor graphics, int width, int height, int mouseX, int mouseY, boolean withPlayer) {
		Minecraft minecraft = Minecraft.getInstance();
		float time = time();
		float lookX = Mth.clamp(mouseX * 2.0F / width - 1.0F, -1.0F, 1.0F);
		float lookY = Mth.clamp(mouseY * 2.0F / height - 1.0F, -1.0F, 1.0F);
		// Fond un peu plus grand que l'écran, pour pouvoir glisser avec la souris.
		int margin = width / 40;
		graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, (int) (-margin - lookX * margin * 0.5F), (int) (-margin - lookY * margin * 0.5F),
			0, 0, width + 2 * margin, height + 2 * margin, 1024, 576, 1024, 576);
		for (float[] star : STARS) {
			float twinkle = 0.5F + 0.5F * Mth.sin(time * star[4] + star[0] * 40.0F);
			int x = (int) (star[0] * width - lookX * 6.0F * star[2]);
			int y = (int) (star[1] * height - lookY * 6.0F * star[2]);
			int size = (int) star[3];
			int alpha = (int) (60 + 170 * twinkle * (0.5F + 0.5F * star[2]));
			graphics.fill(x, y, x + size, y + size, ARGB.color(alpha, 0xF0F4FF));
			if (size > 1 && twinkle > 0.8F) {
				graphics.fill(x - 2, y, x + 4, y + size, ARGB.color(alpha / 3, 0xF0F4FF));
				graphics.fill(x, y - 2, x + size, y + 4, ARGB.color(alpha / 3, 0xF0F4FF));
			}
		}
		shootingStar(graphics, width, height, time);
		SpaceSceneState probe = new SpaceSceneState(0, 0, width, height, time, lookX, lookY, WHITE, false, withPlayer, null);
		// Halos doux derrière les planètes.
		for (Planet planet : PLANETS) {
			float[] at = planetPosition(planet, probe, width, height);
			int r = (int) (at[2] * 2.8F);
			graphics.blit(RenderPipelines.GUI_TEXTURED, HALO, (int) at[0] - r, (int) at[1] - r, 0, 0, r * 2, r * 2, 128, 128, 128, 128,
				ARGB.color(planet.size() > 0.05F ? 130 : 95, planet.glow()));
		}
		if (withPlayer) {
			float[] player = playerPosition(probe, width, height);
			int pr = (int) (player[2] * 1.6F);
			graphics.blit(RenderPipelines.GUI_TEXTURED, HALO, (int) player[0] - pr, (int) player[1] - pr, 0, 0, pr * 2, pr * 2, 128, 128, 128, 128,
				ARGB.color(70, 0x78AAFF));
		}

		PlayerSkin skin = minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), false).get();
		SpaceSceneState state = new SpaceSceneState(0, 0, width, height, time, lookX, lookY,
			skin.body().texturePath(), skin.model() == PlayerModelType.SLIM, withPlayer, null);
		((GuiGraphicsExtractorAccessor) graphics).spaceMenu$guiRenderState().addPicturesInPictureState(state);
	}
}
