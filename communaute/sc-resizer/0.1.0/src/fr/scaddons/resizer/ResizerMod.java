package fr.scaddons.resizer;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.registry.ModCreativeTabs;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Pentes, coins et escaliers à taille réglable, posés avec l'outil de construction de SpaceCraft. */
public final class ResizerMod implements ModInitializer {
    public static final String ID = "sc_resizer";
    public static final Logger LOG = LoggerFactory.getLogger("Resizer");
    /** Armures réglables ; la vitre est laissée de côté pour ménager le budget d'états. */
    public static final List<ArmorMaterial> MATERIAUX = List.of(ArmorMaterial.LIGHT, ArmorMaterial.HEAVY);
    private static final Map<ArmorMaterial, TrancheBlock[]> TRANCHES = new EnumMap<>(ArmorMaterial.class);
    public static final EscalierBlock ESCALIER;

    static {
        for (ArmorMaterial m : MATERIAUX) {
            TrancheBlock[] blocs = new TrancheBlock[Catalogue.CLASSES];
            for (int i = 0; i < blocs.length; i++) {
                int classe = i;
                blocs[i] = enregistrer(m.prefix() + "_armor_slice_" + (i + 1), p -> TrancheBlock.creer(p.mapColor(m.mapColor()).sound(m.sound())
                    .strength(m.hardness(), m.resistance()).forceSolidOn(), m, classe));
            }
            TRANCHES.put(m, blocs);
        }
        ESCALIER = enregistrer("deck_stairs", p -> new EscalierBlock(p.mapColor(MapColor.METAL).sound(SoundType.METAL).strength(5, 600).noOcclusion()
            .isRedstoneConductor((s, l, q) -> false).isSuffocating((s, l, q) -> false).isViewBlocking((s, l, q) -> false)));
        ResourceKey<Item> objet = ResourceKey.create(Registries.ITEM, id("deck_stairs"));
        Registry.register(BuiltInRegistries.ITEM, objet, new BlockItem(ESCALIER, new Item.Properties().setId(objet).useBlockDescriptionPrefix()));
    }

    private static <T extends Block> T enregistrer(String nom, Function<BlockBehaviour.Properties, T> bloc) {
        ResourceKey<Block> cle = ResourceKey.create(Registries.BLOCK, id(nom));
        return Registry.register(BuiltInRegistries.BLOCK, cle, bloc.apply(BlockBehaviour.Properties.of().setId(cle).noLootTable()
            .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, p, e) -> false)));
    }

    public static Identifier id(String chemin) {
        return Identifier.fromNamespaceAndPath(ID, chemin);
    }

    public static TrancheBlock tranche(ArmorMaterial m, int classe) {
        return TRANCHES.get(m)[classe];
    }

    public static List<TrancheBlock> tranches() {
        List<TrancheBlock> l = new ArrayList<>();
        for (TrancheBlock[] b : TRANCHES.values()) l.addAll(List.of(b));
        return l;
    }

    public static Tranche de(BlockState s) {
        return s.getBlock() instanceof TrancheBlock ? TrancheBlock.tranche(s) : null;
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(PosePayload.TYPE, PosePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PosePayload.TYPE, (p, c) -> Pose.recue(c.player(), p));
        CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(o -> o.accept(ESCALIER));
        int etats = ESCALIER.getStateDefinition().getPossibleStates().size();
        for (Block b : tranches()) etats += b.getStateDefinition().getPossibleStates().size();
        LOG.info("{} tranches, {} motifs d'escalier, {} états", Catalogue.toutes().size(), Motif.tous().size(), etats);
    }
}
