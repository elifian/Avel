package dev.elifian.avel.common.shader.host;

import java.util.List;

/**
 * Where a program finds the values of its host uniforms and live options. A uniform none of the blocks holds, such as one
 * of an integration that is not installed, is the constant zero. An {@code extern uniform} of a host module stays a plain
 * uniform the draw code sets by name; Vulkan takes it under the relaxed rules ChaosLib compiles with.
 *
 * @param isAlphaTested value of {@code fragment.alphaTested}, a constant because every alpha test is a draw variant of its own
 */
public record AvelHostUniforms(List<AvelHostBlock> blocks, boolean isAlphaTested) {
    public AvelHostUniforms {
        blocks = List.copyOf(blocks);
    }

    public AvelHostUniforms withAlphaTest(boolean isAlphaTested) {
        return this.isAlphaTested == isAlphaTested ? this : new AvelHostUniforms(this.blocks, isAlphaTested);
    }

    /** Reads the uniforms of the block named like {@code block} through its members instead. */
    public AvelHostUniforms with(AvelHostBlock block) {
        return new AvelHostUniforms(this.blocks.stream().map(held -> held.name().equals(block.name()) ? block : held).toList(), this.isAlphaTested);
    }
}
