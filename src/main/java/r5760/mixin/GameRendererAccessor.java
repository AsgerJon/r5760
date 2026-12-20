package r5760.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Gives access to the bobbing that renderLevel applies. */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
  @Invoker("bobHurt")
  void r5760$bobHurt(CameraRenderState cameraState, PoseStack poseStack);

  @Invoker("bobView")
  void r5760$bobView(CameraRenderState cameraState, PoseStack poseStack);
}
