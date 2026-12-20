# r5760 v1.0.1-dev0 (development build)
Fabric mod that stops the suffocation overlay from covering the screen near walls at ultrawide and triple-screen aspect ratios in Minecraft 26.4

A client-only Fabric mod for Minecraft Java 26.4 and 26.4.1. It stops the
suffocation overlay from covering the screen next to walls on very wide
windows, by placing the near plane so that it stays inside the player's
hitbox. It needs no other mod.

## Build

Gradle has to run on Java 25:

    JAVA_HOME=/usr/lib/jvm/java-25-openjdk ./gradlew build

The mod is `build/libs/r5760-<version>.jar`. `CONTRIBUTING.md` describes how
a version is released.

## How it works

`Camera` uses the constant 0.05 twice: for the projection and for the
culling frustum. The mod computes one value per frame, puts it in the
projection, and makes the culling frustum read it from there. The
view-blocking test reads the culling frustum, and the third-person
collision and the fog test read the projection.

### The hitbox gives the value

With `t = tan(fov / 2)`, `h` the distance from the eye to the sides of
the hitbox and `v` the distance to its top or bottom, the value is the
smallest of

    0.05
    h / sqrt(1 + t*t + (aspect*t)*(aspect*t))
    v / sqrt(1 + t*t)

- `v` is 0.18 for a standing player, 0.23 sneaking and 0.20 crawling. The
  camera never rolls, so the width of the window does not count there.
- The FOV is the larger of this frame's and the slider's, because the
  culling frustum uses that one.
- In third person `h` and `v` are both the smaller of the two, because
  the collision probes start at the corners of a cube.
- 0.5 % is kept free, for rounding.

### Blocks can lower it

The hitbox is not always free of blocks. A rider's does not collide, the
camera cuts corners between two ticks, and it lags when the player starts
to sneak. View bobbing also moves the rendered eye by up to 0.1 blocks, and
the hurt tilt and nausea turn it.

So the mod looks at the blocks within reach of the near plane, around the
place where the eye really is. If one is in the way, the value is lowered
until the near plane is clear of it. If bobbing would carry the eye itself
into a block, the bobbing of that frame is reduced. If an edge is between
the probes of the third-person collision, the camera moves closer.

With nothing in reach, the value is the one from the hitbox, and bobbing is
untouched.

### What it does not change

- The view-blocking test belongs to the game. It treats soul sand and mud
  as full cubes, so a player at the smallest scale still gets the overlay
  when standing on them.
- Plants, vines and other blocks the player can walk through are ignored,
  and can be cut off at the edges of the screen.

## Tests

`./gradlew build` checks the geometry against the game's own `Frustum`.

`./gradlew runClientGameTest` starts the real client, pushes the player
against walls, corners, floor and ceiling, and looks in all directions.

- `-Pbackend=vulkan` or `-Pbackend=opengl` chooses the backend.
- `-Psodium` adds Sodium.
- `-Pwindows=5760x1080` limits the window sizes.
- `-Pminecraft_version=26.4.1` chooses the game version.
- `-Pstages=riding,fuzz` runs only some of the checks. `cost` measures the
  time a camera update takes, and only runs when it is asked for.
