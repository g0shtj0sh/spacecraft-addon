package fr.spacebounty.client;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

/** Le skin d'un joueur : celui de la partie s'il est connecté, sinon celui de son compte. */
final class Skins {
	private Skins() {
	}

	static PlayerSkin of(ResolvableProfile profile, PlayerSkinRenderCache cache) {
		var connection = Minecraft.getInstance().getConnection();
		var known = connection == null ? null : connection.getPlayerInfo(profile.partialProfile().id());
		return known != null ? known.getSkin() : cache.getOrDefault(profile).playerSkin();
	}

	static PlayerSkin of(UUID id) {
		return of(ResolvableProfile.createUnresolved(id), Minecraft.getInstance().playerSkinRenderCache());
	}
}
