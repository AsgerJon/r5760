package r5760;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.DoubleFunction;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.CameraEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import r5760.mixin.GameRendererAccessor;

/**
 * What GameRenderer.renderLevel multiplies onto the world projection.
 *
 * <p>View bobbing moves the rendered eye by up to 0.1 blocks, the hurt tilt
 * rolls it, and nausea and portals make it wobble. The rendered near plane
 * is not where the camera alone puts it.
 */
public final class ViewEffects {
  private ViewEffects() {
  }

  /**
   * Returns the inverse of the effects the coming frame is rendered with.
   *
   * @return the matrix for a given part of the bobbing that is kept
   */
  public static DoubleFunction<Matrix4f> inverse(
    final Minecraft minecraft,
    final Entity entity,
    final DeltaTracker deltaTracker,
    final float entityPartialTicks
  ) {
    CameraRenderState camera = new CameraRenderState();
    extract(camera.entityRenderState, entity, entityPartialTicks);
    float bob = camera.entityRenderState.bob;
    boolean bobs = minecraft.options.bobView().get();
    float wobble = wobble(minecraft, deltaTracker);
    float angle = minecraft.player.getSpinningEffectAngle(
      deltaTracker.getGameTimeDeltaPartialTick(false)
    );
    GameRendererAccessor renderer =
      (GameRendererAccessor) minecraft.gameRenderer;
    return keep -> {
      camera.entityRenderState.bob = (float) (bob * keep);
      PoseStack stack = new PoseStack();
      renderer.r5760$bobHurt(camera, stack);
      if (bobs) {
        renderer.r5760$bobView(camera, stack);
      }
      Matrix4f matrix = new Matrix4f(stack.last().pose());
      spin(matrix, wobble, angle);
      return matrix.invert();
    };
  }

  /** Returns the strength of the wobble, from 0 to 1. */
  public static float wobble(
    final Minecraft minecraft, final DeltaTracker deltaTracker
  ) {
    LocalPlayer player = minecraft.player;
    float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(false);
    float scale = minecraft.options.screenEffectScale().get().floatValue();
    return scale * scale * Math.max(
      Mth.lerp(
        partialTicks,
        player.oPortalEffectIntensity,
        player.portalEffectIntensity
      ),
      player.getEffectBlendFactor(MobEffects.NAUSEA, partialTicks)
    );
  }

  /**
   * Returns how much of a sideways distance a wobble can turn into a
   * vertical one, over all angles. Sodium puts the wobble of the last frame
   * into the culling frustum, so its exact angle is not known.
   */
  public static double squeeze(final float wobble) {
    return wobble > 0.0F ? (1.0 - skew(wobble)) / 2.0 : 0.0;
  }

  /** Applies the wobble the way renderLevel does. */
  public static void spin(
    final Matrix4f matrix, final float wobble, final float degrees
  ) {
    if (wobble > 0.0F) {
      float half = Mth.SQRT_OF_TWO / 2.0F;
      Vector3f axis = new Vector3f(0.0F, half, half);
      float angle = degrees * (float) (Math.PI / 180.0);
      matrix.rotate(angle, axis);
      matrix.scale(1.0F / skew(wobble), 1.0F, 1.0F);
      matrix.rotate(-angle, axis);
    }
  }

  private static float skew(final float wobble) {
    float skew = 5.0F / (wobble * wobble + 5.0F) - wobble * 0.04F;
    return skew * skew;
  }

  /** Fills the fields the bobbing reads, like Camera.extractRenderState. */
  private static void extract(
    final CameraEntityRenderState state,
    final Entity entity,
    final float partialTicks
  ) {
    if (entity instanceof LivingEntity living) {
      state.isLiving = true;
      state.isDeadOrDying = living.isDeadOrDying();
      state.hurtDir = living.getHurtDir();
      state.hurtTime = living.hurtTime - partialTicks;
      state.deathTime = living.deathTime + partialTicks;
      state.hurtDuration = living.hurtDuration;
    }
    if (entity instanceof AbstractClientPlayer player) {
      state.isPlayer = true;
      ClientAvatarState avatar = player.avatarState();
      state.backwardsInterpolatedWalkDistance =
        avatar.getBackwardsInterpolatedWalkDistance(partialTicks);
      state.bob = avatar.getInterpolatedBob(partialTicks);
    }
  }
}
