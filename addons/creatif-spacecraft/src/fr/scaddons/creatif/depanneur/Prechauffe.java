package fr.scaddons.creatif.depanneur;

import com.mojang.authlib.GameProfile;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.content.blockentity.life.GasTankBlockEntity;
import com.spacecraft.grid.gas.GasType;
import com.spacecraft.grid.power.PowerNetwork;
import com.spacecraft.logic.program.ProgrammableBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.depanneur.familles.Def;
import fr.scaddons.creatif.depanneur.familles.Plan;
import fr.scaddons.creatif.depanneur.familles.Prog;
import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import org.slf4j.LoggerFactory;

/**
 * Au démarrage du serveur, avant le premier tick : vérifie une fois un petit vaisseau d'essai qui n'est jamais mis dans le monde.
 * Java charge et relie alors tout le code du Dépanneur ; sans cela, la première vraie vérification coûtait jusqu'à 30 ms sur un tick.
 */
final class Prechauffe {
	private Prechauffe() {}
	private static final long AU_PLUS = 2_000_000_000L;
	private static final int TOURS = 6, LARGEUR = 12;
	/** Java ne compile vraiment l'essai d'un programme qu'après une centaine de passages : 1,8 ms avant, 0,24 ms après. */
	private static final int ESSAIS = 120;
	/** Un programme par chemin : juste, sans fin, mot mal écrit, bloc ou groupe absent, propriété et ordre inconnus, division, liste vide. */
	private static final List<String> PROGRAMMES = List.of(
		"persist var n = 0\nn = n + 1\nvar b = block(\"Essai\")\nif b then\n  act(b, \"off\")\nelse\n  echo(\"rien \" + n)\nend\nfor i = 1, 3 do\n  echo(i)\nend",
		"var n = 0\nwhile true do\n  n = n + 1\nend",
		"ecoh(1)", "var vitesse = 1\necho(vitese)", "var a =",
		"act(block(\"Esai\"), \"off\")", "var b = block(\"Esai\")\nif b then\n  act(b, \"off\")\nend",
		"var g = group(\"Absent\")\necho(g[1])", "echo(get(block(\"Essai\"), \"rien\") + 1)", "act(block(\"Essai\"), \"offf\")", "echo(1 / 0)", "if false then\n  echo(1)\nend\necho(grid(\"rien\"))");

	private static boolean faite;

	static void jouer(MinecraftServer serveur) {
		// Une fois par lancement du jeu : en solo, ouvrir un deuxième monde ne le refait pas.
		if (faite) return;
		faite = true;
		long debut = System.nanoTime();
		ShipEntity vaisseau = null;
		int tours = 0, muettes = 0;
		try {
			classes();
			ServerLevel niveau = serveur.overworld();
			FakePlayer joueur = FakePlayer.get(niveau, new GameProfile(UUID.nameUUIDFromBytes("sc_creatif:depanneur".getBytes()), "Depanneur"));
			joueur.setGameMode(GameType.CREATIVE);
			vaisseau = ShipEntity.create(niveau, blocs(), new BlockPos(0, niveau.getMaxY() + 32, 0));
			List<SEBlockEntity> machines = new ArrayList<>(vaisseau.gridContext().grid().blockEntities());
			// Le jeu relie les réseaux au premier tick d'un vaisseau : celui-ci n'en aura jamais.
			((fr.scaddons.creatif.mixin.ShipGridAccess) vaisseau.gridContext().grid()).scCreatif$relier();
			machines.getFirst().setCustomName("Essai");
			for (int i = 1; i < machines.size(); i += 2) if (machines.get(i).hasOnOff()) machines.get(i).setEnabled(false);
			while (tours < TOURS && System.nanoTime() - debut < AU_PLUS) {
				// Vides, puis pleines : les deux moitiés du code.
				if (tours == TOURS / 2) remplir(machines);
				muettes = verifier(serveur, joueur, vaisseau, machines, debut + AU_PLUS, tours % 2 == 1);
				tours++;
			}
			chauffer(joueur, vaisseau, machines, debut + AU_PLUS);
		} catch (Exception | LinkageError e) {
			// Rien de perdu : la première vérification sera seulement plus lente.
			LoggerFactory.getLogger("sc_creatif").warn("Dépanneur : préparation interrompue", e);
		} finally {
			if (vaisseau != null) vaisseau.discard();
		}
		LoggerFactory.getLogger("sc_creatif").info("Dépanneur : prêt en {} ms ({} passages, {} familles pas contrôlées)", (System.nanoTime() - debut) / 1_000_000, tours, muettes);
	}

	/** Rend le nombre de familles qui n'ont pas pu être contrôlées : 0 attendu. */
	private static int verifier(MinecraftServer serveur, FakePlayer joueur, ShipEntity vaisseau, List<SEBlockEntity> machines, long fin, boolean decollage) {
		Verification v = new Verification(joueur, vaisseau.gridContext(), machines.getFirst().gridPos(), null, decollage);
		// Ce vaisseau ne tourne jamais : son réseau électrique se calcule ici, sinon l'Énergie n'aurait rien à lire.
		do {
			if (System.nanoTime() >= fin) return v.nonControlees().size();
			vaisseau.gridContext().grid().power().resolve(PowerNetwork.TICK_HOURS, joueur.level().getGameTime());
		} while (!v.avancer(fin));
		List<Panne> pannes = v.pannes();
		RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), serveur.registryAccess());
		try { for (Panne p : pannes) Paquets.VuePanne.CODEC.encode(b, Paquets.vue(p)); if (v.decollage() != null) Paquets.VueVol.CODEC.encode(b, Paquets.vue(v.decollage(), pannes)); } finally { b.release(); }
		for (SEBlockEntity be : machines) if (be instanceof ProgrammableBlockEntity p) { for (String s : PROGRAMMES) Prog.preparer(v.principale, p, s); break; }
		BlueprintData plan = BlueprintData.capture(joueur.getUUID(), "Essai", joueur.getUUID(), "Essai", 0, vaisseau.getStorage(), s -> false);
		for (SEBlockEntity be : machines) if (be instanceof ProjectorBlockEntity p) { Plan.preparer(v.principale, p, plan); break; }
		Def.preparer(v.principale);
		return v.nonControlees().size();
	}

	private static void chauffer(FakePlayer joueur, ShipEntity vaisseau, List<SEBlockEntity> machines, long fin) {
		Verification v = new Verification(joueur, vaisseau.gridContext(), machines.getFirst().gridPos(), Famille.PROG);
		for (SEBlockEntity be : machines) if (be instanceof ProgrammableBlockEntity p) {
			for (int i = 0; i < ESSAIS; i++) for (String s : PROGRAMMES) { if (System.nanoTime() >= fin) return; Prog.preparer(v.principale, p, s); }
			return;
		}
	}

	private static void remplir(List<SEBlockEntity> machines) {
		for (SEBlockEntity be : machines) {
			be.setEnabled(true);
			if (be instanceof BatteryBlockEntity b) b.setStored(b.capacity());
			if (be instanceof GasTankBlockEntity r) for (GasType gaz : GasType.values()) if (r.gasCapacity(gaz) > 0) r.setGasAmount(gaz, r.gasCapacity(gaz));
		}
	}

	/** Chaque machine de SpaceCraft deux fois, côte à côte, sur un sol d'armure. */
	private static ShipBlockStorage blocs() {
		ShipBlockStorage s = new ShipBlockStorage();
		List<Block> l = new ArrayList<>();
		for (Block b : BuiltInRegistries.BLOCK) if (b instanceof EntityBlock && BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("spacecraft")) { l.add(b); l.add(b); }
		for (int i = 0; i < l.size(); i++) s.setBlockState(i % LARGEUR, i / LARGEUR / LARGEUR, i / LARGEUR % LARGEUR, l.get(i).defaultBlockState());
		return s;
	}

	/** Les classes que le vaisseau d'essai ne ferait pas toutes charger. */
	private static void classes() throws java.io.IOException {
		charger("sc_creatif", "fr/scaddons/creatif/depanneur");
		// Articulations et amarrages, lus seulement sur un vaisseau qui en a.
		for (String d : List.of("ship/joint", "ship/dock", "grid/link", "blueprint", "combat")) charger("spacecraft", "com/spacecraft/" + d);
	}

	private static void charger(String mod, String paquet) throws java.io.IOException {
		for (Path racine : FabricLoader.getInstance().getModContainer(mod).orElseThrow().getRootPaths()) {
			Path dossier = racine.resolve(paquet);
			if (!Files.isDirectory(dossier)) continue;
			List<Path> l;
			try (var f = Files.walk(dossier)) { l = f.filter(p -> p.toString().endsWith(".class")).toList(); }
			for (Path p : l) {
				String nom = racine.relativize(p).toString().replace('\\', '/').replace('/', '.');
				try { Class.forName(nom.substring(0, nom.length() - 6), mod.equals("sc_creatif"), Prechauffe.class.getClassLoader()); } catch (ClassNotFoundException | LinkageError e) { /* La vérification le dira si elle en a besoin. */ }
			}
		}
	}
}
