package dev.elifian.avel.common.runtime.edit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.elifian.avel.common.graph.AvelGraphEdit;
import dev.elifian.avel.common.graph.AvelGraphEditCodec;
import dev.elifian.avel.common.graph.AvelGraphEditProblem;
import dev.elifian.avel.common.graph.AvelGraphEditResult;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphOperation;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.runtime.graph.AvelPlanLifecycle;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * The player's pipeline edits of one pack, one list per options profile, in {@code config/avel/pipeline/<pack>.json}.
 *
 * <p>Edits that no longer fit the pack stay in the file: {@link #rebase} holds back a pass tweak whose pass changed kind,
 * and the editor reports the rest, so a pack update that comes back restores them. Undo and redo cover the selected
 * profile since it was selected. One instance serves the editor screen on the render thread.
 */
public final class AvelPipelineEdits {
    /** Edit source and owner of the player's edits in {@link AvelPlanLifecycle}. */
    public static final String OWNER = "player";
    /** Profile name of pack settings that match no profile of the pack. */
    public static final String CUSTOM_PROFILE = "";
    private static final int FORMAT_VERSION = 1;
    private static final int MAX_UNDO = 100;
    private static final String FOLDER = "pipeline";
    private static final String FILE_SUFFIX = ".json";
    private static final String TEMPORARY_SUFFIX = ".tmp";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private final Map<String, List<AvelGraphEdit>> savedProfiles;
    private final Map<String, List<AvelGraphEdit>> profiles;
    private final List<String> loadProblems;
    private final Deque<List<AvelGraphEdit>> undo = new ArrayDeque<>();
    private final Deque<List<AvelGraphEdit>> redo = new ArrayDeque<>();
    private String profile;
    private List<AvelGraphEditProblem> held = List.of();

    private AvelPipelineEdits(Path file, Map<String, List<AvelGraphEdit>> profiles, List<String> loadProblems, String profile) {
        this.file = file;
        this.savedProfiles = new LinkedHashMap<>(profiles);
        this.profiles = profiles;
        this.loadProblems = loadProblems;
        this.profile = profile;
    }

    public static Path file(Path configDirectory, String pack) {
        return configDirectory.resolve(FOLDER).resolve(pack.replaceAll("[\\\\/:*?\"<>|]", "_") + FILE_SUFFIX);
    }

    /** Reads the edits of the profile a pack's options select, the custom profile when they select none. */
    public static AvelPipelineEdits open(Path configDirectory, String pack, @Nullable String packProfile) {
        return load(file(configDirectory, pack), packProfile == null ? CUSTOM_PROFILE : packProfile);
    }

    /** Reads the edits of a pack; an unreadable file or entry is reported in {@link #loadProblems()} and left out. */
    public static AvelPipelineEdits load(Path file, String profile) {
        Map<String, List<AvelGraphEdit>> profiles = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        if (Files.isRegularFile(file)) {
            try {
                readProfiles(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)), profiles, problems);
            } catch (IOException | JsonParseException | IllegalStateException exception) {
                problems.add(file.getFileName() + " unreadable: " + exception.getMessage());
            }
        }
        return new AvelPipelineEdits(file, profiles, problems, profile);
    }

    private static void readProfiles(JsonElement json, Map<String, List<AvelGraphEdit>> profiles, List<String> problems) {
        JsonObject document = json.getAsJsonObject();
        int format = document.get("format").getAsInt();
        if (format > FORMAT_VERSION) {
            problems.add("pipeline edits use format " + format + ", newer than " + FORMAT_VERSION + "; skipped");
            return;
        }
        for (Map.Entry<String, JsonElement> entry : document.getAsJsonObject("profiles").entrySet()) {
            List<String> profileProblems = new ArrayList<>();
            profiles.put(entry.getKey(), List.copyOf(AvelGraphEditCodec.decode(entry.getValue(), profileProblems)));
            for (String problem : profileProblems) problems.add(entry.getKey() + ": " + problem);
        }
    }

    public List<String> loadProblems() {
        return this.loadProblems;
    }

    public String profile() {
        return this.profile;
    }

    /** Switches to the edits of another profile, keeping those of the others; undo starts over. */
    public void selectProfile(String profile) {
        this.profile = profile;
        this.undo.clear();
        this.redo.clear();
        this.held = List.of();
    }

    /** Every stored edit of the selected profile, held ones included. */
    public List<AvelGraphEdit> edits() {
        return this.profiles.getOrDefault(this.profile, List.of());
    }

    /** The edits to hand the lifecycle: {@link #edits()} without those {@link #rebase} held back. */
    public List<AvelGraphEdit> applicable() {
        if (this.held.isEmpty()) return this.edits();
        List<AvelGraphEdit> applicable = new ArrayList<>(this.edits());
        for (AvelGraphEditProblem problem : this.held) applicable.remove(problem.edit());
        return applicable;
    }

    public boolean isDirty() {
        return !this.profiles.equals(this.savedProfiles);
    }

    public boolean canUndo() {
        return !this.undo.isEmpty();
    }

    public boolean canRedo() {
        return !this.redo.isEmpty();
    }

    public void undo() {
        this.redo.push(this.edits());
        this.store(this.undo.pop());
    }

    public void redo() {
        this.undo.push(this.edits());
        this.store(this.redo.pop());
    }

    /** The player's edit of the operation's target, or null. */
    public AvelGraphEdit editOf(String target) {
        for (AvelGraphEdit edit : this.edits()) {
            if (edit.operation().target().equals(target)) return edit;
        }
        return null;
    }

    /**
     * Puts the player's edit of the operation's target in place of the earlier one, above every edit of another owner on
     * that target in {@code others}, so changing what a mod set overrides it visibly instead of losing to it. Failed
     * program disables stay above everything.
     */
    public void put(AvelGraphOperation operation, List<AvelGraphEdit> others) {
        List<AvelGraphEdit> edits = this.without(operation.target());
        edits.add(new AvelGraphEdit(OWNER, priorityOver(operation.target(), others), operation));
        this.change(edits);
    }

    /** Lowest priority at least 0 above every overridable edit of target in others. */
    public static int priorityOver(String target, List<AvelGraphEdit> others) {
        int priority = 0;
        for (AvelGraphEdit other : others) {
            boolean isOverridable = !other.owner().equals(OWNER) && !other.owner().equals(AvelPlanLifecycle.FAILED_OWNER);
            if (isOverridable && other.operation().target().equals(target)) priority = Math.max(priority, other.priority() + 1);
        }
        return priority;
    }

    public void remove(String target) {
        if (this.editOf(target) != null) this.change(this.without(target));
    }

    /** Drops every edit of node: its switch, replacement, order, connections and rebinds. */
    public void resetNode(String node) {
        List<AvelGraphEdit> edits = new ArrayList<>();
        for (AvelGraphEdit edit : this.edits()) {
            if (!isOfNode(edit.operation().target(), node)) edits.add(edit);
        }
        if (edits.size() != this.edits().size()) this.change(edits);
    }

    public void resetAll() {
        if (!this.edits().isEmpty()) this.change(new ArrayList<>());
    }

    /**
     * Brings the player's pass tweaks onto base: a Replace stores a whole node, so it takes the current node of base and
     * keeps only the blending and viewport the player set. A tweak whose pass is no longer of the same kind is held back,
     * with the reason in {@link #problems}; a Replace of a node base lacks is left to the editor to report.
     */
    public void rebase(AvelGraphPipeline base) {
        List<AvelGraphEdit> rebased = new ArrayList<>();
        List<AvelGraphEditProblem> held = new ArrayList<>();
        for (AvelGraphEdit edit : this.edits()) {
            AvelGraphNode current = edit.operation() instanceof AvelGraphOperation.Replace replace ? base.node(replace.node().id()) : null;
            if (current == null) {
                rebased.add(edit);
                continue;
            }
            AvelGraphNode tweaked = ((AvelGraphOperation.Replace) edit.operation()).node();
            AvelGraphWork work = tweak(current.work(), tweaked.work());
            if (work == null) {
                rebased.add(edit);
                held.add(new AvelGraphEditProblem(edit, AvelGraphEditProblem.Kind.STALE, "pass '" + current.id() + "' is no longer a " + kind(tweaked.work())));
            } else {
                rebased.add(new AvelGraphEdit(edit.owner(), edit.priority(), new AvelGraphOperation.Replace(current.withWork(work))));
            }
        }
        if (!rebased.equals(this.edits())) this.store(rebased);
        this.held = List.copyOf(held);
    }

    /** Why each of the player's edits doesn't apply: those {@link #rebase} held back, then the editor's of result. */
    public List<AvelGraphEditProblem> problems(AvelGraphEditResult result) {
        List<AvelGraphEditProblem> problems = new ArrayList<>(this.held);
        for (AvelGraphEditProblem problem : result.problems()) {
            if (problem.edit().owner().equals(OWNER)) problems.add(problem);
        }
        return problems;
    }

    public void save() throws IOException {
        if (this.profiles.isEmpty()) {
            Files.deleteIfExists(this.file);
        } else {
            JsonObject profiles = new JsonObject();
            this.profiles.forEach((name, edits) -> profiles.add(name, AvelGraphEditCodec.encode(edits)));
            JsonObject document = new JsonObject();
            document.addProperty("format", FORMAT_VERSION);
            document.add("profiles", profiles);
            Files.createDirectories(this.file.getParent());
            Path temporary = this.file.resolveSibling(this.file.getFileName() + TEMPORARY_SUFFIX);
            Files.writeString(temporary, GSON.toJson(document), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, this.file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, this.file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        this.savedProfiles.clear();
        this.savedProfiles.putAll(this.profiles);
    }

    private List<AvelGraphEdit> without(String target) {
        List<AvelGraphEdit> edits = new ArrayList<>();
        for (AvelGraphEdit edit : this.edits()) {
            if (!edit.operation().target().equals(target)) edits.add(edit);
        }
        return edits;
    }

    private void change(List<AvelGraphEdit> edits) {
        this.undo.push(this.edits());
        if (this.undo.size() > MAX_UNDO) this.undo.removeLast();
        this.redo.clear();
        this.store(edits);
    }

    private void store(List<AvelGraphEdit> edits) {
        if (edits.isEmpty()) this.profiles.remove(this.profile);
        else this.profiles.put(this.profile, List.copyOf(edits));
    }

    /** Whether target, an {@link AvelGraphOperation#target()} key, belongs to node. */
    public static boolean isOfNode(String target, String node) {
        return target.equals("enabled:" + node) || target.equals("node:" + node) || target.equals("order:" + node) || target.startsWith("connect:" + node + ":") || target.startsWith("rebind:" + node + ":");
    }

    /** current with the blending and viewport of tweaked, or null when the two are not the same kind of pass. */
    private static AvelGraphWork tweak(AvelGraphWork current, AvelGraphWork tweaked) {
        if (current instanceof AvelGraphWork.Fullscreen pass && tweaked instanceof AvelGraphWork.Fullscreen player) {
            return new AvelGraphWork.Fullscreen(pass.shader(), blended(pass.raster(), player.raster()), player.viewport(), pass.isWindowed());
        }
        if (current instanceof AvelGraphWork.SceneDraw draw && tweaked instanceof AvelGraphWork.SceneDraw player) {
            return new AvelGraphWork.SceneDraw(draw.view(), draw.filter(), draw.order(), draw.shaders(), draw.defaultShader(), blended(draw.raster(), player.raster()), draw.subDraws());
        }
        return null;
    }

    private static AvelGraphRaster blended(AvelGraphRaster current, AvelGraphRaster player) {
        return new AvelGraphRaster(player.blend(), player.blendByResource(), current.depthTest());
    }

    private static String kind(AvelGraphWork work) {
        return work instanceof AvelGraphWork.Fullscreen ? "fullscreen pass" : "scene pass";
    }
}
