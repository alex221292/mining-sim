# M6.2c.2 — Granular displacement and block stabilization

Status: experimental; user manual acceptance was partial (16/20), with narrow shafts and mining some stationary blocks failing for both sizes. Open-space layers 1–6 passed for both. See [M6.2c.2a](m6-2c2a-granular-contact.md) for the correction and pending reacceptance. Fixed blocks remain aligned 4×4 or 8×8 squares, with stable ID, rock and ore composition. This is a discrete game model, not a mass, pressure or momentum solver. The block phase precedes mining and cellular simulation.

## Rule

The target may contain up to 16 or 64 granular sources. SAND, GRAVEL, SOIL and the four rock GRIT materials are eligible. Water-only targets retain the existing water algorithm; mixed water/granular targets are conservatively rejected and need a future joint transaction. No water or particles are consumed on refusal.

For each source, bounded breadth-first search first looks for a connected lateral exit within the target's height; only then does a fallback search consider lower and upper routes. Both explore AIR and granular cells with deterministic alternating left/right priority followed by down and up. Fixed blocks, bedrock, wood, other solid cells and world boundaries are barriers. The old block square is solid during search, not a free reservoir. The destination must be AIR outside the target. Granular cells along the path are pushed toward the destination in a virtual plan; paths through AIR remain connected. Each particle keeps its own material and immutable ore composition. The complete plan and both block areas are validated and committed as one owner-thread World transfer; no callbacks run between publication and registry update. JVM-fatal failures are outside this transaction contract.

Per block: path radius 16, at most 8,192 visits and 32,768 neighbor checks. Per tick: at most 32,768 visits and 131,072 checks; a tick-limit refusal is temporary and retried next tick. The number of source cells is at most block area; chain length is bounded by the radius, and planner work by these limits. Counters for particles are **particle shifts**, so a particle shifted more than once can contribute more than one. Cached no-space and per-block search-limit failures are retried when an examined material changes; unrelated world changes do not invalidate the cached search. On a world revision change, cache validation compares previously examined cells; this bounded per-block comparison work is not included in the planner visit/check counters and can accumulate across many blocked blocks. The cache and diagnostics are transient and MSIM remains v5.

Planning currently allocates maps and short-lived cell records on search paths, rather than in the ordinary per-cell cellular update. The headless timings below include that allocation cost; the observed variance and outliers do not rule out GC-related pauses or worse dense workloads. Further optimization requires profiling rather than assuming the current costs are negligible.

## Support and lifecycle

An exhaustive local `GRANULAR_NO_SPACE` result is not by itself support: greedy planning can fail even if a different allocation might succeed. An impassable perimeter at both sides and below the target (the block closes the top) proves insufficient capacity immediately. Otherwise a bounded, multi-source search of the original, unmodified environment must exhaust its connected region and find fewer reachable outside AIR cells than target particles. Reaching a work/radius limit does not prove this. Additionally, a granular column in the target must have a contiguous downward path through granular cells within 16 cells to either non-block solid material or a static, unpinned fixed block directly founded on non-granular solid material or the world boundary. This is checked against the current environment, not prior support state. The sufficient criterion intentionally does not classify every possible stable granular arrangement. It applies to initially STATIC and previously FALLING blocks. On confirmation the block becomes STATIC and participates in the existing support graph; supported, unpinned STATIC blocks remain eligible for ordinary mining. When the relevant cells or foundation change, support is re-evaluated and the existing fall delay applies. Search-limit, tick-limit, mixed-water and stale-plan refusals are not proof of support. A cached search-limit can remain unresolved until its examined surroundings change; a mixed target remains blocked. Consequently a previously FALLING block can remain FALLING and unmineable in an unchanged mixed or computationally unresolved configuration: no physical support is fabricated. Full-block discretization can leave an air gap even for a stable block; no visual or physical offset hides it.

## Diagnostics and F4

F3 shows cursor block ID, state, support and motion reason, work counters, the number of displaced target sources, particle shifts and mining ineligibility. The aggregate counters describe the most recent physical tick. F4's granular scene contains one particle, one layer, two layers, three layers of GRIT with two ore compositions, a dense target, a closed granular-supported stack, a narrow shaft, water and mixed water/grit. Blocks start in flight; cellular simulation can change the initial scene after the first step. Select either block size before loading it.

Focused headless verification uses `gradlew.bat test --tests miningsim.block.AtomicGranularDisplacementTest --tests miningsim.MiningInputRegressionTest`. It covers both sizes, the full target, layers, an external GRIT chain, different compositions, enclosed support, retry and tick limits, Swing mining input, and a v5 round trip followed by complete physical mining. `gradlew.bat test build` is the full regression/build command.

The former half-area budget refusal test now uses a genuinely enclosed fixture; the former granular-cross refusal is no longer valid because chains can be pushed. The 1/1 limit retry fixture now chooses a boundary matching the deterministic first direction; it still checks atomic failure, caching and retry. The F4 counter no longer expects a half-area budget refusal. The former Swing reproduction of permanently unmineable stationary FALLING blocks now checks stabilization and actual mining input; these are intentional contract changes, not evidence from a GUI run.

## Headless observations

Windows, AMD Ryzen 9 5900X, Corretto 25.0.5+10, sequential Gradle tasks; block-only timings exclude setup, warmup 20, 100 samples. Single-block worlds are 96×97; 24-block worlds are 288×97 at size 4 and 576×97 at size 8. Values are exploratory mean/p95/max milliseconds, not a 60 TPS guarantee. Particle counts below are shifts, visits/checks are totals for 100 samples. Single-operation cases have 100 attempts and 100 successes except enclosed; many cases have 2,400 attempts. All listed cases have zero budget, mixed and limit failures; enclosed has 100 or 2,400 no-space failures respectively.

The following table records the run before the final lateral-priority refinement and is retained for comparison; its counts do not describe the final algorithm.

| size | case | ms mean/p95/max | attempts/successes | shifts | visits/checks |
|---|---|---|---|---|---|
|4|1/2/3 layers|.020/.031/.071; .024/.037/.133; .027/.049/.073|100/100 each|400/1300/2100|400/800; 1700/5300; 3800/13000|
|4|dense / chain / enclosed|.024/.046/.098; .011/.024/.033; .013/.029/.045|100/100; 100/100; 100/0|2800/200/0|4900/16400; 200/500; 1600/6400|
|4|24: 1/2/3 layers|.108/.143/.175; .228/.298/.343; .258/.398/.416|2400/2400 each|9600/28800/46800|9600/21600; 38400/117600; 78000/255600|
|4|24: dense / chain / enclosed / ore|.294/.342/.395; .083/.099/.163; .080/.111/.201; .144/.166/.313|2400/2400; 2400/2400; 2400/0; 2400/2400|68400/4800/0/19200|116400/387600; 6000/18000; 38400/153600; 30000/75600|
|8|1/2/3 layers|.011/.011/.052; .018/.021/.106; .031/.034/.201|100/100 each|800/2800/5700|800/2000; 4800/16900; 15800/59500|
|8|dense / chain / enclosed|.134/.126/.957; .008/.009/.016; .012/.047/.074|100/100; 100/100; 100/0|21500/200/0|106700/417500; 200/500; 6400/25600|
|8|24: 1/2/3 layers|.256/.305/.341; .473/.598/.623; .974/1.244/1.322|2400/2400 each|19200/67200/136800|19200/50400; 114000/399600; 386400/1459200|
|8|24: dense / chain / enclosed / ore|2.182/4.260/4.377; .161/.161/1.201; .107/.111/.128; 3.192/6.173/6.208|2400/2400; 2400/2400; 2400/0; 2400/2400|519600/4800/0/124800|2562000/10020000; 6000/18000; 153600/614400; 590400/2194800|

Cached 24-block failures: size 4 .005/.007/.017 ms, size 8 .006/.006/.013; zero new attempts/visits. With a remote edit: .029/.049/.059 and .019/.020/.023, still zero new attempts/visits. M6.2c.1's remote case retried 2,400 searches; these scenes are changed, so timings are not a controlled before/after comparison. The deliberately restricted 1/1 visit/check case had 100 search-limit refusals and no success for both sizes.

`worldGenerationBenchmark`, 800×401, seed 12345, generation warmup 2/10, early 120 ticks, steady warmup 20/100: size 8 early 2.844/6.945/12.388, steady 2.042/2.109/2.250 ms; size 4 early 4.366/6.174/6.587, steady 4.895/9.110/14.778 ms. M6.2c.1 reported steady 2.057/2.166/2.254 and 4.272/4.555/6.447 respectively. The size-4 increase is disclosed; JIT, GC, timing order and OS noise prevent a causal conclusion. Rendering excluded.

After lateral-priority refinement, an intermediate world run reported size 8 early 2.976/7.156/13.664 and steady 2.026/2.136/2.617 ms; size 4 early 5.023/6.779/13.850 and steady 4.497/5.202/7.334 ms.

Final-code block benchmark, mean/p95/max ms; totals across 100 samples (A=attempts, M=successful moves, P=particle shifts, V=visits, C=checks, S=no-space, L=limit). No mixed or budget failures occurred in these cases.

| size | case | ms | A/M/P | V/C | S/L |
|---|---|---|---|---|---|
|4|layers 1/2/3|.022/.032/.158; .026/.038/.064; .022/.032/.052|100/100/900; 100/100/1700; 100/100/2600|1500/5200; 3000/9900; 5400/18800|0/0 each|
|4|dense / chain / closed|.024/.040/.103; .010/.019/.030; .013/.026/.081|100/100/3300; 100/100/200; 100/0/0|6500/22200; 200/500; 3200/12800|0/0; 0/0; 100/0|
|4|24: layers 1/2/3|.209/.355/.603; .185/.202/.241; .249/.275/.290|2400/2400/19200; 2400/2400/42000; 2400/2400/61200|31200/103200; 79200/268800; 122400/421200|0/0 each|
|4|24: dense / chain / closed / ore|.320/.351/.666; .081/.094/.213; .110/.136/.179; .135/.151/.175|2400/2400/80400; 2400/2400/4800; 2400/0/0; 2400/2400/19200|162000/559200; 6000/18000; 76800/307200; 33600/86400|0/0; 0/0; 2400/0; 0/0|
|8|layers 1/2/3|.011/.012/.016; .020/.027/.034; .030/.030/.061|100/100/2600; 100/100/5600; 100/100/9400|8400/32400; 24100/93600; 46000/179800|0/0 each|
|8|dense / chain / closed|.093/.098/.105; .006/.007/.009; .008/.008/.036|100/100/27500; 100/100/200; 100/0/0|164400/646300; 200/500; 12800/51200|0/0; 0/0; 100/0|
|8|24: layers 1/2/3|.263/.273/.298; .533/.564/.637; .755/.770/1.181|2400/2400/62400; 2400/2400/139200; 2400/2400/223200|205200/790800; 596400/2319600; 1098000/4288800|0/0 each|
|8|24: dense / chain / closed / ore|4.042/7.315/7.693; .152/.181/.214; .170/.176/.192; .614/.633/.661|2400/1900/521600; 2400/2400/4800; 2400/0/0; 2400/2400/134400|3276800/12886600; 6000/18000; 307200/1228800; 727200/2716800|0/500; 0/0; 2400/0; 0/0|

In the last dense 8×8 case, the 500 limit refusals are tick-budget deferrals: five per sample, with 19 moves in the first tick. The multi-tick focused test checks later progress. Cached 24-block failures in that run: size 4 .005/.006/.031 ms, size 8 .007/.008/.011; remote-edit cases .028/.035/.119 and .029/.051/.094, all with zero new searches.

The final-code repeat preserved all table counts and work totals. Representative mean/p95/max: 24 dense size 4 .321/.356/.415 ms, size 8 4.364/7.378/7.725; 24 ore size 4 .146/.184/.211, size 8 .615/.637/1.024; 24 cached failures .006/.006/.043 and .006/.007/.010; 24 remote-edit cases .026/.035/.077 and .024/.043/.064. The final 800×401 world run: size 8 early 2.853/6.872/12.895 and steady 1.982/2.117/2.416 ms; size 4 early 4.548/6.380/7.291 and steady 4.128/4.358/6.559 ms. These uncontrolled runs show substantial variance and cannot establish absence of regression.

An additional world run with explicit granular counters reported size 8 early 2.770/6.913/12.019 and steady 1.962/2.020/2.287 ms; size 4 early 4.897/6.529/7.257 and steady 4.618/6.221/7.856 ms. For each size, all granular totals (attempts, successes, shifts, each refusal reason, visits and checks) were zero over the first tick plus 120 early ticks and the 100 measured steady ticks. Thus this generated-world scenario measures overall simulation cost, not active granular displacement.

After the final diagnostic-counter change, another sequential repeat gave 24 dense blocks size 4 .320/.351/.666 and size 8 4.042/7.315/7.693 ms; all attempts, successes, shifts and work totals matched the preceding run. Cached 24-block cases were .005/.005/.013 and .006/.006/.009; remote-edit cases .025/.031/.054 and .027/.058/.092, with zero attempts, shifts, failures, visits and checks. The 800×401 world measured size 8 early 2.795/6.943/12.147, steady 1.951/1.994/2.041; size 4 early 4.615/6.382/12.033, steady 4.138/4.238/5.551 ms. All granular counters were again zero in the generated-world measurement windows.

## Manual acceptance (user only)

Repeat key cases with both sizes. Use B/PEN for exact 1-, 2- and 3-cell layers, N for steps, F3 for reasons, F9 for ore. Reset F4 between cases because particles settle.

1. Drop onto one layer, then two, then three: expect a full block step when connected lateral space exists, with no lost matter. Gaps are allowed where a full step is blocked.
2. Drop onto a loose spoil pile: expect side displacement when routes exist; cellular movement may rearrange it.
3. Repeat beside a side wall: particles must use accessible routes, not cross the wall or block.
4. Close a narrow shaft and fill its bottom: no matter may disappear; a founded no-space result may stabilize the block with an air gap.
5. Inspect F3, mine the stabilized lower block, then an upper block it supports: ordinary work/cracks and same-rock GRIT are expected; genuinely falling or unsupported blocks remain ineligible.
6. Remove the granular foundation and step through the fall delay: expect support loss and renewed falling if a full move is possible. Restore foundation and check stabilization again.
7. Mine the lower block of a rock construction: inspect resulting same-rock GRIT and subsequent collapse; compare both block sizes.
8. Use F9/F3 on distinct ore-bearing GRIT before and after displacement and mining: individual compositions must survive; no averaging.
9. Compare pure water displacement with mixed water/grit: water-only behavior remains, mixed is conservatively blocked without loss.
10. Save/load the mixed world and repeat support/mining checks after ticks; inspect both block sizes.
11. Generate and excavate several seeded worlds, checking support, tools and responsiveness. BRUSH/PEN, MINING cursor, cracks, pause and single-step remain available.

The agent did not launch the GUI and does not claim user acceptance.
