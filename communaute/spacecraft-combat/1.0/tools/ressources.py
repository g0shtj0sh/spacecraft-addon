"""Génère langues, icônes des munitions, recettes et tags de l'addon. Lancer depuis la racine du projet : python tools/ressources.py"""
import json, os
from PIL import Image

NS = "spacecraft_combat"
A = f"src/main/resources/assets/{NS}"
D = "src/main/resources/data"


def dump(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


L = {}


def t(key, fr, en):
    assert key not in L, key
    L[key] = (fr, en)


def group(prefix, rows):
    for key, fr, en in rows:
        t(prefix + key, fr, en)


# id, nom, nom court, infobulle (sans chiffre : les chiffres viennent du catalogue en service)
WEAPONS = [
    ("gatling", "Gatling", "Gatling", "Gatling", "Gatling", "", ""),
    ("standard_missile", "Lance-missiles standard", "Standard missile launcher", "Missile", "Missile", "", ""),
    ("heavy_machinegun", "Mitrailleuse lourde", "Heavy machine gun", "Mitrailleuse", "Machine gun",
     "Balles orange renforcées, contre les modules exposés. Après une série, passe au canon automatique.",
     "Reinforced orange rounds for exposed modules. After a burst, switch to the autocannon."),
    ("autocannon", "Canon automatique", "Autocannon", "Canon auto", "Autocannon",
     "Obus cinétiques à traînée orange qui frappent le premier bloc rencontré.", "Kinetic shells with an orange trail that hit the first block in the way."),
    ("heavy_cannon", "Canon lourd", "Heavy cannon", "Canon lourd", "Heavy cannon",
     "Obus rouge orangé. Deux coups au même endroit ouvrent une plaque légère.", "Red-orange shell. Two hits on the same spot open a light plate."),
    ("ion_cannon", "Canon ionique", "Ion cannon", "Ionique", "Ion",
     "Sphère bleue qui use vite les boucliers et peu la coque. Se vise comme la Gatling.", "Blue sphere that drains shields fast and barely hurts hull. Aims like the Gatling."),
    ("heavy_ion", "Canon ionique lourd", "Heavy ion cannon", "Ionique lourd", "Heavy ion",
     "Impulsion ionique concentrée contre les grands boucliers.", "Concentrated ion pulse against large shields."),
    ("light_laser", "Laser léger", "Light laser", "Laser léger", "Light laser",
     "Trait rouge instantané. Chaque impulsion a son propre point d'impact.", "Instant red beam. Each pulse has its own impact point."),
    ("heavy_laser", "Laser lourd", "Heavy laser", "Laser lourd", "Heavy laser",
     "Rayon rouge à cœur blanc qui atteint instantanément le bloc visé.", "White-cored red beam that instantly reaches the aimed block."),
    ("light_plasma", "Plasma léger", "Light plasma", "Plasma léger", "Light plasma",
     "Boules vert clair très efficaces sur la coque nue, à courte portée.", "Light green bolts, very strong on bare hull at short range."),
    ("medium_plasma", "Plasma moyen", "Medium plasma", "Plasma", "Plasma",
     "Charge comprimée lente. La suivante peut partir avant le premier impact.", "Slow compressed charge. The next one can leave before the first lands."),
    ("heavy_plasma", "Plasma lourd", "Heavy plasma", "Plasma lourd", "Heavy plasma",
     "Projectile vert à cœur blanc : brèche énorme, mais facile à esquiver de loin.", "White-cored green bolt: huge breach, but easy to dodge from afar."),
    ("light_missile", "Lance-missiles léger", "Light missile launcher", "Missile léger", "Light missile",
     "Roquettes tirées par paires, en ligne droite, avec un petit souffle.", "Rockets fired in pairs, straight ahead, with a small blast."),
    ("heavy_missile", "Lance-missiles lourd", "Heavy missile launcher", "Missile lourd", "Heavy missile",
     "Missile à propulsion orange vif dont l'explosion atteint plusieurs blocs.", "Bright orange missile whose blast reaches several blocks."),
    ("torpedo", "Lance-torpilles", "Torpedo launcher", "Torpille", "Torpedo",
     "Torpille lente et dévastatrice, pour les grandes cibles qui n'esquivent pas.", "Slow, devastating torpedo for large targets that cannot dodge."),
    ("artillery", "Canon d'artillerie explosive", "Explosive artillery", "Artillerie", "Artillery",
     "Obus à traînée orange qui explose au contact.", "Orange-trailed shell that explodes on contact."),
    ("railgun", "Railgun", "Railgun", "Railgun", "Railgun",
     "Garde la gâchette enfoncée jusqu'au départ. Relâcher annule sans perdre l'obus.", "Hold the trigger until it fires. Releasing cancels without losing the shell."),
    ("flak", "Canon à fragmentation", "Flak cannon", "Fragmentation", "Flak",
     "Une cartouche libère un cône d'éclats dorés, contre les cibles agiles.", "One cartridge releases a cone of golden shards against agile targets."),
    ("emp_cannon", "Canon EMP", "EMP cannon", "EMP", "EMP",
     "Impulsion violette. Deux impacts rapprochés sans bouclier coupent un module.", "Violet pulse. Two close hits without a shield shut a module down."),
    ("disruptor", "Disrupteur", "Disruptor", "Disrupteur", "Disruptor",
     "Anneau cyan qui retarde la reprise de charge du bouclier touché.", "Cyan ring that delays the recharge of the shield it hits."),
]
for wid, fr, en, sfr, sen, tfr, ten in WEAPONS:
    t(f"block.{NS}.{wid}", fr, en)
    t(f"gui.{NS}.short.{wid}", sfr, sen)
    if tfr:
        t(f"tooltip.{NS}.{wid}", tfr, ten)

for bid, fr, en, tfr, ten in [
    ("anti_emp_turret", "Tourelle anti-IEM", "Anti-EMP turret", "Intercepte seulement les impulsions EMP. Utilise des cartouches anti-IEM.",
     "Only intercepts EMP pulses. Uses anti-EMP cartridges."),
    ("power_distributor", "Répartiteur de puissance", "Power distributor",
     "Partage l'énergie entre armes, défense, propulsion, spéciaux et survie. Garde une réserve de batterie.",
     "Shares power between weapons, defence, propulsion, special and life support. Keeps a battery reserve."),
    ("load_shedding_relay", "Relais de délestage", "Load-shedding relay", "Coupe d'abord l'industrie, puis le secondaire, quand l'énergie manque.",
     "Cuts industry first, then secondary systems, when power runs short."),
    ("targeting_computer_basic", "Ordinateur de visée basique", "Basic targeting computer", "Désignation de cible, distance et vitesse. Aucun point d'avance.",
     "Target designation, distance and speed. No lead marker."),
    ("targeting_computer_advanced", "Ordinateur de visée avancé", "Advanced targeting computer", "Ajoute le point d'avance de l'arme de référence du groupe suivi.",
     "Adds the lead marker of the tracked group's reference weapon."),
    ("targeting_computer_military", "Ordinateur de visée militaire", "Military targeting computer",
     "Points d'avance de tous les groupes et estimation du bouclier adverse.", "Lead markers for every group and an estimate of the enemy shield."),
    ("creative_generator", "Générateur créatif", "Creative generator", "Énergie infinie, sans carburant. Réservé au mode créatif.",
     "Unlimited power, no fuel. Creative mode only."),
]:
    t(f"block.{NS}.{bid}", fr, en)
    t(f"tooltip.{NS}.{bid}", tfr, ten)

AMMO = [
    ("heavy_rounds", "Balles lourdes", "Heavy rounds", "Mitrailleuse lourde", "heavy machine gun"),
    ("autocannon_shells", "Obus de canon automatique", "Autocannon shells", "Canon automatique", "autocannon"),
    ("heavy_shell", "Obus lourd", "Heavy shell", "Canon lourd", "heavy cannon"),
    ("flak_cartridge", "Cartouche à éclats", "Flak cartridge", "Canon à fragmentation", "flak cannon"),
    ("piercing_shell", "Obus perforant", "Piercing shell", "Railgun", "railgun"),
    ("explosive_shell", "Obus explosif", "Explosive shell", "Canon d'artillerie explosive", "explosive artillery"),
    ("light_missile_round", "Missile léger", "Light missile", "Lance-missiles léger", "light missile launcher"),
    ("heavy_missile_round", "Missile lourd", "Heavy missile", "Lance-missiles lourd", "heavy missile launcher"),
    ("torpedo_round", "Torpille lourde", "Heavy torpedo", "Lance-torpilles", "torpedo launcher"),
    ("anti_emp_cartridge", "Cartouche anti-IEM", "Anti-EMP cartridge", "Tourelle anti-IEM", "anti-EMP turret"),
]
for iid, fr, en, ufr, uen in AMMO:
    t(f"item.{NS}.{iid}", fr, en)
    t(f"tooltip.{NS}.{iid}", f"Munition : {ufr[0].lower() + ufr[1:]}.", f"Ammunition: {uen}.")

G = f"gui.{NS}."
group(G + "state.", [
    ("ready", "Prêt", "Ready"), ("holding", "Maintien", "Holding"), ("charging", "Recharge", "Charging"), ("series", "Pause de série", "Burst pause"),
    ("condition", "Retenu", "Held"), ("no_power", "Sans énergie", "No power"), ("no_ammo", "Sans munition", "No ammo"),
    ("reserve", "Réserve atteinte", "Reserve hold"), ("flee", "Fuite", "Flee profile"), ("orientation", "Mal orienté", "Wrong facing"),
    ("emp", "Coupé par EMP", "EMP shutdown"), ("disabled", "Désactivé", "Disabled"), ("offline", "Hors service", "Offline")])
group(G + "type.", [
    ("kinetic", "Cinétique", "Kinetic"), ("ion", "Ionique", "Ion"), ("energy", "Énergétique", "Energy"), ("plasma", "Plasma", "Plasma"),
    ("explosive", "Explosif", "Explosive"), ("piercing", "Perforant", "Piercing"), ("fragmentation", "Fragmentation", "Fragmentation"),
    ("emp", "EMP", "EMP"), ("disruptor", "Disruption", "Disruption")])
for i in range(1, 7):
    t(G + f"group.{i}", f"Groupe {i}", f"Group {i}")
    t(f"key.{NS}.group_{i}", f"Groupe {i} : activer ou couper", f"Group {i}: toggle")
    t(f"action.{NS}.combat_group_{i}", f"Groupe de tir {i}", f"Weapon group {i}")
PROFILES = [
    ("balanced", "Équilibré", "Balanced", "Répartition égale pour patrouiller.", "Even split for patrols."),
    ("offensive", "Offensif", "Offensive", "Priorité aux armes.", "Weapons first."),
    ("defensive", "Défensif", "Defensive", "Priorité au bouclier et à la défense.", "Shield and defence first."),
    ("pursuit", "Poursuite", "Pursuit", "Priorité à la propulsion.", "Propulsion first."),
    ("flee", "Fuite", "Flee", "Aucune arme ne tire, même chargée. Bouclier et propulsion d'abord.", "No weapon fires, even charged. Shield and propulsion first."),
    ("custom", "Perso", "Custom", "Poids réglés à la main.", "Weights set by hand.")]
for pid, fr, en, tfr, ten in PROFILES:
    t(G + f"profile.{pid}", fr, en)
    t(G + f"profile.tip.{pid}", tfr, ten)
    if pid != "custom":
        t(f"key.{NS}.profile_{pid}", f"Profil {fr.lower()}", f"{en} profile")
group(G + "category.", [("weapons", "Armes", "Weapons"), ("defense", "Défense", "Defence"), ("propulsion", "Propulsion", "Propulsion"),
    ("special", "Spéciaux", "Special"), ("life", "Survie", "Life support"), ("tip", "Clic gauche : 5 points. Clic droit : 1 point.", "Left click: 5 points. Right click: 1 point.")])
order = {"i": ("industrie", "industry"), "s": ("secondaire", "secondary"), "p": ("primaire", "primary")}
for i, seq in enumerate(["isp", "ips", "sip", "spi", "pis", "psi"]):
    t(G + f"shed_order.{i}", "Coupe : " + " → ".join(order[c][0] for c in seq), "Cut: " + " → ".join(order[c][1] for c in seq))
    # Bouton du bloc : 100 pixels seulement.
    t(G + f"shed_order.short.{i}", *[" → ".join({"industrie": "Ind", "secondaire": "Sec", "primaire": "Prim"}[order[c][0]] for c in seq)] * 2)
for r in (0, 10, 25, 40):
    t(G + f"reserve.{r}", f"{r} %", f"{r} %")
group(G, [
    ("title", "Terminal de combat", "Combat terminal"), ("tab.weapons", "Armes", "Weapons"), ("tab.power", "Énergie", "Power"), ("tab.damage", "Avaries", "Damage"),
    ("secondary", "Groupe secondaire", "Secondary group"), ("profile", "Profil", "Profile"), ("reserve", "Réserve batterie", "Battery reserve"),
    ("reserve.tip", "Sous ce niveau, les batteries ne nourrissent plus les armes. Maintiens la touche de forçage pour passer outre.",
     "Below this level, batteries stop feeding weapons. Hold the override key to bypass."),
    ("reserve.suspended", "armes suspendues", "weapons held"), ("reserve.forced", "réserve forcée", "override active"),
    ("vital", "Part vitale", "Vital share"), ("shedding", "Délestage", "Load shedding"), ("shed_order", "Ordre de délestage", "Shedding order"),
    ("rename", "Renommer le groupe", "Rename group"), ("on", "Actif", "On"), ("off", "Coupé", "Off"),
    ("group.active.tip", "Un groupe coupé ne tire pas.", "A disabled group does not fire."),
    ("mode.0", "Salve", "Salvo"), ("mode.1", "Alterné", "Alternate"), ("mode.2", "Par paire", "Pairs"),
    ("mode.0.tip", "Toutes les armes prêtes tirent ensemble.", "All ready weapons fire together."),
    ("mode.1.tip", "Les armes tirent l'une après l'autre.", "Weapons fire one after the other."),
    ("mode.2.tip", "Les armes tirent deux par deux.", "Weapons fire two by two."),
    ("track", "Suivi", "Track"), ("track.tip", "Groupe suivi par le point d'avance.", "Group followed by the lead marker."),
    ("weight.tip", "Part de la puissance des armes donnée à ce groupe.", "Share of weapon power given to this group."),
    ("move.tip", "Ordre de priorité du groupe.", "Group priority order."), ("no_weapon", "Aucune arme sur ce vaisseau", "No weapon on this ship"),
    ("axes", "Axes de tir", "Fire axes"), ("axes.tip", "Montre où passe chaque canon. Aucun ordinateur requis.", "Shows where each barrel points. No computer needed."),
    ("markers", "Points d'avance", "Lead markers"), ("markers.tip", "Demande un ordinateur avancé ou militaire.", "Needs an advanced or military computer."),
    ("auto", "Retenue auto", "Auto hold"),
    ("auto.tip", "Retient les armes ioniques sur un bouclier rompu et les armes de coque sur un bouclier actif, si l'ordinateur le sait.",
     "Holds ion weapons on a broken shield and hull weapons on an active one, when the computer knows."),
    ("axis_distance", "Axes à %s m", "Axes at %s m"), ("axis_distance.tip", "Distance de lecture des axes sans cible.", "Reading distance of the axes without a target."),
    ("computer", "Visée : %s", "Targeting: %s"), ("computer.none", "aucun ordinateur", "no computer"), ("computer.targeting_computer_basic", "basique", "basic"),
    ("computer.targeting_computer_advanced", "avancé", "advanced"), ("computer.targeting_computer_military", "militaire", "military"),
    ("computer.tip", "Clique pour passer à l'ordinateur suivant. Après le dernier, le meilleur est choisi.",
     "Click for the next computer. After the last one, the best is chosen."),
    ("release", "Lâcher la cible", "Release target"),
    ("anti_emp.mode", "Interception", "Interception"), ("anti_emp.off", "non", "off"), ("anti_emp.economy", "éco", "saver"), ("anti_emp.full", "max", "full"),
    ("anti_emp.short", "Anti-IEM : %s", "Anti-EMP: %s"), ("anti_emp.tip", "%s prête(s) sur %s, %s cartouche(s).", "%s ready of %s, %s cartridge(s)."),
    ("hint", "Survole une arme : sa fiche. Clique un groupe : son nom.", "Hover a weapon for its sheet. Click a group to rename it."),
    ("arm_group.tip", "Mettre ou retirer du groupe %s.", "Add to or remove from group %s."),
    ("reference.tip", "Arme de référence du groupe suivi, celle du point d'avance.", "Reference weapon of the tracked group, used for the lead marker."),
    ("power.generation", "Production %s", "Production %s"), ("power.demand", "Demande %s", "Demand %s"), ("power.supplied", "Fourni %s", "Supplied %s"),
    ("power.battery", "Batteries %s / %s kWh", "Batteries %s / %s kWh"), ("power.margin", "Marge %s", "Margin %s"), ("power.deficit", "Déficit %s", "Deficit %s"),
    ("power.infinite", "infinie", "unlimited"),
    ("power.autonomy", "Autonomie %s", "Lasts %s"),
    ("no_distributor", "Répartiteur de puissance requis pour les profils et la réserve", "Power distributor required for profiles and reserve"),
    ("no_relay", "Relais de délestage requis", "Load-shedding relay required"), ("relay.on", "Délestage actif", "Shedding on"), ("relay.off", "Délestage coupé", "Shedding off"),
    ("relay.tip", "Coupe les équipements les moins utiles quand l'énergie manque.", "Cuts the least useful equipment when power runs short."),
    ("relay.order.tip", "Clique pour changer l'ordre des coupures.", "Click to change the cutting order."),
    ("shed.industry", "Industrie", "Industry"), ("shed.secondary", "Secondaire", "Secondary"), ("shed.primary", "Primaire", "Primary"),
    ("shed.line", "veut %s · plafond %s · reçoit %s", "wants %s · cap %s · gets %s"), ("shed.free", "veut %s · reçoit %s · sans plafond", "wants %s · gets %s · no cap"), ("shed.cut", "délesté", "shed"),
    ("shed.wait", "Retour possible dans %s s si la marge tient", "May resume in %s s if the margin holds"),
    ("shed.residual", "Déficit restant : le délestage ne suffit pas", "Deficit remains: shedding is not enough"),
    ("damage.functions", "Fonctions", "Functions"), ("damage.units", "Modules touchés : %s", "Damaged modules: %s"), ("damage.none", "Aucune avarie", "No damage"),
    ("damage.integrity_only", "PV %s %%", "HP %s%%"), ("damage.integrity", "PV %s %% · effet %s %%", "HP %s%% · output %s%%"),
    ("damage.tip", "Case %s, %s, %s. Clique pour le repérer dans la vue.", "Cell %s, %s, %s. Click to mark it in view."),
    ("function.thrust_forward", "Poussée avant", "Forward thrust"), ("function.thrust_backward", "Poussée arrière", "Reverse thrust"),
    ("function.thrust_left", "Poussée gauche", "Left thrust"), ("function.thrust_right", "Poussée droite", "Right thrust"),
    ("function.thrust_up", "Poussée haut", "Upward thrust"), ("function.thrust_down", "Poussée bas", "Downward thrust"),
    ("function.gyroscope", "Gyroscopes", "Gyroscopes"), ("function.shield", "Bouclier", "Shield"), ("function.anti_emp", "Anti-IEM", "Anti-EMP"),
    ("function.electronics", "Électronique", "Electronics"), ("function.production", "Production", "Production"), ("function.battery", "Batteries", "Batteries"),
    ("function.weapons", "Armes", "Weapons"), ("function.other", "Autres", "Other")])
group(G + "device.", [
    ("infinite", "Énergie infinie", "Unlimited power"),
    ("emp", "Coupé par EMP", "EMP shutdown"), ("offline", "Hors service", "Offline"), ("active", "En service", "Active"), ("standby", "En secours", "Standby"),
    ("unpowered", "Sans énergie", "Unpowered"), ("no_ammo", "Sans cartouche", "No cartridge"), ("charging", "Recharge", "Charging"), ("reload", "Rechargement", "Reloading")])
group(G + "sheet.", [
    ("type", "%s : bouclier %s %%, coque %s %%", "%s: shield %s%%, hull %s%%"), ("damage", "Dégâts : %s", "Damage: %s"), ("damage_many", "Dégâts : %s × %s", "Damage: %s × %s"),
    ("rate", "Cadence : %s tirs/s, soit %s dégâts/s en continu", "Rate: %s shots/s, %s sustained damage/s"), ("series", "Série de %s tirs, puis %s s de pause", "Burst of %s, then %s s pause"),
    ("hold", "Maintien de la gâchette : %s s", "Trigger hold: %s s"), ("range", "Portée : %s m à %s m/s", "Range: %s m at %s m/s"),
    ("range_instant", "Portée : %s m, instantané", "Range: %s m, instant"), ("power", "Énergie : %s kW, %s kJ par tir", "Power: %s kW, %s kJ per shot"),
    ("blast", "Souffle : %s blocs", "Blast: %s blocks"), ("pierce", "Traverse jusqu'à %s blocs", "Pierces up to %s blocks"), ("cone", "Cône de %s° de demi-angle", "Cone with %s° half-angle"),
    ("emp", "%s points EMP sur un module à %s blocs ou moins", "%s EMP points on one module within %s blocks"),
    ("disrupt", "Reprise du bouclier retardée à %s s", "Shield recharge delayed to %s s"), ("ammo", "Munition : %s", "Ammo: %s"),
    ("left", "Tirs restants dans la série : %s", "Shots left in the burst: %s"), ("reload_now", "Charge : %s %%", "Charge: %s%%")])

H = f"hud.{NS}."
group(H, [
    ("title", "COMBAT", "COMBAT"), ("closing", "approche", "closing"), ("leaving", "éloignement", "leaving"), ("shield.up", "Actif", "Active"), ("shield.down", "Rompu", "Broken"),
    ("shield.pause", "Bouclier : reprise", "Shield: resuming"), ("shield.broken", "Bouclier rompu", "Shield broken"), ("instant", "Instantané", "Instant"),
    ("hold", "maintien %s + %s", "hold %s + %s"), ("holding", "Maintien %s %%", "Hold %s%%"), ("axes", "Axes à %s m", "Axes at %s m"),
    ("incompatible", "%s hors axe", "%s off axis"), ("repair", "À réparer", "Repair"), ("anti_emp", "Anti-IEM", "Anti-EMP"),
    ("anti_emp.value", "%s/%s prête · %s", "%s/%s ready · %s"), ("emp_down", "Modules coupés : %s", "Modules down: %s"),
    ("reserve_hold", "Réserve : armes suspendues", "Reserve: weapons held"), ("group_off", "coupé", "off"),
    ("state.ready", "Prêt", "Ready"), ("state.reload", "Recharge", "Reload"), ("state.hold", "Maintien", "Hold"), ("state.obstructed", "Obstrué", "Obstructed"), ("state.hit", "Touche", "Hit"), ("state.unknown", "Inconnu", "Unknown"),
    ("state.out_of_range", "Hors portée", "Out of range"), ("state.no_solution", "Sans solution", "No solution"),
    ("state.out_of_service", "Hors service", "Out of service"), ("state.blocked", "Bloqué", "Blocked")])
t(f"key.category.{NS}.main", "SpaceCraft Combat", "SpaceCraft Combat")
group(f"key.{NS}.", [
    ("terminal", "Terminal de combat", "Combat terminal"), ("fire", "Tir (en plus du clic d'attaque)", "Fire (besides the attack button)"), ("designate", "Désigner la cible", "Designate target"),
    ("release", "Lâcher la cible", "Release target"), ("weapon_next", "Arme suivante", "Next weapon"), ("track_next", "Suivre le groupe suivant", "Track next group"), ("axes", "Afficher les axes", "Show axes"),
    ("markers", "Afficher les points d'avance", "Show lead markers"), ("profile_next", "Profil d'énergie suivant", "Next power profile"),
    ("force", "Forcer la réserve (maintenir)", "Override reserve (hold)")])
t(f"action.{NS}.combat_group_next", "Arme suivante", "Next weapon")
t(f"action.{NS}.combat_profile_next", "Profil d'énergie suivant", "Next power profile")
group(f"message.{NS}.", [
    ("no_station", "Terminal de combat : assieds-toi au poste de commande d'un vaisseau", "Combat terminal: sit at a ship's command station"),
    ("no_computer", "Aucun ordinateur de visée en service", "No working targeting computer"), ("axes.on", "Axes de tir affichés", "Firing axes shown"), ("axes.off", "Axes de tir masqués", "Firing axes hidden"),
    ("markers.on", "Points d'avance affichés", "Lead markers shown"), ("markers.off", "Points d'avance masqués", "Lead markers hidden"),
    ("markers.basic", "Points d'avance : il faut un ordinateur avancé ou militaire", "Lead markers need an advanced or military computer"),
    ("markers.no_target", "Points d'avance : désigne d'abord une cible (touche %s)", "Lead markers: designate a target first (%s key)"),
    ("no_target", "Aucun vaisseau au centre de la vue", "No ship at the centre of your view"),
    ("no_distributor", "Aucun répartiteur de puissance en service", "No working power distributor"),
    ("disruption.resume", "Bouclier : la recharge reprend", "Shield: recharge resumes"),
    ("disruption.end", "Bouclier : fin de l'immunité au disrupteur", "Shield: disruptor immunity over")])
group(f"command.{NS}.", [
    ("reload", "SpaceCraft Combat : configuration relue", "SpaceCraft Combat: configuration reloaded"),
    ("status", "Réseaux de combat : %s · tirs en vol : %s · intercepteurs : %s · départs : %s · impacts : %s · refus : %s · dernier tick : %s ms",
     "Combat networks: %s · shots in flight: %s · interceptors: %s · departures: %s · impacts: %s · refusals: %s · last tick: %s ms")])
import sons  # sous-titres des sons des armes
for key, (_, _, fr, en, _) in sons.SOUNDS.items():
    t(f"subtitles.{NS}.weapon.{key}", fr, en)
for k, (i, lang) in {"fr": (0, "fr_fr"), "en": (1, "en_us")}.items():
    dump(f"{A}/lang/{lang}.json", {key: v[i] for key, v in sorted(L.items())})

# --- Icônes des munitions, 16 × 16 --------------------------------------------------------------------------------------------
P = {".": (0, 0, 0, 0), "k": "14171a", "d": "2b3036", "m": "4a525b", "l": "7a848f", "w": "b9c2cb", "b": "8a5a24", "B": "c68a3c", "y": "f0c060",
     "o": "ff8a30", "O": "ffc070", "r": "b3271e", "R": "ff5a3c", "c": "1f8f9c", "C": "36e7ec", "v": "7a3fc0", "V": "c58cff"}


def rgba(c):
    v = P[c]
    return v if isinstance(v, tuple) else tuple(int(v[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def icon(name, rows):
    im = Image.new("RGBA", (16, 16))
    width = max(map(len, rows))
    ox, oy = (16 - width) // 2, (16 - len(rows)) // 2
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((ox + x, oy + y), rgba(c))
    os.makedirs(f"{A}/textures/item", exist_ok=True)
    im.save(f"{A}/textures/item/{name}.png")


def shell(tip, body, band, base, width, tip_h, body_h, base_h):
    """Obus vertical : pointe, corps avec bande, culot. Chaque teinte = (sombre, moyen, clair)."""
    rows = []
    for i in range(tip_h):
        w = max(2, round(width * (i + 1) / (tip_h + 0.5)))
        w += (w - width) % 2
        rows.append(("k" + tip[2] + tip[1] * max(0, w - 2) + tip[0] + "k")[:w + 2].center(width + 2, "."))
    for i in range(body_h):
        c = band if i in (1, 2) else body
        rows.append("k" + c[2] + c[1] * (width - 2) + c[0] + "k")
    for i in range(base_h):
        rows.append("k" + base[2] + base[1] * (width - 2) + base[0] + "k")
    rows.append("k" * (width + 2))
    return rows


def beside(*columns, gap=0):
    height = max(map(len, columns))
    padded = [["." * len(c[0])] * (height - len(c)) + c for c in columns]
    return [("." * gap).join(parts) for parts in zip(*padded)]


STEEL, DARK, BRASS = "mlw", "dml", "bBy"
icon("heavy_rounds", beside(*[shell("oOy", BRASS, BRASS, "bbB", 3, 3, 7, 1)] * 3))
icon("autocannon_shells", beside(*[shell(STEEL, BRASS, "oOO", "bbB", 4, 4, 8, 1)] * 2, gap=1))
icon("heavy_shell", shell("rRO", STEEL, "rRR", BRASS, 6, 5, 6, 3))
icon("flak_cartridge", shell("byy", DARK, "yyy", BRASS, 8, 1, 8, 3))
icon("piercing_shell", shell("lww", STEEL, "cCC", DARK, 2, 6, 7, 1))
icon("explosive_shell", shell("oOO", DARK, "ooO", BRASS, 8, 5, 5, 3))


def missile(tip, body, band, width, tip_h, body_h):
    rows = shell(tip, body, band, DARK, width, tip_h, body_h, 1)[:-1]
    fins = ["k" * 2 + "d" * (width + 2) + "k" * 2, "kd" + "d" * (width + 2) + "dk", "k." + "k" + "o" * width + "k" + ".k"]
    return [".." + r + ".." for r in rows] + fins


icon("light_missile_round", missile("rRR", STEEL, "rRR", 2, 3, 6))
icon("heavy_missile_round", missile("oOO", STEEL, "ooO", 4, 4, 8))
icon("torpedo_round", missile("rrR", DARK, "rRR", 6, 3, 9))
icon("anti_emp_cartridge", shell("vVV", STEEL, "vVV", "ccC", 6, 2, 7, 3))
for iid, *_ in AMMO:
    dump(f"{A}/models/item/{iid}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{iid}"}})
    dump(f"{A}/items/{iid}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{iid}"}})

# --- Recettes de l'assembleur --------------------------------------------------------------------------------------------------
I, N, M, S, PT, CU = "minecraft:iron_ingot", "spacecraft:nickel_ingot", "spacecraft:magnesium_powder", "spacecraft:silicon_wafer", "spacecraft:platinum_ingot", "minecraft:copper_ingot"
RECIPES = {  # résultat : (ingrédients, durée en ticks)
    "heavy_rounds": ([(I, 5), (N, 1), (M, 2)], 60),
    "autocannon_shells": ([(I, 6), (N, 1), (M, 2)], 70),
    "heavy_shell": ([(I, 2), (N, 1), (M, 1)], 30),
    "flak_cartridge": ([(I, 2), (CU, 1), (M, 1)], 30),
    "piercing_shell": ([(I, 4), (N, 2)], 80),
    "explosive_shell": ([(I, 3), (N, 1), (M, 3)], 60),
    "light_missile_round": ([(I, 3), (N, 1), (S, 1), (M, 2)], 60),
    "heavy_missile_round": ([(I, 10), (N, 4), (S, 2), (M, 8), (PT, 1)], 200),
    "torpedo_round": ([(I, 16), (N, 6), (S, 3), (M, 14), (PT, 2)], 320),
    "anti_emp_cartridge": ([(I, 6), (N, 2), (S, 1), (M, 4)], 120),
}
YIELD = {"anti_emp_cartridge": 4}  # objets par fabrication, 1 sinon : arrêter une impulsion ne doit pas coûter plus que la tirer
assert set(RECIPES) == {a[0] for a in AMMO}
for rid, (parts, time) in RECIPES.items():
    dump(f"{D}/{NS}/recipe/assembling/{rid}.json", {
        "type": "spacecraft:assembling",
        "ingredients": [{**({"count": n} if n > 1 else {}), "ingredient": item} for item, n in parts],
        "result": {"id": f"{NS}:{rid}", **({"count": YIELD[rid]} if rid in YIELD else {})}, "time": time})

BLOCKS = [w[0] for w in WEAPONS if w[5]] + ["anti_emp_turret", "power_distributor", "load_shedding_relay", "targeting_computer_basic",
                                           "targeting_computer_advanced", "targeting_computer_military", "creative_generator"]
values = {"values": [f"{NS}:{b}" for b in BLOCKS]}
dump(f"{D}/spacecraft/tags/block/grid_member.json", values)
dump(f"{D}/minecraft/tags/block/mineable/pickaxe.json", values)
print(len(L), "textes,", len(AMMO), "munitions,", len(BLOCKS), "blocs")

# Planche de contrôle des icônes, hors du jar.
sheet = Image.new("RGBA", (16 * 12 * 5, 16 * 12 * 2), (110, 115, 120, 255))
for i, (iid, *_) in enumerate(AMMO):
    im = Image.open(f"{A}/textures/item/{iid}.png").resize((192, 192), 0)
    sheet.paste(im, (i % 5 * 192, i // 5 * 192), im)
sheet.save("build/icones.png")
