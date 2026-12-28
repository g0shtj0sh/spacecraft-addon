package fr.spacedeco;

import fr.spacedeco.neon.NeonBlocks;
import fr.spacedeco.trap.TrapBlocks;
import fr.spacedeco.trap.TrapStyle;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** L'onglet créatif du mod. */
final class DecoTab {
	private DecoTab() {
	}

	static void initialize() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, SpaceDeco.id("main"), FabricCreativeModeTab.builder()
			.title(Component.literal("SpaceDeco"))
			.icon(() -> new ItemStack(TrapBlocks.get(TrapStyle.LENS, 2)))
			.displayItems((parameters, output) -> {
				TrapBlocks.all().forEach(output::accept);
				NeonBlocks.all().forEach(output::accept);
			}).build());
	}
}
