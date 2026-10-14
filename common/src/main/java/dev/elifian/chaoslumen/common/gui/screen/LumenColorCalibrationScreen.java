package dev.elifian.chaoslumen.common.gui.screen;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import dev.elifian.chaoslumen.common.vision.LumenColorCorrection;
import dev.elifian.chaoslumen.common.vision.LumenColorDiagnosis;
import dev.elifian.chaoslumen.common.vision.LumenColorModel;
import dev.elifian.chaoslumen.common.vision.LumenColorProfile;
import dev.elifian.chaoslumen.common.vision.LumenColorProfile.Deficiency;
import dev.elifian.chaoslumen.common.vision.LumenColorProfile.Method;
import dev.elifian.chaoslumen.common.vision.LumenColorStimulus;
import dev.elifian.chaoslumen.common.vision.LumenStaircase;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class LumenColorCalibrationScreen extends Screen {
    private static final int TEST_SURROUND = 0xFF101010;
    private static final int PANEL = 0xCC101010;
    private static final int OUTLINE = 0x55555555;
    private static final int OUTLINE_HOVER = 0xFFE6E6E6;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int TEXT_COLOR = 0xFFE6E6E6;
    private static final int MUTED_COLOR = 0xFFAAAAAA;
    private static final int PROGRESS_TRACK = 0x55555555;
    private static final int PROGRESS_FILL = 0xFFAAAAAA;
    private static final int PROGRESS_WIDTH = 120;
    private static final int PROGRESS_HEIGHT = 2;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 11;
    private static final int TITLE_TOP = 8;
    private static final int TEXT_TOP = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_WIDTH = 90;
    private static final int MIN_STIMULUS_SIZE = 80;
    private static final int STIMULUS_TOP = 38;
    private static final int RESERVED_BELOW_STIMULUS = 64;
    private static final int PANEL_GAP = 8;
    private static final int ITEM_SIZE = 18;
    private static final int ITEM_COLUMNS = 8;
    private static final int TEXT_PANEL_WIDTH = 220;
    private static final int SIDE_MARGIN = 16;
    private static final int TUNE_WIDTH = 190;
    private static final int TUNE_GAP = 4;
    private static final int TUNE_ROW = 20 + 4;
    private static final int TUNE_ROWS = 6;
    private static final Deficiency[] DOCTOR_TYPES = {Deficiency.PROTAN, Deficiency.DEUTAN, Deficiency.TRITAN};
    private static final float[] DOCTOR_SEVERITIES = {0.4f, 0.6f, 0.8f, 1.0f};
    private static final float SEVERITY_MATCH = 0.01f;
    private static final int DOCTOR_MAX_WIDTH = 420;
    private static final int DOCTOR_LABEL_FRACTION = 4;
    private static final float[] BACKGROUND = {0.3f, 0.3f, 0.3f};
    private static final float TEST_NOISE = 0.25f;
    private static final float VERIFY_NOISE = 0.05f;
    private static final float MAX_CONTRAST = 1.0f;
    private static final double[] NORMAL_THRESHOLDS = {LumenColorDiagnosis.NORMAL_L_THRESHOLD,
        LumenColorDiagnosis.NORMAL_M_THRESHOLD, LumenColorDiagnosis.NORMAL_S_THRESHOLD};
    private static final double START_FRACTION_OF_CEILING = 0.5;
    private static final int MAX_TRIALS_PER_AXIS = 16;
    private static final int MAX_VERIFY_TRIALS = 16;
    private static final int EXPECTED_TRIALS_PER_AXIS = 10;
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
    private static final int[] ARROW_KEYS = {InputConstants.KEY_UP, InputConstants.KEY_RIGHT, InputConstants.KEY_DOWN,
        InputConstants.KEY_LEFT};
    private static final int[] EXPRESS_ARROW_KEYS = {InputConstants.KEY_LEFT, InputConstants.KEY_DOWN,
        InputConstants.KEY_RIGHT};
    private static final double RING_INNER_RADIUS = 0.36;
    private static final int ORIGINAL_PANEL = 0;
    private static final int PROTAN_PANEL = 1;
    private static final int DEUTAN_PANEL = 2;
    private static final List<ItemStack> SAMPLE_ITEMS = List.of(new ItemStack(Items.WHITE_WOOL),
            new ItemStack(Items.ORANGE_WOOL), new ItemStack(Items.MAGENTA_WOOL), new ItemStack(Items.LIGHT_BLUE_WOOL),
            new ItemStack(Items.YELLOW_WOOL), new ItemStack(Items.LIME_WOOL), new ItemStack(Items.PINK_WOOL),
            new ItemStack(Items.GRAY_WOOL), new ItemStack(Items.LIGHT_GRAY_WOOL), new ItemStack(Items.CYAN_WOOL),
            new ItemStack(Items.PURPLE_WOOL), new ItemStack(Items.BLUE_WOOL), new ItemStack(Items.BROWN_WOOL),
            new ItemStack(Items.GREEN_WOOL), new ItemStack(Items.RED_WOOL), new ItemStack(Items.BLACK_WOOL),
            new ItemStack(Items.REDSTONE), new ItemStack(Items.EMERALD), new ItemStack(Items.POPPY),
            new ItemStack(Items.SWEET_BERRIES), new ItemStack(Items.CACTUS), new ItemStack(Items.APPLE),
            new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.SLIME_BALL), new ItemStack(Items.REDSTONE_ORE),
            new ItemStack(Items.EMERALD_ORE), new ItemStack(Items.COPPER_ORE), new ItemStack(Items.IRON_ORE),
            new ItemStack(Items.MELON_SLICE), new ItemStack(Items.GLOW_BERRIES), new ItemStack(Items.TNT),
            new ItemStack(Items.GRASS_BLOCK));

    private final Screen parent;
    private final Random random = new Random();
    private final LumenColorStimulus stimulus = new LumenColorStimulus();
    private final List<Axis> axes = new ArrayList<>();
    private final List<Axis> verifyAxes = new ArrayList<>();
    private Phase phase = Phase.TUNE;
    private LumenColorProfile candidate;
    private LumenColorDiagnosis diagnosis;
    private Axis currentAxis;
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
    private int expressTrials = EXPRESS_TRIALS;
    private Component verifyResult;
    private CalibrationButton compareButton;
    private boolean isComparing;

    public LumenColorCalibrationScreen(Screen parent) {
        super(Component.translatable("chaoslumen.calibration.title"));
        this.parent = parent;
        this.candidate = LumenColorCorrection.get().savedProfile();
    }

    @Override
    protected void init() {
        this.clearWidgets();
        this.compareButton = null;
        int bottom = this.height - MARGIN - BUTTON_HEIGHT;
        switch (this.phase) {
            case INTRO -> this.initIntro(bottom);
            case THRESHOLDS, VERIFY -> this.initRing();
            case EXPRESS -> this.addButton(this.width / 2 - BUTTON_WIDTH / 2, this.expressTop() + this.expressSize()
                    + PANEL_GAP, BUTTON_WIDTH, text("express.not_sure", this.jumpKeyName()),
                    () -> this.answerExpress(NOT_VISIBLE));
            case TUNE -> this.initTune(bottom);
            case DOCTOR -> this.initDoctor(bottom);
        }
        if (this.phase != Phase.INTRO && this.phase != Phase.TUNE && this.phase != Phase.DOCTOR) {
            this.addButton(this.width - MARGIN - BUTTON_WIDTH, bottom, BUTTON_WIDTH, CommonComponents.GUI_CANCEL,
                    this::onClose);
        }
        this.updatePreview();
    }

    private void initIntro(int bottom) {
        int center = this.width / 2;
        this.addButton(center - BUTTON_WIDTH - PANEL_GAP / 2, bottom, BUTTON_WIDTH, text("start"), this::startTest);
        this.addButton(center + PANEL_GAP / 2, bottom, BUTTON_WIDTH, CommonComponents.GUI_BACK,
                () -> this.setPhase(Phase.TUNE));
    }

    private void initDoctor(int bottom) {
        int left = this.doctorLeft() + this.doctorLabelWidth();
        int cellWidth = this.doctorCellWidth();
        int top = this.doctorGridTop();
        for (Deficiency deficiency : DOCTOR_TYPES) {
            for (int column = 0; column < DOCTOR_SEVERITIES.length; column++) {
                float severity = DOCTOR_SEVERITIES[column];
                CalibrationButton cell = this.addButton(left + column * (cellWidth + TUNE_GAP), top, cellWidth,
                        text("doctor.level." + column), () -> this.applyDoctorDiagnosis(deficiency, severity));
                cell.isSelected = this.candidate.deficiency() == deficiency
                        && Math.abs(this.candidate.severity() - severity) < SEVERITY_MATCH;
                cell.setTooltip(Tooltip.create(text("doctor.term." + deficiency.configName() + "." + column)));
            }
            top += TUNE_ROW;
        }
        this.addButton(this.width / 2 - BUTTON_WIDTH / 2, bottom, BUTTON_WIDTH, CommonComponents.GUI_BACK,
                () -> this.setPhase(Phase.TUNE));
    }

    private void applyDoctorDiagnosis(Deficiency deficiency, float severity) {
        this.candidate = new LumenColorProfile(deficiency, severity, Method.recommendedFor(deficiency),
                this.candidate.strength(), true);
        this.diagnosis = null;
        this.verifyResult = null;
        this.setPhase(Phase.TUNE);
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
        this.renderPanel(graphics, left - MARGIN, TEXT_TOP - MARGIN, width + 2 * MARGIN,
                bottom - TEXT_TOP + 2 * MARGIN);
        int y = this.renderParagraph(graphics, text("doctor.intro"), left, TEXT_TOP, width, TEXT_COLOR);
        int labelWidth = this.doctorLabelWidth();
        int cellWidth = this.doctorCellWidth();
        int headerTop = y + LINE_HEIGHT;
        for (int column = 0; column < DOCTOR_SEVERITIES.length; column++) {
            int cellLeft = left + labelWidth + column * (cellWidth + TUNE_GAP);
            graphics.drawCenteredString(this.font, text("doctor.column." + column), cellLeft + cellWidth / 2,
                    headerTop, MUTED_COLOR);
        }
        int rowTop = gridTop;
        for (Deficiency deficiency : DOCTOR_TYPES) {
            graphics.drawString(this.font, text("doctor.row." + deficiency.configName()), left,
                    rowTop + (BUTTON_HEIGHT - this.font.lineHeight) / 2 + 1, TEXT_COLOR);
            rowTop += TUNE_ROW;
        }
    }

    private void initRing() {
        this.addButton(this.width / 2 - BUTTON_WIDTH / 2, STIMULUS_TOP + this.stimulusSize() + PANEL_GAP, BUTTON_WIDTH,
                text("ring.not_visible", this.jumpKeyName()), () -> this.answerRing(NOT_VISIBLE));
    }

    private void initTune(int bottom) {
        int left = this.tuneLeft();
        int top = this.tuneControlsTop();
        CalibrationButton type = this.addButton(left, top, TUNE_WIDTH, text("type",
                deficiencyName(this.candidate.deficiency())), () -> this.cycleDeficiency(1));
        type.secondaryAction = () -> this.cycleDeficiency(-1);
        type.setTooltip(Tooltip.create(text("type.tooltip")));
        top += TUNE_ROW;
        this.addRenderableWidget(new CalibrationSlider(left, top, TUNE_WIDTH, "severity", 1.0f,
                this.candidate.severity(), severity -> this.updateCandidate(this.candidate.withSeverity(severity))));
        top += TUNE_ROW;
        int methodWidth = (TUNE_WIDTH - 2 * TUNE_GAP) / Method.values().length;
        for (Method method : Method.values()) {
            CalibrationButton choice = this.addButton(left + method.ordinal() * (methodWidth + TUNE_GAP), top,
                    methodWidth, text("method." + method.configName()),
                    () -> this.setCandidate(this.candidate.withMethod(method)));
            choice.isSelected = method == this.candidate.method();
            choice.setTooltip(Tooltip.create(text("tune.hint")));
        }
        top += TUNE_ROW;
        this.addRenderableWidget(new CalibrationSlider(left, top, TUNE_WIDTH, "strength",
                LumenColorProfile.MAX_STRENGTH, this.candidate.strength(),
                strength -> this.updateCandidate(this.candidate.withStrength(strength))));
        top += TUNE_ROW;
        this.addButton(left, top, TUNE_WIDTH, text(this.candidate.isEnabled() ? "correction.on"
                : "correction.off"), () -> this.setCandidate(this.candidate.withEnabled(!this.candidate.isEnabled())));
        top += TUNE_ROW;
        int halfWidth = (TUNE_WIDTH - TUNE_GAP) / 2;
        this.compareButton = this.addButton(left, top, halfWidth, text("compare"), () -> {
        });
        CalibrationButton measure = this.addButton(left + halfWidth + TUNE_GAP, top, halfWidth, text("measure"),
                this::startVerify);
        measure.active = this.candidate.deficiency() != Deficiency.NONE;
        this.addButton(SIDE_MARGIN, bottom, BUTTON_WIDTH, text(this.diagnosis == null ? "start" : "redo"),
                () -> this.setPhase(Phase.INTRO));
        this.addButton(SIDE_MARGIN + BUTTON_WIDTH + TUNE_GAP, bottom, BUTTON_WIDTH, text("doctor"),
                () -> this.setPhase(Phase.DOCTOR)).setTooltip(Tooltip.create(text("doctor.tooltip")));
        int cancelLeft = this.width - SIDE_MARGIN - BUTTON_WIDTH;
        this.addButton(cancelLeft - TUNE_GAP - BUTTON_WIDTH, bottom, BUTTON_WIDTH, text("save"), this::save);
        this.addButton(cancelLeft, bottom, BUTTON_WIDTH, CommonComponents.GUI_CANCEL, this::onClose);
    }

    private int tuneLeft() {
        return SIDE_MARGIN + MARGIN;
    }

    private List<FormattedCharSequence> tuneSummary() {
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (this.diagnosis != null) {
            lines.addAll(this.font.split(this.diagnosis.deficiency() == Deficiency.NONE ? text("result.none")
                    : text("result", this.diagnosisText(this.candidate)), TUNE_WIDTH));
            lines.addAll(this.font.split(text("cones", percent(this.diagnosis.lSeverity()),
                    percent(this.diagnosis.mSeverity()), percent(this.diagnosis.sSeverity())), TUNE_WIDTH));
        }
        return lines;
    }

    private int tuneControlsTop() {
        int lines = this.tuneSummary().size();
        return lines == 0 ? TEXT_TOP : TEXT_TOP + lines * LINE_HEIGHT + TUNE_GAP;
    }

    private Component jumpKeyName() {
        return this.minecraft.options.keyJump.getTranslatedKeyMessage();
    }

    private CalibrationButton addButton(int x, int y, int width, Component label, Runnable action) {
        return this.addRenderableWidget(new CalibrationButton(x, y, width, label, action));
    }

    private void setPhase(Phase phase) {
        this.phase = phase;
        this.init();
    }

    private void setCandidate(LumenColorProfile profile) {
        this.candidate = profile;
        this.init();
    }

    private void updateCandidate(LumenColorProfile profile) {
        this.candidate = profile;
        this.updatePreview();
    }

    private void cycleDeficiency(int step) {
        Deficiency[] all = Deficiency.values();
        Deficiency next = all[Math.floorMod(this.candidate.deficiency().ordinal() + step, all.length)];
        float severity = next != Deficiency.NONE && this.candidate.severity() <= 0.0f ? 1.0f
                : this.candidate.severity();
        this.setCandidate(new LumenColorProfile(next, severity, Method.recommendedFor(next), this.candidate.strength(),
                true));
    }

    private void updatePreview() {
        LumenColorCorrection correction = LumenColorCorrection.get();
        switch (this.phase) {
            case INTRO -> correction.endPreview();
            case TUNE, DOCTOR -> correction.preview(this.isComparing ? LumenColorProfile.NONE : this.candidate);
            default -> correction.preview(LumenColorProfile.NONE);
        }
    }

    private void startTest() {
        this.axes.clear();
        this.axes.add(Axis.of(LumenColorModel.L_CONE, TEST_NOISE, null));
        this.axes.add(Axis.of(LumenColorModel.M_CONE, TEST_NOISE, null));
        this.axes.add(Axis.of(LumenColorModel.S_CONE, TEST_NOISE, null));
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
        this.nextRingTrial(this.axes);
        this.init();
    }

    private void startVerify() {
        int cone = switch (this.candidate.deficiency()) {
            case PROTAN -> LumenColorModel.L_CONE;
            case TRITAN -> LumenColorModel.S_CONE;
            default -> LumenColorModel.M_CONE;
        };
        this.verifyAxes.clear();
        this.verifyAxes.add(Axis.of(cone, VERIFY_NOISE, null));
        this.verifyAxes.add(Axis.of(cone, VERIFY_NOISE, this.candidate));
        this.answeredTrials = 0;
        this.phase = Phase.VERIFY;
        this.nextRingTrial(this.verifyAxes);
        this.init();
    }

    private void nextRingTrial(List<Axis> pool) {
        List<Axis> open = new ArrayList<>();
        for (Axis axis : pool) {
            if (!axis.staircase.isFinished()) {
                open.add(axis);
            }
        }
        if (open.isEmpty()) {
            this.currentAxis = null;
            return;
        }
        this.currentAxis = open.get(this.random.nextInt(open.size()));
        this.currentGap = this.random.nextInt(GAP_DIRECTIONS);
        this.currentLayoutSeed = this.random.nextInt(Integer.MAX_VALUE);
        this.blankUntil = Util.getMillis() + BLANK_MILLIS;
    }

    private void answerRing(int gap) {
        if (this.currentAxis == null || Util.getMillis() < this.blankUntil) {
            return;
        }
        this.currentAxis.staircase.record(gap == this.currentGap);
        this.answeredTrials++;
        List<Axis> pool = this.phase == Phase.VERIFY ? this.verifyAxes : this.axes;
        this.nextRingTrial(pool);
        if (this.currentAxis != null) {
            return;
        }
        if (this.phase == Phase.VERIFY) {
            this.finishVerify();
            return;
        }
        this.diagnosis = this.diagnose();
        if (!this.isRefined && this.refineThresholds()) {
            return;
        }
        boolean isRedGreen = this.diagnosis.deficiency() == Deficiency.PROTAN
                || this.diagnosis.deficiency() == Deficiency.DEUTAN;
        if (isRedGreen) {
            this.nextExpressTrial();
            this.setPhase(Phase.EXPRESS);
        } else {
            this.finishDiagnosis();
        }
    }

    private boolean refineThresholds() {
        boolean isRedGreenUnclear = this.diagnosis.isRedGreenBorderline();
        boolean isTritanUnclear = this.diagnosis.isTritanBorderline();
        if (!isRedGreenUnclear && !isTritanUnclear) {
            return false;
        }
        this.isRefined = true;
        for (Axis axis : this.axes) {
            boolean isRedGreenAxis = axis != this.axes.get(LumenColorModel.S_CONE);
            if (isRedGreenAxis ? isRedGreenUnclear : isTritanUnclear) {
                axis.staircase.extend(REFINE_REVERSALS, REFINE_TRIALS);
            }
        }
        this.nextRingTrial(this.axes);
        return this.currentAxis != null;
    }

    private LumenColorDiagnosis.ExpressVotes votes() {
        return new LumenColorDiagnosis.ExpressVotes(this.pickedDeutanSimulation, this.pickedProtanSimulation,
                this.pickedOriginal);
    }

    private LumenColorDiagnosis diagnose() {
        return LumenColorDiagnosis.of(this.axes.get(0).measurement(), this.axes.get(1).measurement(),
                this.axes.get(2).measurement(), this.votes());
    }

    private void nextExpressTrial() {
        this.expressSeed = this.random.nextInt(Integer.MAX_VALUE);
        for (int index = this.expressOrder.length - 1; index > 0; index--) {
            int swap = this.random.nextInt(index + 1);
            int panel = this.expressOrder[index];
            this.expressOrder[index] = this.expressOrder[swap];
            this.expressOrder[swap] = panel;
        }
        this.blankUntil = Util.getMillis() + BLANK_MILLIS;
    }

    private void answerExpress(int position) {
        if (Util.getMillis() < this.blankUntil) {
            return;
        }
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
        this.finishDiagnosis();
    }

    private void finishDiagnosis() {
        Deficiency deficiency = this.diagnosis.deficiency();
        this.candidate = new LumenColorProfile(deficiency, this.diagnosis.severity(),
                Method.recommendedFor(deficiency), LumenColorProfile.DEFAULT_STRENGTH, deficiency != Deficiency.NONE);
        this.setPhase(Phase.TUNE);
    }

    private void finishVerify() {
        double without = this.verifyAxes.get(0).staircase.threshold();
        double with = this.verifyAxes.get(1).staircase.threshold();
        this.verifyResult = text("verify.result", contrastPercent(without), contrastPercent(with),
                String.format(Locale.ROOT, "%.1f", without / with));
        this.setPhase(Phase.TUNE);
    }

    private void save() {
        LumenColorCorrection.get().save(this.candidate);
        this.onClose();
    }

    @Override
    public void onClose() {
        LumenColorCorrection.get().endPreview();
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void removed() {
        LumenColorCorrection.get().endPreview();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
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
                if (keyCode == EXPRESS_ARROW_KEYS[position] || pictureKeys[position].matches(keyCode, scanCode)
                        || options.keyHotbarSlots[position].matches(keyCode, scanCode)) {
                    this.answerExpress(position);
                    return true;
                }
            }
            if (options.keyJump.matches(keyCode, scanCode)) {
                this.answerExpress(NOT_VISIBLE);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (this.phase == Phase.EXPRESS) {
                int picture = this.expressPictureAt(mouseX, mouseY);
                if (picture != OUTSIDE) {
                    this.answerExpress(picture);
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
        }
        if (this.compareButton != null && this.compareButton.isMouseOver(mouseX, mouseY)) {
            this.isComparing = true;
            this.updatePreview();
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.isComparing) {
            this.isComparing = false;
            this.updatePreview();
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderScreenBackground(graphics, mouseX, mouseY, partialTick);
        switch (this.phase) {
            case INTRO -> this.renderIntro(graphics);
            case THRESHOLDS, VERIFY -> this.renderRing(graphics, mouseX, mouseY);
            case EXPRESS -> this.renderExpress(graphics, mouseX, mouseY);
            case TUNE -> this.renderTune(graphics);
            case DOCTOR -> this.renderDoctor(graphics);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, TITLE_TOP, TITLE_COLOR);
    }

//#if MC >= 1.21.1
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }
//#endif

    private void renderScreenBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        switch (this.phase) {
            case INTRO -> {
//#if MC >= 1.21.1
                super.renderBackground(graphics, mouseX, mouseY, partialTick);
//#else
                //$$ super.renderBackground(graphics);
//#endif
            }
            case TUNE, DOCTOR -> {
                if (this.minecraft.level == null) {
                    graphics.fill(0, 0, this.width, this.height, TEST_SURROUND);
                }
            }
            default -> graphics.fill(0, 0, this.width, this.height, TEST_SURROUND);
        }
    }

    private void renderIntro(GuiGraphics graphics) {
        int width = Math.min(this.width - 4 * MARGIN, 2 * TEXT_PANEL_WIDTH);
        int left = (this.width - width) / 2;
        LumenColorProfile saved = LumenColorCorrection.get().savedProfile();
        int lines = this.font.split(text("intro"), width).size() + this.font.split(text("intro.conditions"), width)
                .size() + 1;
        if (saved.deficiency() != Deficiency.NONE) {
            lines += this.font.split(text("current", this.diagnosisText(saved)), width).size() + 1;
        }
        this.renderPanel(graphics, left - MARGIN, TEXT_TOP - MARGIN, width + 2 * MARGIN,
                lines * LINE_HEIGHT + 2 * MARGIN);
        int y = this.renderParagraph(graphics, text("intro"), left, TEXT_TOP, width, TEXT_COLOR);
        y = this.renderParagraph(graphics, text("intro.conditions"), left, y + LINE_HEIGHT, width, MUTED_COLOR);
        if (saved.deficiency() != Deficiency.NONE) {
            this.renderParagraph(graphics, text("current", this.diagnosisText(saved)), left, y + LINE_HEIGHT, width,
                    TEXT_COLOR);
        }
    }

    private void renderRing(GuiGraphics graphics, int mouseX, int mouseY) {
        Options options = this.minecraft.options;
        graphics.drawCenteredString(this.font, text("ring.instruction", options.keyUp.getTranslatedKeyMessage(),
                options.keyLeft.getTranslatedKeyMessage(), options.keyDown.getTranslatedKeyMessage(),
                options.keyRight.getTranslatedKeyMessage()), this.width / 2, TEXT_TOP, MUTED_COLOR);
        int expected = this.phase == Phase.VERIFY ? 2 * EXPECTED_TRIALS_PER_AXIS
                : this.axes.size() * EXPECTED_TRIALS_PER_AXIS;
        this.renderProgress(graphics, this.answeredTrials, Math.max(expected, this.answeredTrials + 1));
        if (this.isRefined && this.phase == Phase.THRESHOLDS) {
            this.renderRefiningNote(graphics);
        }
        int size = this.stimulusSize();
        int left = this.stimulusLeft();
        this.renderFrame(graphics, left, STIMULUS_TOP, size, OUTLINE);
        int t = HOVER_THICKNESS;
        int right = left + size;
        int bottom = STIMULUS_TOP + size;
        switch (this.ringSideAt(mouseX, mouseY)) {
            case 0 -> graphics.fill(left - t, STIMULUS_TOP - t, right + t, STIMULUS_TOP, OUTLINE_HOVER);
            case 1 -> graphics.fill(right, STIMULUS_TOP - t, right + t, bottom + t, OUTLINE_HOVER);
            case 2 -> graphics.fill(left - t, bottom, right + t, bottom + t, OUTLINE_HOVER);
            case 3 -> graphics.fill(left - t, STIMULUS_TOP - t, left, bottom + t, OUTLINE_HOVER);
            case NOT_VISIBLE -> {
                graphics.fill(left - t, STIMULUS_TOP - t, right + t, STIMULUS_TOP, OUTLINE_HOVER);
                graphics.fill(left - t, bottom, right + t, bottom + t, OUTLINE_HOVER);
                graphics.fill(left - t, STIMULUS_TOP, left, bottom, OUTLINE_HOVER);
                graphics.fill(right, STIMULUS_TOP, right + t, bottom, OUTLINE_HOVER);
            }
            default -> {
            }
        }
        if (this.currentAxis == null || Util.getMillis() < this.blankUntil) {
            return;
        }
        Axis axis = this.currentAxis;
        float level = (float) axis.staircase.level();
        float[] target = {axis.direction[0] * level, axis.direction[1] * level, axis.direction[2] * level};
        float gapAngle = (float) (Math.PI / 2.0 - this.currentGap * Math.PI / 2.0);
        graphics.flush();
        this.stimulus.drawRing(this.viewport(left, STIMULUS_TOP, size),
                new LumenColorStimulus.Ring(this.currentLayoutSeed, BACKGROUND, target, gapAngle, axis.noise),
                (int) (Util.getMillis() / NOISE_FRAME_MILLIS), axis.correction);
    }

    private void renderExpress(GuiGraphics graphics, int mouseX, int mouseY) {
        Options options = this.minecraft.options;
        graphics.drawCenteredString(this.font, text("express.instruction",
                options.keyHotbarSlots[0].getTranslatedKeyMessage(),
                options.keyHotbarSlots[1].getTranslatedKeyMessage(),
                options.keyHotbarSlots[2].getTranslatedKeyMessage()), this.width / 2, TEXT_TOP,
                MUTED_COLOR);
        this.renderProgress(graphics, this.expressTrial, this.expressTrials);
        if (this.expressTrials > EXPRESS_TRIALS) {
            this.renderRefiningNote(graphics);
        }
        int size = this.expressSize();
        int hovered = this.expressPictureAt(mouseX, mouseY);
        for (int position = 0; position < this.expressOrder.length; position++) {
            this.renderFrame(graphics, this.expressLeft(position), this.expressTop(), size,
                    position == hovered ? OUTLINE_HOVER : OUTLINE);
        }
        if (Util.getMillis() < this.blankUntil) {
            return;
        }
        graphics.flush();
        for (int position = 0; position < this.expressOrder.length; position++) {
            Deficiency simulated = switch (this.expressOrder[position]) {
                case PROTAN_PANEL -> Deficiency.PROTAN;
                case DEUTAN_PANEL -> Deficiency.DEUTAN;
                default -> Deficiency.NONE;
            };
            this.stimulus.drawMosaic(this.viewport(this.expressLeft(position), this.expressTop(), size),
                    this.expressSeed, LumenColorModel.simulation(simulated, 1.0f));
        }
    }

    private void renderTune(GuiGraphics graphics) {
        int left = this.tuneLeft();
        int controlsBottom = this.tuneControlsTop() + TUNE_ROWS * TUNE_ROW - TUNE_GAP;
        List<FormattedCharSequence> verify = this.verifyResult == null ? List.of()
                : this.font.split(this.verifyResult, TUNE_WIDTH);
        int contentBottom = verify.isEmpty() ? controlsBottom
                : controlsBottom + TUNE_GAP + verify.size() * LINE_HEIGHT;
        this.renderPanel(graphics, SIDE_MARGIN, TEXT_TOP - MARGIN, TUNE_WIDTH + 2 * MARGIN,
                contentBottom - TEXT_TOP + 2 * MARGIN);
        int y = TEXT_TOP;
        List<FormattedCharSequence> summary = this.tuneSummary();
        for (int index = 0; index < summary.size(); index++) {
            graphics.drawString(this.font, summary.get(index), left, y, index == 0 ? TEXT_COLOR : MUTED_COLOR);
            y += LINE_HEIGHT;
        }
        y = controlsBottom + TUNE_GAP;
        for (FormattedCharSequence line : verify) {
            graphics.drawString(this.font, line, left, y, TITLE_COLOR);
            y += LINE_HEIGHT;
        }
        int gridWidth = ITEM_COLUMNS * ITEM_SIZE;
        int rows = (SAMPLE_ITEMS.size() + ITEM_COLUMNS - 1) / ITEM_COLUMNS;
        int gridLeft = this.width - SIDE_MARGIN - MARGIN - gridWidth;
        int gridTop = TEXT_TOP + LINE_HEIGHT + MARGIN / 2;
        this.renderPanel(graphics, gridLeft - MARGIN, TEXT_TOP - MARGIN, gridWidth + 2 * MARGIN,
                gridTop - TEXT_TOP + rows * ITEM_SIZE + 2 * MARGIN);
        graphics.drawString(this.font, text("samples"), gridLeft, TEXT_TOP, MUTED_COLOR);
        for (int index = 0; index < SAMPLE_ITEMS.size(); index++) {
            graphics.renderItem(SAMPLE_ITEMS.get(index), gridLeft + index % ITEM_COLUMNS * ITEM_SIZE + 1,
                    gridTop + index / ITEM_COLUMNS * ITEM_SIZE + 1);
        }
    }

    private void renderPanel(GuiGraphics graphics, int left, int top, int width, int height) {
        graphics.fill(left, top, left + width, top + height, PANEL);
        graphics.renderOutline(left, top, width, height, OUTLINE);
    }

    private void renderFrame(GuiGraphics graphics, int left, int top, int size, int color) {
        graphics.renderOutline(left - 1, top - 1, size + 2, size + 2, color);
    }

    private void renderProgress(GuiGraphics graphics, int done, int total) {
        int left = (this.width - PROGRESS_WIDTH) / 2;
        int top = this.height - MARGIN - BUTTON_HEIGHT / 2;
        graphics.fill(left, top, left + PROGRESS_WIDTH, top + PROGRESS_HEIGHT, PROGRESS_TRACK);
        graphics.fill(left, top, left + PROGRESS_WIDTH * done / total, top + PROGRESS_HEIGHT, PROGRESS_FILL);
        graphics.drawCenteredString(this.font, text("progress", done + 1, total), this.width / 2,
                top - this.font.lineHeight - 2, MUTED_COLOR);
    }

    private void renderRefiningNote(GuiGraphics graphics) {
        int top = this.height - MARGIN - BUTTON_HEIGHT / 2 - 2 * (this.font.lineHeight + 2);
        graphics.drawCenteredString(this.font, text("refining"), this.width / 2, top, TEXT_COLOR);
    }

    private int renderParagraph(GuiGraphics graphics, Component text, int left, int top, int width, int color) {
        int y = top;
        for (FormattedCharSequence line : this.font.split(text, width)) {
            graphics.drawString(this.font, line, left, y, color);
            y += LINE_HEIGHT;
        }
        return y;
    }

    private Component diagnosisText(LumenColorProfile profile) {
        if (profile.deficiency() == Deficiency.NONE) {
            return deficiencyName(Deficiency.NONE);
        }
        return text("diagnosis", deficiencyName(profile.deficiency()), percent(profile.severity()));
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
        if (Math.abs(dx) > size / 2.0 || Math.abs(dy) > size / 2.0) {
            return OUTSIDE;
        }
        if (Math.hypot(dx, dy) < RING_INNER_RADIUS * size / 2.0) {
            return NOT_VISIBLE;
        }
        if (Math.abs(dx) > Math.abs(dy)) {
            return dx > 0 ? 1 : 3;
        }
        return dy < 0 ? 0 : 2;
    }

    private int expressPictureAt(double mouseX, double mouseY) {
        int size = this.expressSize();
        int top = this.expressTop();
        for (int position = 0; position < this.expressOrder.length; position++) {
            int left = this.expressLeft(position);
            if (mouseX >= left && mouseX < left + size && mouseY >= top && mouseY < top + size) {
                return position;
            }
        }
        return OUTSIDE;
    }

    private int expressSize() {
        int byWidth = (this.width - 2 * MARGIN - 2 * PANEL_GAP) / this.expressOrder.length;
        return Math.max(MIN_STIMULUS_SIZE / 2, Math.min(byWidth, this.height - STIMULUS_TOP
                - RESERVED_BELOW_STIMULUS));
    }

    private int expressTop() {
        return STIMULUS_TOP;
    }

    private int expressLeft(int position) {
        int size = this.expressSize();
        int total = this.expressOrder.length * size + (this.expressOrder.length - 1) * PANEL_GAP;
        return (this.width - total) / 2 + position * (size + PANEL_GAP);
    }

    private LumenColorStimulus.Viewport viewport(int x, int y, int size) {
        double scale = this.minecraft.getWindow().getGuiScale();
        RenderTarget main = this.minecraft.getMainRenderTarget();
        int pixelSize = (int) Math.round(size * scale);
        int pixelX = (int) Math.round(x * scale);
        int pixelY = main.height - (int) Math.round(y * scale) - pixelSize;
        return new LumenColorStimulus.Viewport(pixelX, pixelY, pixelSize, pixelSize);
    }

    private static Component deficiencyName(Deficiency deficiency) {
        return text("deficiency." + deficiency.name().toLowerCase(Locale.ROOT));
    }

    private static String percent(float fraction) {
        return String.valueOf(Math.round(fraction * PERCENT));
    }

    private static String contrastPercent(double contrast) {
        return String.format(Locale.ROOT, "%.1f", contrast * PERCENT);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("chaoslumen.calibration." + key, arguments);
    }

    private static final class CalibrationButton extends AbstractButton {
        private static final int BACKGROUND = 0xEE101010;
        private static final int BACKGROUND_HOVER = 0xEE2A2A2A;
        private static final int BORDER = 0x66555555;
        private static final int BORDER_HOVER = 0x99A0A0A0;
        private static final int BORDER_SELECTED = 0xFFE6E6E6;
        private static final int LABEL = 0xFFE6E6E6;
        private static final int LABEL_HOVER = 0xFFFFFFFF;
        private static final int LABEL_DISABLED = 0xFF8A8A8A;
        private static final int GLYPH_HEIGHT = 8;

        private final Runnable action;
        boolean isSelected;
        Runnable secondaryAction;

        CalibrationButton(int x, int y, int width, Component label, Runnable action) {
            super(x, y, width, BUTTON_HEIGHT, label);
            this.action = action;
        }

        @Override
        public void onPress() {
            this.action.run();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT && this.secondaryAction != null && this.active
                    && this.visible && this.isMouseOver(mouseX, mouseY)) {
                this.playDownSound(Minecraft.getInstance().getSoundManager());
                this.secondaryAction.run();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            this.defaultButtonNarrationText(output);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean isLit = this.active && this.isHoveredOrFocused();
            int left = this.getX();
            int top = this.getY();
            graphics.fill(left, top, left + this.width, top + this.height, isLit ? BACKGROUND_HOVER : BACKGROUND);
            int border = this.isSelected ? BORDER_SELECTED : isLit ? BORDER_HOVER : BORDER;
            graphics.renderOutline(left, top, this.width, this.height, border);
            int label = !this.active ? LABEL_DISABLED : isLit || this.isSelected ? LABEL_HOVER : LABEL;
            graphics.drawCenteredString(Minecraft.getInstance().font, this.getMessage(), left + this.width / 2,
                    top + (this.height - GLYPH_HEIGHT) / 2, label);
        }
    }

    private static final class CalibrationSlider extends AbstractSliderButton {
        private static final float STEP = 0.01f;
        private static final int TRACK = 0xEE101010;
        private static final int TRACK_HOVER = 0xEE2A2A2A;
        private static final int FILL = 0x44A0A0A0;
        private static final int BORDER = 0x66555555;
        private static final int BORDER_HOVER = 0x99A0A0A0;
        private static final int HANDLE = 0xFFE6E6E6;
        private static final int HANDLE_HOVER = 0xFFFFFFFF;
        private static final int HANDLE_WIDTH = 3;
        private static final int LABEL = 0xFFE6E6E6;
        private static final int GLYPH_HEIGHT = 8;

        private final String key;
        private final float max;
        private final Consumer<Float> onChange;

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
            boolean isLit = this.active && this.isHoveredOrFocused();
            int left = this.getX();
            int top = this.getY();
            int right = left + this.width;
            int bottom = top + this.height;
            graphics.fill(left, top, right, bottom, isLit ? TRACK_HOVER : TRACK);
            int handle = left + 1 + (int) Math.round(this.value * (this.width - 2 - HANDLE_WIDTH));
            graphics.fill(left + 1, top + 1, handle, bottom - 1, FILL);
            graphics.renderOutline(left, top, this.width, this.height, isLit ? BORDER_HOVER : BORDER);
            graphics.fill(handle, top + 1, handle + HANDLE_WIDTH, bottom - 1, isLit ? HANDLE_HOVER : HANDLE);
            graphics.drawCenteredString(Minecraft.getInstance().font, this.getMessage(), left + this.width / 2,
                    top + (this.height - GLYPH_HEIGHT) / 2, LABEL);
        }
    }

    private enum Phase {
        INTRO,
        THRESHOLDS,
        EXPRESS,
        TUNE,
        VERIFY,
        DOCTOR
    }

    private static final class Axis {
        final float[] direction;
        final float noise;
        final LumenColorProfile correction;
        final LumenStaircase staircase;

        private Axis(float[] direction, float noise, LumenColorProfile correction, LumenStaircase staircase) {
            this.direction = direction;
            this.noise = noise;
            this.correction = correction;
            this.staircase = staircase;
        }

        static Axis of(int cone, float noise, LumenColorProfile correction) {
            float[] direction = LumenColorModel.coneIsolatingDirection(cone, BACKGROUND);
            float ceiling = Math.min(MAX_CONTRAST,
                    LumenColorModel.maxConeContrast(direction, BACKGROUND, 1.0f / (1.0f + noise)));
            return new Axis(direction, noise, correction, new LumenStaircase(ceiling * START_FRACTION_OF_CEILING,
                    NORMAL_THRESHOLDS[cone], ceiling, correction == null && noise == TEST_NOISE ? MAX_TRIALS_PER_AXIS
                    : MAX_VERIFY_TRIALS));
        }

        LumenColorDiagnosis.Measurement measurement() {
            return new LumenColorDiagnosis.Measurement(this.staircase.threshold(), this.staircase.ceiling());
        }
    }
}
