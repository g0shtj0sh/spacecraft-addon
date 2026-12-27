package fr.scaddons.utilities;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.menu.SEMenu;
import com.spacecraft.access.AccessRules;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Le menu d'un de nos modules : le serveur envoie ce qu'il y a à lire, le joueur envoie des gestes, le serveur revérifie tout. */
public final class ModuleMenu extends SEMenu {
    public enum Sorte { CAMOUFLAGE, BOUCLIER, CHAMP, STOCKAGE, ASPIRATEUR, SONO, JUKEBOX }
    private static final Map<Sorte, MenuType<ModuleMenu>> TYPES = new EnumMap<>(Sorte.class);
    /** Coin des 36 cases « Sur moi » du stockage, 4 par rangée. */
    public static final int MOI_X = 253, MOI_Y = 37;
    public final Sorte sorte; private final ModuleEntite module; private final Player joueur; private int attente; private CompoundTag dites; private int vues;
    /** Chez le joueur : dernières nouvelles reçues, null au début. */
    public CompoundTag infos; public Contenu contenu;

    ModuleMenu(Sorte s, int id, Inventory inv, ModuleEntite m) {
        super(TYPES.get(s), id, inv, m); sorte = s; module = m; joueur = inv.player;
        if (s == Sorte.STOCKAGE) for (int i = 0; i < 36; i++) addSlot(new Slot(inv, (i + 9) % 36, MOI_X + 18 * (i % 4), MOI_Y + 18 * (i / 4)));
    }
    static MenuType<ModuleMenu> type(Sorte s) { return TYPES.get(s); }
    public static MenuType<ModuleMenu> typeDe(Sorte s) { return type(s); }

    @Override public ItemStack quickMoveStack(Player j, int n) { if (module instanceof StockageEntite s && n >= 0 && n < slots.size() && permis(j)) s.deposer(j, slots.get(n).getContainerSlot()); return ItemStack.EMPTY; }
    private boolean permis(Player j) { var c = module == null ? null : module.gridContext(); return c != null && stillValid(j) && (module.ouvert() || AccessRules.mayAccess(j, c, module)); }
    void texte(ServerPlayer j, JukeboxEnvois.Texte t) { if (module instanceof JukeboxEntite e && permis(j)) { e.texte(j, t); attente = 0; } }

    @Override public void broadcastChanges() {
        super.broadcastChanges(); if (module == null || !(joueur instanceof ServerPlayer j) || --attente > 0) return; attente = 5; if (!permis(j)) return;
        CompoundTag t = new CompoundTag(); module.infos(t, j); if (!t.equals(dites) && ServerPlayNetworking.canSend(j, Infos.TYPE)) { dites = t; ServerPlayNetworking.send(j, new Infos(containerId, t)); }
        if (module instanceof StockageEntite s && ServerPlayNetworking.canSend(j, Contenu.TYPE)) { Contenu c = s.releve(containerId, j); int h = c.empreinte(); if (h != vues) { vues = h; ServerPlayNetworking.send(j, c); } }
    }

    public record Infos(int menu, CompoundTag t) implements CustomPacketPayload {
        public static final Type<Infos> TYPE = new Type<>(Utilities.id("infos"));
        static final StreamCodec<RegistryFriendlyByteBuf, Infos> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.menu); b.writeNbt(p.t); }, b -> new Infos(b.readVarInt(), b.readNbt()));
        @Override public Type<Infos> type() { return TYPE; }
    }
    /** Ce que ce joueur peut prendre (500 sortes au plus), et la place : cases prises sur cases. */
    public record Contenu(int menu, int conteneurs, int prises, int cases, List<StockageEntite.Ligne> lignes) implements CustomPacketPayload {
        public static final int MAX = 500; public static final Type<Contenu> TYPE = new Type<>(Utilities.id("contenu"));
        static final StreamCodec<RegistryFriendlyByteBuf, Contenu> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.menu); b.writeVarInt(p.conteneurs); b.writeVarInt(p.prises); b.writeVarInt(p.cases); b.writeVarInt(p.lignes.size()); for (var l : p.lignes) { ItemStack.STREAM_CODEC.encode(b, l.modele()); b.writeVarLong(l.nombre()); } },
            b -> { int m = b.readVarInt(), c = b.readVarInt(), p = b.readVarInt(), n = b.readVarInt(), k = Math.clamp(b.readVarInt(), 0, MAX); List<StockageEntite.Ligne> l = new ArrayList<>(k); for (int i = 0; i < k; i++) l.add(new StockageEntite.Ligne(ItemStack.STREAM_CODEC.decode(b), b.readVarLong())); return new Contenu(m, c, p, n, l); });
        @Override public Type<Contenu> type() { return TYPE; }
        int empreinte() { int h = 31 * (31 * conteneurs + prises) + cases; for (var l : lignes) h = 31 * (31 * h + ItemStack.hashItemAndComponents(l.modele())) + Long.hashCode(l.nombre()); return h | 1; }
    }
    /** Un geste dans l'écran ouvert. */
    public record Geste(int menu, byte quoi, int a, ItemStack objet) implements CustomPacketPayload {
        public static final Type<Geste> TYPE = new Type<>(Utilities.id("geste"));
        static final StreamCodec<RegistryFriendlyByteBuf, Geste> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.menu); b.writeByte(p.quoi); b.writeVarInt(p.a); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.objet); }, b -> new Geste(b.readVarInt(), b.readByte(), b.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
        @Override public Type<Geste> type() { return TYPE; }
    }
    static void initialiser() {
        for (Sorte s : Sorte.values()) TYPES.put(s, Registry.register(BuiltInRegistries.MENU, Utilities.id(s.name().toLowerCase(Locale.ROOT)), new MenuType<>((id, inv) -> new ModuleMenu(s, id, inv, null), FeatureFlags.VANILLA_SET)));
        PayloadTypeRegistry.clientboundPlay().register(Infos.TYPE, Infos.CODEC); PayloadTypeRegistry.clientboundPlay().register(Contenu.TYPE, Contenu.CODEC); PayloadTypeRegistry.serverboundPlay().register(Geste.TYPE, Geste.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Geste.TYPE, (g, c) -> { ServerPlayer j = c.player(); if (j.containerMenu instanceof ModuleMenu m && m.containerId == g.menu() && m.module != null && m.permis(j)) { m.module.geste(j, g.quoi(), g.a(), g.objet(), m); m.attente = 0; } });
    }
}
