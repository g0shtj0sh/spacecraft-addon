package fr.scaddons.creatif.reglages;

import com.mojang.serialization.Codec;
import com.spacecraft.gps.GpsNames;
import com.spacecraft.logic.ActionList;
import com.spacecraft.logic.ActionSlot;
import com.spacecraft.logic.ActionTarget;
import com.spacecraft.logic.CommonFields;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongUnaryOperator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * LISTE BLANCHE des réglages d'un bloc. Tout ce qui n'est pas nommé ici est jeté : contenus, énergie, gaz, carburant,
 * munitions, propriétaire, droits, états en cours. Chaque valeur est relue et réécrite dans son type, taille limitée :
 * un plan peut venir d'un inconnu. Même filtre à la capture, à la lecture d'un fichier et à la pose.
 */
public final class FiltreReglages {
    private FiltreReglages() {}

    public static final int SOURCE_MAX = 8000;
    /** Réglages qui AGISSENT avec les droits du propriétaire du bloc (actions, conditions, programmes). */
    static final Set<String> ACTIFS = Set.of("toolbar", "actions", "on_met", "on_cleared", "on_detect", "on_lost",
        "button_0", "button_1", "button_2", "button_3", "targets", "source", "frequency", "target_players", "target_ships",
        "persist", "stopped", "continuous", "anyone", "running", "remaining", "autopilot");

    /** Relit une valeur ; null = jetée. « ref » traduit l'identifiant d'un bloc visé, 0 = cible retirée. */
    private interface Lecteur {
        @Nullable Tag lire(Tag t, LongUnaryOperator ref);
    }

    private static final Codec<List<ActionTarget>> CIBLES = ActionList.lenientList(ActionTarget.CODEC);
    private static final Map<String, Lecteur> CHAMPS = new HashMap<>();
    private static final Map<String, Lecteur> JOINT = new HashMap<>();
    private static final Map<String, Lecteur> PILOTE = new HashMap<>();
    private static final Map<String, Lecteur> ROUE = new HashMap<>();

    static {
        // communs
        CHAMPS.put("enabled", (t, r) -> t instanceof NumericTag n && n.byteValue() == 0 ? ByteTag.valueOf(false) : null);
        CHAMPS.put("custom_name", (t, r) -> texte(t instanceof StringTag s ? CommonFields.sanitizeName(s.value()) : ""));
        CHAMPS.put("groups", (t, r) -> groupes(t));
        // actions
        for (String k : List.of("toolbar", "actions", "on_met", "on_cleared", "on_detect", "on_lost", "button_0", "button_1", "button_2", "button_3")) {
            CHAMPS.put(k, FiltreReglages::actions);
        }
        CHAMPS.put("targets", FiltreReglages::cibles);
        CHAMPS.put("labels", (t, r) -> etiquettes(t));
        // logique
        CHAMPS.put("delay", FiltreReglages::entier);
        CHAMPS.put("filters", FiltreReglages::entier);
        CHAMPS.put("frame", FiltreReglages::entier);
        CHAMPS.put("extents", (t, r) -> t instanceof IntArrayTag a && a.getAsIntArray().length == 6 ? new IntArrayTag(a.getAsIntArray().clone()) : null);
        CHAMPS.put("property", (t, r) -> t instanceof StringTag s && ActionSlot.isValidId(s.value()) ? s : null);
        CHAMPS.put("comparator", FiltreReglages::mot);
        CHAMPS.put("combine", FiltreReglages::mot);
        CHAMPS.put("threshold", FiltreReglages::reel);
        CHAMPS.put("source", (t, r) -> t instanceof StringTag s && !s.value().isBlank() ? StringTag.valueOf(coupe(s.value(), SOURCE_MAX)) : null);
        CHAMPS.put("frequency", FiltreReglages::entier);
        // machines
        CHAMPS.put("Filter", (t, r) -> trieur(t));
        CHAMPS.put("charge_mode", FiltreReglages::mot);
        CHAMPS.put("transfer_mode", FiltreReglages::mot);
        CHAMPS.put("auto_lock", FiltreReglages::vrai);
        CHAMPS.put("redstone", FiltreReglages::vrai);
        CHAMPS.put("length", FiltreReglages::entier);
        CHAMPS.put("range", (t, r) -> t instanceof IntTag ? entier(t, r) : reel(t, r));
        CHAMPS.put("target_players", FiltreReglages::vrai);
        CHAMPS.put("target_ships", FiltreReglages::vrai);
        CHAMPS.put("hx", FiltreReglages::entier);
        CHAMPS.put("hy", FiltreReglages::entier);
        CHAMPS.put("hz", FiltreReglages::entier);
        CHAMPS.put("strength", FiltreReglages::reel);
        // nouveautés de SpaceCraft 0.3.0
        CHAMPS.put("requests", (t, r) -> t instanceof NumericTag n && n.byteValue() == 0 ? ByteTag.valueOf(false) : null);
        CHAMPS.put("power_limit", FiltreReglages::entier);
        // pilote automatique : mode et vitesse. Jamais ses points (positions du monde de l'auteur), ni « engagé », ni sa cible
        PILOTE.put("mode", (t, r) -> t instanceof StringTag s && Set.of("one_way", "round_trip", "patrol").contains(s.value()) ? s : null);
        PILOTE.put("speed", FiltreReglages::reel);
        PILOTE.put("route_mode", (t, r) -> t instanceof StringTag s && Set.of("one_way", "round_trip", "patrol").contains(s.value()) ? s : null);
        CHAMPS.put("autopilot", (t, r) -> enfant(t, PILOTE, r));
        // joints et roues : réglages seulement, ni position actuelle, ni lien, ni commande forcée
        for (String k : List.of("velocity", "target", "lower", "upper", "effort")) JOINT.put(k, FiltreReglages::reel);
        JOINT.put("mode", FiltreReglages::mot);
        JOINT.put("locked", FiltreReglages::bool);
        JOINT.put("auto_head", FiltreReglages::bool);
        for (String k : List.of("strength", "damping", "friction", "power")) ROUE.put(k, FiltreReglages::entier);
        for (String k : List.of("height", "travel", "max_speed", "max_steer")) ROUE.put(k, FiltreReglages::reel);
        for (String k : List.of("invert_propulsion", "invert_steering", "propulsion", "steering", "brake", "handbrake")) ROUE.put(k, FiltreReglages::bool);
        CHAMPS.put("joint", (t, r) -> enfant(t, JOINT, r));
        CHAMPS.put("wheel", (t, r) -> enfant(t, ROUE, r));
    }

    // ---- partie privée (0.9.0) : remise seulement sur un plan prouvé comme venant du poseur (Confiance) ----

    /** Ce qui agit seul ou parle du monde de l'auteur : mémoire et marche d'un programme, parcours, tir continu, droits du panneau, projecteur. */
    private static final Map<String, Lecteur> ETATS = new HashMap<>();
    /** Ce que contient le bloc : Blueprint créatif seulement, joueur en mode créatif. */
    private static final Map<String, Lecteur> CONTENUS = new HashMap<>();
    private static final Map<String, Lecteur> PARCOURS = new HashMap<>();
    private static final Map<String, Lecteur> ROUE_FORCEE = new HashMap<>();
    static final int MAX_OBJETS = 256, MAX_POINTS = 32, MAX_MEMOIRE = 256;

    static {
        ETATS.put("persist", FiltreReglages::memoire);
        ETATS.put("stopped", FiltreReglages::bool); // écrit même à « non » : le programme tournait
        ETATS.put("continuous", FiltreReglages::vrai);
        ETATS.put("anyone", FiltreReglages::vrai);
        ETATS.put("running", FiltreReglages::vrai);
        ETATS.put("remaining", (t, r) -> t instanceof NumericTag n && n.intValue() > 0 ? IntTag.valueOf(n.intValue()) : null);
        ETATS.put("yaw", FiltreReglages::reel);
        ETATS.put("pitch", FiltreReglages::reel);
        ETATS.put("blueprint", (t, r) -> t instanceof CompoundTag c ? c : null); // contrôlé à la pose, comme un fichier (PoseReglages)
        ETATS.put("offset", (t, r) -> t instanceof IntArrayTag a && a.getAsIntArray().length == 3 ? a : null);
        ETATS.put("rotation", FiltreReglages::entier);
        PARCOURS.put("points", (t, r) -> t instanceof ListTag l && !l.isEmpty() && l.size() <= MAX_POINTS ? l : null);
        PARCOURS.put("index", FiltreReglages::entier);
        PARCOURS.put("direction", FiltreReglages::entier);
        ETATS.put("autopilot", (t, r) -> t instanceof CompoundTag c && c.contains("points") ? enfant(t, PARCOURS, r) : null);

        for (String k : List.of("propulsion_override", "steering_override")) ROUE_FORCEE.put(k, FiltreReglages::entier);
        ETATS.put("wheel", (t, r) -> enfant(t, ROUE_FORCEE, r)); // commandes forcées : la roue tourne toute seule

        CONTENUS.put("Items", (t, r) -> t instanceof ListTag l && !l.isEmpty() && l.size() <= MAX_OBJETS ? l : null);
        CONTENUS.put("queue", (t, r) -> t instanceof ListTag l && !l.isEmpty() && l.size() <= MAX_OBJETS ? l : null);
        CONTENUS.put("rounds", (t, r) -> quantite(t) == null ? null : entier(t, r));
        CONTENUS.put("refine_fractions", (t, r) -> t instanceof CompoundTag c && !c.isEmpty() && c.size() <= MAX_OBJETS ? c : null);
        for (String k : List.of("stored", "fuel", "litres", "ice_reserve", "oxygen", "hydrogen", "scan_charge", "assembly_progress", "refine_progress")) {
            CONTENUS.put(k, (t, r) -> quantite(t));
        }
    }

    public static CompoundTag etats(CompoundTag brut, LongUnaryOperator ref) {
        return passer(brut, ETATS, ref);
    }

    public static CompoundTag contenus(CompoundTag brut) {
        return passer(brut, CONTENUS, id -> 0L);
    }

    private static CompoundTag passer(CompoundTag brut, Map<String, Lecteur> champs, LongUnaryOperator ref) {
        return enfant(brut, champs, ref) instanceof CompoundTag c ? c : new CompoundTag();
    }

    /** Tous les champs gardés, pour l'essai qui parcourt les blocs de SpaceCraft : « champ » ou « groupe.champ ». */
    public static Set<String> champsGardes() {
        Set<String> out = new java.util.TreeSet<>();
        out.addAll(CHAMPS.keySet());
        out.addAll(ETATS.keySet());
        out.addAll(CONTENUS.keySet());
        out.removeAll(Set.of("joint", "wheel", "autopilot"));
        out.add("joint.value"); // dans le lien de la partie mobile (Tetes)
        JOINT.keySet().forEach(k -> out.add("joint." + k));
        ROUE.keySet().forEach(k -> out.add("wheel." + k));
        ROUE_FORCEE.keySet().forEach(k -> out.add("wheel." + k));
        PILOTE.keySet().forEach(k -> out.add("autopilot." + k));
        PARCOURS.keySet().forEach(k -> out.add("autopilot." + k));
        return out;
    }

    private static @Nullable Tag quantite(Tag t) {
        return t instanceof NumericTag n && Double.isFinite(n.doubleValue()) && n.doubleValue() > 0 ? DoubleTag.valueOf(n.doubleValue()) : null;
    }

    /** Variables d'un programme ; une variable qui désigne un bloc est retraduite comme une action. */
    private static @Nullable Tag memoire(Tag t, LongUnaryOperator ref) {
        if (!(t instanceof ListTag l) || l.isEmpty() || l.size() > MAX_MEMOIRE) return null;
        ListTag out = new ListTag();
        for (Tag e : l) {
            if (!(e instanceof CompoundTag c)) continue;
            CompoundTag v = c.copy(); // { name, value: { type, ... } } ; { type: "ref", id, label } = un bloc
            if (v.get("value") instanceof CompoundTag val && "ref".equals(val.getStringOr("type", ""))) {
                long id = val.getLongOr("id", 0L), neuf = id == 0L ? 0L : ref.applyAsLong(id);
                if (neuf != 0L) {
                    val.putLong("id", neuf);
                } else { // le bloc n'est pas dans le plan
                    CompoundTag rien = new CompoundTag();
                    rien.putString("type", "nil");
                    v.put("value", rien);
                }
            }
            out.add(v);
        }
        return out.isEmpty() ? null : out;
    }

    public static CompoundTag filtrer(CompoundTag brut, LongUnaryOperator ref) {
        CompoundTag out = new CompoundTag();
        CHAMPS.forEach((cle, lecteur) -> {
            Tag t = brut.get(cle);
            Tag lu = t == null ? null : lecteur.lire(t, ref);
            if (lu != null) out.put(cle, lu);
        });
        return out;
    }

    private static @Nullable Tag enfant(Tag t, Map<String, Lecteur> champs, LongUnaryOperator ref) {
        if (!(t instanceof CompoundTag c)) return null;
        CompoundTag out = new CompoundTag();
        champs.forEach((cle, lecteur) -> {
            Tag v = c.get(cle);
            Tag lu = v == null ? null : lecteur.lire(v, ref);
            if (lu != null) out.put(cle, lu);
        });
        return out.isEmpty() ? null : out;
    }

    private static @Nullable Tag entier(Tag t, LongUnaryOperator r) {
        return t instanceof NumericTag n ? IntTag.valueOf(n.intValue()) : null;
    }

    private static @Nullable Tag reel(Tag t, LongUnaryOperator r) {
        return t instanceof NumericTag n && Double.isFinite(n.doubleValue()) ? DoubleTag.valueOf(n.doubleValue()) : null;
    }

    private static @Nullable Tag bool(Tag t, LongUnaryOperator r) {
        return t instanceof NumericTag n ? ByteTag.valueOf(n.byteValue() != 0) : null;
    }

    /** Case dont la valeur d'usine est « non » : gardée seulement si elle est cochée. */
    private static @Nullable Tag vrai(Tag t, LongUnaryOperator r) {
        return t instanceof NumericTag n && n.byteValue() != 0 ? ByteTag.valueOf(true) : null;
    }

    /** Nom d'un choix de SpaceCraft (mode, comparateur). */
    private static @Nullable Tag mot(Tag t, LongUnaryOperator r) {
        return t instanceof StringTag s && ActionSlot.isValidId(s.value()) ? s : null;
    }

    private static @Nullable Tag texte(String s) {
        return s.isEmpty() ? null : StringTag.valueOf(s);
    }

    private static String coupe(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static @Nullable Tag groupes(Tag t) {
        if (!(t instanceof ListTag l)) return null;
        Set<String> noms = new LinkedHashSet<>();
        for (Tag e : l) {
            if (noms.size() >= CommonFields.MAX_GROUPS) break;
            String nom = e instanceof StringTag s ? CommonFields.sanitizeGroup(s.value()) : "";
            if (!nom.isEmpty()) noms.add(nom);
        }
        return noms.isEmpty() ? null : liste(noms);
    }

    private static @Nullable Tag etiquettes(Tag t) {
        if (!(t instanceof ListTag l) || l.size() > 4) return null;
        List<String> noms = new java.util.ArrayList<>();
        for (Tag e : l) noms.add(e instanceof StringTag s ? GpsNames.sanitize(s.value(), 16) : "");
        return noms.stream().allMatch(String::isEmpty) ? null : liste(noms);
    }

    private static ListTag liste(Iterable<String> noms) {
        ListTag out = new ListTag();
        for (String n : noms) out.add(StringTag.valueOf(n));
        return out;
    }

    /** Cible retraduite, ou null si elle ne mène plus nulle part. */
    private static @Nullable ActionTarget cible(ActionTarget t, LongUnaryOperator ref) {
        if (t instanceof ActionTarget.BlockRef b) {
            long id = b.blockId() == 0L ? 0L : ref.applyAsLong(b.blockId());
            return id == 0L ? null : new ActionTarget.BlockRef(id);
        }
        return t instanceof ActionTarget.GroupRef g && g.name().isEmpty() ? null : t;
    }

    private static @Nullable Tag actions(Tag t, LongUnaryOperator ref) {
        ActionList lue = ActionList.CODEC.parse(NbtOps.INSTANCE, t).result().orElse(null);
        if (lue == null) return null;
        ActionList out = ActionList.EMPTY;
        for (int i = 0; i < ActionList.SIZE; i++) {
            ActionSlot slot = lue.get(i).orElse(null);
            ActionTarget cible = slot == null ? null : cible(slot.target(), ref);
            if (cible != null) out = out.with(i, Optional.of(slot.withTarget(cible)));
        }
        return out.isEmpty() ? null : ActionList.CODEC.encodeStart(NbtOps.INSTANCE, out).getOrThrow();
    }

    private static @Nullable Tag cibles(Tag t, LongUnaryOperator ref) {
        List<ActionTarget> lues = CIBLES.parse(NbtOps.INSTANCE, t).result().orElse(List.of());
        Set<ActionTarget> out = new LinkedHashSet<>();
        for (ActionTarget lue : lues) {
            ActionTarget c = out.size() < 8 ? cible(lue, ref) : null;
            if (c != null) out.add(c);
        }
        return out.isEmpty() ? null : CIBLES.encodeStart(NbtOps.INSTANCE, List.copyOf(out)).getOrThrow();
    }

    /** Trieur : la SORTE d'objet seulement (ni quantité, ni données d'objet). */
    private static @Nullable Tag trieur(Tag t) {
        if (!(t instanceof ListTag l)) return null;
        ListTag out = new ListTag();
        for (Tag e : l) {
            if (out.size() >= 18 || !(e instanceof CompoundTag c)) continue;
            int case_ = c.getIntOr("Slot", -1);
            Identifier id = Identifier.tryParse(c.getStringOr("id", ""));
            if (case_ < 0 || case_ >= 18 || id == null || !BuiltInRegistries.ITEM.containsKey(id)) continue;
            CompoundTag g = new CompoundTag();
            g.putByte("Slot", (byte) case_);
            g.putString("id", id.toString());
            g.putInt("count", 1);
            out.add(g);
        }
        return out.isEmpty() ? null : out;
    }
}
