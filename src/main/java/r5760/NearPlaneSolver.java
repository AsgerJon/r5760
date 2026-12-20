package r5760;

import java.util.function.DoublePredicate;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * Finds the largest near distance that keeps the near plane out of blocks.
 *
 * <p>The hitbox gives the value that is right wherever it is free of
 * blocks. Blocks that are inside it, or in the way of the bobbing eye,
 * lower that value.
 */
public final class NearPlaneSolver {
  public static final float VANILLA_NEAR = 0.05F;

  /** Part of the hitbox that is used. */
  static final double MARGIN = 0.995;

  /**
   * Bobbing can carry the rendered eye into a block, where no near distance
   * helps. It may take the near distance down to this part of the value
   * without bobbing. After that, the bobbing is reduced instead.
   */
  static final double BOB_FLOOR = 0.25;

  /** Closer than this the eye counts as touching the block. */
  static final double LEAST = 1.0E-7;

  private static final int STEPS = 32;

  private NearPlaneSolver() {
  }

  /**
   * Returns the near plane for one frame.
   *
   * @param hitbox distance from the eye to the sides of the hitbox, or null
   *     if there is no hitbox around the eye
   * @param view the view of this frame
   * @param free tells whether a box around the eye is free of blocks
   */
  public static NearPlane solve(
    final @Nullable EyeClearance hitbox,
    final View view,
    final Predicate<Reach> free
  ) {
    double limit = VANILLA_NEAR;
    if (hitbox != null) {
      Reach unit = view.still(1.0);
      limit = Math.min(limit, MARGIN * Math.min(
        hitbox.horizontal() / unit.horizontal(),
        hitbox.vertical() / unit.vertical()
      ));
    }
    if (free.test(view.bobbing(limit, 1.0))) {
      return new NearPlane((float) limit, 1.0F);
    }
    double still = largest(limit, near -> free.test(view.still(near)));
    double least = Math.max(LEAST, still * BOB_FLOOR);
    double near =
      largest(limit, value -> free.test(view.bobbing(value, 1.0)));
    if (near >= least) {
      return new NearPlane((float) near, 1.0F);
    }
    double keep =
      largest(1.0, value -> free.test(view.bobbing(least, value)));
    return new NearPlane((float) least, (float) keep);
  }

  /** Returns the largest good value up to a limit, or 0. */
  public static double largest(
    final double limit, final DoublePredicate good
  ) {
    if (good.test(limit)) {
      return limit;
    }
    double low = 0.0;
    double high = limit;
    for (int i = 0; i < STEPS; i++) {
      double middle = (low + high) / 2.0;
      if (good.test(middle)) {
        low = middle;
      } else {
        high = middle;
      }
    }
    return low;
  }
}
