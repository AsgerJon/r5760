package r5760;

/**
 * Half the size of a box around the eye that holds the near plane.
 *
 * @param horizontal how far the box goes along x and z
 * @param vertical how far the box goes along y
 */
public record Reach(double horizontal, double vertical) {

  /** Returns the smallest box that holds this one and the other. */
  public Reach or(final Reach other) {
    return new Reach(
      Math.max(this.horizontal, other.horizontal),
      Math.max(this.vertical, other.vertical)
    );
  }

  /** Returns the cube that holds this box. */
  public Reach cube() {
    double side = Math.max(this.horizontal, this.vertical);
    return new Reach(side, side);
  }
}
