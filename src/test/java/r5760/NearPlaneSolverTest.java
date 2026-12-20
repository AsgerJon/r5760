package r5760;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Random;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

class NearPlaneSolverTest {
  private static final EyeClearance STANDING = new EyeClearance(0.3, 0.18);
  private static final EyeClearance SNEAKING = new EyeClearance(0.3, 0.23);
  private static final EyeClearance CRAWLING = new EyeClearance(0.3, 0.2);
  private static final EyeClearance[] POSES = {
    STANDING, SNEAKING, CRAWLING,
    new EyeClearance(0.15, 0.09), new EyeClearance(0.9, 0.54),
  };
  private static final double WIDE = 5760.0 / 1080.0;
  private static final double[] ASPECTS = {
    0.5, 4.0 / 3.0, 16.0 / 9.0, 64.0 / 27.0, 32.0 / 9.0, WIDE, 10.0,
  };
  private static final double[] FOVS = {30, 70, 90, 110, 126.5, 135, 165};

  @Test
  void vanillaFailsOnTheReportedSetup() {
    AABB bounds = worstBounds(0.05F, WIDE, 110.0, 8192.0F);
    assertTrue(horizontal(bounds) > 0.3, bounds.toString());
  }

  @Test
  void ordinaryWindowsKeepTheVanillaValue() {
    for (EyeClearance pose : new EyeClearance[] {
      STANDING, SNEAKING, CRAWLING,
    }) {
      for (double aspect : new double[] {4.0 / 3.0, 1.6, 16.0 / 9.0}) {
        for (int fov = 30; fov <= 110; fov++) {
          assertEquals(0.05F, still(pose, aspect, fov));
          assertEquals(0.05F, still(pose.cube(), aspect, fov));
        }
      }
    }
  }

  @Test
  void viewBlockingBoundsStayInsideTheBox() {
    for (EyeClearance pose : POSES) {
      for (double aspect : ASPECTS) {
        for (double fov : FOVS) {
          float near = still(pose, aspect, fov);
          for (float far : new float[] {128.0F, 2048.0F, 8192.0F}) {
            AABB bounds = worstBounds(near, aspect, fov, far);
            String at = pose + " " + aspect + " " + fov + " " + bounds;
            assertTrue(horizontal(bounds) < pose.horizontal(), at);
            assertTrue(vertical(bounds) < pose.vertical(), at);
          }
        }
      }
    }
  }

  @Test
  void valueIsNotSmallerThanNeeded() {
    for (EyeClearance pose : POSES) {
      for (double aspect : ASPECTS) {
        for (double fov : FOVS) {
          float near = still(pose, aspect, fov);
          if (near < 0.05F) {
            AABB b = worstBounds(near * 1.01F, aspect, fov, 2048.0F);
            assertTrue(
              horizontal(b) > pose.horizontal()
                || vertical(b) > pose.vertical(),
              pose + " " + aspect + " " + fov
            );
          }
        }
      }
    }
  }

  /** The hitbox touches blocks on all sides here. */
  @Test
  void renderedNearPlaneStaysOutOfTouchingBlocks() {
    Random random = new Random(5760);
    for (int i = 0; i < 200_000; i++) {
      EyeClearance pose = POSES[i % POSES.length];
      double aspect = ASPECTS[random.nextInt(ASPECTS.length)];
      double fov = 30.0 + random.nextDouble() * 135.0;
      float wobble = random.nextInt(3) == 0 ? random.nextFloat() : 0.0F;
      float angle = random.nextFloat() * 360.0F;
      float walk = random.nextFloat() * 10.0F;
      float strength = random.nextFloat() * 0.1F;
      float hurt = random.nextInt(3) == 0 ? random.nextFloat() : 0.0F;
      float hurtDir = random.nextFloat() * 360.0F;
      DoubleFunction<Matrix4f> effects = keep -> {
        Matrix4f matrix =
          bob(walk, (float) (strength * keep), hurt, hurtDir);
        ViewEffects.spin(matrix, wobble, angle);
        return matrix;
      };
      NearPlane plane = NearPlaneSolver.solve(
        pose,
        new View(
          aspect, fov, fov, ViewEffects.squeeze(wobble),
          keep -> effects.apply(keep).invert(), false
        ),
        walls(pose)
      );
      assertTrue(plane.distance() > 0.0F);
      Matrix4f matrix = new Matrix4f()
        .perspective(
          (float) Math.toRadians(fov), (float) aspect, plane.distance(),
          2048.0F, false
        )
        .mul(effects.apply(plane.bobbing()));
      AABB bounds = new Frustum(
        view(random.nextFloat() * 360.0F, random.nextFloat() * 180.0F - 90),
        matrix
      ).getNearPlaneBounds();
      String at = pose + " " + aspect + " " + fov + " " + plane + bounds;
      assertTrue(horizontal(bounds) < pose.horizontal(), at);
      assertTrue(vertical(bounds) < pose.vertical(), at);
    }
  }

  @Test
  void bobbingChangesNothingInTheOpen() {
    View view = new View(
      WIDE, 110.0, 110.0, 0.0,
      keep -> bob(0.0F, (float) (0.1 * keep), 0.0F, 0.0F).invert(), false
    );
    NearPlane plane = NearPlaneSolver.solve(STANDING, view, box -> true);
    assertEquals(still(STANDING, WIDE, 110.0), plane.distance());
    assertEquals(1.0F, plane.bobbing());
  }

  @Test
  void frustumIsExactDownToTheLeastValue() {
    for (double near = 0.05; near > 0.9E-7; near /= 3.0) {
      Reach reach = plain(WIDE, 110.0).still(near);
      AABB bounds = worstBounds((float) near, WIDE, 110.0, 8192.0F);
      assertEquals(1.0, horizontal(bounds) / reach.horizontal(), 1.0E-3);
      assertEquals(1.0, vertical(bounds) / reach.vertical(), 1.0E-3);
    }
  }

  private static View plain(final double aspect, final double fov) {
    return new View(
      aspect, fov, fov, 0.0, keep -> new Matrix4f(), false
    );
  }

  private static Predicate<Reach> walls(final EyeClearance pose) {
    return reach -> reach.horizontal() * 1.002 < pose.horizontal()
      && reach.vertical() * 1.002 < pose.vertical();
  }

  private static float still(
    final EyeClearance pose, final double aspect, final double fov
  ) {
    return NearPlaneSolver.solve(
      pose, plain(aspect, fov), walls(pose)
    ).distance();
  }

  /** Largest bounds the game computes over a grid of orientations. */
  private static AABB worstBounds(
    final float near, final double aspect, final double fov, final float far
  ) {
    AABB worst = new AABB(0, 0, 0, 0, 0, 0);
    for (int yaw = 0; yaw < 360; yaw += 2) {
      for (int pitch = -90; pitch <= 90; pitch += 2) {
        Matrix4f projection = new Matrix4f().perspective(
          (float) Math.toRadians(fov), (float) aspect, near, far, false
        );
        worst = worst.minmax(
          new Frustum(view(yaw, pitch), projection).getNearPlaneBounds()
        );
      }
    }
    return worst;
  }

  /** The view matrix of Camera.setRotation. */
  private static Matrix4f view(final float yaw, final float pitch) {
    return new Matrix4f().rotation(
      new Quaternionf().rotationYXZ(
        (float) (Math.PI - Math.toRadians(yaw)),
        (float) -Math.toRadians(pitch),
        0.0F
      ).conjugate()
    );
  }

  /** The matrix of GameRenderer.bobHurt followed by bobView. */
  private static Matrix4f bob(
    final float walk, final float bob, final float hurt, final float hurtDir
  ) {
    PoseStack stack = new PoseStack();
    stack.rotateDegrees(Axis.YP, -hurtDir);
    stack.rotateDegrees(Axis.ZP, -hurt * 14.0F);
    stack.rotateDegrees(Axis.YP, hurtDir);
    float sin = (float) Math.sin(walk * Math.PI);
    float cos = (float) Math.cos(walk * Math.PI);
    float late = (float) Math.cos(walk * Math.PI - 0.2);
    stack.translate(sin * bob * 0.5F, -Math.abs(cos * bob), 0.0F);
    stack.rotateDegrees(Axis.ZP, sin * bob * 3.0F);
    stack.rotateDegrees(Axis.XP, Math.abs(late * bob) * 5.0F);
    return new Matrix4f(stack.last().pose());
  }

  private static double horizontal(final AABB box) {
    return Math.max(
      Math.max(box.maxX, -box.minX), Math.max(box.maxZ, -box.minZ)
    );
  }

  private static double vertical(final AABB box) {
    return Math.max(box.maxY, -box.minY);
  }
}
