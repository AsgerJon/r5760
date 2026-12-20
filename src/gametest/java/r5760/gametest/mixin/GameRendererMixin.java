package r5760.gametest.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import r5760.gametest.RealFrame;

/** Keeps a copy of the projection the world is really rendered with. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
  @ModifyArg(
    method = "renderLevel",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;"
        + "getBuffer(Lorg/joml/Matrix4f;)"
        + "Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"
    )
  )
  private Matrix4f r5760$keep(final Matrix4f projection) {
    RealFrame.PROJECTION.set(projection);
    return projection;
  }
}
