package fr.scaddons.socle.plan;

import fr.scaddons.socle.Marques;
import fr.scaddons.socle.Socle;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Serveur -> client : les marques d'un plan affiché par un projecteur (envoyé JUSTE AVANT le contenu du plan de
 * SpaceCraft, que l'on ne modifie pas). Sert à colorer l'hologramme. Un client sans nos addons ne le reçoit pas.
 */
public record MarquesPlanPayload(UUID plan, Marques marques) implements CustomPacketPayload {
    public static final Type<MarquesPlanPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Socle.MOD_ID, "plan_marques"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MarquesPlanPayload> CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, MarquesPlanPayload::plan,
        Marques.STREAM_CODEC, MarquesPlanPayload::marques,
        MarquesPlanPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
