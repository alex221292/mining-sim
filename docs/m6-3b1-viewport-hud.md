# M6.3b.1 — Viewport & HUD Improvements

The decorated, resizable Swing window requests maximization from the window manager; no exclusive fullscreen or fixed monitor resolution is used. The component's current dimensions drive rendering and coordinate transforms. Resize preserves the camera center when both dimensions are available; zoom remains cursor-anchored. World dimensions, cell scale, physics and MSIM v6 are unchanged.

COLLECT displays aggregate averages, not individual fractions: Fe 12%, Cu 2.5%, Ag 80 ppm, Au 5 ppm. Values use six significant digits, plain decimal notation and locale-independent formatting. Nonzero values remain nonzero. The seven granular materials have readable names. The panel wraps at the current width and reserves the bottom scene line; at very small heights it omits overflowing lines rather than shrinking the font. F3 and FPS/TPS remain available. Formatting is cached by aggregate summary and width; the store's fraction distribution is not copied for display. COLLECT remains a technical sandbox tool, radius 3 and at most 4 cells per physical tick.

## Review and manual acceptance

Independent static code review passed without blocking defects. The user reported **20/20 PASS**, all ten scenarios for **both 4×4 and 8×8** (F7):

1. Launch normally and verify the maximized decorated window and system buttons.
2. Restore and maximize again; manually resize the window.
3. Pan and zoom at the cursor after resize; verify the world center, square cells and coordinates.
4. Exercise EDIT, MINING and COLLECT cursors and actions at different viewport sizes.
5. Collect all seven materials, including multiple ore components; inspect names, averages and wrapping.
6. Confirm no scientific notation and no overlap with the scene name.
7. Check COLLECT HUD with F3 and F9 together.
8. Generate a procedural world and assess maximized-window responsiveness.

The agent did not launch the GUI. In the user's maximized procedural-world observation, FPS was 102, TPS 59, and last/average/maximum tick times were 4.861/4.936/7.352 ms over a 120-tick window. This is a user observation, not a controlled benchmark; it does not establish absence of a performance regression.

## Known limitations

- The upper diagnostic panel uses fixed dimensions.
- At extremely small window sizes, some storage lines are hidden.
- Font scaling and a fully adaptive interface layout remain future M6.5 UI/UX Foundation work.
- Comparative rendering benchmarks were not performed.
