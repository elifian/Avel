package dev.elifian.chaoslumen.common.runtime.material.id;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class LumenBlockStates {
    private LumenBlockStates() {
    }

    static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    public static BlockState copyMatchingProperties(BlockState source, Block target) {
        BlockState targetState = target.defaultBlockState();
        for (Property<?> sourceProperty : source.getProperties()) {
            Property<?> targetProperty = target.getStateDefinition().getProperty(sourceProperty.getName());
            if (targetProperty != null) {
                targetState = withValueName(targetState, targetProperty, valueName(source, sourceProperty));
            }
        }
        return targetState;
    }

    private static <T extends Comparable<T>> BlockState withValueName(BlockState state, Property<T> property,
            String valueName) {
        return property.getValue(valueName).map(value -> state.setValue(property, value)).orElse(state);
    }
}
