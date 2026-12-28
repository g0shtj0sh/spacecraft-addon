package fr.spacetractor;

import com.spacecraft.content.menu.BlockConfigMenu;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.logic.config.BlockConfigService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Le menu du rayon : les réglages, les droits et l'état passent par ceux de SpaceCraft, seul l'écran est à nous. */
public final class TractorMenu extends BlockConfigMenu {
	public TractorMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	TractorMenu(int containerId, Inventory inventory, @Nullable TractorBlockEntity target) {
		super(TractorBlocks.MENU, containerId, inventory, target);
	}

	static MenuProvider provider(TractorBlockEntity beam) {
		return new SimpleMenuProvider((containerId, inventory, player) -> new TractorMenu(containerId, inventory, beam), beam.terminalName());
	}

	static void open(ServerPlayer player, GridContext context, TractorBlockEntity beam) {
		if (LogicPermissions.checkConfigure(player, context, beam.gridPos()) && player.openMenu(provider(beam)).isPresent()
			&& player.containerMenu instanceof TractorMenu menu) {
			BlockConfigService.sendState(player, menu);
		}
	}
}
