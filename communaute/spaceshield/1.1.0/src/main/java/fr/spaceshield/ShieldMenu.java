package fr.spaceshield;

import com.spacecraft.content.menu.BlockConfigMenu;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.logic.config.BlockConfigService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Le menu du bouclier : les réglages, les droits et l'état passent par ceux de SpaceCraft, seul l'écran est à nous. */
public final class ShieldMenu extends BlockConfigMenu {
	public ShieldMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	ShieldMenu(int containerId, Inventory inventory, @Nullable ShieldBlockEntity target) {
		super(ShieldBlocks.MENU, containerId, inventory, target);
	}

	static MenuProvider provider(ShieldBlockEntity shield) {
		return new SimpleMenuProvider((containerId, inventory, player) -> new ShieldMenu(containerId, inventory, shield), shield.terminalName());
	}

	static void open(ServerPlayer player, GridContext context, ShieldBlockEntity shield) {
		if (LogicPermissions.checkConfigure(player, context, shield.gridPos()) && player.openMenu(provider(shield)).isPresent()
			&& player.containerMenu instanceof ShieldMenu menu) {
			BlockConfigService.sendState(player, menu);
		}
	}
}
