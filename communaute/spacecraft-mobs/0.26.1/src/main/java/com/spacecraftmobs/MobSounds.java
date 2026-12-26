package com.spacecraftmobs;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Sons des créatures (fichiers originaux, voir sounds.json). */
public final class MobSounds {
	public static final SoundEvent MORD = register("mangeur.mord");
	public static final SoundEvent AVALE = register("mangeur.avale");
	public static final SoundEvent VOIX = register("mangeur.voix");
	public static final SoundEvent BLESSE = register("mangeur.blesse");
	public static final SoundEvent MORT = register("mangeur.mort");
	public static final SoundEvent RAMPE = register("mangeur.rampe");
	public static final SoundEvent ACCROCHE = register("mangeur.accroche");
	public static final SoundEvent EVOLUE = register("mangeur.evolue");
	public static final SoundEvent POND = register("mangeur.pond");
	public static final SoundEvent OEUF_COEUR = register("mangeur.oeuf_coeur");
	public static final SoundEvent OEUF_FRAPPE = register("mangeur.oeuf_frappe");
	public static final SoundEvent OEUF_ECLOT = register("mangeur.oeuf_eclot");
	public static final SoundEvent OEUF_CREVE = register("mangeur.oeuf_creve");

	public static final SoundEvent CRACHE = register("pallastre.crache");
	public static final SoundEvent CHARGE = register("pallastre.charge");
	public static final SoundEvent LANCE = register("pallastre.lance");
	public static final SoundEvent GOUTTE = register("pallastre.goutte");
	public static final SoundEvent ECLATE = register("pallastre.eclate");
	public static final SoundEvent GRESILLE = register("pallastre.gresille");
	public static final SoundEvent PALLASTRE_BLESSE = register("pallastre.blesse");
	public static final SoundEvent PALLASTRE_MORT = register("pallastre.mort");

	public static final SoundEvent MAXI_RUGIT = register("maxi.rugit");
	public static final SoundEvent MAXI_CREUSE = register("maxi.creuse");
	public static final SoundEvent MAXI_JAILLIT = register("maxi.jaillit");
	public static final SoundEvent MAXI_MORD = register("maxi.mord");
	public static final SoundEvent MAXI_ACCELERE = register("maxi.accelere");
	public static final SoundEvent MAXI_BLESSE = register("maxi.blesse");
	public static final SoundEvent MAXI_MORT = register("maxi.mort");

	public static final SoundEvent BEANT_TROU_NOIR = register("beant.trou_noir");

	public static final SoundEvent ETABLI_ALLUME = register("etabli.allume");
	public static final SoundEvent ETABLI_TRAVAIL = register("etabli.travail");
	public static final SoundEvent ETABLI_FINI = register("etabli.fini");
	public static final SoundEvent ETABLI_PANNE = register("etabli.panne");

	private MobSounds() {}

	private static SoundEvent register(String name) {
		Identifier id = SpaceCraftMobs.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	static void initialize() {}
}
