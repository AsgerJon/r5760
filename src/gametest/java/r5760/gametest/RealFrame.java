package r5760.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4f;
import r5760.mixin.CameraAccessor;

/** Checks frames the game rendered by itself. */
public final class RealFrame {
  /** The projection the last world was rendered with. */
  public static final Matrix4f PROJECTION = new Matrix4f();

  int frames;
  int blind;
  float smallest = Float.MAX_VALUE;

  /** Compares the last frame with the blocks around its camera. */
  void check(final ClientGameTestContext context, final String at) {
    String failure = context.computeOnClient(mc -> {
      LevelRenderState level =
        mc.gameRenderer.gameRenderState().levelRenderState;
      CameraRenderState camera = level.cameraRenderState;
      float near = ((CameraAccessor) mc.gameRenderer.mainCamera())
        .r5760$projection().zNear();
      boolean inside = Truth.blind(mc.level, camera.pos);
      boolean overlay = level.playerRenderState.blockOverlay != null;
      this.frames++;
      this.blind += inside ? 1 : 0;
      this.smallest = Math.min(this.smallest, near);
      String where = " at " + camera.pos + " near " + near;
      if (overlay != inside) {
        return "overlay " + overlay + " inside " + inside + where;
      }
      Matrix4f matrix =
        new Matrix4f(PROJECTION).mul(camera.viewRotationMatrix);
      if (!inside && Truth.clipped(mc.level, camera.pos, matrix)) {
        return "clipped" + where;
      }
      return "";
    });
    if (!failure.isEmpty()) {
      throw new AssertionError(at + ": " + failure);
    }
  }

  @Override
  public String toString() {
    return this.frames + " real frames, " + this.blind
      + " inside a block, smallest near " + this.smallest;
  }
}
