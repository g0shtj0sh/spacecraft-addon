package fr.scaddons.peinture.client;

import com.spacecraft.client.render.ship.ShipLayerMesh;

/** Maillage de vaisseau regroupé, qui garde à côté ses faces d'un bloc pour la passe d'ombres des shaders. */
public interface OmbresFines {
    void painter$ombres(ShipLayerMesh fines);
}
