package r5760.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Projection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import r5760.BlockSpace;
import r5760.EyeClearance;
import r5760.NearPlane;
import r5760.NearPlaneSolver;
import r5760.View;
import r5760.ViewEffects;

/**
 * Fits the near plane once the position of the eye is known.
 *
 * <p>The value is stored in the projection. The projection matrix, the
 * third-person collision and the fog test already read it from there. The
 * culling frustum, and with it the view-blocking test, is made to read it
 * from there too.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
  @Unique
  private static final float R5760$STEP = 0.05F;

  @Shadow
  @Final
  private Minecraft minecraft;

  @Shadow
  @Final
  private Projection projection;

  @Shadow
  @Final
  private Vector3f forwards;

  @Shadow
  @Final
  private Quaternionf rotation;

  @Shadow
  private Level level;

  @Shadow
  private Entity entity;

  @Shadow
  private Vec3 position;

  @Shadow
  private boolean detached;

  @Shadow
  private float fov;

  @Unique
  private View r5760$view;

  @Unique
  private float r5760$bobbing = 1.0F;

  @Shadow
  public abstract float getCameraEntityPartialTicks(DeltaTracker tracker);

  @Inject(
    method = "update",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V"
    )
  )
  private void r5760$prepare(
    final DeltaTracker deltaTracker, final CallbackInfo callback
  ) {
    float wobble = ViewEffects.wobble(this.minecraft, deltaTracker);
    this.r5760$view = new View(
      (double) this.projection.width() / this.projection.height(),
      Math.max(this.fov, this.minecraft.options.fov().get()),
      this.fov,
      ViewEffects.squeeze(wobble),
      ViewEffects.inverse(
        this.minecraft,
        this.entity,
        deltaTracker,
        this.getCameraEntityPartialTicks(deltaTracker)
      ),
      false
    );
  }

  @Inject(
    method = "update",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V",
      shift = At.Shift.AFTER
    )
  )
  private void r5760$fitEye(
    final DeltaTracker deltaTracker, final CallbackInfo callback
  ) {
    if (!this.detached) {
      BlockSpace space = this.r5760$space(this.position);
      this.r5760$use(NearPlaneSolver.solve(
        EyeClearance.of(this.entity), this.r5760$view, space::free
      ));
    }
  }

  /** The camera is still at the eye here, and the collision is next. */
  @Inject(method = "getMaxZoom", at = @At("HEAD"))
  private void r5760$fitProbes(
    final float distance, final CallbackInfoReturnable<Float> callback
  ) {
    EyeClearance hitbox = EyeClearance.of(this.entity);
    BlockSpace space = this.r5760$space(this.position);
    this.r5760$use(NearPlaneSolver.solve(
      hitbox == null ? null : hitbox.cube(),
      this.r5760$view.probe(),
      space::free
    ));
  }

  /**
   * Keeps the near plane clear where the third-person camera ends up.
   *
   * <p>The collision only tests the corners of its cube. An edge or a post
   * can be between them.
   */
  @ModifyReturnValue(method = "getMaxZoom", at = @At("RETURN"))
  private float r5760$pullIn(final float distance) {
    float near = this.projection.zNear();
    float step = Math.max(R5760$STEP, distance / 128.0F);
    float clear = distance;
    Vec3 eye = this.r5760$behind(clear);
    BlockSpace space = this.r5760$space(eye);
    while (clear > 0.0F && (space.blind() || !space.free(
      this.r5760$view.bounds(near, 0.0, this.rotation, eye)
        .inflate(near * 0.01)
    ))) {
      clear = Math.max(0.0F, clear - step);
      eye = this.r5760$behind(clear);
      space = this.r5760$space(eye);
    }
    this.r5760$bobbing = this.r5760$bobbingAt(near, space, eye);
    return clear;
  }

  @ModifyExpressionValue(
    method = "createCullFrustum",
    at = @At(value = "CONSTANT", args = "floatValue=0.05")
  )
  private float r5760$shareNear(final float vanilla) {
    return this.projection.zNear();
  }

  @ModifyExpressionValue(
    method = "extractRenderState",
    at = @At(
      value = "INVOKE",
      target = "Lnet/minecraft/client/entity/ClientAvatarState;"
        + "getInterpolatedBob(F)F"
    )
  )
  private float r5760$limitBobbing(final float bob) {
    return bob * this.r5760$bobbing;
  }

  @Unique
  private float r5760$bobbingAt(
    final float near, final BlockSpace space, final Vec3 eye
  ) {
    return (float) NearPlaneSolver.largest(1.0, keep -> space.free(
      this.r5760$view.bounds(near, keep, this.rotation, eye)
        .inflate(near * 0.01)
    ));
  }

  @Unique
  private Vec3 r5760$behind(final float distance) {
    return this.position.add(new Vec3(this.forwards).scale(-distance));
  }

  @Unique
  private BlockSpace r5760$space(final Vec3 eye) {
    return new BlockSpace(this.level, this.entity, eye);
  }

  @Unique
  private void r5760$use(final NearPlane plane) {
    this.projection.setupPerspective(
      plane.distance(),
      this.projection.zFar(),
      this.projection.fov(),
      this.projection.width(),
      this.projection.height()
    );
    this.r5760$bobbing = plane.bobbing();
  }
}
