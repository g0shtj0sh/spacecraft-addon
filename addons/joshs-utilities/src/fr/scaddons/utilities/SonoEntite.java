package fr.scaddons.utilities;
import com.spacecraft.access.AccessRules;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

/** Station de la Sono : le micro (jamais un objet), les réglages et les sons ; fait parler tous les haut-parleurs de sa grille. */
public class SonoEntite extends ModuleEntite {
    public static final int PORTEE_MIN = 50, EFFETS = 3; private static final double LAISSE = 8;
    /** Sirène, klaxon, alarme : durée en ticks (outils/sons.py). */
    public static final int[] DUREES = {100, 36, 72};
    private int portee = 300, effet = 2, sansCourant; private Sono.Emission emission; private long finSon, prochainSon; private List<HautParleurEntite> tous = List.of(); private long lus = -100;
    public SonoEntite(BlockPos p, BlockState s) { super(Utilities.T_SONO, p, s); }
    @Override protected boolean permis() { return Reglages.r.sono; }
    @Override protected ModuleMenu.Sorte sorte() { return ModuleMenu.Sorte.SONO; }
    public int portee() { return Math.min(portee, Math.max(PORTEE_MIN, Reglages.r.sonoPorteeMax)); }
    public ServerPlayer porteur() { return emission == null ? null : emission.porteur; }

    /** Haut-parleurs de la grille, dans un ordre qui ne bouge pas. */
    private List<HautParleurEntite> tous(GridContext c) {
        long t = c.level().getGameTime(); if (t - lus < 10 && t >= lus) return tous; lus = t; List<HautParleurEntite> l = new ArrayList<>(); for (SEBlockEntity b : c.grid().blockEntities()) if (b instanceof HautParleurEntite h && !h.isRemoved()) l.add(h);
        l.sort(Comparator.comparing(SEBlockEntity::gridPos)); return tous = l;
    }
    private List<HautParleurEntite> prets(GridContext c) { return tous(c).stream().filter(HautParleurEntite::pret).toList(); }

    /** Clic sur le micro ; le droit d'accès est déjà vérifié. */
    void micro(ServerPlayer j) {
        GridContext c = gridContext(); if (c == null) return; if (emission != null) { if (emission.porteur == j) raccrocher("sono.raccroche"); else dire(j, Component.translatable("gui.joshs_utilities.sono.pris", emission.porteur.getName())); return; }
        if (!marche(c)) { dire(j, mot(panne() == 0 ? "panne.4" : "panne." + panne())); return; } if (!Sono.vocal) { dire(j, mot("sono.sans_vocal")); return; }
        Sono.Emission avant = Sono.EMISSIONS.get(j.getUUID()); if (avant != null) avant.close(); emission = new Sono.Emission(j, j.getUUID(), (ServerLevel) c.level()); Sono.EMISSIONS.put(j.getUUID(), emission); sansCourant = 0;
        dire(j, mot(prets(c).isEmpty() ? "sono.aucun_pret" : "sono.pris_toi")); montrer(c, true);
    }
    private static Component mot(String cle) { return Component.translatable("gui." + Utilities.ID + "." + cle); }
    private static void dire(ServerPlayer j, Component m) { if (!j.isRemoved()) j.sendOverlayMessage(m); }
    private void raccrocher(String pourquoi) { if (emission == null) return; Sono.Emission e = emission; emission = null; e.close(); dire(e.porteur, mot(pourquoi)); GridContext c = gridContext(); if (c != null && c.level() instanceof ServerLevel) montrer(c, false, e.porteur); }
    private void montrer(GridContext c, boolean tient) { montrer(c, tient, emission.porteur); }
    /** Redit chaque seconde : le joueur qui arrive le voit aussi, et un micro oublié s'efface tout seul. */
    private void montrer(GridContext c, boolean tient, ServerPlayer porteur) { Envois.Micro m = new Envois.Micro(porteur.getId(), tient); for (ServerPlayer p : ((ServerLevel) c.level()).players()) if (p.distanceToSqr(porteur) < 160 * 160 && ServerPlayNetworking.canSend(p, Envois.Micro.TYPE)) ServerPlayNetworking.send(p, m); }

    @Override protected void travailler(GridContext c) {
        long t = c.level().getGameTime(); boolean son = t < finSon; demande = Reglages.r.sonoMw; if (emission == null && !son) return;
        List<HautParleurEntite> l = prets(c); demande += l.size() * portee() * Reglages.r.sonoMwParBloc; if (emission != null) tenir(c, l, t);
        if (son && marche(c) || emission != null && Sono.Emission.depuis(emission.voix, .5)) l.forEach(h -> h.diffuser(t));
    }
    private void tenir(GridContext c, List<HautParleurEntite> l, long t) {
        ServerPlayer j = emission.porteur; Vec3 ici = c.toWorld(Vec3.atCenterOf(gridPos())); sansCourant = marche(c) ? 0 : sansCourant + 1;
        if (emission.fermee() || Sono.EMISSIONS.get(j.getUUID()) != emission) { raccrocher("sono.raccroche"); return; }
        if (j.isRemoved() || !j.isAlive() || j.isSpectator() || j.level() != c.level() || j.getEyePosition().distanceToSqr(ici) > LAISSE * LAISSE) { raccrocher("sono.loin"); return; }
        if (sansCourant > 20) { raccrocher("panne.4"); return; } if (!AccessRules.mayAccess(j, c, this)) { raccrocher("sono.raccroche"); return; }
        emission.photo = sansCourant > 0 || l.isEmpty() ? null : new Sono.Photo(j.getEyePosition(), l.stream().map(h -> new Sono.Pavillon(h.id, h.bouche(c))).toList(), portee(), effet);
        if (t % 20 == 0) { montrer(c, true); if (Sono.Emission.depuis(emission.groupe, 1.5)) dire(j, mot("sono.groupe")); }
    }
    @Override protected void arreter(GridContext c) { finSon = 0; raccrocher("sono.raccroche"); }
    @Override public void setRemoved() { raccrocher("sono.raccroche"); super.setRemoved(); }
    @Override protected int aspect(GridContext c) { return emission != null ? 1 : marche(c) ? 0 : 2; }

    @Override protected void infos(CompoundTag t, ServerPlayer j) {
        GridContext c = gridContext(); if (c == null) return; long g = j.level().getGameTime(); List<HautParleurEntite> l = tous(c); t.putInt("panne", panne()); t.putBoolean("vocal", Sono.vocal); t.putInt("portee", portee()); t.putInt("max", Math.max(PORTEE_MIN, Reglages.r.sonoPorteeMax)); t.putInt("effet", effet);
        // Énergie : ce qu'il faut quand la Sono parle, pour régler la portée en connaissance de cause.
        t.putInt("kw", (int) Math.round(1000 * (Reglages.r.sonoMw + l.stream().filter(HautParleurEntite::pret).count() * portee() * Reglages.r.sonoMwParBloc))); t.putInt("attend", (int) Math.max(0, (prochainSon - g + 19) / 20));
        if (emission != null) { t.putString("porteur", emission.porteur.getGameProfile().name()); t.putBoolean("groupe", Sono.Emission.depuis(emission.groupe, 1.5)); t.putInt("force", Sono.Emission.depuis(emission.voix, .3) ? 5 + Math.round(emission.force * 95) : 0); } if (g < finSon) t.putBoolean("son", true);
        int k = 0; for (HautParleurEntite h : l) { if (k >= 32) break; t.putString("n" + k, h.customName()); t.putInt("e" + k++, !h.isFunctional() ? 3 : !h.isEnabled() ? 0 : h.diffuse(g) ? 2 : 1); } t.putInt("n", k);
    }
    /** 0 : portée ; 1 : effet de voix ; 2 : son ; 3 : couper ou rallumer un haut-parleur. */
    @Override protected void geste(ServerPlayer j, int quoi, int a, ItemStack o, ModuleMenu m) {
        GridContext c = gridContext(); if (c == null) return;
        switch (quoi) {
            case 0 -> { portee = Math.clamp(a, PORTEE_MIN, Math.max(PORTEE_MIN, Reglages.r.sonoPorteeMax)); setChanged(); }
            case 1 -> { effet = Math.clamp(a, 0, EFFETS - 1); setChanged(); }
            case 2 -> sonner(c, a);
            case 3 -> { List<HautParleurEntite> l = tous(c); if (a >= 0 && a < l.size() && AccessRules.mayAccess(j, c, l.get(a))) l.get(a).setEnabled(!l.get(a).isEnabled()); }
            default -> { }
        }
    }
    /** Joue un son à tous les haut-parleurs ; chacun l'entend du plus proche. Faux si c'est trop tôt ou impossible. */
    public boolean sonner(GridContext c, int quel) {
        long t = c.level().getGameTime(); if (quel < 0 || quel >= DUREES.length || t < prochainSon || !marche(c) || !(c.level() instanceof ServerLevel n)) return false; List<HautParleurEntite> l = prets(c); if (l.isEmpty()) return false;
        finSon = t + DUREES[quel]; prochainSon = finSon + 20L * Math.max(0, Reglages.r.sonoDelaiS); List<Sono.Pavillon> p = l.stream().map(h -> new Sono.Pavillon(h.id, h.bouche(c))).toList(); int v = c.ship().orElse(null) instanceof ShipEntity s ? s.getId() : -1;
        for (ServerPlayer j : n.players()) { int k = Sono.entendu(p, j.getEyePosition(), portee()); if (k >= 0 && ServerPlayNetworking.canSend(j, Envois.Sonne.TYPE)) ServerPlayNetworking.send(j, new Envois.Sonne(v, l.get(k).gridPos(), p.get(k).ou(), (byte) quel, portee())); } return true;
    }
    @Override protected void saveAdditional(ValueOutput o) { super.saveAdditional(o); o.putInt("portee", portee); o.putInt("effet", effet); }
    @Override protected void loadAdditional(ValueInput i) { super.loadAdditional(i); portee = Math.clamp(i.getIntOr("portee", 300), PORTEE_MIN, 2000); effet = Math.clamp(i.getIntOr("effet", 2), 0, EFFETS - 1); }
}
