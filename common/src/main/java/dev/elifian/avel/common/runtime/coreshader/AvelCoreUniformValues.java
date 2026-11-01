package dev.elifian.avel.common.runtime.coreshader;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelCoreUniform;
import dev.elifian.avel.common.api.shader.AvelCoreUniforms;
import dev.elifian.avel.common.avsl.compile.AvslCoreCompiler;
import dev.elifian.avel.common.avsl.compile.AvslCoreShader;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//#endif

public final class AvelCoreUniformValues implements AvelCoreUniforms {
    private static final String CORE_FOLDER = "shaders/core/";
    private static final String AVSL_EXTENSION = ".avsl";
    private static final AvslCoreShader.UniformBlock EMPTY_BLOCK = new AvslCoreShader.UniformBlock(List.of(), 16);

    private final ResourceLocation shader;
    private final Map<String, float[]> floatValues = new HashMap<>();
    private final Map<String, int[]> intValues = new HashMap<>();
    private AvslCoreShader.UniformBlock block;
    private long version;

    AvelCoreUniformValues(ResourceLocation shader) {
        this.shader = shader;
    }

    @Override
    public ResourceLocation shader() {
        return this.shader;
    }

    @Override
    public List<AvelCoreUniform> layout() {
        return block().members().stream().map(member -> new AvelCoreUniform(member.name(), member.type(), member.offset())).toList();
    }

    @Override
    public int size() {
        return block().size();
    }

    @Override
    public void set(String name, float... values) {
        check(name, values.length, false);
        this.intValues.remove(name);
        this.floatValues.put(name, values.clone());
        this.version++;
    }

    @Override
    public void setInt(String name, int... values) {
        check(name, values.length, true);
        this.floatValues.remove(name);
        this.intValues.put(name, values.clone());
        this.version++;
    }

    @Override
    public void write(ByteBuffer buffer) {
        ByteBuffer target = buffer.duplicate().order(ByteOrder.nativeOrder());
        int start = buffer.position();
        for (AvslCoreShader.Member member : block().members()) {
            int offset = start + member.offset();
            float[] floats = this.floatValues.get(member.name());
            int[] ints = this.intValues.get(member.name());
            boolean isInteger = isInteger(member.type());
            for (int i = 0; i < member.defaults().size(); i++) {
                float value = floats != null ? floats[i] : ints != null ? ints[i] : member.defaults().get(i);
                if (isInteger) target.putInt(offset + i * Integer.BYTES, (int) value);
                else target.putFloat(offset + i * Float.BYTES, value);
            }
        }
    }

    public Map<String, float[]> floatValues() {
        return this.floatValues;
    }

    public Map<String, int[]> intValues() {
        return this.intValues;
    }

    public long version() {
        return this.version;
    }

    void reload() {
        this.block = null;
        this.version++;
    }

    private void check(String name, int count, boolean isInteger) {
        AvslCoreShader.UniformBlock current = block();
        if (current == EMPTY_BLOCK) return;
        for (AvslCoreShader.Member member : current.members()) {
            if (!member.name().equals(name)) continue;
            if (member.defaults().size() != count || isInteger(member.type()) != isInteger) {
                throw new IllegalArgumentException("Core shader " + this.shader + " declares " + name + " as " + member.type() + ", got " + count + (isInteger ? " ints" : " floats"));
            }
            return;
        }
        throw new IllegalArgumentException("Core shader " + this.shader + " has no uniform " + name);
    }

    private AvslCoreShader.UniformBlock block() {
        if (this.block == null) this.block = load();
        return this.block;
    }

    private AvslCoreShader.UniformBlock load() {
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        ResourceLocation file = this.shader.withPath(CORE_FOLDER + this.shader.getPath() + AVSL_EXTENSION);
        if (manager.getResource(file).isEmpty()) return EMPTY_BLOCK;
        List<String> problems = new ArrayList<>();
        try {
            AvslCoreShader.UniformBlock loaded = AvslCoreCompiler.uniformBlock(this.shader.toString(), file.getPath(), path -> read(manager, file.withPath(path)), problems);
            if (loaded != null) return loaded;
        } catch (IOException exception) {
            problems.add(exception.toString());
        }
        Avel.LOGGER.error("Core shader {} has problems:\n{}", file, String.join("\n", problems));
        return EMPTY_BLOCK;
    }

    private static boolean isInteger(String type) {
        return type.equals("int") || type.startsWith("ivec");
    }

    private static String read(ResourceManager manager, ResourceLocation location) throws IOException {
        Optional<Resource> resource = manager.getResource(location);
        if (resource.isEmpty()) return null;
        try (BufferedReader reader = resource.get().openAsReader()) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
    }

    //#if MC >= 26.3
    //$$ @Override
    //$$ public GpuBufferSlice slice() {
        //$$ return AvelCoreUniformBuffers.slice(this);
    //$$ }
    //#endif
}
