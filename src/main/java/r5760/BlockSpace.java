package r5760;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The blocks around an eye.
 *
 * <p>A block is in the way if the game's own view-blocking test says so, or
 * if it is solid and its outline is hit. Plants and other blocks the eye can
 * walk through do not count.
 */
public final class BlockSpace {
  /** A near plane that touches a block already counts as inside it. */
  private static final double SHELL = 1.002;

  private final Level level;
  private final CollisionContext context;
  private final Vec3 eye;
  private final boolean blind;

  public BlockSpace(final Level level, final Entity entity, final Vec3 eye) {
    this.level = level;
    this.context = CollisionContext.of(entity);
    this.eye = eye;
    BlockPos pos = BlockPos.containing(eye);
    BlockState state = level.getBlockState(pos);
    this.blind = state.getRenderShape() != RenderShape.INVISIBLE
      && state.isViewBlocking(level, pos, new AABB(eye, eye));
  }

  /** Whether the eye itself is inside a block that blocks the view. */
  public boolean blind() {
    return this.blind;
  }

  /**
   * Whether a box around the eye is free. An eye inside a block has nothing
   * left to keep clear of, so every box counts as free then.
   */
  public boolean free(final Reach reach) {
    double side = reach.horizontal() * SHELL;
    double up = reach.vertical() * SHELL;
    return this.free(new AABB(
      this.eye.x - side, this.eye.y - up, this.eye.z - side,
      this.eye.x + side, this.eye.y + up, this.eye.z + side
    ));
  }

  /** Whether a box in the world is free. */
  public boolean free(final AABB box) {
    if (this.blind) {
      return true;
    }
    for (BlockPos pos : BlockPos.betweenClosed(
      BlockPos.containing(box.getMinPosition()),
      BlockPos.containing(box.getMaxPosition())
    )) {
      BlockState state = this.level.getBlockState(pos);
      if (!state.isAir() && this.hits(state, pos, box)) {
        return false;
      }
    }
    return true;
  }

  private boolean hits(
    final BlockState state, final BlockPos pos, final AABB box
  ) {
    boolean visible = state.getRenderShape() != RenderShape.INVISIBLE;
    if (visible && state.isViewBlocking(this.level, pos, box)) {
      return true;
    }
    if (!visible && !state.hasBlockEntity()
      || state.getCollisionShape(this.level, pos, this.context).isEmpty()) {
      return false;
    }
    VoxelShape outline = state.getShape(this.level, pos, this.context);
    boolean hit = false;
    for (AABB part : outline.toAabbs()) {
      AABB placed = part.move(pos);
      if (placed.contains(this.eye)) {
        return false;
      }
      hit |= placed.intersects(box);
    }
    return hit;
  }
}
