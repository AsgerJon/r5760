package r5760.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.Projection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives access to the projection that holds the near distance. */
@Mixin(Camera.class)
public interface CameraAccessor {
  @Accessor("projection")
  Projection r5760$projection();
}
