package com.spacecraftmobs;

import com.spacecraftmobs.compat.Hulls;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

import java.util.LinkedHashMap;
import java.util.Map;

public final class SpaceCraftMobs implements ModInitializer {
	public static final String MODID = "spacecraft_mobs";
	public static final Map<MobKind, EntityType<SpaceMob>> TYPES = new LinkedHashMap<>();
	/** Boîtes du corps du Mangeur maxi. */
	public static final EntityType<MaxiPart> MAXI_PART = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("mangeur_de_coque_maxi_corps"),
			EntityType.Builder.<MaxiPart>of(MaxiPart::new, MobCategory.MISC).sized(20, 20).noSave().noSummon().fireImmune().clientTrackingRange(16).updateInterval(20)
					.build(ResourceKey.create(Registries.ENTITY_TYPE, id("mangeur_de_coque_maxi_corps"))));
	public static final Map<MobKind, Item> EGGS = new LinkedHashMap<>();

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MODID, path);
	}

	@Override
	public void onInitialize() {
		MobSounds.initialize();
		Hulls.initialize();
		Toxic.initialize();
		MaxiCensus.initialize();
		BeantWatch.initialize();
		Olivine.initialize();
		Vigil.initialize();
		Swarm.initialize();
		LaserRifle.initialize();

		for (MobKind kind : MobKind.ALL) {
			boolean eater = kind == MobKind.MANGEUR_JEUNE || kind == MobKind.MANGEUR_EVOLUE, hunter = kind == MobKind.PALLASTRE;
			EntityType.Builder<SpaceMob> builder = EntityType.Builder.<SpaceMob>of((entityType, level) ->
							kind == MobKind.MANGEUR_OEUF ? new HullEgg(entityType, level, kind) : eater ? new HullEater(entityType, level, kind) : hunter ? new Pallastre(entityType, level, kind) : kind == MobKind.MANGEUR_MAXI ? new Maxi(entityType, level, kind) : kind == MobKind.BEANT ? new Beant(entityType, level, kind) : kind == MobKind.TROU_NOIR ? new Beant.BlackHole(entityType, level, kind) : new SpaceMob(entityType, level, kind), eater || hunter || kind == MobKind.MANGEUR_MAXI ? MobCategory.MONSTER : MobCategory.MISC)
					.sized(kind.width(), kind.height())
					.clientTrackingRange(eater || hunter || kind == MobKind.MANGEUR_OEUF ? 10 : 32)
					.updateInterval(eater || hunter || kind == MobKind.MANGEUR_MAXI ? 2 : 20);

			// Seul le Pallastre a un butin : data/spacecraft_mobs/loot_table/entities/pallastre.json.
			if (!hunter)
				builder.noLootTable();

			// Les flammes des propulseurs brûlent les mangeurs de coque.
			if (!eater && kind != MobKind.MANGEUR_OEUF)
				builder.fireImmune();

			EntityType<SpaceMob> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, id(kind.id()),
					builder.build(ResourceKey.create(Registries.ENTITY_TYPE, id(kind.id()))));
			boolean evolved = kind == MobKind.MANGEUR_EVOLUE;
			var attributes = Mob.createMobAttributes().add(Attributes.SCALE, kind.scale());

			if (eater)
				attributes.add(Attributes.MAX_HEALTH, evolved ? 40 : 14).add(Attributes.ARMOR, evolved ? 10 : 2);

			if (kind == MobKind.MANGEUR_MAXI)
				attributes.add(Attributes.MAX_HEALTH, 800).add(Attributes.ARMOR, 12).add(Attributes.KNOCKBACK_RESISTANCE, 1);

			if (hunter)
				attributes.add(Attributes.MAX_HEALTH, Pallastre.HEALTH).add(Attributes.ARMOR, Pallastre.ARMOR).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.5);

			if (kind == MobKind.MANGEUR_OEUF)
				attributes.add(Attributes.MAX_HEALTH, 8);

			FabricDefaultAttributeRegistry.register(type, attributes);
			TYPES.put(kind, type);

			Identifier eggId = id(kind.id() + "_spawn_egg");
			EGGS.put(kind, Registry.register(BuiltInRegistries.ITEM, eggId,
					new SpawnEggItem(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, eggId)).spawnEgg(type))));
		}

		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("mobs"), FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup." + MODID + ".mobs"))
				.icon(() -> new ItemStack(EGGS.get(MobKind.MANGEUR_MAXI)))
				.displayItems((parameters, output) -> {
					EGGS.values().forEach(output::accept);
					ItemStack rifle = new ItemStack(LaserRifle.ITEM);
					rifle.set(LaserRifle.AMMO, LaserRifle.CELL);
					output.accept(rifle);
				})
				.build());
	}
}
