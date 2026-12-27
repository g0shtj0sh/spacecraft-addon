package fr.scaddons.utilities;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Haut-parleur : ne décide rien, la station de sa grille lui dit quand il diffuse. */
public class HautParleurEntite extends SEBlockEntity {
    final UUID id = UUID.randomUUID(); private long jusqua = -1; private final Envois.Aspect aspect = new Envois.Aspect();
    public HautParleurEntite(BlockPos p, BlockState s) { super(Utilities.T_HAUT_PARLEUR, p, s); }
    void diffuser(long t) { jusqua = t + 2; }
    public boolean diffuse(long t) { return pret() && t <= jusqua; }
    boolean pret() { return !isRemoved() && isFunctional() && isEnabled(); }
    /** Devant la grille, dans le monde. */
    Vec3 bouche(GridContext c) { return c.toWorld(Vec3.atCenterOf(gridPos()).add(Vec3.atLowerCornerOf(SEBlock.facing(getBlockState()).getUnitVec3i()).scale(.6))); }
    @Override public void serverTick(GridContext c) { aspect.maj(c, gridPos(), diffuse(c.level().getGameTime()) ? 1 : 0); }
}
