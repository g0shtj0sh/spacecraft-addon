package fr.scaddons.utilities;
import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.*;
import de.maxhenkel.voicechat.api.opus.*;
import java.util.*;
import net.minecraft.world.phys.Vec3;

/** La Sono dans Simple Voice Chat. Chargée par lui seul (point d'entrée « voicechat ») : sans lui, cette classe n'existe pour personne. */
public final class Vocal implements VoicechatPlugin {
    private static final String VOLUME = "ju_sono";
    @Override public String getPluginId() { return Utilities.ID; }
    @Override public void registerEvents(EventRegistration r) {
        r.registerEvent(VoicechatServerStartedEvent.class, e -> { Sono.vocal = true; VoicechatServerApi v = e.getVoicechat(); v.registerVolumeCategory(v.volumeCategoryBuilder().setId(VOLUME).setName("Sono").setNameTranslationKey("gui.joshs_utilities.sono.volume").setDescription("Haut-parleurs des vaisseaux").setDescriptionTranslationKey("gui.joshs_utilities.sono.volume.aide").build()); });
        r.registerEvent(VoicechatServerStoppedEvent.class, e -> { Sono.vocal = false; List.copyOf(Sono.EMISSIONS.values()).forEach(Sono.Emission::close); });
        r.registerEvent(MicrophonePacketEvent.class, Vocal::voix, PASSE_APRES);      // après les autres mods : une voix qu'ils coupent n'est pas relayée
    }
    static final int PASSE_APRES = -1000;

    /** Fil du vocal, une fois par trame de 20 ms. */
    static void voix(MicrophonePacketEvent e) {
        VoicechatConnection c = e.getSenderConnection(); if (c == null || e.isCancelled() || Sono.EMISSIONS.isEmpty()) return; Sono.Emission m = Sono.EMISSIONS.get(c.getPlayer().getUuid()); if (m == null) return;
        byte[] son = e.getPacket().getOpusEncodedData();
        synchronized (m) {
            Sono.Photo p = m.photo; if (m.fermee() || p == null) return; Materiel x = m.materiel instanceof Materiel y ? y : new Materiel(e.getVoicechat()); m.materiel = x;
            // Une voix dite dans un groupe vocal reste dans le groupe, quel que soit le groupe.
            if (c.isInGroup()) { if (son.length > 0) m.groupe = System.nanoTime(); x.finir(); return; }
            if (son.length == 0) { x.finir(); return; }
            m.voix = System.nanoTime(); x.dire(m, p, son);
        }
    }

    /** Décodeur, effet et un canal par haut-parleur. */
    private static final class Materiel implements AutoCloseable {
        private final VoicechatServerApi v; private final Map<UUID, LocationalAudioChannel> canaux = new HashMap<>(); private final Megaphone effet = new Megaphone(); private OpusDecoder lire; private OpusEncoder dire; private boolean muet = true, sans; private volatile Sono.Photo photo;
        Materiel(VoicechatServerApi v) { this.v = v; }
        void dire(Sono.Emission m, Sono.Photo p, byte[] son) {
            byte[] sortie = son; muet = false; photo = p;
            if (!sans) try { if (lire == null) lire = v.createDecoder(); short[] s = lire.decode(son); m.force = Megaphone.force(s); if (p.effet() > 0) { if (dire == null) dire = v.createEncoder(OpusEncoderMode.VOIP); sortie = dire.encode(effet.passer(s, p.effet())); } }
            catch (RuntimeException | LinkageError x) { sans = true; sortie = son; m.force = .6F; Sono.LOG.warn("Sono : effet impossible, voix claire à la place : {}", x.toString()); } else m.force = .6F;
            canaux.keySet().removeIf(k -> { if (p.pavillons().stream().anyMatch(q -> q.id().equals(k))) return false; canaux.get(k).flush(); return true; });
            UUID porteur = m.qui;
            for (Sono.Pavillon q : p.pavillons()) {
                LocationalAudioChannel c = canaux.get(q.id()); Position ou = v.createPosition(q.ou().x, q.ou().y, q.ou().z);
                if (c == null) {
                    c = v.createLocationalAudioChannel(UUID.randomUUID(), v.fromServerLevel(m.niveau), ou); if (c == null) continue; c.setCategory(VOLUME); canaux.put(q.id(), c);
                    c.setFilter(j -> { Sono.Photo f = photo; if (f == null || j.getUuid().equals(porteur)) return false; Position a = j.getPosition(); Vec3 o = new Vec3(a.getX(), a.getY(), a.getZ()); int k = Sono.entendu(f.pavillons(), o, f.portee()); return k >= 0 && f.pavillons().get(k).id().equals(q.id()) && o.distanceToSqr(f.parleur()) > Sono.VOISINS * Sono.VOISINS; });
                }
                c.updateLocation(ou); c.setDistance((float) p.portee()); c.send(sortie);
            }
        }
        /** Fin d'une phrase. */
        void finir() { if (muet) return; muet = true; canaux.values().forEach(LocationalAudioChannel::flush); effet.oublier(); if (lire != null) lire.resetState(); if (dire != null) dire.resetState(); }
        @Override public void close() { finir(); canaux.clear(); if (lire != null) lire.close(); if (dire != null) dire.close(); lire = null; dire = null; sans = true; }
    }
}
