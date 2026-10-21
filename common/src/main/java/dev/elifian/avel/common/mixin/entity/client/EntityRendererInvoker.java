//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.entity.client;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface EntityRendererInvoker {
    @Invoker("getBoundingBoxForCulling")
    AABB avel$getBoundingBoxForCulling(Entity entity, float partialTicks);
}
