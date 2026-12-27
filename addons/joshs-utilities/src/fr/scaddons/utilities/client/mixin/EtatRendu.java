package fr.scaddons.utilities.client.mixin;
import com.spacecraft.client.render.ship.ShipRenderState;
import fr.scaddons.utilities.client.Camouflage;
import org.spongepowered.asm.mixin.*;
@Mixin(value = ShipRenderState.class, remap = false)
public class EtatRendu implements Camouflage.Porteur {
    @Unique private Camouflage.Etat ju$etat;
    public Camouflage.Etat ju$camo() { return ju$etat; }
    public void ju$camo(Camouflage.Etat e) { ju$etat = e; }
}
