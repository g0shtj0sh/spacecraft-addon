package fr.scaddons.peinture;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Les 17 « couleurs » de peinture : NONE (pas de peinture, état d'origine) puis les 16 teintes vanilla.
 * NONE doit rester la PREMIÈRE valeur : c'est elle que prend l'état par défaut des blocs.
 */
public enum PaintColor implements StringRepresentable {
    NONE("none", "Sans peinture", null),
    WHITE("white", "Blanc", DyeColor.WHITE),
    ORANGE("orange", "Orange", DyeColor.ORANGE),
    MAGENTA("magenta", "Magenta", DyeColor.MAGENTA),
    LIGHT_BLUE("light_blue", "Bleu clair", DyeColor.LIGHT_BLUE),
    YELLOW("yellow", "Jaune", DyeColor.YELLOW),
    LIME("lime", "Vert clair", DyeColor.LIME),
    PINK("pink", "Rose", DyeColor.PINK),
    GRAY("gray", "Gris", DyeColor.GRAY),
    LIGHT_GRAY("light_gray", "Gris clair", DyeColor.LIGHT_GRAY),
    CYAN("cyan", "Cyan", DyeColor.CYAN),
    PURPLE("purple", "Violet", DyeColor.PURPLE),
    BLUE("blue", "Bleu", DyeColor.BLUE),
    BROWN("brown", "Marron", DyeColor.BROWN),
    GREEN("green", "Vert", DyeColor.GREEN),
    RED("red", "Rouge", DyeColor.RED),
    BLACK("black", "Noir", DyeColor.BLACK);

    /** Propriété de NOS vitres seulement (sc_painter:glass et sc_painter:glass_<forme>). L'armure de SpaceCraft, elle, est peinte
     *  par une marque du socle (canal PEINTURE = ordinal) : aucun bloc de SpaceCraft ne reçoit de propriété. */
    public static final EnumProperty<PaintColor> PROPERTY = EnumProperty.create("paint", PaintColor.class);

    private static final PaintColor[] VALUES = values();

    private final String id;
    private final String frName;
    private final int argb;

    PaintColor(String id, String frName, DyeColor dye) {
        this.id = id;
        this.frName = frName;
        this.argb = dye == null ? 0xFFFFFFFF : 0xFF000000 | (dye.getTextureDiffuseColor() & 0xFFFFFF);
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public String frName() {
        return frName;
    }

    /** Couleur ARGB multipliée par la texture (blanc = pas de changement). */
    public int argb() {
        return argb;
    }

    public PaintColor next(int step) {
        int n = VALUES.length;
        return VALUES[((ordinal() + step) % n + n) % n];
    }

    public static PaintColor byId(String id) {
        for (PaintColor c : VALUES) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    public static PaintColor byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : NONE;
    }
}
