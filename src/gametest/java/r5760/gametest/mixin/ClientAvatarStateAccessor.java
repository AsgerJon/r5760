package r5760.gametest.mixin;

import net.minecraft.client.entity.ClientAvatarState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sets the phase and the strength of the view bobbing. */
@Mixin(ClientAvatarState.class)
public interface ClientAvatarStateAccessor {
  @Accessor("bob")
  void r5760$setBob(float value);

  @Accessor("bobO")
  void r5760$setOldBob(float value);

  @Accessor("walkDist")
  void r5760$setWalk(float value);

  @Accessor("walkDistO")
  void r5760$setOldWalk(float value);
}
