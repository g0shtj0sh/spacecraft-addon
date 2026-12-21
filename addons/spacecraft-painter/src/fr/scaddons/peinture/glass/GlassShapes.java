package fr.scaddons.peinture.glass;

import com.spacecraft.content.block.armor.shape.ArmorShape;
import com.spacecraft.registry.ModCreativeTabs;
import fr.scaddons.peinture.Painter;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

/** Une vitre par forme d'armure de SpaceCraft : sc_painter:glass_<forme> (12 blocs + leurs objets). */
public final class GlassShapes {
    public static final List<GlassShapeBlock> BLOCKS = new ArrayList<>();

    private GlassShapes() {}

    public static void register() {
        List<Item> items = new ArrayList<>();
        for (ArmorShape shape : ArmorShape.values()) {
            String path = "glass_" + shape.getSerializedName();
            Identifier id = Identifier.fromNamespaceAndPath(Painter.MOD_ID, path);
            ResourceKey<net.minecraft.world.level.block.Block> bkey = ResourceKey.create(Registries.BLOCK, id);
            Properties props = Properties.of()
                .setId(bkey)
                .mapColor(MapColor.NONE)
                .noLootTable()
                .noOcclusion()
                .strength(3.0F, 300.0F)
                .sound(SoundType.GLASS)
                .isValidSpawn((s, l, p, e) -> false)
                .isRedstoneConductor((s, l, p) -> false)
                .isSuffocating((s, l, p) -> false)
                .isViewBlocking((s, l, p) -> false);
            GlassShapeBlock block = Registry.register(BuiltInRegistries.BLOCK, bkey, new GlassShapeBlock(shape, props));
            BLOCKS.add(block);
            ResourceKey<Item> ikey = ResourceKey.create(Registries.ITEM, id);
            items.add(Registry.register(BuiltInRegistries.ITEM, ikey, new BlockItem(block, new Item.Properties().setId(ikey).useBlockDescriptionPrefix())));
        }
        CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(out -> items.forEach(out::accept));
    }
}
