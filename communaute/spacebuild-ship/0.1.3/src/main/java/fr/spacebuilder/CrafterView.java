package fr.spacebuilder;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;

/** Serveur vers joueur : tout ce que montre l'écran du Crafteur. */
public record CrafterView(int containerId, int status, boolean running, String plan, int step, int steps, int blocksDone, int blocks,
	float progress, int secondsLeft, List<Line> lines) implements CustomPacketPayload {
	/** Un matériau : ce qu'il faut encore, et ce qu'il y a dans les conteneurs à côté. */
	public record Line(Item item, int needed, int available) {
		public boolean enough() {
			return available >= needed;
		}
	}

	public static final CrafterView EMPTY = new CrafterView(-1, 0, false, "", 0, 0, 0, 0, 0.0F, 0, List.of());
	public static final Type<CrafterView> TYPE = new Type<>(SpaceBuilder.id("crafter_view"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CrafterView> CODEC = StreamCodec.of(CrafterView::write, CrafterView::read);

	private static void write(RegistryFriendlyByteBuf buf, CrafterView view) {
		buf.writeVarInt(view.containerId);
		buf.writeVarInt(view.status);
		buf.writeBoolean(view.running);
		buf.writeUtf(view.plan, 256);
		buf.writeVarInt(view.step);
		buf.writeVarInt(view.steps);
		buf.writeVarInt(view.blocksDone);
		buf.writeVarInt(view.blocks);
		buf.writeFloat(view.progress);
		buf.writeVarInt(view.secondsLeft);
		buf.writeVarInt(view.lines.size());
		for (Line line : view.lines) {
			buf.writeVarInt(Item.getId(line.item));
			buf.writeVarInt(line.needed);
			buf.writeVarInt(line.available);
		}
	}

	private static CrafterView read(RegistryFriendlyByteBuf buf) {
		int containerId = buf.readVarInt();
		int status = buf.readVarInt();
		boolean running = buf.readBoolean();
		String plan = buf.readUtf(256);
		int step = buf.readVarInt();
		int steps = buf.readVarInt();
		int blocksDone = buf.readVarInt();
		int blocks = buf.readVarInt();
		float progress = buf.readFloat();
		int secondsLeft = buf.readVarInt();
		int count = Math.min(buf.readVarInt(), 512);
		List<Line> lines = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			lines.add(new Line(Item.byId(buf.readVarInt()), buf.readVarInt(), buf.readVarInt()));
		}
		return new CrafterView(containerId, status, running, plan, step, steps, blocksDone, blocks, progress, secondsLeft, lines);
	}

	@Override
	public Type<CrafterView> type() {
		return TYPE;
	}
}
