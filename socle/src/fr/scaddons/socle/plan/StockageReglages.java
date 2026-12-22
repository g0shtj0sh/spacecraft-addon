package fr.scaddons.socle.plan;

import org.jspecify.annotations.Nullable;

/** Champ à nous sur le stockage d'un PLAN : les réglages de ses blocs (jamais rempli pour un vaisseau). */
public interface StockageReglages {
    @Nullable Reglages sca$reglages();

    void sca$setReglages(@Nullable Reglages reglages);
}
