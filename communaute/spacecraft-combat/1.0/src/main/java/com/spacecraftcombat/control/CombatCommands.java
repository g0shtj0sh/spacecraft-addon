package com.spacecraftcombat.control;

import com.mojang.brigadier.CommandDispatcher;
import com.spacecraftcombat.SpaceCraftCombat;
import com.spacecraftcombat.combat.ShotSystem;
import com.spacecraftcombat.data.CombatConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Commandes d'administration : relecture des fichiers et mesures. */
public final class CombatCommands {
	private CombatCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("spacecraftcombat").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
			.then(Commands.literal("reload").executes(context -> reload(context.getSource())))
			.then(Commands.literal("status").executes(context -> status(context.getSource()))));
	}

	private static int reload(CommandSourceStack source) {
		List<String> problems = new ArrayList<>();
		boolean valid = CombatConfig.load(FabricLoader.getInstance().getConfigDir().resolve(SpaceCraftCombat.MOD_ID), problems::add);
		problems.forEach(problem -> source.sendFailure(Component.literal(problem)));
		if (valid) {
			source.sendSuccess(() -> Component.translatable("command.spacecraft_combat.reload"), true);
		}
		return valid ? 1 : 0;
	}

	private static int status(CommandSourceStack source) {
		FireControl control = FireControl.of(source.getLevel());
		ShotSystem shots = control.shots();
		source.sendSuccess(() -> Component.translatable("command.spacecraft_combat.status", control.domains().size(), shots.shots().size(),
			shots.interceptors().flying(), shots.departures(), shots.impacts(), shots.failures(), String.format(Locale.ROOT, "%.3f", shots.nanos() / 1e6)),
			false);
		return 1;
	}
}
