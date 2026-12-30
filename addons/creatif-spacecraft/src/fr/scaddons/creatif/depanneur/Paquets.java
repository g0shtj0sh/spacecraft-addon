package fr.scaddons.creatif.depanneur;

import fr.scaddons.creatif.Creatif;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Paquets du Dépanneur. Le client ne fait que demander ; il ne reçoit que des textes et des dessins, jamais une action. */
public final class Paquets {
	private Paquets() {}

	public enum Action { VERIFIER, REVERIFIER, REPARER, ANNULER, FERMER }
	public enum Phase { EN_COURS, FINI }

	/** {@code grille} : numéro du vaisseau vu par le joueur, -1 pour le sol. {@code famille} : -1 = tout. {@code version} : rapport sur lequel il a cliqué. */
	public record Geste(Action action, int grille, BlockPos pos, int famille, int version, int panne, int remede) implements CustomPacketPayload {
		public static final Type<Geste> TYPE = typeDe("depanneur_geste");
		public static final StreamCodec<ByteBuf, Geste> CODEC = StreamCodec.of((b, g) -> {
			ByteBufCodecs.VAR_INT.encode(b, g.action.ordinal()); ByteBufCodecs.VAR_INT.encode(b, g.grille); BlockPos.STREAM_CODEC.encode(b, g.pos);
			ByteBufCodecs.VAR_INT.encode(b, g.famille); ByteBufCodecs.VAR_INT.encode(b, g.version); ByteBufCodecs.VAR_INT.encode(b, g.panne); ByteBufCodecs.VAR_INT.encode(b, g.remede);
		}, b -> new Geste(un(Action.values(), ByteBufCodecs.VAR_INT.decode(b)), ByteBufCodecs.VAR_INT.decode(b), BlockPos.STREAM_CODEC.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b)));
		@Override public Type<Geste> type() { return TYPE; }
	}

	public record VuePose(BlockPos pos, BlockState etat) {
		static final StreamCodec<ByteBuf, VuePose> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, VuePose::pos, ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), VuePose::etat, VuePose::new);
	}
	public record VueRemede(Component bouton, Component question, Optional<Component> suite, List<VuePose> poses, List<Ligne> code) {
		static final StreamCodec<RegistryFriendlyByteBuf, VueRemede> CODEC = StreamCodec.composite(TEXTE, VueRemede::bouton, TEXTE, VueRemede::question, PEUT_ETRE, VueRemede::suite,
			VuePose.CODEC.apply(ByteBufCodecs.list(Poseur.MAX)), VueRemede::poses, LIGNES, VueRemede::code, VueRemede::new);
	}
	public record VuePanne(Famille famille, Gravite gravite, String code, String sujet, int grille, BlockPos cible, Component titre, Component court, Component etiquette, Component cause,
		Optional<Component> geste, Optional<Component> detail, Optional<Component> titreRepare, Optional<Component> texteRepare, List<Forme> formes, List<Ligne> programme, List<VueRemede> remedes) {
		static final StreamCodec<RegistryFriendlyByteBuf, VuePanne> CODEC = StreamCodec.of((b, p) -> {
			b.writeVarInt(p.famille.ordinal()); b.writeVarInt(p.gravite.ordinal()); b.writeUtf(p.code); b.writeUtf(p.sujet); b.writeVarInt(p.grille); b.writeBlockPos(p.cible);
			TEXTE.encode(b, p.titre); TEXTE.encode(b, p.court); TEXTE.encode(b, p.etiquette); TEXTE.encode(b, p.cause);
			PEUT_ETRE.encode(b, p.geste); PEUT_ETRE.encode(b, p.detail); PEUT_ETRE.encode(b, p.titreRepare); PEUT_ETRE.encode(b, p.texteRepare);
			FORMES.encode(b, p.formes); LIGNES.encode(b, p.programme); REMEDES.encode(b, p.remedes);
		}, b -> new VuePanne(un(Famille.values(), b.readVarInt()), un(Gravite.values(), b.readVarInt()), b.readUtf(), b.readUtf(), b.readVarInt(), b.readBlockPos(), TEXTE.decode(b), TEXTE.decode(b), TEXTE.decode(b), TEXTE.decode(b),
			PEUT_ETRE.decode(b), PEUT_ETRE.decode(b), PEUT_ETRE.decode(b), PEUT_ETRE.decode(b), FORMES.decode(b), LIGNES.decode(b), REMEDES.decode(b)));
		public String cle() { return grille + "|" + code + "|" + sujet; }
	}
	public record NonControlee(int famille, Component raison) {
		static final StreamCodec<RegistryFriendlyByteBuf, NonControlee> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, NonControlee::famille, TEXTE, NonControlee::raison, NonControlee::new);
	}

	/** {@code grille}, {@code pos} : ce qui est vérifié. {@code famille} : -1 = tout. {@code avance} : 0 à 100. {@code annulables} : réparations encore annulables. */
	/** Une ligne de « Décollage » : numéro de la panne dans la liste, et si elle empêche de partir. */
	public record LigneVol(int panne, boolean bloque) {
		static final StreamCodec<ByteBuf, LigneVol> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, LigneVol::panne, ByteBufCodecs.BOOL, LigneVol::bloque, LigneVol::new);
	}
	public record ChiffreVol(Component nom, Component valeur, int ton) {
		static final StreamCodec<RegistryFriendlyByteBuf, ChiffreVol> CODEC = StreamCodec.composite(TEXTE, ChiffreVol::nom, TEXTE, ChiffreVol::valeur, ByteBufCodecs.VAR_INT, ChiffreVol::ton, ChiffreVol::new);
	}
	/** Réponse de « Décollage ». {@code assembler} : numéro de la panne « pas assemblé », -1 sinon. */
	public record VueVol(Decollage.Verdict verdict, List<LigneVol> lignes, List<Decollage.Etat> points, List<ChiffreVol> chiffres, List<Component> nonVus, int assembler) {
		static final StreamCodec<RegistryFriendlyByteBuf, VueVol> CODEC = StreamCodec.composite(enumere(Decollage.Verdict.values()), VueVol::verdict, LigneVol.CODEC.apply(ByteBufCodecs.list(Rapport.MAX)), VueVol::lignes,
			enumere(Decollage.Etat.values()).apply(ByteBufCodecs.list(16)), VueVol::points, ChiffreVol.CODEC.apply(ByteBufCodecs.list(8)), VueVol::chiffres, TEXTE.apply(ByteBufCodecs.list(4)), VueVol::nonVus, ByteBufCodecs.VAR_INT.map(i -> i - 1, i -> i + 1), VueVol::assembler, VueVol::new);
	}
	/** Famille demandée ou répondue : tout vérifier, ou tout vérifier pour partir. */
	public static final int TOUT = -1, DECOLLAGE = -2;

	/** {@code famille} : numéro, {@link #TOUT} ou {@link #DECOLLAGE} ; {@code vol} n'existe que dans ce dernier cas, une fois fini. */
	public record Etat(Phase phase, int version, int grille, BlockPos pos, int famille, int avance, int annulables, List<VuePanne> pannes, int coupees, List<Integer> controlees, List<NonControlee> nonControlees, List<Component> chiffres, Optional<VueVol> vol) implements CustomPacketPayload {
		public static final Type<Etat> TYPE = typeDe("depanneur_etat");
		public static final StreamCodec<RegistryFriendlyByteBuf, Etat> CODEC = StreamCodec.of((b, e) -> {
			b.writeVarInt(e.phase.ordinal()); b.writeVarInt(e.version); b.writeVarInt(e.grille); b.writeBlockPos(e.pos); b.writeVarInt(e.famille); b.writeVarInt(e.avance); b.writeVarInt(e.annulables);
			PANNES.encode(b, e.pannes); b.writeVarInt(e.coupees); ENTIERS.encode(b, e.controlees); NON.encode(b, e.nonControlees); TEXTES.encode(b, e.chiffres); VOL.encode(b, e.vol);
		}, b -> new Etat(un(Phase.values(), b.readVarInt()), b.readVarInt(), b.readVarInt(), b.readBlockPos(), b.readVarInt(), b.readVarInt(), b.readVarInt(), PANNES.decode(b), b.readVarInt(), ENTIERS.decode(b), NON.decode(b), TEXTES.decode(b), VOL.decode(b)));
		@Override public Type<Etat> type() { return TYPE; }
	}

	/** Réponse à un geste. {@code cle} : panne réparée, vide sinon. {@code refus} : pourquoi rien n'a été fait. */
	/** {@code annulable} : la réparation qui vient d'être faite peut être annulée. */
	public record Reponse(Action action, String cle, Optional<Component> refus, int annulables, boolean annulable) implements CustomPacketPayload {
		public static final Type<Reponse> TYPE = typeDe("depanneur_reponse");
		public static final StreamCodec<RegistryFriendlyByteBuf, Reponse> CODEC = StreamCodec.of((b, r) -> { b.writeVarInt(r.action.ordinal()); b.writeUtf(r.cle); PEUT_ETRE.encode(b, r.refus); b.writeVarInt(r.annulables); b.writeBoolean(r.annulable); },
			b -> new Reponse(un(Action.values(), b.readVarInt()), b.readUtf(), PEUT_ETRE.decode(b), b.readVarInt(), b.readBoolean()));
		@Override public Type<Reponse> type() { return TYPE; }
	}

	private static final StreamCodec<RegistryFriendlyByteBuf, Component> TEXTE = ComponentSerialization.TRUSTED_STREAM_CODEC;
	private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Component>> PEUT_ETRE = ByteBufCodecs.optional(TEXTE);
	private static final StreamCodec<ByteBuf, Ligne> LIGNE = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ligne::numero, ByteBufCodecs.stringUtf8(160), Ligne::texte, enumere(Ligne.Style.values()), Ligne::style, Ligne::new);
	private static final StreamCodec<ByteBuf, List<Ligne>> LIGNES = LIGNE.apply(ByteBufCodecs.list(64));
	private static final StreamCodec<ByteBuf, List<Forme>> FORMES = StreamCodec.composite(enumere(Forme.Genre.values()), Forme::genre, ByteBufCodecs.INT, Forme::couleur, BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(Forme.MAX)), Forme::cases, Forme::new).apply(ByteBufCodecs.list(Forme.MAX));
	private static final StreamCodec<RegistryFriendlyByteBuf, List<VueRemede>> REMEDES = VueRemede.CODEC.apply(ByteBufCodecs.list(2));
	private static final StreamCodec<RegistryFriendlyByteBuf, List<VuePanne>> PANNES = VuePanne.CODEC.apply(ByteBufCodecs.list(Rapport.MAX));
	private static final StreamCodec<ByteBuf, List<Integer>> ENTIERS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16));
	private static final StreamCodec<RegistryFriendlyByteBuf, List<NonControlee>> NON = NonControlee.CODEC.apply(ByteBufCodecs.list(16));
	private static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> TEXTES = TEXTE.apply(ByteBufCodecs.list(24));

	private static final StreamCodec<RegistryFriendlyByteBuf, Optional<VueVol>> VOL = ByteBufCodecs.optional(VueVol.CODEC);

	private static <E extends Enum<E>> StreamCodec<ByteBuf, E> enumere(E[] v) { return ByteBufCodecs.VAR_INT.map(i -> un(v, i), Enum::ordinal); }
	private static <E> E un(E[] v, int i) { if (i < 0 || i >= v.length) throw new IllegalArgumentException("valeur " + i); return v[i]; }
	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeDe(String nom) { return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, nom)); }

	static void enregistrer() {
		PayloadTypeRegistry.serverboundPlay().register(Geste.TYPE, Geste.CODEC);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Etat.TYPE, Etat.CODEC, 4 * 1024 * 1024);
		PayloadTypeRegistry.clientboundPlay().register(Reponse.TYPE, Reponse.CODEC);
	}

	/** {@code envoyees} : les pannes du paquet, dans leur ordre ; les bloquantes sont devant, donc jamais coupées avant les autres. */
	static VueVol vue(Decollage d, List<Panne> envoyees) {
		List<LigneVol> lignes = new java.util.ArrayList<>();
		int assembler = -1;
		for (int i = 0; i < envoyees.size(); i++) {
			Panne p = envoyees.get(i);
			boolean bloque = d.bloquants().contains(p);
			if (bloque || d.attentions().contains(p)) lignes.add(new LigneVol(i, bloque));
			if (p.code.equals("assem.pas_assemble")) assembler = i;
		}
		return new VueVol(d.verdict(), lignes, List.of(d.points()), d.chiffres().stream().map(c -> new ChiffreVol(c.nom(), c.valeur(), c.ton())).toList(), d.nonVus(), assembler);
	}

	static VuePanne vue(Panne p) {
		return new VuePanne(p.famille, p.gravite, p.code, p.sujet, p.grille, p.cible, p.titre, p.court, p.etiquette, p.cause, Optional.ofNullable(p.geste), Optional.ofNullable(p.detail), Optional.ofNullable(p.titreRepare), Optional.ofNullable(p.texteRepare),
			List.copyOf(p.formes), p.code_.size() > 64 ? List.copyOf(p.code_.subList(0, 64)) : List.copyOf(p.code_),
			p.remedes.stream().map(r -> new VueRemede(r.bouton(), r.question(), Optional.ofNullable(r.suite()), r.poses().stream().map(x -> new VuePose(x.pos(), x.etat())).toList(), r.code())).toList());
	}
}
