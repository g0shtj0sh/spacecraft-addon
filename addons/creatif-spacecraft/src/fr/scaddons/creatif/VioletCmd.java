package fr.scaddons.creatif;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/**
 * /sccreatif violet [rayon] : les blocs créatifs marqués seulement dans leur entité de bloc (posés avant la 0.3.0)
 * reçoivent la marque violette du socle, toutes leurs cases comprises. Au sol seulement (désassembler un vaisseau avant).
 */
final class VioletCmd {
    private VioletCmd() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("violet")
            .executes(c -> run(c, 64))
            .then(Commands.argument("rayon", IntegerArgumentType.integer(1, 256)).executes(c -> run(c, IntegerArgumentType.getInteger(c, "rayon"))));
    }

    private static boolean marque(BlockEntity be) {
        CustomData d = be.components().get(DataComponents.CUSTOM_DATA);
        return d != null && d.copyTag().getBooleanOr(Creatif.KEY, false);
    }

    private static int run(CommandContext<CommandSourceStack> c, int rayon) {
        ServerLevel level = c.getSource().getLevel();
        Vec3 o = c.getSource().getPosition();
        int cx0 = SectionPos.blockToSectionCoord(o.x - rayon), cx1 = SectionPos.blockToSectionCoord(o.x + rayon);
        int cz0 = SectionPos.blockToSectionCoord(o.z - rayon), cz1 = SectionPos.blockToSectionCoord(o.z + rayon);
        List<BlockPos> cibles = new ArrayList<>();
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                if (!(level.getChunkSource().getChunkNow(cx, cz) instanceof LevelChunk chunk)) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (Violet.cible(be.getBlockState()) && marque(be)) cibles.add(be.getBlockPos());
                }
            }
        }
        int blocs = 0, cases = 0;
        for (BlockPos pos : cibles) {
            int n = Violet.marquer(level, pos, true);
            if (n > 0) {
                blocs++;
                cases += n;
            }
        }
        int b = blocs, k = cases;
        c.getSource().sendSuccess(() -> Component.literal("SpaceCraft Créatif : " + b + " bloc(s) créatif(s) passé(s) en violet (" + k + " case(s)), rayon " + rayon), false);
        return blocs;
    }
}
