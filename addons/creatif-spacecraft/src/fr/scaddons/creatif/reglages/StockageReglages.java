package fr.scaddons.creatif.reglages;

import org.jspecify.annotations.Nullable;

/** Champs à nous sur le stockage d'un PLAN (jamais remplis pour un vaisseau) : réglages de ses blocs, parties mobiles, signature. */
public interface StockageReglages {
    @Nullable Reglages sca$reglages();

    void sca$setReglages(@Nullable Reglages reglages);

    @Nullable Tetes sca$tetes();

    void sca$setTetes(@Nullable Tetes tetes);

    @Nullable Signature sca$signature();

    void sca$setSignature(@Nullable Signature signature);
}
