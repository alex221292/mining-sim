# M6.2c.2a — Granular contact and settling stabilization

Status: experimental; user manual acceptance of this correction is pending. M6.2c.2 user acceptance was 16/20: one- to six-cell layers in open space, dense sand, GRIT spoil, excavation, ore and save/load, water and generated-world excavation passed for both sizes; narrow shafts and mining some stationary blocks failed for both sizes.

## Shaft and transaction

The headless reproduction placed a falling block between fixed STONE walls exactly one block apart, above sand and bedrock. It produced `GRANULAR_NO_SPACE`, not horizontal support: the original planner treated the moving block's old square as solid. With no gap beside a full-width block there is no continuous physical particle route through that square. The user explicitly approved a **virtual atomic exchange** as a discrete approximation, not physically realistic granular motion.

Ordinary connected lateral/lower routes still take precedence. Only after exhaustive physical search without reaching a work or radius limit may target grains be assigned to distinct cells of that same block's vacated square. A bounded search above the block must find at least as many AIR cells connected to its top face as there are original target grains. It is a conservative local vent/capacity rule; blocked, disconnected or insufficient space cannot authorize the exchange. The upper-air search is charged against the existing radius and visit/check limits. It does not move the upper AIR or traverse other blocks, walls or bedrock. A fully exhausted physical search can be reused for the remaining connected target cells because only AIR/granular cells occur there and the virtual changes do not open a physical exit. A single transaction validates and publishes all original block, target and destination cells and their individual compositions. Mixed WATER/granular targets, radius limits, per-block limits, tick limits and stale plans never fall back to exchange.

This intentionally replaces M6.2c.2's prohibition on using the vacated block square for this explicitly authorized case. Closed-volume regression fixtures now seal their upper vent; they continue to verify atomic rejection rather than requiring the superseded open-vent behavior.

## Support, limits and lifecycle

Radius exhaustion is reported as `GRANULAR_RADIUS_LIMIT`, distinct from local work exhaustion (`GRANULAR_SEARCH_LIMIT`) and tick exhaustion (`GRANULAR_TICK_LIMIT`). A radius result can be followed by the existing bounded multi-source capacity proof: only an exhaustive independent proof of insufficient capacity, with no valid virtual vent and a founded granular column, can produce `GRANULAR_NO_SPACE` and support. A limit alone never creates support. Failures remain cached against examined material cells and are retried when relevant cells change.

Granular foundations may now use a currently supported STATIC fixed block, not only a directly founded one. Support is rebuilt from genuine sources first; upward granular links are added only from already-supported lower blocks, so an unsupported cycle cannot create a foundation. When confirmed granular support is lost, that block's pending recheck is excluded from horizontal propagation until it completes the existing fall delay and movement or confirms new support. Ordinary static structures retain their material-weighted horizontal rules. The recheck and search caches are transient, not serialized; MSIM remains v5 and is not an exact snapshot of transient diagnostic/recheck state.

F3 shows support type including `HORIZONTAL`, motion reason, cached status, local visits/checks, displaced sources and shifts, and mining eligibility. F4's two rightmost lanes are the STONE-walled shaft with SAND and individually composed GRIT, and a dense pile supporting two block stacks. Cell simulation can change fixtures between steps.

## Verification and measurements

Focused command: `gradlew.bat test --tests miningsim.block.GranularShaftRegressionTest --tests miningsim.block.AtomicGranularDisplacementTest --tests miningsim.MiningInputRegressionTest --tests miningsim.block.WeightedSupportTest --tests miningsim.block.BlockSupportTest`. It covers both sizes, open layers 1–6, shafts with 1–3 and full-volume SAND/GRIT, individual ores, blocked vent and retry, radius versus actual budgets, non-support on exhausted search, supported rock chains, repeated ticks and F4. Existing v5 and water regression tests remain in the full suite. Full command: `gradlew.bat test build`.

On Windows / Ryzen 9 5900X / Corretto 25.0.5+10, sequential `atomicGranularBenchmark`, block phase only, 20 warmups and 100 independent samples, times are mean/p95/max ms. Shaft: 96×97, one falling block, four wall blocks, two granular layers; pile: 96×97, four blocks and a closed two-block-wide sand volume. Counts below are totals over 100 measured samples; shifts count operations, not unique particles.

| size | case | ms mean/p95/max | attempts / moves / shifts | no-space / limit | visits / checks |
|---|---|---|---|---|---|
|4|shaft|.031/.056/.088|100 / 100 / 800|0 / 0|4000 / 15600|
|8|shaft|.033/.093/.217|100 / 100 / 1600|0 / 0|14400 / 57200|
|4|pile|.054/.096/.158|200 / 0 / 0|200 / 0|19200 / 76800|
|8|pile|.147/.313/.398|200 / 0 / 0|200 / 0|72600 / 284800|
|4|pile cached / remote edit|.004/.006/.021; .009/.017/.061|0 / 0 / 0|0 / 0|0 / 0|
|8|pile cached / remote edit|.003/.004/.026; .015/.037/.127|0 / 0 / 0|0 / 0|0 / 0|

These are single exploratory runs; the remote case measures no repeated search, but cache validation still compares observed cells and is not included in visit/check counts. They do not guarantee a 16.67 ms tick in arbitrary scenes. Earlier M6.2c.2 numbers and methodology are in [M6.2c.2](m6-2c2-granular-stabilization.md).

`worldGenerationBenchmark`, 800×401 seed 12345, 20 warmup/100 steady ticks: size 8 early 2.954/6.992/13.422, steady 2.060/2.137/2.555 ms; size 4 early 4.837/6.602/8.590, steady 4.948/8.088/9.210 ms. Granular attempts, moves and planner work were zero in both measured windows. M6.2c.2's documented final steady run was 1.951/1.994/2.041 and 4.138/4.238/5.551 respectively. The increased size-4 timing is disclosed; uncontrolled JIT, GC and OS variability prevent a causal conclusion.

## Manual reacceptance

For both 4×4 and 8×8 use PEN, pause/N, F3 and F4:

1. In the next-to-last F4 lane (the shaft) or a new bedrock-founded STONE shaft exactly one block wide, drop GRANITE onto SAND layers 1, 2 and 3; expect a full step to bedrock and conserved particles. Repeat with GRIT of distinct ore compositions; inspect F3/F9.
2. Fill the whole target with granular material and leave a sufficient connected AIR vent above: expect atomic exchange and conserved material. Restrict that vent below the number of particles: expect no partial movement; reopen it and step through the fall delay.
3. Check the neighboring dense two-stack pile: stationary supported lower and upper blocks should be `STATIC` and eligible for mining; mine them and verify same-rock GRIT and ore. Remove support and verify delay and renewed falling.
4. In open space repeat layers 1–6 and loose spoil; expect the previously accepted full descent when routes exist. Check side walls, both sizes, existing cantilevers and generated-world excavation.
5. Inspect F3 for no-space, radius, local/tick work limits, cached refusal, horizontal support and mining eligibility. Search limits are not physical support.
6. Check pure water, conservative mixed water/grit refusal, BRUSH/PEN/MINING and cracks, pause/step, and MSIM v5 save/load. Do not infer exact replay of transient recheck state from a save.

The agent has not run the GUI; the user performs the manual checks.
