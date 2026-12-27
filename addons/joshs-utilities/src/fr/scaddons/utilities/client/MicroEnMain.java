package fr.scaddons.utilities.client;
import fr.scaddons.utilities.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;

/** Le micro de la Sono dans la main de qui le tient : une image seulement, jamais un objet de l'inventaire. */
public final class MicroEnMain {
    private MicroEnMain() { }
    private static final Map<Integer, Long> TENUS = new HashMap<>(); private static ItemStack micro;
    static void recevoir(Envois.Micro m) { if (m.tient()) TENUS.put(m.joueur(), System.nanoTime() + 3_000_000_000L); else TENUS.remove(m.joueur()); }
    static void oublier() { TENUS.clear(); }
    /** La main libre où le montrer, la droite d'abord ; null : pas de micro, ou les deux mains prises. */
    public static InteractionHand main(LivingEntity e) {
        if (TENUS.isEmpty()) return null; Long fin = TENUS.get(e.getId()); if (fin == null) return null; if (System.nanoTime() > fin) { TENUS.remove(e.getId()); return null; }
        return e.getMainHandItem().isEmpty() ? InteractionHand.MAIN_HAND : e.getOffhandItem().isEmpty() ? InteractionHand.OFF_HAND : null;
    }
    public static ItemStack image() { if (micro == null) { micro = new ItemStack(Items.STICK); micro.set(DataComponents.ITEM_MODEL, Utilities.id("micro")); } return micro; }
}
