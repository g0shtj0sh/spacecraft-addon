package com.spacecraftcombat;

import com.spacecraftcombat.bridge.Internals;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.control.CombatActions;
import com.spacecraftcombat.control.CombatCommands;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.net.CombatNet;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceCraftCombat implements ModInitializer {
	public static final String MOD_ID = "spacecraft_combat";
	public static final Logger LOGGER = LoggerFactory.getLogger("SpaceCraft Combat");

	@Override
	public void onInitialize() {
		Internals.check();
		CombatConfig.load(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID), LOGGER::warn);
		CombatContent.initialize();
		CombatNet.initialize();
		FireControl.initialize();
		CombatActions.initialize();
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> CombatCommands.register(dispatcher));
	}
}
