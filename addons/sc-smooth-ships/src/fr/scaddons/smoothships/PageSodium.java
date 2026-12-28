package fr.scaddons.smoothships;

import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Page du mod dans les options vidéo de Sodium. Chargée par Sodium seulement : sans lui, il reste la touche et le fichier. */
public final class PageSodium implements ConfigEntryPoint {
	@Override
	public void registerConfigLate(ConfigBuilder c) {
		c.registerOwnModOptions().addPage(c.createOptionPage().setName(texte("page"))
			.addOption(c.createBooleanOption(id("enabled")).setName(texte("enabled")).setTooltip(texte("enabled.tip"))
				.setStorageHandler(Reglages::ecrire).setDefaultValue(true)
				.setBinding(v -> Reglages.actif = v, () -> Reglages.actif))
			.addOption(c.createBooleanOption(id("any_shader_pack")).setName(texte("any_shader_pack")).setTooltip(texte("any_shader_pack.tip"))
				.setStorageHandler(Reglages::ecrire).setDefaultValue(false)
				.setBinding(v -> Reglages.tousPacks = v, () -> Reglages.tousPacks)));
	}

	private static Component texte(String cle) { return Component.translatable(SmoothShips.ID + "." + cle); }

	private static Identifier id(String nom) { return Identifier.fromNamespaceAndPath(SmoothShips.ID, nom); }
}
