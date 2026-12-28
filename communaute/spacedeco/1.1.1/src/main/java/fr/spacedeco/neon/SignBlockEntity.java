package fr.spacedeco.neon;

import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraft.logic.config.CopyableSettings;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Le texte d'une enseigne. Rien à chaque tick : il n'est envoyé aux joueurs que quand il change ou quand ils arrivent. */
public final class SignBlockEntity extends SEBlockEntity implements Configurable {
	public static final int FIELD_TEXT = ConfigSchema.FIRST_BLOCK_FIELD, FIELD_STYLE = FIELD_TEXT + 1;
	/** Où est l'enseigne, pour que l'écran retrouve sa peinture. */
	public static final String SHIP = "ship", AT = "at";
	private static final List<String> STYLES = List.of("gui.spacedeco.sign.style.future", "gui.spacedeco.sign.style.script", "gui.spacedeco.sign.style.frame");
	private static final ConfigSchema SCHEMA_2 = schema(NeonShape.SIGN_2), SCHEMA_3 = schema(NeonShape.SIGN_3);
	private static final CopyableSettings COPYABLE = new CopyableSettings(List.of(FIELD_TEXT, FIELD_STYLE), List.of());

	/** Lu aussi par les fils qui dessinent le monde. */
	private volatile SignWords words = SignWords.NEW;

	public SignBlockEntity(BlockPos pos, BlockState state) {
		super(NeonBlocks.SIGN_ENTITY, pos, state);
	}

	private static ConfigSchema schema(NeonShape shape) {
		return ConfigSchema.of(ConfigField.text(FIELD_TEXT, "gui.spacedeco.sign.text", SignWords.longest(shape)),
			ConfigField.choice(FIELD_STYLE, "gui.spacedeco.sign.style", STYLES));
	}

	public SignWords words() {
		return words;
	}

	/** Change le texte ou le style, et prévient ceux qui voient l'enseigne. Faux si rien ne change. */
	public boolean write(SignWords wanted) {
		if (wanted.equals(words)) {
			return false;
		}
		words = wanted;
		setChanged();
		if (isHosted()) {
			tellShip();
		} else if (level != null && !level.isClientSide()) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
		return true;
	}

	/** À bord, le jeu ne montre que la forme des blocs : le texte part à part. */
	private void tellShip() {
		GridContext context = gridContext();
		Entity ship = context == null ? null : context.ship().orElse(null);
		if (ship != null) {
			SignTexts.tell(ship, this);
		}
	}

	/** Une enseigne arrive sur un vaisseau qu'on voit déjà. Même vide, on le dit : elle a pu prendre la place d'une autre. */
	@Override
	public void attachToHost(GridContext host) {
		super.attachToHost(host);
		tellShip();
	}

	// ---------------------------------------------------------------- réglages

	@Override
	public ConfigSchema schema() {
		return getBlockState().getBlock() instanceof SignBlock sign && sign.shape() == NeonShape.SIGN_2 ? SCHEMA_2 : SCHEMA_3;
	}

	@Override
	public boolean configure(ServerPlayer player, int field, ConfigValue value) {
		return switch (value) {
			case ConfigValue.Text text when field == FIELD_TEXT -> write(new SignWords(text.value(), words.style()));
			case ConfigValue.Num number when field == FIELD_STYLE -> write(new SignWords(words.text(), SignStyle.of((int) number.value())));
			default -> false;
		};
	}

	@Override
	public @Nullable ConfigValue configValue(int field) {
		return field == FIELD_TEXT ? new ConfigValue.Text(words.text()) : field == FIELD_STYLE ? new ConfigValue.Num(words.style().ordinal()) : null;
	}

	@Override
	public CompoundTag screenState() {
		CompoundTag state = new CompoundTag();
		GridContext context = gridContext();
		Entity ship = context == null ? null : context.ship().orElse(null);
		state.putInt(SHIP, ship == null ? -1 : ship.getId());
		state.putLong(AT, gridPos().asLong());
		return state;
	}

	@Override
	public MenuProvider ownScreen() {
		return SignMenu.provider(this);
	}

	@Override
	public CopyableSettings copyable() {
		return COPYABLE;
	}

	// ---------------------------------------------------------------- sauvegarde et envoi

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		SignWords before = words;
		words = new SignWords(input.getStringOr("text", ""), SignStyle.of(input.getIntOr("style", 0)));
		if (level != null && level.isClientSide() && !words.equals(before)) {
			for (BlockPos cell : FootprintBlock.cells(getBlockState(), worldPosition)) {
				level.sendBlockUpdated(cell, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
			}
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!words.text().isEmpty()) {
			output.putString("text", words.text());
		}
		if (words.style().ordinal() != 0) {
			output.putInt("style", words.style().ordinal());
		}
	}

	/** Seulement le texte : le nom du bloc, ses groupes et son poseur restent sur le serveur. */
	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		tag.putString("text", words.text());
		tag.putInt("style", words.style().ordinal());
		return tag;
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** Ce que le dessin du monde a le droit de lire, copié avant de partir sur un autre fil. */
	@Override
	public Object getRenderData() {
		return words;
	}
}
