package fr.scaddons.socle.client.verre;

import fr.scaddons.socle.client.Hologramme;
import fr.scaddons.socle.verre.FormesVerre;
import fr.scaddons.socle.verre.GlassShapeBlock;
import fr.scaddons.socle.verre.PaintColor;
import fr.scaddons.socle.verre.Verre;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** Avec Painter, c'est lui qui dessine tout ce qui est peint. Sans lui, une vitre en forme déjà peinte garde ici la couleur de son état. */
public final class VerreClient {
    private VerreClient() {}

    public static void init() {
        if (FabricLoader.getInstance().isModLoaded(FormesVerre.PAINTER)) return;
        BlockTintSource source = new BlockTintSource() {
            @Override
            public int color(BlockState s) {
                return Verre.couleur(s).argb();
            }

            @Override
            public Set<Property<?>> relevantProperties() {
                return Set.of(PaintColor.PROPERTY);
            }
        };
        BlockColorRegistry.register(List.of(source), BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof GlassShapeBlock).toArray(Block[]::new));
        Hologramme.ajouter((s, m) -> Verre.couleur(s) == PaintColor.NONE ? -1 : Verre.couleur(s).argb());
    }
}
