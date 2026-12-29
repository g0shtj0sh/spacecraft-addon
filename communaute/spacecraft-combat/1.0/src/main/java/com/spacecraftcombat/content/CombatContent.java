package com.spacecraftcombat.content;

import com.spacecraft.combat.WeaponKind;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import com.spacecraft.content.block.multicell.MultiCellSpecs;
import com.spacecraft.registry.ModCreativeTabs;
import com.spacecraft.registry.ModItems;
import com.spacecraft.registry.ModSoundTypes;
import com.spacecraftcombat.SpaceCraftCombat;
import com.spacecraftcombat.control.DeviceBlockEntity;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.power.CreativeGeneratorBlockEntity;
import com.spacecraftcombat.weapon.CombatWeaponBlockEntity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

/** Blocs, munitions et block entities de l'addon. Les armes de base restent celles de SpaceCraft. */
public final class CombatContent {
	public static final String DISTRIBUTOR = "power_distributor";
	public static final String RELAY = "load_shedding_relay";
	public static final String CREATIVE_GENERATOR = "creative_generator";
	public static final String ANTI_EMP = "anti_emp_turret";

	/** Munition d'une arme : objet, coups par objet et objets gardés dans l'arme. */
	public record Ammo(Item item, int rounds, int buffer) {
	}

	private static final Map<String, CombatBlock> BLOCKS = new LinkedHashMap<>();
	private static final Map<String, Ammo> AMMO = new LinkedHashMap<>();
	private static final List<Item> ITEMS = new ArrayList<>();
	private static @Nullable Ammo antiEmpAmmo;

	public static BlockEntityType<CombatWeaponBlockEntity> weaponType;
	public static BlockEntityType<AntiEmpBlockEntity> antiEmpType;
	public static BlockEntityType<DeviceBlockEntity> deviceType;
	public static BlockEntityType<CreativeGeneratorBlockEntity> generatorType;

	private CombatContent() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(SpaceCraftCombat.MOD_ID, path);
	}

	public static void initialize() {
		ammo("heavy_machinegun", "heavy_rounds", 60, 2, 16);
		ammo("autocannon", "autocannon_shells", 35, 2, 16);
		ammo("heavy_cannon", "heavy_shell", 1, 8, 32);
		ammo("flak", "flak_cartridge", 1, 8, 32);
		ammo("railgun", "piercing_shell", 1, 2, 16);
		ammo("artillery", "explosive_shell", 1, 4, 16);
		ammo("light_missile", "light_missile_round", 1, 4, 16);
		ammo("heavy_missile", "heavy_missile_round", 1, 2, 4);
		ammo("torpedo", "torpedo_round", 1, 2, 2);
		antiEmpAmmo = new Ammo(item("anti_emp_cartridge", 8), 1, 4);

		for (WeaponBody body : WeaponBody.all().values()) {
			block(body.id(), CombatBlock.Role.WEAPON, body.shape().spec(), MapColor.METAL);
		}
		block(ANTI_EMP, CombatBlock.Role.ANTI_EMP, WeaponBody.Shape.SMALL.spec(), MapColor.METAL);
		block(DISTRIBUTOR, CombatBlock.Role.DEVICE, WeaponBody.Shape.SMALL.console(), MapColor.COLOR_CYAN);
		block(RELAY, CombatBlock.Role.DEVICE, WeaponBody.Shape.CELL.console(), MapColor.COLOR_ORANGE);
		for (String computer : Catalog.COMPUTER_IDS) {
			block(computer, CombatBlock.Role.DEVICE,
				(computer.endsWith("military") ? WeaponBody.Shape.WIDE : WeaponBody.Shape.CELL).console(), MapColor.COLOR_LIGHT_BLUE);
		}
		block(CREATIVE_GENERATOR, CombatBlock.Role.GENERATOR, MultiCellSpecs.SMALL_REACTOR, MapColor.METAL);

		weaponType = type("weapon", CombatWeaponBlockEntity::new, CombatBlock.Role.WEAPON);
		antiEmpType = type("anti_emp_turret", AntiEmpBlockEntity::new, CombatBlock.Role.ANTI_EMP);
		deviceType = type("device", DeviceBlockEntity::new, CombatBlock.Role.DEVICE);
		generatorType = type(CREATIVE_GENERATOR, CreativeGeneratorBlockEntity::new, CombatBlock.Role.GENERATOR);

		CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(output -> {
			BLOCKS.values().forEach(output::accept);
			ITEMS.forEach(output::accept);
		});
	}

	private static Item item(String name, int stack) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().stacksTo(stack).setId(key)));
		ITEMS.add(item);
		return item;
	}

	private static void ammo(String weapon, String name, int rounds, int buffer, int stack) {
		AMMO.put(weapon, new Ammo(item(name, stack), rounds, buffer));
	}

	private static void block(String name, CombatBlock.Role role, MultiCellSpec spec, MapColor color) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
		BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().noLootTable().mapColor(color).instrument(NoteBlockInstrument.IRON_XYLOPHONE)
			.requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(ModSoundTypes.METAL).pushReaction(PushReaction.BLOCK).noOcclusion().setId(key);
		CombatBlock block = Registry.register(BuiltInRegistries.BLOCK, key, new CombatBlock(properties, name, role, spec));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id(name));
		Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(itemKey)));
		BLOCKS.put(name, block);
	}

	private static <T extends BlockEntity> BlockEntityType<T> type(String name, FabricBlockEntityTypeBuilder.Factory<T> factory, CombatBlock.Role role) {
		Block[] blocks = BLOCKS.values().stream().filter(block -> block.role() == role).toArray(Block[]::new);
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id(name), FabricBlockEntityTypeBuilder.create(factory, blocks).build());
	}

	public static Map<String, CombatBlock> blocks() {
		return BLOCKS;
	}

	public static CombatBlock block(String id) {
		return BLOCKS.get(id);
	}

	/** Munition d'une arme du catalogue, null si elle est électrique. */
	public static @Nullable Ammo ammo(String weapon) {
		return switch (weapon) {
			case "gatling" -> new Ammo(ModItems.GATLING_AMMO, 100, WeaponKind.GATLING.definition().bufferItems());
			case "standard_missile" -> new Ammo(ModItems.MISSILE, 1, 2);
			default -> AMMO.get(weapon);
		};
	}

	public static Ammo antiEmpAmmo() {
		return antiEmpAmmo;
	}
}
