# M6.2c.1a — Precision editing

Intermediate tooling only; manual GUI acceptance is pending. This does not address M6.2c.1's insufficient multilayer granular displacement. M6.2c.2 is next.

B toggles BRUSH and PEN and retains the selection across material changes. PEN interpolates one-cell lines. BRUSH retains its radius-three discrete disk. Fixed rock selection uses the aligned 4×4 or 8×8 block cursor independently of the cell tool. Green means the current area is empty and within bounds; red means placement is rejected, including water or existing blocks. Placement revalidates on execution. Right click retains the existing whole-block deletion contract as well as cell erasure; the hovered block is outlined orange. MINING hides creation previews. Wheel zooms, arrows pan; existing number and Shift+number selections and other controls are unchanged.

The cursor is informational and read-only; the fixed owner is idle while the EDT renders. Paused edits follow the existing queue contract: they execute on the next single step, resume, or save barrier; a single step also advances physics. No tool state is saved. At subpixel zoom individual cells may be difficult to distinguish.

For PEN right-drag, whole blocks are removed only when the interpolated one-cell line touches them; this uses the same line as cell erasure. Focus loss cancels the active stroke and suppresses the preview until focus returns or a new press starts an interaction. Headless tests exercise the installed Swing listeners and offscreen preview without starting a window or timer.

Manual checks: compare brush raster and result; place and erase one sand cell; draw one-, two-, and three-cell sand layers; switch tools and materials; compare both block sizes and all four rocks with their previews and green/red states; pan and zoom; check right-click deletion, MINING, cracks, diagnostics, F3/F4/F7/F8/F9, pause and stepping. GUI must be checked by the user.
