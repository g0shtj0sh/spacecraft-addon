package fr.spacecraftsuit.client;

import com.spacecraft.client.suit.ClientSuit;
import com.spacecraft.survival.SuitState;
import fr.spacecraftsuit.SetLookPayload;
import fr.spacecraftsuit.SpaceCraftSuit;
import fr.spacecraftsuit.SuitLook;
import fr.spacecraftsuit.SuitSlot;
import fr.spacecraftsuit.SuitStatus;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** Apparences connues du client, retouches en cours du joueur local, et position des visières. */
public final class ClientLooks {
	private static final float VISOR_SECONDS = 0.45F;
	private static final float NANO_SECONDS = 1.3F;
	private static final int SEND_DELAY = 5;
	private static final Map<UUID, Living> LIVING = new HashMap<>();
	private static final Living PREVIEW = new Living();

	/** Retouche pas encore confirmée par le serveur : affichée tout de suite, sans attendre l'aller-retour. */
	private static @Nullable SuitLook draft;
	private static int sendIn = -1;
	private static boolean previewing;
	private static SuitStatus previewStatus = SuitStatus.CALM;

	private ClientLooks() {
	}

	public static SuitLook own() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player == null ? SuitLook.DEFAULT : of(player);
	}

	private static SuitLook of(Player player) {
		if (draft != null && player == Minecraft.getInstance().player) {
			return draft;
		}
		SuitLook look = player.getAttached(SpaceCraftSuit.LOOK);
		return look != null ? look : SuitLook.DEFAULT;
	}

	/** Vrai tant que ce joueur n'a jamais composé de scaphandre. */
	public static boolean isNew() {
		LocalPlayer player = Minecraft.getInstance().player;
		return draft == null && player != null && player.getAttached(SpaceCraftSuit.LOOK) == null;
	}

	public static void edit(SuitLook look) {
		draft = look;
		sendIn = SEND_DELAY;
	}

	/** Faux si le serveur n'a pas l'addon : les choix ne seront ni sauvegardés ni vus par les autres. */
	public static boolean serverKnowsUs() {
		return ClientPlayNetworking.canSend(SetLookPayload.TYPE);
	}

	static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (minecraft.level != null) {
			VisorSounds.tick(minecraft.level);
		}
		if (player == null || draft == null) {
			return;
		}
		if (sendIn > 0) {
			sendIn--;
		} else if (sendIn == 0) {
			sendIn = -1;
			if (serverKnowsUs()) {
				ClientPlayNetworking.send(new SetLookPayload(draft));
			}
		} else if (draft.equals(player.getAttached(SpaceCraftSuit.LOOK))) {
			draft = null;
		}
	}

	static void reset() {
		draft = null;
		sendIn = -1;
		LIVING.clear();
		JetpackPose.reset();
	}

	/** Pendant l'aperçu du menu, le scaphandre se montre même désactivé, avec la visière et les flammes voulues par le menu. */
	public static void preview(boolean visorClosed, boolean flames, Runnable extraction) {
		previewing = true;
		previewStatus = new SuitStatus(visorClosed, SuitStatus.Oxygen.GOOD, flames, false, false);
		try {
			extraction.run();
		} finally {
			previewing = false;
		}
	}

	/** Ce que ce joueur doit montrer, ou null pour l'affichage normal de Minecraft. */
	public static SuitRender.@Nullable State renderState(Player player) {
		SuitLook look = of(player);
		if (previewing) {
			return PREVIEW.update(look, previewStatus);
		}
		if (!look.enabled()) {
			return null;
		}
		return LIVING.computeIfAbsent(player.getUUID(), id -> new Living()).update(look, status(player));
	}

	/** Vrai si le casque se replie façon nanotechnologie au lieu de relever une visière. */
	private static boolean foldsAway(SuitLook look) {
		return look.piece(SuitSlot.HELMET).choice() == SuitSlot.STAR_LORD;
	}

	static boolean foldsAway(Player player) {
		return foldsAway(of(player));
	}

	static boolean wearsSuit(Player player) {
		return of(player).enabled();
	}

	/** Pour soi, l'état vient de SpaceCraft sans délai ; pour les autres, du serveur. */
	static SuitStatus status(Player player) {
		if (player instanceof LocalPlayer local) {
			SuitState suit = ClientSuit.snapshot(local);
			boolean closed = ClientSuit.has(local, SuitState.HELMET_CLOSED);
			return SuitStatus.of(closed, suit.oxygenFraction(), suit.hasStatus(SuitState.ASPHYXIA),
				!closed && suit.hasStatus(SuitState.BREATHABLE), ClientSuit.engaged(),
				ClientSuit.jetpackUsable(local) && !local.onGround());
		}
		Byte bits = player.getAttached(SpaceCraftSuit.STATUS);
		return bits == null ? SuitStatus.CALM : SuitStatus.unpack(bits);
	}

	/** Fait glisser visière, buée et flammes vers leur état voulu, au rythme du temps réel. */
	private static final class Living {
		private float open = -1.0F;
		private float fog;
		private float thrust;
		private long last;

		SuitRender.State update(SuitLook look, SuitStatus status) {
			long now = System.nanoTime();
			float seconds = (now - last) / 1.0E9F;
			last = now;
			float target = status.helmetClosed() ? 0.0F : 1.0F;
			if (open < 0.0F) {
				open = target;
				seconds = 0.0F;
			}
			open = approach(open, target, seconds / (foldsAway(look) ? NANO_SECONDS : VISOR_SECONDS));
			fog = approach(fog, status.fogged() ? 1.0F : 0.0F, seconds / 3.0F);
			thrust = approach(thrust, status.thrusting() ? 1.0F : 0.0F, seconds / 0.15F);
			return new SuitRender.State(look, open * open * (3.0F - 2.0F * open), status.oxygen(), fog, thrust, SuitRender.CAPE_REST);
		}

		private static float approach(float from, float to, float step) {
			return from < to ? Math.min(to, from + step) : Math.max(to, from - step);
		}
	}
}
