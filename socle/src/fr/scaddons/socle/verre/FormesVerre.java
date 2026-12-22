package fr.scaddons.socle.verre;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.shape.ArmorShape;
import com.spacecraft.registry.ModBlocks;
import fr.scaddons.socle.Alias;
import fr.scaddons.socle.plan.Plans;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.material.MapColor;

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
        for (ArmorShape forme : ArmorShape.values()) {
            Identifier id = id(espace, forme);
            ResourceKey<Block> cle = ResourceKey.create(Registries.BLOCK, id);
            GlassShapeBlock bloc = Registry.register(BuiltInRegistries.BLOCK, cle, new GlassShapeBlock(forme, BlockBehaviour.Properties.of()
                .setId(cle).mapColor(MapColor.NONE).noLootTable().noOcclusion().strength(3.0F, 300.0F).sound(SoundType.GLASS)
                .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false)
                .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false)));
            ResourceKey<Item> cleObjet = ResourceKey.create(Registries.ITEM, id);
            objets.add(Registry.register(BuiltInRegistries.ITEM, cleObjet, new BlockItem(bloc, new Item.Properties().setId(cleObjet).useBlockDescriptionPrefix())));
            Alias.bloc(id(espace.equals(ADDON) ? PAINTER : ADDON, forme), id);
        }
        // plans : écrites en armure légère de même forme, lisibles par SpaceCraft seul (l'original est gardé à côté)
        Plans.ajouterSubstitut(s -> s.getBlock() instanceof GlassShapeBlock g
            ? Plans.copierEtats(s, ModBlocks.armorShape(ArmorMaterial.LIGHT, g.shape()).defaultBlockState()) : null);
        return objets;
    }
}
