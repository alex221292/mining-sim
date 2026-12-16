# GPU / Swing spike

Status: isolated prototype compiled and manually accepted by the user on the configuration below. Not a game GPU backend. Only Windows x64 is configured. A result on one GPU does not establish NVIDIA or AMD family compatibility. Java2D remains the full game backend until at least GPU parity. World, player, simulation and persistence remain CPU-only and untouched.

## Candidate

The isolated `gpuSpike` source set uses `org.lwjglx:lwjgl3-awt:0.2.5` and LWJGL 3.4.2 (core, jawt, egl and opengl). The [published POM](https://repo.maven.apache.org/maven2/org/lwjglx/lwjgl3-awt/0.2.5/lwjgl3-awt-0.2.5.pom) specifies this LWJGL version and Java 8 bytecode. Both libraries use MIT: [AWT license](https://github.com/LWJGLX/lwjgl3-awt/blob/master/LICENSE), [LWJGL license](https://github.com/LWJGL/lwjgl3/blob/master/LICENSE.md). The [release source archive](https://repo.maven.apache.org/maven2/org/lwjglx/lwjgl3-awt/0.2.5/lwjgl3-awt-0.2.5-sources.jar) documents lifecycle and thread restrictions. Windows x64 native jars for LWJGL core and OpenGL are resolved separately; the JDK provides JAWT and the system/driver provides OpenGL. Other architectures are not configured. Gradle 9.2.1 / Corretto 25 compiled these artifacts, but actual Java 25 native/context compatibility is not yet demonstrated. The task enables native access for unnamed modules. First use may require Maven Central access.

## Manual run

On Windows x64 with JDK 25 configured for Gradle:

```powershell
.\gradlew.bat gpuSwingSpike
```

Only the user runs this command; it is not the normal `run` task. The scene requests desktop GL with unspecified version/profile and double buffering and uses immediate-mode triangles. Status and console report actual vendor, renderer, GL version and library-reported effective version/profile; request details are printed. A software renderer is possible: inspect the renderer string. Errors are printed and displayed rather than interpreted as success.

## Lifecycle and composition

UI, timer, GL callbacks and disposal run on Swing EDT; the 33 ms timer renders only while showing. The library creates a context on first `render`, makes it current during callbacks, then clears it. `initGL` creates LWJGL thread-local capabilities; no buffers, shaders or textures are allocated. Resize uses the library framebuffer size (including its scaling handling) for the viewport. Window closing stops the timer; removal invokes library `disposeCanvas`, deleting the context and native canvas resources. The disposal hook clears thread-local capabilities; no freed object is reused. Re-adding a canvas creates a new context and reinitializes. These are implementation/source observations, not runtime validation. Library callbacks run under its lifecycle lock: never synchronously wait for EDT or acquire the AWT tree lock from a separate render thread. The game session queue is not moved or made thread-safe.

The overlay is a real Swing panel and button in a `JLayeredPane` above the heavyweight AWT GL Canvas, not a neighboring substitute. The user successfully checked overlay visibility, mouse interaction and keyboard focus on an RTX 5070 Ti at 100% Windows scaling. Heavyweight/lightweight mixing and related behavior remain platform-dependent; compatibility with other GPUs, drivers and DPI scales is not established. If it fails elsewhere, record the observation; possible future designs for discussion include a separate heavyweight popup/window, rendering UI in GL, or a different surface/compositing approach. None is automatically selected here.

## Verification actually performed

Using the local JDK 25 configuration in `AGENTS.md`:

- `gradlew.bat compileGpuSpikeJava test build dependencies --configuration gpuSpikeRuntimeClasspath` succeeded; initial game tasks were up-to-date.
- `gradlew.bat test build verifyGpuSpikeIsolation --rerun-tasks` succeeded, including freshly run tests, compilation and distribution. The check resolved both Windows native jars, checked the main runtime and ZIP distribution for LWJGL and confirmed `miningsim.Main` remains the application entry point. No additional isolated logic requires headless tests.
- GUI, GPU, actual lifecycle, DPI and performance were **not tested by the agent**; no card, driver, or GL version is claimed.

## User acceptance

The user reports the manual checks passed, including mouse and Tab keyboard interaction with the overlay. Screenshot: NVIDIA GeForce RTX 5070 Ti, vendor NVIDIA Corporation, OpenGL `4.6.0 NVIDIA 621.47`, Windows display scale 100%. Windows version was not reported; other DPI scales were not tested. The library-reported `effective: 0.0 null` did not describe the actual GL version; the `GL_VERSION` string did. Startup emitted a JDK warning that LWJGL 3.4.2 `MemoryBackendUnsafeLegacy` calls the terminally deprecated `sun.misc.Unsafe::objectFieldOffset`, which will be removed in a future release. The user reported successful execution despite this warning; future JDK compatibility remains unverified.

Record Windows version, GPU model, driver version, DPI scaling, vendor/renderer/version strings and effective context; retain errors and stack traces. Check the scene and Change scene; dialog open/close; overlay visibility, clicks and keyboard focus; repeated resize, minimize/restore and available DPI scaling; close and rerun without hangs/errors. Separately run `gradlew.bat run` and check unchanged Java2D game and UI. Report each pass/fail and screenshots when useful. Actual GPU and driver results must be recorded only after this check.
