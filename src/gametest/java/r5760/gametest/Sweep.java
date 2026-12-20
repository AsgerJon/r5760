package r5760.gametest;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import r5760.ViewEffects;
import r5760.gametest.mixin.CameraFovAccessor;
import r5760.gametest.mixin.ClientAvatarStateAccessor;
import r5760.gametest.mixin.LevelExtractorAccessor;
import r5760.mixin.CameraAccessor;

/**
 * Looks in every direction from places that touch the sides of the room.
 *
 * <p>Runs inside one client task, so no tick moves the player meanwhile.
 */
final class Sweep {
  /** Inside of the room: the hitbox is pushed against these planes. */
  static final AABB ROOM = new AABB(-5, 100, -5, 6, 105, 6);

  static final int[][] SIDES = {
    {1, -1, 0}, {1, -1, 1}, {-1, 1, -1}, {0, 1, 0}, {1, 1, 1},
  };
  static final int[][] OPEN = {{0, 0, 0}};
  private static final double GAP = 1.0E-7;
  private static final int STEP = 5;

  private final Minecraft minecraft;
  private final LocalPlayer player;
  private final Camera camera;
  private final DeltaTracker tracker;

  int frames;
  int overlays;
  int vanillaOverlays;
  int clipped;
  int mismatched;
  float smallest = Float.MAX_VALUE;
  float largest;
  String firstFailure = "";

  Sweep(final Minecraft minecraft) {
    this.minecraft = minecraft;
    this.player = minecraft.player;
    this.camera = minecraft.gameRenderer.mainCamera();
    this.tracker = minecraft.getDeltaTracker();
  }

  /** Tests every place and direction with one FOV factor. */
  Sweep run(
    final float fovModifier, final float bob, final int[][] sides
  ) {
    Vec3 start = this.player.position();
    float yaw = this.player.getYRot();
    float pitch = this.player.getXRot();
    setFovModifier(fovModifier);
    int phase = 0;
    for (int[] side : sides) {
      push(side);
      for (int y = 0; y < 360; y += STEP) {
        for (int x = -90; x <= 90; x += STEP) {
          setBob(bob, phase++ * 0.037F);
          look(y, x);
          frame(side, bob == 0.0F);
        }
      }
    }
    setBob(0.0F, 0.0F);
    setFovModifier(1.0F);
    this.player.setPos(start);
    look(yaw, pitch);
    this.camera.update(this.tracker);
    return this;
  }

  /** Moves the hitbox so that it touches the chosen sides of the room. */
  void push(final int[] side) {
    Vec3 middle = ROOM.getCenter();
    this.player.setPos(middle.x, middle.y, middle.z);
    AABB box = this.player.getBoundingBox();
    this.player.setPos(
      middle.x + gap(side[0], box.minX, box.maxX, ROOM.minX, ROOM.maxX),
      middle.y + gap(side[1], box.minY, box.maxY, ROOM.minY, ROOM.maxY),
      middle.z + gap(side[2], box.minZ, box.maxZ, ROOM.minZ, ROOM.maxZ)
    );
    this.player.setOldPosAndRot();
  }

  void look(final float yaw, final float pitch) {
    this.player.setYRot(yaw);
    this.player.setXRot(pitch);
    this.player.setYHeadRot(yaw);
    this.player.yHeadRotO = yaw;
    this.player.setOldPosAndRot();
  }

  float near() {
    return ((CameraAccessor) this.camera).r5760$projection().zNear();
  }

  private void frame(final int[] side, final boolean still) {
    this.camera.update(this.tracker);
    this.frames++;
    float near = near();
    this.smallest = Math.min(this.smallest, near);
    this.largest = Math.max(this.largest, near);
    Frustum cull = this.camera.getCullFrustum();
    if (LevelExtractorAccessor.r5760$test(this.player, cull) != null) {
      this.overlays++;
      fail("overlay", side, near);
    }
    if (LevelExtractorAccessor.r5760$test(this.player, vanilla()) != null) {
      this.vanillaOverlays++;
    }
    if (Math.abs(cullNear(cull) - near) > near * 1.0E-3F) {
      this.mismatched++;
      fail("cull near " + cullNear(cull), side, near);
    }
    Matrix4f matrix =
      Truth.matrix(this.minecraft, this.camera, this.tracker);
    if (Truth.clipped(
      this.player.level(), this.camera.position(), matrix
    )) {
      this.clipped++;
      fail("clipped", side, near);
    }
    if (still && this.minecraft.options.getCameraType().isFirstPerson()
      && !insideHitbox(matrix)) {
      this.clipped++;
      fail("outside the hitbox", side, near);
    }
  }

  /** The culling frustum this camera has without the mod. */
  Frustum vanilla() {
    double width = this.minecraft.getWindow().getWidth();
    double height = this.minecraft.getWindow().getHeight();
    float fov = Math.max(
      this.camera.getFov(), this.minecraft.options.fov().get()
    );
    Matrix4f projection = new Matrix4f().perspective(
      (float) Math.toRadians(fov), (float) (width / height),
      Camera.PROJECTION_Z_NEAR, 2048.0F, false
    );
    Frustum frustum = new Frustum(
      this.camera.getViewRotationMatrix(new Matrix4f()), projection
    );
    Vec3 at = this.camera.position();
    frustum.prepare(at.x, at.y, at.z);
    return frustum;
  }

  /** Distance from the eye to the near plane of a culling frustum. */
  private float cullNear(final Frustum frustum) {
    Vector4f[] points = frustum.getFrustumPoints();
    Vector3f middle = new Vector3f(
      points[0].x + points[2].x,
      points[0].y + points[2].y,
      points[0].z + points[2].z
    ).div(2.0F);
    Matrix4f matrix = new Matrix4f();
    if (FabricLoader.getInstance().isModLoaded("sodium")) {
      // Sodium puts the wobble of the last frame into this frustum.
      PlayerRenderState last = this.minecraft.gameRenderer
        .gameRenderState().levelRenderState.playerRenderState;
      float scale = this.minecraft.gameRenderer
        .gameRenderState().optionsRenderState.screenEffectScale;
      ViewEffects.spin(
        matrix,
        scale * scale * Math.max(
          last.portalEffectIntensity, last.nauseaEffectIntensity
        ),
        last.spinningEffectAngle
      );
    }
    matrix.mul(this.camera.getViewRotationMatrix(new Matrix4f()));
    return -matrix.transformPosition(middle).z;
  }

  /** Without bobbing the hitbox alone has to be enough. */
  private boolean insideHitbox(final Matrix4f matrix) {
    Matrix4f inverse = matrix.invert(new Matrix4f());
    AABB box = this.player.getBoundingBox();
    Vec3 eye = this.camera.position();
    for (int i = 0; i < 4; i++) {
      Vector3f corner = inverse.transformProject(new Vector3f(
        (i & 1) == 0 ? -1.0F : 1.0F, (i & 2) == 0 ? -1.0F : 1.0F, 1.0F
      ));
      if (!box.contains(eye.add(corner.x, corner.y, corner.z))) {
        return false;
      }
    }
    return true;
  }

  private void fail(final String what, final int[] side, final float near) {
    if (this.firstFailure.isEmpty()) {
      this.firstFailure = what + " at side " + side[0] + "," + side[1] + ","
        + side[2] + " yaw " + this.player.getYRot() + " pitch "
        + this.player.getXRot() + " fov " + this.camera.getFov() + " near "
        + near + " box " + this.player.getBoundingBox() + " camera "
        + this.camera.position();
    }
  }

  void setFovModifier(final float value) {
    CameraFovAccessor access = (CameraFovAccessor) this.camera;
    access.r5760$setFovModifier(value);
    access.r5760$setOldFovModifier(value);
  }

  void setBob(final float strength, final float walk) {
    ClientAvatarStateAccessor access =
      (ClientAvatarStateAccessor) this.player.avatarState();
    access.r5760$setBob(strength);
    access.r5760$setOldBob(strength);
    access.r5760$setWalk(walk);
    access.r5760$setOldWalk(walk);
  }

  private static double gap(
    final int side,
    final double min,
    final double max,
    final double roomMin,
    final double roomMax
  ) {
    return switch (side) {
      case 1 -> roomMax - GAP - max;
      case -1 -> roomMin + GAP - min;
      default -> 0.0;
    };
  }
}
