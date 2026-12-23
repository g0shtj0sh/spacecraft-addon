package fr.scaddons.medical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.ShipPartRenderers;
import com.spacecraft.client.render.ship.ShipRenderState;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.medical.MedicalBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Salle d'un vaisseau assemblé : SpaceCraft n'y dessine pas les blocs-entités, il faut passer par ses rendus de pièces. */
final class ArceauVaisseau implements ShipPartRenderers.ShipPartRenderer<List<ArceauVaisseau.Piece>> {
    /** Un vaisseau n'est refouillé que s'il a changé, une fois par seconde au plus. */
    private static final int RECHERCHE_TICKS = 20;

    record Piece(BlockPos pos, BlockState state, float descente, int lumiere) {}

    private static final class Salles {
        long version = Long.MIN_VALUE, prochaine;
        List<BlockPos> positions = List.of();
    }

    private final Map<ShipEntity, Salles> connues = new WeakHashMap<>();

    @Override
    public @Nullable List<Piece> extract(ShipEntity vaisseau, ShipRenderState etat, float partiel) {
        Salles salles = connues.computeIfAbsent(vaisseau, v -> new Salles());
        long version = vaisseau.getStorage().modificationCount(), heure = vaisseau.level().getGameTime();
        if (salles.version != version && heure >= salles.prochaine) {
            List<BlockPos> trouvees = new ArrayList<>();
            vaisseau.getStorage().forEachBlock((x, y, z, s) -> {
                if (s.getBlock() instanceof MedicalBlock b && b.isMain(s)) trouvees.add(new BlockPos(x, y, z));
            });
            salles.positions = List.copyOf(trouvees);
            salles.version = version;
            salles.prochaine = heure + RECHERCHE_TICKS;
        }
        List<Piece> pieces = null;
        for (BlockPos pos : salles.positions) {
            BlockState state = vaisseau.getStorage().getBlockState(pos);
            if (!Arceau.visible(state)) continue;
            if (pieces == null) pieces = new ArrayList<>();
            int lumiere = vaisseau.getClientExtension() instanceof ClientShipState c ? c.sectionLight(SectionPos.asLong(pos)) : 15728880;
            pieces.add(new Piece(pos, state, Arceau.descente(partiel), lumiere));
        }
        return pieces;
    }

    @Override
    public void submit(List<Piece> pieces, ShipRenderState etat, PoseStack pose, SubmitNodeCollector sortie) {
        for (Piece p : pieces) {
            pose.pushPose();
            pose.translate(p.pos().getX(), p.pos().getY(), p.pos().getZ());
            Arceau.dessiner(p.state(), p.descente(), p.lumiere(), pose, sortie);
            pose.popPose();
        }
    }
}
