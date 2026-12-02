# M6.3b.2 — Mode Selection Toolbar

The centered Swing toolbar occupies its own area above the viewport. EDIT, MINING and COLLECT are mutually exclusive; DUMP is disabled until M6.3c. The sandbox mode is authoritative; the toolbar is only presentation. COLLECT requires a fixed-block session; MINING retains its historical availability. Switching stops interaction and clears held buttons; a new press is required. EDIT retains its brush/pen selection. Re-selecting a mode does nothing. Leaving the viewport stops interaction. Replacement preserves a supported selection; entering a historical session from COLLECT selects EDIT. Cancelling replacement keeps the selection and stops interaction.

F1 selects EDIT, F2 or M selects MINING, F5 or G selects COLLECT. F6 is reserved and does nothing. Historical reference-scene extraction and retry move from F5/F6 to F10/F11. B, material keys, Space, N, C, arrows, wheel, R, Ctrl+S/O, F3, F4, F7, F8 and F9 retain their functions. Toolbar buttons do not take keyboard focus. Viewport coordinates and resizing remain local to the game component. Physics, MSIM v6 and concentration formatting are unchanged.

## Review and manual acceptance

Independent static code review passed without blocking functional defects. The user confirmed the toolbar works correctly and reported **20/20 PASS**: all ten scenarios passed for both 4×4 and 8×8 blocks — panel appearance, mouse selection, active highlighting, shortcuts, synchronization, disabled DUMP, game operations, keyboard focus, resize and camera, and session replacement. The GUI acceptance was performed by the user, not the agent.

The absence of icons is accepted as a temporary limitation; icons are planned for M6.3b.3 — Material Palette & Tool Icons. Full responsive UI scaling is not included; M6.5 UI/UX Foundation remains planned. Very narrow windows may wrap the toolbar. DUMP remains disabled until M6.3c.
