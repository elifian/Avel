package dev.elifian.chaoslumen.common.glsl.resource;

import dev.elifian.chaoslumen.common.ChaosLumen;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

public final class LumenShaderResources {
    private static final String CHAOSLUMEN_SHADER_FOLDER = "shaders/";
    private static final String VERSION_DIRECTIVE = "#version";
    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    private LumenShaderResources() {
    }

    public static String load(String name) {
        return loadAsset(ChaosLumen.MOD_ID, CHAOSLUMEN_SHADER_FOLDER + name);
    }

    public static String load(ResourceLocation location) {
        return loadAsset(location.getNamespace(), location.getPath());
    }

    public static String loadLibrary(String path) {
        String classpathPath = "assets/" + ChaosLumen.MOD_ID + "/" + path;
        String cached = CACHE.get(classpathPath);
        if (cached != null) {
            return cached;
        }
        try (InputStream stream = open(classpathPath)) {
            if (stream == null) {
                return null;
            }
            String source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            CACHE.put(classpathPath, source);
            return source;
        } catch (IOException exception) {
            throw new UncheckedIOException("cannot read shader resource " + classpathPath, exception);
        }
    }

    public static String withDefines(String source, Map<String, String> defines) {
        if (defines.isEmpty()) {
            return source;
        }
        StringBuilder defineLines = new StringBuilder();
        defines.forEach((name, value) -> defineLines.append(defineLine(name, value)));
        int insertAt = source.startsWith(VERSION_DIRECTIVE) ? endOfFirstLine(source) : 0;
        return source.substring(0, insertAt) + defineLines + source.substring(insertAt);
    }

    public static String defineLine(String name, String value) {
        return value.isEmpty() ? "#define " + name + "\n" : "#define " + name + " " + value + "\n";
    }

    private static String loadAsset(String namespace, String path) {
        String classpathPath = "assets/" + namespace + "/" + path;
        return CACHE.computeIfAbsent(classpathPath, LumenShaderResources::read);
    }

    private static String read(String classpathPath) {
        try (InputStream stream = open(classpathPath)) {
            if (stream == null) {
                throw new IllegalStateException("missing shader resource " + classpathPath);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("cannot read shader resource " + classpathPath, exception);
        }
    }

    private static InputStream open(String classpathPath) {
        InputStream stream = LumenShaderResources.class.getClassLoader().getResourceAsStream(classpathPath);
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        if (stream == null && contextLoader != null) {
            stream = contextLoader.getResourceAsStream(classpathPath);
        }
        return stream;
    }

    private static int endOfFirstLine(String source) {
        int newline = source.indexOf('\n');
        return newline < 0 ? source.length() : newline + 1;
    }
}
