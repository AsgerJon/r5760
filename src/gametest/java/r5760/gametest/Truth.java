package r5760.gametest;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import r5760.ViewEffects;
import r5760.mixin.GameRendererAccessor;

/** What should be on the screen, worked out from the blocks. */
final class Truth {
  private Truth() {
  }

  /** Whether the point is inside a block that blocks the view. */
  static boolean blind(final Level level, final Vec3 eye) {
    BlockPos pos = BlockPos.containing(eye);
    BlockState state = level.getBlockState(pos);
    return state.getRenderShape() != RenderShape.INVISIBLE
      && state.isViewBlocking(level, pos, new AABB(eye, eye));
  }

  /**
   * Whether a solid block is between the rendered eye and the near plane.
   *
   * @param matrix projection with all effects, times the view rotation
   */
  static boolean clipped(
    final Level level, final Vec3 eye, final Matrix4f matrix
  ) {
    return !clippedBlock(level, eye, matrix).isEmpty();
  }

  /** Describes the first block that is clipped, or returns "". */
  static String clippedBlock(
    final Level level, final Vec3 eye, final Matrix4f matrix
  ) {
    Matrix4f inverse = matrix.invert(new Matrix4f());
    AABB.Builder builder = new AABB.Builder();
    Vector4f centre = inverse.transform(new Vector4f(0, 0, 1, 0));
    builder.include(
      new Vector3f(centre.x, centre.y, centre.z).div(centre.w)
    );
    for (int i = 0; i < 4; i++) {
      builder.include(inverse.transformProject(new Vector3f(
        (i & 1) == 0 ? -1.0F : 1.0F, (i & 2) == 0 ? -1.0F : 1.0F, 1.0F
      )));
    }
    AABB box = builder.build().move(eye.x, eye.y, eye.z);
    for (BlockPos pos : BlockPos.betweenClosed(
      BlockPos.containing(box.getMinPosition()),
      BlockPos.containing(box.getMaxPosition())
    )) {
      if (hits(level, level.getBlockState(pos), pos, eye, box)) {
        return level.getBlockState(pos) + " " + pos.toShortString()
          + " in " + box;
      }
    }
    return "";
  }

  /** The matrix renderLevel would use for the camera as it is now. */
  static Matrix4f matrix(
    final Minecraft minecraft,
    final Camera camera,
    final DeltaTracker tracker
  ) {
    CameraRenderState state = new CameraRenderState();
    camera.extractRenderState(state, tracker);
    PoseStack stack = new PoseStack();
    GameRendererAccessor renderer =
      (GameRendererAccessor) minecraft.gameRenderer;
    renderer.r5760$bobHurt(state, stack);
    if (minecraft.options.bobView().get()) {
      renderer.r5760$bobView(state, stack);
    }
    Matrix4f matrix = new Matrix4f(state.projectionMatrix)
      .mul(stack.last().pose());
    ViewEffects.spin(
      matrix,
      ViewEffects.wobble(minecraft, tracker),
      minecraft.player.getSpinningEffectAngle(
        tracker.getGameTimeDeltaPartialTick(false)
      )
    );
    return matrix.mul(state.viewRotationMatrix);
  }

  private static boolean hits(
    final Level level,
    final BlockState state,
    final BlockPos pos,
    final Vec3 eye,
    final AABB box
  ) {
    if (state.getRenderShape() == RenderShape.INVISIBLE) {
      return false;
    }
    if (state.isViewBlocking(level, pos, box)) {
      return true;
    }
    if (state.getCollisionShape(level, pos).isEmpty()) {
      return false;
    }
    boolean hit = false;
    for (AABB part : state.getShape(level, pos).toAabbs()) {
      AABB placed = part.move(pos);
      if (placed.contains(eye)) {
        return false;
      }
      hit |= placed.intersects(box);
    }
    return hit;
  }
}
