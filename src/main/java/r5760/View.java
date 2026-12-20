package r5760;

import java.util.function.DoubleFunction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * Everything but the near distance that decides where the near plane is.
 *
 * <p>With t = tan(fov / 2), the corners of a near plane at distance n are
 * n * (+-aspect * t, +-t, -1) in view space. The camera never rolls, so
 * over every yaw and pitch a corner (x, y, z) reaches sqrt(x*x + y*y + z*z)
 * along a horizontal axis and sqrt(y*y + z*z) along the vertical one. A
 * Reach holds in every orientation and does not change when the player
 * looks around.
 *
 * @param aspect width of the window divided by its height
 * @param cullFov vertical FOV of the culling frustum, in degrees
 * @param renderFov vertical FOV of the projection, in degrees
 * @param squeeze see ViewEffects.squeeze
 * @param inverse from the part of the bobbing that is kept, see
 *     ViewEffects.inverse
 * @param cube whether the reach counts in all directions alike
 */
public record View(
  double aspect,
  double cullFov,
  double renderFov,
  double squeeze,
  DoubleFunction<Matrix4f> inverse,
  boolean cube
) {

  /**
   * Returns the view for the third-person collision.
   *
   * <p>Its probes start at the corners of a cube that is as large as the
   * reach. One that starts inside a block pulls the camera all the way in.
   */
  public View probe() {
    return new View(
      this.aspect, this.cullFov, this.cullFov, 0.0,
      keep -> new Matrix4f(), true
    );
  }

  /** Returns the reach of the culling frustum's near plane. */
  public Reach still(final double near) {
    double t = tanHalf(this.cullFov);
    double side = this.aspect * t;
    Reach reach = new Reach(
      near * Math.sqrt(1.0 + t * t + side * side),
      near * (Math.sqrt(1.0 + t * t) + this.squeeze * side)
    );
    return this.cube ? reach.cube() : reach;
  }

  /** Returns the reach of both near planes and of the rendered eye. */
  public Reach bobbing(final double near, final double keep) {
    Reach reach = this.still(near);
    for (Vector3f point : this.rendered(near, keep)) {
      double upright = Math.hypot(point.y, point.z);
      reach = reach.or(
        new Reach(Math.hypot(point.x, upright), upright)
      );
    }
    return this.cube ? reach.cube() : reach;
  }

  /**
   * Returns a box with everything from the eye to both near planes, in one
   * orientation.
   */
  public AABB bounds(
    final double near,
    final double keep,
    final Quaternionfc rotation,
    final Vec3 eye
  ) {
    double side = this.aspect * tanHalf(this.cullFov);
    return bounds(corners(near, this.cullFov), rotation, eye)
      .inflate(near * this.squeeze * side)
      .minmax(bounds(this.rendered(near, keep), rotation, eye));
  }

  private Vector3f[] rendered(final double near, final double keep) {
    Matrix4f matrix = this.inverse.apply(keep);
    Vector3f[] corners = corners(near, this.renderFov);
    Vector3f[] points = new Vector3f[corners.length + 1];
    for (int i = 0; i < corners.length; i++) {
      points[i] = matrix.transformPosition(corners[i]);
    }
    points[corners.length] = matrix.transformPosition(new Vector3f());
    return points;
  }

  private Vector3f[] corners(final double near, final double fov) {
    Vector3f[] corners = new Vector3f[4];
    double up = near * tanHalf(fov);
    double side = up * this.aspect;
    for (int i = 0; i < corners.length; i++) {
      corners[i] = new Vector3f(
        (float) ((i & 1) == 0 ? side : -side),
        (float) ((i & 2) == 0 ? up : -up),
        (float) -near
      );
    }
    return corners;
  }

  private static AABB bounds(
    final Vector3f[] points, final Quaternionfc rotation, final Vec3 eye
  ) {
    AABB.Builder builder = new AABB.Builder();
    for (Vector3f point : points) {
      builder.include(rotation.transform(point));
    }
    return builder.build().move(eye.x, eye.y, eye.z);
  }

  private static double tanHalf(final double degrees) {
    return Math.tan(Math.toRadians(degrees) / 2.0);
  }
}
