package fr.scaddons.socle.verre;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.shape.ArmorShape;
import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.core.definition.ConstructionDefinitions.Category;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.registry.ModItems;
import fr.scaddons.socle.Alias;
import fr.scaddons.socle.construction.Fiches;
import fr.scaddons.socle.plan.Plans;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Les 12 vitres en formes. Deux addons peuvent les enregistrer, jamais les deux à la fois :
 * - l'addon des vitres (sc_glass) : c'est lui qui les donne aux joueurs ;
 * - Painter, seulement s'il est là SANS lui : il les faisait avant (sc_painter:glass_*), et celles déjà posées ne doivent pas disparaître.
 * Le nom de l'autre reste lisible (Alias) : on peut ajouter ou retirer l'addon des vitres sans perdre un bloc.
 */
public final class FormesVerre {
    public static final String ADDON = "sc_glass", PAINTER = "sc_painter";

    private FormesVerre() {}

    private static Identifier id(String espace, ArmorShape forme) {
        return Identifier.fromNamespaceAndPath(espace, "glass_" + forme.getSerializedName());
    }

    /** Enregistre les 12 blocs et leurs objets sous cet espace de noms ; renvoie les objets. */
    public static List<Item> enregistrer(String espace) {
        List<Item> objets = new ArrayList<>();
        // Painter seul ne fait que garder les vitres déjà posées : coût et soudure oui, palette non
        CustomPacketPayload.Type<Fiches.Annonce> canal = espace.equals(ADDON) ? Fiches.canal(ADDON) : null;
        for (ArmorShape forme : ArmorShape.values()) {
            Identifier id = id(espace, forme);
            ResourceKey<Block> cle = ResourceKey.create(Registries.BLOCK, id);
            GlassShapeBlock bloc = Registry.register(BuiltInRegistries.BLOCK, cle, new GlassShapeBlock(forme, BlockBehaviour.Properties.of()
                .setId(cle).mapColor(MapColor.NONE).noLootTable().noOcclusion().strength(3.0F, 300.0F).sound(SoundType.GLASS)
                .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK)
                .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false)
                .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
            ResourceKey<Item> cleObjet = ResourceKey.create(Registries.ITEM, id);
            objets.add(Registry.register(BuiltInRegistries.ITEM, cleObjet, new BlockItem(bloc, new Item.Properties().setId(cleObjet).useBlockDescriptionPrefix())));
            Fiches.ajouter(new Fiches.Fiche(bloc, Category.ARMOR, secondes(forme), composants(forme), ModBlocks.WINDOW_BLOCK, masseKg(forme), null, canal));
            Alias.bloc(id(espace.equals(ADDON) ? PAINTER : ADDON, forme), id);
        }
        // plans : écrites en armure légère de même forme, lisibles par SpaceCraft seul (l'original est gardé à côté)
        Plans.ajouterSubstitut(s -> s.getBlock() instanceof GlassShapeBlock g
            ? Plans.copierEtats(s, ModBlocks.armorShape(ArmorMaterial.LIGHT, g.shape()).defaultBlockState()) : null);
        return objets;
    }

    /** Vitre pleine de SpaceCraft : 1 poutrelle, 2 verres blindés. Même règle que l'armure : part du volume arrondie, au moins 1. */
    public static List<ComponentGroup> composants(ArmorShape forme) {
        return List.of(new ComponentGroup(ModItems.GIRDER, 1),
            new ComponentGroup(ModItems.BULLETPROOF_GLASS, Math.max(1, (int) Math.round(2.0 * forme.part()))));
    }

    /** Vitre pleine PEINTE (sc_painter:glass) : même fiche que la vitre de SpaceCraft ; copiée au Construction Tool, elle redonne celle-ci. */
    public static Fiches.Fiche pleinePeinte(Block bloc) {
        return new Fiches.Fiche(bloc, Category.ARMOR, 3.0F, List.of(new ComponentGroup(ModItems.GIRDER, 1), new ComponentGroup(ModItems.BULLETPROOF_GLASS, 2)),
            ModBlocks.WINDOW_BLOCK, 400.0, ModBlocks.WINDOW_BLOCK, null);
    }

    /** Vitre pleine : 3 s. Même règle que l'armure (jamais moins de la moitié, à la demi-seconde). */
    public static float secondes(ArmorShape forme) {
        return Math.round(3.0 * Math.max(0.5, forme.part()) * 2.0) / 2.0F;
    }

    /** Vitre pleine : 400 kg. Même règle que l'armure (à 10 kg près). */
    public static double masseKg(ArmorShape forme) {
        return Math.max(10.0, Math.round(400.0 * forme.part() / 10.0) * 10.0);
    }
}
