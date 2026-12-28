package fr.spacedeco.client.trap;

import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.paint.Paint;
import com.spacecraft.paint.PaintFinish;
import fr.spacedeco.SpaceDeco;
import java.lang.reflect.Method;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Les finitions de peinture de SpaceCraft posées sur les trappes : ses propres textures, citées et jamais copiées. Une finition a une
 * texture par combinaison de bords libres, pour que son cadre fasse le tour de la trappe entière, ou une seule quand elle n'a pas de cadre.
 */
final class TrapSkins {
	/** Bords libres d'une case, dans l'ordre des noms de textures. */
	static final int LEFT = 1, RIGHT = 2, TOP = 4, BOTTOM = 8;
	private static final int ALONE = 17, VARIANTS = 18;
	/** Un demi-pixel : un bord voisin de la texture ne doit pas déborder. */
	private static final float INSET = 0.5F / 32;

	/** Le nom de chaque texture, demandé une fois à SpaceCraft ; vide s'il ne répond plus : les trappes ne montrent alors que la couleur. */
	private static final Identifier @Nullable [][] BASE = names("texture"), OVER = names("overlayTexture");

	private final Material.Baked[][] base = new Material.Baked[PaintFinish.values().length][VARIANTS];
	private final Material.Baked @Nullable [][] over = new Material.Baked[PaintFinish.values().length][VARIANTS];

	private static Identifier[][] names(String method) {
		Identifier[][] names = new Identifier[PaintFinish.values().length][VARIANTS];
		try {
			Method name = Class.forName("com.spacecraft.client.render.connected.PaintTileset").getDeclaredMethod(method, PaintFinish.class, int.class);
			name.setAccessible(true);
			for (PaintFinish finish : PaintFinish.values()) {
				for (int free = 0; finish != PaintFinish.STANDARD && free < (finish.framed() ? 16 : 1); free++) {
					int variant = variant(finish, free);
					names[finish.ordinal()][variant] = (Identifier) name.invoke(null, finish, variant);
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			SpaceDeco.LOGGER.warn("Finitions de peinture introuvables dans cette version de SpaceCraft : les trappes gardent la couleur seule", e);
			return new Identifier[PaintFinish.values().length][VARIANTS];
		}
		return names;
	}

	record Key() implements ModelBaker.SharedOperationKey<TrapSkins> {
		@Override
		public TrapSkins compute(ModelBaker baker) {
			TrapSkins skins = new TrapSkins();
			for (PaintFinish finish : PaintFinish.values()) {
				for (int variant = 0; variant < VARIANTS; variant++) {
					Identifier base = BASE[finish.ordinal()][variant], over = OVER[finish.ordinal()][variant];
					skins.base[finish.ordinal()][variant] = base == null ? null : material(baker, base);
					skins.over[finish.ordinal()][variant] = over == null ? null : material(baker, over);
				}
			}
			return skins;
		}

		private static Material.Baked material(ModelBaker baker, Identifier texture) {
			return baker.materials().get(new Material(texture, false), () -> "spacedeco:trap");
		}
	}

	Material.Baked baseOf(PaintFinish finish, int free) {
		return base[finish.ordinal()][variant(finish, free)];
	}

	Material.@Nullable Baked overOf(PaintFinish finish, int free) {
		return over[finish.ordinal()][variant(finish, free)];
	}

	static Identifier base(PaintFinish finish, int free) {
		return BASE[finish.ordinal()][variant(finish, free)];
	}

	static @Nullable Identifier over(PaintFinish finish, int free) {
		return OVER[finish.ordinal()][variant(finish, free)];
	}

	private static int variant(PaintFinish finish, int free) {
		return finish.framed() ? free : ALONE;
	}

	/** Comme pour les blocs de SpaceCraft, une trappe pas finie ou abîmée ne montre que sa couleur. */
	static PaintFinish finish(BlockState state, int paint) {
		if (!Paint.isPainted(paint) || !BuildStage.isComplete(state)) {
			return PaintFinish.STANDARD;
		}
		PaintFinish finish = Paint.finish(paint);
		return BASE[finish.ordinal()][variant(finish, 0)] == null ? PaintFinish.STANDARD : finish;
	}

	/** Les bords libres d'une case d'une trappe de {@code size} cases de côté. */
	static int free(int column, int row, int size) {
		return (column == 0 ? LEFT : 0) | (column == size - 1 ? RIGHT : 0) | (row == 0 ? TOP : 0) | (row == size - 1 ? BOTTOM : 0);
	}

	/** Un point d'une case, de 0 à 1, dans une texture qui couvre deux cases. */
	static float point(float in, int cell, boolean freeLow, boolean freeHigh) {
		float low = !freeLow && freeHigh ? INSET : 0, high = !freeHigh && freeLow ? 1 - INSET : 1;
		return ((cell & 1) + low + Math.clamp(in, 0, 1) * (high - low)) / 2;
	}
}
