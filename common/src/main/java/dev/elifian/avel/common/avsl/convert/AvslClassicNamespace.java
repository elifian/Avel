package dev.elifian.avel.common.avsl.convert;

import dev.elifian.avel.common.avsl.convert.AvslClassicStage.Declaration;
import dev.elifian.avel.common.avsl.parse.AvslTokens;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AvslClassicNamespace {
    static final class Entry {
        final Declaration declaration;
        private final Set<String> guards = new LinkedHashSet<>();
        private final Map<String, Set<String>> tagsByDimension = new HashMap<>();

        private Entry(Declaration declaration, String tag, String dimension) {
            this.declaration = declaration;
            add(declaration.guard(), tag, dimension);
        }

        boolean isDefine() {
            return AvslClassicNamespace.isDefine(this.declaration);
        }

        String guard() {
            if (this.guards.contains("")) return null;
            if (this.guards.size() == 1) return this.guards.iterator().next();
            return "(" + String.join(") || (", this.guards) + ")";
        }

        private void add(String guard, String tag, String dimension) {
            addGuard(guard);
            this.tagsByDimension.computeIfAbsent(dimension, key -> new HashSet<>()).add(tag);
        }

        private boolean isDeclaredByOtherProgramIn(String dimension, String tag) {
            for (Map.Entry<String, Set<String>> declared : this.tagsByDimension.entrySet()) {
                boolean isSameDimension = declared.getKey().isEmpty() || dimension.isEmpty() || declared.getKey().equals(dimension);
                if (!isSameDimension) continue;
                for (String other : declared.getValue()) {
                    if (!other.equals(tag)) return true;
                }
            }
            return false;
        }

        private void addGuard(String guard) {
            if (guard == null) {
                this.guards.clear();
                this.guards.add("");
            } else if (!this.guards.contains("")) {
                this.guards.add(guard);
            }
        }
    }

    final List<Entry> order = new ArrayList<>();
    private final Map<String, List<Entry>> entriesByKey = new LinkedHashMap<>();
    private final Set<String> functionNames = new HashSet<>();
    private final Set<String> reservedUniforms = new HashSet<>();
    private final Set<String> customUniforms;
    private final List<String> notes;

    AvslClassicNamespace(Set<String> customUniforms, List<String> notes) {
        this.customUniforms = customUniforms;
        this.notes = notes;
    }

    Map<String, String> register(AvslClassicStage stage, String tag, String dimension) {
        Map<String, String> renames = new HashMap<>();
        List<Declaration> declarations = new ArrayList<>();
        for (Declaration declaration : stage.declarations) declarations.add(inDimension(declaration, dimension));
        Set<String> clashing = clashing(declarations, tag, dimension);
        while (!clashing.isEmpty()) {
            for (String name : clashing) {
                String renamed = name + "_" + tag;
                renames.put(name, renamed);
                declarations = renamed(declarations, name, renamed);
            }
            clashing = clashing(declarations, tag, dimension);
        }
        for (Declaration declaration : declarations) add(declaration, tag, dimension);
        for (Map.Entry<String, String> rename : renames.entrySet()) {
            Declaration alias = uniformAlias(stage.declarations, rename.getKey(), rename.getValue(), dimension);
            if (alias != null) add(alias, tag, dimension);
        }
        return renames;
    }

    private Declaration uniformAlias(List<Declaration> declarations, String name, String renamed, String dimension) {
        if (!isUniform(name)) return null;
        List<String> guards = new ArrayList<>();
        String file = null;
        for (Declaration declaration : declarations) {
            if (!declaration.name().equals(name)) continue;
            if (declaration.guard() == null) return null;
            guards.add(declaration.guard());
            file = declaration.file();
        }
        if (guards.isEmpty()) return null;
        String guard = (dimension.isEmpty() ? "" : "defined(" + dimension + ") && ") + "!((" + String.join(") || (", guards) + "))";
        return new Declaration(renamed, "#define " + renamed, "#define " + renamed + " " + name, guard, file);
    }

    private boolean isUniform(String name) {
        return this.customUniforms.contains(name) || this.reservedUniforms.contains(name) || AvelGlslTypes.frameMemberType(name) != null;
    }

    void add(Declaration declaration, String tag, String dimension) {
        if (!isDefine(declaration) && isFunction(declaration)) this.functionNames.add(declaration.name());
        List<Entry> entries = this.entriesByKey.computeIfAbsent(declaration.key(), key -> new ArrayList<>());
        for (Entry entry : entries) {
            if (entry.declaration.text().equals(declaration.text())) {
                entry.add(declaration.guard(), tag, dimension);
                return;
            }
        }
        if (isDefine(declaration)) {
            for (Entry entry : entries) {
                if (!entry.isDeclaredByOtherProgramIn(dimension, tag)) continue;
                this.notes.add(tag + ": " + declaration.text() + " differs from " + entry.declaration.text() + "; kept the first");
                return;
            }
        }
        Entry entry = new Entry(declaration, tag, dimension);
        entries.add(entry);
        this.order.add(entry);
    }

    boolean declares(String name) {
        return this.entriesByKey.containsKey(name) || this.functionNames.contains(name);
    }

    void reserve(String uniform) {
        this.reservedUniforms.add(uniform);
    }

    String varyingGuard(String name) {
        List<Entry> entries = this.entriesByKey.get(name);
        if (entries == null || entries.isEmpty()) return null;
        Entry union = new Entry(entries.get(0).declaration, "", "");
        for (Entry entry : entries) entry.guards.forEach(guard -> union.addGuard(guard.isEmpty() ? null : guard));
        return union.guard();
    }

    private static Declaration inDimension(Declaration declaration, String dimension) {
        String guard = dimension.isEmpty() ? declaration.guard() : "defined(" + dimension + ")" + (declaration.guard() == null ? "" : " && (" + declaration.guard() + ")");
        return new Declaration(declaration.name(), declaration.key(), declaration.text(), guard, declaration.file());
    }

    private Set<String> clashing(List<Declaration> declarations, String tag, String dimension) {
        Set<String> clashing = new LinkedHashSet<>();
        for (Declaration declaration : declarations) {
            if (clashes(declaration, tag, dimension)) clashing.add(declaration.name());
        }
        return clashing;
    }

    private boolean clashes(Declaration declaration, String tag, String dimension) {
        if (isDefine(declaration)) return false;
        if (isUniform(declaration.name())) return true;
        if (isFunction(declaration) ? this.entriesByKey.containsKey(declaration.name()) : this.functionNames.contains(declaration.name())) {
            return true;
        }
        List<Entry> entries = this.entriesByKey.get(declaration.key());
        if (entries == null) return false;
        Entry same = null;
        for (Entry entry : entries) {
            if (entry.declaration.text().equals(declaration.text())) same = entry;
        }
        if (same == null) return true;
        if (same.guards.contains("") || same.guards.contains(declaration.guard() == null ? "" : declaration.guard())) {
            return false;
        }
        for (Entry entry : entries) {
            if (entry != same && entry.isDeclaredByOtherProgramIn(dimension, tag)) return true;
        }
        return false;
    }

    private static boolean isDefine(Declaration declaration) {
        return declaration.key().startsWith("#define ");
    }

    private static boolean isFunction(Declaration declaration) {
        return declaration.key().contains("(");
    }

    private static List<Declaration> renamed(List<Declaration> declarations, String name, String renamed) {
        List<Declaration> result = new ArrayList<>();
        for (Declaration declaration : declarations) {
            String key = declaration.key();
            if (key.equals(name) || key.startsWith(name + "(")) key = renamed + key.substring(name.length());
            String declared = declaration.name().equals(name) ? renamed : declaration.name();
            result.add(new Declaration(declared, key, renameIn(declaration.text(), name, renamed), declaration.guard(), declaration.file()));
        }
        return result;
    }

    private static String renameIn(String text, String name, String renamed) {
        List<AvslTokens.Token> tokens = AvslTokens.tokenize(text);
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < tokens.size(); i++) {
            AvslTokens.Token token = tokens.get(i);
            int previous = AvslTokens.previousSignificant(tokens, i);
            boolean isMember = previous >= 0 && tokens.get(previous).is(".");
            result.append(token.isWord(name) && !isMember ? renamed : token.text());
        }
        return result.toString();
    }
}
