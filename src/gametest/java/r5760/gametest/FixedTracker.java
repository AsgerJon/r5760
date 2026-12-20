package r5760.gametest;

import net.minecraft.client.DeltaTracker;

/** A frame at a chosen moment between two ticks. */
record FixedTracker(float partialTick) implements DeltaTracker {
  @Override
  public float getGameTimeDeltaTicks() {
    return this.partialTick;
  }

  @Override
  public float getGameTimeDeltaPartialTick(final boolean ignoreFrozen) {
    return this.partialTick;
  }

  @Override
  public float getRealtimeDeltaTicks() {
    return this.partialTick;
  }
}
