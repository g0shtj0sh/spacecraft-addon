package fr.scaddons.creatif.mixin;

import com.spacecraft.ship.storage.ImportedBlock;
import fr.scaddons.creatif.marque.MarqueTransportee;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Bloc en transit entre deux vaisseaux : il emporte sa marque (champ à nous). */
@Mixin(ImportedBlock.class)
public abstract class ImportedBlockMixin implements MarqueTransportee {
    @Unique private int sca$marque;

    @Override
    public int sca$marque() {
        return sca$marque;
    }

    @Override
    public void sca$setMarque(int marque) {
        this.sca$marque = marque;
    }
}
