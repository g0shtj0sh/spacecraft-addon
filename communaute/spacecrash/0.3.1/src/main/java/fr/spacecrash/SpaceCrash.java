package fr.spacecrash;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.spacecrash.wreck.Designs;
import fr.spacecrash.wreck.WreckPlacer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceCrash implements ModInitializer {
	public static final String MOD_ID = "spacecrash";
	public static final Logger LOGGER = LoggerFactory.getLogger("SpaceCrash");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		WreckSites.DONE.toString();
		ServerTickEvents.END_SERVER_TICK.register(WreckSites::tick);
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> commands(dispatcher));
	}

	private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("spacecrash")
			.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
			.then(Commands.literal("spawn")
				.then(Commands.argument("kind", StringArgumentType.word())
					.suggests((context, builder) -> SharedSuggestionProvider.suggest(Designs.KINDS, builder))
					.executes(SpaceCrash::spawn)))
			.then(Commands.literal("locate").executes(SpaceCrash::locate)));
	}

	/** /spacecrash spawn <modèle> : une épave à 30 blocs devant soi. */
	private static int spawn(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		String kind = StringArgumentType.getString(context, "kind");
		if (!Designs.KINDS.contains(kind)) {
			context.getSource().sendFailure(Component.literal("Modèle inconnu : " + kind + ". Choix : " + String.join(", ", Designs.KINDS)));
			return 0;
		}
		ServerPlayer player = context.getSource().getPlayerOrException();
		ServerLevel level = context.getSource().getLevel();
		Boolean environment = WreckSites.environment(level);
		boolean space = environment != null && environment;
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z);
		flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
		Vec3 target = player.position().add(flat.scale(30));
		BlockPos at = BlockPos.containing(target.x, player.getY(), target.z);
		WreckPlacer.Result result = WreckSites.spawn(level, kind, at, space, RandomSource.create());
		if (!result.placed()) {
			context.getSource().sendFailure(Component.literal("Impossible de poser l'épave : " + result.reason()));
			return 0;
		}
		context.getSource().sendSuccess(() -> Component.literal(Designs.label(kind) + " posé en " + result.at().toShortString()
			+ " (" + result.blocks() + " blocs, " + result.containers() + " conteneurs)"), true);
		return 1;
	}

	/** /spacecrash locate : l'épave la plus proche, visitée ou non. */
	private static int locate(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		ServerLevel level = context.getSource().getLevel();
		Boolean space = WreckSites.environment(level);
		if (space == null) {
			context.getSource().sendFailure(Component.literal("Pas d'épaves dans cette dimension."));
			return 0;
		}
		int size = WreckSites.cellSize(space);
		int cellX = Math.floorDiv(player.getBlockX(), size);
		int cellZ = Math.floorDiv(player.getBlockZ(), size);
		WreckSites.Site best = null;
		double bestDistance = Double.MAX_VALUE;
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				WreckSites.Site site = WreckSites.site(level, space, cellX + dx, cellZ + dz);
				if (site == null) {
					continue;
				}
				double distance = Math.hypot(site.x() - player.getX(), site.z() - player.getZ());
				if (distance < bestDistance) {
					bestDistance = distance;
					best = site;
				}
			}
		}
		if (best == null) {
			context.getSource().sendFailure(Component.literal("Aucune épave dans les environs."));
			return 0;
		}
		WreckSites.Site found = best;
		int distance = (int) bestDistance;
		String teleport = teleportCommand(level, space, player, found);
		MutableComponent link = Component.literal("[X " + found.x() + ", Z " + found.z() + "]").withStyle(style -> style
			.withColor(ChatFormatting.GREEN)
			.withUnderlined(true)
			.withClickEvent(new ClickEvent.RunCommand(teleport))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("Cliquer pour s'y téléporter"))));
		context.getSource().sendSuccess(() -> Component.literal(Designs.label(found.kind()) + " vers ").append(link)
			.append(Component.literal(" (à " + distance + " blocs)")), false);
		return distance;
	}

	/** La commande lancée par un clic : on arrive à 40 blocs au sud de l'épave, tourné vers elle. */
	public static String teleportCommand(ServerLevel level, boolean space, ServerPlayer player, WreckSites.Site found) {
		int tx = found.x();
		int tz = found.z() - 40;
		int ty;
		if (space) {
			ty = player.getBlockY();
		} else {
			level.getChunk(tx >> 4, tz >> 4);
			ty = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz) + 1;
		}
		return "/execute in " + level.dimension().identifier() + " run tp @s " + tx + " " + ty + " " + tz + " 0 15";
	}
}
