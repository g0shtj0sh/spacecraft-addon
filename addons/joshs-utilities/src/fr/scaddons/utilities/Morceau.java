package fr.scaddons.utilities;

import net.minecraft.world.level.storage.*;

/** Une piste de la file. ref : chemin dans le dossier de musiques, nom de la radio dans les réglages, ou adresse collée ; jamais un chemin libre. */
public record Morceau(Sorte sorte, String ref, String titre, String par, boolean libre, int duree) {
    public enum Sorte { SERVEUR, RADIO, ADRESSE, YOUTUBE }
    public Morceau connu(String t, int d) { return new Morceau(sorte, ref, t.isEmpty() ? titre : t, par, libre, d > 0 ? d : duree); }
    /** Reconnaît le morceau dans la file, même si elle a bougé entre-temps. */
    int marque() { return java.util.Objects.hash(sorte.ordinal(), ref, par); }
    public boolean direct() { return sorte == Sorte.RADIO; }
    void ecrire(ValueOutput o) { o.putInt("s", sorte.ordinal()); o.putString("r", ref); o.putString("t", titre); o.putString("p", par); o.putInt("d", duree); }
    /** « Libre » n'est jamais relu d'une sauvegarde ni d'un plan : Musiques.libre le dit, d'après le serveur d'aujourd'hui. */
    static Morceau lire(ValueInput i) {
        int s = i.getIntOr("s", -1); String r = i.getStringOr("r", ""); if (s < 0 || s >= Sorte.values().length || r.isEmpty() || r.length() > Adresses.LONGUEUR) return null; Sorte q = Sorte.values()[s]; if (q == Sorte.YOUTUBE && !Youtube.valable(r)) return null;
        return new Morceau(q, r, Mp3.propre(i.getStringOr("t", "")), Mp3.propre(i.getStringOr("p", "")), false, Math.max(0, i.getIntOr("d", 0)));
    }
}
