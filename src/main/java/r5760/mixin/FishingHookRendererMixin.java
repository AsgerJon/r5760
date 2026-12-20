package r5760.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import r5760.NearPlaneSolver;

/**
 * Keeps the fishing line attached to the rod.
 *
 * <p>The first-person hand position is a point on the near plane times a
 * constant, which is only right for the vanilla near distance.
 */
@Mixin(FishingHookRenderer.class)
public abstract class FishingHookRendererMixin {
  @ModifyExpressionValue(
    method = "getPlayerHandPos",
    at = @At(value = "CONSTANT", args = "doubleValue=960.0")
  )
  private double r5760$undoNear(final double vanilla) {
    Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
    float near = ((CameraAccessor) camera).r5760$projection().zNear();
    return vanilla * (NearPlaneSolver.VANILLA_NEAR / near);
  }
}
