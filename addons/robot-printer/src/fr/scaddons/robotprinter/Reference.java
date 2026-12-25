package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.ship.math.AxisRotation;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import org.jspecify.annotations.Nullable;

/** Ce à quoi un vaisseau doit ressembler : son plan, posé dans le repère du vaisseau. */
final class Reference {
    static final Codec<Reference> CODEC = RecordCodecBuilder.create(i -> i.group(
        UUIDUtil.CODEC.fieldOf("vaisseau").forGetter(r -> r.vaisseau),
        UUIDUtil.CODEC.fieldOf("proprio").forGetter(r -> r.proprio),
        Codec.STRING.optionalFieldOf("nom", "").forGetter(r -> r.nom),
        Codec.LONG.optionalFieldOf("date", 0L).forGetter(r -> r.date),
        Codec.INT.fieldOf("rotation").forGetter(r -> r.rotation),
        BlockPos.CODEC.fieldOf("origine").forGetter(r -> r.origine),
        Codec.BYTE_BUFFER.fieldOf("plan").forGetter(r -> ByteBuffer.wrap(r.octets))).apply(i, (v, p, n, d, t, o, b) -> {
            byte[] octets = new byte[b.remaining()];
            b.duplicate().get(octets);
            return new Reference(v, p, n, d, t, o, octets);
        }));

    final UUID vaisseau, proprio;
    final String nom;
    final long date;
    final int rotation;
    final BlockPos origine;
    final byte[] octets;
    private @Nullable BlueprintData plan;
    private boolean lu;

    Reference(UUID vaisseau, UUID proprio, String nom, long date, int rotation, BlockPos origine, byte[] octets) {
        this.vaisseau = vaisseau;
        this.proprio = proprio;
        this.nom = nom;
        this.date = date;
        this.rotation = rotation;
        this.origine = origine;
        this.octets = octets;
    }

    BlueprintTransform transform() {
        return new BlueprintTransform(origine, AxisRotation.byIndex(rotation), BlockPos.ZERO);
    }

    /** null : illisible (fichier abîmé, bloc d'un mod retiré). */
    @Nullable BlueprintData plan() {
        if (lu) return plan;
        lu = true;
        try {
            plan = BlueprintFiles.decodeTransfer(octets).data();
        } catch (IOException | RuntimeException e) {
            RobotPrinterMod.LOG.warn("Plan mémorisé du vaisseau {} illisible : {}", vaisseau, e.toString());
        }
        return plan;
    }

    /** Le même plan, pour un autre vaisseau ou une autre pose. */
    Reference pour(UUID vaisseau, UUID proprio, BlueprintTransform t) {
        return new Reference(vaisseau, proprio, nom, System.currentTimeMillis(), t.rotation().index(), t.toGrid(BlockPos.ZERO), octets);
    }
}
