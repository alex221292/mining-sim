# M6.3b.1 — Viewport & HUD Improvements

The decorated, resizable Swing window requests maximization from the window manager; no exclusive fullscreen or fixed monitor resolution is used. The component's current dimensions drive rendering and coordinate transforms. Resize preserves the camera center when both dimensions are available; zoom remains cursor-anchored. World dimensions, cell scale, physics and MSIM v6 are unchanged.

COLLECT displays aggregate averages, not individual fractions: Fe 12%, Cu 2.5%, Ag 80 ppm, Au 5 ppm. Values use six significant digits, plain decimal notation and locale-independent formatting. Nonzero values remain nonzero. The seven granular materials have readable names. The panel wraps at the current width and reserves the bottom scene line; at very small heights it omits overflowing lines rather than shrinking the font. F3 and FPS/TPS remain available. Formatting is cached by aggregate summary and width; the store's fraction distribution is not copied for display. COLLECT remains a technical sandbox tool, radius 3 and at most 4 cells per physical tick.

## Manual acceptance — pending user verification

For **both 4×4 and 8×8** (F7):

1. Launch normally and verify the maximized decorated window and system buttons.
2. Restore and maximize again; manually resize the window.
3. Pan and zoom at the cursor after resize; verify the world center, square cells and coordinates.
4. Exercise EDIT, MINING and COLLECT cursors and actions at different viewport sizes.
5. Collect all seven materials, including multiple ore components; inspect names, averages and wrapping.
6. Confirm no scientific notation and no overlap with the scene name.
7. Check COLLECT HUD with F3 and F9 together.
8. Generate a procedural world and assess maximized-window responsiveness.

GUI was not launched by the agent. Actual window-manager behavior and performance require user acceptance.
