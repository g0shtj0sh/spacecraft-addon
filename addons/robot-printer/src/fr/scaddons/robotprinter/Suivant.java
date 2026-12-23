package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import org.jspecify.annotations.Nullable;

/** Un plan de la file d'attente. Il ne retient aucun matériau : ils sont pris quand son tour arrive. */
final class Suivant {
    final BlueprintData plan;
    final byte[] octets;
    /** Celui qui a envoyé le fichier (null : plan tiré d'un objet), et celui qui l'a mis dans la file : le vaisseau sera à lui. */
    final @Nullable UUID de;
    final UUID par;
    final String parNom;
    private @Nullable Lot cout;
    private boolean lu;
    private static final java.util.concurrent.atomic.AtomicInteger NUMEROS = new java.util.concurrent.atomic.AtomicInteger();
    /** Pour vérifier qu'un geste vise bien ce plan-là, pas un autre exemplaire : la file a pu bouger entre-temps. */
    private final int marque = NUMEROS.incrementAndGet();

    Suivant(BlueprintData plan, byte[] octets, @Nullable UUID de, UUID par, String parNom) {
        this.plan = plan;
        this.octets = octets;
        this.de = de;
        this.par = par;
        this.parNom = parNom;
    }

    int marque() {
        return marque;
    }

    /** null : plan impossible à construire (la raison sera dite à son tour). */
    @Nullable Lot cout() {
        if (!lu && Chantier.lire(plan, 0, BlockPos.ZERO) instanceof Chantier.Bon b) cout = b.chantier().cout();
        lu = true;
        return cout;
    }

    /** Ce qui est écrit dans la sauvegarde. */
    record Ecrit(ByteBuffer plan, Optional<UUID> de, UUID par, String parNom) {
        static final Codec<Ecrit> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BYTE_BUFFER.fieldOf("plan").forGetter(Ecrit::plan),
            UUIDUtil.CODEC.optionalFieldOf("plan_de").forGetter(Ecrit::de),
            UUIDUtil.CODEC.fieldOf("par").forGetter(Ecrit::par),
            Codec.STRING.optionalFieldOf("par_nom", "").forGetter(Ecrit::parNom)).apply(i, Ecrit::new));

        @Nullable Suivant lire() {
            byte[] octets = new byte[plan.remaining()];
            plan.duplicate().get(octets);
            try {
                return new Suivant(BlueprintFiles.decodeTransfer(octets).data(), octets, de.orElse(null), par, parNom);
            } catch (IOException | RuntimeException e) {
                RobotPrinterMod.LOG.warn("Plan de la file illisible, retiré (aucun matériau n'y était attaché) : {}", e.toString());
                return null;
            }
        }
    }

    Ecrit ecrire() {
        return new Ecrit(ByteBuffer.wrap(octets), Optional.ofNullable(de), par, parNom);
    }
}
