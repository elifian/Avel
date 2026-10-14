package dev.elifian.chaoslumen.common.gui.option;

import dev.elifian.chaoslumen.common.gui.LumenTextEffects;
import dev.elifian.chaoslumen.common.gui.lang.LumenPackLang;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

public final class LumenOptionsState {
    public static final String TOGGLE_ON_VALUE = "true";
    public static final String TOGGLE_OFF_VALUE = "false";
    private static final String OPTION_KEY_PREFIX = "option.";
    private static final String VALUE_KEY_PREFIX = "value.";
    private static final String SCREEN_KEY_PREFIX = "screen.";
    private static final String PROFILE_KEY_PREFIX = "profile.";
    private static final String PROFILE_COMMENT_BASE_KEY = "profile";
    private static final String VALUE_PREFIX_KEY_PREFIX = "prefix.";
    private static final String VALUE_SUFFIX_KEY_PREFIX = "suffix.";
    private static final String COMMENT_KEY_SUFFIX = ".comment";
    private static final String KEY_SEPARATOR = ".";
    private static final String CUSTOM_PROFILE_KEY = "chaoslumen.options.profile.custom";
    private static final int CURRENT_VALUE_FIRST = 0;
    private static final float[] PROFILE_QUALITY_STOPS = {0.0f, 0.5f, 0.75f, 1.0f};
    private static final int[] PROFILE_COLOR_STOPS = {0xFFE04A, 0x5EE85E, 0xFF9A3A, 0xFF3B30};
    private static final float BOLD_QUALITY = 0.75f;

    public final LumenPack pack;
    private final Map<String, String> pendingValues = new LinkedHashMap<>();
    private final Map<String, String> appliedValues = new LinkedHashMap<>();
    private LumenPackLang lang;
    private String profile;
    private String appliedProfile;

    public LumenOptionsState(LumenPack pack) {
        this.pack = pack;
        LumenOptionSet options = pack.options();
        for (String name : options.options().keySet()) {
            this.pendingValues.put(name, options.value(name));
        }
        this.appliedValues.putAll(this.pendingValues);
        this.profile = this.storedOrMatchingProfile(options);
        this.appliedProfile = this.profile;
        this.lang = LumenPackLang.of(pack);
    }

    public boolean refreshLanguage() {
        LumenPackLang current = LumenPackLang.of(this.pack);
        if (current == this.lang) {
            return false;
        }
        this.lang = current;
        return true;
    }

    public LumenPackLang lang() {
        return this.lang;
    }

    public String value(String name) {
        return this.pendingValues.get(name);
    }

    public String profile() {
        return this.profile;
    }

    public boolean hasPendingChanges() {
        return !this.pendingValues.equals(this.appliedValues) || this.isProfileModified();
    }

    public boolean isModified(String name) {
        return !Objects.equals(this.pendingValues.get(name), this.appliedValues.get(name));
    }

    public boolean isProfileModified() {
        return !Objects.equals(this.profile, this.appliedProfile);
    }

    public boolean isNonDefault(LumenOptionSet.LumenOption option) {
        return !option.defaultValue().equals(this.pendingValues.get(option.name()));
    }

    public List<String> candidates(LumenOptionSet.LumenOption option) {
        List<String> candidates = new ArrayList<>();
        if (option.kind() == LumenOptionSet.Kind.TOGGLE) {
            candidates.add(TOGGLE_ON_VALUE);
            candidates.add(TOGGLE_OFF_VALUE);
        } else {
            candidates.addAll(option.allowed());
        }
        String unlistedCurrentValue = this.pendingValues.get(option.name());
        if (unlistedCurrentValue != null && !candidates.contains(unlistedCurrentValue)) {
            candidates.add(CURRENT_VALUE_FIRST, unlistedCurrentValue);
        }
        return candidates;
    }

    public void set(String name, String value) {
        if (value.equals(this.pendingValues.put(name, value))) {
            return;
        }
        if (this.profile == null || !this.isMatchingProfile(this.profile)) {
            this.profile = this.findMatchingProfile();
        }
    }

    public void selectProfile(String name) {
        Map<String, String> profileOverrides = this.pack.properties().profiles().get(name);
        if (profileOverrides == null) {
            return;
        }
        for (Map.Entry<String, String> override : profileOverrides.entrySet()) {
            if (this.pendingValues.containsKey(override.getKey())) {
                this.pendingValues.put(override.getKey(), override.getValue());
            }
        }
        this.profile = name;
    }

    void clearProfile() {
        this.profile = null;
    }

    public void reset() {
        for (LumenOptionSet.LumenOption option : this.pack.options().options().values()) {
            this.pendingValues.put(option.name(), option.defaultValue());
        }
        this.profile = this.findMatchingProfile();
    }

    public void undo() {
        this.pendingValues.clear();
        this.pendingValues.putAll(this.appliedValues);
        this.profile = this.appliedProfile;
    }

    public void apply() {
        LumenRuntimeManager.get().packOptions().applyChosen(this.nonDefaultValues(), this.profile);
        this.appliedValues.clear();
        this.appliedValues.putAll(this.pendingValues);
        this.appliedProfile = this.profile;
    }

    public Component optionName(String name) {
        return this.labelOrFallback(optionKey(name), name);
    }

    public Component valueName(LumenOptionSet.LumenOption option, String value) {
        String label = this.translatedText(valueKey(option.name(), value));
        if (label != null) {
            return Component.literal(label);
        }
        if (option.kind() == LumenOptionSet.Kind.TOGGLE) {
            return TOGGLE_ON_VALUE.equals(value) ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
        }
        String prefix = this.translatedTextOrEmpty(VALUE_PREFIX_KEY_PREFIX + option.name());
        String suffix = this.translatedTextOrEmpty(VALUE_SUFFIX_KEY_PREFIX + option.name());
        return Component.literal(prefix + value + suffix);
    }

    public Component screenName(String key) {
        return this.labelOrFallback(SCREEN_KEY_PREFIX + key, key);
    }

    public Component profileName(String name) {
        if (name == null) {
            return Component.translatable(CUSTOM_PROFILE_KEY);
        }
        Set<String> profiles = this.pack.properties().profiles().keySet();
        int rank = 0;
        for (String profile : profiles) {
            if (profile.equals(name)) {
                break;
            }
            rank++;
        }
        Component label = this.labelOrFallback(PROFILE_KEY_PREFIX + name, name);
        if (rank == profiles.size()) {
            return label;
        }
        float quality = profiles.size() > 1 ? rank / (float) (profiles.size() - 1) : 1.0f;
        int rgb = profileColor(quality);
        boolean isBold = quality >= BOLD_QUALITY;
        MutableComponent styled = label.copy().withStyle(style -> style.withColor(rgb).withBold(isBold));
        return rank == profiles.size() - 1 ? LumenTextEffects.shaking(styled) : styled;
    }

    private static int profileColor(float quality) {
        int stop = 1;
        while (stop < PROFILE_QUALITY_STOPS.length - 1 && quality > PROFILE_QUALITY_STOPS[stop]) {
            stop++;
        }
        float from = PROFILE_QUALITY_STOPS[stop - 1];
        float blend = (quality - from) / (PROFILE_QUALITY_STOPS[stop] - from);
        int low = PROFILE_COLOR_STOPS[stop - 1];
        int high = PROFILE_COLOR_STOPS[stop];
        int red = Mth.lerpInt(blend, low >> 16 & 0xFF, high >> 16 & 0xFF);
        int green = Mth.lerpInt(blend, low >> 8 & 0xFF, high >> 8 & 0xFF);
        int blue = Mth.lerpInt(blend, low & 0xFF, high & 0xFF);
        return red << 16 | green << 8 | blue;
    }

    public Component comment(String key) {
        String comment = this.translatedText(commentKey(key));
        return comment == null || comment.isBlank() ? null : Component.literal(comment);
    }

    public Component optionComment(String name) {
        return this.comment(optionKey(name));
    }

    public Component screenComment(String key) {
        return this.comment(SCREEN_KEY_PREFIX + key);
    }

    public Component profileComment() {
        return this.comment(PROFILE_COMMENT_BASE_KEY);
    }

    static String optionKey(String name) {
        return OPTION_KEY_PREFIX + name;
    }

    static String valueKey(String optionName, String value) {
        return VALUE_KEY_PREFIX + optionName + KEY_SEPARATOR + value;
    }

    static String commentKey(String key) {
        return key + COMMENT_KEY_SUFFIX;
    }

    private String storedOrMatchingProfile(LumenOptionSet options) {
        return options.profile() != null ? options.profile() : this.findMatchingProfile();
    }

    private String findMatchingProfile() {
        for (String name : this.pack.properties().profiles().keySet()) {
            if (this.isMatchingProfile(name)) {
                return name;
            }
        }
        return null;
    }

    private boolean isMatchingProfile(String profileName) {
        Map<String, String> profileOverrides = this.pack.properties().profiles().get(profileName);
        if (profileOverrides == null) {
            return false;
        }
        for (Map.Entry<String, String> override : profileOverrides.entrySet()) {
            String current = this.pendingValues.get(override.getKey());
            if (current != null && !current.equals(override.getValue())) {
                return false;
            }
        }
        return true;
    }

    private Map<String, String> nonDefaultValues() {
        Map<String, String> nonDefaultValues = new LinkedHashMap<>();
        for (LumenOptionSet.LumenOption option : this.pack.options().options().values()) {
            String value = this.pendingValues.get(option.name());
            if (value != null && !value.equals(option.defaultValue())) {
                nonDefaultValues.put(option.name(), value);
            }
        }
        return nonDefaultValues;
    }

    private Component labelOrFallback(String key, String fallback) {
        String label = this.translatedText(key);
        return Component.literal(label == null ? fallback : label);
    }

    private String translatedTextOrEmpty(String key) {
        String text = this.translatedText(key);
        return text == null ? "" : text;
    }

    private String translatedText(String key) {
        return this.lang.text(key);
    }
}
