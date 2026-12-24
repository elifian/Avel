package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.check.AvelShaderSession.PlacedLayer;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Menu;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Profile;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Screen;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ScreenItem;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Text;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Joins the menu parts of every module into the menu of the pack and checks what needs all of them: screen and profile
 * names, screen links, layer pages, profile parents, the screen and profile text keys, roles, and which options and
 * screens the menu reaches from {@code main}.
 */
final class AvelShaderPackMenu {
    /** The tooltip of the profile switch. */
    private static final String PROFILE_SWITCH_COMMENT = "profile.comment";

    private final List<AvelShaderProblem> problems;
    private final List<AvelShaderProblem> warnings;
    private final Map<String, Screen> screens = new LinkedHashMap<>();
    private final Map<String, Profile> profiles = new LinkedHashMap<>();

    private AvelShaderPackMenu(List<AvelShaderProblem> problems, List<AvelShaderProblem> warnings) {
        this.problems = problems;
        this.warnings = warnings;
    }

    static Menu join(Map<String, AvelShaderModule> modules, List<PlacedLayer> layers, List<AvelShaderProblem> problems, List<AvelShaderProblem> warnings) {
        return new AvelShaderPackMenu(problems, warnings).run(modules, layers);
    }

    private Menu run(Map<String, AvelShaderModule> modules, List<PlacedLayer> layers) {
        Map<String, Integer> colors = new LinkedHashMap<>();
        List<Text> texts = new ArrayList<>();
        for (AvelShaderModule module : modules.values()) {
            colors.putAll(module.menu().colors());
            for (Screen screen : module.menu().screens()) {
                Screen existing = this.screens.putIfAbsent(screen.name(), screen);
                if (existing != null) this.problem(screen.location(), "screen " + screen.name() + " is already declared at " + where(existing.location()));
            }
            for (Profile profile : module.menu().profiles()) {
                Profile existing = this.profiles.putIfAbsent(profile.name(), profile);
                if (existing != null) this.problem(profile.location(), "profile " + profile.name() + " is already declared at " + where(existing.location()));
            }
            texts.addAll(module.menu().texts());
        }
        this.checkScreens();
        this.checkProfiles();
        this.checkTexts(texts);
        this.checkPages(layers);
        this.checkOptions(modules);
        this.checkReach(modules);
        return new Menu(Collections.unmodifiableMap(colors), List.copyOf(this.screens.values()), List.copyOf(this.profiles.values()), List.copyOf(texts));
    }

    private void checkScreens() {
        if (!this.screens.isEmpty() && !this.screens.containsKey(Menu.MAIN_SCREEN)) this.problem(this.screens.values().iterator().next().location(), "the menu has screens but none named main, the screen it opens on");
        for (Screen screen : this.screens.values()) {
            for (ScreenItem item : screen.items()) {
                if (item instanceof ScreenItem.Link link && !this.screens.containsKey(link.screen())) this.problem(link.location(), "screen " + screen.name() + " lists " + link.screen() + ", which is neither an option nor a screen");
            }
        }
    }

    private void checkProfiles() {
        for (Profile profile : this.profiles.values()) {
            if (profile.parent() == null) continue;
            if (!this.profiles.containsKey(profile.parent())) {
                this.problem(profile.location(), "profile " + profile.name() + " extends " + profile.parent() + ", which is not a profile");
                continue;
            }
            List<String> chain = new ArrayList<>(List.of(profile.name()));
            for (String parent = profile.parent(); parent != null && !chain.subList(1, chain.size()).contains(parent); parent = this.parentOf(parent)) {
                chain.add(parent);
                if (parent.equals(profile.name())) {
                    this.problem(profile.location(), "profile " + profile.name() + " extends itself: " + String.join(" -> ", chain));
                    break;
                }
            }
        }
    }

    private String parentOf(String name) {
        Profile profile = this.profiles.get(name);
        return profile == null ? null : profile.parent();
    }

    private void checkTexts(List<Text> texts) {
        Set<String> seen = new HashSet<>();
        for (Text text : texts) {
            if (!seen.add(text.language() + " " + text.key())) {
                this.problem(text.location(), "text " + text.language() + " sets " + text.key() + " twice");
                continue;
            }
            boolean isScreen = text.key().startsWith("screen.");
            if (!isScreen && !text.key().startsWith("profile.") || text.key().equals(PROFILE_SWITCH_COMMENT)) continue;
            String name = AvelShaderMenuChecker.keyName(text.key());
            if (isScreen && !this.screens.containsKey(name)) this.problem(text.location(), "text key " + text.key() + " names " + name + ", which is not a screen");
            if (!isScreen && !this.profiles.containsKey(name)) this.problem(text.location(), "text key " + text.key() + " names " + name + ", which is not a profile");
        }
    }

    private void checkPages(List<PlacedLayer> layers) {
        for (PlacedLayer placed : layers) {
            for (String page : placed.layer().pages()) {
                if (!page.equals(Menu.MAIN_SCREEN) && !this.screens.containsKey(page)) this.problem(placed.layer().location(), "layer " + placed.layer().name() + " shows on page " + page + ", which is not a screen");
            }
        }
    }

    /* Saved values, profiles and live parameters know an option by its bare name, so two modules cannot share one. */
    private void checkOptions(Map<String, AvelShaderModule> modules) {
        Map<String, Option> players = new HashMap<>();
        Map<String, Option> named = new HashMap<>();
        for (AvelShaderModule module : modules.values()) {
            for (Option option : module.options()) {
                Option existing = named.putIfAbsent(option.id().name(), option);
                if (existing != null) this.problem(option.location(), "option " + option.id().name() + " is already declared in " + existing.id().module());
                if (option.role() == null) continue;
                Option player = players.putIfAbsent(option.role(), option);
                if (player != null) this.problem(option.location(), "role " + option.role() + " is already played by option " + player.id().name());
            }
        }
    }

    /* Without screens the menu lists every option; with screens an option is reachable when a screen reached from main places it or lists others. */
    private void checkReach(Map<String, AvelShaderModule> modules) {
        Screen main = this.screens.get(Menu.MAIN_SCREEN);
        if (main == null) return;
        Set<String> reached = new HashSet<>();
        Set<SymbolId> placed = new HashSet<>();
        boolean hasOthers = false;
        Deque<Screen> pending = new ArrayDeque<>(List.of(main));
        reached.add(main.name());
        while (!pending.isEmpty()) {
            for (ScreenItem item : pending.pop().items()) {
                if (item instanceof ScreenItem.OptionRow row) placed.add(row.option());
                else if (item instanceof ScreenItem.Others) hasOthers = true;
                else if (item instanceof ScreenItem.Link link && this.screens.containsKey(link.screen()) && reached.add(link.screen())) pending.add(this.screens.get(link.screen()));
            }
        }
        for (Screen screen : this.screens.values()) {
            if (!reached.contains(screen.name())) this.warnings.add(new AvelShaderProblem(screen.location(), "screen " + screen.name() + " cannot be reached from main"));
        }
        if (hasOthers) return;
        for (AvelShaderModule module : modules.values()) {
            for (Option option : module.options()) {
                if (!placed.contains(option.id())) this.warnings.add(new AvelShaderProblem(option.location(), "option " + option.id().name() + " is on no screen reached from main, so players cannot change it"));
            }
        }
    }

    private void problem(AvelShaderLocation location, String message) {
        this.problems.add(new AvelShaderProblem(location, message));
    }

    private static String where(AvelShaderLocation location) {
        return location.file() + ":" + location.line();
    }
}
