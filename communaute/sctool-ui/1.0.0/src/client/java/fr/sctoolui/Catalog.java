package fr.sctoolui;

import com.spacecraft.client.construction.ConstructionPaletteScreen;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Les blocs du menu, relus à chaque ouverture. On les demande au menu d'origine, jamais affiché : un addon qui y ajoute, y cache ou
 * y déplace un bloc est donc suivi ici sans rien faire.
 */
final class Catalog {
	record Family(Component name, List<Block> blocks) {
	}

	/** Assez grand pour que le menu d'origine montre tout sans défiler. */
	private static final int HUGE = 100_000;

	final List<Family> families = new ArrayList<>();
	private final Map<Block, ConstructionDefinition> definitions = new HashMap<>();
	final ConstructionPaletteScreen original;

	Catalog(InteractionHand hand) {
		original = new ConstructionPaletteScreen(hand);
		original.init(HUGE, HUGE);
		record Place(ConstructionDefinitions.Entry entry, double[] at) {
		}
		List<Place> places = new ArrayList<>();
		for (ConstructionDefinitions.Entry entry : ConstructionDefinitions.declared()) {
			definitions.put(entry.block(), entry.definition());
			double[] at = entry.isLeader() ? original.cellCenter(entry.block()) : null;
			if (at != null) {
				places.add(new Place(entry, at));
			}
		}
		places.sort(Comparator.<Place>comparingDouble(place -> place.at[1]).thenComparingDouble(place -> place.at[0]));
		Map<ConstructionDefinitions.Category, List<Block>> sorted = new LinkedHashMap<>();
		for (Place place : places) {
			sorted.computeIfAbsent(place.entry.category(), category -> new ArrayList<>()).add(place.entry.block());
		}
		sorted.forEach((category, blocks) -> families.add(new Family(name(category), blocks)));
	}

	/** Une catégorie ajoutée par un addon sans traduction garde un nom lisible. */
	private static Component name(ConstructionDefinitions.Category category) {
		String id = category.name().toLowerCase(Locale.ROOT), key = "gui.spacecraft.palette.category." + id;
		return Language.getInstance().has(key) ? Component.translatable(key)
			: Component.literal(id.substring(0, 1).toUpperCase(Locale.ROOT) + id.substring(1).replace('_', ' '));
	}

	@Nullable ConstructionDefinition definition(Block block) {
		ConstructionDefinition definition = definitions.get(block);
		return definition != null ? definition : ConstructionDefinitions.get(block);
	}

	/** La catégorie d'un bloc ou de sa tête de groupe, ou −1. */
	int familyOf(@Nullable Block block) {
		Block leader = block == null ? null : ConstructionDefinitions.leader(block);
		for (int i = 0; i < families.size(); i++) {
			if (families.get(i).blocks.contains(block) || families.get(i).blocks.contains(leader)) {
				return i;
			}
		}
		return -1;
	}

	/** Le clic droit d'un autre addon sur ce bloc (les styles des trappes de SpaceDeco). Vrai s'il en a fait quelque chose. */
	boolean rightClick(Block block) {
		double[] at = original.cellCenter(block);
		return at != null && original.mouseClicked(new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(1, 0)), false);
	}
}
