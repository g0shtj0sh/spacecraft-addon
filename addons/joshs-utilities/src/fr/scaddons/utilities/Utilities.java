package fr.scaddons.utilities;
import com.spacecraft.core.definition.ConstructionDefinitions.Category;
import java.util.*;
import java.util.function.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.*;
import org.slf4j.*;

public final class Utilities implements ModInitializer {
    public static final String ID = "joshs_utilities"; public static final Logger LOG = LoggerFactory.getLogger(ID);
    /** Un bloc à nous pour la palette de SpaceCraft : catégorie, temps de soudure, masse (kg), composants. */
    public record Fiche(Block bloc, Category categorie, float secondes, double masse, Map<String, Integer> composants) { }
    public static final Map<Block, Fiche> FICHES = new LinkedHashMap<>();

    public static final Block CHAMP_RAIL = bloc("force_field_rail", RailBlock::new, Category.LIFE_SUPPORT, 3, 60, Map.of("steel_plate", 2, "small_steel_tube", 1, "display", 0, "superconductor", 1));
    public static final Block CHAMP = bloc("force_field_controller", p -> new ModuleBlock(p, ChampEntite::new, ModuleBlock.Raccord.AUCUN, 8), Category.LIFE_SUPPORT, 8, 150, Map.of("steel_plate", 4, "computer", 4, "display", 1, "superconductor", 2));
    public static final Block STOCKAGE = bloc("central_storage", p -> new GrosModule.Raccorde(p, GrosModule.armoire(), StockageEntite::new), Category.LOGISTICS, 10, 300, Map.of("steel_plate", 10, "computer", 8, "display", 2, "motor", 2));
    public static final Block ASPIRATEUR = bloc("vacuum", p -> new ModuleBlock(p, AspirateurEntite::new, ModuleBlock.Raccord.DOS_ET_COTES), Category.LOGISTICS, 8, 250, Map.of("steel_plate", 6, "motor", 4, "large_steel_tube", 2, "computer", 2));
    public static final Block BOUCHE = bloc("vacuum_vent", p -> new ModuleBlock(p, BoucheEntite::new, ModuleBlock.Raccord.DOS, 5), Category.LOGISTICS, 3, 40, Map.of("interior_plate", 3, "small_steel_tube", 2, "motor", 1));
    public static final Block BOUCLIER = bloc("shield_generator", p -> new GrosModule(p, GrosModule.bouclier(), BouclierEntite::new), Category.WEAPONS, 40, 2400, Map.of("steel_plate", 40, "superconductor", 20, "power_cell", 12, "computer", 20, "display", 1));
    /** Remplacés par ceux de SpaceCraft 0.4.0 : hors du menu de construction, mais ceux déjà posés marchent, se soudent, se réparent et se démontent comme avant. Ne jamais les désenregistrer : ils disparaîtraient des mondes. */
    public static final java.util.Set<Block> ANCIENS = java.util.Set.of(CHAMP_RAIL, CHAMP, BOUCLIER);
    public static final Block CAMOUFLAGE = bloc("cloak_generator", p -> new GrosModule(p, GrosModule.camouflage(), CamouflageEntite::new), Category.UTILITY, 40, 1800, Map.of("steel_plate", 30, "superconductor", 16, "bulletproof_glass", 12, "computer", 24, "display", 1));
    public static final Block SONO = bloc("sound_station", SonoBlock::new, Category.UTILITY, 6, 90, Map.of("steel_plate", 3, "computer", 4, "display", 1, "radio_component", 2));
    public static final Block HAUT_PARLEUR = bloc("loudspeaker", p -> new ModuleBlock(p, HautParleurEntite::new, ModuleBlock.Raccord.AUCUN), Category.UTILITY, 4, 70, Map.of("steel_plate", 3, "small_steel_tube", 1, "motor", 1, "radio_component", 1));
    public static final Block JUKEBOX = bloc("jukebox", JukeboxBlock::new, Category.UTILITY, 8, 160, Map.of("steel_plate", 6, "computer", 4, "display", 2, "radio_component", 2));
    public static final Block ENCEINTE = bloc("jukebox_speaker", p -> new ModuleBlock(p, EnceinteEntite::new, ModuleBlock.Raccord.AUCUN, 11), Category.UTILITY, 3, 30, Map.of("interior_plate", 2, "motor", 1, "radio_component", 1));

    public static final BlockEntityType<JukeboxEntite> T_JUKEBOX = entite("jukebox", JukeboxEntite::new, JUKEBOX);
    public static final BlockEntityType<EnceinteEntite> T_ENCEINTE = entite("jukebox_speaker", EnceinteEntite::new, ENCEINTE);
    public static final BlockEntityType<ChampEntite> T_CHAMP = entite("force_field_controller", ChampEntite::new, CHAMP);
    public static final BlockEntityType<StockageEntite> T_STOCKAGE = entite("central_storage", StockageEntite::new, STOCKAGE);
    public static final BlockEntityType<AspirateurEntite> T_ASPIRATEUR = entite("vacuum", AspirateurEntite::new, ASPIRATEUR);
    public static final BlockEntityType<BoucheEntite> T_BOUCHE = entite("vacuum_vent", BoucheEntite::new, BOUCHE);
    public static final BlockEntityType<BouclierEntite> T_BOUCLIER = entite("shield_generator", BouclierEntite::new, BOUCLIER);
    public static final BlockEntityType<CamouflageEntite> T_CAMOUFLAGE = entite("cloak_generator", CamouflageEntite::new, CAMOUFLAGE);
    public static final BlockEntityType<SonoEntite> T_SONO = entite("sound_station", SonoEntite::new, SONO);
    public static final BlockEntityType<HautParleurEntite> T_HAUT_PARLEUR = entite("loudspeaker", HautParleurEntite::new, HAUT_PARLEUR);

    public static Identifier id(String s) { return Identifier.fromNamespaceAndPath(ID, s); }
    private static Block bloc(String nom, Function<BlockBehaviour.Properties, Block> f, Category c, float s, double kg, Map<String, Integer> composants) {
        ResourceKey<Block> cle = ResourceKey.create(Registries.BLOCK, id(nom));
        Block b = Registry.register(BuiltInRegistries.BLOCK, cle, f.apply(BlockBehaviour.Properties.of().setId(cle).noLootTable().mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(3.5F, 6F)
            .sound(SoundType.METAL).pushReaction(PushReaction.BLOCK).noOcclusion().isValidSpawn((a, l, p, e) -> false).isRedstoneConductor((a, l, p) -> false).isSuffocating((a, l, p) -> false)));
        ResourceKey<Item> o = ResourceKey.create(Registries.ITEM, id(nom)); Registry.register(BuiltInRegistries.ITEM, o, new BlockItem(b, new Item.Properties().setId(o).useBlockDescriptionPrefix()));
        FICHES.put(b, new Fiche(b, c, s, kg, composants)); return b;
    }
    private static <T extends BlockEntity> BlockEntityType<T> entite(String nom, FabricBlockEntityTypeBuilder.Factory<T> f, Block b) {
        return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id(nom), FabricBlockEntityTypeBuilder.create(f, b).build());
    }
    @Override public void onInitialize() { Reglages.lire(); net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(s -> ChocEnCours.vider()); Envois.initialiser(); ModuleMenu.initialiser(); JukeboxEnvois.initialiser(); ChampEntite.initialiser(); }
}
