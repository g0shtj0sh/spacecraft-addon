package fr.spacebounty;

import com.mojang.serialization.Codec;
import java.util.HashSet;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceBounty implements ModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("SpaceBounty");
	public static final DataComponentType<UUID> BOUNTY = component("bounty", b -> b.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));
	public static final DataComponentType<Signal> SIGNAL = component("signal", b -> b.persistent(Signal.CODEC).networkSynchronized(Signal.STREAM));
	/** Les palets tombés au sol, retirés à la fin du tour. */
	private static final Set<Entity> FALLEN = new HashSet<>();
	static final Set<UUID> OPENING = new HashSet<>();
	public static final Item TRACKER = item("tracker");
	public static final Item TAG = item("tag");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("spacebounty", path);
	}

	private static <T> DataComponentType<T> component(String name, UnaryOperator<DataComponentType.Builder<T>> build) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id(name), build.apply(DataComponentType.builder()).build());
	}

	private static Item item(String name) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new BountyItem(new Item.Properties().setId(key).stacksTo(1).fireResistant()));
	}

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundPlay().register(BountyPayloads.Board.TYPE, BountyPayloads.Board.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BountyPayloads.Notice.TYPE, BountyPayloads.Notice.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BountyPayloads.Do.TYPE, BountyPayloads.Do.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(BountyPayloads.Do.TYPE, (payload, context) -> BountyService.handle(context.player(), payload));
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("primes").executes(context -> {
			// Une commande lancée pendant une autre attend son tour : on ouvre donc le menu juste après, pour pouvoir lire le solde.
			OPENING.add(context.getSource().getPlayerOrException().getUUID());
			return 1;
		})));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				BountyService.died(player, source);
			}
		});
		// Un palet ne se pose pas par terre : personne ne peut le ramasser, ni en garder deux. On en redemande un dans /primes.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.getItem().is(TRACKER)) {
				item.setNeverPickUp();
				FALLEN.add(item);
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((before, after, alive) -> BountyService.respawned(after));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> BountyService.joined(handler.player)));
		ServerLifecycleEvents.SERVER_STARTING.register(server -> BountyConfig.load());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> BountyService.forget());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (UUID id : OPENING) {
				ServerPlayer player = server.getPlayerList().getPlayer(id);
				if (player != null) {
					BountyService.show(player, true, "", true);
				}
			}
			OPENING.clear();
			FALLEN.forEach(Entity::discard);
			FALLEN.clear();
			if (server.getTickCount() % 20 == 0) {
				BountyService.tick(server);
			}
		});
	}
}
