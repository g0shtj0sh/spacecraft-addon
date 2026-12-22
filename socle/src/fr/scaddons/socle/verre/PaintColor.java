package fr.scaddons.socle.verre;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Les 17 « couleurs » de peinture : NONE (pas de peinture, état d'origine) puis les 16 teintes vanilla.
 * NONE doit rester la PREMIÈRE valeur : c'est elle que prend l'état par défaut des blocs.
 */
public enum PaintColor implements StringRepresentable {
    NONE("none", null),
    WHITE("white", DyeColor.WHITE),
    ORANGE("orange", DyeColor.ORANGE),
    MAGENTA("magenta", DyeColor.MAGENTA),
    LIGHT_BLUE("light_blue", DyeColor.LIGHT_BLUE),
    YELLOW("yellow", DyeColor.YELLOW),
    LIME("lime", DyeColor.LIME),
    PINK("pink", DyeColor.PINK),
    GRAY("gray", DyeColor.GRAY),
    LIGHT_GRAY("light_gray", DyeColor.LIGHT_GRAY),
    CYAN("cyan", DyeColor.CYAN),
    PURPLE("purple", DyeColor.PURPLE),
    BLUE("blue", DyeColor.BLUE),
    BROWN("brown", DyeColor.BROWN),
    GREEN("green", DyeColor.GREEN),
    RED("red", DyeColor.RED),
    BLACK("black", DyeColor.BLACK);

    /** Propriété de NOS vitres seulement (vitre peinte de Painter et vitres en formes). L'armure de SpaceCraft, elle, est peinte
     *  par une marque du socle (canal PEINTURE = ordinal) : aucun bloc de SpaceCraft ne reçoit de propriété. */
    public static final EnumProperty<PaintColor> PROPERTY = EnumProperty.create("paint", PaintColor.class);

    private static final PaintColor[] VALUES = values();

    private final String id;
    private final int argb;

    PaintColor(String id, DyeColor dye) {
        this.id = id;
        this.argb = dye == null ? 0xFFFFFFFF : 0xFF000000 | (dye.getTextureDiffuseColor() & 0xFFFFFF);
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    /** Couleur ARGB multipliée par la texture (blanc = pas de changement). */
    public int argb() {
        return argb;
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
