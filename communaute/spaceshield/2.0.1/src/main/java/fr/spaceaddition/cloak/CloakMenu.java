package fr.spaceaddition.cloak;

import com.spacecraft.content.menu.BlockConfigMenu;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.logic.config.BlockConfigService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Le menu du camouflage : réglages, droits et état passent par ceux de SpaceCraft, seul l'écran est à nous. */
public final class CloakMenu extends BlockConfigMenu {
	public CloakMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	CloakMenu(int containerId, Inventory inventory, @Nullable CloakBlockEntity target) {
		super(CloakBlocks.MENU, containerId, inventory, target);
	}

	static MenuProvider provider(CloakBlockEntity cloak) {
		return new SimpleMenuProvider((containerId, inventory, player) -> new CloakMenu(containerId, inventory, cloak), cloak.terminalName());
	}

	static void open(ServerPlayer player, GridContext context, CloakBlockEntity cloak) {
		if (LogicPermissions.checkConfigure(player, context, cloak.gridPos()) && player.openMenu(provider(cloak)).isPresent()
			&& player.containerMenu instanceof CloakMenu menu) {
			BlockConfigService.sendState(player, menu);
		}
	}
}
