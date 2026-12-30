package fr.scaddons.creatif.depanneur;

import com.spacecraft.content.blockentity.SEBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.state.BlockState;

/** Tous les textes passent par ici : clé `depanneur.sc_creatif.<clé>`, écrite en français et en anglais dans textes/<famille>.txt. */
public final class Textes {
	private Textes() {}
	public static final String PREFIXE = "depanneur.sc_creatif.";

	public static MutableComponent t(String cle, Object... args) { return Component.translatable(PREFIXE + cle, args); }

	static boolean est(Component c, String cle) { return c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals(PREFIXE + cle); }

	/** Le nom donné par le joueur, sinon celui du bloc, entre guillemets : une phrase commence par lui sans article. */
	public static Component nom(SEBlockEntity be) { return cite(be.customName().isEmpty() ? be.getBlockState().getBlock().getName() : Component.literal(be.customName())); }
	public static Component cite(Component nom) { return t("cite", nom); }
	public static Component nom(BlockState etat) { return cite(etat.getBlock().getName()); }

	/** 1 chiffre après la virgule au plus, sans zéro inutile. */
	public static String nombre(double v) {
		double r = Math.abs(v) >= 100 ? Math.rint(v) : Math.rint(v * 10) / 10;
		return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
	}
}
