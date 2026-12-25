package fr.scaddons.robotprinter;

import com.spacecraft.registry.ModBlocks;
import com.spacecraft.registry.ModCreativeTabs;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RobotPrinterMod implements ModInitializer {
    public static final String ID = "sc_robot_printer";
    public static final Logger LOG = LoggerFactory.getLogger(ID);
    /** Par case : SpaceCraft additionne les 12 cases. */
    public static final double MASSE_PAR_CASE_KG = 250;

    public static final Block STATION = bloc("robot_printer");
    public static final BlockEntityType<StationBlockEntity> STATION_ENTITE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("robot_printer"),
        FabricBlockEntityTypeBuilder.create(StationBlockEntity::new, STATION).build());
    public static final MenuType<StationMenu> MENU = Registry.register(BuiltInRegistries.MENU, id("robot_printer"), new MenuType<>(StationMenu::new, FeatureFlags.VANILLA_SET));

    public static Identifier id(String chemin) {
        return Identifier.fromNamespaceAndPath(ID, chemin);
    }

    private static Block bloc(String nom) {
        ResourceKey<Block> cle = ResourceKey.create(Registries.BLOCK, id(nom));
        Block bloc = Registry.register(BuiltInRegistries.BLOCK, cle, new StationBlock(BlockBehaviour.Properties.of().setId(cle)
            .noLootTable().mapColor(MapColor.COLOR_LIGHT_GRAY).requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(SoundType.METAL)
            .pushReaction(PushReaction.BLOCK).noOcclusion()
            .lightLevel(s -> s.getValue(StationBlock.VOYANT) == Phase.Voyant.ARRET ? 0 : 6)
            .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
        ResourceKey<Item> objet = ResourceKey.create(Registries.ITEM, id(nom));
        Registry.register(BuiltInRegistries.ITEM, objet, new BlockItem(bloc, new Item.Properties().setId(objet).useBlockDescriptionPrefix()));
        return bloc;
    }

    @Override
    public void onInitialize() {
        Fiche.initialiser();
        CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(o -> o.insertAfter(ModBlocks.PROJECTOR, STATION.asItem()));
        Session.initialiser();
        Carnet.initialiser();
        Memoire.initialiser();
        Reseau.initialiser();
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> Hologramme.oublier());
    }
}
