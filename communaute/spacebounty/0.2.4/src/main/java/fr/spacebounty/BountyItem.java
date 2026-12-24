package fr.spacebounty;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Le traqueur et la plaque : un clic droit ouvre le tableau des primes. */
final class BountyItem extends Item {
	BountyItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer) {
			SpaceBounty.OPENING.add(player.getUUID());
		}
		return InteractionResult.SUCCESS;
	}

	/** Le relevé change pendant qu'on tient le traqueur : la main ne doit pas se baisser à chaque fois. */
	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack before, ItemStack after) {
		return false;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		if (this == SpaceBounty.TRACKER) {
			Signal signal = stack.getOrDefault(SpaceBounty.SIGNAL, Signal.LOST);
			if (signal.radius() != 0) {
				lines.accept(Worlds.name(signal.world()).copy().withStyle(ChatFormatting.GOLD));
			}
			lines.accept(signal.radius() == 0 ? Component.translatable("gui.spacebounty.lost").withStyle(ChatFormatting.RED)
				: Component.translatable("gui.spacebounty.zone", signal.x(), signal.z(), signal.radius()).withStyle(ChatFormatting.GRAY));
		}
		lines.accept(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.DARK_GRAY));
	}
}
