package r5760.gametest.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sets the sprint and speed factor of the FOV, and the eye height. */
@Mixin(Camera.class)
public interface CameraFovAccessor {
  @Accessor("fovModifier")
  void r5760$setFovModifier(float value);

  @Accessor("oldFovModifier")
  void r5760$setOldFovModifier(float value);

  @Accessor("eyeHeight")
  void r5760$setEyeHeight(float value);

  @Accessor("eyeHeightOld")
  void r5760$setOldEyeHeight(float value);
}
