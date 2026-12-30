package fr.scaddons.creatif.depanneur;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** L'objet tenu en main. */
public final class Outil {
	private Outil() {}
	public static boolean est(ItemStack pile) { return fr.scaddons.creatif.Creatif.estDepanneur(pile); }
	public static boolean enMain(Player joueur) { return est(joueur.getMainHandItem()); }
}
