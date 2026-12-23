package fr.scaddons.medical;

import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.core.definition.ConstructionDefinitions.Category;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.registry.ModCreativeTabs;
import com.spacecraft.registry.ModItems;
import fr.scaddons.socle.construction.Fiches;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MedicalMod implements ModInitializer {
    public static final String ID = "sc_medical";
    public static final Logger LOG = LoggerFactory.getLogger(ID);
    /** Par case : SpaceCraft additionne les cases. MEDICAL fait donc 4 500 kg et SUIT 1 500 kg. */
    private static final double MASSE_PAR_CASE_KG = 250;

    public static final Block MEDICAL = bloc("medical", MedicalBlock::new, MedicalBlock::lumiere);
    public static final Block SUIT = bloc("suit", SuitBlock::new, s -> 0);
    public static final BlockEntityType<MedicalBlockEntity> MEDICAL_ENTITE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("medical"),
        FabricBlockEntityTypeBuilder.create(MedicalBlockEntity::new, MEDICAL).build());
    public static final BlockEntityType<SuitBlockEntity> SUIT_ENTITE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("suit"),
        FabricBlockEntityTypeBuilder.create(SuitBlockEntity::new, SUIT).build());
    public static final MenuType<SalleMenu> MENU = Registry.register(BuiltInRegistries.MENU, id("medical"), new MenuType<>(SalleMenu::new, FeatureFlags.VANILLA_SET));
    /** Annoncé par un serveur qui a l'addon : le client sait alors que la tenue se choisit au vestiaire. */
    public static final CustomPacketPayload.Type<Fiches.Annonce> CANAL = Fiches.canal(ID);

    public static Identifier id(String chemin) {
        return Identifier.fromNamespaceAndPath(ID, chemin);
    }

    private static Block bloc(String nom, Function<BlockBehaviour.Properties, Block> classe, ToIntFunction<BlockState> lumiere) {
        ResourceKey<Block> cle = ResourceKey.create(Registries.BLOCK, id(nom));
        Block bloc = Registry.register(BuiltInRegistries.BLOCK, cle, classe.apply(BlockBehaviour.Properties.of().setId(cle)
            .noLootTable().mapColor(MapColor.COLOR_LIGHT_GRAY).requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(SoundType.METAL)
            .pushReaction(PushReaction.BLOCK).noOcclusion().lightLevel(lumiere)
            .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
        ResourceKey<Item> objet = ResourceKey.create(Registries.ITEM, id(nom));
        Registry.register(BuiltInRegistries.ITEM, objet, new BlockItem(bloc, new Item.Properties().setId(objet).useBlockDescriptionPrefix()));
        return bloc;
    }

    @Override
    public void onInitialize() {
        Fiches.ajouter(new Fiches.Fiche(MEDICAL, Category.LIFE_SUPPORT, 22.0F, List.of(
            new ComponentGroup(ModItems.INTERIOR_PLATE, 16), new ComponentGroup(ModItems.CONSTRUCTION_COMPONENT, 6), new ComponentGroup(ModItems.METAL_GRID, 4),
            new ComponentGroup(ModItems.SMALL_STEEL_TUBE, 2), new ComponentGroup(ModItems.LARGE_STEEL_TUBE, 2), new ComponentGroup(ModItems.DISPLAY, 2),
            new ComponentGroup(ModItems.COMPUTER, 2), new ComponentGroup(ModItems.MEDICAL_COMPONENT, 3)),
            ModBlocks.MEDICAL_ROOM, MASSE_PAR_CASE_KG, null, CANAL));
        Fiches.ajouter(new Fiches.Fiche(SUIT, Category.LIFE_SUPPORT, 8.0F, List.of(
            new ComponentGroup(ModItems.INTERIOR_PLATE, 8), new ComponentGroup(ModItems.CONSTRUCTION_COMPONENT, 2), new ComponentGroup(ModItems.METAL_GRID, 2),
            new ComponentGroup(ModItems.SMALL_STEEL_TUBE, 2), new ComponentGroup(ModItems.DISPLAY, 1), new ComponentGroup(ModItems.COMPUTER, 1)),
            ModBlocks.MEDICAL_ROOM, MASSE_PAR_CASE_KG, null, CANAL));
        CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(o -> o.insertAfter(ModBlocks.MEDICAL_ROOM, MEDICAL.asItem(), SUIT.asItem()));
        Vestiaire.initialiser();
    }
}
