package fr.scaddons.utilities;

import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.*;
import de.maxhenkel.voicechat.api.opus.*;
import java.util.*;

/** Le Jukebox dans Simple Voice Chat, chargé par lui seul. Côté joueur : ses propres réglages, appliqués au son reçu (MaMusique). */
public final class VocalJukebox implements VoicechatPlugin {
    private static final String VOLUME = "ju_jukebox";
    @Override public String getPluginId() { return Utilities.ID + "_jukebox"; }
    @Override public void registerEvents(EventRegistration r) {
        r.registerEvent(VoicechatServerStartedEvent.class, e -> { VoicechatServerApi v = e.getVoicechat(); v.registerVolumeCategory(v.volumeCategoryBuilder().setId(VOLUME).setName("Jukebox").setNameTranslationKey("gui.joshs_utilities.jukebox.categorie").setDescription("Musique des jukebox").setDescriptionTranslationKey("gui.joshs_utilities.jukebox.categorie.aide").build()); Diffuseur.vocal = j -> new Materiel(v, j); });
        r.registerEvent(VoicechatServerStoppedEvent.class, e -> { Diffuseur.vocal = null; Diffuseur.toutFermer(); });
        r.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, VocalJukebox::recu); r.registerEvent(ClientReceiveSoundEvent.EntitySound.class, VocalJukebox::recu); r.registerEvent(ClientReceiveSoundEvent.StaticSound.class, VocalJukebox::recu);
    }
    static void recu(ClientReceiveSoundEvent e) { short[] s = e.getRawAudio(); if (s == null || s.length == 0) return; if (e.getId().getMostSignificantBits() != Diffuseur.MARQUE) { MaMusique.parole(s); return; } e.setRawAudio(MaMusique.passer(e.getId().getLeastSignificantBits(), s)); }

    /** Deux encodeurs (clair, étouffé) et un canal par joueur : le son change de haut-parleur sans se couper. */
    private static final class Materiel implements Diffuseur.Sortie {
        private record Canal(LocationalAudioChannel c, boolean libre, Object niveau) { }
        private final VoicechatServerApi v; private final long jukebox; private final OpusEncoder[] coder = new OpusEncoder[2]; private final Map<UUID, Canal> canaux = new HashMap<>();
        Materiel(VoicechatServerApi v, long jukebox) { this.v = v; this.jukebox = jukebox; }
        @Override public byte[] coder(short[] s, boolean etouffe) { int k = etouffe ? 1 : 0; if (coder[k] == null) coder[k] = v.createEncoder(OpusEncoderMode.AUDIO); return coder[k].encode(s); }
        @Override public void envoyer(Diffuseur.Auditeur a, Diffuseur.Photo p, byte[] son) {
            Position ou = v.createPosition(a.ou().x, a.ou().y, a.ou().z); Canal k = canaux.get(a.qui());
            if (k == null || k.libre != p.libre() || k.niveau != p.niveau()) {
                if (k != null) k.c.flush(); LocationalAudioChannel c = v.createLocationalAudioChannel(Diffuseur.canal(jukebox, p.libre()), v.fromServerLevel(p.niveau()), ou); if (c == null) return;
                UUID lui = a.qui(); c.setCategory(VOLUME); c.setFilter(j -> j.getUuid().equals(lui)); canaux.put(lui, k = new Canal(c, p.libre(), p.niveau()));
            }
            k.c.updateLocation(ou); k.c.setDistance((float) p.portee()); k.c.send(son);
        }
        @Override public void garder(Set<UUID> l) { canaux.entrySet().removeIf(e -> { if (l.contains(e.getKey())) return false; e.getValue().c.flush(); return true; }); }
        @Override public void finir() { for (Canal k : canaux.values()) k.c.flush(); for (OpusEncoder e : coder) if (e != null) e.resetState(); }
        @Override public void close() { canaux.clear(); for (int i = 0; i < 2; i++) { if (coder[i] != null) coder[i].close(); coder[i] = null; } }
    }
}
