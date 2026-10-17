package dev.elifian.avel.common.runtime.material.id;

import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

record AvelStateFilter(String propertyName, Set<String> acceptedValues) {
    static boolean acceptAll(BlockState state, List<AvelStateFilter> filters) {
        for (AvelStateFilter filter : filters) {
            if (!filter.accepts(state)) {
                return false;
            }
        }
        return true;
    }

    boolean accepts(BlockState state) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(this.propertyName);
        boolean isUnknownPropertyIgnored = property == null;
        return isUnknownPropertyIgnored || this.acceptedValues.contains(AvelBlockStates.valueName(state, property));
    }
}
