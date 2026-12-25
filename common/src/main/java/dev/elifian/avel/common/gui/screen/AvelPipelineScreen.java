package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ERROR;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.SUCCESS;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;

import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.menu.AvelMenuScreen;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditProblem;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphParameter;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphPosition;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanResource;
import dev.elifian.avel.common.graph.AvelPlanTexture;
import dev.elifian.avel.common.gui.AvelModNames;
import dev.elifian.avel.common.gui.lang.AvelPackLang;
import dev.elifian.avel.common.gui.menu.AvelMenuPainter;
import dev.elifian.avel.common.gui.option.AvelOptionsState;
import dev.elifian.avel.common.gui.pipeline.AvelPipelineSession;
import dev.elifian.avel.common.gui.pipeline.AvelPipelineView;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.edit.AvelPipelineEdits;
import dev.elifian.avel.common.runtime.edit.AvelPipelineExport;
import dev.elifian.avel.common.runtime.graph.AvelPlanInstance;
import dev.elifian.avel.common.runtime.texture.target.AvelGraphTextures;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslib.core.screen.ChaosFlatButton;
import dev.elifian.chaoslib.core.screen.ChaosRowKeys;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
//#if MC >= 26.3
//$$ import net.minecraft.client.input.KeyEvent;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

/**
 * In-game editor of the running pack's frame graph over the live world: nodes in execution order on the left, the
 * selected node, parameters, resources or the player's edits next to them. Every change is an edit of the player's
 * source that applies at once; edits of mods and built-in features are listed with their owner and can be overridden.
 */
public final class AvelPipelineScreen extends AvelStyledScreen {
    private static final int SEARCH_BAR_HEIGHT = 20;
    private static final int SEARCH_TEXT_TOP = 6;
    private static final int SEARCH_MAX_LENGTH = 64;
    private static final int LIST_TOP = SEARCH_BAR_HEIGHT + MARGIN;
    private static final float NODE_COLUMN_SHARE = 0.4f;
    private static final float DETAIL_COLUMN_SHARE = 0.36f;
    /** Room for a parameter's name next to its slider and value; a window too small for it gives the column all it has left. */
    private static final int DETAIL_COLUMN_MIN_WIDTH = 230;
    private static final int NOTE_TEXT_TOP = 4;
    private static final int BOTTOM_BUTTON_COUNT = 5;
    private static final float MIN_SCALE = 0.1f;
    private static final float MAX_SCALE = 1.0f;
    private static final float SCALE_STEP = 0.05f;
    private static final int FLOAT_SLIDER_STEPS = 100;
    private static final double BYTES_PER_MEGABYTE = 1024.0 * 1024.0;
    private static final double MIP_CHAIN_FACTOR = 4.0 / 3.0;
    private static final int PACKED_TEXEL_BYTES = 4;
    private static final int BITS_PER_BYTE = 8;
    private static final char OWNER_NAMESPACE_SEPARATOR = ':';
    private static final Component DETAIL_SEPARATOR = Component.literal(" \u00B7 ");
    private static final Component SELECTED_MARKER = Component.literal("\u25B8 ");
    private static final AvelModNames MOD_NAMES = ServiceLoader.load(AvelModNames.class).findFirst().orElseGet(AvelModNames.Ids::new);
    private static final List<AvelGraphBlend> SCENE_BLENDS = List.of(AvelGraphBlend.HOST, AvelGraphBlend.OFF, AvelGraphBlend.ALPHA, AvelGraphBlend.ADD);
    private static final List<AvelGraphBlend> FULLSCREEN_BLENDS = List.of(AvelGraphBlend.OFF, AvelGraphBlend.ALPHA, AvelGraphBlend.ADD);

    private enum Tab {
        NODE, PARAMETERS, RESOURCES, EDITS
    }

    private final AvelPipelineSession session;
    private final RowList nodes = new RowList();
    private final RowList details = new RowList();
    private EditBox searchBox;
    private String query = "";
    private Tab tab = Tab.NODE;
    private String selectedNode;
    private String selectedResource;
    private Slider draggedSlider;
    private Map<String, Double> gpuMillis = Map.of();
    private AvelGraphPipeline shownPipeline;
    private AvelFramePlan shownPlan;
    private List<AvelGraphEdit> shownEdits;
    private boolean isExporting;
    private Component exportStatus;
    private ChaosFlatButton undoButton;
    private ChaosFlatButton redoButton;
    private ChaosFlatButton resetButton;
    private ChaosFlatButton exportButton;
    private int detailLeft;
    private int detailRight;

    public AvelPipelineScreen(Screen parent) {
        super(Component.translatable("avel.pipeline.title"), parent);
        this.session = AvelPipelineSession.open();
    }

    @Override
    AvelMenuScreen menuScreen() {
        return AvelMenuScreen.SETTINGS;
    }

    @Override
    boolean showsWorld() {
        return this.minecraft.level != null || this.isPreviewing();
    }

    @Override
    int panelRight() {
        return this.detailRight + SCROLLBAR_SPACE;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        int nodeRight = Math.round(this.width * NODE_COLUMN_SHARE) - SCROLLBAR_SPACE;
        this.detailLeft = nodeRight + SCROLLBAR_SPACE + MARGIN;
        this.detailRight = Math.min(this.detailLeft + Math.max(Math.round(this.width * DETAIL_COLUMN_SHARE), DETAIL_COLUMN_MIN_WIDTH), this.width - SCROLLBAR_SPACE - MARGIN);
        this.nodes.place(MARGIN, nodeRight, LIST_TOP, this.listBottom());
        this.details.place(this.detailLeft, this.detailRight, LIST_TOP, this.listBottom());
        this.addSearchBox(nodeRight);
        this.addBottomButtons();
        this.updateButtons();
        this.rebuildRows();
    }

    private void addSearchBox(int right) {
        Component hint = Component.translatable("avel.pipeline.search");
        this.searchBox = new EditBox(this.font, MARGIN + ROW_INSET, SEARCH_TEXT_TOP, right - MARGIN - ROW_INSET, SEARCH_BAR_HEIGHT - 2 * SEARCH_TEXT_TOP, hint);
        this.searchBox.setBordered(false);
        this.searchBox.setMaxLength(SEARCH_MAX_LENGTH);
        this.searchBox.setTextColor(color(TEXT));
        this.searchBox.setHint(hint.copy().withStyle(style -> style.withColor(color(MUTED))));
        this.searchBox.setValue(this.query);
        this.searchBox.setResponder(this::updateSearch);
        this.addWidget(this.searchBox);
    }

    private void addBottomButtons() {
        Component undo = Component.translatable("avel.pipeline.undo");
        Component redo = Component.translatable("avel.pipeline.redo");
        Component reset = Component.translatable("avel.pipeline.reset_all");
        Component export = Component.translatable("avel.pipeline.export");
        int labelWidth = BUTTON_WIDTH;
        for (Component label : List.of(undo, redo, reset, export, CommonComponents.GUI_DONE)) labelWidth = ChaosFlatButton.widthFor(this.font, label, labelWidth);
        int width = Math.min(labelWidth, (this.panelRight() - (BOTTOM_BUTTON_COUNT + 1) * MARGIN) / BOTTOM_BUTTON_COUNT);
        this.undoButton = this.addBottomButton(0, width, undo, () -> this.session.undo());
        this.redoButton = this.addBottomButton(1, width, redo, () -> this.session.redo());
        this.resetButton = this.addBottomButton(2, width, reset, () -> this.session.resetAll());
        this.exportButton = this.addBottomButton(3, width, export, this::export);
        this.addBottomButton(4, width, CommonComponents.GUI_DONE, this::onClose);
    }

    private ChaosFlatButton addBottomButton(int slot, int width, Component label, Runnable action) {
        return this.addRenderableWidget(new ChaosFlatButton(MARGIN + slot * (width + MARGIN), this.buttonTop(), width, BUTTON_HEIGHT, label, action));
    }

    @Override
    public void tick() {
//#if MC < 1.21.1
        //$$ this.searchBox.tick();
//#endif
        this.updateButtons();
        if (this.session == null) return;
        this.session.sync();
        this.gpuMillis = gpuMillis();
        boolean isChanged = this.session.edited() != this.shownPipeline || this.plan() != this.shownPlan || this.session.edits().edits() != this.shownEdits;
        if (isChanged && this.draggedSlider == null) this.rebuildRows();
    }

    private void updateButtons() {
        boolean hasSession = this.session != null;
        this.undoButton.active = hasSession && this.session.edits().canUndo();
        this.redoButton.active = hasSession && this.session.edits().canRedo();
        this.resetButton.active = hasSession && !this.session.edits().edits().isEmpty();
        this.exportButton.active = hasSession && !this.isExporting;
    }

    private AvelFramePlan plan() {
        AvelPlanInstance active = this.session.active();
        return active == null ? null : active.plan();
    }

    private static Map<String, Double> gpuMillis() {
        AvelProfileReport report = AvelRuntimeManager.get().profiler().overlayReport();
        if (report == null) return Map.of();
        Map<String, Double> millis = new HashMap<>();
        for (AvelProfileReport.Row row : report.rows()) {
            if (row.hasGpuTime() && row.label().argument() != null) millis.merge(row.label().argument(), row.gpuMillis(), Double::sum);
        }
        return millis;
    }

    private void updateSearch(String text) {
        String query = text.trim().toLowerCase(Locale.ROOT);
        if (query.equals(this.query)) return;
        this.query = query;
        this.nodes.scroll = 0.0;
        this.details.scroll = 0.0;
        this.rebuildRows();
    }

    private boolean matches(String id) {
        return this.query.isEmpty() || id.toLowerCase(Locale.ROOT).contains(this.query);
    }

    private void select(String node) {
        this.selectedNode = node;
        this.tab = Tab.NODE;
        this.details.scroll = 0.0;
        this.rebuildRows();
    }

    private void showTab(Tab tab) {
        this.tab = tab;
        this.details.scroll = 0.0;
        this.rebuildRows();
    }

    private void rebuildRows() {
        this.draggedSlider = null;
        this.nodes.clear();
        this.details.clear();
        if (this.session == null) {
            this.nodes.add(new NoteRow(Component.translatable("avel.pipeline.no_graph")), 0);
            this.nodes.finish();
            this.details.finish();
            return;
        }
        this.shownPipeline = this.session.edited();
        this.shownPlan = this.plan();
        this.shownEdits = this.session.edits().edits();
        List<AvelGraphEdit> others = this.session.others();
        List<AvelPipelineView.Entry> entries = AvelPipelineView.entries(this.shownPipeline, this.shownPlan, others);
        this.addNodeRows(entries);
        this.details.add(new TabRow(), 0);
        switch (this.tab) {
            case NODE -> this.addNodeDetails(entries, others);
            case PARAMETERS -> this.addParameterRows(others);
            case RESOURCES -> this.addResourceRows();
            case EDITS -> this.addEditRows(others);
        }
        this.nodes.finish();
        this.details.finish();
    }

    private void addNodeRows(List<AvelPipelineView.Entry> entries) {
        this.nodes.add(new TitleRow(entries.size()), 0);
        AvelPipelineView.Entry previous = null;
        int shown = 0;
        for (AvelPipelineView.Entry entry : entries) {
            if (!this.matches(entry.node().id())) continue;
            if (previous == null || previous.stage() != entry.stage()) {
                this.nodes.add(new SectionRow(Component.translatable("avel.pipeline.stage." + entry.stage().name().toLowerCase(Locale.ROOT))), SECTION_GAP);
            }
            this.nodes.add(new NodeRow(entry), previous != null && previous.stage() == entry.stage() ? 0 : GROUP_GAP);
            previous = entry;
            shown++;
        }
        if (shown == 0) this.nodes.add(new NoteRow(Component.translatable("avel.pipeline.no_matches")), GROUP_GAP);
    }

    private void addNodeDetails(List<AvelPipelineView.Entry> entries, List<AvelGraphEdit> others) {
        AvelPipelineView.Entry selected = null;
        for (AvelPipelineView.Entry entry : entries) {
            if (entry.node().id().equals(this.selectedNode)) selected = entry;
        }
        AvelGraphNode base = selected == null ? null : this.session.base().node(selected.node().id());
        if (base == null) {
            this.details.add(new NoteRow(Component.translatable("avel.pipeline.select_node")), GROUP_GAP);
            return;
        }
        AvelGraphNode node = selected.node();
        this.details.add(new HeaderRow(Component.literal(node.id()), kindLabel(node.work())), GROUP_GAP);
        for (String owner : selected.owners()) this.details.add(new OwnerRow(owner), 0);
        int playerEdits = this.playerEditCount(node.id());
        if (playerEdits > 0) this.details.add(new ResetNodeRow(node.id(), playerEdits), 0);
        this.details.add(new EnabledRow(base, node, others), GROUP_GAP);
        if (node.work() instanceof AvelGraphWork.Fullscreen || node.work() instanceof AvelGraphWork.SceneDraw) this.details.add(new BlendRow(base, node, others), 0);
        if (node.work() instanceof AvelGraphWork.Fullscreen pass) this.details.add(new ScaleRow(base, node, pass, others), 0);
        this.details.add(new OrderRow(node.id()), 0);
        this.addInputRows(base, node);
        this.details.add(new SectionRow(Component.translatable("avel.pipeline.outputs")), SECTION_GAP);
        for (String written : selected.writes()) this.details.add(new TextRow(Component.literal(written), color(TEXT)), 0);
    }

    private int playerEditCount(String node) {
        int count = 0;
        for (AvelGraphEdit edit : this.session.edits().edits()) {
            if (AvelPipelineEdits.isOfNode(edit.operation().target(), node)) count++;
        }
        return count;
    }

    private void addInputRows(AvelGraphNode base, AvelGraphNode node) {
        this.details.add(new SectionRow(Component.translatable("avel.pipeline.inputs")), SECTION_GAP);
        Set<String> inputs = new LinkedHashSet<>();
        for (AvelGraphAccess access : base.accesses()) {
            if (access.usage().isBinding() && access.usage().reads()) inputs.add(access.resource());
        }
        for (String input : inputs) {
            if (this.session.base().resource(input) instanceof AvelGraphResource.Texture texture) this.details.add(new InputRow(node, texture), 0);
            else this.details.add(new TextRow(Component.literal(input), color(TEXT)), 0);
        }
    }

    /** The name the pack's menu shows for the live option behind a parameter, or the parameter id. */
    private static String parameterLabel(String id) {
        String label = AvelPackLang.of(AvelRuntimeManager.get().loadedPack()).text(AvelOptionsState.optionKey(id));
        return label == null ? id : label;
    }

    private void addParameterRows(List<AvelGraphEdit> others) {
        int shown = 0;
        for (AvelGraphParameter base : this.session.base().parameters()) {
            String label = parameterLabel(base.id());
            if (!this.matches(base.id()) && !this.matches(label)) continue;
            AvelGraphParameter edited = this.shownPipeline.parameter(base.id());
            this.details.add(new ParameterRow(base, edited == null ? base : edited, label, others), shown == 0 ? GROUP_GAP : 0);
            shown++;
        }
        if (shown == 0) this.details.add(new NoteRow(Component.translatable(this.session.base().parameters().isEmpty() ? "avel.pipeline.no_parameters" : "avel.pipeline.no_matches")), GROUP_GAP);
    }

    private void addResourceRows() {
        AvelPlanInstance active = this.session.active();
        if (active != null && this.selectedResource != null && active.plan().resourceIndex(this.selectedResource) >= 0) {
            this.details.add(new PreviewRow(this.selectedResource), GROUP_GAP);
        }
        int shown = 0;
        for (AvelGraphResource resource : this.shownPipeline.resources()) {
            if (!this.matches(resource.id())) continue;
            this.details.add(new ResourceRow(resource), shown == 0 ? GROUP_GAP : 0);
            shown++;
        }
        if (shown == 0) this.details.add(new NoteRow(Component.translatable("avel.pipeline.no_matches")), GROUP_GAP);
    }

    private void addEditRows(List<AvelGraphEdit> others) {
        this.details.add(new SectionRow(Component.translatable("avel.pipeline.your_edits")), GROUP_GAP);
        List<AvelGraphEdit> edits = this.session.edits().edits();
        if (edits.isEmpty()) this.details.add(new NoteRow(Component.translatable("avel.pipeline.no_edits")), 0);
        for (AvelGraphEdit edit : edits) this.details.add(new EditRow(edit), 0);
        List<AvelGraphEditProblem> problems = this.session.problems();
        List<String> loadProblems = this.session.edits().loadProblems();
        if (!problems.isEmpty() || !loadProblems.isEmpty()) {
            this.details.add(new SectionRow(Component.translatable("avel.pipeline.problems")), SECTION_GAP);
            for (AvelGraphEditProblem problem : problems) this.details.add(new ProblemRow(describe(problem.edit()), Component.literal(problem.message())), 0);
            for (String problem : loadProblems) this.details.add(new TextRow(Component.literal(problem), color(ERROR)), 0);
        }
        Map<String, Integer> counts = new HashMap<>();
        for (AvelGraphEdit edit : others) counts.merge(edit.owner(), 1, Integer::sum);
        if (counts.isEmpty()) return;
        this.details.add(new SectionRow(Component.translatable("avel.pipeline.other_edits")), SECTION_GAP);
        for (Map.Entry<String, Integer> owner : counts.entrySet()) {
            this.details.add(new TextRow(Component.translatable("avel.pipeline.owner_edits", ownerName(owner.getKey()), owner.getValue()), color(TEXT)), 0);
        }
    }

    /** Commits an operation, or drops the player's edit of its target when the result equals base and nobody else edits it. */
    private void commit(AvelGraphOperation operation, boolean isBase, List<AvelGraphEdit> others) {
        boolean isEditedByOthers = false;
        for (AvelGraphEdit other : others) isEditedByOthers |= other.operation().target().equals(operation.target());
        if (isBase && !isEditedByOthers) this.session.remove(operation.target());
        else this.session.put(operation);
    }

    private void export() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        AvelPack pack = manager.loadedPack();
        String packName = this.session.packName();
        List<AvelGraphEdit> edits = this.session.edits().applicable();
        this.isExporting = true;
        this.exportStatus = Component.translatable("avel.pipeline.exporting");
        CompletableFuture.supplyAsync(() -> exportPack(manager, packName, pack.isNative(), edits)).whenComplete((saved, failure) -> this.minecraft.execute(() -> this.finishExport(saved, failure)));
    }

    private static AvelPipelineExport.Saved exportPack(AvelRuntimeManager manager, String packName, boolean isNative, List<AvelGraphEdit> edits) {
        try (AvelPackSource source = manager.openPack(packName)) {
            return AvelPipelineExport.export(source, isNative, manager.shaderpacksDirectory(), edits);
        } catch (Exception exception) {
            throw new IllegalStateException(exception.getMessage(), exception);
        }
    }

    private void finishExport(AvelPipelineExport.Saved saved, Throwable failure) {
        this.isExporting = false;
        if (failure != null) {
            Avel.LOGGER.warn("Could not export the pipeline edits of {}", this.session.packName(), failure);
            Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
            this.exportStatus = Component.translatable("avel.pipeline.export_failed", String.valueOf(cause.getMessage())).withStyle(style -> style.withColor(color(ERROR)));
            return;
        }
        String folder = saved.folder().getFileName().toString();
        this.exportStatus = Component.translatable("avel.pipeline.exported", folder, saved.written().size(), saved.carried().size()).withStyle(style -> style.withColor(color(SUCCESS)));
    }

    @Override
    public void removed() {
        if (this.session == null) return;
        try {
            this.session.close();
        } catch (IOException exception) {
            Avel.LOGGER.warn("Could not save the pipeline edits of {}", this.session.packName(), exception);
        }
    }

    @Override
    protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.detailLeft - MARGIN, SEARCH_BAR_HEIGHT, color(HEADER));
//#if MC >= 26.3
        //$$ this.searchBox.extractRenderState(graphics, mouseX, mouseY, partialTick);
//#else
        this.searchBox.render(graphics, mouseX, mouseY, partialTick);
//#endif
        if (this.exportStatus != null) {
            graphics.fill(this.detailLeft, 0, this.detailRight, SEARCH_BAR_HEIGHT, color(HEADER));
            graphics.drawString(this.font, this.fitToWidth(this.exportStatus, this.detailRight - this.detailLeft - 2 * ROW_INSET), this.detailLeft + ROW_INSET, SEARCH_TEXT_TOP, color(TEXT));
        }
        this.nodes.render(graphics, mouseX, mouseY);
        this.details.render(graphics, mouseX, mouseY);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean keyPressed(KeyEvent event) {
        //$$ int keyCode = event.key();
//#else
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
//#endif
        if (keyCode == InputConstants.KEY_ESCAPE && !this.searchBox.getValue().isEmpty()) {
            this.searchBox.setValue("");
            return true;
        }
        boolean isUndoKey = keyCode == InputConstants.KEY_Z && ChaosRowKeys.isControl() && this.getFocused() != this.searchBox && this.session != null;
        if (isUndoKey) {
            if (ChaosRowKeys.isShift() && this.session.edits().canRedo()) this.session.redo();
            else if (!ChaosRowKeys.isShift() && this.session.edits().canUndo()) this.session.undo();
            return true;
        }
//#if MC >= 26.3
        //$$ return super.keyPressed(event);
//#else
        return super.keyPressed(keyCode, scanCode, modifiers);
//#endif
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        //$$ double mouseX = event.x();
        //$$ double mouseY = event.y();
        //$$ int button = event.button();
//#else
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
//#endif
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (this.getFocused() == this.searchBox && mouseY >= SEARCH_BAR_HEIGHT) this.setFocused(null);
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        return this.nodes.click(mouseX, mouseY) || this.details.click(mouseX, mouseY);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        //$$ double mouseX = event.x();
//#else
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
//#endif
        if (this.draggedSlider != null) {
            this.draggedSlider.dragTo(mouseX, this.details.right);
            return true;
        }
//#if MC >= 26.3
        //$$ return super.mouseDragged(event, dragX, dragY);
//#else
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
//#endif
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseReleased(MouseButtonEvent event) {
//#else
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
//#endif
        if (this.draggedSlider != null) {
            Slider released = this.draggedSlider;
            this.draggedSlider = null;
            released.release();
        }
//#if MC >= 26.3
        //$$ return super.mouseReleased(mouseX, mouseY, button);
//#else
        return super.mouseReleased(mouseX, mouseY, button);
//#endif
    }

    @Override
    protected void applyEntry(Object owner, String text) {
        if (!(owner instanceof ParameterRow row)) return;
        try {
            row.commit(Double.parseDouble(text.trim()));
        } catch (NumberFormatException exception) {
            this.playClickSound();
        }
    }

    private static Component kindLabel(AvelGraphWork work) {
        String kind;
        if (work instanceof AvelGraphWork.SceneDraw) kind = "scene";
        else if (work instanceof AvelGraphWork.Fullscreen) kind = "fullscreen";
        else if (work instanceof AvelGraphWork.Compute) kind = "compute";
        else if (work instanceof AvelGraphWork.Copy) kind = "copy";
        else if (work instanceof AvelGraphWork.Mipmaps) kind = "mipmaps";
        else if (work instanceof AvelGraphWork.External) kind = "external";
        else kind = "flip";
        return Component.translatable("avel.pipeline.kind." + kind);
    }

    private static Component stateLabel(AvelPipelineView.State state) {
        return Component.translatable("avel.pipeline.state." + state.name().toLowerCase(Locale.ROOT));
    }

    private static int stateColor(AvelPipelineView.State state) {
        return switch (state) {
            case ON -> color(TEXT);
            case OFF, SKIPPED -> color(MUTED);
            case FAILED -> color(ERROR);
        };
    }

    private static Component ownerName(String owner) {
        if (owner.equals(AvelPipelineEdits.OWNER)) return Component.translatable("avel.pipeline.owner.player");
        int separator = owner.indexOf(OWNER_NAMESPACE_SEPARATOR);
        String modId = separator < 0 ? owner : owner.substring(0, separator);
        String modName = MOD_NAMES.modName(modId);
        return Component.literal(modName.equals(owner) ? owner : modName + " (" + owner + ")");
    }

    private static Component describe(AvelGraphEdit edit) {
        AvelGraphOperation operation = edit.operation();
        if (operation instanceof AvelGraphOperation.SetParameter set) return Component.translatable("avel.pipeline.edit.parameter", parameterLabel(set.parameter()), formatNumber(set.value()));
        if (operation instanceof AvelGraphOperation.Enable enable) return Component.translatable("avel.pipeline.edit.enable", enable.node());
        if (operation instanceof AvelGraphOperation.Disable disable) return Component.translatable("avel.pipeline.edit.disable", disable.node());
        if (operation instanceof AvelGraphOperation.Replace replace) return Component.translatable("avel.pipeline.edit.replace", replace.node().id());
        if (operation instanceof AvelGraphOperation.Move move) return Component.translatable("avel.pipeline.edit.move", move.node());
        if (operation instanceof AvelGraphOperation.Rebind rebind) return Component.translatable("avel.pipeline.edit.rebind", rebind.node(), rebind.resource(), rebind.replacement());
        return Component.literal(operation.target());
    }

    private static String formatNumber(double value) {
        if (value == Math.rint(value) && Math.abs(value) < Long.MAX_VALUE) return Long.toString((long) value);
        return String.format(Locale.ROOT, "%.3f", value).replaceFirst("0+$", "");
    }

    private static Component blendLabel(AvelGraphRaster raster) {
        if (!raster.blendByResource().isEmpty()) return Component.translatable("avel.pipeline.blend.per_target");
        String name;
        if (raster.blend().equals(AvelGraphBlend.HOST)) name = "host";
        else if (raster.blend().equals(AvelGraphBlend.OFF)) name = "off";
        else if (raster.blend().equals(AvelGraphBlend.ALPHA)) name = "alpha";
        else if (raster.blend().equals(AvelGraphBlend.ADD)) name = "add";
        else name = "custom";
        return Component.translatable("avel.pipeline.blend." + name);
    }

    private static AvelGraphRaster rasterOf(AvelGraphWork work) {
        if (work instanceof AvelGraphWork.Fullscreen pass) return pass.raster();
        return ((AvelGraphWork.SceneDraw) work).raster();
    }

    private static AvelGraphWork withRaster(AvelGraphWork work, AvelGraphRaster raster) {
        if (work instanceof AvelGraphWork.Fullscreen pass) return new AvelGraphWork.Fullscreen(pass.shader(), raster, pass.viewport(), pass.isWindowed());
        AvelGraphWork.SceneDraw draw = (AvelGraphWork.SceneDraw) work;
        return new AvelGraphWork.SceneDraw(draw.view(), draw.filter(), draw.order(), draw.shaders(), draw.defaultShader(), raster, draw.subDraws());
    }

    /** Bytes one texel of format takes on the GPU, packed and depth formats as 32 bits. */
    private static int texelBytes(ChaosGpuTextureFormat format) {
        String name = format.name();
        if (format.isDepth() || name.contains("_")) return PACKED_TEXEL_BYTES;
        int start = 0;
        while (!Character.isDigit(name.charAt(start))) start++;
        int end = start;
        while (end < name.length() && Character.isDigit(name.charAt(end))) end++;
        return format.channels() * Integer.parseInt(name.substring(start, end)) / BITS_PER_BYTE;
    }

    private static boolean isIntegerFormat(String format) {
        String lower = format.toLowerCase(Locale.ROOT);
        return lower.endsWith("ui") || lower.endsWith("i");
    }

    private interface Slider {
        void dragTo(double mouseX, int right);

        void release();
    }

    /** One scrolling column of rows. */
    private final class RowList {
        private final List<Row> rows = new ArrayList<>();
        private int left;
        private int right;
        private int top;
        private int bottom;
        private int contentHeight;
        private double scroll;

        void place(int left, int right, int top, int bottom) {
            this.left = left;
            this.right = right;
            this.top = top;
            this.bottom = bottom;
        }

        void clear() {
            this.rows.clear();
            this.contentHeight = 0;
        }

        void add(Row row, int gap) {
            row.contentTop = this.contentHeight + gap;
            this.rows.add(row);
            this.contentHeight = row.contentTop + row.height();
        }

        void finish() {
            this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
        }

        double maxScroll() {
            return Math.max(0, this.contentHeight - (this.bottom - this.top));
        }

        int rowTop(Row row) {
            return this.top + row.contentTop - (int) this.scroll;
        }

        void render(GuiGraphics graphics, int mouseX, int mouseY) {
            graphics.enableScissor(this.left, this.top, this.right, this.bottom);
            for (Row row : this.rows) {
                int y = this.rowTop(row);
                int rowBottom = y + row.height();
                if (rowBottom <= this.top || y >= this.bottom) continue;
                boolean isWithinRowY = mouseY >= Math.max(y, this.top) && mouseY < Math.min(rowBottom, this.bottom);
                boolean isHovered = row.isClickable() && mouseX >= this.left && mouseX < this.right && isWithinRowY;
                row.render(graphics, this.left, y, this.right - this.left, isHovered);
            }
            graphics.disableScissor();
            renderScrollbar(graphics, PALETTE, this.right + MARGIN, this.top, this.bottom, this.scroll, this.contentHeight);
        }

        boolean click(double mouseX, double mouseY) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            if (isOverScrollbar(mouseX, mouseY, this.right + MARGIN, this.top, this.bottom)) {
                return screen.startScrollbarDrag(mouseY, y -> this.scroll = scrollAt(y, this.top, this.bottom, this.contentHeight));
            }
            boolean isOver = mouseX >= this.left && mouseX < this.right && mouseY >= this.top && mouseY < this.bottom;
            if (!isOver) return false;
            for (Row row : this.rows) {
                int y = this.rowTop(row);
                if (!row.isClickable() || mouseY < y || mouseY >= y + row.height()) continue;
                screen.playClickSound();
                row.onClick(mouseX, mouseY - y, this.right);
                return true;
            }
            return false;
        }

        boolean scrollBy(double mouseX, double amount) {
            if (mouseX < this.left || mouseX >= this.right + SCROLLBAR_SPACE) return false;
            this.scroll = Mth.clamp(this.scroll - amount * SCROLL_STEP, 0.0, this.maxScroll());
            return true;
        }
    }

    private abstract static class Row {
        int contentTop;

        int height() {
            return ROW_HEIGHT;
        }

        boolean isClickable() {
            return false;
        }

        void onClick(double mouseX, double rowY, int right) {
        }

        abstract void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered);
    }

    private final class TitleRow extends Row {
        private final Component summary;

        TitleRow(int nodeCount) {
            MutableComponent summary = Component.translatable("avel.pipeline.summary", nodeCount, AvelPipelineScreen.this.session.edits().edits().size());
            if (AvelPipelineScreen.this.session.edits().isDirty()) summary.append(DETAIL_SEPARATOR).append(Component.translatable("avel.pipeline.unsaved"));
            this.summary = summary;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            screen.renderTitleHeader(graphics, x, y, width, Component.literal(screen.session.packName()), this.summary);
        }
    }

    private final class HeaderRow extends Row {
        private final Component title;
        private final Component detail;

        HeaderRow(Component title, Component detail) {
            this.title = title;
            this.detail = detail;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen.this.renderTitleHeader(graphics, x, y, width, this.title, this.detail);
        }
    }

    private final class SectionRow extends Row {
        private final Component title;

        SectionRow(Component title) {
            this.title = title;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen.this.renderSectionHeader(graphics, x, y, width, this.title, false);
        }
    }

    private final class NoteRow extends Row {
        private final Component text;

        NoteRow(Component text) {
            this.text = text;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            graphics.drawCenteredString(screen.font, screen.fitToWidth(this.text, width), x + width / 2, y + NOTE_TEXT_TOP, color(MUTED));
        }
    }

    private final class TextRow extends Row {
        private final Component text;
        private final int color;

        TextRow(Component text, int color) {
            this.text = text;
            this.color = color;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, false);
            AvelPipelineScreen.this.renderLabel(graphics, x, y, width, this.text, this.color, 0);
        }
    }

    private final class TabRow extends Row {
        private static final Tab[] TABS = Tab.values();

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            int[] widths = this.tabWidths(right - screen.details.left);
            double offset = mouseX - screen.details.left;
            int index = 0;
            while (index < TABS.length - 1 && offset >= widths[index]) offset -= widths[index++];
            screen.showTab(TABS[index]);
        }

        private Component label(Tab tab) {
            return Component.translatable("avel.pipeline.tab." + tab.name().toLowerCase(Locale.ROOT));
        }

        /** Each tab fits its label; the space left over is shared equally. */
        private int[] tabWidths(int width) {
            int[] widths = new int[TABS.length];
            int used = 0;
            for (int i = 0; i < TABS.length; i++) {
                widths[i] = AvelPipelineScreen.this.font.width(this.label(TABS[i])) + 2 * ROW_INSET;
                used += widths[i];
            }
            int spare = Math.max(0, width - used);
            for (int i = 0; i < TABS.length; i++) widths[i] += spare / TABS.length + (i < spare % TABS.length ? 1 : 0);
            return widths;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            int[] widths = this.tabWidths(width);
            int left = x;
            for (int i = 0; i < TABS.length; i++) {
                int tabWidth = widths[i];
                boolean isOpen = TABS[i] == screen.tab;
                graphics.fill(left, y, left + tabWidth - 1, y + ROW_HEIGHT, color(HEADER));
                if (isOpen) graphics.fill(left, y + ROW_HEIGHT - 1, left + tabWidth - 1, y + ROW_HEIGHT, color(ACCENT));
                graphics.drawCenteredString(screen.font, screen.fitToWidth(this.label(TABS[i]), tabWidth - 2 * ROW_INSET), left + tabWidth / 2, y + NOTE_TEXT_TOP, isOpen ? color(ACCENT) : color(TEXT));
                left += tabWidth;
            }
        }
    }

    private final class NodeRow extends Row {
        private final AvelPipelineView.Entry entry;
        private final Component label;
        private final Component flow;

        NodeRow(AvelPipelineView.Entry entry) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            this.entry = entry;
            boolean isSelected = entry.node().id().equals(screen.selectedNode);
            MutableComponent label = Component.empty();
            if (isSelected) label.append(SELECTED_MARKER);
            label.append(entry.node().id());
            if (screen.playerEditCount(entry.node().id()) > 0 || !entry.owners().isEmpty()) label.append(Component.literal(" *").withStyle(style -> style.withColor(color(ACCENT))));
            this.label = label;
            this.flow = Component.translatable("avel.pipeline.flow", String.join(", ", entry.reads()), String.join(", ", entry.writes()));
        }

        @Override
        int height() {
            return ROW_HEIGHT + DETAIL_LINE_HEIGHT;
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen.this.select(this.entry.node().id());
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, this.height(), isHovered);
            if (this.entry.node().id().equals(screen.selectedNode)) renderRowMarker(graphics, PALETTE, x + ROW_INSET, y, this.height());
            MutableComponent value = Component.empty().append(stateLabel(this.entry.state()));
            Double millis = screen.gpuMillis.get(this.entry.node().id());
            if (millis != null) value.append(DETAIL_SEPARATOR).append(Component.translatable("avel.pipeline.gpu_ms", String.format(Locale.ROOT, "%.2f", millis)));
            int valueWidth = screen.renderValue(graphics, x + width, y, value, width / 2, stateColor(this.entry.state()));
            screen.renderLabel(graphics, x, y, width, this.label, stateColor(this.entry.state()), valueWidth);
            screen.renderDetailLine(graphics, x, y + ROW_HEIGHT - NOTE_TEXT_TOP, width, this.flow);
        }
    }

    private final class OwnerRow extends Row {
        private final Component text;

        OwnerRow(String owner) {
            this.text = Component.translatable("avel.pipeline.changed_by", ownerName(owner));
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, false);
            AvelPipelineScreen.this.renderLabel(graphics, x, y, width, this.text, color(MUTED), 0);
        }
    }

    private final class ResetNodeRow extends Row {
        private final String node;
        private final Component label;

        ResetNodeRow(String node, int editCount) {
            this.node = node;
            this.label = Component.translatable("avel.pipeline.your_changes", editCount);
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen.this.session.resetNode(this.node);
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            int linkWidth = screen.renderLink(graphics, x + width, y, Component.translatable("avel.pipeline.reset"), width / 2, true);
            screen.renderLabel(graphics, x, y, width, this.label, color(TEXT), linkWidth);
        }
    }

    private final class EnabledRow extends Row {
        private final AvelGraphNode base;
        private final AvelGraphNode node;
        private final List<AvelGraphEdit> others;

        EnabledRow(AvelGraphNode base, AvelGraphNode node, List<AvelGraphEdit> others) {
            this.base = base;
            this.node = node;
            this.others = others;
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            boolean enable = !this.node.isEnabled();
            AvelGraphOperation operation = enable ? new AvelGraphOperation.Enable(this.node.id()) : new AvelGraphOperation.Disable(this.node.id());
            AvelPipelineScreen.this.commit(operation, enable == this.base.isEnabled(), this.others);
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            renderTickBox(graphics, PALETTE, x + width, y, this.node.isEnabled(), true);
            screen.renderLabel(graphics, x, y, width, Component.translatable("avel.pipeline.enabled"), color(TEXT), TICK_BOX_CONTROL_WIDTH);
        }
    }

    private final class BlendRow extends Row {
        private final AvelGraphNode base;
        private final AvelGraphNode node;
        private final List<AvelGraphEdit> others;
        private final Component value;

        BlendRow(AvelGraphNode base, AvelGraphNode node, List<AvelGraphEdit> others) {
            this.base = base;
            this.node = node;
            this.others = others;
            this.value = blendLabel(rasterOf(node.work()));
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            List<AvelGraphBlend> choices = this.node.work() instanceof AvelGraphWork.SceneDraw ? SCENE_BLENDS : FULLSCREEN_BLENDS;
            AvelGraphRaster raster = rasterOf(this.node.work());
            int current = raster.blendByResource().isEmpty() ? choices.indexOf(raster.blend()) : -1;
            AvelGraphBlend next = choices.get((current + 1) % choices.size());
            AvelGraphNode replaced = this.base.withWork(withRaster(this.node.work(), new AvelGraphRaster(next, Map.of(), raster.depthTest())));
            AvelPipelineScreen.this.commit(new AvelGraphOperation.Replace(replaced), replaced.equals(this.base), this.others);
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            int valueWidth = screen.renderValue(graphics, x + width, y, this.value, width / 2, color(TEXT));
            screen.renderLabel(graphics, x, y, width, Component.translatable("avel.pipeline.blend"), color(TEXT), valueWidth);
        }
    }

    private final class ScaleRow extends Row implements Slider {
        private final AvelGraphNode base;
        private final AvelGraphNode node;
        private final AvelGraphWork.Fullscreen pass;
        private final List<AvelGraphEdit> others;
        private float scale;

        ScaleRow(AvelGraphNode base, AvelGraphNode node, AvelGraphWork.Fullscreen pass, List<AvelGraphEdit> others) {
            this.base = base;
            this.node = node;
            this.pass = pass;
            this.others = others;
            this.scale = pass.viewport().scale();
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            if (!isOverSlider(mouseX, right, NO_SLIDER_TRIM)) return;
            AvelPipelineScreen.this.draggedSlider = this;
            this.dragTo(mouseX, right);
        }

        @Override
        public void dragTo(double mouseX, int right) {
            float steps = Math.round(sliderPosition(mouseX, right, NO_SLIDER_TRIM) * (MAX_SCALE - MIN_SCALE) / SCALE_STEP);
            this.scale = Mth.clamp(MIN_SCALE + steps * SCALE_STEP, MIN_SCALE, MAX_SCALE);
        }

        @Override
        public void release() {
            AvelGraphViewport viewport = this.pass.viewport();
            AvelGraphViewport scaled = new AvelGraphViewport(this.scale, viewport.x(), viewport.y());
            AvelGraphWork.Fullscreen work = new AvelGraphWork.Fullscreen(this.pass.shader(), this.pass.raster(), scaled, this.pass.isWindowed());
            AvelGraphNode replaced = this.base.withWork(work);
            AvelPipelineScreen.this.commit(new AvelGraphOperation.Replace(replaced), replaced.equals(this.base), this.others);
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            double position = (this.scale - MIN_SCALE) / (MAX_SCALE - MIN_SCALE);
            Component value = Component.literal(Math.round(this.scale * 100.0f) + "%");
            boolean isLit = isHovered || screen.draggedSlider == this;
            int controlWidth = screen.renderSlider(graphics, x + width, NO_SLIDER_TRIM, y, value, width / 2, position, true, isLit);
            screen.renderLabel(graphics, x, y, width, Component.translatable("avel.pipeline.scale"), color(TEXT), controlWidth);
        }
    }

    private final class OrderRow extends Row {
        private final String node;
        private final String previous;
        private final String next;
        private final boolean canMoveEarlier;
        private final boolean canMoveLater;
        private int laterLeft;

        OrderRow(String node) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            List<AvelGraphNode> nodes = screen.shownPipeline.nodes();
            int index = nodes.indexOf(screen.shownPipeline.node(node));
            this.node = node;
            this.previous = index > 0 ? nodes.get(index - 1).id() : null;
            this.next = index + 1 < nodes.size() ? nodes.get(index + 1).id() : null;
            this.canMoveEarlier = this.previous != null && screen.session.canMove(node, AvelGraphOperation.Placement.BEFORE, this.previous);
            this.canMoveLater = this.next != null && screen.session.canMove(node, AvelGraphOperation.Placement.AFTER, this.next);
        }

        @Override
        boolean isClickable() {
            return this.canMoveEarlier || this.canMoveLater;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            boolean isLater = mouseX >= this.laterLeft;
            if (isLater && this.canMoveLater) screen.session.put(new AvelGraphOperation.Move(this.node, new AvelGraphPosition.Node(this.next, AvelGraphOperation.Placement.AFTER)));
            else if (!isLater && this.canMoveEarlier) screen.session.put(new AvelGraphOperation.Move(this.node, new AvelGraphPosition.Node(this.previous, AvelGraphOperation.Placement.BEFORE)));
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            int right = x + width;
            int laterWidth = screen.renderLink(graphics, right, y, Component.translatable("avel.pipeline.later"), width / 4, this.canMoveLater);
            this.laterLeft = right - laterWidth;
            int earlierWidth = screen.renderLink(graphics, this.laterLeft, y, Component.translatable("avel.pipeline.earlier"), width / 4, this.canMoveEarlier);
            screen.renderLabel(graphics, x, y, width, Component.translatable("avel.pipeline.order"), color(TEXT), laterWidth + earlierWidth);
        }
    }

    private final class InputRow extends Row {
        private final AvelGraphNode node;
        private final AvelGraphResource.Texture original;
        private final String bound;

        InputRow(AvelGraphNode node, AvelGraphResource.Texture original) {
            this.node = node;
            this.original = original;
            AvelGraphEdit rebind = AvelPipelineScreen.this.session.edits().editOf(new AvelGraphOperation.Rebind(node.id(), original.id(), original.id()).target());
            this.bound = rebind == null ? original.id() : ((AvelGraphOperation.Rebind) rebind.operation()).replacement();
        }

        @Override
        boolean isClickable() {
            return true;
        }

        /** Binds the next texture of the same shape and sampler type, back to the original after the last. */
        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            List<String> candidates = new ArrayList<>();
            for (AvelGraphResource resource : screen.session.base().resources()) {
                if (resource instanceof AvelGraphResource.Texture texture && this.fits(texture)) candidates.add(texture.id());
            }
            String next = candidates.get((candidates.indexOf(this.bound) + 1) % candidates.size());
            AvelGraphOperation.Rebind rebind = new AvelGraphOperation.Rebind(this.node.id(), this.original.id(), next);
            if (next.equals(this.original.id())) screen.session.remove(rebind.target());
            else screen.session.put(rebind);
        }

        private boolean fits(AvelGraphResource.Texture texture) {
            return texture.shape() == this.original.shape() && isIntegerFormat(texture.format()) == isIntegerFormat(this.original.format());
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            boolean isRebound = !this.bound.equals(this.original.id());
            int valueWidth = screen.renderValue(graphics, x + width, y, Component.literal(this.bound), width / 2, isRebound ? color(ACCENT) : color(MUTED));
            screen.renderLabel(graphics, x, y, width, Component.literal(this.original.id()), color(TEXT), valueWidth);
        }
    }

    private final class ParameterRow extends Row implements Slider {
        private final AvelGraphParameter base;
        private final AvelGraphParameter edited;
        private final String label;
        private final List<AvelGraphEdit> others;
        private final Component owners;
        private double value;

        ParameterRow(AvelGraphParameter base, AvelGraphParameter edited, String label, List<AvelGraphEdit> others) {
            this.base = base;
            this.edited = edited;
            this.label = label;
            this.others = others;
            this.value = edited.value();
            String target = new AvelGraphOperation.SetParameter(base.id(), 0.0).target();
            List<Component> owners = new ArrayList<>();
            for (AvelGraphEdit edit : others) {
                if (edit.operation().target().equals(target)) owners.add(ownerName(edit.owner()));
            }
            this.owners = owners.isEmpty() ? null : Component.translatable("avel.pipeline.set_by", ComponentUtils.formatList(owners, Component.literal(", ")));
        }

        private boolean hasRange() {
            return Double.isFinite(this.base.minimum()) && Double.isFinite(this.base.maximum()) && this.base.maximum() > this.base.minimum();
        }

        @Override
        int height() {
            return this.owners == null ? ROW_HEIGHT : ROW_HEIGHT + DETAIL_LINE_HEIGHT;
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            if (this.base.type() == AvelGraphParameter.Type.BOOL) {
                this.commit(this.value == 0.0 ? 1.0 : 0.0);
            } else if (!this.hasRange()) {
                screen.openEntry(this, formatNumber(this.value));
            } else if (isOverSlider(mouseX, right, NO_SLIDER_TRIM)) {
                screen.draggedSlider = this;
                this.dragTo(mouseX, right);
            }
        }

        @Override
        public void dragTo(double mouseX, int right) {
            double span = this.base.maximum() - this.base.minimum();
            double step = this.base.type() == AvelGraphParameter.Type.FLOAT ? span / FLOAT_SLIDER_STEPS : 1.0;
            double steps = Math.round(sliderPosition(mouseX, right, NO_SLIDER_TRIM) * span / step);
            this.value = Mth.clamp(this.base.minimum() + steps * step, this.base.minimum(), this.base.maximum());
            AvelPipelineScreen.this.session.preview(this.edited, this.value);
        }

        @Override
        public void release() {
            this.commit(this.value);
        }

        void commit(double value) {
            this.value = value;
            AvelGraphOperation.SetParameter set = new AvelGraphOperation.SetParameter(this.base.id(), value);
            AvelPipelineScreen.this.commit(set, value == this.base.value(), this.others);
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, this.height(), isHovered);
            int right = x + width;
            boolean isChanged = this.value != this.base.value();
            int labelColor = isChanged ? color(ACCENT) : color(TEXT);
            int controlWidth;
            if (this.base.type() == AvelGraphParameter.Type.BOOL) {
                renderTickBox(graphics, PALETTE, right, y, this.value != 0.0, true);
                controlWidth = TICK_BOX_CONTROL_WIDTH;
            } else if (screen.entry.isOwnedBy(this)) {
                controlWidth = screen.renderSliderEntry(graphics, right, NO_SLIDER_TRIM, y, 0.0);
            } else if (!this.hasRange()) {
                controlWidth = screen.renderValue(graphics, right, y, Component.literal(formatNumber(this.value)), width / 2, color(TEXT));
            } else {
                double position = (this.value - this.base.minimum()) / (this.base.maximum() - this.base.minimum());
                boolean isLit = isHovered || screen.draggedSlider == this;
                controlWidth = screen.renderSlider(graphics, right, NO_SLIDER_TRIM, y, Component.literal(formatNumber(this.value)), width / 2, position, true, isLit);
            }
            screen.renderLabel(graphics, x, y, width, Component.literal(this.label), labelColor, controlWidth);
            if (this.owners != null) screen.renderDetailLine(graphics, x, y + ROW_HEIGHT - NOTE_TEXT_TOP, width, this.owners);
        }
    }

    private final class ResourceRow extends Row {
        private final AvelGraphResource resource;
        private final Component value;
        private final Component detail;

        ResourceRow(AvelGraphResource resource) {
            this.resource = resource;
            AvelPlanInstance active = AvelPipelineScreen.this.session.active();
            int index = active == null ? -1 : active.plan().resourceIndex(resource.id());
            this.value = index < 0 ? Component.translatable("avel.pipeline.state.skipped") : formatAndSize(active, index);
            this.detail = index < 0 ? Component.empty() : memory(active, index);
        }

        private static Component formatAndSize(AvelPlanInstance active, int index) {
            ChaosGpuResource current = active.textures().current(index, active.state());
            ChaosGpuTextureFormat format = active.textures().format(index);
            String name = format == null ? active.plan().resources().get(index).definition().getClass().getSimpleName() : format.name();
            if (!(current instanceof ChaosGpuTexture texture)) return Component.literal(name);
            return Component.literal(name + " " + texture.width() + "\u00D7" + texture.height());
        }

        private static Component memory(AvelPlanInstance active, int index) {
            AvelPlanResource planResource = active.plan().resources().get(index);
            if (planResource.residency() == AvelPlanResource.Residency.HOST) return Component.translatable("avel.pipeline.host_texture");
            MutableComponent detail = Component.translatable("avel.pipeline.memory", String.format(Locale.ROOT, "%.1f", bytes(active, index) / BYTES_PER_MEGABYTE));
            boolean isShared = false;
            for (int texture : planResource.textures()) {
                AvelPlanTexture planTexture = active.plan().textures().get(texture);
                isShared |= planTexture.resources().size() > 1;
            }
            if (isShared) detail.append(DETAIL_SEPARATOR).append(Component.translatable("avel.pipeline.shared"));
            return detail;
        }

        private static double bytes(AvelPlanInstance active, int index) {
            AvelPlanResource planResource = active.plan().resources().get(index);
            ChaosGpuResource current = active.textures().current(index, active.state());
            if (planResource.definition() instanceof AvelGraphResource.Buffer buffer && !(current instanceof ChaosGpuTexture)) {
                return planResource.textures().size() * (double) AvelGraphTextures.storageBytes(buffer.stride());
            }
            ChaosGpuTexture texture = (ChaosGpuTexture) current;
            AvelGraphResource.Texture definition = (AvelGraphResource.Texture) planResource.definition();
            ChaosGpuTextureFormat format = active.textures().format(index);
            double texels = (double) texture.width() * texture.height() * definition.layers();
            double mipFactor = definition.mipLevels() == 1 ? 1.0 : MIP_CHAIN_FACTOR;
            return planResource.textures().size() * texels * texelBytes(format) * mipFactor;
        }

        @Override
        int height() {
            return ROW_HEIGHT + DETAIL_LINE_HEIGHT;
        }

        @Override
        boolean isClickable() {
            return this.resource instanceof AvelGraphResource.Texture;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            screen.selectedResource = this.resource.id().equals(screen.selectedResource) ? null : this.resource.id();
            screen.rebuildRows();
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, this.height(), isHovered);
            if (this.resource.id().equals(screen.selectedResource)) renderRowMarker(graphics, PALETTE, x + ROW_INSET, y, this.height());
            int valueWidth = screen.renderValue(graphics, x + width, y, this.value, width / 2, color(MUTED));
            screen.renderLabel(graphics, x, y, width, Component.literal(this.resource.id()), color(TEXT), valueWidth);
            screen.renderDetailLine(graphics, x, y + ROW_HEIGHT - NOTE_TEXT_TOP, width, this.detail);
        }
    }

    /** Live view of a texture; drawn only while wholly inside the list, as GPU drawing ignores the list's scissor. */
    private final class PreviewRow extends Row {
        private final String resource;

        PreviewRow(String resource) {
            this.resource = resource;
        }

        @Override
        int height() {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            return (screen.details.right - screen.details.left) * 9 / 16 + ROW_HEIGHT;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, this.height(), false);
            screen.renderLabel(graphics, x, y, width, Component.literal(this.resource), color(ACCENT), 0);
            AvelPlanInstance active = screen.session.active();
            int index = active == null ? -1 : active.plan().resourceIndex(this.resource);
            ChaosGpuResource current = index < 0 ? null : active.textures().current(index, active.state());
            ChaosGpuTextureFormat format = index < 0 ? null : active.textures().format(index);
            int areaTop = y + ROW_HEIGHT;
            int areaHeight = this.height() - ROW_HEIGHT - ROW_INSET;
            int areaWidth = width - 2 * ROW_INSET;
            boolean canDraw = current instanceof ChaosGpuTexture && (format == null || !format.isInteger());
            if (!canDraw) {
                graphics.drawCenteredString(screen.font, Component.translatable("avel.pipeline.no_preview"), x + width / 2, areaTop + areaHeight / 2, color(MUTED));
                return;
            }
            if (y < screen.details.top || y + this.height() > screen.details.bottom) return;
            ChaosGpuTexture texture = (ChaosGpuTexture) current;
            float aspect = (float) texture.width() / texture.height();
            int drawWidth = Math.min(areaWidth, Math.round(areaHeight * aspect));
            int drawHeight = Math.min(areaHeight, Math.round(drawWidth / aspect));
            int left = x + ROW_INSET + (areaWidth - drawWidth) / 2;
            AvelMenuPainter.get().paintTexture(graphics, texture, left, areaTop, drawWidth, drawHeight);
        }
    }

    private final class EditRow extends Row {
        private final AvelGraphEdit edit;
        private final Component label;

        EditRow(AvelGraphEdit edit) {
            this.edit = edit;
            this.label = describe(edit);
        }

        @Override
        boolean isClickable() {
            return true;
        }

        @Override
        void onClick(double mouseX, double rowY, int right) {
            AvelPipelineScreen.this.session.remove(this.edit.operation().target());
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, ROW_HEIGHT, isHovered);
            int linkWidth = screen.renderLink(graphics, x + width, y, Component.translatable("avel.pipeline.reset"), width / 3, true);
            screen.renderLabel(graphics, x, y, width, this.label, color(TEXT), linkWidth);
        }
    }

    private final class ProblemRow extends Row {
        private final Component label;
        private final Component reason;

        ProblemRow(Component label, Component reason) {
            this.label = label;
            this.reason = reason;
        }

        @Override
        int height() {
            return ROW_HEIGHT + DETAIL_LINE_HEIGHT;
        }

        @Override
        void render(GuiGraphics graphics, int x, int y, int width, boolean isHovered) {
            AvelPipelineScreen screen = AvelPipelineScreen.this;
            renderRowBackground(graphics, PALETTE, x, y, width, this.height(), false);
            renderRowMarker(graphics, PALETTE, x + ROW_INSET, y, this.height());
            screen.renderLabel(graphics, x, y, width, this.label, color(ERROR), 0);
            screen.renderDetailLine(graphics, x, y + ROW_HEIGHT - NOTE_TEXT_TOP, width, this.reason);
        }
    }

//#if MC >= 1.21.1
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return this.nodes.scrollBy(mouseX, scrollY) || this.details.scrollBy(mouseX, scrollY);
    }
//#else
    //$$ @Override
    //$$ public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        //$$ return this.nodes.scrollBy(mouseX, delta) || this.details.scrollBy(mouseX, delta);
    //$$ }
//#endif
}
