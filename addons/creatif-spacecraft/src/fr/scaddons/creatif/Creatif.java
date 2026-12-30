package fr.scaddons.creatif;

import com.spacecraft.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Le marquage « créatif ».
 * Un objet créatif = l'objet NORMAL de SpaceCraft (même id) + custom_data {sc_creatif:1b}.
 * Posé, le bloc garde ce composant dans son entité de bloc (BlockEntity.components()) :
 * il suit l'assemblage en vaisseau, le désassemblage et la sauvegarde sans rien stocker à part.
 */
public final class Creatif {
    private Creatif() {}

    public static void log(String msg) {
        System.out.println("[Creatif SpaceCraft] " + msg);
    }

    public static final String MOD_ID = "sc_creatif";
    public static final String KEY = "sc_creatif";
    private static final CompoundTag MARK = mark();

    private static final String BATON = "sc_creatif_baton", DEPANNEUR = "sc_creatif_depanneur";
    private static final CompoundTag MARQUE_BATON = new CompoundTag(), MARQUE_DEPANNEUR = new CompoundTag();
    static {
        MARQUE_BATON.putBoolean(BATON, true);
        MARQUE_DEPANNEUR.putBoolean(DEPANNEUR, true);
    }

    private static CompoundTag mark() {
        CompoundTag t = new CompoundTag();
        t.putBoolean(KEY, true);
        return t;
    }

    public static boolean is(ItemStack stack) {
        CustomData d = stack.get(DataComponents.CUSTOM_DATA);
        return d != null && d.matchedBy(MARK);
    }

    /** Créatif = marqué dans l'entité de bloc (custom_data), OU marque violette. */
    public static boolean is(BlockEntity be) {
        return pose(be) || Violet.on(be);
    }

    /** Posé avec un objet créatif : l'entité de bloc en garde la preuve, avec ou sans marque violette. */
    public static boolean pose(BlockEntity be) {
        CustomData d = be.components().get(DataComponents.CUSTOM_DATA);
        return d != null && d.matchedBy(MARK);
    }

    /** Créatif, ou op (niveau 2) sur un serveur. */
    public static boolean allowed(Player p) {
        if (p.isCreative()) return true;
        return p instanceof ServerPlayer sp && sp.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    public static Component refusal() {
        return Component.literal("Objet créatif : réservé au mode créatif ou aux op.").withStyle(ChatFormatting.RED);
    }

    static ItemStack make(Item item, String name, String... lore) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(MARK.copy()));
        s.set(DataComponents.ITEM_NAME, Component.literal(name).withStyle(ChatFormatting.LIGHT_PURPLE));
        s.set(DataComponents.RARITY, Rarity.EPIC);
        List<Component> lines = new java.util.ArrayList<>();
        for (String l : lore) lines.add(Component.literal(l).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("SpaceCraft Créatif (créatif / op)").withStyle(ChatFormatting.DARK_PURPLE));
        s.set(DataComponents.LORE, new ItemLore(lines));
        return s;
    }

    static Item sc(String path) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("spacecraft", path));
    }

    public static ItemStack planCreatif() {
        ItemStack s = make(ModItems.BLUEPRINT, "Blueprint créatif",
            "Écris un plan dessus comme un plan normal (/blueprint load <plan>).",
            "Clic droit : les blocs du vaisseau sont posés là où tu vises (non assemblés).",
            "Maj + clic droit : tourner de 90°.",
            "Clic droit dans le vide : bibliothèque des plans du PC.");
        s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(MOD_ID, "plan_creatif"));
        s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true); // seul le Blueprint garde l'effet enchanté
        return s;
    }

    /** Objet créatif (bloc) : icône VIOLETTE à nous (items/violet/<id>.json), plus d'effet enchanté (0.3.0). */
    static ItemStack bloc(String id, String name, String... lore) {
        ItemStack s = make(sc(id), name, lore);
        s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(MOD_ID, "violet/" + id));
        return s;
    }

    /** Bâton à vaisseaux : un bâton du jeu marqué, sans nouvel identifiant dans le registre (l'addon peut être retiré sans rien casser). */
    public static ItemStack baton() {
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.STICK);
        CompoundTag t = MARK.copy();
        t.putBoolean(BATON, true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        s.set(DataComponents.MAX_STACK_SIZE, 1);
        s.set(DataComponents.RARITY, Rarity.EPIC);
        s.set(DataComponents.ITEM_NAME, Component.translatable("item.sc_creatif.baton").withStyle(ChatFormatting.LIGHT_PURPLE));
        s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(MOD_ID, "baton_vaisseaux"));
        List<Component> lignes = new java.util.ArrayList<>();
        for (int i = 1; i <= 5; i++) lignes.add(Component.translatable("item.sc_creatif.baton.l" + i).withStyle(ChatFormatting.GRAY));
        lignes.add(Component.translatable("item.sc_creatif.baton.creatif").withStyle(ChatFormatting.DARK_PURPLE));
        s.set(DataComponents.LORE, new ItemLore(lignes));
        return s;
    }

    public static boolean estBaton(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d != null && d.matchedBy(MARQUE_BATON);
    }

    /** Dépanneur : un bâton du jeu marqué, comme le Bâton à vaisseaux. */
    public static ItemStack depanneur() {
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.STICK);
        CompoundTag t = MARK.copy();
        t.putBoolean(DEPANNEUR, true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        s.set(DataComponents.MAX_STACK_SIZE, 1);
        s.set(DataComponents.RARITY, Rarity.EPIC);
        s.set(DataComponents.ITEM_NAME, Component.translatable("item.sc_creatif.depanneur").withStyle(ChatFormatting.LIGHT_PURPLE));
        s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(MOD_ID, "depanneur"));
        List<Component> lignes = new java.util.ArrayList<>();
        for (int i = 1; i <= 4; i++) lignes.add(Component.translatable("item.sc_creatif.depanneur.l" + i).withStyle(ChatFormatting.GRAY));
        lignes.add(Component.literal("SpaceCraft Créatif (créatif / op)").withStyle(ChatFormatting.DARK_PURPLE));
        s.set(DataComponents.LORE, new ItemLore(lignes));
        return s;
    }

    public static boolean estDepanneur(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d != null && d.matchedBy(MARQUE_DEPANNEUR);
    }

    /** Tout le contenu de l'onglet « SpaceCraft Créatif ». */
    public static List<ItemStack> all() {
        return List.of(
            planCreatif(),
            baton(),
            depanneur(),
            bloc("battery", "Batterie créative", "Toujours pleine, ne se vide jamais, sortie illimitée."),
            bloc("advanced_battery", "Batterie avancée créative", "Toujours pleine, ne se vide jamais, sortie illimitée."),
            bloc("small_reactor", "Petit réacteur créatif", "Produit 10x sa puissance, sans uranium."),
            bloc("large_reactor", "Grand réacteur créatif", "Produit 10x sa puissance, sans uranium."),
            bloc("hydrogen_tank", "Réservoir d'hydrogène créatif", "Toujours plein (propulseurs H2, combinaison)."),
            bloc("oxygen_tank", "Réservoir d'oxygène créatif", "Toujours plein (salles, combinaison)."),
            bloc("small_cargo_container", "Petit conteneur créatif",
                "Ce qu'on y prend ne diminue jamais (soudeuses, tourelles, joueurs).",
                "/sccreatif remplir en le visant : tous les composants + munitions."),
            bloc("large_cargo_container", "Grand conteneur créatif",
                "Ce qu'on y prend ne diminue jamais (soudeuses, tourelles, joueurs).",
                "/sccreatif remplir en le visant : tous les composants + munitions."),
            bloc("ship_welder", "Soudeuse de vaisseau créative", "Soude 1000x plus vite, sans composants.")
        );
    }
}
