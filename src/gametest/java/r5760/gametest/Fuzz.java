package r5760.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import r5760.gametest.mixin.CameraFovAccessor;
import r5760.gametest.mixin.LevelExtractorAccessor;

/**
 * Puts the camera at random places in a room full of random blocks.
 *
 * <p>The player moves up to 1.5 blocks per tick straight through the
 * blocks, the eye height lags, and most eyes are very close to a block
 * face. That covers riding, cutting corners and starting to sneak.
 */
final class Fuzz {
  private static final float[] MODIFIERS = {0.1F, 1.0F, 1.15F, 1.5F};

  private final Minecraft minecraft;
  private final LocalPlayer player;
  private final Camera camera;
  private final Sweep sweep;
  private final Random random;

  int frames;
  int blind;
  int falseOverlays;
  int missed;
  int missedByUsOnly;
  int vanillaFalse;
  int clipped;
  int touching;
  float smallest = Float.MAX_VALUE;
  private Vec3 aim = Vec3.ZERO;
  final List<String> failures = new ArrayList<>();

  Fuzz(final Minecraft minecraft, final long seed) {
    this.minecraft = minecraft;
    this.player = minecraft.player;
    this.camera = minecraft.gameRenderer.mainCamera();
    this.sweep = new Sweep(minecraft);
    this.random = new Random(seed);
  }

  Fuzz run(final int count) {
    Vec3 start = this.player.position();
    for (int i = 0; i < count; i++) {
      this.frame();
    }
    this.player.hurtTime = 0;
    this.sweep.setBob(0.0F, 0.0F);
    this.sweep.setFovModifier(1.0F);
    float eye = this.player.getEyeHeight();
    this.setEyeHeight(eye, eye);
    this.minecraft.options.setCameraType(CameraType.FIRST_PERSON);
    this.player.setPos(start);
    this.sweep.look(0.0F, 0.0F);
    this.camera.update(this.minecraft.getDeltaTracker());
    return this;
  }

  private void frame() {
    this.minecraft.options.fov().set(30 + this.random.nextInt(81));
    this.sweep.setFovModifier(
      MODIFIERS[this.random.nextInt(MODIFIERS.length)]
    );
    int type = this.random.nextInt(5);
    this.minecraft.options.setCameraType(
      type == 0 ? CameraType.THIRD_PERSON_BACK
        : type == 1 ? CameraType.THIRD_PERSON_FRONT
        : CameraType.FIRST_PERSON
    );
    this.sweep.setBob(
      this.random.nextBoolean() ? this.random.nextFloat() * 0.1F : 0.0F,
      this.random.nextFloat() * 10.0F
    );
    this.player.hurtDuration = 10;
    this.player.hurtTime =
      this.random.nextInt(5) == 0 ? 1 + this.random.nextInt(9) : 0;
    DeltaTracker tracker = new FixedTracker(this.random.nextFloat());
    this.place(tracker.getGameTimeDeltaPartialTick(true));
    this.camera.update(tracker);
    this.judge(tracker);
  }

  /** Moves the player so that the eye is at a chosen place. */
  private void place(final float partialTick) {
    float now = this.player.getEyeHeight();
    float before = now;
    if (this.random.nextBoolean()) {
      before = 0.3F + this.random.nextFloat() * 1.4F;
      now = 0.3F + this.random.nextFloat() * 1.4F;
    }
    this.setEyeHeight(before, now);
    double[] eye = {
      -4.9 + this.random.nextDouble() * 10.8,
      100.1 + this.random.nextDouble() * 4.8,
      -4.9 + this.random.nextDouble() * 10.8,
    };
    if (this.random.nextInt(5) > 1) {
      int axis = this.random.nextInt(3);
      double gap = Math.pow(10.0, -4.0 * this.random.nextDouble());
      eye[axis] = Math.rint(eye[axis] * 2.0) / 2.0
        + (this.random.nextBoolean() ? gap : -gap);
    }
    this.aim = new Vec3(eye[0], eye[1], eye[2]);
    boolean square = this.random.nextInt(3) == 0;
    this.sweep.look(
      square ? this.random.nextInt(8) * 45.0F
        : this.random.nextFloat() * 360.0F,
      square ? this.random.nextInt(5) * 45.0F - 90.0F
        : this.random.nextFloat() * 180.0F - 90.0F
    );
    double stepX = this.random.nextDouble() * 2.0 - 1.0;
    double stepY = this.random.nextDouble() - 0.5;
    double stepZ = this.random.nextDouble() * 2.0 - 1.0;
    double height = before + (now - before) * partialTick;
    double left = 1.0 - partialTick;
    this.player.setPos(
      eye[0] + stepX * left,
      eye[1] - height + stepY * left,
      eye[2] + stepZ * left
    );
    this.player.xo = this.player.getX() - stepX;
    this.player.yo = this.player.getY() - stepY;
    this.player.zo = this.player.getZ() - stepZ;
  }

  private void judge(final DeltaTracker tracker) {
    Vec3 eye = this.camera.position();
    boolean inside = Truth.blind(this.player.level(), eye);
    boolean overlay = LevelExtractorAccessor.r5760$test(
      this.player, this.camera.getCullFrustum()
    ) != null;
    boolean vanilla = LevelExtractorAccessor.r5760$test(
      this.player, this.sweep.vanilla()
    ) != null;
    this.frames++;
    this.blind += inside ? 1 : 0;
    this.vanillaFalse += vanilla && !inside ? 1 : 0;
    this.smallest = Math.min(this.smallest, this.sweep.near());
    this.touching += this.sweep.near() < 1.0E-6F ? 1 : 0;
    if (overlay && !inside) {
      this.falseOverlays++;
      this.fail("false overlay", eye);
    }
    if (inside && !overlay) {
      // Only just inside and looking out: the near plane is in the open.
      this.missed++;
      if (this.vanillaHitsTheSameBlock(eye)) {
        this.missedByUsOnly++;
        this.fail("missing overlay in " + this.player.level()
          .getBlockState(BlockPos.containing(eye)), eye);
      }
    }
    String block = inside ? "" : Truth.clippedBlock(
      this.player.level(), eye,
      Truth.matrix(this.minecraft, this.camera, tracker)
    );
    if (!block.isEmpty()) {
      this.clipped++;
      this.fail("clipped " + block, eye);
    }
  }

  /** Whether 0.05 would have shown the overlay for the eye's own block. */
  private boolean vanillaHitsTheSameBlock(final Vec3 eye) {
    AABB near = this.camera.getCullFrustum().getNearPlaneBounds();
    double up = Camera.PROJECTION_Z_NEAR / this.sweep.near();
    AABB larger = new AABB(
      near.minX * up, near.minY * up, near.minZ * up,
      near.maxX * up, near.maxY * up, near.maxZ * up
    ).move(eye.x, eye.y, eye.z);
    BlockPos pos = BlockPos.containing(eye);
    Level level = this.player.level();
    // A stair has two parts. Only the one around the eye counts.
    AABB part = level.getBlockState(pos).getShape(level, pos).toAabbs()
      .stream().map(box -> box.move(pos)).filter(box -> box.contains(eye))
      .findFirst().orElse(new AABB(pos));
    return part.intersects(larger)
      && level.getBlockState(pos).isViewBlocking(level, pos, larger);
  }

  private void fail(final String what, final Vec3 eye) {
    if (this.failures.size() < 15) {
      this.failures.add(what + " frame " + this.frames + " "
        + this.minecraft.options.getCameraType() + " eye " + eye + " yaw "
        + this.camera.yRot() + " pitch " + this.camera.xRot() + " fov "
        + this.camera.getFov() + " near " + this.sweep.near() + " hurt "
        + this.player.hurtTime + " distance "
        + eye.distanceTo(this.aim));
    }
  }

  private void setEyeHeight(final float before, final float now) {
    CameraFovAccessor access = (CameraFovAccessor) this.camera;
    access.r5760$setOldEyeHeight(before);
    access.r5760$setEyeHeight(now);
  }

  @Override
  public String toString() {
    return this.frames + " frames, " + this.blind + " inside a block, "
      + "false overlays " + this.falseOverlays + " (vanilla "
      + this.vanillaFalse + "), missing " + this.missed
      + " (vanilla shows " + this.missedByUsOnly + "), clipped "
      + this.clipped + ", smallest near " + this.smallest + " (below 1e-6: "
      + this.touching + ")";
  }
}
