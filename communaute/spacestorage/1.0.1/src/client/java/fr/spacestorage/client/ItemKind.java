package fr.spacestorage.client;

import com.spacecraft.content.block.SEBlock;
import com.spacecraft.registry.ModItems;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Les types du tri, dans l'ordre d'affichage. Les objets des autres mods sont classés par leurs étiquettes communes. */
enum ItemKind {
	ORE(0xFFC4785A), MATERIAL(0xFFD6DCE4), COMPONENT(0xFFEE9E22), MACHINE(0xFF54B8E2), BLOCK(0xFF8D97A1), TOOL(0xFF9684E0), FOOD(0xFF7BCB6A), OTHER(0xFF59616B);

	final int color;

	ItemKind(int color) {
		this.color = color;
	}

	Component label() {
		return Component.translatable("gui.spacestorage.kind." + name().toLowerCase(java.util.Locale.ROOT));
	}

	static ItemKind of(ItemStack stack) {
		Item item = stack.getItem();
		String path = BuiltInRegistries.ITEM.getKey(item).getPath();
		if (ModItems.COMPONENTS.contains(item)) {
			return COMPONENT;
		}
		if (stack.has(DataComponents.MAX_DAMAGE) || stack.has(DataComponents.EQUIPPABLE) && !(item instanceof BlockItem) || stack.is(ConventionalItemTags.TOOLS)
			|| ModItems.CONSTRUCTION_TOOLS.contains(item) || ModItems.AMMO.contains(item) || item == ModItems.PAINT_GUN || item == ModItems.OXYGEN_BOTTLE
			|| item == ModItems.HYDROGEN_BOTTLE || stack.is(ItemTags.ARROWS)) {
			return TOOL;
		}
		if (stack.has(DataComponents.FOOD)) {
			return FOOD;
		}
		if (stack.is(ConventionalItemTags.ORES) || stack.is(ConventionalItemTags.RAW_MATERIALS) || path.startsWith("raw_") && path.endsWith("_block")) {
			return ORE;
		}
		if (stack.is(ConventionalItemTags.INGOTS) || stack.is(ConventionalItemTags.GEMS) || stack.is(ConventionalItemTags.DUSTS)
			|| stack.is(ConventionalItemTags.NUGGETS) || stack.is(ItemTags.COALS) || item == ModItems.REFINED_GRAVEL || path.endsWith("_wafer") || path.endsWith("_powder")) {
			return MATERIAL;
		}
		if (item instanceof BlockItem block) {
			return block.getBlock() instanceof SEBlock ? MACHINE : BLOCK;
		}
		return OTHER;
	}
}
