# M6.3b.3 — Material Palette & Tool Icons

The Swing controls above the viewport show vector icons for EDIT (brush), MINING (pick), COLLECT (shovel) and disabled DUMP (container). EDIT shows a palette with fixed materials, granular materials and liquids, plus BRUSH/PEN buttons. The sandbox owns mode, material and tool; UI actions use the same selection paths as keyboard input. Switching selection ends an active stroke. Buttons do not take keyboard focus. The palette hides outside EDIT and returns with the previous selection. Historical sessions still disallow fixed granite, limestone and marble. DUMP/F6 remain unavailable; unloading is M6.3c.

Swatches use the Java2D renderer's material colors: solid blocks, wood grain, deterministic particles and a water wave. They and the antialiased vector tool icons are presentation only. Categories wrap at narrow widths; the panel scrolls when necessary. The visual presentation is compact rather than a pixel-exact copy of the reference. Full interface scaling is deferred to M6.5.

Existing shortcuts remain: F1/F2/F5, M/G, B, 2/3/4/7/8/9, Shift+1/3/5/6/7/8/9, and F10/F11 for historical scenes. Each material's tooltip shows its actual key. Space, N, arrows, save/load and other existing controls are unchanged.

## Manual acceptance — user only

Repeat for both 4×4 and 8×8 blocks:

1. Check all four recognizable mode icons, active highlight and disabled DUMP.
2. Check all 13 named swatches and three category labels; distinguish solid rocks from grit.
3. Select and paint every available material with the mouse; verify tooltips and keyboard synchronization.
4. Select BRUSH/PEN with buttons and B, including repeated selection, without changing material.
5. Switch EDIT/MINING/COLLECT and verify visibility and restored selections.
6. Verify camera center and zoom through repeated switches, maximizing, restoring and resizing.
7. Check keyboard focus, pause/step, arrows and no accidental world interaction after button clicks.
8. Replace sessions, visit historical reference scenes and check disabled rock choices.
9. Regress drawing, mining, collection and save/load.

Independent static code review passed without blocking functional defects. The user reported **13/13 PASS**: the 12 main scenarios used 8×8 blocks, with additional 4×4 drawing and grid alignment. The general appearance and icons were accepted for Pre-Alpha.

Wood and Water labels were initially observed clipped. The button sizing correction in `cff3d2b349aaafa29562b55ff3c354c88a5857fd` accounts for the text, icon, gap, border and insets, with headless checks for all 13 materials in both selection states. The user confirmed **4/4 PASS** in the final visual check: all 13 names are fully visible, including after material selection and window resizing. The agent did not run the GUI.
