package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFileNames;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintIndex;
import com.spacecraft.blueprint.BlueprintInfo;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.blueprint.BlueprintLibrary;
import com.spacecraft.blueprint.BlueprintRef;
import com.spacecraft.blueprint.preview.PreviewCamera;
import com.spacecraft.client.logic.LogicButton;
import com.spacecraft.client.logic.LogicConfirmScreen;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.client.preview.BlueprintPreviewRenderState;
import com.spacecraft.client.preview.PreviewMesh;
import com.spacecraft.client.preview.PreviewMeshes;
import com.spacecraft.client.projection.ClientBlueprintLibrary;
import com.spacecraft.client.tabs.RowList;
import fr.scaddons.creatif.client.mixin.GuiGraphicsAccessor;
import fr.scaddons.creatif.plans.PlansPayloads;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Bibliothèque des plans du PC (dossier blueprints de l'instance), ouverte par clic droit dans le vide avec le plan violet (vierge ou écrit).
 * Liste + recherche à gauche, aperçu 3D tournant à droite (moteur d'aperçu de SpaceCraft), et les actions :
 * charger dans le plan en main, le décharger, renommer, supprimer (avec confirmation), ouvrir le dossier, actualiser.
 * Tout passe par les classes de SpaceCraft (BlueprintLibrary, ClientBlueprintLibrary.upload, PreviewMeshes, LogicUi) :
 * même style que ses écrans, et le même écran marcherait pour le plan normal en changeant seulement la cible.
 */
public final class PlansScreen extends Screen {
    private static final String K = "gui.sc_creatif.plans.";
    private static final int WIDTH = 380;
    private static final int HEIGHT = 232;
    private static final int PAD = 8;
    private static final int LIST_W = 214;
    private static final int TOP_Y = 22;
    private static final int LIST_Y = 38;
    private static final int LIST_H = 121;
    private static final int VIEW = 142;
    private static final int BTN_H = 12;
    private static final int GAP = 6;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

    private final RowList<BlueprintIndex.Entry> plans = new RowList<>(BlueprintIndex.Entry::id, this::paintPlan);
    private final PreviewCamera camera = new PreviewCamera();
    private @Nullable EditBox search;
    private @Nullable Button load;
    private @Nullable Button unload;
    private @Nullable Button rename;
    private @Nullable Button delete;
    private int left;
    private int top;
    private boolean reading = true;
    private boolean opened;
    private boolean sending;
    private boolean dragging;
    private @Nullable Component failure;
    /** Plan affiché dans l'aperçu (lu hors du fil principal). */
    private @Nullable UUID previewId;
    private @Nullable BlueprintData preview;
    /** « Actualiser » : relire aussi le fichier affiché (plan repeint, même id). */
    private boolean aRelire;

    public PlansScreen() {
        super(Component.translatable(K + "title"));
    }

    private BlueprintLibrary library() {
        return ClientBlueprintLibrary.library(this.minecraft);
    }

    // ---------- mise en page ----------

    @Override
    protected void init() {
        this.left = (this.width - WIDTH) / 2;
        this.top = (this.height - HEIGHT) / 2;
        int x = this.left + PAD;
        String query = this.search != null ? this.search.getValue() : "";
        this.search = new EditBox(this.font, x, this.top + TOP_Y, LIST_W, BTN_H, Component.translatable(K + "search"));
        this.search.setHint(Component.translatable(K + "search"));
        this.search.setMaxLength(64);
        this.search.setValue(query);
        this.search.setResponder(t -> this.refreshList());
        this.addRenderableWidget(this.search);
        this.plans.place(x, this.top + LIST_Y, LIST_W, LIST_H);

        int inner = WIDTH - 2 * PAD;
        int rowA = this.top + HEIGHT - PAD - BTN_H - GAP - BTN_H;
        int rowB = rowA + BTN_H + GAP;
        int third = (inner - 2 * GAP) / 3;
        int small = 66;
        int wide = inner - 3 * (small + GAP);
        this.load = this.addRenderableWidget(LogicButton.button(x, rowA, wide, BTN_H, Component.translatable(K + "load"), b -> this.load()));
        this.unload = this.addRenderableWidget(LogicButton.button(x + wide + GAP, rowA, small, BTN_H, Component.translatable(K + "unload"), b -> this.unload()));
        this.rename = this.addRenderableWidget(LogicButton.button(x + wide + small + 2 * GAP, rowA, small, BTN_H, Component.translatable(K + "rename"), b -> this.askRename()));
        this.delete = this.addRenderableWidget(LogicButton.button(x + wide + 2 * small + 3 * GAP, rowA, small, BTN_H,
            Component.translatable(K + "delete"), b -> this.confirmDelete()));
        this.addRenderableWidget(LogicButton.button(x, rowB, third, BTN_H, Component.translatable(K + "folder"), b -> ClientBlueprintLibrary.openFolder()));
        this.addRenderableWidget(LogicButton.button(x + third + GAP, rowB, third, BTN_H, Component.translatable(K + "refresh"), b -> {
            this.aRelire = true;
            this.reload();
        }));
        this.addRenderableWidget(LogicButton.button(x + 2 * (third + GAP), rowB, inner - 2 * (third + GAP), BTN_H,
            Component.translatable(K + "close"), b -> this.onClose()));

        this.refreshList();
        if (!this.opened) {
            this.opened = true;
            this.reload();
        }
    }

    private int viewX() {
        return this.left + PAD + LIST_W + PAD + (WIDTH - 3 * PAD - LIST_W - VIEW) / 2;
    }

    private int viewY() {
        return this.top + TOP_Y + 6;
    }

    // ---------- données ----------

    private void reload() {
        this.reading = true;
        this.failure = null;
        this.library().refreshAsync().handle((report, error) -> {
            this.minecraft.execute(() -> {
                this.reading = false;
                this.refreshList();
            });
            return null;
        });
    }

    private void refreshList() {
        String query = this.search == null ? "" : BlueprintFileNames.key(this.search.getValue().strip());
        List<BlueprintIndex.Entry> shown = new ArrayList<>();
        for (BlueprintIndex.Entry e : this.library().entries()) {
            if (query.isEmpty() || BlueprintFileNames.key(e.info().name()).contains(query) || BlueprintFileNames.key(e.stem()).contains(query)) {
                shown.add(e);
            }
        }
        BlueprintIndex.Entry before = this.plans.selected();
        this.plans.setItems(shown);
        if (before != null) {
            shown.stream().filter(e -> e.id().equals(before.id())).findFirst().ifPresent(this.plans::select);
        }
        if (this.plans.selected() == null && !shown.isEmpty()) this.plans.select(shown.getFirst());
    }

    /** Lit le plan sélectionné hors du fil principal pour l'aperçu 3D. */
    private void updatePreview() {
        BlueprintIndex.Entry e = this.plans.selected();
        UUID id = e == null ? null : e.id();
        boolean meme = java.util.Objects.equals(id, this.previewId);
        if (meme && !this.aRelire) return;
        this.aRelire = false;
        if (!meme) { // même plan relu : l'ancien aperçu reste affiché jusqu'au nouveau
            this.previewId = id;
            this.preview = null;
            this.camera.reset();
        }
        if (id == null) return;
        Optional<Path> file = this.library().file(id);
        if (file.isEmpty()) return;
        CompletableFuture.supplyAsync(() -> {
            try {
                return BlueprintFiles.read(file.get()).data();
            } catch (Exception ex) {
                return null;
            }
        }, Util.ioPool()).thenAcceptAsync(data -> {
            if (data != null && id.equals(this.previewId)) this.preview = data;
        }, this.minecraft);
    }

    // ---------- actions ----------

    private void load() {
        BlueprintIndex.Entry e = this.plans.selected();
        if (e == null || this.sending || !PlansKey.planEnMain(this.minecraft)) return;
        this.sending = true;
        this.failure = null;
        ClientBlueprintLibrary.upload(this.minecraft, ClientBlueprintLibrary.mainHand(), e.id()).thenAccept(sent -> {
            this.sending = false;
            if (sent && this.minecraft.gui.screen() == this) this.onClose();
        });
    }

    /** Plan chargé dans le Blueprint créatif en main, ou null. */
    private @Nullable BlueprintRef loaded() {
        return PlansKey.planEnMain(this.minecraft) ? BlueprintItem.ref(this.minecraft.player.getMainHandItem()) : null;
    }

    /** Le serveur décide et vide l'objet ; l'écran suit quand l'objet revient vierge. Le fichier du PC n'est pas touché. */
    private void unload() {
        BlueprintRef ref = this.loaded();
        if (ref == null || this.sending || !ClientPlayNetworking.canSend(PlansPayloads.Decharger.TYPE)) return;
        this.failure = null;
        ClientPlayNetworking.send(new PlansPayloads.Decharger(ref.id()));
    }

    private void askRename() {
        BlueprintIndex.Entry e = this.plans.selected();
        if (e == null) return;
        this.minecraft.gui.setScreen(new NomScreen(this, Component.translatable(K + "rename_title"), Component.translatable(K + "rename_hint"),
            e.info().name(), Component.translatable(K + "rename"), nom -> {
                String error = RenommerPlan.renommer(this.library(), e, nom);
                this.failure = error == null ? null : Component.translatable(K + "error", error);
                this.reload();
            }));
    }

    private void confirmDelete() {
        BlueprintIndex.Entry e = this.plans.selected();
        if (e == null) return;
        this.failure = null;
        this.minecraft.gui.setScreen(new LogicConfirmScreen(ok -> {
            if (ok && !this.library().delete(e.id())) this.failure = Component.translatable(K + "error", e.fileName());
            this.minecraft.gui.setScreen(this);
            this.refreshList();
        }, Component.translatable(K + "delete_title"), Component.translatable(K + "delete_message", e.info().name(), e.fileName())));
    }

    @Override
    public void tick() {
        BlueprintIndex.Entry sel = this.plans.selected();
        if (this.load != null) this.load.active = sel != null && !this.sending && !ClientBlueprintLibrary.uploading() && PlansKey.planEnMain(this.minecraft);
        if (this.unload != null) {
            boolean ancien = !ClientPlayNetworking.canSend(PlansPayloads.Decharger.TYPE); // serveur resté en 0.7.0 ou avant
            this.unload.active = !ancien && this.loaded() != null && !this.sending && !ClientBlueprintLibrary.uploading();
            this.unload.setTooltip(ancien ? Tooltip.create(Component.translatable(K + "unload_old_server")) : null);
        }
        if (this.rename != null) this.rename.active = sel != null && !this.sending;
        if (this.delete != null) this.delete.active = sel != null && !this.sending;
        this.updatePreview();
    }

    // ---------- dessin ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        LogicUi.panel(g, this.left, this.top, WIDTH, HEIGHT);
        LogicUi.header(g, this.left, this.top, WIDTH);
        String count = Component.translatable(K + "count", this.library().index().size()).getString();
        int cw = this.font.width(count);
        g.text(this.font, LogicUi.trim(this.font, this.title.getString(), WIDTH - 2 * PAD - cw - 8), this.left + PAD, this.top + 6, LogicUi.AMBER, false);
        g.text(this.font, count, this.left + WIDTH - PAD - cw, this.top + 6, LogicUi.TEXT_DIM, false);
        // cadre de l'aperçu (mêmes teintes que l'aperçu de plan de SpaceCraft)
        int x0 = this.viewX(), y0 = this.viewY();
        LogicUi.well(g, x0 - 2, y0 - 2, VIEW + 4, VIEW + 4);
        g.fillGradient(x0, y0, x0 + VIEW, y0 + VIEW, -14012616, -15394784);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        this.plans.extract(g, mouseX, mouseY);
        if (this.plans.items().isEmpty()) {
            String key = this.reading ? "reading" : (this.search != null && !this.search.getValue().isBlank() ? "no_match" : "empty");
            this.plans.extractEmptyWrapped(g, this.font, Component.translatable(K + key));
        }
        this.extractPreview(g, mouseX, mouseY);
        this.extractStatus(g, mouseX, mouseY);
    }

    private void extractPreview(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x0 = this.viewX(), y0 = this.viewY();
        Component status = null;
        if (this.preview == null) {
            if (this.plans.selected() != null) status = Component.translatable(K + "preview_building");
        } else {
            PreviewMesh mesh = PreviewMeshes.get(this.preview);
            if (mesh == null) {
                status = Component.translatable(K + "preview_building");
            } else if (mesh.tooDetailed()) {
                status = Component.translatable(K + "preview_too_big");
            } else {
                long now = Util.getMillis();
                this.camera.advance(now);
                ((GuiGraphicsAccessor) g).sca$guiRenderState().addPicturesInPictureState(
                    new BlueprintPreviewRenderState(mesh, this.camera.view(now, mesh.quadCount()), x0, y0, x0 + VIEW, y0 + VIEW, null));
            }
        }
        if (status != null) {
            String s = status.getString();
            g.text(this.font, s, x0 + (VIEW - this.font.width(s)) / 2, y0 + VIEW / 2 - 4, LogicUi.TEXT_DIM, false);
        }
        if (this.preview != null && inView(mouseX, mouseY)) {
            String hint = LogicUi.trim(this.font, Component.translatable(K + "preview_hint").getString(), VIEW);
            g.text(this.font, hint, x0 + (VIEW - this.font.width(hint)) / 2, y0 + VIEW + 4, LogicUi.TEXT_DIM, false);
        }
    }

    private void extractStatus(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = this.left + PAD;
        int y = this.top + LIST_Y + LIST_H + 4;
        int w = LIST_W;
        if (PlansKey.planEnMain(this.minecraft)) {
            BlueprintRef ref = this.loaded();
            Component line = ref == null ? Component.translatable(K + "loaded_none") : Component.translatable(K + "loaded", ref.name());
            LogicUi.text(g, this.font, line.getString(), x, y + 20, WIDTH - 2 * PAD, ref == null ? LogicUi.TEXT_DIM : LogicUi.AMBER, false, mouseX, mouseY);
        }
        BlueprintIndex.Entry sel = this.plans.selected();
        if (this.sending || ClientBlueprintLibrary.uploading()) {
            g.text(this.font, Component.translatable(K + "sending").getString(), x, y, LogicUi.AMBER, false);
        } else if (this.failure != null) {
            LogicUi.text(g, this.font, this.failure.getString(), x, y, w, LogicUi.BAD, false, mouseX, mouseY);
        } else if (!PlansKey.planEnMain(this.minecraft)) {
            g.text(this.font, LogicUi.trim(this.font, Component.translatable(K + "no_plan").getString(), w), x, y, LogicUi.BAD, false);
        } else if (sel != null) {
            BlueprintInfo info = sel.info();
            LogicUi.text(g, this.font, sel.fileName(), x, y, w, LogicUi.TEXT, false, mouseX, mouseY);
            String author = info.authorName().isBlank() ? "?" : info.authorName();
            String date = info.created() > 0 ? DATE.format(Instant.ofEpochMilli(info.created())) : "?";
            String line = Component.translatable(K + "summary", info.blocks(), author, date).getString();
            LogicUi.text(g, this.font, line, x, y + 10, w, LogicUi.TEXT_DIM, false, mouseX, mouseY);
        }
    }

    private void paintPlan(GuiGraphicsExtractor g, BlueprintIndex.Entry e, int x, int y, int width, boolean selected, boolean hovered, int mouseX, int mouseY) {
        String blocks = Component.translatable(K + "blocks", e.info().blocks()).getString();
        int bw = this.font.width(blocks);
        LogicUi.text(g, this.font, e.info().name(), x + 1, y, width - bw - 8, RowList.ink(LogicUi.TEXT, selected), false, mouseX, mouseY);
        g.text(this.font, blocks, x + width - bw, y, RowList.ink(LogicUi.TEXT_DIM, selected), false);
    }

    // ---------- souris / clavier ----------

    private boolean inView(double mx, double my) {
        int x0 = this.viewX(), y0 = this.viewY();
        return mx >= x0 && mx < x0 + VIEW && my >= y0 && my < y0 + VIEW;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() == 0 && this.preview != null && inView(event.x(), event.y())) {
            this.dragging = true;
            this.camera.press(Util.getMillis());
            return true;
        }
        if (event.button() == 0 && this.plans.mouseClicked(event.x(), event.y())) {
            if (doubleClick) this.load();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.dragging) {
            this.camera.drag(dx, dy, Util.getMillis());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.dragging) {
            this.dragging = false;
            this.camera.release(Util.getMillis());
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.preview != null && inView(mx, my)) {
            this.camera.scroll(sy, Util.getMillis());
            return true;
        }
        return this.plans.mouseScrolled(mx, my, sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && this.load != null && this.load.active) {
            this.load();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
