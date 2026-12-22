package fr.scaddons.socle.client;

import com.spacecraft.client.render.ship.ShipBlockAndTintGetter;
import com.spacecraft.ship.ShipClientExtension;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.Socle;
import fr.scaddons.socle.SocleMonde;
import fr.scaddons.socle.SocleVaisseau;
import fr.scaddons.socle.VaisseauPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;

/** Côté client : marques reçues (chunks par Fabric, vaisseaux par VaisseauPayload) et lecture pour le rendu. */
public final class SocleClient implements ClientModInitializer {
    /** id d'entité du vaisseau -> ses marques (gardées même si SpaceCraft remplace son stockage). */
    private static final Int2ObjectOpenHashMap<Marques> VAISSEAUX = new Int2ObjectOpenHashMap<>();

    /** Vues de rendu du monde reconnues (vanilla, Sodium) : les autres (autres mods…) n'ont pas de marques. */
    private static final Set<String> VUES_MONDE = Set.of(
        "net.minecraft.client.renderer.chunk.RenderSectionRegion",
        "net.caffeinemc.mods.sodium.client.world.LevelSlice");

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(VaisseauPayload.TYPE, (p, ctx) -> recu(p.entite(), p.marques()));
        ClientEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof ShipEntity ship) restaurer(ship);
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
            if (e instanceof ShipEntity) VAISSEAUX.remove(e.getId());
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> Hologramme.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> { VAISSEAUX.clear(); Hologramme.vider(); });
        // hologramme du projecteur : marques du plan, reçues juste avant son contenu
        ClientPlayNetworking.registerGlobalReceiver(fr.scaddons.socle.plan.MarquesPlanPayload.TYPE, (p, ctx) -> Hologramme.recu(p.plan(), p.marques()));
        Socle.CLIENT_RESTAURE = SocleClient::restaurer;
        // chunk : marques changées -> refaire le maillage des sections touchées
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> ((net.fabricmc.fabric.api.attachment.v1.AttachmentTarget) chunk).onAttachedSet(SocleMonde.TYPE)
            .register((ancien, nouveau) -> sectionsChangees(chunk, ancien, nouveau)));
    }

    private static void recu(int id, Marques m) {
        Marques old = VAISSEAUX.put(id, m);
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Entity e = level.getEntity(id);
        if (e instanceof ShipEntity ship) {
            Marques avant = SocleVaisseau.de(ship.getStorage());
            SocleVaisseau.poser(ship.getStorage(), m);
            redessiner(ship, avant, m);
        }
    }

    private static void restaurer(ShipEntity ship) {
        Marques m = VAISSEAUX.get(ship.getId());
        if (m != null) SocleVaisseau.poser(ship.getStorage(), m);
    }

    private static void redessiner(ShipEntity ship, Marques a, Marques b) {
        ShipClientExtension ext = ship.getClientExtension();
        if (ext == null) return;
        LongOpenHashSet changes = diff(a, b);
        for (long p : changes) ext.onBlockChanged(ship, BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
    }

    private static LongOpenHashSet diff(Marques a, Marques b) {
        LongOpenHashSet s = new LongOpenHashSet();
        if (a != null) a.forEach((p, v) -> {
            if (b == null || b.get(p) != v) s.add(p);
        });
        if (b != null) b.forEach((p, v) -> {
            if (a == null || a.get(p) != v) s.add(p);
        });
        return s;
    }

    private static void sectionsChangees(LevelChunk chunk, Marques a, Marques b) {
        Minecraft mc = Minecraft.getInstance();
        Runnable r = () -> {
            ClientLevel lv = mc.level;
            if (lv == null) return;
            LongOpenHashSet sections = new LongOpenHashSet();
            for (long p : diff(a, b)) {
                sections.add(SectionPos.asLong(SectionPos.blockToSectionCoord(BlockPos.getX(p)),
                    SectionPos.blockToSectionCoord(BlockPos.getY(p)), SectionPos.blockToSectionCoord(BlockPos.getZ(p))));
            }
            for (long s : sections) lv.setSectionDirtyWithNeighbors(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
        };
        if (mc.isSameThread()) r.run();
        else mc.execute(r);
    }

    /**
     * Marques du bloc rendu à cette position, pour une source de teinte ou un modèle :
     * vaisseau (vue de rendu de SpaceCraft), hologramme, aperçu d'un plan ou monde (vanilla / Sodium). 0 ailleurs.
     */
    public static int marques(BlockAndTintGetter getter, BlockPos pos) {
        if (getter == null || pos == null) return 0;
        if (getter instanceof ShipBlockAndTintGetter && getter instanceof PorteMarques p) return p.sca$marque(pos);
        if (getter instanceof VuePlan v) return v.marque(pos);
        if (getter instanceof ClientLevel || VUES_MONDE.contains(getter.getClass().getName())) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) return 0;
            LevelChunk c = level.getChunkSource().getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()), false);
            Marques m = SocleMonde.duChunk(c);
            return m == null ? 0 : m.get(pos.asLong());
        }
        return 0;
    }
}
