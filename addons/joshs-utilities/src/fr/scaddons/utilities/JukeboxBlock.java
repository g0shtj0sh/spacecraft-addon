package fr.scaddons.utilities;

import com.spacecraft.grid.GridContext;
import net.minecraft.core.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Le jukebox : tout le monde peut ouvrir l'écran (pour couper la musique chez soi) ; ce qu'on a le droit d'y changer est vérifié à chaque geste. */
public class JukeboxBlock extends GrosModule {
    private static final com.mojang.serialization.MapCodec<JukeboxBlock> CODEC = simpleCodec(JukeboxBlock::new);
    /** Hitbox : le meuble et son pupitre, puis la vitrine plus étroite. */
    static com.spacecraft.content.block.multicell.MultiCellSpec plan() { return com.spacecraft.content.block.multicell.MultiCellSpec.box(1, 2, 1).upright().main(0, 0, 0).allLightPassing().collision(0, 0, 0, 16, 15, 16, 1, 15, 3, 15, 31, 15).build(); }
    public JukeboxBlock(Properties p) { super(p, plan(), JukeboxEntite::new); }
    @Override protected com.mojang.serialization.MapCodec<JukeboxBlock> codec() { return CODEC; }
    @Override protected InteractionResult useMain(GridContext c, BlockState s, BlockPos p, BlockPos clic, Player j, BlockHitResult h) {
        if (!j.isSecondaryUseActive() && c.isFunctional(p) && c.getBlockEntity(p) instanceof JukeboxEntite e) { j.openMenu(e); return InteractionResult.SUCCESS; } return super.useMain(c, s, p, clic, j, h);
    }
}
