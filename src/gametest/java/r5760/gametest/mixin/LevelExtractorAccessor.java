package r5760.gametest.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Runs the unmodified view-blocking test of the game. */
@Mixin(LevelExtractor.class)
public interface LevelExtractorAccessor {
  @Invoker("getViewBlockingState")
  static @Nullable BlockState r5760$test(
    final LocalPlayer player, final Frustum frustum
  ) {
    throw new AssertionError();
  }
}
