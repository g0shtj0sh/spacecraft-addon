package fr.spaceguide;

import com.spacecraft.core.definition.BlockDefinitions;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Les objets (outils, bouteilles, munitions) et les blocs arrivés avec SpaceCraft 0.3.0. */
final class ItemGuides {
	private static final String ARMOR = "light_armor_block";
	private static final int BLUE = 0x4AA8FF;

	private ItemGuides() {
	}

	static void register(BiConsumer<String, Consumer<Guide>> on) {
		tools(on);
		gas(on);
		ammo(on);
		seats(on);
		drones(on);
	}

	// ---------------------------------------------------------------- outils

	private static void tools(BiConsumer<String, Consumer<Guide>> on) {
		on.accept("construction_tool", g -> g
			.fact("Palette : touche G").fact("Tourner le bloc : touche R").fact("Accroupi + clic droit : reprendre le bloc visé")
			.see("welder", "grinder", "survival_kit").view(Math.PI - 0.6)
			.step("Choisis un bloc", "Avec l'outil de construction en main, appuie sur G. La palette montre tous les blocs de SpaceCraft, rangés par famille.")
			.player(-2, 0, 0, 90, 10, "construction_tool", "").fill(1, 0, -1, 3, 0, 1, ARMOR)
			.step("Pose le squelette", "Clic droit pour poser. Tu n'obtiens d'abord qu'une armature : la première pièce du bloc est prise dans ton inventaire.")
			.player(-2, 0, 0, 90, 10, "construction_tool", "tape").wait(0.6).block(1, 1, -1, ARMOR, "build_stage=frame").wait(1.1).block(1, 1, 0, ARMOR, "build_stage=frame").wait(1.1).block(1, 1, 1, ARMOR, "build_stage=frame")
			.step("Termine à la soudeuse", "Une armature n'est ni solide ni étanche. Prends la soudeuse pour ajouter les autres pièces et finir le bloc.")
			.player(-1, 0, 0, 90, 5, "welder", "vise").wait(0.8).change(1, 1, -1, ARMOR, "build_stage=complete").wait(0.9).change(1, 1, 0, ARMOR, "build_stage=complete").wait(0.9).change(1, 1, 1, ARMOR, "build_stage=complete"));
		on.accept("welder", g -> g
			.fact("Utilise l'énergie de ta combinaison").fact("Environ 15 minutes de soudure par charge").see("construction_tool", "grinder", "ship_welder").view(Math.PI - 0.6)
			.step("Elle finit les blocs", "Garde le clic droit appuyé sur une armature. Les pièces partent de ton inventaire, et le bloc se construit par étapes.")
			.fill(1, 0, -1, 1, 0, 1, ARMOR).block(1, 1, 0, ARMOR, "build_stage=frame").player(-1, 0, 0, 90, 5, "welder", "vise").wait(1.4).change(1, 1, 0, ARMOR, "build_stage=partial").wait(1.4).change(1, 1, 0, ARMOR, "build_stage=complete")
			.step("Elle répare aussi", "Un bloc abîmé par un choc ou un tir se répare de la même façon. S'il manque une pièce, elle te dit laquelle.")
			.change(1, 1, 0, ARMOR, "build_stage=partial").wait(1.8).change(1, 1, 0, ARMOR, "build_stage=complete")
			.step("Et les hologrammes", "Vise l'hologramme d'un projecteur : elle pose le bon bloc au bon endroit, puis elle le soude.")
			.zone(BLUE, 1, 1, -1, 2, 3, 2).wait(0.8).block(1, 1, -1, ARMOR).wait(0.8).block(1, 1, 1, ARMOR).wait(0.8).block(1, 2, 0, ARMOR));
		on.accept("grinder", g -> g
			.fact("Utilise l'énergie de ta combinaison").fact("Rend tous les composants").see("welder", "ship_grinder", "construction_tool").view(Math.PI - 0.6)
			.step("Elle démonte", "Garde le clic droit appuyé sur un bloc de SpaceCraft : la meuleuse le défait étape par étape.")
			.fill(1, 0, -1, 1, 0, 1, ARMOR).block(1, 1, 0, "heavy_armor_block").player(-1, 0, 0, 90, 5, "grinder", "vise").wait(1.2).change(1, 1, 0, "heavy_armor_block", "build_stage=partial").wait(1.2).change(1, 1, 0, "heavy_armor_block", "build_stage=frame").wait(0.8).gone(1, 1, 0)
			.step("Tu récupères tout", "Les composants reviennent dans ton inventaire. Tu peux donc changer d'avis sans rien perdre.")
			.items("steel_plate", 1, 0.6, 0, -1, 0.6, 0).items("metal_grid", 1, 0.6, 1, -1, 0.6, 0)
			.step("Pratique sur les épaves", "Un vaisseau abandonné est une mine de composants. Emporte la meuleuse dès que tu pars explorer."));
		on.accept("hand_drill", g -> g
			.fact("Utilise l'énergie de ta combinaison").fact("Environ 10 minutes de forage par charge").see("ship_drill", "refinery", "small_cargo_container").view(Math.PI - 0.6)
			.step("Elle creuse large", "Garde le clic droit appuyé : la foreuse enlève tout un volume de roche d'un coup, bien plus qu'une pioche.")
			.fill(1, 0, -1, 3, 2, 1, "minecraft:stone").change(2, 1, 0, "nickel_ore").player(-1, 0, 0, 90, 5, "hand_drill", "vise").wait(1.0).gone(1, 1, 0).gone(1, 2, 0).gone(1, 1, 1).gone(1, 2, 1).gone(1, 1, -1).gone(1, 2, -1)
			.step("Le butin vient à toi", "Le minerai et la pierre arrivent directement dans ton inventaire. Garde de la place.")
			.wait(0.6).gone(2, 1, 0).items("raw_nickel", 2, 0.4, 0, -1, 0.4, 0)
			.step("Et pour miner en grand", "Quand tu auras un vaisseau, monte une foreuse de vaisseau à l'avant : elle creuse plus vite et remplit les conteneurs.")
			.leave().in("ship").block(-1, 0, 0, "ship_drill", "facing=east").tube(-2, 0, 0, "ew").block(-3, 0, 0, "small_cargo_container").in(""));
		on.accept("grid_converter", g -> g
			.fact("Les blocs reliés deviennent un vaisseau").fact("Le même geste le retransforme en blocs").see("cockpit", "gyroscope", "atmospheric_thruster").view(Math.PI - 0.6)
			.step("Des blocs qui ne bougent pas", "Tant que tu construis, ton vaisseau est fait de blocs normaux, posés dans le monde.")
			.in("ship").fill(0, 1, 0, 2, 1, 3, ARMOR).block(1, 2, 0, "cockpit").block(0, 2, 3, "battery", "charge=3").block(2, 2, 3, "gyroscope").block(0, 0, 0, "landing_gear", "facing=down").block(2, 0, 0, "landing_gear", "facing=down").block(0, 0, 3, "landing_gear", "facing=down").block(2, 0, 3, "landing_gear", "facing=down").in("")
			.player(-2, 0, 1, 90, 5, "grid_converter", "")
			.step("Clic droit, et il s'assemble", "Vise n'importe quel bloc de la construction. Tout ce qui se touche devient un seul vaisseau, et son poids s'affiche.")
			.player(-2, 0, 1, 90, 5, "grid_converter", "tape").wait(0.5).zone(Guide.GOOD, 0, 0, 0, 3, 4, 4)
			.step("Il peut bouger", "Il obéit maintenant à la gravité, aux propulseurs et aux chocs. Vérifie qu'il est posé sur quelque chose avant de cliquer !")
			.player(-2, 0, 1, 90, -10, "grid_converter", "").sway("ship", 0, 1.2, 0, 5)
			.step("Attention au sol", "Si ta construction touche d'autres blocs de SpaceCraft, comme ta base, ils partent avec. Laisse un espace, ou pose-la sur de la pierre."));
		on.accept("paint_gun", g -> g
			.fact("Couleurs et finitions : touche B").fact("Échanger les deux couleurs : touche X").fact("Peint l'armure légère, l'armure lourde et les vitres").see(ARMOR, "heavy_armor_block", "window_block").view(Math.PI - 0.6)
			.step("Mets de la couleur", "Clic droit sur un bloc d'armure ou une vitre pour le peindre. Accroupi + clic droit : tu reprends la couleur du bloc visé.")
			.fill(1, 0, -2, 1, 2, 2, ARMOR).player(-1, 0, 0, 90, 0, "paint_gun", "vise").wait(0.4).brush(0x2F7FD8, "STANDARD").paint(1, 2, -2, 1, 2, 2, 0.3).brush(0xE9EDF2, "STANDARD").paint(1, 0, -2, 1, 1, 2, 0.12)
			.step("Choisis la finition", "Appuie sur B : n'importe quelle couleur, et 16 finitions comme mat, chrome, carbone, rouille, rayures de danger ou néon.")
			.wait(0.5).brush(0xF2B21B, "HAZARD").paint(1, 0, -2, 1, 0, 2, 0.12).wait(0.5).brush(0xC9D2DC, "CHROME").paint(1, 1, -2, 1, 1, 2, 0.12).wait(0.5).brush(0x35E0FF, "NEON").paint(1, 2, -2, 1, 2, 2, 0.12)
			.step("Des surfaces sans joints", "Les blocs voisins peints pareil se fondent en une seule surface. La gomme, dans l'écran du pistolet, enlève la peinture.")
			.brush(0x2F7FD8, "SATIN").paint(1, 0, -2, 1, 2, 2, 0.08).brush(-1, ""));
		on.accept("blueprint", g -> g
			.fact("Un plan peut contenir jusqu'à 4 096 blocs").fact("Ne copie ni le contenu ni les réglages").see("projector", "welder", "assembler").view(Math.PI - 0.6)
			.step("Copie un vaisseau", "Clic droit sur la coque d'un vaisseau avec un plan vierge : il est enregistré en entier, bloc par bloc.")
			.in("ship").fill(1, 1, -1, 2, 1, 1, ARMOR).block(1, 2, 0, ARMOR).block(1, 0, -1, "landing_gear", "facing=down").block(1, 0, 1, "landing_gear", "facing=down").in("").player(-1, 0, 0, 90, 5, "blueprint", "tape").wait(0.6).zone(BLUE, 1, 0, -1, 3, 3, 2)
			.step("Donne-le à un projecteur", "Clic droit sur un projecteur alimenté : le vaisseau apparaît en hologramme, à construire.")
			.gone(1, 2, 0).gone(1, 0, -1).gone(1, 0, 1).gone(1, 1, -1).gone(1, 1, 0).gone(1, 1, 1).gone(2, 1, -1).gone(2, 1, 0).gone(2, 1, 1)
			.block(1, 0, 0, "projector").block(1, 0, 1, "battery", "charge=3").flow(Guide.POWER, 1, 0, 1, 1, 0, 0).zone(BLUE, 3, 0, -1, 5, 3, 2)
			.step("Construis-le", "Soude les blocs de l'hologramme un par un. Tu peux refaire le même vaisseau autant de fois que tu veux, ou donner le plan à un ami.")
			.keep().player(1, 0, -1, 90, 10, "welder", "vise").wait(0.5).fill(3, 0, -1, 4, 0, 1, ARMOR));
	}

	// ---------------------------------------------------------------- bouteilles

	private static void gas(BiConsumer<String, Consumer<Guide>> on) {
		for (boolean oxygen : new boolean[] {true, false}) {
			String id = oxygen ? "oxygen_bottle" : "hydrogen_bottle", tank = oxygen ? "oxygen_tank" : "hydrogen_tank";
			int color = oxygen ? Guide.OXYGEN : Guide.HYDROGEN;
			on.accept(id, g -> g
				.fact("Contient " + Math.round(BlockDefinitions.GAS_BOTTLE_LITRES) + " L").fact("S'ouvre seule quand ta réserve passe sous 25 %").see("oxygen_hydrogen_generator", tank, "medical_room").view(Math.PI - 0.6)
				.step(oxygen ? "De l'air de secours" : "Du carburant de secours", oxygen ? "Garde une ou deux bouteilles sur toi : ta combinaison s'y sert toute seule quand il ne reste presque plus d'oxygène." : "Ton jetpack brûle de l'hydrogène. Avec une bouteille sur toi, tu ne tombes pas en panne au milieu du vide.")
				.show(0, 0.6, 0, 1.6, id)
				.step("Remplis-la", "Pose-la dans une des six cases d'un générateur O2/H2 allumé : elle se remplit en une seconde.")
				.putAway().block(1, 0, 0, "oxygen_hydrogen_generator").player(-1, 0, 0, 90, 10, id, "tape").items(id, -1, 0, 0, 1, 0, 0)
				.step("Ou à un réservoir", "Clic droit sur un " + (oxygen ? "réservoir d'oxygène" : "réservoir d'hydrogène") + " ou une salle médicale marche aussi. C'est pratique loin de ta base.")
				.gone(1, 0, 0).block(1, 0, 0, tank).player(-1, 0, 0, 90, 5, id, "tape").flow(color, 1, 0, 0, -1, 0, 0)
				.step("Vide-la dans ta combinaison", "Clic droit dans le vide : tout ce qu'elle contient passe dans ta combinaison, tout de suite.")
				.player(-1, 0, 0, 90, 0, id, "").zone(color, -1, 0, 0, 0, 2, 1));
		}
	}

	// ---------------------------------------------------------------- munitions

	private static void ammo(BiConsumer<String, Consumer<Guide>> on) {
		on.accept("gatling_ammo", g -> g
			.fact("Une boîte contient 100 tirs").see("gatling_gun", "gatling_turret", "missile").view(Math.PI - 0.6)
			.step("Des boîtes de balles", "Elles nourrissent les gatlings et les tourelles gatling. On les fabrique à l'assembleur, jamais à l'établi.")
			.show(0, 0.6, 0, 1.6, "gatling_ammo")
			.step("Range-les au cargo", "On ne charge pas une arme à la main : elle prend ses munitions dans un conteneur relié par des tubes.")
			.putAway().block(-2, 0, 0, "small_cargo_container").tube(-1, 0, 0, "ew").block(0, 0, 0, "gatling_gun", "facing=east").items("gatling_ammo", -2, 0, 0, 0, 0, 0)
			.step("Feu", "Tant qu'il reste des boîtes dans le conteneur, l'arme tire. Sur un serveur, les armes peuvent être coupées par l'admin.")
			.shots(Guide.AMBER, 1, 0, 0, 5, 0, 0));
		on.accept("missile", g -> g
			.fact("Demande du platine").see("missile_launcher", "missile_turret", "gatling_ammo").view(Math.PI - 0.6)
			.step("Lent mais terrible", "Un missile explose à l'impact et abîme tout autour. Il se fabrique à l'assembleur, et il coûte cher.")
			.show(0, 0.6, 0, 1.6, "missile")
			.step("Range-les au cargo", "Comme pour les balles : le lance-missiles se sert dans un conteneur relié par des tubes.")
			.putAway().block(-2, 0, 0, "small_cargo_container").tube(-1, 0, 0, "ew").block(0, 0, 0, "missile_launcher", "facing=east").items("missile", -2, 0, 0, 0, 0, 0)
			.step("Garde tes distances", "L'explosion ne fait pas de différence entre toi et ta cible. Tire de loin.")
			.items("missile", 1, -0.6, 0, 5, -0.6, 0).zone(Guide.BAD, 4, 0, -1, 7, 2, 2));
	}

	// ---------------------------------------------------------------- places de passagers

	private static void seats(BiConsumer<String, Consumer<Guide>> on) {
		on.accept("passenger_seat", g -> g
			.fact("Ne pilote jamais").fact("Pèse " + Math.round(BlockDefinitions.PASSENGER_SEAT_MASS_KG) + " kg").see("passenger_cabin", "pilot_seat", "air_vent")
			.step("Emmène tes amis", "Le siège passager est une place assise, sans commandes. Clic droit pour s'asseoir, Maj pour se lever.")
			.fill(-1, 0, -1, 1, 0, 1, ARMOR).block(0, 1, 0, "passenger_seat", "facing=north").wait(0.8).sit(0, 1, 0)
			.step("Aucun risque", "Celui qui s'y assoit ne peut pas prendre le contrôle du vaisseau, même s'il est monté le premier. Tout le monde peut s'y asseoir.")
			.focus(0, 1, 0)
			.step("Il est ouvert", "Il ne donne pas d'air. Garde ton casque, ou installe-le dans une pièce fermée avec une bouche d'aération.")
			.fill(-1, 1, 1, 1, 2, 1, ARMOR).fill(-1, 1, -1, -1, 2, 0, ARMOR).block(1, 2, 0, ARMOR).block(1, 1, 0, ARMOR).zone(Guide.OXYGEN, 0, 1, -1, 1, 3, 1));
		on.accept("passenger_cabin", g -> g
			.fact("Fermée : on y respire l'oxygène du bord").fact("Recharge la combinaison").fact("Pèse " + Math.round(BlockDefinitions.PASSENGER_CABIN_MASS_KG / 1000.0) + " tonne").see("passenger_seat", "cockpit", "oxygen_tank")
			.step("Une cabine pour voyager", "C'est la version fermée du siège passager. Elle ressemble au poste de pilotage, mais en bleu et sans commandes.")
			.fill(-1, 0, -1, 1, 0, 3, ARMOR).block(0, 1, 0, "passenger_cabin", "orientation=north_up").wait(0.6).sit(0, 1, 0)
			.step("De l'air à bord", "Relie-la à un réservoir d'oxygène avec des tubes : ton passager respire, même en plein espace.")
			.fill(-1, 0, 4, 1, 0, 4, ARMOR).tube(0, 1, 3, "ns").block(0, 1, 4, "oxygen_tank").flow(Guide.OXYGEN, 0, 1, 4, 0, 1, 1)
			.step("Pour un bus de l'espace", "Aligne-en plusieurs sur le même vaisseau. Un seul pilote suffit pour emmener tout l'équipage.")
			.fill(2, 0, -1, 3, 0, 4, ARMOR).block(2, 1, 0, "passenger_cabin", "orientation=north_up"));
	}

	// ---------------------------------------------------------------- drones et caméras

	private static void drones(BiConsumer<String, Consumer<Guide>> on) {
		on.accept("remote_control", g -> g
			.fact("Consomme " + Guides.power(BlockDefinitions.REMOTE_CONTROL.powerMW())).fact("Portée : 2 km autour de l'antenne du drone").fact("Ouvrir la liste : touche K, sans viser de bloc").see("camera", "antenna", "cockpit").view(Math.PI + 0.75)
			.step("Un vaisseau sans pilote", "Pose une commande à distance sur un vaisseau et il devient un drone. Personne n'a besoin de monter à bord.")
			.in("ship").fill(-1, 2, -1, 1, 2, 2, ARMOR).block(0, 3, 0, "remote_control", "orientation=north_up").in("")
			.step("Il lui faut le nécessaire", "Une antenne allumée sur le drone, de l'énergie, un gyroscope et des propulseurs dans toutes les directions.")
			.in("ship").block(0, 3, 2, "antenna", "facing=up").block(1, 3, 1, "battery", "charge=3").block(-1, 3, 1, "gyroscope").block(-2, 2, 0, "atmospheric_thruster", "orientation=down_north").block(2, 2, 0, "atmospheric_thruster", "orientation=down_north").in("")
			.step("Prends les commandes", "À moins de 2 km, appuie sur K sans viser de bloc et choisis ton drone. Attention : ton corps reste sur place et peut être attaqué.")
			.player(-5, 0, -1, 60, 0, "", "").flow(Guide.LOGIC, -5, 1.2, -1, 0, 3.4, 2).in("ship").flame(-2, 2, 0, 0, -1, 0, 0.7, 0x9FD8FF).flame(2, 2, 0, 0, -1, 0, 0.7, 0x9FD8FF).in("").sway("ship", 0, 1.0, 0, 5)
			.step("Ou laisse-le voler seul", "Clic droit sur le bloc pour le pilote automatique : jusqu'à 32 points, en aller simple, en aller-retour ou en patrouille.")
			.leave().flow(Guide.AMBER, 0, 1, -1, 0, 1, -6));
		on.accept("camera", g -> g
			.fact("Consomme " + Guides.power(BlockDefinitions.CAMERA.powerMW())).fact("Zoom ×1 à ×20 : molette").fact("Assis : ^ et $ pour changer de vue").see("remote_control", "cockpit", "antenna").view(Math.PI + 0.75)
			.step("Des yeux partout", "La caméra montre ce que voit son objectif. Assis aux commandes, passe d'une vue à l'autre avec les touches ^ et $.")
			.in("ship").fill(-1, 1, 0, 1, 2, 3, ARMOR).block(0, 1, -1, "camera", "orientation=north_up").in("").zone(BLUE, -0.4, 0.6, -4, 1.4, 2.4, -1)
			.step("Pose-la SUR la coque", "Elle n'est pas étanche. Fixe-la contre un bloc de la coque, jamais à la place d'un bloc, sinon l'air s'échappe.")
			.focus(0, 1, -1)
			.step("Repère au loin", "Zoome avec la molette. Appuie sur R en visant un vaisseau : il reste marqué une minute, jusqu'à 2 km.")
			.block(0, 0, -6, "heavy_armor_block").block(0, 1, -6, "heavy_armor_block").flow(Guide.AMBER, 0, 1, -1, 0, 1, -5).zone(Guide.BAD, -0.3, -0.1, -6.3, 1.3, 2.3, -4.7)
			.step("Voir par un drone", "Avec une antenne, les caméras de tes drones et de tes bases à portée apparaissent dans l'onglet Caméras.")
			.in("ship").block(0, 3, 2, "antenna", "facing=up").in("").flow(Guide.LOGIC, 0, 3.5, 2, 4, 3.5, 2));
	}
}
