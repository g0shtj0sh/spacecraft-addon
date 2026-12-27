package fr.scaddons.utilities;

import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Enceinte : ne décide rien, un jukebox de sa grille la prend quand il joue. Deux jukebox : le premier la garde. */
public class EnceinteEntite extends SEBlockEntity {
    private long jusqua = -1; private JukeboxEntite maitre; private final Envois.Aspect aspect = new Envois.Aspect();
    public EnceinteEntite(BlockPos p, BlockState s) { super(Utilities.T_ENCEINTE, p, s); }
    boolean pret() { return !isRemoved() && isFunctional() && isEnabled(); }
    boolean joue(long t) { return pret() && t <= jusqua; }
    /** Vrai si l'enceinte joue maintenant pour ce jukebox. */
    boolean prendre(JukeboxEntite j, long t) { if (!pret() || maitre != j && maitre != null && !maitre.isRemoved() && t <= jusqua) return false; maitre = j; jusqua = t + 2; return true; }
    BlockPos devant() { return gridPos().relative(SEBlock.facing(getBlockState())); }
    @Override public void serverTick(GridContext c) { aspect.maj(c, gridPos(), joue(c.level().getGameTime()) ? 0 : 1); }
}
