package dev.elifian.avel.common.gui.screen;

import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.ACCENT_LIGHT;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.HEADER;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.MUTED;
import static dev.elifian.avel.common.api.menu.AvelMenuColor.TEXT;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.PALETTE;
import static dev.elifian.avel.common.gui.screen.AvelStyledScreen.color;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.controlLabelColor;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.fitToWidth;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.renderBorder;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.renderControl;
import static dev.elifian.chaoslib.core.screen.ChaosStyledScreen.renderSliderControl;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.avel.common.config.AvelColorProfile;
import dev.elifian.avel.common.config.AvelColorProfile.Deficiency;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorArrangement;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorCorrection;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorDiagnosis;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorModel;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorPair;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorStimulus;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelStaircase;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.core.screen.ChaosFlatButton;
import dev.elifian.chaoslib.core.screen.ChaosTooltips;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.api.gui.ChaosGuiPasses;
//$$ import java.util.stream.Stream;
//$$ import net.minecraft.client.input.InputWithModifiers;
//$$ import net.minecraft.client.input.KeyEvent;
//$$ import net.minecraft.client.input.MouseButtonEvent;
//#endif

public final class AvelColorCalibrationScreen extends Screen {
    private static final int TEST_SURROUND = 0xFF101010;
    private static final int MIN_CAP_SIZE = 10;
    private static final int MAX_CAP_SIZE = 28;
    private static final int[] CAP_COLORS = capColors();
    private static final int PROGRESS_WIDTH = 120;
    private static final int PROGRESS_HEIGHT = 2;
    private static final int TOOLTIP_WIDTH = 200;
    private static final int TOOLTIP_OFFSET = 8;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 11;
    private static final int TITLE_TOP = 8;
    private static final int TEXT_TOP = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_WIDTH = 90;
    private static final int LABEL_INSET = 4;
    private static final int MIN_STIMULUS_SIZE = 80;
    private static final int STIMULUS_TOP = 38;
    private static final int RESERVED_BELOW_STIMULUS = 64;
    private static final int PANEL_GAP = 8;
    private static final int ITEM_SIZE = 18;
    private static final int ITEM_COLUMNS = 8;
    private static final int SAMPLES_WIDTH = ITEM_COLUMNS * ITEM_SIZE;
    private static final int[] SAMPLE_CUBE_COLORS = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF};
    private static final int CUBE_SIZE = 16;
    private static final double CUBE_EDGE = CUBE_SIZE * 0.625;
    private static final double CUBE_HALF_WIDTH = CUBE_EDGE * Math.sqrt(0.5);
    private static final double CUBE_SLANT = CUBE_HALF_WIDTH * Math.sin(Math.toRadians(30.0));
    private static final double CUBE_SIDE_HEIGHT = CUBE_EDGE * Math.cos(Math.toRadians(30.0));
    private static final int CUBE_SUPERSAMPLES = 4;
    private static final float CUBE_LEFT_SHADE = 0.733f;
    private static final float CUBE_RIGHT_SHADE = 0.451f;
    private static final float CUBE_GRAIN = 0.08f;
    private static final int GRAIN_U_PRIME = 0x27D4EB2D;
    private static final int GRAIN_V_PRIME = 0x165667B1;
    private static final int GRAIN_MIX = 0x2C1B3C6D;
    private static final int TEXT_PANEL_WIDTH = 220;
    private static final int SIDE_MARGIN = 16;
    private static final int TUNE_WIDTH = 190;
    private static final int TUNE_GAP = 4;
    private static final int TUNE_ROW = 20 + 4;
    private static final int TUNE_ROWS = 6;
    private static final int PICKER_SQUARE_HEIGHT = 64;
    private static final int PICKER_BAR_HEIGHT = 8;
    // Cyan, where both red-green types see grey: the zone players report missing first.
    private static final float PICKER_START_HUE = 0.5f;
    private static final float NO_HUE = -1.0f;
    private static final Deficiency[] DOCTOR_TYPES = {Deficiency.PROTAN, Deficiency.DEUTAN, Deficiency.TRITAN};
    private static final float[] DOCTOR_SEVERITIES = {0.4f, 0.6f, 0.8f, 1.0f};
    private static final float SEVERITY_MATCH = 0.01f;
    private static final int DOCTOR_MAX_WIDTH = 420;
    private static final int DOCTOR_LABEL_FRACTION = 4;
    private static final float[] BACKGROUND = {0.3f, 0.3f, 0.3f};
    private static final float TEST_NOISE = 0.25f;
    private static final float VERIFY_NOISE = 0.05f;
    private static final float MAX_CONTRAST = 1.0f;
    private static final double[] NORMAL_THRESHOLDS = {AvelColorDiagnosis.NORMAL_L_THRESHOLD, AvelColorDiagnosis.NORMAL_M_THRESHOLD, AvelColorDiagnosis.NORMAL_S_THRESHOLD};
    private static final double START_FRACTION_OF_CEILING = 0.5;
    private static final int MAX_TRIALS_PER_AXIS = 16;
    private static final int MAX_VERIFY_TRIALS = 16;
    private static final int EXPECTED_TRIALS_PER_AXIS = 10;
    private static final int PAIR_TRIALS = 2;
    private static final int EXPRESS_TRIALS = 8;
    private static final int EXPRESS_REFINE_TRIALS = 4;
    private static final int REFINE_REVERSALS = 4;
    private static final int REFINE_TRIALS = 8;
    private static final int GAP_DIRECTIONS = 4;
    private static final int NOT_VISIBLE = -1;
    private static final int OUTSIDE = -2;
    private static final int HOVER_THICKNESS = 2;
    private static final long NOISE_FRAME_MILLIS = 125L;
    private static final long BLANK_MILLIS = 300L;
    private static final float PERCENT = 100.0f;
    private static final int[] ARROW_KEYS = {InputConstants.KEY_UP, InputConstants.KEY_RIGHT, InputConstants.KEY_DOWN, InputConstants.KEY_LEFT};
    private static final int[] EXPRESS_ARROW_KEYS = {InputConstants.KEY_LEFT, InputConstants.KEY_DOWN, InputConstants.KEY_RIGHT};
    private static final double RING_INNER_RADIUS = 0.36;
    private static final int ORIGINAL_PANEL = 0;
    private static final int PROTAN_PANEL = 1;
    private static final int DEUTAN_PANEL = 2;
//#if MC >= 26.3
    //$$ private static final List<ItemStack> SAMPLE_ITEMS = Stream.concat(Items.WOOL.asList().stream().map(ItemStack::new), Stream.of(new ItemStack(Items.REDSTONE), new ItemStack(Items.EMERALD), new ItemStack(Items.POPPY), new ItemStack(Items.SWEET_BERRIES), new ItemStack(Items.CACTUS), new ItemStack(Items.APPLE), new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.SLIME_BALL), new ItemStack(Items.REDSTONE_ORE), new ItemStack(Items.EMERALD_ORE), new ItemStack(Items.COPPER_ORE), new ItemStack(Items.IRON_ORE), new ItemStack(Items.MELON_SLICE))).toList();
//#else
    private static final List<ItemStack> SAMPLE_ITEMS = List.of(new ItemStack(Items.WHITE_WOOL), new ItemStack(Items.ORANGE_WOOL), new ItemStack(Items.MAGENTA_WOOL), new ItemStack(Items.LIGHT_BLUE_WOOL), new ItemStack(Items.YELLOW_WOOL), new ItemStack(Items.LIME_WOOL), new ItemStack(Items.PINK_WOOL), new ItemStack(Items.GRAY_WOOL), new ItemStack(Items.LIGHT_GRAY_WOOL), new ItemStack(Items.CYAN_WOOL), new ItemStack(Items.PURPLE_WOOL), new ItemStack(Items.BLUE_WOOL), new ItemStack(Items.BROWN_WOOL), new ItemStack(Items.GREEN_WOOL), new ItemStack(Items.RED_WOOL), new ItemStack(Items.BLACK_WOOL), new ItemStack(Items.REDSTONE), new ItemStack(Items.EMERALD), new ItemStack(Items.POPPY), new ItemStack(Items.SWEET_BERRIES), new ItemStack(Items.CACTUS), new ItemStack(Items.APPLE), new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.SLIME_BALL), new ItemStack(Items.REDSTONE_ORE), new ItemStack(Items.EMERALD_ORE), new ItemStack(Items.COPPER_ORE), new ItemStack(Items.IRON_ORE), new ItemStack(Items.MELON_SLICE));
//#endif

    private final Screen parent;
    private final Random random = new Random();
    private final AvelColorStimulus stimulus = new AvelColorStimulus();
    private final List<Axis> axes = new ArrayList<>();
    private final List<Axis> verifyAxes = new ArrayList<>();
    private final List<PairTask> pairTasks = new ArrayList<>();
    private final List<RingTask> ringTasks = new ArrayList<>();
    private List<AvelColorPair> confusedPairs;
    private final int[] capPool = new int[AvelColorArrangement.CAPS];
    private final List<Integer> arrangedCaps = new ArrayList<>();
    private AvelColorArrangement.Result arrangement;
    private Phase phase = Phase.TUNE;
    private AvelColorProfile candidate;
    private AvelColorDiagnosis diagnosis;
    private RingTask currentTask;
    private int currentGap;
    private int currentLayoutSeed;
    private long blankUntil;
    private int answeredTrials;
    private int expressTrial;
    private int expressSeed;
    private final int[] expressOrder = {ORIGINAL_PANEL, PROTAN_PANEL, DEUTAN_PANEL};
    private int pickedOriginal;
    private int pickedProtanSimulation;
    private int pickedDeutanSimulation;
    private boolean isRefined;
    private int cubePixelScale;
    private float pickerHue = PICKER_START_HUE;
    private int[][] cubePixels;
    private int expressTrials = EXPRESS_TRIALS;
    private Component verifyResult;
    private ChaosFlatButton compareButton;
    private boolean isComparing;

    public AvelColorCalibrationScreen(Screen parent) {
        super(Component.translatable("avel.calibration.title"));
        this.parent = parent;
        this.candidate = AvelColorCorrection.get().savedProfile();
    }

    @Override
    protected void init() {
        this.clearWidgets();
        this.compareButton = null;
        int bottom = this.height - MARGIN - BUTTON_HEIGHT;
        switch (this.phase) {
            case INTRO -> this.initIntro(bottom);
            case THRESHOLDS, VERIFY -> this.initRing();
            case EXPRESS -> this.addCenteredButton(this.expressTop() + this.expressSize() + PANEL_GAP, text("express.not_sure", this.jumpKeyName()), () -> this.answerExpress(NOT_VISIBLE));
            case ARRANGE -> this.initArrange();
            case TUNE -> this.initTune(bottom);
            case DOCTOR -> this.initDoctor(bottom);
        }
        if (this.phase != Phase.INTRO && this.phase != Phase.TUNE && this.phase != Phase.DOCTOR) {
            this.addButton(this.width - MARGIN - BUTTON_WIDTH, bottom, BUTTON_WIDTH, CommonComponents.GUI_CANCEL, this::onClose);
        }
        this.updatePreview();
    }

    private void initIntro(int bottom) {
        int center = this.width / 2;
        this.addButton(center - BUTTON_WIDTH - PANEL_GAP / 2, bottom, BUTTON_WIDTH, text("start"), this::startTest);
        this.addButton(center + PANEL_GAP / 2, bottom, BUTTON_WIDTH, CommonComponents.GUI_BACK, () -> this.setPhase(Phase.TUNE));
    }

    private void initArrange() {
        int center = this.width / 2;
        int top = this.poolRowTop() + this.capSize() + 2 * PANEL_GAP;
        Component undoLabel = text("palette.undo", this.jumpKeyName());
        boolean isComplete = this.arrangedCaps.size() == AvelColorArrangement.CAPS;
        Component finishLabel = isComplete ? CommonComponents.GUI_DONE : text("palette.skip");
        int buttonWidth = Math.max(this.fittedWidth(undoLabel), this.fittedWidth(finishLabel));
        ChaosFlatButton undo = this.addButton(center - buttonWidth - PANEL_GAP / 2, top, buttonWidth, undoLabel, () -> this.returnCap(this.arrangedCaps.size() - 1));
        undo.active = !this.arrangedCaps.isEmpty();
        this.addButton(center + PANEL_GAP / 2, top, buttonWidth, finishLabel, this::finishArrange);
    }

    private void initDoctor(int bottom) {
        int left = this.doctorLeft() + this.doctorLabelWidth();
        int cellWidth = this.doctorCellWidth();
        int top = this.doctorGridTop();
        for (Deficiency deficiency : DOCTOR_TYPES) {
            for (int column = 0; column < DOCTOR_SEVERITIES.length; column++) {
                float severity = DOCTOR_SEVERITIES[column];
                CalibrationButton cell = this.addChoice(left + column * (cellWidth + TUNE_GAP), top, cellWidth, text("doctor.level." + column),
                        () -> this.applyDoctorDiagnosis(deficiency, severity));
                cell.isSelected = this.isDoctorSelected(deficiency, severity);
                cell.tooltip = text("doctor.term." + deficiency.configName() + "." + column);
            }
            top += TUNE_ROW;
        }
        this.addButton(this.width / 2 - BUTTON_WIDTH / 2, bottom, BUTTON_WIDTH, CommonComponents.GUI_DONE, () -> this.setPhase(Phase.TUNE));
    }

    private boolean isDoctorSelected(Deficiency deficiency, float severity) {
        if (deficiency == Deficiency.TRITAN) return Math.abs(this.candidate.blueYellow() - severity) < SEVERITY_MATCH;
        return this.candidate.redGreenType() == redGreenType(deficiency) && Math.abs(this.candidate.redGreen() - severity) < SEVERITY_MATCH;
    }

    private void applyDoctorDiagnosis(Deficiency deficiency, float severity) {
        float chosen = this.isDoctorSelected(deficiency, severity) ? 0.0f : severity;
        AvelColorProfile.RedGreen type = deficiency == Deficiency.TRITAN ? this.candidate.redGreenType() : redGreenType(deficiency);
        float redGreen = deficiency == Deficiency.TRITAN ? this.candidate.redGreen() : chosen;
        float blueYellow = deficiency == Deficiency.TRITAN ? chosen : this.candidate.blueYellow();
        this.candidate = AvelColorProfile.recommended(type, redGreen, blueYellow, this.candidate.strength());
        this.diagnosis = null;
        this.verifyResult = null;
        this.init();
    }

    private static AvelColorProfile.RedGreen redGreenType(Deficiency deficiency) {
        return deficiency == Deficiency.PROTAN ? AvelColorProfile.RedGreen.PROTAN : AvelColorProfile.RedGreen.DEUTAN;
    }

    private int doctorWidth() {
        return Math.min(this.width - 2 * SIDE_MARGIN - 2 * MARGIN, DOCTOR_MAX_WIDTH);
    }

    private int doctorLeft() {
        return (this.width - this.doctorWidth()) / 2;
    }

    private int doctorLabelWidth() {
        return this.doctorWidth() / DOCTOR_LABEL_FRACTION;
    }

    private int doctorCellWidth() {
        int cells = DOCTOR_SEVERITIES.length;
        return (this.doctorWidth() - this.doctorLabelWidth() - cells * TUNE_GAP) / cells;
    }

    private int doctorIntroLines() {
        return this.font.split(text("doctor.intro"), this.doctorWidth()).size();
    }

    private int doctorGridTop() {
        return TEXT_TOP + (this.doctorIntroLines() + 1) * LINE_HEIGHT + LINE_HEIGHT + TUNE_GAP;
    }

    private void renderDoctor(GuiGraphics graphics) {
        int width = this.doctorWidth();
        int left = this.doctorLeft();
        int gridTop = this.doctorGridTop();
        int bottom = gridTop + DOCTOR_TYPES.length * TUNE_ROW - TUNE_GAP;
        this.renderPanel(graphics, left - MARGIN, TEXT_TOP - MARGIN, width + 2 * MARGIN, bottom - TEXT_TOP + 2 * MARGIN);
        int y = this.renderParagraph(graphics, text("doctor.intro"), left, TEXT_TOP, width, color(TEXT));
        int labelWidth = this.doctorLabelWidth();
        int cellWidth = this.doctorCellWidth();
        int headerTop = y + LINE_HEIGHT;
        for (int column = 0; column < DOCTOR_SEVERITIES.length; column++) {
            int cellLeft = left + labelWidth + column * (cellWidth + TUNE_GAP);
            graphics.drawCenteredString(this.font, text("doctor.column." + column), cellLeft + cellWidth / 2, headerTop, color(MUTED));
        }
        int rowTop = gridTop;
        for (Deficiency deficiency : DOCTOR_TYPES) {
            int labelTop = rowTop + (BUTTON_HEIGHT - this.font.lineHeight) / 2 + 1;
            graphics.drawString(this.font, text("doctor.row." + deficiency.configName()), left, labelTop, color(TEXT));
            rowTop += TUNE_ROW;
        }
    }

    private void initRing() {
        int top = STIMULUS_TOP + this.stimulusSize() + PANEL_GAP;
        this.addCenteredButton(top, text("ring.not_visible", this.jumpKeyName()), () -> this.answerRing(NOT_VISIBLE));
    }

    private void initTune(int bottom) {
        int left = this.tuneLeft();
        int top = this.tuneControlsTop();
        AvelColorProfile.RedGreen[] types = AvelColorProfile.RedGreen.values();
        int typeWidth = (TUNE_WIDTH - types.length * TUNE_GAP) / (types.length + 1);
        CalibrationButton none = this.addChoice(left, top, typeWidth, text("type.none"), () -> this.setCandidate(this.candidate.withRedGreen(0.0f)));
        none.isSelected = this.candidate.redGreen() == 0.0f;
        none.tooltip = text("deficiency.none");
        for (AvelColorProfile.RedGreen type : types) {
            CalibrationButton choice = this.addChoice(left + (type.ordinal() + 1) * (typeWidth + TUNE_GAP), top, typeWidth, text("type." + type.configName()), () -> this.chooseRedGreen(type));
            choice.isSelected = !none.isSelected && type == this.candidate.redGreenType();
            choice.tooltip = redGreenName(type);
        }
        top += TUNE_ROW;
        this.addRenderableWidget(new CalibrationSlider(left, top, TUNE_WIDTH, "red_green", 1.0f, this.candidate.redGreen(), severity -> this.updateCandidate(this.candidate.withRedGreen(severity))));
        top += TUNE_ROW;
        this.addRenderableWidget(new CalibrationSlider(left, top, TUNE_WIDTH, "blue_yellow", 1.0f, this.candidate.blueYellow(), severity -> this.updateCandidate(this.candidate.withBlueYellow(severity))));
        top += TUNE_ROW;
        CalibrationSlider strength = this.addRenderableWidget(new CalibrationSlider(left, top, TUNE_WIDTH, "strength", AvelColorProfile.MAX_STRENGTH, this.candidate.strength(), value -> this.updateCandidate(this.candidate.withStrength(value))));
        strength.tooltip = text("strength.hint");
        top += TUNE_ROW;
        this.addButton(left, top, TUNE_WIDTH, text(this.candidate.isEnabled() ? "correction.on" : "correction.off"),
                () -> this.setCandidate(this.candidate.withEnabled(!this.candidate.isEnabled())));
        top += TUNE_ROW;
        int halfWidth = (TUNE_WIDTH - TUNE_GAP) / 2;
        this.compareButton = this.addButton(left, top, halfWidth, text("compare"), () -> {
        });
        ChaosFlatButton measure = this.addButton(left + halfWidth + TUNE_GAP, top, halfWidth, text("measure"), this::startVerify);
        measure.active = this.candidate.hasLoss();
        this.addButton(SIDE_MARGIN, bottom, BUTTON_WIDTH, text(this.diagnosis == null ? "start" : "redo"),
                () -> this.setPhase(Phase.INTRO));
        this.addChoice(SIDE_MARGIN + BUTTON_WIDTH + TUNE_GAP, bottom, BUTTON_WIDTH, text("doctor"), () -> this.setPhase(Phase.DOCTOR)).tooltip = text("doctor.tooltip");
        int cancelLeft = this.width - SIDE_MARGIN - BUTTON_WIDTH;
        this.addButton(cancelLeft - TUNE_GAP - BUTTON_WIDTH, bottom, BUTTON_WIDTH, text("save"), this::save);
        this.addButton(cancelLeft, bottom, BUTTON_WIDTH, CommonComponents.GUI_CANCEL, this::onClose);
    }

    private int tuneLeft() {
        return SIDE_MARGIN + MARGIN;
    }

    private List<FormattedCharSequence> tuneResult() {
        if (this.diagnosis == null) return List.of();
        Component result = this.diagnosis.hasLoss() ? text("result", this.diagnosisText(this.candidate)) : text("result.none");
        return this.font.split(result, TUNE_WIDTH);
    }

    private List<FormattedCharSequence> tuneDetails() {
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (this.diagnosis != null) {
            Component cones = text("cones", percent(this.diagnosis.lSeverity()), percent(this.diagnosis.mSeverity()), percent(this.diagnosis.sSeverity()));
            lines.addAll(this.font.split(cones, TUNE_WIDTH));
            Component pairs = this.confusedPairs.isEmpty() ? text("pairs.none") : text("pairs.confused", pairNames(this.confusedPairs));
            lines.addAll(this.font.split(pairs, TUNE_WIDTH));
            if (this.arrangement != null) lines.addAll(this.font.split(this.paletteText(this.arrangement), TUNE_WIDTH));
        }
        return lines;
    }

    private int tuneControlsTop() {
        int lines = this.tuneResult().size() + this.tuneDetails().size();
        return lines == 0 ? TEXT_TOP : TEXT_TOP + lines * LINE_HEIGHT + TUNE_GAP;
    }

    private Component jumpKeyName() {
        return this.minecraft.options.keyJump.getTranslatedKeyMessage();
    }

    private ChaosFlatButton addButton(int x, int y, int width, Component label, Runnable action) {
        return this.addRenderableWidget(new ChaosFlatButton(x, y, width, BUTTON_HEIGHT, label, action));
    }

    private ChaosFlatButton addCenteredButton(int y, Component label, Runnable action) {
        int width = this.fittedWidth(label);
        return this.addButton(this.width / 2 - width / 2, y, width, label, action);
    }

    private int fittedWidth(Component label) {
        return Math.max(BUTTON_WIDTH, this.font.width(label) + 2 * LABEL_INSET);
    }

    private void chooseRedGreen(AvelColorProfile.RedGreen type) {
        float redGreen = this.candidate.redGreen();
        if (redGreen == 0.0f) {
            redGreen = this.diagnosis != null && this.diagnosis.redGreen() > 0.0f ? this.diagnosis.redGreen() : DOCTOR_SEVERITIES[0];
        }
        this.setCandidate(this.candidate.withRedGreenType(type).withRedGreen(redGreen));
    }

    private CalibrationButton addChoice(int x, int y, int width, Component label, Runnable action) {
        return this.addRenderableWidget(new CalibrationButton(x, y, width, label, action));
    }

    private void setPhase(Phase phase) {
        this.phase = phase;
        this.init();
    }

    private void setCandidate(AvelColorProfile profile) {
        this.candidate = profile;
        this.init();
    }

    private void updateCandidate(AvelColorProfile profile) {
        this.candidate = profile;
        this.updatePreview();
    }

    private void updatePreview() {
        AvelColorCorrection correction = AvelColorCorrection.get();
        switch (this.phase) {
            case INTRO -> correction.endPreview();
            case TUNE, DOCTOR -> correction.preview(this.isComparing ? AvelColorProfile.NONE : this.candidate);
            case VERIFY -> correction.preview(this.currentTask != null && this.currentTask.correction() != null ? this.currentTask.correction() : AvelColorProfile.NONE);
            default -> correction.preview(AvelColorProfile.NONE);
        }
    }

    private void startTest() {
        this.axes.clear();
        this.axes.add(Axis.of(AvelColorModel.L_CONE, TEST_NOISE, null));
        this.axes.add(Axis.of(AvelColorModel.M_CONE, TEST_NOISE, null));
        this.axes.add(Axis.of(AvelColorModel.S_CONE, TEST_NOISE, null));
        this.pairTasks.clear();
        for (AvelColorPair pair : AvelColorPair.values()) {
            this.pairTasks.add(new PairTask(pair, pair.equalLuminance(TEST_NOISE), TEST_NOISE, null));
        }
        this.ringTasks.clear();
        this.ringTasks.addAll(this.axes);
        this.ringTasks.addAll(this.pairTasks);
        this.answeredTrials = 0;
        this.diagnosis = null;
        this.verifyResult = null;
        this.pickedOriginal = 0;
        this.pickedProtanSimulation = 0;
        this.pickedDeutanSimulation = 0;
        this.expressTrial = 0;
        this.expressTrials = EXPRESS_TRIALS;
        this.isRefined = false;
        this.phase = Phase.THRESHOLDS;
        this.nextRingTrial();
        this.init();
    }

    private void startVerify() {
        this.verifyAxes.clear();
        if (this.candidate.redGreen() > 0.0f) {
            this.addVerifyCone(this.candidate.redGreenType() == AvelColorProfile.RedGreen.PROTAN ? AvelColorModel.L_CONE : AvelColorModel.M_CONE);
        }
        if (this.candidate.blueYellow() > 0.0f) this.addVerifyCone(AvelColorModel.S_CONE);
        this.pairTasks.clear();
        for (AvelColorPair pair : this.confusedPairs == null ? List.of(AvelColorPair.values()) : this.confusedPairs) {
            float[][] colors = pair.natural(VERIFY_NOISE);
            this.pairTasks.add(new PairTask(pair, colors, VERIFY_NOISE, null));
            this.pairTasks.add(new PairTask(pair, colors, VERIFY_NOISE, this.candidate));
        }
        this.ringTasks.clear();
        this.ringTasks.addAll(this.verifyAxes);
        this.ringTasks.addAll(this.pairTasks);
        this.answeredTrials = 0;
        this.phase = Phase.VERIFY;
        this.nextRingTrial();
        this.init();
    }

    private void addVerifyCone(int cone) {
        this.verifyAxes.add(Axis.of(cone, VERIFY_NOISE, null));
        this.verifyAxes.add(Axis.of(cone, VERIFY_NOISE, this.candidate));
    }

    private void nextRingTrial() {
        List<RingTask> open = new ArrayList<>();
        for (RingTask task : this.ringTasks) {
            if (!task.isFinished()) open.add(task);
        }
        if (open.isEmpty()) {
            this.currentTask = null;
            return;
        }
        this.currentTask = open.get(this.random.nextInt(open.size()));
        this.currentGap = this.random.nextInt(GAP_DIRECTIONS);
        this.currentLayoutSeed = this.random.nextInt(Integer.MAX_VALUE);
        this.blankUntil = ChaosClock.millis() + BLANK_MILLIS;
        this.updatePreview();
    }

    private void answerRing(int gap) {
        if (this.currentTask == null || ChaosClock.millis() < this.blankUntil) return;
        this.currentTask.record(gap == this.currentGap);
        this.answeredTrials++;
        this.nextRingTrial();
        if (this.currentTask != null) return;
        if (this.phase == Phase.VERIFY) {
            this.finishVerify();
            return;
        }
        this.confusedPairs = this.pairTasks.stream().filter(task -> !task.isSeen()).map(task -> task.pair).toList();
        this.diagnosis = this.diagnose();
        if (!this.isRefined && this.refineThresholds()) return;
        if (this.diagnosis.redGreen() > 0.0f) {
            this.nextExpressTrial();
            this.setPhase(Phase.EXPRESS);
        } else {
            this.startArrange();
        }
    }

    private boolean refineThresholds() {
        boolean isRedGreenUnclear = this.diagnosis.isRedGreenBorderline();
        boolean isBlueYellowUnclear = this.diagnosis.isBlueYellowBorderline();
        if (!isRedGreenUnclear && !isBlueYellowUnclear) return false;
        this.isRefined = true;
        for (Axis axis : this.axes) {
            boolean isRedGreenAxis = axis != this.axes.get(AvelColorModel.S_CONE);
            if (isRedGreenAxis ? isRedGreenUnclear : isBlueYellowUnclear) {
                axis.staircase.extend(REFINE_REVERSALS, REFINE_TRIALS);
            }
        }
        this.nextRingTrial();
        return this.currentTask != null;
    }

    private AvelColorDiagnosis.ExpressVotes votes() {
        return new AvelColorDiagnosis.ExpressVotes(this.pickedDeutanSimulation, this.pickedProtanSimulation, this.pickedOriginal);
    }

    private AvelColorDiagnosis diagnose() {
        return AvelColorDiagnosis.of(this.axes.get(0).measurement(), this.axes.get(1).measurement(), this.axes.get(2).measurement(), this.votes());
    }

    private void nextExpressTrial() {
        this.expressSeed = this.random.nextInt(Integer.MAX_VALUE);
        for (int index = this.expressOrder.length - 1; index > 0; index--) {
            int swap = this.random.nextInt(index + 1);
            int panel = this.expressOrder[index];
            this.expressOrder[index] = this.expressOrder[swap];
            this.expressOrder[swap] = panel;
        }
        this.blankUntil = ChaosClock.millis() + BLANK_MILLIS;
    }

    private void answerExpress(int position) {
        if (ChaosClock.millis() < this.blankUntil) return;
        if (position != NOT_VISIBLE) {
            switch (this.expressOrder[position]) {
                case PROTAN_PANEL -> this.pickedProtanSimulation++;
                case DEUTAN_PANEL -> this.pickedDeutanSimulation++;
                default -> this.pickedOriginal++;
            }
        }
        this.expressTrial++;
        if (this.expressTrial < this.expressTrials) {
            this.nextExpressTrial();
            return;
        }
        this.diagnosis = this.diagnose();
        if (this.expressTrials == EXPRESS_TRIALS && this.diagnosis.isExpressBorderline(this.votes())) {
            this.expressTrials += EXPRESS_REFINE_TRIALS;
            this.nextExpressTrial();
            return;
        }
        this.startArrange();
    }

    private void finishDiagnosis() {
        this.candidate = this.diagnosis.profile();
        this.setPhase(Phase.TUNE);
    }

    private void startArrange() {
        this.arrangement = null;
        this.arrangedCaps.clear();
        for (int slot = 0; slot < this.capPool.length; slot++) this.capPool[slot] = slot + 1;
        for (int slot = this.capPool.length - 1; slot > 0; slot--) {
            int swap = this.random.nextInt(slot + 1);
            int cap = this.capPool[slot];
            this.capPool[slot] = this.capPool[swap];
            this.capPool[swap] = cap;
        }
        this.setPhase(Phase.ARRANGE);
    }

    private void placeCap(int cap) {
        this.arrangedCaps.add(cap);
        this.init();
    }

    private void returnCap(int position) {
        this.arrangedCaps.remove(position);
        this.init();
    }

    private void finishArrange() {
        if (this.arrangedCaps.size() == AvelColorArrangement.CAPS) {
            this.arrangement = AvelColorArrangement.score(this.arrangedCaps.stream().mapToInt(Integer::intValue).toArray());
        }
        this.finishDiagnosis();
    }

    private Component paletteText(AvelColorArrangement.Result result) {
        return text("palette.result", text("palette.type." + result.type().key()), String.format(Locale.ROOT, "%+.0f", result.angle()), String.format(Locale.ROOT, "%.1f", result.confusionIndex()));
    }

    private void finishVerify() {
        MutableComponent result = Component.empty();
        for (int pair = 0; pair < this.verifyAxes.size(); pair += 2) {
            double without = this.verifyAxes.get(pair).staircase.threshold();
            double with = this.verifyAxes.get(pair + 1).staircase.threshold();
            String ratio = String.format(Locale.ROOT, "%.1f", without / with);
            String axis = this.verifyAxes.get(pair).cone == AvelColorModel.S_CONE ? "verify.axis.blue_yellow" : "verify.axis.red_green";
            if (pair > 0) result.append("\n");
            result.append(text("verify.result", text(axis), contrastPercent(without), contrastPercent(with), ratio));
        }
        int seenWithout = 0;
        int seenWith = 0;
        List<AvelColorPair> stillConfused = new ArrayList<>();
        for (PairTask task : this.pairTasks) {
            if (task.correction == null && task.isSeen()) seenWithout++;
            if (task.correction != null && task.isSeen()) seenWith++;
            if (task.correction != null && !task.isSeen()) stillConfused.add(task.pair);
        }
        if (!this.pairTasks.isEmpty()) {
            if (!result.getSiblings().isEmpty()) result.append("\n");
            result.append(text("verify.pairs", seenWithout, seenWith, this.pairTasks.size() / 2));
            if (!stillConfused.isEmpty()) result.append("\n").append(text("pairs.confused", pairNames(stillConfused)));
        }
        this.verifyResult = result;
        this.setPhase(Phase.TUNE);
    }

    private void save() {
        AvelColorCorrection.get().save(this.candidate);
        this.onClose();
    }

    @Override
    public void onClose() {
        AvelColorCorrection.get().endPreview();
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void removed() {
        AvelColorCorrection.get().endPreview();
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean keyPressed(KeyEvent event) {
        //$$ int keyCode = event.key();
//#else
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
//#endif
        Options options = this.minecraft.options;
        if (this.phase == Phase.THRESHOLDS || this.phase == Phase.VERIFY) {
            KeyMapping[] gapKeys = {options.keyUp, options.keyRight, options.keyDown, options.keyLeft};
            for (int direction = 0; direction < GAP_DIRECTIONS; direction++) {
                if (keyCode == ARROW_KEYS[direction] || gapKeys[direction].matches(keyCode, scanCode)) {
                    this.answerRing(direction);
                    return true;
                }
            }
            if (options.keyJump.matches(keyCode, scanCode)) {
                this.answerRing(NOT_VISIBLE);
                return true;
            }
        }
        if (this.phase == Phase.EXPRESS) {
            KeyMapping[] pictureKeys = {options.keyLeft, options.keyDown, options.keyRight};
            for (int position = 0; position < this.expressOrder.length; position++) {
                boolean isExpressKey = keyCode == EXPRESS_ARROW_KEYS[position] || pictureKeys[position].matches(keyCode, scanCode) || options.keyHotbarSlots[position].matches(keyCode, scanCode);
                if (isExpressKey) {
                    this.answerExpress(position);
                    return true;
                }
            }
            if (options.keyJump.matches(keyCode, scanCode)) {
                this.answerExpress(NOT_VISIBLE);
                return true;
            }
        }
        if (this.phase == Phase.ARRANGE && !this.arrangedCaps.isEmpty() && options.keyJump.matches(keyCode, scanCode)) {
            this.returnCap(this.arrangedCaps.size() - 1);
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
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (this.phase == Phase.EXPRESS) {
                int picture = this.expressPictureAt(mouseX, mouseY);
                if (picture != OUTSIDE) {
                    this.answerExpress(picture);
                    return true;
                }
            }
            if (this.phase == Phase.ARRANGE) {
                int position = this.arrangedCapAt(mouseX, mouseY);
                if (position != OUTSIDE) {
                    this.returnCap(position);
                    return true;
                }
                int cap = this.poolCapAt(mouseX, mouseY);
                if (cap != OUTSIDE) {
                    this.placeCap(cap);
                    return true;
                }
            }
            if (this.phase == Phase.THRESHOLDS || this.phase == Phase.VERIFY) {
                int side = this.ringSideAt(mouseX, mouseY);
                if (side != OUTSIDE) {
                    this.answerRing(side);
                    return true;
                }
            }
            if (this.phase == Phase.TUNE) {
                float hue = this.pickerHueAt(mouseX, mouseY);
                if (hue != NO_HUE) {
                    this.pickerHue = hue;
                    return true;
                }
            }
        }
        if (this.compareButton != null && this.compareButton.isMouseOver(mouseX, mouseY)) {
            this.isComparing = true;
            this.updatePreview();
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
//#if MC >= 26.3
    //$$ public boolean mouseReleased(MouseButtonEvent event) {
//#else
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
//#endif
        if (this.isComparing) {
            this.isComparing = false;
            this.updatePreview();
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
//#if MC >= 26.3
    //$$ public void extractRenderState(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#endif
        this.renderScreenBackground(graphics, mouseX, mouseY, partialTick);
        switch (this.phase) {
            case INTRO -> this.renderIntro(graphics);
            case THRESHOLDS, VERIFY -> this.renderRing(graphics, mouseX, mouseY);
            case EXPRESS -> this.renderExpress(graphics, mouseX, mouseY);
            case TUNE -> this.renderTune(graphics);
            case DOCTOR -> this.renderDoctor(graphics);
            case ARRANGE -> this.renderArrange(graphics, mouseX, mouseY);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, TITLE_TOP, color(ACCENT_LIGHT));
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    private void renderScreenBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        switch (this.phase) {
            case INTRO -> this.renderBlurredWorld(graphics, mouseX, mouseY, partialTick);
            case TUNE, DOCTOR -> {
                if (this.minecraft.level == null) graphics.fill(0, 0, this.width, this.height, TEST_SURROUND);
                else this.renderBlurredWorld(graphics, mouseX, mouseY, partialTick);
            }
            default -> graphics.fill(0, 0, this.width, this.height, TEST_SURROUND);
        }
    }

    private void renderBlurredWorld(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#if MC >= 1.21.1
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
//#else
        //$$ super.renderBackground(graphics);
//#endif
    }

    private void renderIntro(GuiGraphics graphics) {
        int width = Math.min(this.width - 4 * MARGIN, 2 * TEXT_PANEL_WIDTH);
        int left = (this.width - width) / 2;
        AvelColorProfile saved = AvelColorCorrection.get().savedProfile();
        int lines = this.font.split(text("intro"), width).size() + this.font.split(text("intro.conditions"), width).size() + 1;
        if (saved.hasLoss()) lines += this.font.split(text("current", this.diagnosisText(saved)), width).size() + 1;
        this.renderPanel(graphics, left - MARGIN, TEXT_TOP - MARGIN, width + 2 * MARGIN, lines * LINE_HEIGHT + 2 * MARGIN);
        int y = this.renderParagraph(graphics, text("intro"), left, TEXT_TOP, width, color(TEXT));
        y = this.renderParagraph(graphics, text("intro.conditions"), left, y + LINE_HEIGHT, width, color(MUTED));
        if (saved.hasLoss()) {
            this.renderParagraph(graphics, text("current", this.diagnosisText(saved)), left, y + LINE_HEIGHT, width, color(TEXT));
        }
    }

    private void renderRing(GuiGraphics graphics, int mouseX, int mouseY) {
        Options options = this.minecraft.options;
        graphics.drawCenteredString(this.font, text("ring.instruction", options.keyUp.getTranslatedKeyMessage(), options.keyLeft.getTranslatedKeyMessage(), options.keyDown.getTranslatedKeyMessage(), options.keyRight.getTranslatedKeyMessage()), this.width / 2, TEXT_TOP, color(MUTED));
        int expected = 0;
        for (RingTask task : this.ringTasks) expected += task.expectedTrials();
        this.renderProgress(graphics, this.answeredTrials, Math.max(expected, this.answeredTrials + 1));
        if (this.isRefined && this.phase == Phase.THRESHOLDS) this.renderRefiningNote(graphics);
        int size = this.stimulusSize();
        int left = this.stimulusLeft();
        this.renderFrame(graphics, left, STIMULUS_TOP, size, color(MUTED));
        int thickness = HOVER_THICKNESS;
        int right = left + size;
        int bottom = STIMULUS_TOP + size;
        int hover = color(ACCENT);
        switch (this.ringSideAt(mouseX, mouseY)) {
            case 0 -> graphics.fill(left - thickness, STIMULUS_TOP - thickness, right + thickness, STIMULUS_TOP, hover);
            case 1 -> graphics.fill(right, STIMULUS_TOP - thickness, right + thickness, bottom + thickness, hover);
            case 2 -> graphics.fill(left - thickness, bottom, right + thickness, bottom + thickness, hover);
            case 3 -> graphics.fill(left - thickness, STIMULUS_TOP - thickness, left, bottom + thickness, hover);
            case NOT_VISIBLE -> {
                graphics.fill(left - thickness, STIMULUS_TOP - thickness, right + thickness, STIMULUS_TOP, hover);
                graphics.fill(left - thickness, bottom, right + thickness, bottom + thickness, hover);
                graphics.fill(left - thickness, STIMULUS_TOP, left, bottom, hover);
                graphics.fill(right, STIMULUS_TOP, right + thickness, bottom, hover);
            }
            default -> {
            }
        }
        if (this.currentTask == null || ChaosClock.millis() < this.blankUntil) return;
        float gapAngle = (float) (Math.PI / 2.0 - this.currentGap * Math.PI / 2.0);
        AvelColorStimulus.Ring ring = this.currentTask.ring(this.currentLayoutSeed, gapAngle);
        this.paintStimulus(graphics, () -> this.stimulus.drawRing(this.viewport(left, STIMULUS_TOP, size), ring, (int) (ChaosClock.millis() / NOISE_FRAME_MILLIS)));
    }

    private void renderExpress(GuiGraphics graphics, int mouseX, int mouseY) {
        Options options = this.minecraft.options;
        graphics.drawCenteredString(this.font, text("express.instruction", options.keyHotbarSlots[0].getTranslatedKeyMessage(), options.keyHotbarSlots[1].getTranslatedKeyMessage(), options.keyHotbarSlots[2].getTranslatedKeyMessage()), this.width / 2, TEXT_TOP, color(MUTED));
        this.renderProgress(graphics, this.expressTrial, this.expressTrials);
        if (this.expressTrials > EXPRESS_TRIALS) this.renderRefiningNote(graphics);
        int size = this.expressSize();
        int hovered = this.expressPictureAt(mouseX, mouseY);
        for (int position = 0; position < this.expressOrder.length; position++) {
            int frameColor = position == hovered ? color(ACCENT) : color(MUTED);
            this.renderFrame(graphics, this.expressLeft(position), this.expressTop(), size, frameColor);
        }
        if (ChaosClock.millis() < this.blankUntil) return;
        this.paintStimulus(graphics, () -> {
            for (int position = 0; position < this.expressOrder.length; position++) {
                float[] simulation = switch (this.expressOrder[position]) {
                    case PROTAN_PANEL -> AvelColorModel.redGreenSimulation(AvelColorProfile.RedGreen.PROTAN, 1.0f);
                    case DEUTAN_PANEL -> AvelColorModel.redGreenSimulation(AvelColorProfile.RedGreen.DEUTAN, 1.0f);
                    default -> AvelColorModel.redGreenSimulation(AvelColorProfile.RedGreen.DEUTAN, 0.0f);
                };
                this.stimulus.drawMosaic(this.viewport(this.expressLeft(position), this.expressTop(), size), this.expressSeed, simulation);
            }
        });
    }

    private void renderArrange(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawCenteredString(this.font, text("palette.instruction"), this.width / 2, TEXT_TOP, color(MUTED));
        this.renderProgress(graphics, this.arrangedCaps.size(), AvelColorArrangement.CAPS);
        int size = this.capSize();
        int rowTop = this.arrangedRowTop();
        int poolTop = this.poolRowTop();
        this.renderCap(graphics, this.capLeft(0), rowTop, 0, color(MUTED));
        int hoveredPosition = this.arrangedCapAt(mouseX, mouseY);
        for (int position = 0; position < AvelColorArrangement.CAPS; position++) {
            int left = this.capLeft(position + 1);
            if (position < this.arrangedCaps.size()) {
                this.renderCap(graphics, left, rowTop, this.arrangedCaps.get(position), position == hoveredPosition ? color(ACCENT) : TEST_SURROUND);
            }
            else this.renderFrame(graphics, left, rowTop, size, color(HEADER));
        }
        int hoveredCap = this.poolCapAt(mouseX, mouseY);
        for (int slot = 0; slot < this.capPool.length; slot++) {
            int cap = this.capPool[slot];
            if (!this.arrangedCaps.contains(cap)) {
                this.renderCap(graphics, this.capLeft(slot + 1), poolTop, cap, cap == hoveredCap ? color(ACCENT) : TEST_SURROUND);
            }
        }
    }

    private void renderCap(GuiGraphics graphics, int left, int top, int cap, int frameColor) {
        int size = this.capSize();
        this.renderFrame(graphics, left, top, size, frameColor);
        graphics.fill(left, top, left + size, top + size, CAP_COLORS[cap]);
    }

    private void renderTune(GuiGraphics graphics) {
        int left = this.tuneLeft();
        int controlsBottom = this.tuneControlsTop() + TUNE_ROWS * TUNE_ROW - TUNE_GAP;
        List<FormattedCharSequence> verify = this.verifyResult == null ? List.of() : this.font.split(this.verifyResult, TUNE_WIDTH);
        int contentBottom = verify.isEmpty() ? controlsBottom : controlsBottom + TUNE_GAP + verify.size() * LINE_HEIGHT;
        this.renderPanel(graphics, SIDE_MARGIN, TEXT_TOP - MARGIN, TUNE_WIDTH + 2 * MARGIN, contentBottom - TEXT_TOP + 2 * MARGIN);
        int y = TEXT_TOP;
        for (FormattedCharSequence line : this.tuneResult()) {
            graphics.drawString(this.font, line, left, y, color(TEXT));
            y += LINE_HEIGHT;
        }
        for (FormattedCharSequence line : this.tuneDetails()) {
            graphics.drawString(this.font, line, left, y, color(MUTED));
            y += LINE_HEIGHT;
        }
        y = controlsBottom + TUNE_GAP;
        for (FormattedCharSequence line : verify) {
            graphics.drawString(this.font, line, left, y, color(TEXT));
            y += LINE_HEIGHT;
        }
        int gridLeft = this.samplesLeft();
        int gridTop = TEXT_TOP + LINE_HEIGHT + MARGIN / 2;
        this.renderPanel(graphics, gridLeft - MARGIN, TEXT_TOP - MARGIN, SAMPLES_WIDTH + 2 * MARGIN, this.samplesBottom() - TEXT_TOP + MARGIN);
        graphics.drawString(this.font, text("samples"), gridLeft, TEXT_TOP, color(ACCENT));
        for (int index = 0; index < SAMPLE_ITEMS.size(); index++) {
            int itemLeft = gridLeft + index % ITEM_COLUMNS * ITEM_SIZE + 1;
            int itemTop = gridTop + index / ITEM_COLUMNS * ITEM_SIZE + 1;
            graphics.renderItem(SAMPLE_ITEMS.get(index), itemLeft, itemTop);
        }
        this.renderCubes(graphics, gridLeft, gridTop);
        this.renderPicker(graphics);
    }

    private int samplesLeft() {
        return this.width - SIDE_MARGIN - MARGIN - SAMPLES_WIDTH;
    }

    private int samplesBottom() {
        int rows = (SAMPLE_ITEMS.size() + SAMPLE_CUBE_COLORS.length + ITEM_COLUMNS - 1) / ITEM_COLUMNS;
        return TEXT_TOP + LINE_HEIGHT + MARGIN / 2 + rows * ITEM_SIZE + MARGIN;
    }

    private int pickerSquareTop() {
        return this.samplesBottom() + PANEL_GAP + MARGIN + LINE_HEIGHT + MARGIN / 2;
    }

    private int pickerBarTop() {
        return this.pickerSquareTop() + PICKER_SQUARE_HEIGHT + TUNE_GAP;
    }

    private float pickerHueAt(double mouseX, double mouseY) {
        int left = this.samplesLeft();
        int barTop = this.pickerBarTop();
        if (mouseX < left || mouseX >= left + SAMPLES_WIDTH || mouseY < barTop || mouseY >= barTop + PICKER_BAR_HEIGHT) return NO_HUE;
        return Mth.clamp((float) (mouseX - left) / (SAMPLES_WIDTH - 1), 0.0f, 1.0f);
    }

    /** An HSV hue bar and saturation-value square like a colour picker's, drawn per physical pixel column so it shows the full ramp the correction gets. */
    private void renderPicker(GuiGraphics graphics) {
        int left = this.samplesLeft();
        int squareTop = this.pickerSquareTop();
        int barTop = this.pickerBarTop();
        int labelTop = squareTop - LINE_HEIGHT - MARGIN / 2;
        this.renderPanel(graphics, left - MARGIN, labelTop - MARGIN, SAMPLES_WIDTH + 2 * MARGIN, barTop + PICKER_BAR_HEIGHT - labelTop + 2 * MARGIN);
        graphics.drawString(this.font, text("picker"), left, labelTop, color(ACCENT));
        int pixelScale = (int) this.minecraft.getWindow().getGuiScale();
        int columns = SAMPLES_WIDTH * pixelScale;
        pushScale(graphics, 1.0F / pixelScale);
        for (int column = 0; column < columns; column++) {
            float position = column / (columns - 1.0f);
            int x = left * pixelScale + column;
            // Vertex colours blend in encoded RGB, which is exactly how HSV value scales a colour.
            graphics.fillGradient(x, squareTop * pixelScale, x + 1, (squareTop + PICKER_SQUARE_HEIGHT) * pixelScale, 0xFF000000 | Mth.hsvToRgb(this.pickerHue, position, 1.0f), 0xFF000000);
            graphics.fill(x, barTop * pixelScale, x + 1, (barTop + PICKER_BAR_HEIGHT) * pixelScale, 0xFF000000 | Mth.hsvToRgb(position, 1.0f, 1.0f));
        }
        popScale(graphics);
        int marker = left + Math.round(this.pickerHue * (SAMPLES_WIDTH - 1));
        renderBorder(graphics, marker - 1, barTop - 1, marker + 2, barTop + PICKER_BAR_HEIGHT + 1, color(TEXT));
    }

    private void renderCubes(GuiGraphics graphics, int gridLeft, int gridTop) {
        int pixelScale = (int) this.minecraft.getWindow().getGuiScale();
        if (pixelScale != this.cubePixelScale) {
            this.cubePixelScale = pixelScale;
            this.cubePixels = Arrays.stream(SAMPLE_CUBE_COLORS).mapToObj(color -> cubePixels(color, pixelScale)).toArray(int[][]::new);
        }
        pushScale(graphics, 1.0F / pixelScale);
        for (int cube = 0; cube < SAMPLE_CUBE_COLORS.length; cube++) {
            int index = SAMPLE_ITEMS.size() + cube;
            int left = (gridLeft + index % ITEM_COLUMNS * ITEM_SIZE + 1) * pixelScale;
            int top = (gridTop + index / ITEM_COLUMNS * ITEM_SIZE + 1) * pixelScale;
            renderCube(graphics, left, top, CUBE_SIZE * pixelScale, this.cubePixels[cube]);
        }
        popScale(graphics);
    }

    private static void popScale(GuiGraphics graphics) {
//#if MC >= 26.3
        //$$ graphics.pose().popMatrix();
//#else
        graphics.pose().popPose();
//#endif
    }

    private static void renderCube(GuiGraphics graphics, int left, int top, int size, int[] pixels) {
        for (int y = 0; y < size; y++) {
            int x = 0;
            while (x < size) {
                int color = pixels[y * size + x];
                int end = x + 1;
                while (end < size && pixels[y * size + end] == color) end++;
                if (color != 0) graphics.fill(left + x, top + y, left + end, top + y + 1, color);
                x = end;
            }
        }
    }

    private static int[] cubePixels(int color, int pixelScale) {
        int size = CUBE_SIZE * pixelScale;
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) pixels[y * size + x] = cubePixel(color, x, y, pixelScale);
        }
        return pixels;
    }

    private static int cubePixel(int color, int x, int y, int pixelScale) {
        int samples = CUBE_SUPERSAMPLES * CUBE_SUPERSAMPLES;
        int covered = 0;
        int red = 0;
        int green = 0;
        int blue = 0;
        for (int sample = 0; sample < samples; sample++) {
            double sampleX = (x + (sample % CUBE_SUPERSAMPLES + 0.5) / CUBE_SUPERSAMPLES) / pixelScale - CUBE_SIZE / 2.0;
            double sampleY = (y + (sample / CUBE_SUPERSAMPLES + 0.5) / CUBE_SUPERSAMPLES) / pixelScale - CUBE_SIZE / 2.0;
            int texel = cubeSample(color, sampleX, sampleY);
            if (texel != 0) {
                covered++;
                red += texel >> 16 & 0xFF;
                green += texel >> 8 & 0xFF;
                blue += texel & 0xFF;
            }
        }
        if (covered == 0) return 0;
        int alpha = Math.round(255.0f * covered / samples);
        return alpha << 24 | red / covered << 16 | green / covered << 8 | blue / covered;
    }

    private static int cubeSample(int color, double x, double y) {
        double topY = (y + CUBE_SIDE_HEIGHT / 2.0) / CUBE_SLANT;
        double topU = (topY - x / CUBE_HALF_WIDTH) / 2.0;
        double topV = (topY + x / CUBE_HALF_WIDTH) / 2.0;
        if (isInsideFace(topU) && isInsideFace(topV)) return cubeTexel(color, topU, topV, 1.0f);
        boolean isLeftSide = x < 0.0;
        double sideU = (isLeftSide ? x + CUBE_HALF_WIDTH / 2.0 : x - CUBE_HALF_WIDTH / 2.0) / CUBE_HALF_WIDTH;
        double sideY = y - CUBE_SLANT / 2.0;
        double sideV = (isLeftSide ? sideY - sideU * CUBE_SLANT : sideY + sideU * CUBE_SLANT) / CUBE_SIDE_HEIGHT;
        if (isInsideFace(sideU) && isInsideFace(sideV)) {
            return cubeTexel(color, sideU, sideV, isLeftSide ? CUBE_LEFT_SHADE : CUBE_RIGHT_SHADE);
        }
        return 0;
    }

    private static boolean isInsideFace(double offset) {
        return Math.abs(offset) <= 0.5;
    }

    private static int cubeTexel(int color, double u, double v, float faceShade) {
        int texelU = Math.min((int) ((u + 0.5) * CUBE_SIZE), CUBE_SIZE - 1);
        int texelV = Math.min((int) ((v + 0.5) * CUBE_SIZE), CUBE_SIZE - 1);
        int hash = texelU * GRAIN_U_PRIME ^ texelV * GRAIN_V_PRIME;
        hash = (hash ^ hash >>> 15) * GRAIN_MIX;
        float grain = ((hash ^ hash >>> 12) & 0xFF) / 255.0f;
        return shade(color, faceShade * (1.0f - CUBE_GRAIN * grain));
    }

    private static int shade(int color, float factor) {
        int red = Math.round((color >> 16 & 0xFF) * factor);
        int green = Math.round((color >> 8 & 0xFF) * factor);
        int blue = Math.round((color & 0xFF) * factor);
        return color & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private void renderPanel(GuiGraphics graphics, int left, int top, int width, int height) {
        graphics.fill(left, top, left + width, top + height, color(HEADER));
    }

    private void renderFrame(GuiGraphics graphics, int left, int top, int size, int color) {
        renderBorder(graphics, left - 1, top - 1, left + size + 1, top + size + 1, color);
    }

    private void renderProgress(GuiGraphics graphics, int done, int total) {
        int left = (this.width - PROGRESS_WIDTH) / 2;
        int top = this.height - MARGIN - BUTTON_HEIGHT / 2;
        graphics.fill(left, top, left + PROGRESS_WIDTH, top + PROGRESS_HEIGHT, color(HEADER));
        graphics.fill(left, top, left + PROGRESS_WIDTH * done / total, top + PROGRESS_HEIGHT, color(ACCENT));
        graphics.drawCenteredString(this.font, text("progress", done + 1, total), this.width / 2, top - this.font.lineHeight - 2, color(MUTED));
    }

    private void renderRefiningNote(GuiGraphics graphics) {
        int top = this.height - MARGIN - BUTTON_HEIGHT / 2 - 2 * (this.font.lineHeight + 2);
        graphics.drawCenteredString(this.font, text("refining"), this.width / 2, top, color(TEXT));
    }

    private int renderParagraph(GuiGraphics graphics, Component text, int left, int top, int width, int color) {
        int y = top;
        for (FormattedCharSequence line : this.font.split(text, width)) {
            graphics.drawString(this.font, line, left, y, color);
            y += LINE_HEIGHT;
        }
        return y;
    }

    private void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        for (GuiEventListener child : this.children()) {
            Component tooltip = child instanceof CalibrationButton button && button.isHovered() ? button.tooltip : child instanceof CalibrationSlider slider && slider.isHovered() ? slider.tooltip : null;
            if (tooltip != null) {
                ChaosTooltips.draw(graphics, this.font, AvelStyledScreen.PALETTE, this.font.split(tooltip, TOOLTIP_WIDTH), mouseX + TOOLTIP_OFFSET, mouseY + TOOLTIP_OFFSET, ChaosTooltips.SCREEN_Z);
                return;
            }
        }
    }

    private Component diagnosisText(AvelColorProfile profile) {
        if (!profile.hasLoss()) return text("deficiency.none");
        Component redGreen = text("diagnosis", redGreenName(profile.redGreenType()), percent(profile.redGreen()));
        Component blueYellow = text("diagnosis", text("deficiency.tritan"), percent(profile.blueYellow()));
        if (profile.blueYellow() <= 0.0f) return redGreen;
        if (profile.redGreen() <= 0.0f) return blueYellow;
        return text("diagnosis.combined", redGreen, blueYellow);
    }

    private int stimulusSize() {
        int available = Math.min(this.height - STIMULUS_TOP - RESERVED_BELOW_STIMULUS, this.width - 2 * MARGIN);
        return Math.max(MIN_STIMULUS_SIZE, available);
    }

    private int stimulusLeft() {
        return (this.width - this.stimulusSize()) / 2;
    }

    private int ringSideAt(double mouseX, double mouseY) {
        int size = this.stimulusSize();
        double dx = mouseX - this.stimulusLeft() - size / 2.0;
        double dy = mouseY - STIMULUS_TOP - size / 2.0;
        if (Math.abs(dx) > size / 2.0 || Math.abs(dy) > size / 2.0) return OUTSIDE;
        if (Math.hypot(dx, dy) < RING_INNER_RADIUS * size / 2.0) return NOT_VISIBLE;
        if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? 1 : 3;
        return dy < 0 ? 0 : 2;
    }

    private int expressPictureAt(double mouseX, double mouseY) {
        int size = this.expressSize();
        int top = this.expressTop();
        for (int position = 0; position < this.expressOrder.length; position++) {
            int left = this.expressLeft(position);
            if (mouseX >= left && mouseX < left + size && mouseY >= top && mouseY < top + size) return position;
        }
        return OUTSIDE;
    }

    private int expressSize() {
        int byWidth = (this.width - 2 * MARGIN - 2 * PANEL_GAP) / this.expressOrder.length;
        return Math.max(MIN_STIMULUS_SIZE / 2, Math.min(byWidth, this.height - STIMULUS_TOP - RESERVED_BELOW_STIMULUS));
    }

    private int expressTop() {
        return STIMULUS_TOP;
    }

    private int expressLeft(int position) {
        int size = this.expressSize();
        int total = this.expressOrder.length * size + (this.expressOrder.length - 1) * PANEL_GAP;
        return (this.width - total) / 2 + position * (size + PANEL_GAP);
    }

    private AvelColorStimulus.Viewport viewport(int x, int y, int size) {
        double scale = this.minecraft.getWindow().getGuiScale();
        RenderTarget main = this.minecraft.getMainRenderTarget();
        int pixelSize = (int) Math.round(size * scale);
        int pixelX = (int) Math.round(x * scale);
        int pixelY = main.height - (int) Math.round(y * scale) - pixelSize;
        return new AvelColorStimulus.Viewport(pixelX, pixelY, pixelSize, pixelSize);
    }

    private static Component redGreenName(AvelColorProfile.RedGreen type) {
        return text("deficiency." + type.configName());
    }

    private static String percent(float fraction) {
        return String.valueOf(Math.round(fraction * PERCENT));
    }

    private int capSize() {
        int columns = AvelColorArrangement.CAPS + 1;
        return Mth.clamp((this.width - 2 * SIDE_MARGIN - (columns - 1) * TUNE_GAP) / columns, MIN_CAP_SIZE, MAX_CAP_SIZE);
    }

    private int capLeft(int column) {
        int columns = AvelColorArrangement.CAPS + 1;
        int rowWidth = columns * this.capSize() + (columns - 1) * TUNE_GAP;
        return (this.width - rowWidth) / 2 + column * (this.capSize() + TUNE_GAP);
    }

    private int arrangedRowTop() {
        return STIMULUS_TOP + LINE_HEIGHT;
    }

    private int poolRowTop() {
        return this.arrangedRowTop() + this.capSize() + 3 * PANEL_GAP;
    }

    private int arrangedCapAt(double mouseX, double mouseY) {
        int size = this.capSize();
        int top = this.arrangedRowTop();
        if (mouseY < top || mouseY >= top + size) return OUTSIDE;
        for (int position = 0; position < this.arrangedCaps.size(); position++) {
            int left = this.capLeft(position + 1);
            if (mouseX >= left && mouseX < left + size) return position;
        }
        return OUTSIDE;
    }

    private int poolCapAt(double mouseX, double mouseY) {
        int size = this.capSize();
        int top = this.poolRowTop();
        if (mouseY < top || mouseY >= top + size) return OUTSIDE;
        for (int slot = 0; slot < this.capPool.length; slot++) {
            int left = this.capLeft(slot + 1);
            int cap = this.capPool[slot];
            if (mouseX >= left && mouseX < left + size && !this.arrangedCaps.contains(cap)) return cap;
        }
        return OUTSIDE;
    }

    private static int[] capColors() {
        int[] colors = new int[AvelColorArrangement.CAPS + 1];
        for (int cap = 0; cap < colors.length; cap++) {
            float[] encoded = AvelColorModel.toEncoded(AvelColorArrangement.capColor(cap));
            colors[cap] = 0xFF000000 | Math.round(encoded[0] * 255.0f) << 16 | Math.round(encoded[1] * 255.0f) << 8 | Math.round(encoded[2] * 255.0f);
        }
        return colors;
    }

    private static String contrastPercent(double contrast) {
        return String.format(Locale.ROOT, "%.1f", contrast * PERCENT);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("avel.calibration." + key, arguments);
    }

    private static Component pairNames(List<AvelColorPair> pairs) {
        MutableComponent names = Component.empty();
        for (AvelColorPair pair : pairs) {
            if (!names.getSiblings().isEmpty()) names.append(", ");
            names.append(text("pair", dyeName(pair.first), dyeName(pair.second)));
        }
        return names;
    }

    private static Component dyeName(DyeColor dye) {
        return Component.translatable("color.minecraft." + dye.getName());
    }

    private static final class CalibrationButton extends AbstractButton {
        private static final int GLYPH_HEIGHT = 8;

        private final Runnable action;
        boolean isSelected;
        Component tooltip;

        CalibrationButton(int x, int y, int width, Component label, Runnable action) {
            super(x, y, width, BUTTON_HEIGHT, label);
            this.action = action;
        }

        @Override
//#if MC >= 26.3
        //$$ public void onPress(InputWithModifiers input) {
//#else
        public void onPress() {
//#endif
            this.action.run();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            this.defaultButtonNarrationText(output);
        }

        @Override
//#if MC >= 26.3
        //$$ protected void extractContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#endif
            int left = this.getX();
            int top = this.getY();
            int right = left + this.width;
            int bottom = top + this.height;
            boolean isLit = this.active && this.isHoveredOrFocused();
            renderControl(graphics, left, top, right, bottom, isLit, this.isSelected);
            int label = controlLabelColor(this.active, isLit || this.isSelected);
            graphics.drawCenteredString(Minecraft.getInstance().font, fitToWidth(Minecraft.getInstance().font, this.getMessage(), this.width - 2 * LABEL_INSET), left + this.width / 2, top + (this.height - GLYPH_HEIGHT) / 2, label);
        }
    }

    private static final class CalibrationSlider extends AbstractSliderButton {
        private static final float STEP = 0.01f;
        private static final int GLYPH_HEIGHT = 8;

        private final String key;
        private final float max;
        private final Consumer<Float> onChange;
        Component tooltip;

        CalibrationSlider(int x, int y, int width, String key, float max, float initial, Consumer<Float> onChange) {
            super(x, y, width, BUTTON_HEIGHT, Component.empty(), initial / max);
            this.key = key;
            this.max = max;
            this.onChange = onChange;
            this.updateMessage();
        }

        private float current() {
            return (float) this.value * this.max;
        }

        @Override
        protected void updateMessage() {
            this.setMessage(text(this.key, percent(this.current())));
        }

        @Override
        protected void applyValue() {
            float steps = Math.round(this.current() / STEP);
            this.value = steps * STEP / this.max;
            this.onChange.accept(this.current());
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int left = this.getX();
            int top = this.getY();
            int right = left + this.width;
            int bottom = top + this.height;
            boolean isLit = this.active && this.isHoveredOrFocused();
            renderSliderControl(graphics, PALETTE, left, top + GLYPH_HEIGHT + 2, right, bottom - 1, this.value, this.active, isLit);
            graphics.drawCenteredString(Minecraft.getInstance().font, fitToWidth(Minecraft.getInstance().font, this.getMessage(), this.width), left + this.width / 2, top, controlLabelColor(this.active, isLit));
        }
    }

    private enum Phase {
        INTRO,
        THRESHOLDS,
        EXPRESS,
        TUNE,
        VERIFY,
        DOCTOR,
        ARRANGE
    }

    private interface RingTask {
        AvelColorStimulus.Ring ring(int layoutSeed, float gapAngle);

        AvelColorProfile correction();

        void record(boolean isCorrect);

        boolean isFinished();

        int expectedTrials();
    }

    private static final class Axis implements RingTask {
        final int cone;
        final float[] direction;
        final float noise;
        final AvelColorProfile correction;
        final AvelStaircase staircase;

        private Axis(int cone, float[] direction, float noise, AvelColorProfile correction, AvelStaircase staircase) {
            this.cone = cone;
            this.direction = direction;
            this.noise = noise;
            this.correction = correction;
            this.staircase = staircase;
        }

        static Axis of(int cone, float noise, AvelColorProfile correction) {
            float[] direction = AvelColorModel.coneIsolatingDirection(cone, BACKGROUND);
            float ceiling = Math.min(MAX_CONTRAST, AvelColorModel.maxConeContrast(direction, BACKGROUND, 1.0f / (1.0f + noise)));
            return new Axis(cone, direction, noise, correction, new AvelStaircase(ceiling * START_FRACTION_OF_CEILING, NORMAL_THRESHOLDS[cone], ceiling, correction == null && noise == TEST_NOISE ? MAX_TRIALS_PER_AXIS : MAX_VERIFY_TRIALS));
        }

        AvelColorDiagnosis.Measurement measurement() {
            return new AvelColorDiagnosis.Measurement(this.staircase.threshold(), this.staircase.ceiling());
        }

        @Override
        public AvelColorStimulus.Ring ring(int layoutSeed, float gapAngle) {
            float level = (float) this.staircase.level();
            float[] target = {this.direction[0] * level, this.direction[1] * level, this.direction[2] * level};
            return new AvelColorStimulus.Ring(layoutSeed, BACKGROUND, target, gapAngle, this.noise);
        }

        @Override
        public AvelColorProfile correction() {
            return this.correction;
        }

        @Override
        public void record(boolean isCorrect) {
            this.staircase.record(isCorrect);
        }

        @Override
        public boolean isFinished() {
            return this.staircase.isFinished();
        }

        @Override
        public int expectedTrials() {
            return EXPECTED_TRIALS_PER_AXIS;
        }
    }

    private static final class PairTask implements RingTask {
        final AvelColorPair pair;
        final AvelColorProfile correction;
        private final float[][] colors;
        private final float noise;
        private int answered;
        private boolean isMissed;

        PairTask(AvelColorPair pair, float[][] colors, float noise, AvelColorProfile correction) {
            this.pair = pair;
            this.colors = colors;
            this.noise = noise;
            this.correction = correction;
        }

        boolean isSeen() {
            return !this.isMissed;
        }

        @Override
        public AvelColorStimulus.Ring ring(int layoutSeed, float gapAngle) {
            float[] ring = this.colors[this.answered % 2];
            float[] background = this.colors[1 - this.answered % 2];
            float[] target = {ring[0] - background[0], ring[1] - background[1], ring[2] - background[2]};
            return new AvelColorStimulus.Ring(layoutSeed, background, target, gapAngle, this.noise);
        }

        @Override
        public AvelColorProfile correction() {
            return this.correction;
        }

        @Override
        public void record(boolean isCorrect) {
            this.answered++;
            if (!isCorrect) this.isMissed = true;
        }

        @Override
        public boolean isFinished() {
            return this.isMissed || this.answered >= PAIR_TRIALS;
        }

        @Override
        public int expectedTrials() {
            return PAIR_TRIALS;
        }
    }

//#if MC >= 26.3
    //$$ private void paintStimulus(GuiGraphics graphics, Runnable draw) {
        //$$ ChaosGuiPasses.insert(graphics, draw);
    //$$ }
//$$
    //$$ private static void pushScale(GuiGraphics graphics, float scale) {
        //$$ graphics.pose().pushMatrix();
        //$$ graphics.pose().scale(scale, scale);
    //$$ }
//$$
//#else
    private void paintStimulus(GuiGraphics graphics, Runnable draw) {
        graphics.flush();
        draw.run();
    }

    private static void pushScale(GuiGraphics graphics, float scale) {
        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1.0F);
    }
//#endif

//#if MC >= 1.21.1
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }
//#endif
}
