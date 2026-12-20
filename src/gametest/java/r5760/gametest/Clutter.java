package r5760.gametest;

import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Fills a third of the room with blocks of many shapes. */
final class Clutter {
  private static final String[] NAMES = {
    "stone", "glass", "oak_slab", "oak_stairs", "oak_fence",
    "cobblestone_wall", "soul_sand", "mud", "honey_block", "oak_leaves",
    "snow", "iron_bars", "enchanting_table", "farmland", "oak_trapdoor",
    "short_grass", "barrier",
  };

  private Clutter() {
  }

  static void fill(final ServerLevel level, final long seed) {
    Random random = new Random(seed);
    for (BlockPos pos : BlockPos.betweenClosed(-5, 100, -5, 5, 104, 5)) {
      boolean player = pos.getX() == 0 && pos.getZ() == 0
        && pos.getY() < 102;
      if (player || random.nextInt(3) > 0) {
        continue;
      }
      Block block = BuiltInRegistries.BLOCK.getValue(
        Identifier.withDefaultNamespace(NAMES[random.nextInt(NAMES.length)])
      );
      List<BlockState> states = block.getStateDefinition()
        .getPossibleStates().stream()
        .filter(state -> state.getFluidState().isEmpty()).toList();
      level.setBlock(
        pos, states.get(random.nextInt(states.size())),
        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
      );
    }
  }
}
