package fr.scaddons.smoothships;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import java.util.List;
import org.lwjgl.system.MemoryUtil;

/**
 * Sous un pack de shaders, un sommet porte bien plus que dans le jeu (52 octets), et seules sa couleur et sa lumière dépendent du
 * monde. On les met à part : la géométrie reste dans la carte graphique, 4 octets par sommet suffisent quand le vaisseau tourne.
 * Le programme du pack ne voit pas la différence : mêmes attributs, même ordre, lus dans trois tampons au lieu d'un.
 */
final class Disposition {
	private final int couleur, lumiere, fixe;
	private final VertexFormat format;
	private final VertexFormat[] liaisons;
	/** Dessins du jeu et les nôtres, même programme du pack : [plein, découpé]. */
	private final RenderPipeline[] duJeu = {RenderPipelines.SOLID_BLOCK, RenderPipelines.CUTOUT_BLOCK}, aNous;

	Disposition(VertexFormat f) {
		VertexFormatElement c = f.getElement("Color"), l = f.getElement("UV2");
		if (c == null || l == null || c.format() != GpuFormat.RGBA8_UNORM || l.format() != GpuFormat.RG16_SINT || f.getVertexSize() % 4 != 0
			|| c.offset() == 0 || l.offset() <= c.offset() + 4 || l.offset() + 4 >= f.getVertexSize()) throw new IllegalStateException("unknown vertex format " + f);
		format = f;
		couleur = c.offset();
		lumiere = l.offset();
		fixe = f.getVertexSize() - 8;
		liaisons = new VertexFormat[] {
			morceau(0, couleur, fixe), morceau(couleur, couleur + 4, 4), morceau(couleur + 4, lumiere, fixe),
			morceau(lumiere, lumiere + 4, 4), morceau(lumiere + 4, f.getVertexSize(), fixe)};
		aNous = new RenderPipeline[] {programme("pack_solid", liaisons, false), programme("pack_cutout", liaisons, true)};
		for (int i = 0; i < 2; i++) Packs.copier(duJeu[i], aNous[i]);
	}

	/** Les attributs rangés de « de » à « a » dans le sommet d'origine, lus tous les « pas » octets. */
	private VertexFormat morceau(int de, int a, int pas) {
		VertexFormat.Builder b = VertexFormat.builder(0);
		for (VertexFormatElement e : format.getElements())
			if (e.offset() >= de && e.offset() < a) b.addAttribute(e.name(), e.offset() - de, pas - (e.offset() - de), e.format(), 1);
		VertexFormat m = b.build();
		if (m.getVertexSize() != pas) throw new IllegalStateException("vertex format " + m);
		return m;
	}

	private static RenderPipeline programme(String nom, VertexFormat[] liaisons, boolean decoupe) {
		RenderPipeline.Builder b = RenderPipeline.builder()
			.withLocation(Identifier.fromNamespaceAndPath(SmoothShips.ID, "pipeline/" + nom))
			.withVertexShader("core/block").withFragmentShader("core/block")
			.withPrimitiveTopology(PrimitiveTopology.QUADS).withDepthStencilState(DepthStencilState.DEFAULT);
		for (BindGroupLayout g : RenderPipelines.SOLID_BLOCK.getBindGroupLayouts()) b.withBindGroupLayout(g);
		for (int i = 0; i < liaisons.length; i++) b.withVertexBinding(i, liaisons[i]);
		return (decoupe ? b.withShaderDefine("ALPHA_CUTOUT", 0.5F) : b).build();
	}

	boolean pour(VertexFormat f) { return format.equals(f); }

	/** Vrai si le pack donne à ce dessin, dans la passe en cours, le programme qu'il donne à celui du jeu. */
	boolean pret(boolean decoupe) { return Packs.memeProgramme(duJeu[decoupe ? 1 : 0], aNous[decoupe ? 1 : 0]); }

	RenderPipeline programme(boolean decoupe) { return aNous[decoupe ? 1 : 0]; }

	VertexFormat format() { return format; }

	VertexFormat[] liaisons() { return liaisons; }

	List<String> attributs() { return format.getElements().stream().map(VertexFormatElement::name).toList(); }

	int fixe() { return fixe; }

	int sommet() { return format.getVertexSize(); }

	int couleur() { return couleur; }

	int lumiere() { return lumiere; }

	/** Copie un sommet d'Iris sans sa couleur ni sa lumière. */
	void copier(long de, long vers) {
		for (int o = 0; o < fixe; o += 4) MemoryUtil.memPutInt(vers + o, MemoryUtil.memGetInt(de + ailleurs(o)));
	}

	/** Place dans le sommet d'Iris de l'octet « o » de nos sommets fixes. */
	private int ailleurs(int o) { return o < couleur ? o : o < lumiere - 4 ? o + 4 : o + 8; }

	void lier(RenderPass r, GpuBuffer fixes, GpuBuffer couleurs, GpuBuffer lumieres) {
		long n = fixes.size();
		r.setVertexBuffer(0, fixes.slice());
		r.setVertexBuffer(1, couleurs.slice());
		r.setVertexBuffer(2, fixes.slice(couleur, n - couleur));
		r.setVertexBuffer(3, lumieres.slice());
		r.setVertexBuffer(4, fixes.slice(lumiere - 4, n - lumiere + 4));
	}

}
