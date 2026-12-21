package fr.scaddons.creatif;

import com.spacecraft.blueprint.BlueprintAccess;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.blueprint.BlueprintRef;
import com.spacecraft.ship.math.AxisRotation;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.network.payload.BlueprintContentsPayload;
import com.spacecraft.network.payload.ProjectionPayload;
import com.spacecraft.ship.assembly.ShipDisassembler;
import com.spacecraft.ship.assembly.ShipOperationResult;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Blueprint créatif (0.2.0) : clic droit = pose instantanée des blocs du plan, NON assemblés (impression par
 * BlueprintPrinter puis désassemblage immédiat), Maj + clic droit = +90°, aperçu = hologramme du Projecteur.
 */
final class PlanCreatif {
    private PlanCreatif() {}

    static final double RANGE = 48.0;

    static boolean isWrittenPlan(ItemStack s) {
        return Creatif.is(s) && BlueprintItem.ref(s) != null;
    }

    static int extraRot(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? 0 : d.copyTag().getIntOr("sc_rot", 0) & 3;
    }

    static void rotate(ServerPlayer p, ItemStack s) {
        int r = (extraRot(s) + 1) & 3;
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt("sc_rot", r));
        p.sendOverlayMessage(Component.literal("Blueprint créatif : rotation +" + (r * 90) + "°").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** Rotation finale : regard du joueur (nord = 0) + rotation choisie à la main. */
    static AxisRotation rotation(ServerPlayer p, ItemStack s) {
        int facing = switch (p.getDirection()) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        Rotation[] order = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};
        return BlueprintPrinter.yaw(order[(facing + extraRot(s)) & 3]);
    }

    static BlockHitResult target(ServerPlayer p) {
        HitResult hit = p.pick(RANGE, 1.0F, false);
        return hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK ? b : null;
    }

    /** Coin minimum du vaisseau selon la face visée : dessus = posé sur le bloc, côté = collé contre, dessous = pendu. */
    static BlockPos min(BlockHitResult hit, Vec3i size) {
        BlockPos at = hit.getBlockPos();
        Direction face = hit.getDirection();
        return switch (face) {
            case UP -> BlueprintPrinter.minAbove(at, size);
            case DOWN -> new BlockPos(at.getX() - (size.getX() - 1) / 2, at.getY() - size.getY(), at.getZ() - (size.getZ() - 1) / 2);
            default -> BlueprintPrinter.minInFront(at, face, size, 0);
        };
    }

    /** Clic droit (sur un bloc ou en l'air) avec un Blueprint créatif écrit, côté serveur. */
    static InteractionResult use(ServerPlayer p, ItemStack s) {
        if (!Creatif.allowed(p)) {
            p.sendOverlayMessage(Creatif.refusal());
            return InteractionResult.FAIL;
        }
        if (p.isShiftKeyDown()) {
            rotate(p, s);
            return InteractionResult.SUCCESS_SERVER;
        }
        if (p.getCooldowns().isOnCooldown(s)) return InteractionResult.FAIL;
        BlueprintRef ref = BlueprintItem.ref(s);
        BlockHitResult hit = target(p);
        if (hit == null) {
            // 0.2.1 : clic droit dans le vide = bibliothèque des plans (Ctrl n'ouvre plus rien)
            if (ServerPlayNetworking.canSend(p, fr.scaddons.creatif.plans.PlansPayloads.Ouvrir.TYPE)) {
                ServerPlayNetworking.send(p, new fr.scaddons.creatif.plans.PlansPayloads.Ouvrir());
                return InteractionResult.SUCCESS_SERVER;
            }
            p.sendOverlayMessage(Component.literal("Blueprint créatif : vise un bloc (" + (int) RANGE + " blocs max)").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        BlueprintAccess.Resolution res = BlueprintAccess.resolve(p, true, ref);
        if (!(res instanceof BlueprintAccess.Resolution.Found f)) {
            String why = switch (res) {
                case BlueprintAccess.Resolution.Protected x -> "plan protégé";
                case BlueprintAccess.Resolution.Hidden h -> "plan caché (" + h.why() + ")";
                case BlueprintAccess.Resolution.Unreadable u -> "fichier illisible : " + u.fileName();
                default -> "plan introuvable sur ce monde/serveur (recharge-le : /blueprint load)";
            };
            p.sendSystemMessage(Component.literal("Blueprint créatif : " + why).withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        BlueprintData data = f.data();
        PLANS.put(ref.id(), data);
        AxisRotation rot = rotation(p, s);
        BlockPos min = min(hit, BlueprintPrinter.rotatedSize(data.bounds(), rot));
        var placement = new BlueprintPrinter.Placement(min, rot);
        var req = new BlueprintPrinter.Request(p.getUUID(), p.getScoreboardName(), p, f.origin(), true);
        // 1) impression par l'API officielle (blocs, orientations, données des blocs, têtes de joints)
        var out = BlueprintPrinter.print((ServerLevel) p.level(), data, placement, req);
        p.getCooldowns().addCooldown(s, 10);
        if (!(out instanceof BlueprintPrinter.Result.Printed pr)) {
            p.sendSystemMessage(Component.literal("Blueprint créatif refusé : ").withStyle(ChatFormatting.RED)
                .append(((BlueprintPrinter.Result.Refused) out).message()));
            return InteractionResult.FAIL;
        }
        // 2) désassemblage immédiat : les blocs restent posés dans le monde, NON assemblés (le joueur fera le Convertisseur)
        ShipOperationResult dis = ShipDisassembler.disassemble(pr.ship(), p);
        if (!dis.success()) {
            p.sendSystemMessage(Component.literal("Blueprint créatif : imprimé mais resté en vaisseau (id " + pr.ship().getId() + ") : ")
                .withStyle(ChatFormatting.GOLD).append(dis.message()));
            return InteractionResult.SUCCESS_SERVER;
        }
        p.sendOverlayMessage(Component.literal("« " + data.name() + " » posé (" + data.blockCount() + " blocs, non assemblé)")
            .withStyle(ChatFormatting.LIGHT_PURPLE));
        return InteractionResult.SUCCESS_SERVER;
    }

    // ---- Aperçu = hologramme du Projecteur de SpaceCraft ----
    // Le client de SpaceCraft dessine une projection « monde » (shipId -1) à partir de deux paquets du mod :
    // BlueprintContentsPayload (le contenu du plan) puis ProjectionPayload (où et dans quel sens). On les envoie
    // nous-mêmes au seul joueur qui tient le plan : même rendu que le Projecteur, aucun code client à écrire.

    /** Clé de projection propre à l'addon (aucun vrai projecteur ne peut être là). */
    private static final BlockPos KEY = new BlockPos(30_000_000, -2000, 30_000_000);
    /** Plans déjà lus (pas de lecture disque à chaque tick). */
    private static final Map<UUID, BlueprintData> PLANS = new HashMap<>();
    private static final Set<UUID> MISSING = new HashSet<>();
    /** Ce qui est affiché chez chaque joueur. */
    private record Shown(UUID plan, Identifier dim, BlockPos origin, int rot) {}
    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 2 != 0) return;
        if (server.getTickCount() % 100 == 0) MISSING.clear();
        long now = server.getTickCount();
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            online.add(p.getUUID());
            Shown want = wanted(p);
            Shown had = SHOWN.get(p.getUUID());
            if (java.util.Objects.equals(want, had)) continue;
            if (want == null) {
                hide(p, had, now);
                continue;
            }
            if (had == null || !had.plan().equals(want.plan())) {
                ServerPlayNetworking.send(p, new BlueprintContentsPayload(PLANS.get(want.plan())));
            }
            ServerPlayNetworking.send(p, new ProjectionPayload(ProjectionPayload.WORLD, KEY, want.dim(), false,
                want.plan(), want.origin(), want.rot(), BlockPos.ZERO, now));
            SHOWN.put(p.getUUID(), want);
        }
        SHOWN.keySet().retainAll(online);
    }

    private static void hide(ServerPlayer p, Shown had, long now) {
        SHOWN.remove(p.getUUID());
        if (had != null) ServerPlayNetworking.send(p, ProjectionPayload.removal(ProjectionPayload.WORLD, KEY, had.dim(), now));
    }

    /** Projection voulue pour ce joueur, ou null (pas de Blueprint créatif en main, rien de visé). */
    private static Shown wanted(ServerPlayer p) {
        ItemStack s = p.getMainHandItem();
        if (!isWrittenPlan(s) || !Creatif.allowed(p) || p.getCooldowns().isOnCooldown(s)) return null;
        BlueprintRef ref = BlueprintItem.ref(s);
        BlueprintData data = PLANS.get(ref.id());
        if (data == null) {
            if (MISSING.contains(ref.id())) return null;
            if (BlueprintAccess.resolve(p, true, ref) instanceof BlueprintAccess.Resolution.Found f) {
                data = f.data();
                PLANS.put(ref.id(), data);
            } else {
                MISSING.add(ref.id());
                return null;
            }
        }
        BlockHitResult hit = target(p);
        if (hit == null) return null;
        AxisRotation rot = rotation(p, s);
        BoundingBox rotated = new BlueprintTransform(BlockPos.ZERO, rot, BlockPos.ZERO).toGrid(data.bounds());
        BlockPos min = min(hit, new Vec3i(rotated.getXSpan(), rotated.getYSpan(), rotated.getZSpan()));
        // même calcul que BlueprintPrinter.toWorld : monde = min + R·cellule - min(R·boîte)
        BlockPos origin = min.offset(-rotated.minX(), -rotated.minY(), -rotated.minZ());
        return new Shown(ref.id(), p.level().dimension().identifier(), origin, rot.index());
    }

    /** /reload ou plan rechargé : relire les plans au prochain aperçu. */
    static void forget() {
        PLANS.clear();
        MISSING.clear();
    }
}
