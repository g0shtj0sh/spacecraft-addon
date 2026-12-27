package fr.spaceradar;

import com.spacecraft.content.menu.BlockConfigMenu;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.logic.config.BlockConfigService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** Le menu du radar : les réglages, les droits et l'état passent par ceux de SpaceCraft, seul l'écran est à nous. */
public final class RadarMenu extends BlockConfigMenu {
	public RadarMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	RadarMenu(int containerId, Inventory inventory, @Nullable RadarBlockEntity target) {
		super(RadarBlocks.MENU, containerId, inventory, target);
	}

	static MenuProvider provider(RadarBlockEntity radar) {
		return new SimpleMenuProvider((containerId, inventory, player) -> new RadarMenu(containerId, inventory, radar), radar.terminalName());
	}

	static void open(ServerPlayer player, GridContext context, RadarBlockEntity radar) {
		if (LogicPermissions.checkConfigure(player, context, radar.gridPos()) && player.openMenu(provider(radar)).isPresent()
			&& player.containerMenu instanceof RadarMenu menu) {
			BlockConfigService.sendState(player, menu);
			radar.greet(player, context);
		}
	}
}
