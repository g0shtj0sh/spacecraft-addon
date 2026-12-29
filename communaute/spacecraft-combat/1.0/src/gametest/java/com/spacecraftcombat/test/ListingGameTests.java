package com.spacecraftcombat.test;

import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.ship.physics.BlockMass;
import com.spacecraftcombat.content.CombatContent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;

/** Relève les PV et masses réellement chargés, et vérifie que chaque bloc de l'addon est constructible. */
public class ListingGameTests {
	@GameTest
	public void definitions(GameTestHelper helper) throws IOException {
		StringBuilder text = new StringBuilder("| Bloc | PV | Masse (kg) |\n|---|---:|---:|\n");
		for (Block block : BuiltInRegistries.BLOCK) {
			var definition = ConstructionDefinitions.get(block.defaultBlockState());
			if (definition != null) {
				text.append(String.format(Locale.ROOT, "| `%s` | %.0f | %.0f |%n", BuiltInRegistries.BLOCK.getKey(block), (double) definition.maxIntegrity(),
					BlockMass.of(block.defaultBlockState())));
			}
		}
		Files.writeString(Path.of("definitions.md"), text.toString().replace("\r", ""));
		CombatContent.blocks().forEach((id, block) -> {
			var definition = ConstructionDefinitions.get(block.defaultBlockState());
			helper.assertTrue(definition != null && definition.maxIntegrity() > 0, id + " constructible");
		});
		helper.succeed();
	}

	/** Une fabrication donne quatre cartouches anti-IEM, sans platine : se défendre doit rester abordable. */
	@GameTest
	public void antiEmpCartridgeRecipe(GameTestHelper helper) {
		var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
			net.minecraft.resources.Identifier.fromNamespaceAndPath("spacecraft_combat", "assembling/anti_emp_cartridge"));
		var recipe = com.spacecraft.content.recipe.MachineRecipes.assembling(helper.getLevel(), key);
		helper.assertTrue(recipe != null, "recette chargée");
		helper.assertTrue(recipe.value().result().create().getCount() == 4, "quatre cartouches");
		helper.assertTrue(recipe.value().ingredients().size() == 4, "fer, nickel, silicium, magnésium");
		helper.succeed();
	}
}
