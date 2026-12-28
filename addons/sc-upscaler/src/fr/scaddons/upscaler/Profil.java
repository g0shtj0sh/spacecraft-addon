package fr.scaddons.upscaler;

import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.moteur.PurescaleConfig.Quality;
import fr.scaddons.upscaler.moteur.PurescaleConfig.TargetFps;
import fr.scaddons.upscaler.moteur.PurescaleConfig.UpscaleMode;

/** Trois départs simples. Toucher ensuite un réglage fin donne « Personnalisé » ; la netteté et la génération n'en font pas partie. */
enum Profil {
    /** La méthode la plus légère, et un objectif qui laisse de la netteté. */
    PETIT(UpscaleMode.FSR1, Quality.DYNAMIC, TargetFps.FPS45),
    EQUILIBRE(UpscaleMode.XAIS2_ULTRA, Quality.DYNAMIC, TargetFps.FPS60),
    /** Taille fixe : l'image ne baisse jamais, même si ça ralentit. */
    BELLE(UpscaleMode.XAIS2_ULTRA, Quality.QUALITY, null);

    private final UpscaleMode mode;
    private final Quality qualite;
    private final TargetFps vise;

    Profil(UpscaleMode mode, Quality qualite, TargetFps vise) {
        this.mode = mode;
        this.qualite = qualite;
        this.vise = vise;
    }

    /** Null : réglages personnalisés, ou mod désactivé. */
    static Profil lire(PurescaleConfig c) {
        if (c.enabled) for (Profil p : values()) if (c.mode == p.mode && c.quality == p.qualite && (p.vise == null || c.targetFps == p.vise)) return p;
        return null;
    }

    void poser(PurescaleConfig c) {
        c.enabled = true;
        c.mode = mode;
        c.quality = qualite;
        if (vise != null) c.targetFps = vise;
    }
}
