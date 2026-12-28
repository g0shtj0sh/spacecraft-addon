package fr.spacedeco.neon;

import com.spacecraft.content.menu.BlockConfigMenu;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.logic.config.BlockConfigService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Le menu d'une enseigne : droits, envoi et état passent par ceux de SpaceCraft, seul l'écran est à nous. */
public final class SignMenu extends BlockConfigMenu {
	public SignMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	private SignMenu(int containerId, Inventory inventory, @Nullable SignBlockEntity target) {
		super(NeonBlocks.SIGN_MENU, containerId, inventory, target);
	}

	static MenuProvider provider(SignBlockEntity sign) {
		return new SimpleMenuProvider((containerId, inventory, player) -> new SignMenu(containerId, inventory, sign), sign.terminalName());
	}

	static void open(ServerPlayer player, GridContext context, SignBlockEntity sign) {
		if (LogicPermissions.checkConfigure(player, context, sign.gridPos()) && player.openMenu(provider(sign)).isPresent()
			&& player.containerMenu instanceof SignMenu menu) {
			BlockConfigService.sendState(player, menu);
		}
	}
}
