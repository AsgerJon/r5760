package r5760.gametest;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import r5760.ViewEffects;

/** Checks the near plane in the real client against real blocks. */
public final class NearPlaneGameTest implements FabricClientGameTest {
  private static final Logger LOG = LoggerFactory.getLogger("r5760-test");
  private static final int[][] WINDOWS = Arrays
    .stream(System.getProperty("r5760.windows").split(","))
    .map(size -> Arrays.stream(size.split("x"))
      .mapToInt(Integer::parseInt).toArray())
    .toArray(int[][]::new);
  private static final int[] SLIDERS = {30, 70, 110};
  private static final float[] MODIFIERS = {0.1F, 1.0F, 1.15F, 1.5F};

  @Override
  public void runTest(final ClientGameTestContext context) {
    checkSetup(context);
    try (TestSingleplayerContext game = context.worldBuilder().create()) {
      TestServerContext server = game.getServer();
      build(server);
      server.runCommand("gamemode creative @a");
      server.runCommand("tp @a 0.5 100 0.5 0 0");
      context.waitTicks(40);
      game.getConnection().waitForChunksRender();

      stage("cost", () -> cost(context));
      stage("windows", () -> windows(context));
      stage("third", () -> thirdPerson(context));
      stage("walking", () -> walking(context, server));
      stage("poses", () -> poses(context, server));
      stage("scales", () -> scales(context, server));
      stage("suffocation", () -> suffocation(context, server));
      stage("riding", () -> riding(context, server));
      stage("corners", () -> corners(context, server));
      stage("sneaking", () -> sneaking(context, server));
      stage("small", () -> small(context, server));
      stage("hurt", () -> hurtAndDizzy(context, server));
      stage("fuzz", () -> fuzz(context, server));
    }
    LOG.info("R5760 all in-game checks passed");
  }

  /** The timing is only right when nothing else runs, so it is opt-in. */
  private static void stage(final String name, final Runnable test) {
    String chosen = System.getProperty("r5760.stages");
    if (chosen.isEmpty() ? !name.equals("cost")
      : Arrays.asList(chosen.split(",")).contains(name)) {
      test.run();
    }
  }

  private static void checkSetup(final ClientGameTestContext context) {
    String device = context.computeOnClient(
      mc -> String.valueOf(RenderSystem.getDevice().getDeviceInfo())
    );
    boolean sodium = FabricLoader.getInstance().isModLoaded("sodium");
    LOG.info("R5760 device {} sodium {}", device, sodium);
    String backend = System.getProperty("r5760.backend");
    check(
      device.toLowerCase(Locale.ROOT).contains(backend),
      "expected backend " + backend + " but got " + device
    );
    check(
      sodium == Boolean.getBoolean("r5760.sodium"), "sodium is " + sodium
    );
  }

  private static void build(final TestServerContext server) {
    server.runCommand("fill -6 99 -6 6 105 6 bricks hollow");
    server.runCommand("fill -6 105 -6 6 105 6 sea_lantern");
    server.runCommand("fill -6 99 -6 6 99 6 smooth_stone");
  }

  private static void windows(final ClientGameTestContext context) {
    for (int[] window : WINDOWS) {
      resize(context, window[0], window[1]);
      for (int slider : SLIDERS) {
        for (float modifier : MODIFIERS) {
          for (float bob : new float[] {0.0F, 0.1F}) {
            String name = window[0] + "x" + window[1] + " fov " + slider
              + " x" + modifier + " bob " + bob;
            Sweep sweep = sweep(context, name, slider, modifier, bob);
            if (window[0] == 5760 && slider == 110 && modifier == 1.0F) {
              check(sweep.vanillaOverlays > 0, "the bug did not show");
            }
            if (window[0] == 1920 && modifier <= 1.0F && bob == 0.0F) {
              check(sweep.smallest == 0.05F, name + " changed the value");
            }
            Sweep open = context.computeOnClient(
              mc -> new Sweep(mc).run(modifier, bob, Sweep.OPEN)
            );
            check(open.smallest == open.largest, name + " open varies");
            if (window[0] == 1920 && modifier <= 1.15F) {
              check(open.smallest == 0.05F, name + " changed in the open");
            }
          }
        }
      }
    }
    resize(context, 5760, 1080);
  }

  /** Measures what a camera update costs, the mod included. */
  private static void cost(final ClientGameTestContext context) {
    for (int[] side : new int[][] {{0, 0, 0}, {1, 1, 1}}) {
      double micros = context.computeOnClient(mc -> {
        mc.options.fov().set(110);
        Sweep sweep = new Sweep(mc);
        Vec3 start = mc.player.position();
        sweep.push(side);
        sweep.setBob(0.1F, 0.0F);
        long begin = 0L;
        for (int i = 0; i < 60_000; i++) {
          if (i == 40_000) {
            begin = System.nanoTime();
          }
          mc.gameRenderer.mainCamera().update(mc.getDeltaTracker());
        }
        long end = System.nanoTime();
        sweep.setBob(0.0F, 0.0F);
        mc.player.setPos(start);
        mc.player.setOldPosAndRot();
        return (end - begin) / 20_000 / 1000.0;
      });
      LOG.info(
        "R5760 camera update {} takes {} us",
        side[0] == 0 ? "in the open" : "in a corner", micros
      );
    }
  }

  private static void thirdPerson(final ClientGameTestContext context) {
    for (CameraType type : new CameraType[] {
      CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT,
    }) {
      context.runOnClient(mc -> mc.options.setCameraType(type));
      sweep(context, type.toString(), 110, 1.0F, 0.0F);
    }
    double distance = context.computeOnClient(mc -> {
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      mc.options.fov().set(110);
      Sweep sweep = new Sweep(mc);
      sweep.push(new int[] {1, 1, 0});
      sweep.look(0.0F, 0.0F);
      Camera camera = mc.gameRenderer.mainCamera();
      camera.update(mc.getDeltaTracker());
      return camera.position().distanceTo(
        mc.player.getEyePosition()
      );
    });
    LOG.info("R5760 third person distance along a wall {}", distance);
    check(distance > 3.9, "the camera was pulled in to " + distance);
    context.runOnClient(
      mc -> mc.options.setCameraType(CameraType.FIRST_PERSON)
    );
  }

  /** Real input, real collision, real frames. */
  private static void walking(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    context.runOnClient(mc -> mc.options.fov().set(110));
    RealFrame real = new RealFrame();
    int[][] looks = {{-90, 0}, {-45, 0}, {-45, 55}, {-45, -55}, {-10, 0}};
    for (int[] look : looks) {
      server.runCommand("tp @a 3.5 100 3.5 " + look[0] + " " + look[1]);
      context.waitTicks(5);
      context.getInput().holdKey(options -> options.keyUp);
      context.getInput().holdKey(options -> options.keySprint);
      for (int tick = 0; tick < 40; tick++) {
        if (tick == 20) {
          context.getInput().holdKey(options -> options.keyJump);
        }
        context.waitTick();
        String at = "walking " + look[0] + " " + look[1] + " tick " + tick;
        check(!overlay(context), at + " showed the overlay");
        real.check(context, at);
      }
      context.getInput().releaseKey(options -> options.keyJump);
      context.getInput().releaseKey(options -> options.keySprint);
      context.getInput().releaseKey(options -> options.keyUp);
      context.waitTicks(20);
      context.takeScreenshot("wall_" + look[0] + "_" + look[1]);
    }
    LOG.info("R5760 walking into the walls passed, {}", real);
  }

  private static void poses(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    server.runCommand("tp @a 0.5 100 0.5 0 0");
    context.getInput().holdKey(options -> options.keyShift);
    context.waitTicks(30);
    checkPose(context, Pose.CROUCHING);
    sweep(context, "sneaking", 110, 1.0F, 0.0F);
    sweep(context, "sneaking bob", 110, 1.0F, 0.1F);
    context.getInput().releaseKey(options -> options.keyShift);
    server.runCommand("fill -1 101 -1 1 101 1 bricks");
    context.waitTicks(30);
    checkPose(context, Pose.SWIMMING);
    check(!overlay(context), "crawling in a tunnel showed the overlay");
    server.runCommand("fill -1 101 -1 1 101 1 air");
    context.runOnClient(mc -> check(
      mc.player.getPose() == Pose.SWIMMING, "stood up too early"
    ));
    sweep(context, "crawling", 110, 1.0F, 0.0F);
    sweep(context, "crawling bob", 110, 1.0F, 0.1F);
    context.waitTicks(30);
    checkPose(context, Pose.STANDING);
  }

  private static void scales(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    for (float scale : new float[] {0.0625F, 0.5F, 2.0F}) {
      server.runCommand(
        "attribute @p minecraft:scale base set " + scale
      );
      context.waitFor(
        mc -> Math.abs(mc.player.getBbWidth() - 0.6F * scale) < 1.0E-3F
      );
      context.waitTicks(40);
      for (int slider : SLIDERS) {
        sweep(context, "scale " + scale + " fov " + slider, slider, 1, 0);
      }
    }
    server.runCommand("attribute @p minecraft:scale base set 1");
    context.waitTicks(40);
  }

  private static void suffocation(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    server.runCommand("tp @a 0.5 100 0.5 0 0");
    context.waitTicks(5);
    check(!overlay(context), "overlay in the open");
    server.runCommand("fill -2 100 -2 2 103 2 stone");
    context.waitTicks(10);
    for (int yaw = 0; yaw < 360; yaw += 45) {
      for (int pitch = -90; pitch <= 90; pitch += 45) {
        context.getInput().lookAt(yaw, pitch);
        context.waitTick();
        check(overlay(context), "no overlay inside a block");
      }
    }
    context.takeScreenshot("suffocating");
    server.runCommand("fill -2 100 -2 2 103 2 air");
    context.waitTicks(10);
    check(!overlay(context), "overlay stayed");
    LOG.info("R5760 genuine suffocation overlay passed");
  }

  /** A rider's hitbox goes through blocks. */
  private static void riding(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    server.runCommand("tp @a 0.5 100 0.5 0 0");
    server.runCommand("summon horse 0.5 100 0.5 {NoAI:1b,NoGravity:1b,"
      + "Tame:1b,Invulnerable:1b,Tags:[\"r5760\"]}");
    context.waitTicks(5);
    server.runCommand("ride @p mount @e[tag=r5760,limit=1]");
    context.waitTicks(20);
    check(
      context.computeOnClient(mc -> mc.player.isPassenger()), "not riding"
    );
    double eye = context.computeOnClient(
      mc -> mc.gameRenderer.mainCamera().position().y
    );
    server.runCommand("fill -5 104 -5 5 104 5 bricks");
    RealFrame real = new RealFrame();
    for (double gap : new double[] {0.17, 0.08, 0.03, 0.004, -0.1}) {
      server.runCommand(String.format(
        Locale.ROOT, "tp @e[tag=r5760] 0.5 %.5f 0.5", 204.0 - gap - eye
      ));
      context.waitTicks(20);
      double now = context.computeOnClient(
        mc -> 104.0 - mc.gameRenderer.mainCamera().position().y
      );
      check(Math.abs(now - gap) < 1.0E-3, "gap is " + now);
      int before = real.blind;
      lookAround(context, real, "riding " + gap);
      check(real.blind > before == gap < 0.0, "riding inside " + gap);
    }
    server.runCommand("ride @p dismount");
    server.runCommand("kill @e[tag=r5760]");
    server.runCommand("fill -5 104 -5 5 104 5 air");
    LOG.info("R5760 riding under a ceiling passed, {}", real);
  }

  /** Runs around pillars much faster than a sprint. */
  private static void corners(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    for (int x = -3; x <= 4; x += 3) {
      for (int z = -3; z <= 4; z += 3) {
        server.runCommand(
          "fill " + x + " 100 " + z + " " + x + " 104 " + z + " bricks"
        );
      }
    }
    server.runCommand("tp @a -1.5 100 -1.5 0 0");
    server.runCommand("effect give @a speed 60 14 true");
    context.waitTicks(10);
    context.getInput().holdKey(options -> options.keyUp);
    context.getInput().holdKey(options -> options.keySprint);
    RealFrame real = new RealFrame();
    double fastest = 0.0;
    for (int tick = 0; tick < 400; tick++) {
      context.getInput().lookAt(tick * 23.0F, (tick * 11) % 120 - 60);
      context.waitTick();
      real.check(context, "corner tick " + tick);
      fastest = Math.max(fastest, context.computeOnClient(
        mc -> Math.hypot(
          mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo
        )
      ));
    }
    context.getInput().releaseKey(options -> options.keySprint);
    context.getInput().releaseKey(options -> options.keyUp);
    server.runCommand("effect clear @a");
    build(server);
    check(fastest > 0.4, "only moved " + fastest);
    LOG.info(
      "R5760 rounding corners at {} blocks per tick passed, {}",
      fastest, real
    );
  }

  /** Starts to sneak and goes under a low ceiling at once. */
  private static void sneaking(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    server.runCommand("fill -5 101 -5 5 101 -1 oak_slab[type=top]");
    RealFrame real = new RealFrame();
    for (int pitch = -90; pitch <= 90; pitch += 15) {
      server.runCommand("tp @a 0.5 100 0.301 180 " + pitch);
      context.waitTicks(15);
      context.getInput().holdKey(options -> options.keyShift);
      context.getInput().holdKey(options -> options.keyUp);
      for (int tick = 0; tick < 25; tick++) {
        context.waitTick();
        real.check(context, "sneak " + pitch + " tick " + tick);
      }
      check(
        context.computeOnClient(mc -> mc.player.getZ() < 0.0),
        "did not get under the ceiling"
      );
      context.getInput().releaseKey(options -> options.keyUp);
      context.getInput().releaseKey(options -> options.keyShift);
    }
    server.runCommand("tp @a 0.5 100 2.5 0 0");
    server.runCommand("fill -5 101 -5 5 101 -1 air");
    context.waitTicks(15);
    LOG.info("R5760 sneaking under a ceiling passed, {}", real);
  }

  /** Walks with full bobbing where a small player just fits. */
  private static void small(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    server.runCommand("fill -5 101 -5 5 101 5 bricks");
    for (float scale : new float[] {0.55F, 0.3F, 0.0625F}) {
      server.runCommand("tp @a 0.5 100 0.5 0 0");
      server.runCommand("attribute @p minecraft:scale base set " + scale);
      context.waitFor(
        mc -> Math.abs(mc.player.getBbWidth() - 0.6F * scale) < 1.0E-3F
      );
      context.waitTicks(40);
      context.getInput().holdKey(options -> options.keyUp);
      RealFrame real = new RealFrame();
      for (int tick = 0; tick < 200; tick++) {
        context.getInput().lookAt(
          tick * 5.0F, (tick * 7) % 180 - 90
        );
        context.waitTick();
        real.check(context, "scale " + scale + " tick " + tick);
      }
      context.getInput().releaseKey(options -> options.keyUp);
      LOG.info("R5760 walking at scale {} passed, {}", scale, real);
    }
    server.runCommand("tp @a 0.5 100 0.5 0 0");
    server.runCommand("setblock 0 99 0 soul_sand");
    context.waitTicks(20);
    LOG.info("R5760 scale 0.0625 on soul sand: overlay {}",
      overlay(context));
    server.runCommand("setblock 0 99 0 smooth_stone");
    server.runCommand("fill -5 101 -5 5 101 5 air");
    server.runCommand("attribute @p minecraft:scale base set 1");
    context.waitTicks(40);
  }

  /** Real hurt tilt and nausea in a corner. */
  private static void hurtAndDizzy(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    context.runOnClient(mc -> mc.options.fov().set(110));
    server.runCommand("tp @a 5.699 100 5.699 -45 0");
    server.runCommand("effect give @a nausea 60 0 true");
    context.waitTicks(10);
    RealFrame real = new RealFrame();
    int tilted = 0;
    for (int tick = 0; tick < 200; tick++) {
      float direction = tick * 37.0F;
      boolean hurt = tick % 15 == 0;
      context.runOnClient(mc -> {
        mc.player.getEffect(MobEffects.NAUSEA).skipBlending();
        if (hurt) {
          mc.player.animateHurt(direction);
        }
      });
      context.getInput().lookAt(tick * 13.0F, (tick * 7) % 180 - 90);
      context.waitTick();
      real.check(context, "hurt tick " + tick);
      tilted += context.computeOnClient(mc -> mc.player.hurtTime) > 0
        ? 1 : 0;
    }
    float wobble = context.computeOnClient(
      mc -> ViewEffects.wobble(mc, mc.getDeltaTracker())
    );
    check(tilted > 20 && wobble > 0.5F, tilted + " " + wobble);
    Sweep sweep = sweep(context, "nausea", 110, 1.0F, 0.1F);
    check(sweep.frames > 0, "no sweep");
    LOG.info(
      "R5760 hurt tilt ({} frames) and nausea {} passed, {}",
      tilted, wobble, real
    );
  }

  private static void fuzz(
    final ClientGameTestContext context, final TestServerContext server
  ) {
    server.runCommand("tp @a 0.5 100 0.5 0 0");
    server.runOnServer(mc -> Clutter.fill(mc.overworld(), 5760L));
    context.waitTicks(40);
    boolean good = true;
    for (boolean dizzy : new boolean[] {true, false}) {
      server.runCommand(dizzy
        ? "effect give @a nausea 60 0 true" : "effect clear @a");
      context.waitTicks(40);
      if (dizzy) {
        context.runOnClient(
          mc -> mc.player.getEffect(MobEffects.NAUSEA).skipBlending()
        );
        context.waitTicks(3);
      }
      Fuzz fuzz = context.computeOnClient(
        mc -> new Fuzz(mc, dizzy ? 1L : 2L).run(150_000)
      );
      LOG.info("R5760 fuzz nausea {}: {}", dizzy, fuzz);
      fuzz.failures.forEach(failure -> LOG.info("R5760 {}", failure));
      good &= fuzz.failures.isEmpty();
      check(fuzz.blind > 1000 && fuzz.vanillaFalse > 1000, "fuzz is weak");
    }
    check(good, "fuzz found failures");
  }

  private static void lookAround(
    final ClientGameTestContext context,
    final RealFrame real,
    final String name
  ) {
    for (int yaw = 0; yaw < 360; yaw += 45) {
      for (int pitch = -90; pitch <= 90; pitch += 30) {
        context.getInput().lookAt(yaw, pitch);
        context.waitTick();
        real.check(context, name + " " + yaw + " " + pitch);
      }
    }
  }

  private static Sweep sweep(
    final ClientGameTestContext context,
    final String name,
    final int slider,
    final float modifier,
    final float bob
  ) {
    Sweep sweep = context.computeOnClient(mc -> {
      mc.options.fov().set(slider);
      return new Sweep(mc).run(modifier, bob, Sweep.SIDES);
    });
    LOG.info(
      "R5760 {}: frames {} near {}..{} overlays {} (vanilla {}) clipped {}"
        + " mismatched {} {}",
      name, sweep.frames, sweep.smallest, sweep.largest, sweep.overlays,
      sweep.vanillaOverlays, sweep.clipped, sweep.mismatched,
      sweep.firstFailure
    );
    check(sweep.firstFailure.isEmpty(), name + ": " + sweep.firstFailure);
    return sweep;
  }

  /** Whether the last real frame drew the suffocation overlay. */
  private static boolean overlay(final ClientGameTestContext context) {
    return context.computeOnClient(
      mc -> mc.gameRenderer.gameRenderState()
        .levelRenderState.playerRenderState.blockOverlay != null
    );
  }

  private static void checkPose(
    final ClientGameTestContext context, final Pose pose
  ) {
    context.runOnClient(mc -> {
      LocalPlayer player = mc.player;
      check(player.getPose() == pose, "pose is " + player.getPose());
      LOG.info("R5760 {} box {}", pose, player.getBoundingBox());
    });
  }

  private static void resize(
    final ClientGameTestContext context, final int width, final int height
  ) {
    context.getInput().resizeWindow(width, height);
    context.waitTicks(2);
    context.runOnClient((Minecraft mc) -> check(
      mc.getWindow().getWidth() == width
        && mc.getWindow().getHeight() == height,
      "window is " + mc.getWindow().getWidth()
    ));
  }

  private static void check(final boolean good, final String message) {
    if (!good) {
      throw new AssertionError(message);
    }
  }
}
