package fr.spaceguide;

import com.spacecraft.ship.wheel.WheelSize;
import com.spacecraft.core.definition.BlockDefinitions;
import com.spacecraft.core.definition.ConstructionDefinitions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Les explications de chaque bloc. Les chiffres viennent de SpaceCraft au moment de l'affichage :
 * si le mod change une valeur, le guide suit. Un bloc sans scène à lui reçoit une fiche automatique.
 */
public final class Guides {
	private static final Map<String, Consumer<Guide>> SCENES = new LinkedHashMap<>();
	private static final Map<Item, Guide> READY = new HashMap<>();

	private Guides() {
	}

	/** Les formes d'armure renvoient au bloc d'armure dont elles sont une variante. */
	private static Block leader(Block block) {
		return ConstructionDefinitions.leader(block);
	}

	public static boolean has(Item item) {
		Block block = Block.byItem(item);
		return SCENES.containsKey(name(item)) || block != Blocks.AIR && (scene(block) != null || ConstructionDefinitions.isInPalette(block));
	}

	private static Consumer<Guide> scene(Block block) {
		Consumer<Guide> own = SCENES.get(name(block));
		return own != null ? own : SCENES.get(name(leader(block)));
	}

	private static String name(Block block) {
		var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
		return id.getNamespace().equals("spacecraft") ? id.getPath() : id.toString();
	}

	private static String name(Item item) {
		var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
		return id.getNamespace().equals("spacecraft") ? id.getPath() : id.toString();
	}

	private static Consumer<Guide> scene(Item item) {
		Consumer<Guide> own = SCENES.get(name(item));
		Block block = Block.byItem(item);
		return own != null || block == Blocks.AIR ? own : scene(block);
	}

	public static boolean written(Item item) {
		return scene(item) != null;
	}

	public static Guide of(Block block) {
		return of(block.asItem());
	}

	public static Guide of(Item item) {
		return READY.computeIfAbsent(item, asked -> {
			Guide guide = new Guide(asked);
			Block key = guide.block;
			Consumer<Guide> scene = scene(asked);
			if (scene != null) {
				scene.accept(guide);
			} else {
				String about = ConstructionDefinitions.descriptionKey(key);
				guide.step("À quoi ça sert", net.minecraft.locale.Language.getInstance().has(about) ? I18n.get(about) : "Ce bloc se pose avec l'outil de construction, puis se termine à la soudeuse.")
					.block(0, 0, 0, net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(key).toString());
			}
			return guide;
		});
	}

	/** Les blocs de la palette, par famille, sans les variantes de forme, puis les objets. */
	public static Map<String, List<Item>> families() {
		String[] names = {"Coque", "Transport d'objets", "Production", "Énergie", "Vie à bord", "Utilitaires", "Vaisseau", "Automatisation", "Mécanique", "Armes"};
		Map<String, List<Item>> families = new LinkedHashMap<>();
		families.put("Outils et équipement", items("construction_tool", "welder", "grinder", "hand_drill", "grid_converter", "paint_gun", "blueprint", "oxygen_bottle", "hydrogen_bottle"));
		for (ConstructionDefinitions.Entry entry : ConstructionDefinitions.declared()) {
			if (entry.isLeader()) {
				families.computeIfAbsent(names[entry.category().ordinal()], key -> new ArrayList<>()).add(entry.block().asItem());
			}
		}
		families.computeIfAbsent("Armes", key -> new ArrayList<>()).addAll(items("gatling_ammo", "missile"));
		return families;
	}

	private static List<Item> items(String... ids) {
		return new ArrayList<>(java.util.Arrays.stream(ids).map(Guide::item).toList());
	}

	private static void on(String id, Consumer<Guide> scene) {
		SCENES.put(id, scene);
	}

	static String power(double megawatts) {
		return megawatts >= 1.0 ? number(megawatts) + " MW" : megawatts >= 0.001 ? number(megawatts * 1000.0) + " kW" : number(megawatts * 1.0E6) + " W";
	}

	static String number(double value) {
		value = Math.rint(value * 10.0) / 10.0;
		return value == Math.rint(value) ? String.format(Locale.FRANCE, "%,.0f", value).replace('\u202f', ' ').replace('\u00a0', ' ') : String.format(Locale.FRANCE, "%.1f", value);
	}

	private static String thrust(double newtons) {
		return number(newtons / 1000.0) + " kN";
	}

	static {
		hull();
		energy();
		production();
		logistics();
		life();
		flight();
		docking();
		utility();
		automation();
		mechanics();
		tools();
		weapons();
		ItemGuides.register(Guides::on);
	}

	// ---------------------------------------------------------------- coque

	private static void hull() {
		on("light_armor_block", g -> g
			.fact("Bon marché : 2 plaques d'acier").fact("Existe en pentes, coins et demi-blocs").fact("Se peint au pistolet à peinture").see("heavy_armor_block", "window_block", "paint_gun")
			.step("La coque de base", "L'armure légère forme les murs de ta base et la coque de ton vaisseau. Elle est peu chère et ne pèse pas lourd.")
			.fill(0, 0, 0, 4, 0, 3, "light_armor_block").fill(0, 1, 3, 4, 2, 3, "light_armor_block").fill(0, 1, 0, 0, 2, 2, "light_armor_block")
			.step("Elle garde l'air", "Une pièce entièrement fermée par des blocs d'armure est étanche. L'oxygène y reste, même dans l'espace. (Ici, des murs et le toit sont enlevés pour que tu voies dedans.)")
			.zone(Guide.OXYGEN, 1, 1, 0, 5, 3, 3)
			.step("Donne-lui une forme", "Dans la palette de l'outil, choisis les pentes et les coins pour profiler la coque. Vérifie ensuite que la pièce est toujours bien fermée.")
			.fill(0, 0, -1, 4, 0, -1, "light_armor_slope_1x1", "orientation=south_up")
			.step("Peins-la", "Le pistolet à peinture change sa couleur et sa finition. Les blocs voisins se fondent en une seule surface, sans joints.")
			.brush(0x2F7FD8, "STANDARD").paint(0, 1, 3, 4, 2, 3, 0.08).paint(0, 1, 0, 0, 2, 2, 0.08).brush(-1, ""));
		on("heavy_armor_block", g -> g
			.fact("6 plaques d'acier et 2 grilles métalliques").fact("Beaucoup plus lourde que l'armure légère").see("light_armor_block", "window_block")
			.step("La coque de combat", "L'armure lourde encaisse bien mieux les tirs, les explosions et les chocs que l'armure légère.")
			.fill(0, 0, 0, 0, 2, 2, "heavy_armor_block")
			.shots(Guide.BAD, 5, 1, 1, 1, 1, 1)
			.step("Attention au poids", "Elle pèse lourd : il faut plus de propulseurs pour la soulever. Garde-la pour les endroits exposés, comme l'avant.")
			.fill(-3, 0, 0, -1, 0, 2, "light_armor_block").focus(0, 0, 0, 1, 3, 3));
		on("window_block", g -> g
			.fact("Étanche, comme l'armure").fact("Existe en 12 formes inclinées").fact("Peut être teintée au pistolet à peinture").see("light_armor_block", "cockpit", "paint_gun")
			.step("Voir dehors sans danger", "La fenêtre blindée laisse passer la vue mais pas l'air. Pose-la dans la coque comme un bloc normal.")
			.fill(0, 0, 0, 4, 0, 2, "light_armor_block").fill(0, 1, 2, 0, 2, 2, "light_armor_block").fill(4, 1, 2, 4, 2, 2, "light_armor_block").fill(1, 1, 2, 3, 2, 2, "window_block")
			.step("Plus fragile que l'acier", "Elle résiste moins bien qu'un bloc d'armure lourde. Évite d'en mettre là où tu risques de prendre des tirs.")
			.focus(1, 1, 2, 4, 3, 3)
			.step("Des vitres inclinées", "Dans la palette, choisis parmi 12 formes : pentes, coins, demi-blocs. Parfait pour une verrière de vaisseau.")
			.fill(1, 1, 1, 3, 1, 1, "window_slope_1x1", "orientation=south_up").wait(1.2).brush(0x3AA0E8, "STANDARD").paint(1, 1, 1, 3, 1, 1, 0.25).paint(1, 1, 2, 3, 2, 2, 0.1).brush(-1, ""));
	}

	// ---------------------------------------------------------------- énergie

	private static void energy() {
		for (String id : new String[] {"battery", "advanced_battery"}) {
			boolean big = id.startsWith("advanced");
			var def = big ? BlockDefinitions.ADVANCED_BATTERY : BlockDefinitions.BATTERY;
			int s = big ? 2 : 1;
			on(id, g -> g
				.fact("Réserve : " + number(def.capacityMWh() * 1000.0) + " kWh").fact("Donne jusqu'à " + power(def.maxOutputMW())).fact("Se recharge jusqu'à " + power(def.maxInputMW()))
				.see(big ? "battery" : "advanced_battery", "solar_panel", "small_reactor")
				.step("Une réserve d'électricité", "La batterie garde l'électricité que tu produis en trop, pour plus tard. Ses voyants montrent ce qu'il reste.")
				.block(0, 0, 0, id, "charge=0")
				.step("Elle se remplit toute seule", "Colle-la aux blocs de ta base ou de ton vaisseau. Dès que la production dépasse la consommation, elle se charge.")
				.fill(s, 0, 0, s + 1, 0, 0, "light_armor_block").block(s + 2, 0, 0, "solar_panel", "orientation=north_up")
				.flow(Guide.POWER, s + 2, 0, 0, 0, 0, 0).wait(1.2).change(0, 0, 0, id, "charge=1").wait(1.2).change(0, 0, 0, id, "charge=3")
				.step("Elle prend le relais", "La nuit, ou quand les moteurs demandent trop, elle rend son énergie. Mets-en plusieurs pour tenir plus longtemps.")
				.stopFlows().block(-1, 0, 0, "light_armor_block").block(-2, 0, 0, "interior_light", "lit=true").flow(Guide.POWER, 0, 0, 0, -2, 0, 0).wait(1.6).change(0, 0, 0, id, "charge=2"));
		}
		for (String id : new String[] {"solar_panel", "advanced_solar_panel"}) {
			var def = id.startsWith("advanced") ? BlockDefinitions.ADVANCED_SOLAR_PANEL : BlockDefinitions.SOLAR_PANEL;
			on(id, g -> g
				.fact("Jusqu'à " + power(def.maxOutputMW()) + " en plein soleil").fact("Aucun carburant").see(id.startsWith("advanced") ? "solar_panel" : "advanced_solar_panel", "battery")
				.step("De l'électricité gratuite", "Le panneau solaire produit de l'électricité tant que sa face est au soleil. Il n'a besoin d'aucun carburant.")
				.fill(0, 0, 0, 2, 0, 0, "light_armor_block").block(0, 1, 0, id, "orientation=north_up").block(1, 1, 0, id, "orientation=north_up").block(2, 1, 0, id, "orientation=north_up")
				.shots(Guide.POWER, 3, 3.6, 1.5, 1, 1.6, 0)
				.step("Tourne-le vers le soleil", "Plus il est bien en face du soleil, plus il produit. À l'ombre d'un bloc ou de nuit, il ne donne rien.")
				.focus(0, 1, 0, 3, 2, 1)
				.step("Ajoute une batterie", "Le jour, le surplus part dans la batterie. La nuit, c'est elle qui alimente ta base.")
				.block(3, 0, 0, "light_armor_block").block(4, 0, 0, "battery", "charge=3").flow(Guide.POWER, 2, 0, 0, 4, 0, 0));
		}
		for (String id : new String[] {"small_reactor", "large_reactor"}) {
			boolean big = id.startsWith("large");
			var def = big ? BlockDefinitions.LARGE_REACTOR : BlockDefinitions.SMALL_REACTOR;
			int s = big ? 3 : 2, z = big ? 1 : 0;
			on(id, g -> g
				.fact("Jusqu'à " + power(def.maxOutputMW())).fact("Un lingot d'uranium donne " + number(BlockDefinitions.URANIUM_INGOT_MWH * 1000.0) + " kWh").fact("Explose s'il est détruit en marche")
				.see(big ? "small_reactor" : "large_reactor", "battery", "refinery")
				.step("Beaucoup d'énergie", "Le réacteur est la source d'électricité la plus sérieuse. Il marche partout, de jour comme de nuit.")
				.block(0, 0, 0, id)
				.step("Il brûle de l'uranium", "Mets des lingots d'uranium dedans, à la main ou avec des tubes convoyeurs. Sans uranium, il s'arrête.")
				.tube(s, 0, z, "ew").tube(s + 1, 0, z, "ew").block(s + 2, 0, z, "small_cargo_container").items("uranium_ingot", s + 2, 0, z, s - 1, 0, z)
				.step("Il alimente tout", "Tous les blocs reliés reçoivent son courant. Il ne consomme que selon la demande.")
				.fill(-3, 0, z, -1, 0, z, "light_armor_block").block(-4, 0, z, "interior_light", "lit=false").flow(Guide.POWER, 0, 0, z, -4, 0, z).wait(1.6).change(-4, 0, z, "interior_light", "lit=true")
				.step("Danger", "Un réacteur chargé et en marche explose s'il est détruit ou démonté. Éteins-le et vide son uranium avant de le meuler.")
				.stopFlows().zone(Guide.BAD, -2, 0, -2, s + 2, s + 1, s + 2));
		}
		on("hydrogen_engine", g -> g
			.fact("Jusqu'à " + power(BlockDefinitions.HYDROGEN_ENGINE.maxOutputMW())).fact("Consomme de l'hydrogène").see("hydrogen_tank", "oxygen_hydrogen_generator", "battery")
			.step("Du gaz à la lumière", "Le moteur à hydrogène brûle de l'hydrogène pour faire de l'électricité. Pratique quand il n'y a pas de soleil.")
			.block(0, 0, 0, "hydrogen_engine")
			.step("Branche un réservoir", "Relie-le à un réservoir d'hydrogène avec des tubes convoyeurs. Les tubes transportent aussi les gaz.")
			.tube(1, 0, 0, "ew").tube(2, 0, 0, "ew").block(3, 0, 0, "hydrogen_tank").flow(Guide.HYDROGEN, 3, 0, 0, 0, 0, 0)
			.step("Il fournit le courant", "Tant qu'il a du gaz, il alimente tout ce qui est relié à lui. C'est un bon secours pour les batteries.")
			.fill(-2, 0, 0, -1, 0, 0, "light_armor_block").block(-3, 0, 0, "battery", "charge=3").flow(Guide.POWER, 0, 0, 0, -3, 0, 0));
	}

	// ---------------------------------------------------------------- production

	private static void production() {
		on("survival_kit", g -> g
			.fact("Raffine à " + number(BlockDefinitions.SURVIVAL_KIT.refiningSpeed() * 100) + " % de la vitesse d'une raffinerie").fact("Ne garde que " + number(BlockDefinitions.SURVIVAL_KIT.refiningYield() * 100) + " % du minerai").fact("Consomme " + power(BlockDefinitions.SURVIVAL_KIT.powerMW()))
			.see("refinery", "assembler", "medical_room")
			.step("Ta première machine", "Le kit de survie fait un peu de tout. Il se fabrique à l'établi : c'est par lui que tout commence.")
			.block(0, 0, 0, "survival_kit")
			.step("Il raffine et assemble", "Il transforme le minerai en lingots, puis les lingots en composants. C'est lent, et il perd une partie du minerai.")
			.items("raw_nickel", 3, 0, 0, 0, 0, 0).wait(1.5).items("steel_plate", 0, 0, 0, -3, 0, 0)
			.step("Il a besoin de courant", "Colle-lui une batterie ou un panneau solaire. Sans électricité, il ne fait rien.")
			.block(1, 0, 0, "battery", "charge=3").flow(Guide.POWER, 1, 0, 0, 0, 0, 0)
			.step("Il te soigne", "Reste à côté : il te soigne et recharge ta combinaison. Il peut aussi devenir ton point de réapparition.")
			.zone(Guide.GOOD, -1, 0, -2, 2, 2, 0));
		on("refinery", g -> g
			.fact("Aucune perte de minerai").fact("Consomme " + power(BlockDefinitions.REFINERY.powerMW())).fact("4 blocs de haut").fact("Entrées de tubes : devant, derrière, dessus et dessous").see("assembler", "survival_kit", "small_cargo_container").view(Math.PI + 1.0)
			.step("Du minerai aux lingots", "La raffinerie transforme le minerai brut en lingots. Elle est rapide et ne gaspille rien, contrairement au kit de survie.")
			.block(0, 0, 0, "refinery")
			.step("Remplis-la avec des tubes", "Relie un conteneur plein de minerai avec des tubes convoyeurs : elle se sert toute seule.")
			.block(1, 0, -4, "small_cargo_container").tube(1, 0, -3, "ns").tube(1, 0, -2, "ns").tube(1, 0, -1, "ns").items("raw_cobalt", 1, 0, -4, 1, 0, 0)
			.step("Récupère les lingots", "Les lingots repartent dans les conteneurs reliés, prêts pour l'assembleur.")
			.tube(0, 0, 2, "ns").tube(0, 0, 3, "ns").block(0, 0, 4, "small_cargo_container").items("cobalt_ingot", 0, 0, 1, 0, 0, 4));
		on("assembler", g -> g
			.fact("Consomme " + power(BlockDefinitions.ASSEMBLER.powerMW())).see("refinery", "survival_kit", "projector")
			.step("L'usine à composants", "L'assembleur fabrique les composants de tous les blocs : plaques, moteurs, ordinateurs… et aussi les outils.")
			.block(0, 0, 0, "assembler")
			.step("Donne-lui des lingots", "Relie-le aux conteneurs où tu ranges tes lingots. Il y prend ce qu'il lui faut.")
			.block(3, 0, 0, "small_cargo_container").tube(2, 0, 0, "ew").tube(1, 0, 0, "ew").items("nickel_ingot", 3, 0, 0, 0, 0, 0)
			.step("Lance une commande", "Ouvre-le, choisis un composant et la quantité. Les commandes se font l'une après l'autre, si le courant suit.")
			.focus(0, 0, 0, 1, 1, 2)
			.step("Range le résultat", "Les composants finis partent dans les conteneurs reliés. Tu n'as plus qu'à construire.")
			.block(-3, 0, 0, "small_cargo_container").tube(-2, 0, 0, "ew").tube(-1, 0, 0, "ew").items("computer", 0, 0, 0, -3, 0, 0));
	}

	// ---------------------------------------------------------------- objets et gaz

	private static void logistics() {
		for (String id : new String[] {"small_cargo_container", "large_cargo_container"}) {
			on(id, g -> g
				.see(id.startsWith("small") ? "large_cargo_container" : "small_cargo_container", "conveyor_tube", "conveyor_sorter")
				.step("Le coffre des machines", "Le conteneur range tes objets. " + (id.startsWith("large") ? "Le grand modèle en contient beaucoup plus que le petit." : "Le petit modèle se glisse partout."))
				.block(0, 0, 0, id)
				.step("Branche-le aux tubes", "Relié par des tubes convoyeurs, il fait partie du réseau : les machines y prennent et y rangent toutes seules.")
				.tube(1, 0, 0, "ew").tube(2, 0, 0, "ew").block(3, 0, 0, "assembler").items("steel_plate", 3, 0, 0, 0, 0, 0)
				.step("À bord d'un vaisseau", "Les foreuses, les armes et les soudeuses du vaisseau se servent aussi dans les conteneurs reliés à elles.")
				.tube(-1, 0, 0, "ew").tube(-2, 0, 0, "ew").block(-3, 0, 0, "ship_drill", "facing=west").items("raw_nickel", -3, 0, 0, 0, 0, 0));
		}
		on("conveyor_tube", g -> g
			.fact("Transporte les objets et les gaz").see("conveyor_junction", "conveyor_sorter", "small_cargo_container")
			.step("Relie tes machines", "Le tube convoyeur connecte conteneurs et machines. Il se raccorde tout seul aux blocs voisins qui ont une entrée.")
			.block(0, 0, 0, "small_cargo_container").tube(1, 0, 0, "ew").tube(2, 0, 0, "ewn").tube(2, 0, -1, "ns").block(2, 0, -3, "assembler").tube(3, 0, 0, "ew").block(4, 0, 0, "small_cargo_container")
			.step("Les objets voyagent", "Une machine prend ce dont elle a besoin dans n'importe quel conteneur du même réseau, même loin.")
			.items("nickel_ingot", 0, 0, 0, 2, 0, 0, 2, 0, -2)
			.step("Les gaz aussi", "L'oxygène et l'hydrogène passent par les mêmes tubes, des réservoirs jusqu'aux propulseurs et aux bouches d'aération.")
			.stopFlows().flow(Guide.OXYGEN, 0, 0, 0, 4, 0, 0));
		on("conveyor_junction", g -> g
			.fact("Raccordé sur ses 6 faces").see("conveyor_tube", "conveyor_sorter")
			.step("Le carrefour", "La jonction est un bloc plein qui se connecte de tous les côtés. Idéale pour faire partir plusieurs lignes du même point.")
			.block(0, 0, 0, "conveyor_junction").tube(1, 0, 0, "ew").block(2, 0, 0, "small_cargo_container").tube(-1, 0, 0, "ew").block(-2, 0, 0, "small_cargo_container").tube(0, 0, 1, "ns").block(0, 0, 2, "small_cargo_container").tube(0, 0, -1, "ns").block(0, 0, -2, "small_cargo_container").tube(0, 1, 0, "ud").block(0, 2, 0, "small_cargo_container")
			.items("motor", -2, 0, 0, 0, 0, 0, 0, 0, -2)
			.step("Dans un mur", "Comme elle occupe tout le bloc, elle peut traverser une paroi sans laisser fuir l'air.")
			.gone(0, 2, 0).gone(0, 1, 0).gone(0, 0, 2).gone(0, 0, 1).gone(0, 0, -2).gone(0, 0, -1)
			.fill(0, 0, -2, 0, 0, -1, "light_armor_block").fill(0, 0, 1, 0, 0, 2, "light_armor_block").fill(0, 1, -2, 0, 2, 2, "light_armor_block").items("motor", -2, 0, 0, 2, 0, 0));
		on("conveyor_sorter", g -> g
			.fact("Sens unique : de l'arrière vers l'avant").fact("Filtre vide : rien ne passe").see("conveyor_tube", "conveyor_junction")
			.step("Le filtre", "Le trieur ne laisse passer que les objets de sa liste, et dans un seul sens : de l'arrière vers l'avant.")
			.block(-2, 0, 0, "small_cargo_container").tube(-1, 0, 0, "ew").block(0, 0, 0, "conveyor_sorter", "orientation=east_up").tube(1, 0, 0, "ew").block(2, 0, 0, "small_cargo_container")
			.step("Remplis sa liste", "Ouvre-le et clique avec un objet pour l'ajouter. Clique la main vide pour le retirer. Si la liste est vide, rien ne passe.")
			.focus(0, 0, 0).items("cobalt_ingot", -2, 0, 0, 2, 0, 0)
			.step("Le reste est bloqué", "Tout ce qui n'est pas dans la liste s'arrête devant. Tu peux ainsi réserver un conteneur aux lingots, par exemple.")
			.items("cobalt_ingot", -2, 0, 0, 2, 0, 0).items("raw_nickel", -2, 0, 0, -1, 0, 0));
	}

	// ---------------------------------------------------------------- vie à bord

	private static void room(Guide g) {
		g.fill(0, 0, 0, 4, 0, 3, "light_armor_block").fill(0, 1, 3, 4, 2, 3, "light_armor_block").fill(0, 1, 0, 0, 2, 2, "light_armor_block");
	}

	private static void life() {
		on("oxygen_hydrogen_generator", g -> g
			.fact("1 glace donne " + number(BlockDefinitions.OXYGEN_HYDROGEN_GENERATOR.oxygenPerIce()) + " L d'oxygène et " + number(BlockDefinitions.OXYGEN_HYDROGEN_GENERATOR.hydrogenPerIce()) + " L d'hydrogène")
			.fact("Consomme " + power(BlockDefinitions.OXYGEN_HYDROGEN_GENERATOR.powerMW())).fact("Six cases pour remplir tes bouteilles").see("oxygen_tank", "hydrogen_tank", "air_vent", "oxygen_bottle")
			.step("De la glace au gaz", "Ce générateur sépare la glace en deux gaz : l'oxygène pour respirer, l'hydrogène pour voler.")
			.block(0, 0, 0, "oxygen_hydrogen_generator").items("minecraft:ice", 0, 2, 0, 0, 0.3, 0)
			.step("Il lui faut du courant", "Donne-lui de la glace, à la main ou par tubes, et de l'électricité. Sans l'un des deux, il attend.")
			.keep().block(0, 0, 1, "battery", "charge=3").flow(Guide.POWER, 0, 0, 1, 0, 0, 0)
			.step("Stocke les deux gaz", "Relie un réservoir d'oxygène et un réservoir d'hydrogène. Quand ils sont pleins, le générateur s'arrête tout seul.")
			.tube(1, 0, 0, "ew").block(2, 0, 0, "oxygen_tank").tube(-1, 0, 0, "ew").block(-2, 0, 0, "hydrogen_tank").keep().flow(Guide.OXYGEN, 0, 0, 0, 2, 0, 0).flow(Guide.HYDROGEN, 0, 0, 0, -2, 0, 0));
		on("oxygen_tank", g -> g
			.fact("Contient " + number(BlockDefinitions.OXYGEN_TANK.capacityLitres()) + " L").see("air_vent", "oxygen_hydrogen_generator", "hydrogen_tank")
			.step("Ta réserve d'air", "Le réservoir garde l'oxygène de tout le réseau. Remplis-le avec un générateur O2/H2.")
			.block(0, 0, 0, "oxygen_tank").tube(-1, 0, 0, "ew").block(-2, 0, 0, "oxygen_hydrogen_generator").flow(Guide.OXYGEN, -2, 0, 0, 0, 0, 0)
			.step("Il sert partout", "Les bouches d'aération, la salle médicale et le poste de pilotage y puisent pour te faire respirer.")
			.tube(1, 0, 0, "ew").tube(2, 0, 0, "ew").block(3, 0, 0, "medical_room").flow(Guide.OXYGEN, 0, 0, 0, 3, 0, 0));
		on("hydrogen_tank", g -> g
			.fact("Contient " + number(BlockDefinitions.HYDROGEN_TANK.capacityLitres()) + " L").fact("Dangereux s'il est détruit plein").see("hydrogen_thruster", "hydrogen_engine", "oxygen_hydrogen_generator")
			.step("Ta réserve de carburant", "Il garde l'hydrogène fabriqué par le générateur O2/H2. Plus tu en as, plus tu voles longtemps.")
			.block(0, 0, 0, "hydrogen_tank").tube(-1, 0, 0, "ew").block(-2, 0, 0, "oxygen_hydrogen_generator").flow(Guide.HYDROGEN, -2, 0, 0, 0, 0, 0)
			.step("Pour voler et s'éclairer", "Relie-le par tubes aux propulseurs à hydrogène et au moteur à hydrogène.")
			.tube(1, 0, 0, "ew").tube(2, 0, 0, "ew").block(3, 0, 0, "hydrogen_engine").flow(Guide.HYDROGEN, 0, 0, 0, 3, 0, 0)
			.step("Protège-le", "Un réservoir plein peut exploser s'il est touché. Place-le au cœur du vaisseau, loin de la coque.")
			.zone(Guide.BAD, -1, 0, -1, 2, 2, 2));
		on("air_vent", g -> {
			g.fact("Il faut une pièce fermée").fact("Deux modes : remplir ou vider").see("oxygen_tank", "sliding_door", "light_armor_block")
				.step("Rends l'air respirable", "La bouche d'aération remplit une pièce d'oxygène. Tu peux alors enlever ton casque.");
			room(g);
			g.block(3, 2, 2, "air_vent", "facing=north")
				.step("Branche un réservoir", "Relie-la à un réservoir d'oxygène avec des tubes, et donne-lui du courant.")
				.gone(3, 2, 3).block(3, 2, 3, "conveyor_junction").gone(4, 2, 3).block(4, 2, 3, "conveyor_junction").tube(5, 2, 3, "wd").tube(5, 1, 3, "ud").block(5, 0, 3, "oxygen_tank").flow(Guide.OXYGEN, 5, 0, 3, 5, 2, 3, 3, 2, 3, 3, 2, 1)
				.step("Ferme bien tout", "La pièce doit être totalement fermée : murs, sol, plafond et porte. Au moindre trou, l'air s'échappe. (Ici, des murs et le toit sont enlevés pour que tu voies dedans.)")
				.keep().zone(Guide.OXYGEN, 1, 1, 0, 5, 3, 3)
				.step("Elle peut aussi vider", "En mode dépressurisation, elle aspire l'air de la pièce vers les réservoirs. C'est comme ça qu'on fait un sas sans rien perdre.")
				.flow(Guide.OXYGEN, 1, 1, 1, 3, 2, 1, 3, 2, 3, 5, 2, 3, 5, 0, 3);
		});
		on("medical_room", g -> g
			.fact("À utiliser à moins de 3 blocs").fact("Consomme " + power(BlockDefinitions.MEDICAL_ROOM.powerMW())).see("survival_kit", "oxygen_tank")
			.step("L'infirmerie", "La salle médicale te soigne quand tu restes devant elle. Il lui faut du courant.")
			.block(0, 0, 1, "medical_room").block(1, 0, 1, "battery", "charge=3").flow(Guide.POWER, 1, 0, 1, 0, 0, 1).zone(Guide.GOOD, -1, 0, -2, 2, 2, 1)
			.step("Elle recharge ta combinaison", "Énergie, oxygène et hydrogène : relie-la à tes réservoirs pour refaire le plein complet.")
			.tube(-1, 0, 1, "ew").block(-2, 0, 1, "oxygen_tank").flow(Guide.OXYGEN, -2, 0, 1, 0, 0, 1)
			.step("Ton point de réapparition", "Ouvre-la pour t'y inscrire. Si tu meurs, tu réapparais devant : garde cet espace libre.")
			.zone(Guide.GOOD, 0, 0, 0, 1, 2, 1)
			.step("Change de tenue", "Dans son écran, « Personnaliser la tenue » ouvre la garde-robe : casque, torse, sac à dos et couleurs de ta combinaison.")
			.player(0, 0, 0, 0, 0, "", ""));
		on("gravity_generator", g -> g
			.fact("Zone réglable, jusqu'à " + BlockDefinitions.GRAVITY_GENERATOR.maxHalfExtent() + " blocs de chaque côté").fact("Jusqu'à " + power(BlockDefinitions.GRAVITY_GENERATOR.maxMW())).see("small_reactor", "battery")
			.space()
			.step("Marcher dans l'espace", "Sans lui, tout flotte. Le générateur crée une gravité dans une zone autour de lui.")
			.fill(-2, 0, -1, 2, 0, 2, "light_armor_block").block(0, 1, 0, "gravity_generator")
			.step("Règle la zone", "Dans son écran, choisis la taille de la zone et la force de la gravité. Plus c'est grand et fort, plus il consomme.")
			.zone(Guide.LOGIC, -2, 1, -1, 3, 4, 3).items("steel_plate", 1, 3, 1, 1, 0.6, 1)
			.step("Pas sur Terre", "Près d'une planète, la gravité naturelle prend le dessus et le champ s'affaiblit. Il est fait pour l'espace.").keep()
			.focus(0, 1, 0));
	}

	// ---------------------------------------------------------------- vol

	private static void thruster(String id, int w, int h, int d, double newtons, String fuel, String other, int color, String where, String limit) {
		on(id, g -> {
			boolean gas = id.contains("hydrogen"), space = !id.contains("atmospheric");
			g.fact("Poussée : " + thrust(newtons)).fact(fuel).see(other, "gyroscope", "cockpit").view(0.65);
			if (space) {
				g.space();
			}
			// La coque est au nord (z négatif), la tuyère au sud.
			g.step("Il pousse le vaisseau", "Un propulseur pousse dans le sens opposé à sa flamme. Ici la flamme part vers l'arrière : le vaisseau avance.")
				.in("ship").fill(0, 0, -3, w - 1, h - 1, -1, "light_armor_block").block(0, 0, 0, id, "orientation=south_up").wait(0.6)
				.flame((w - 1) / 2.0, (h - 1) / 2.0, d - 1, 0, 0, 1, Math.min(w, h) * 0.8, color).in("").sway("ship", 0, 0, -0.5, 4)
				.step("Où il est efficace", where)
				.step("Ce qu'il lui faut", limit).in("ship");
			int x = w > 2 && gas ? 2 : 0;
			if (gas) {
				g.block(x, h, -2, "hydrogen_tank").tube(x, h, -1, "ns").tube(x, h, 0, "nd").flow(Guide.HYDROGEN, x, h, -2, x, h, 0, x, h - 1, 0);
			} else {
				g.block(x, h, -1, "battery", "charge=3").flow(Guide.POWER, x, h, -1, x, h - 1, -1, x, h - 1, 0);
			}
			String small = id.replace("large_", "");
			g.step("Dans toutes les directions", "Mets des propulseurs vers l'arrière, l'avant, les côtés, le haut et le bas. Sinon, tu ne pourras ni freiner ni monter.")
				.block(-2, 0, -2, small, "orientation=west_up").block(w, 0, -2, small, "orientation=east_up").block(0, 0, -5, small, "orientation=north_up")
				.block(0, h, -3, small, "orientation=up_north");
			if (space) {
				g.block(0, -2, -3, small, "orientation=down_north");
			}
			g.in("");
		});
	}

	private static void flight() {
		var atm = BlockDefinitions.ATMOSPHERIC_THRUSTER;
		var atmL = BlockDefinitions.LARGE_ATMOSPHERIC_THRUSTER;
		String air = "Il brasse l'air : très fort près du sol, il faiblit en altitude et ne pousse plus du tout dans l'espace.";
		thruster("atmospheric_thruster", 1, 1, 2, atm.maxThrustN(), "Jusqu'à " + power(atm.maxPowerMW()), "large_atmospheric_thruster", 0x9FD8FF, air, "Seulement de l'électricité. Prévois assez de batteries ou un réacteur : à pleine puissance, il en demande beaucoup.");
		thruster("large_atmospheric_thruster", 2, 2, 4, atmL.maxThrustN(), "Jusqu'à " + power(atmL.maxPowerMW()), "atmospheric_thruster", 0x9FD8FF, air, "Seulement de l'électricité, mais beaucoup : c'est l'équivalent de dix petits propulseurs. Un réacteur est conseillé.");
		var ion = BlockDefinitions.ION_THRUSTER;
		var ionL = BlockDefinitions.LARGE_ION_THRUSTER;
		String vacuum = "Il donne toute sa force dans le vide. Au niveau du sol, il ne garde qu'environ 30 % de sa poussée.";
		thruster("ion_thruster", 1, 1, 2, ion.maxThrustN(), "Jusqu'à " + power(ion.maxPowerMW()), "large_ion_thruster", 0x5FA8FF, vacuum, "Seulement de l'électricité, pas de carburant. C'est le moteur idéal pour les longs voyages dans l'espace.");
		thruster("large_ion_thruster", 3, 2, 4, ionL.maxThrustN(), "Jusqu'à " + power(ionL.maxPowerMW()), "ion_thruster", 0x5FA8FF, vacuum, "Seulement de l'électricité, mais autant que dix petits. Il lui faut un ou plusieurs réacteurs.");
		var hyd = BlockDefinitions.HYDROGEN_THRUSTER;
		var hydL = BlockDefinitions.LARGE_HYDROGEN_THRUSTER;
		String everywhere = "Il pousse aussi fort dans l'air que dans le vide. C'est le meilleur choix pour décoller et rejoindre l'espace.";
		thruster("hydrogen_thruster", 1, 1, 2, hyd.maxThrustN(), "Brûle de l'hydrogène", "large_hydrogen_thruster", 0xFFA04A, everywhere, "De l'hydrogène, amené par des tubes depuis un réservoir. Réservoir vide, plus de poussée : surveille ta jauge.");
		thruster("large_hydrogen_thruster", 4, 3, 4, hydL.maxThrustN(), "Brûle beaucoup d'hydrogène", "hydrogen_thruster", 0xFFA04A, everywhere, "Énormément d'hydrogène, amené par des tubes. Prévois plusieurs réservoirs pour ne pas tomber en panne.");
		on("gyroscope", g -> g
			.fact("Jusqu'à " + power(BlockDefinitions.GYROSCOPE.maxPowerMW())).see("cockpit", "atmospheric_thruster", "ion_thruster").space()
			.step("Il fait tourner", "Les propulseurs poussent, le gyroscope tourne. Sans lui, ton vaisseau ne peut pas s'orienter correctement.")
			.in("ship").fill(-1, 0, -2, 1, 0, 2, "light_armor_block").block(0, 1, 0, "gyroscope").in("").swing("ship", 'y', 0.5, 0.5, 0.5, 28, 5)
			.step("Il stabilise aussi", "Il freine les rotations tout seul, après un choc ou un virage. Le vaisseau reste droit.")
			.focus(0, 1, 0)
			.step("Combien en mettre ?", "Plus le vaisseau est lourd, plus il en faut. S'il tourne trop lentement, ajoute un gyroscope. Il se cache très bien à l'intérieur.")
			.in("ship").block(1, 1, 0, "gyroscope").block(-1, 1, 0, "gyroscope"));
		on("cockpit", g -> g
			.fact("Fermé : tu y respires l'oxygène des réservoirs à bord").fact("Recharge ta combinaison").see("pilot_seat", "gyroscope", "landing_gear")
			.step("Les commandes", "Le poste de pilotage est l'endroit d'où tu conduis ton vaisseau ou ton véhicule. Clic droit pour t'asseoir.")
			.in("ship").fill(-1, 1, -1, 1, 1, 3, "light_armor_block").block(0, 2, 0, "cockpit").block(-1, 0, -1, "landing_gear", "facing=down").block(1, 0, -1, "landing_gear", "facing=down").block(-1, 0, 3, "landing_gear", "facing=down").block(1, 0, 3, "landing_gear", "facing=down")
			.step("Ajoute l'essentiel", "Il faut aussi de l'énergie, des propulseurs dans plusieurs directions et un gyroscope.")
			.block(0, 2, 3, "battery", "charge=3").block(1, 2, 3, "gyroscope").block(-1, 2, 3, "gyroscope").block(2, 0, 1, "atmospheric_thruster", "orientation=down_north").block(-2, 0, 1, "atmospheric_thruster", "orientation=down_north")
			.step("Transforme les blocs en vaisseau", "Clic droit sur la construction avec le convertisseur de grille : tous les blocs reliés deviennent un vaisseau qui bouge.")
			.zone(Guide.GOOD, -2, 0, -1, 3, 4, 4)
			.step("Décolle", "Assis aux commandes, les propulseurs te répondent. À l'arrêt, accroupi + clic droit avec le convertisseur le retransforme en blocs.")
			.flame(2, 0, 1, 0, -1, 0, 0.7, 0x9FD8FF).flame(-2, 0, 1, 0, -1, 0, 0.7, 0x9FD8FF).in("").slide("ship", 0, 1.6, 0, 3));
		on("pilot_seat", g -> g
			.fact("Laisse la case au-dessus libre").see("cockpit", "air_vent", "window_block")
			.step("Un siège ouvert", "Il sert à piloter, comme le poste de pilotage, mais il est ouvert. Tu construis ta propre cabine autour.")
			.fill(-1, 0, -1, 1, 0, 1, "light_armor_block").block(0, 1, 0, "pilot_seat")
			.step("Pense à l'air", "Le siège ne te protège pas du vide. Ferme la cabine et ajoute une bouche d'aération, ou garde ton casque.")
			.block(0, 1, 1, "light_armor_block").block(0, 2, 1, "air_vent", "facing=north").fill(-1, 1, 0, -1, 2, 1, "light_armor_block").fill(1, 1, 0, 1, 2, 1, "light_armor_block")
			.zone(Guide.OXYGEN, 0, 1, 0, 1, 3, 1).wait(1.6).fill(-1, 1, -1, 1, 2, -1, "window_block").wait(0.6).fill(-1, 3, -1, 1, 3, 1, "light_armor_block"));
	}

	// ---------------------------------------------------------------- amarrage

	private static void docking() {
		for (String id : new String[] {"landing_gear", "magnetic_plate"}) {
			on(id, g -> g
				.fact("Verrouiller ou libérer : touche P").see(id.equals("landing_gear") ? "magnetic_plate" : "landing_gear", "connector")
				.step("Se poser sans glisser", "Place-le sous le vaisseau, tourné vers le bas. Il s'accroche au sol pour que le vaisseau ne bouge plus.")
				.in("ship").fill(-1, 3, 0, 1, 3, 2, "light_armor_block").block(-1, 2, 0, id, "facing=down").block(1, 2, 0, id, "facing=down").block(-1, 2, 2, id, "facing=down").block(1, 2, 2, id, "facing=down").in("")
				.wait(0.5).slide("ship", 0, -2, 0, 2)
				.step("Verrouille", "Une fois au contact, appuie sur P pour accrocher. Appuie encore pour repartir : sinon, le vaisseau reste collé.")
				.focus(-1, 0, 0, 2, 1, 3)
				.step("Attrape un autre vaisseau", "Il peut aussi saisir un autre vaisseau pour le remorquer.")
				.in("ship").block(2, 3, 1, id, "facing=east").in("").fill(3, 0, 0, 5, 1, 2, "heavy_armor_block").zone(Guide.GOOD, 2, 1, 1, 3, 2, 2));
		}
		on("connector", g -> g
			.fact("Verrouiller : touche P ou clic").fact("Partage énergie, objets et gaz").see("landing_gear", "merge_block", "conveyor_tube")
			.step("Amarre ton vaisseau", "Mets un connecteur sur la base et un sur le vaisseau. Approche-les face à face.")
			.block(-3, 0, 0, "small_cargo_container").tube(-2, 0, 0, "ew").tube(-1, 0, 0, "ew").fill(-3, 0, 1, 0, 0, 2, "light_armor_block").block(0, 0, 0, "connector", "facing=east")
			.in("ship").block(4, 0, 0, "connector", "facing=west").tube(5, 0, 0, "ew").tube(6, 0, 0, "ew").block(7, 0, 0, "small_cargo_container").fill(4, 0, 1, 7, 0, 2, "heavy_armor_block").block(7, 1, 2, "battery", "charge=0").in("").wait(0.6).slide("ship", -3, 0, 0, 2)
			.step("Verrouille", "Quand ils se touchent, ils sont prêts. Appuie sur P, ou clique dessus : les deux sont solidement attachés.")
			.change(0, 0, 0, "connector", "facing=east", "link=ready").change(4, 0, 0, "connector", "facing=west", "link=ready").wait(1.4).change(0, 0, 0, "connector", "facing=east", "link=locked").change(4, 0, 0, "connector", "facing=west", "link=locked").focus(0, 0, 0, 2, 1, 1)
			.step("Tout circule", "La base recharge les batteries et les réservoirs du vaisseau. Avec les modes Vider et Recevoir, le cargo se transfère tout seul.")
			.items("steel_plate", -3, 0, 0, 4, 0, 0).flow(Guide.POWER, -3, 0, 2, 4, 0, 2).wait(2.0).change(7, 1, 2, "battery", "charge=1").wait(1.2).change(7, 1, 2, "battery", "charge=3"));
		on("merge_block", g -> g
			.fact("Définitif").fact("Les deux vaisseaux doivent être au même équipage").see("connector", "landing_gear")
			.step("Deux vaisseaux en un", "Le bloc de fusion réunit deux vaisseaux pour n'en faire qu'un seul. Il en faut un de chaque côté, face à face.")
			.fill(-3, 0, 0, -1, 0, 1, "light_armor_block").block(0, 0, 0, "merge_block", "facing=east").in("ship").block(4, 0, 0, "merge_block", "facing=west").fill(5, 0, 0, 7, 0, 1, "heavy_armor_block")
			.step("Aligne-les bien", "Les blocs doivent être bien en face et dans le même sens, sans qu'aucun autre bloc ne se chevauche.")
			.in("").slide("ship", -3, 0, 0, 2.5).focus(0, 0, 0)
			.step("C'est pour de bon", "Une fois fusionnés, ils ne se séparent plus d'un simple bouton. Pour un lien temporaire, prends un connecteur.")
			.zone(Guide.GOOD, -3, 0, 0, 5, 1, 2));
	}

	// ---------------------------------------------------------------- utilitaires

	private static void utility() {
		on("interior_light", g -> g
			.fact("Consomme " + power(BlockDefinitions.INTERIOR_LIGHT.powerMW())).see("battery", "button_panel")
			.step("De la lumière", "La lampe éclaire tes pièces et tes vaisseaux.")
			.fill(-1, 0, 0, 2, 0, 1, "light_armor_block").block(0, 1, 1, "interior_light", "lit=false")
			.step("Il lui faut du courant", "Dès qu'elle est reliée à une source d'électricité, elle s'allume. Elle ne consomme presque rien.")
			.block(2, 1, 1, "battery", "charge=3").block(1, 1, 1, "light_armor_block").flow(Guide.POWER, 2, 1, 1, 0, 1, 1).wait(0.9).change(0, 1, 1, "interior_light", "lit=true"));
		for (String id : new String[] {"antenna", "beacon"}) {
			boolean antenna = id.equals("antenna");
			var def = antenna ? BlockDefinitions.ANTENNA : BlockDefinitions.BEACON;
			on(id, g -> g
				.fact("Portée : jusqu'à " + number(def.maxRange()) + " m").fact("Plus la portée est grande, plus elle consomme").see(antenna ? "beacon" : "antenna", "battery")
				.step(antenna ? "Fais-toi repérer" : "Un repère fixe", antenna ? "L'antenne affiche le nom de ta base ou de ton vaisseau sur l'écran des joueurs à portée, avec la distance." : "La balise marque un endroit sur l'écran des joueurs à portée. Parfait pour retrouver une mine ou une épave.")
				.fill(-1, 0, -1, 1, 0, 1, "light_armor_block").block(0, 1, 0, id, "facing=up")
				.flow(Guide.AMBER, 0, 1.4, 0, 3, 2.2, 0).flow(Guide.AMBER, 0, 1.4, 0, -3, 2.2, 0)
				.step("Règle la portée", "Ouvre-la pour choisir son nom et sa portée. Si tu veux rester discret, baisse-la ou éteins-la.")
				.zone(Guide.AMBER, -3, 0, -3, 4, 3, 4)
				.step("Garde-la alimentée", "Sans courant, elle disparaît de l'écran. Une petite batterie suffit pour longtemps.")
				.block(1, 1, 0, "battery", "charge=3").flow(Guide.POWER, 1, 1, 0, 0, 1, 0));
		}
		on("projector", g -> g
			.fact("Consomme " + power(BlockDefinitions.PROJECTOR.powerMW())).see("ship_welder", "assembler", "spacebuilder:ship_crafter")
			.step("Un modèle à construire", "Le projecteur affiche l'hologramme d'un vaisseau à partir d'un plan. Tu vois exactement quel bloc va où.")
			.block(0, 0, 0, "projector").block(1, 0, 0, "battery", "charge=3").flow(Guide.POWER, 1, 0, 0, 0, 0, 0).zone(0x4AA8FF, -1, 0, 2, 2, 2, 5)
			.step("Charge un plan", "Clic droit sur lui avec un plan écrit en main. Dans son écran, tu peux décaler et tourner l'hologramme, ou ne montrer qu'une couche à la fois.")
			.keep().items("blueprint", 0, 2, 0, 0, 0.2, 0).focus(0, 0, 0)
			.step("Construis par-dessus", "Vise l'hologramme avec ta soudeuse : les blocs se posent et se soudent au bon endroit, avec les pièces de ton inventaire.")
			.keep().fill(-1, 0, 2, 1, 0, 4, "light_armor_block").fill(0, 1, 3, 0, 1, 4, "light_armor_block"));
		on("sliding_door", g -> {
			g.fact("Étanche quand elle est fermée").see("hangar_shutter", "air_vent", "button_panel")
				.step("Une porte étanche", "Fermée, elle garde l'air dans la pièce. Clic droit pour l'ouvrir ou la fermer.")
				.fill(-1, 0, 0, 3, 0, 0, "light_armor_block").fill(-1, 1, 0, 0, 2, 0, "light_armor_block").fill(2, 1, 0, 3, 2, 0, "light_armor_block").block(1, 1, 0, "sliding_door", "half=lower", "phase=0")
				.wait(1.2);
			door(g, 1, 1, 0, true);
			g.step("Attention au vide", "Ouverte sur l'espace, elle laisse partir tout l'air de la pièce d'un coup.").flow(Guide.OXYGEN, 1, 1, 3, 1, 1, -3)
				.step("Fais un sas", "Deux portes avec une petite pièce au milieu : n'ouvre jamais les deux en même temps, et tu ne perds plus d'air. (Un mur et le toit sont enlevés pour que tu voies dedans.)");
			door(g, 1, 1, 0, false);
			g.fill(-1, 0, 1, 3, 0, 3, "light_armor_block").fill(-1, 1, 3, 0, 2, 3, "light_armor_block").fill(2, 1, 3, 3, 2, 3, "light_armor_block").fill(-1, 1, 1, -1, 2, 2, "light_armor_block")
				.block(1, 1, 3, "sliding_door", "half=lower", "phase=0").zone(Guide.OXYGEN, 0, 1, 1, 4, 3, 3).wait(0.5);
			door(g, 1, 1, 0, true);
			g.wait(1.0);
			door(g, 1, 1, 0, false);
			g.wait(0.5);
			door(g, 1, 1, 3, true);
		});
		on("hangar_shutter", g -> {
			g.fact("Étanche quand il est baissé").see("sliding_door", "button_panel", "sensor")
				.step("La porte des vaisseaux", "Le caisson se place en haut d'une grande ouverture. Il déroule un rideau jusqu'en bas.")
				.fill(-1, 0, 0, 5, 0, 0, "light_armor_block").fill(-1, 1, 0, -1, 4, 0, "light_armor_block").fill(5, 1, 0, 5, 4, 0, "light_armor_block").fill(0, 4, 0, 4, 4, 0, "hangar_shutter").wait(0.5);
			// Le rideau descend quart de bloc par quart de bloc.
			for (int index = 1; index <= 3; index++) {
				for (int extent = 1; extent <= 4; extent++) {
					for (int x = 0; x <= 4; x++) {
						g.change(x, 4 - index, 0, "hangar_shutter_curtain", "index=" + index, "extent=" + extent);
					}
					g.wait(0.1);
				}
			}
			g.step("Mets-en plusieurs", "Aligne les caissons côte à côte pour couvrir toute la largeur : ils s'ouvrent et se ferment ensemble.")
				.focus(0, 4, 0, 5, 5, 1)
				.step("Garde le passage libre", "Si un bloc ou un vaisseau gêne, le rideau s'arrête. Baissé, il garde l'air du hangar.")
				.fill(-1, 0, 1, 5, 0, 3, "light_armor_block").fill(-1, 1, 1, -1, 4, 3, "light_armor_block").zone(Guide.OXYGEN, 0, 1, 1, 5, 4, 4);
		});
	}

	/** Ouvre ou ferme une porte de deux blocs de haut, en quelques images. */
	private static void door(Guide g, double x, double y, double z, boolean open) {
		for (int i = 1; i <= 3; i++) {
			g.wait(0.12).change(x, y, z, "sliding_door", "half=lower", "phase=" + (open ? i : 3 - i));
		}
	}

	// ---------------------------------------------------------------- automatisation

	private static void automation() {
		on("button_panel", g -> g
			.fact("Chaque bouton a ses propres actions").see("timer_block", "sensor", "interior_light")
			.step("Tes commandes", "Le panneau porte des boutons. Chacun peut agir sur n'importe quel bloc de la même construction.")
			.fill(-1, 0, 1, 3, 0, 1, "light_armor_block").fill(-1, 1, 1, 3, 2, 1, "light_armor_block").block(0, 1, 0, "button_panel", "facing=north").block(2, 1, 0, "interior_light", "lit=false")
			.step("Choisis les actions", "Dans son écran, prends un bouton, puis le bloc à commander et ce qu'il doit faire : allumer, ouvrir, éteindre…")
			.focus(0, 1, 0)
			.step("Appuie", "Clic droit sur le bouton : toutes ses actions partent en même temps.")
			.flow(Guide.LOGIC, 0, 1, 0, 2, 1, 0).wait(1.0).change(2, 1, 0, "interior_light", "lit=true"));
		on("timer_block", g -> g
			.see("button_panel", "event_controller", "sensor")
			.step("Agir plus tard", "La minuterie attend le temps que tu choisis, puis lance une liste d'actions.")
			.block(0, 0, 0, "timer_block").fill(1, 0, 0, 2, 0, 0, "light_armor_block").block(3, 0, 0, "interior_light", "lit=false")
			.step("Une fois ou en boucle", "Règle le délai et les actions dans son écran. En boucle, elle recommence sans arrêt.")
			.focus(0, 0, 0).wait(1.2).flow(Guide.LOGIC, 0, 0, 0, 3, 0, 0).change(3, 0, 0, "interior_light", "lit=true").wait(1.0).change(3, 0, 0, "interior_light", "lit=false").wait(1.0).change(3, 0, 0, "interior_light", "lit=true")
			.step("Exemple : un sas", "Le bouton ferme la première porte et lance la minuterie. Quelques secondes après, elle ouvre la seconde.")
			.block(-1, 0, 0, "light_armor_block").block(-2, 0, 0, "button_panel", "facing=north").flow(Guide.LOGIC, -2, 0, 0, 0, 0, 0));
		on("sensor", g -> g
			.fact("Zone réglable autour de lui").see("sliding_door", "timer_block", "gatling_turret")
			.step("Il surveille une zone", "Le capteur repère ce qui entre dans sa zone : joueurs, créatures, objets ou vaisseaux. À toi de choisir.")
			.fill(-2, 0, 2, 2, 0, 2, "light_armor_block").block(0, 1, 2, "sensor", "facing=north").zone(Guide.LOGIC, -2, 0, -2, 3, 3, 2)
			.step("Deux listes d'actions", "Une pour quand quelqu'un arrive, une pour quand il n'y a plus personne.")
			.keep().items("minecraft:player_head", -4, 0.2, 0, 4, 0.2, 0)
			.step("Exemple : porte automatique", "À la détection, la porte s'ouvre. À la perte, elle se referme. Tu n'as plus rien à toucher.")
			.keep().block(1, 1, 2, "light_armor_block").block(1, 2, 2, "light_armor_block").block(2, 1, 2, "sliding_door", "half=lower", "phase=0").fill(3, 0, 2, 3, 2, 2, "light_armor_block").flow(Guide.LOGIC, 0, 1, 2, 2, 1, 2).wait(1.0)
			.change(2, 1, 2, "sliding_door", "half=lower", "phase=1").wait(0.12).change(2, 1, 2, "sliding_door", "half=lower", "phase=2").wait(0.12).change(2, 1, 2, "sliding_door", "half=lower", "phase=3"));
		on("event_controller", g -> g
			.see("timer_block", "battery", "programmable_block")
			.step("Il garde un œil sur tout", "Le contrôleur surveille une valeur d'un bloc : la charge d'une batterie ou le niveau d'un réservoir, par exemple.")
			.block(0, 0, 0, "event_controller").block(-1, 0, 0, "light_armor_block").block(-2, 0, 0, "battery", "charge=3").flow(Guide.LOGIC, -2, 0, 0, 0, 0, 0)
			.step("Il agit au bon moment", "Choisis un seuil. Quand la valeur le dépasse ou passe en dessous, il lance ses actions.")
			.wait(1.0).change(-2, 0, 0, "battery", "charge=0").block(1, 0, 0, "light_armor_block").block(2, 0, 0, "hydrogen_engine").flow(Guide.LOGIC, 0, 0, 0, 2, 0, 0)
			.step("Exemple : le secours", "Batterie presque vide ? Il allume le moteur à hydrogène. Batterie pleine ? Il l'éteint.")
			.wait(0.8).flow(Guide.POWER, 2, 0, 0, -2, 0, 0).wait(1.5).change(-2, 0, 0, "battery", "charge=2"));
		on("programmable_block", g -> g
			.fact("Langage GS, propre à SpaceCraft").see("event_controller", "timer_block", "sensor")
			.step("Pour aller plus loin", "Le bloc programmable exécute un petit programme que tu écris. Il lit l'état des blocs et leur donne des ordres.")
			.block(0, 0, 0, "programmable_block", "running=true").block(-2, 0, 0, "battery", "charge=2").block(2, 0, 0, "interior_light", "lit=true").block(0, 0, 2, "sensor").block(-1, 0, 0, "light_armor_block").block(1, 0, 0, "light_armor_block").block(0, 0, 1, "light_armor_block")
			.flow(Guide.LOGIC, -2, 0, 0, 0, 0, 0).flow(Guide.LOGIC, 0, 0, 2, 0, 0, 0).flow(Guide.AMBER, 0, 0, 0, 2, 0, 0)
			.step("Quand l'utiliser", "Pour les tâches trop compliquées pour une minuterie ou un contrôleur d'événements. Si tu débutes, commence par ceux-là.")
			.focus(0, 0, 0));
	}

	// ---------------------------------------------------------------- mécanique

	private static void mechanics() {
		on("rotor", g -> g
			.fact("Jusqu'à " + number(BlockDefinitions.ROTOR.maxRate() * 60.0 / (2.0 * Math.PI)) + " tours par minute").see("hinge", "piston", "solar_panel")
			.step("Ça tourne", "Le rotor a deux parties : la base, fixe, et la tête, qui tourne dessus.")
			.block(0, 0, 0, "rotor", "facing=up").in("head").block(0, 1, 0, "rotor_head", "facing=up").in("").spin("head", 'y', 0.5, 0, 0.5, 0.2)
			.step("Construis sur la tête", "Tous les blocs attachés à la tête tournent avec elle : bras, foreuse, panneaux solaires…")
			.in("head").fill(1, 1, 0, 2, 1, 0, "light_armor_block").block(-1, 1, 0, "light_armor_block").block(-2, 1, 0, "solar_panel", "orientation=north_up")
			.step("Règle la vitesse", "Dans son écran : la vitesse, le sens, et des limites d'angle si tu ne veux pas un tour complet.")
			.focus(0, 0, 0));
		on("hinge", g -> g
			.fact("De " + number(Math.toDegrees(BlockDefinitions.HINGE.minValue())) + "° à " + number(Math.toDegrees(BlockDefinitions.HINGE.maxValue())) + "°").see("rotor", "piston")
			.step("Ça se plie", "La charnière fait pivoter sa tête comme un coude, d'un côté à l'autre. Elle ne fait pas un tour complet.")
			.block(0, 0, 0, "hinge", "facing=up").in("head").block(0, 1, 0, "hinge_head", "facing=up").fill(0, 2, 0, 0, 3, 0, "light_armor_block").in("").swing("head", 'x', 0.5, 1.5, 0.5, 60, 5)
			.step("Pour quoi faire ?", "Une rampe de chargement, un bras articulé, une trappe, des ailes qui se replient…")
			.focus(0, 0, 0, 1, 2, 1)
			.step("Mets des limites", "Règle un angle bas et un angle haut dans son écran : elle s'arrête exactement où il faut.")
			.focus(0, 0, 0));
		on("piston", g -> g
			.fact("S'allonge jusqu'à " + number(BlockDefinitions.PISTON.maxValue()) + " blocs").fact("Jusqu'à " + number(BlockDefinitions.PISTON.maxRate()) + " blocs par seconde").see("rotor", "hinge", "ship_drill")
			.step("Ça pousse et ça tire", "Le piston fait coulisser sa tête en ligne droite. Ce qui est construit dessus suit le mouvement.")
			.block(0, 0, 0, "piston", "facing=up").block(0, 1, 0, "piston_tube_part").in("head").block(0, 1, 0, "piston_head", "facing=up").fill(-1, 2, -1, 1, 2, 1, "light_armor_block").in("").wait(0.4).sway("head", 0, 2.5, 0, 6)
			.step("Un ascenseur ou une foreuse", "Tourné vers le haut, il soulève une plateforme. Tourné vers le bas avec une foreuse au bout, il creuse un puits sans vaisseau.")
			.in("head").block(0, 3, 0, "small_cargo_container")
			.step("Règle la course", "Choisis la vitesse et les longueurs minimum et maximum. Laisse la place libre devant lui.")
			.focus(0, 0, 0));
		for (int size = 1; size <= 3; size++) {
			String id = "wheel_suspension_" + size + "x" + size;
			String[] use = {"Petite et légère : pour un buggy ou un petit robot.", "Taille moyenne : pour la plupart des véhicules.", "La plus grande : pour les gros camions et les terrains difficiles."};
			int s = size;
			on(id, g -> {
				var wheel = WheelSize.values()[s - 1];
				// Hauteur du châssis pour que les roues touchent le sol.
				double y = wheel.definition().axleDrop() - squeeze(wheel) + wheel.definition().radius() - 0.5;
				g.fact("Moteur, direction et suspension en un seul bloc").see(size(s % 3 + 1), size((s + 1) % 3 + 1), "cockpit").view(Math.PI + 0.9)
					.step("Roule !", use[s - 1] + " Chaque bloc de suspension porte sa propre roue, avec son moteur.")
					.in("car").fill(-1, y, -2, 1, y, 2, "light_armor_block")
					.block(2, y, -2, id, "facing=east").block(-2, y, -2, id, "facing=west").block(2, y, 2, id, "facing=east").block(-2, y, 2, id, "facing=west")
					.step("Il faut un poste et du courant", "Pose un poste de pilotage et une batterie, puis transforme le tout en vaisseau avec le convertisseur de grille.")
					.block(0, y + 1, -1, "cockpit").block(0, y + 1, 2, "battery", "charge=3")
					.step("Conduis", "Au volant, les roues avancent, tournent et amortissent les bosses. Serre le frein à main avant de descendre.")
					.in("").sway("car", 0, 0, -3, 5);
			});
		}
	}

	/** L'écrasement de la suspension sous le poids du véhicule. */
	static double squeeze(WheelSize size) {
		return size.definition().maxTravel() * 0.4;
	}

	private static String size(int s) {
		return "wheel_suspension_" + s + "x" + s;
	}

	// ---------------------------------------------------------------- outils de vaisseau

	private static void tools() {
		on("ship_drill", g -> g
			.fact("Consomme " + power(BlockDefinitions.SHIP_DRILL.activeMW())).see("small_cargo_container", "piston", "refinery").view(Math.PI - 0.65)
			.step("Mine en grand", "Montée à l'avant d'un vaisseau, la foreuse creuse tout ce qui est devant elle.")
			.in("ship").block(0, 1, 0, "ship_drill", "facing=east").tube(-1, 1, 0, "ew").block(-2, 1, 0, "small_cargo_container").in("").fill(2, 0, -1, 3, 2, 1, "minecraft:stone").change(2, 1, 0, "nickel_ore")
			.wait(0.4).slide("ship", 1, 0, 0, 2).wait(2.2).gone(2, 1, 0).gone(2, 1, 1).gone(2, 2, 0)
			.step("Le butin va au cargo", "Relie-la à un conteneur avec des tubes. Le minerai y arrive tout seul.")
			.items("raw_nickel", 1, 1, 0, -1, 1, 0)
			.step("Surveille la place", "Conteneur plein, elle s'arrête. Avance doucement : le vaisseau aussi peut cogner la roche.")
			.focus(-1, 1, 0, 0, 2, 1));
		on("ship_welder", g -> g
			.fact("Consomme " + power(BlockDefinitions.SHIP_WELDER.activeMW())).see("ship_grinder", "projector", "small_cargo_container").view(Math.PI - 0.65)
			.step("Soude à grande vitesse", "La soudeuse de vaisseau construit et répare les blocs placés devant elle, plusieurs à la fois.")
			.block(0, 0, 0, "ship_welder", "facing=east").tube(-1, 0, 0, "ew").block(-2, 0, 0, "small_cargo_container").block(1, 0, 0, "light_armor_block", "build_stage=frame").wait(1.4).change(1, 0, 0, "light_armor_block", "build_stage=partial").wait(1.2).change(1, 0, 0, "light_armor_block")
			.step("Elle se sert dans les cargos", "Les composants viennent des conteneurs reliés par tubes. S'il manque une pièce, son écran te dit laquelle.")
			.items("steel_plate", -2, 0, 0, 0, 0, 0)
			.step("Avec un projecteur", "Elle construit aussi les hologrammes. Monte-la sur un piston et tu as un petit chantier automatique.")
			.zone(0x4AA8FF, 1, 0, -1, 2, 2, 2));
		on("ship_grinder", g -> g
			.fact("Consomme " + power(BlockDefinitions.SHIP_GRINDER.activeMW())).fact("Ne touche pas à sa propre grille").see("ship_welder", "small_cargo_container").view(Math.PI - 0.65)
			.step("Démonte et récupère", "La meuleuse défait les blocs devant elle et te rend leurs composants. Idéale pour recycler une épave.")
			.block(0, 0, 0, "ship_grinder", "facing=east").tube(-1, 0, 0, "ew").block(-2, 0, 0, "small_cargo_container").fill(1, 0, -1, 2, 1, 1, "heavy_armor_block").wait(0.8).change(1, 0, 0, "heavy_armor_block", "build_stage=partial").wait(0.8).change(1, 0, 0, "heavy_armor_block", "build_stage=frame").wait(0.7).gone(1, 0, 0)
			.step("Tout part au cargo", "Relie-la à un conteneur avec des tubes : les pièces s'y rangent toutes seules. S'il est plein, elle s'arrête.")
			.items("steel_plate", 0, 0, 0, -2, 0, 0)
			.step("Attention où tu vises", "Elle démonte aussi les blocs des autres. Éteins-la avant de t'approcher de ta propre base.")
			.focus(0, 0, 0));
		on("spacebuilder:ship_crafter", g -> g
			.fact("Bloc de l'addon SpaceBuilder").see("projector", "assembler", "small_cargo_container")
			.step("Un bras qui construit", "Le Crafteur construit tout seul le vaisseau affiché par le projecteur posé à côté de lui.")
			.block(0, 0, 0, "spacebuilder:ship_crafter").block(2, 0, 0, "projector").zone(0x4AA8FF, 0, 0, -5, 3, 2, -2)
			.step("Donne-lui les matériaux", "Colle un conteneur contre lui. Son écran montre ce qu'il faut et ce que tu as déjà.")
			.keep().block(-1, 0, 0, "small_cargo_container").items("steel_plate", -1, 0, 0, 0, 0, 0)
			.step("Par grandes étapes", "D'abord toute la structure, puis le premier matériau de chaque bloc, puis le deuxième… C'est plus lent qu'à la main, mais tu peux faire autre chose.")
			.keep().fill(0, 0, -5, 2, 0, -3, "light_armor_block", "build_stage=frame"));
	}

	// ---------------------------------------------------------------- armes

	private static void weapons() {
		on("gatling_gun", g -> g
			.fact("Munitions gatling").see("gatling_turret", "missile_launcher")
			.step("Tire droit devant", "La gatling est fixe : c'est le vaisseau entier qui vise. Place-la à l'avant, bien dégagée.")
			.block(0, 0, 0, "gatling_gun", "facing=east").fill(-2, 0, -1, -1, 0, 1, "light_armor_block").shots(Guide.AMBER, 1, 0, 0, 5, 0, 0)
			.step("Alimente-la", "Elle prend ses munitions dans les conteneurs reliés par des tubes. Les munitions se font à l'assembleur.")
			.gone(-1, 0, 0).gone(-2, 0, 0).tube(-1, 0, 0, "ew").block(-2, 0, 0, "small_cargo_container").items("gatling_ammo", -2, 0, 0, 0, 0, 0));
		on("missile_launcher", g -> g
			.fact("Un missile à la fois").see("missile_turret", "gatling_gun")
			.step("Pour les grosses cibles", "Il tire des missiles qui explosent à l'impact. Plus lents que les balles, mais bien plus destructeurs.")
			.block(0, 0, 0, "missile_launcher", "facing=east").fill(-2, 0, -1, -1, 0, 1, "light_armor_block").items("missile", 1, -0.6, 0, 5, -0.6, 0)
			.step("Garde tes distances", "L'explosion touche tout autour, toi compris. Ne tire jamais de trop près.")
			.keep().zone(Guide.BAD, 3, 0, -1, 6, 2, 2)
			.step("Recharge", "Les missiles viennent des conteneurs reliés par tubes. Ils se fabriquent à l'assembleur.")
			.gone(-1, 0, 0).gone(-2, 0, 0).tube(-1, 0, 0, "ew").block(-2, 0, 0, "small_cargo_container").items("missile", -2, 0, 0, 0, 0, 0));
		for (String id : new String[] {"gatling_turret", "missile_turret"}) {
			boolean gun = id.startsWith("gatling");
			String head = gun ? "turret_head_part" : "missile_turret_head_part";
			on(id, g -> {
				g.fact("Portée réglable").fact(gun ? "Munitions gatling" : "Missiles guidés").see(gun ? "missile_turret" : "gatling_turret", gun ? "gatling_gun" : "missile_launcher", "sensor")
					.step("Elle défend toute seule", "La tourelle cherche une cible, se tourne vers elle et tire" + (gun ? "." : " des missiles qui la suivent."))
					.fill(-1, 0, -1, 1, 0, 1, "light_armor_block").block(0, 1, 0, id, "facing=up").in("head").block(0, 2, 0, head).in("").swing("head", 'y', 0.5, 0, 0.5, 60, 6)
					.step("Choisis ses cibles", "Par défaut, elle vise les monstres. Dans son écran, tu peux ajouter les joueurs et les vaisseaux, et régler la portée.")
					.zone(Guide.BAD, -3, 0, -3, 4, 3, 4)
					.step("Courant et munitions", "Il lui faut de l'électricité et des munitions, amenées par des tubes depuis un conteneur.")
					.gone(1, 0, 0).gone(0, 0, 0).block(0, 0, 0, "conveyor_junction").tube(1, 0, 0, "ew").block(2, 0, 0, "small_cargo_container").items(gun ? "gatling_ammo" : "missile", 2, 0, 0, 0, 0, 0, 0, 1, 0);
			});
		}
	}
}
