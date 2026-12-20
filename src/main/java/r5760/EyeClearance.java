package r5760;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Distance from an entity's eye to the sides of its bounding box.
 *
 * <p>Collision keeps blocks out of the box, so these are the distances at
 * which a block can be expected.
 *
 * @param horizontal distance to the nearest vertical side
 * @param vertical distance to the nearer of the top and the bottom
 */
public record EyeClearance(double horizontal, double vertical) {

  /**
   * Measures the bounding box the entity has right now.
   *
   * <p>A dying or sleeping entity has a tiny box that does not contain its
   * eye. The eye is then still where the standing box put it, so that box
   * is measured instead.
   *
   * @return the clearance, or null if no box contains the eye (a display
   *     entity used as camera, for example, has an empty box)
   */
  public static @Nullable EyeClearance of(final Entity entity) {
    AABB box = entity.getBoundingBox();
    double eyeY = entity.getY() + entity.getEyeHeight();
    EyeClearance actual = new EyeClearance(
      Math.min(
        Math.min(box.maxX - entity.getX(), entity.getX() - box.minX),
        Math.min(box.maxZ - entity.getZ(), entity.getZ() - box.minZ)
      ),
      Math.min(box.maxY - eyeY, eyeY - box.minY)
    );
    if (actual.containsEye()) {
      return actual;
    }
    if (entity instanceof LivingEntity living) {
      EyeClearance standing = of(living.getDimensions(Pose.STANDING));
      return standing.containsEye() ? standing : null;
    }
    return null;
  }

  /** Measures a box of the given dimensions. */
  public static EyeClearance of(final EntityDimensions dimensions) {
    double eye = dimensions.eyeHeight();
    return new EyeClearance(
      dimensions.width() / 2.0,
      Math.min(dimensions.height() - eye, eye)
    );
  }

  /** Returns the cube that fits inside this clearance. */
  public EyeClearance cube() {
    double side = Math.min(this.horizontal, this.vertical);
    return new EyeClearance(side, side);
  }

  private boolean containsEye() {
    return this.horizontal > 0.0 && this.vertical > 0.0;
  }
}
