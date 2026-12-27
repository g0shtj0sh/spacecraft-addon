package fr.scaddons.utilities;

import com.spacecraft.access.AccessRules;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.pressure.*;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.physics.AtmosphereModel;
import java.net.URI;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

/** Le jukebox : la file, la piste et sa position vivent ici, sur le serveur ; tout le monde entend donc le même moment. */
public class JukeboxEntite extends ModuleEntite {
    public static final int PORTEE_MIN = 8, FILE = 20, FILE_INVITE = 3, MOI = 0, EQUIPAGE = 1, TOUS = 2;
    /** Sous cette densité, l'air ne porte plus le son. */
    private static final double AIR = .05;
    private long id = nouveau(); private final List<Morceau> file = new ArrayList<>(); private Morceau piste; private boolean joue, etouffe = true, videMuet = true; private int position, volume = 70, portee = 40, verrou = EQUIPAGE, sansCourant; private String jam = "";
    private Diffuseur.Poste poste; private Lecture lecture; private long vivant = -100, listeDite = -100, reprise; private int reponses; private String avis = ""; private long avisFin; private List<EnceinteEntite> enceintes = List.of(); private long lues = -100, dernierePiece = -100; private final Map<UUID, PressureService.Located> pieces = new HashMap<>();
    /** YouTube : le suivi du morceau en cours et les joueurs qui la reçoivent. Aucun son ne passe par le serveur. */
    private Youtube.Suivi suivi; private int essai; private long montre = -100; private Set<UUID> spectateurs = Set.of(); private ServerLevel lieu;
    private static final Map<UUID, Long> DERNIER = new WeakHashMap<>(); private static final Map<Long, JukeboxEntite> CONNUS = new HashMap<>();
    public JukeboxEntite(BlockPos p, BlockState s) { super(Utilities.T_JUKEBOX, p, s); }
    private static long nouveau() { return Diffuseur.cle(UUID.randomUUID().getLeastSignificantBits() ^ UUID.randomUUID().getMostSignificantBits()); }
    @Override protected boolean permis() { return Reglages.r.jukebox; }
    @Override protected ModuleMenu.Sorte sorte() { return ModuleMenu.Sorte.JUKEBOX; }
    @Override protected boolean ouvert() { return true; }
    private int porteeMax() { return Math.max(PORTEE_MIN, Reglages.r.jukeboxPorteeMax); }
    private int portee() { return Math.min(portee, porteeMax()); }
    private boolean videMuet() { return videMuet || Reglages.r.jukeboxVideMuetImpose; }

    // --- droits
    private boolean equipage(ServerPlayer j) { GridContext c = gridContext(); return c != null && AccessRules.mayAccess(j, c, this); }
    /** Propriétaire ou opérateur ; sans propriétaire, l'équipage. */
    private boolean proprietaire(ServerPlayer j) { GridContext c = gridContext(); if (c == null) return false; var o = AccessRules.ownerOf(c, this); return o == null ? equipage(j) : o.id().equals(j.getUUID()) || com.spacecraft.ship.ShipOwnership.isOperator(j); }
    private boolean peut(ServerPlayer j) { return switch (verrou) { case MOI -> proprietaire(j); case TOUS -> true; default -> equipage(j); }; }

    // --- à chaque tick
    private List<EnceinteEntite> enceintes(GridContext c) {
        long t = c.level().getGameTime(); if (t - lues < 10 && t >= lues) return enceintes; lues = t; List<EnceinteEntite> l = new ArrayList<>(); for (SEBlockEntity b : c.grid().blockEntities()) if (b instanceof EnceinteEntite e && !e.isRemoved()) l.add(e); l.sort(Comparator.comparing(SEBlockEntity::gridPos)); return enceintes = l;
    }
    /** Un plan recopié porte le numéro de l'original : le dernier arrivé change de numéro et se met en pause. Dit à chaque tick, même éteint. */
    private void presence(GridContext c) {
        long t = c.level().getGameTime(); JukeboxEntite autre = CONNUS.get(id); if (autre != this) { if (autre != null && !autre.isRemoved() && Math.abs(t - autre.vivant) < 5) { fermer(); id = nouveau(); joue = false; setChanged(); } CONNUS.put(id, this); } vivant = t;
    }
    static void oublier() { CONNUS.clear(); DERNIER.clear(); }
    /** Comme SpaceCraft, sans le droit d'accès : un visiteur peut garder l'écran ouvert, chaque geste vérifie ses droits. */
    @Override public boolean stillValid(net.minecraft.world.entity.player.Player j) { if (super.stillValid(j)) return true; GridContext c = gridContext(); return c != null && !isRemoved() && isFunctional() && isContentSaved() && c.canInteract(j, gridPos()); }
    @Override protected void travailler(GridContext c) {
        presence(c); long t = c.level().getGameTime(); demande = Reglages.r.jukeboxMw; if (!joue || piste == null) { fermer(); return; } List<EnceinteEntite> l = new ArrayList<>(); boolean pret = t >= reprise || reprise - t > 100;
        // La demande compte toutes les enceintes prêtes, même quand le courant manque : sinon la musique repartirait et s'arrêterait sans fin.
        for (EnceinteEntite e : enceintes(c)) if (e.pret()) { demande += Reglages.r.jukeboxMwParEnceinte; if (pret && sansCourant == 0 && e.prendre(this, t)) l.add(e); }
        sansCourant = marche(c) ? 0 : sansCourant + 1; if (sansCourant > 20) { fermer(); reprise = t + 60; return; } if (piste.sorte() == Morceau.Sorte.YOUTUBE) { if (pret && c.level() instanceof ServerLevel n) youtube(n, c, l, t); return; } if (poste == null && (sansCourant > 0 || !pret)) return; if (!(c.level() instanceof ServerLevel n)) return;
        if (poste != null && !poste.vivant()) { fermer(); } if (Diffuseur.vocal == null) { fermer(); return; }
        if (poste == null) { poste = Diffuseur.ouvrir(id, Reglages.r.jukeboxMax); if (poste == null) { joue = false; dire("jukebox.refus.trop", t); return; } }
        Lecture v = lecture; if (v == null) { Morceau m = piste; poste.lecture = lecture = v = new Lecture(p -> Musiques.ouvrir(m, p), m.direct() ? 0 : position); }
        if (v.fiche != null && (piste.duree() == 0 && v.fiche.duree() > 0 || !v.fiche.titre().isEmpty() && piste.sorte() == Morceau.Sorte.ADRESSE && !v.fiche.titre().equals(piste.titre()))) piste = piste.connu(piste.sorte() == Morceau.Sorte.ADRESSE ? v.fiche.titre() : "", v.fiche.duree());
        if (v.finie()) { if (v.erreur != null) { dire(v.erreur, t); } suivant(); return; }
        Diffuseur.Photo p = photo(n, c, l, t); poste.photo = p; String suite = suite(); if (suite.isEmpty() || Math.abs(t - avance) < 100 || !Reglages.r.jukeboxYoutube) return; avance = t;
        for (Diffuseur.Auditeur a : p.auditeurs()) if (n.getPlayerByUUID(a.qui()) instanceof ServerPlayer j && ServerPlayNetworking.canSend(j, JukeboxEnvois.Son.TYPE)) ServerPlayNetworking.send(j, JukeboxEnvois.Son.rien(id, essai, suite));
    }
    /** Un morceau YouTube : le serveur dit à chacun lequel, où il en est et de quel haut-parleur il sort ; les jeux des joueurs répondent. */
    private void youtube(ServerLevel n, GridContext c, List<EnceinteEntite> l, long t) {
        if (!Reglages.r.jukeboxYoutube) { suivant(); dire("jukebox.refus.youtube_coupe", t); return; } if (suivi == null) { suivi = new Youtube.Suivi(++essai, piste.par()); montre = -100; lieu = n; }
        if (Math.abs(t - montre) >= 2) {
            montre = t; Diffuseur.Photo p = photo(n, c, l, t); Set<UUID> ici = new HashSet<>(); int v = c.ship().orElse(null) instanceof ShipEntity s ? s.getId() : -1; String par = piste.par().substring(0, Math.min(64, piste.par().length())), suite = suite();
            for (Diffuseur.Auditeur a : p.auditeurs()) if (n.getPlayerByUUID(a.qui()) instanceof ServerPlayer j && ServerPlayNetworking.canSend(j, JukeboxEnvois.Son.TYPE)) {
                ici.add(a.qui()); Dit neuf = new Dit(a.bloc(), a.etouffe(), suivi.marche(), t), avant = dits.get(a.qui()); if (avant != null && avant.pareil(neuf) && Math.abs(t - avant.quand) < 10) continue;      // rien de neuf : deux nouvelles par seconde suffisent
                dits.put(a.qui(), neuf); ServerPlayNetworking.send(j, new JukeboxEnvois.Son(id, suivi.essai, piste.ref(), par, position * 1000 + millis, suivi.marche(), v, a.bloc(), a.ou(), (float) p.portee(), (float) p.volume(), a.etouffe(), suite));
            }
            for (UUID u : spectateurs) if (!ici.contains(u)) cacher(n, u); spectateurs = ici; dits.keySet().retainAll(ici);
        }
        int[] avance = {0}; switch (suivi.tic(spectateurs, position, t, System.nanoTime(), avance)) {
            case REFUSEE -> { suivant(); dire("jukebox.refus.youtube_refus", t); } case EN_PANNE -> { suivant(); dire("jukebox.refus.youtube_panne", t); } case SUIVANTE -> suivant(); case PERSONNE -> { fermer(); joue = false; dire("jukebox.refus.youtube_personne", t); setChanged(); } default -> { millis += avance[0]; position += millis / 1000; millis %= 1000; }
        }
    }
    /** Ce qui a été dit à un joueur la dernière fois. */
    private record Dit(BlockPos bloc, boolean etouffe, boolean marche, long quand) { boolean pareil(Dit d) { return bloc.equals(d.bloc) && etouffe == d.etouffe && marche == d.marche; } }
    private final Map<UUID, Dit> dits = new HashMap<>(); private int millis; private long avance = -200;
    /** Le morceau d'après, s'il vient de YouTube : chaque joueur le prépare pendant que celui-ci joue. */
    private String suite() { return file.isEmpty() || file.getFirst().sorte() != Morceau.Sorte.YOUTUBE || Youtube.liste(file.getFirst().ref()) ? "" : file.getFirst().ref(); }
    private void cacher(ServerLevel n, UUID u) { dits.remove(u); if (n.getServer().getPlayerList().getPlayer(u) instanceof ServerPlayer j && ServerPlayNetworking.canSend(j, JukeboxEnvois.Son.TYPE)) ServerPlayNetworking.send(j, JukeboxEnvois.Son.rien(id, essai, "")); }
    /** Le rapport d'un lecteur : cru seulement d'un joueur qui reçoit la vidéo, et pour l'essai en cours. */
    static void vu(ServerPlayer j, JukeboxEnvois.Vu v) { JukeboxEntite e = CONNUS.get(v.jukebox()); if (e != null && !e.isRemoved()) e.rapport(j, v); }
    private void rapport(ServerPlayer j, JukeboxEnvois.Vu v) {
        if (suivi == null || piste == null || v.essai() != suivi.essai || !spectateurs.contains(j.getUUID())) return; long t = j.level().getGameTime(); if (!suivi.dire(j.getUUID(), nom(j), v.etat(), v.duree(), t)) return; boolean sien = suivi.maitre(j.getUUID());
        if (Youtube.liste(piste.ref())) { if (sien || lieu.players().stream().noneMatch(q -> nom(q).equals(piste.par()) && spectateurs.contains(q.getUUID()))) derouler(Youtube.propres(v.liste())); return; }
        String titre = v.etat() == Youtube.JOUE && (sien || piste.titre().equals(provisoire(piste.ref()))) ? Mp3.propre(v.titre()) : ""; if (!titre.isEmpty() && !titre.equals(piste.titre()) || suivi.duree() != piste.duree()) { piste = piste.connu(titre, suivi.duree()); setChanged(); }
    }
    /** Une playlist devient ses vidéos, mises en tête de file ; un visiteur garde sa limite. */
    private void derouler(List<String> videos) {
        if (videos.isEmpty()) return; String par = piste.par(); ServerPlayer lui = lieu.players().stream().filter(q -> nom(q).equals(par)).findFirst().orElse(null); int place = lui != null && equipage(lui) ? FILE - file.size() : Math.min(FILE - file.size(), FILE_INVITE - (int) file.stream().filter(q -> q.par().equals(par)).count());
        fermer(); position = 0; List<Morceau> m = new ArrayList<>(); for (String r : videos) if (m.size() < 1 + Math.max(0, place)) m.add(new Morceau(Morceau.Sorte.YOUTUBE, r, provisoire(r), par, false, 0)); piste = m.removeFirst(); file.addAll(0, m); setChanged();
    }
    /** En attendant le vrai titre, que le lecteur d'un joueur donnera. */
    private static String provisoire(String ref) { return "YouTube " + (Youtube.liste(ref) ? "playlist" : ref.substring(2)); }
    /** Qui entend, par quel haut-parleur, et à travers quoi. Les pièces sont relues deux fois par seconde. */
    private Diffuseur.Photo photo(ServerLevel n, GridContext c, List<EnceinteEntite> l, long t) {
        List<BlockPos> cases = new ArrayList<>(); cases.add(gridPos().relative(FootprintBlock.front(getBlockState()))); for (EnceinteEntite e : l) cases.add(e.devant()); int q = cases.size(); List<Vec3> ou = new ArrayList<>(q); Room[] salles = new Room[q]; for (int i = 0; i < q; i++) { ou.add(c.toWorld(Vec3.atCenterOf(cases.get(i)))); salles[i] = fermee(c.rooms().roomAt(cases.get(i))); }
        boolean relire = t - dernierePiece >= 10 || t < dernierePiece; if (relire) { dernierePiece = t; pieces.clear(); } List<Diffuseur.Auditeur> a = new ArrayList<>(); double p = portee();
        for (ServerPlayer j : n.players()) {
            Vec3 o = j.getEyePosition(); boolean pres = false; for (Vec3 v : ou) if (v.distanceToSqr(o) <= p * p) { pres = true; break; } if (!pres) continue; if (relire || !pieces.containsKey(j.getUUID())) pieces.put(j.getUUID(), PressureService.locate(j));
            var s = pieces.get(j.getUUID()); Room la = s == null ? null : fermee(s.room()); if (videMuet() && AtmosphereModel.density(n, o.y) < AIR && !(la != null && la.breathable() && s.manager() == c.rooms())) continue;
            boolean[] meme = new boolean[q]; for (int i = 0; i < q; i++) meme[i] = !etouffe || salles[i] == la; int k = Diffuseur.entendu(ou, meme, o, p); if (k >= 0) a.add(new Diffuseur.Auditeur(j.getUUID(), ou.get(k), !meme[k], cases.get(k)));
        }
        return new Diffuseur.Photo(n, a, p, volume / 100.0, Musiques.libre(piste.sorte(), piste.ref()), System.nanoTime());
    }
    /** Une pièce ouverte sur dehors ne retient pas le son. */
    private static Room fermee(Room r) { return r != null && r.isSealed() ? r : null; }
    private int position() { Lecture v = lecture; return v == null || !v.commencee() ? position : v.position(); }
    private void fermer() { if (suivi != null) { suivi = null; for (UUID u : spectateurs) cacher(lieu, u); spectateurs = Set.of(); } if (poste == null) return; position = position(); lecture = null; poste.close(); poste = null; }
    private void suivant() { fermer(); position = millis = 0; piste = file.isEmpty() ? null : file.removeFirst(); if (piste == null) joue = false; setChanged(); }
    @Override protected void arreter(GridContext c) { presence(c); fermer(); }
    @Override public void setRemoved() { fermer(); CONNUS.remove(id, this); super.setRemoved(); }
    @Override protected int aspect(GridContext c) { return !marche(c) || piste == null ? 2 : joue && (Diffuseur.vocal != null || piste.sorte() == Morceau.Sorte.YOUTUBE) ? 0 : 1; }
    private void dire(String cle, long t) { avis = cle; avisFin = t + 120; }

    // --- écran
    @Override protected void infos(CompoundTag t, ServerPlayer j) {
        GridContext c = gridContext(); if (c == null) return; long g = j.level().getGameTime(); t.putInt("panne", panne()); t.putBoolean("vocal", Diffuseur.vocal != null || piste != null && piste.sorte() == Morceau.Sorte.YOUTUBE); t.putBoolean("youtube", Reglages.r.jukeboxYoutube); t.putLong("cle", id); t.putBoolean("peut", peut(j)); t.putBoolean("equipage", equipage(j)); t.putBoolean("chef", proprietaire(j));
        t.putBoolean("joue", joue); t.putInt("reponses", reponses); t.putInt("volume", volume); t.putInt("portee", portee()); t.putInt("min", PORTEE_MIN); t.putInt("max", porteeMax()); t.putInt("verrou", verrou); t.putBoolean("etouffe", etouffe); t.putBoolean("vide", videMuet()); t.putBoolean("videImpose", Reglages.r.jukeboxVideMuetImpose); t.putBoolean("sites", !Reglages.r.jukeboxSites.isEmpty()); int m = Musiques.liste().size(); t.putInt("musiques", m); if (m == 0) Musiques.relire();
        if (!jam.isEmpty()) t.putString("jam", jam); if (g < avisFin && avisFin - g <= 120) t.putString("avis", avis); if (piste != null) { ligne(t, "p", piste); t.putInt("pos", position()); Lecture v = lecture; t.putBoolean("charge", joue && (piste.sorte() == Morceau.Sorte.YOUTUBE ? piste.duree() == 0 : v == null || !v.commencee())); if (v != null && v.direct) t.putBoolean("pdirect", true); }
        t.putInt("n", file.size()); for (int i = 0; i < file.size(); i++) { ligne(t, "f" + i, file.get(i)); t.putInt("f" + i + "h", file.get(i).marque()); }
        List<EnceinteEntite> l = enceintes(c); int k = 0; double kw = Reglages.r.jukeboxMw; for (EnceinteEntite e : l) { if (e.pret()) kw += Reglages.r.jukeboxMwParEnceinte; if (k >= 32) continue; t.putString("en" + k, e.customName()); t.putLong("eo" + k, e.gridPos().asLong()); t.putInt("ee" + k++, !e.isFunctional() ? 3 : !e.isEnabled() ? 0 : e.joue(g) ? 2 : 1); }
        t.putInt("e", k); t.putLong("ici", gridPos().asLong()); t.putInt("kw", (int) Math.round(kw * 1000)); t.putInt("vaisseau", c.ship().orElse(null) instanceof ShipEntity s ? s.getId() : -1);
    }
    private static void ligne(CompoundTag t, String p, Morceau m) { t.putString(p + "t", m.titre()); t.putString(p + "p", m.par()); t.putInt(p + "d", m.duree()); t.putInt(p + "s", m.sorte().ordinal()); t.putBoolean(p + "l", Musiques.libre(m.sorte(), m.ref())); }
    /** 0 : pause ou lecture ; 1 : suivant ; 2 : couper ; 3 : volume ; 4 : portée ; 5 : verrou ; 6 : retirer de la file (marque du morceau) ; 7 : couper une enceinte (sa place) ; 8 : la coque étouffe ; 9 : silence dans le vide. */
    @Override protected void geste(ServerPlayer j, int quoi, int a, ItemStack o, ModuleMenu m) {
        GridContext c = gridContext(); if (c == null) return; boolean regle = quoi == 5 ? proprietaire(j) : quoi >= 7 ? equipage(j) : peut(j); if (!regle) return;
        switch (quoi) {
            case 0 -> { if (a == 1) { if (tropTot(j)) return; if (piste == null) suivant(); joue = piste != null; } else { fermer(); joue = false; } }
            case 1 -> { if (!tropTot(j)) { suivant(); joue = piste != null; } }
            case 2 -> { fermer(); joue = false; piste = null; position = millis = 0; file.clear(); }
            case 3 -> volume = Math.clamp(a, 0, 100);
            case 4 -> portee = Math.clamp(a, PORTEE_MIN, porteeMax());
            case 5 -> verrou = Math.clamp(a, MOI, TOUS);
            case 6 -> { for (int i = 0; i < file.size(); i++) if (file.get(i).marque() == a) { if (equipage(j) || file.get(i).par().equals(nom(j))) file.remove(i); break; } }
            case 7 -> { for (EnceinteEntite e : enceintes(c)) if (Long.hashCode(e.gridPos().asLong()) == a) { if (AccessRules.mayAccess(j, c, e)) e.setEnabled(!e.isEnabled()); break; } }
            case 8 -> etouffe = a == 1;
            case 9 -> videMuet = a == 1;
            default -> { return; }
        }
        setChanged();
    }
    private static String nom(ServerPlayer j) { return j.getGameProfile().name(); }
    /** Un changement de musique par joueur toutes les jukeboxDelaiS secondes. */
    private boolean tropTot(ServerPlayer j) { long t = System.nanoTime(); Long d = DERNIER.get(j.getUUID()); if (d != null && t - d < Reglages.r.jukeboxDelaiS * 1_000_000_000L) { dire("jukebox.refus.tot", j.level().getGameTime()); return true; } DERNIER.put(j.getUUID(), t); return false; }
    /** Une adresse ou un titre tapé, une musique choisie, ou la liste demandée. */
    void texte(ServerPlayer j, JukeboxEnvois.Texte x) {
        long t = j.level().getGameTime(); if (x.quoi() == JukeboxEnvois.CATALOGUE) { if (Math.abs(t - listeDite) < 10) return; listeDite = t; Musiques.relire(); if (ServerPlayNetworking.canSend(j, JukeboxEnvois.Catalogue.TYPE)) ServerPlayNetworking.send(j, JukeboxEnvois.catalogue(x.menu())); return; }
        reponses++; avis = ""; if (!peut(j)) { dire("jukebox.refus.droit", t); return; } String s = x.texte().strip(), lien = Adresses.jam(s); if (tropTot(j)) return; if (lien != null) { jam = lien; dire("jukebox.jam.garde", t); setChanged(); return; }
        Morceau m; if (x.quoi() == JukeboxEnvois.MUSIQUE) m = s.length() < 3 ? null : Musiques.trouver(s.startsWith("r:") ? Morceau.Sorte.RADIO : Morceau.Sorte.SERVEUR, s.substring(2));
        else if (Youtube.site(s)) { if (!Reglages.r.jukeboxYoutube) { dire("jukebox.refus.youtube_coupe", t); return; } String r = Youtube.lire(s); if (r == null) { dire("jukebox.refus.youtube_lien", t); return; } m = new Morceau(Morceau.Sorte.YOUTUBE, r, provisoire(r), "", false, 0); }
        else if (s.contains("://")) { URI a; try { a = Adresses.lire(s, Reglages.r.jukeboxSites); } catch (Adresses.Refus r) { dire(r.cle, t); return; } String p = a.getPath() == null ? "" : a.getPath(), f = Mp3.propre(p.substring(p.lastIndexOf('/') + 1).replace('_', ' ')); m = new Morceau(Morceau.Sorte.ADRESSE, s, f.isEmpty() ? a.getHost() : f.toLowerCase(Locale.ROOT).endsWith(".mp3") ? f.substring(0, f.length() - 4) : f, "", false, 0); }
        else m = Musiques.chercher(s);
        if (m == null) { dire("jukebox.refus.inconnue", t); return; } String qui = nom(j); if (file.size() >= FILE || !equipage(j) && file.stream().filter(q -> q.par().equals(qui)).count() >= FILE_INVITE) { dire("jukebox.refus.plein", t); return; }
        m = new Morceau(m.sorte(), m.ref(), m.titre(), qui, m.libre(), m.duree()); Sono.LOG.info("Jukebox en {} : {} ajoute {} {}", gridPos().toShortString(), qui, m.sorte(), Mp3.propre(m.ref())); if (piste == null) { piste = m; position = 0; joue = true; } else file.add(m); setChanged();
    }

    // --- sauvegarde
    @Override protected void saveAdditional(ValueOutput o) {
        super.saveAdditional(o); o.putLong("jukebox", id); o.putInt("volume", volume); o.putInt("portee", portee); o.putInt("verrou", verrou); o.putBoolean("etouffe", etouffe); o.putBoolean("vide", videMuet); o.putBoolean("joue", joue); o.putInt("position", position()); o.putString("jam", jam); if (piste != null) piste.ecrire(o.child("piste")); var l = o.childrenList("file"); for (Morceau m : file) m.ecrire(l.addChild());
    }
    @Override protected void loadAdditional(ValueInput i) {
        super.loadAdditional(i); long k = i.getLongOr("jukebox", 0); if (k > 0) id = k; volume = Math.clamp(i.getIntOr("volume", 70), 0, 100); portee = Math.clamp(i.getIntOr("portee", 40), PORTEE_MIN, 1000); verrou = Math.clamp(i.getIntOr("verrou", EQUIPAGE), MOI, TOUS); etouffe = i.getBooleanOr("etouffe", true); videMuet = i.getBooleanOr("vide", true); joue = i.getBooleanOr("joue", false); position = Math.max(0, i.getIntOr("position", 0));
        String x = Adresses.jam(i.getStringOr("jam", "")); jam = x == null ? "" : x; piste = i.child("piste").map(Morceau::lire).orElse(null); file.clear(); for (ValueInput m : i.childrenListOrEmpty("file")) { Morceau q = Morceau.lire(m); if (q != null && file.size() < FILE) file.add(q); }
    }
}
