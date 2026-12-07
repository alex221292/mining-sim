# M7.3a Running

**IMPLEMENTED / PENDING MANUAL ACCEPTANCE.** M7.3b crouching and M7.3c swimming remain roadmap; M7.3 is not complete.

In PLAYER, A/D walk, Shift+A/D run, Space jumps, P pauses/resumes and N advances one physical tick while paused. Shift alone does not move; A+D cancel. SANDBOX retains Shift+number material selection. The HUD shows the modifier; F3 shows run requested, signed target speed and actual velocity.

At 60 TPS, walk/run targets are 20/35 cells/s, acceleration 160, deceleration 240, air acceleration 80, gravity 120 cells/s², jump height 5 cells, terminal fall speed 200 cells/s, step-up 2 cells. Releasing Shift decelerates smoothly to walk speed; releasing direction brakes to zero. Opposite direction brakes before acceleration. Jumping preserves horizontal momentum, uses the same vertical launch and supports limited air control. Running does not increase jump height. The existing 6×18 collider, axis sweeps, overlap behavior and tick order remain unchanged.

Focus loss, pause, mode change, modal opening, player removal and session replacement clear input. Held keys must be released before a new press is accepted; repeated presses do not restore cancelled running. Paused single-step uses cleared input but preserves physical velocity. SANDBOX switching does not artificially zero velocity.

Focused headless movement, session, foundation, toolbar, sandbox input and palette tests and `gradlew.bat test build` passed on Corretto 25.0.5. Manual GUI acceptance is outstanding. No animations, follow camera, stamina, crouching or swimming are included; water remains passable without swimming physics. MSIM v7 is unchanged.
