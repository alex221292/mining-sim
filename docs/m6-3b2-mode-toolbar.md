# M6.3b.2 — Mode Selection Toolbar

The centered Swing toolbar occupies its own area above the viewport. EDIT, MINING and COLLECT are mutually exclusive; DUMP is disabled until M6.3c. The sandbox mode is authoritative; the toolbar is only presentation. COLLECT requires a fixed-block session; MINING retains its historical availability. Switching stops interaction and clears held buttons; a new press is required. EDIT retains its brush/pen selection. Re-selecting a mode does nothing. Leaving the viewport stops interaction. Replacement preserves a supported selection; entering a historical session from COLLECT selects EDIT. Cancelling replacement keeps the selection and stops interaction.

F1 selects EDIT, F2 or M selects MINING, F5 or G selects COLLECT. F6 is reserved and does nothing. Historical reference-scene extraction and retry move from F5/F6 to F10/F11. B, material keys, Space, N, C, arrows, wheel, R, Ctrl+S/O, F3, F4, F7, F8 and F9 retain their functions. Toolbar buttons do not take keyboard focus. Viewport coordinates and resizing remain local to the game component. Physics, MSIM v6 and concentration formatting are unchanged.

## Manual acceptance — user only

Not yet performed. For both block sizes: (1) inspect the maximized panel; (2) select all three modes by mouse; (3) inspect highlighting; (4) select them with shortcuts including repeated M/G; (5) verify synchronization; (6) verify disabled DUMP and tooltip; (7) draw, mine and collect after switches, including held mouse and viewport exit; (8) verify Space and camera arrows after toolbar clicks; (9) restore, maximize and resize, checking camera center, cursor-anchored zoom, cursors and bottom HUD; (10) test new/clear, block size, reference scenes, load and cancelled replacement. Check historical F10/F11 in applicable scenes. GUI was not launched by the agent.

Icons and full responsive UI scaling are not included; M6.5 UI/UX Foundation remains planned. Very narrow windows may wrap the toolbar. Independent review and GUI acceptance are pending.
