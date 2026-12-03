# M6.4a — Physical Material Properties

A two-dimensional cell represents 100 × 100 × 100 mm, or one litre; depth is only a calculation convention. `PhysicalMaterials` maps every `Material` explicitly to the current `SubstanceRegistry` profile, or to no substance for AIR and BEDROCK. Rock and matching grit share density; porosity and bulk expansion are not modelled. Densities are game values independent of ore composition. `MassAccounting` retains the M4 milligram contract. The historical `reference()` profile is retained for the historical rigid-body pipeline; `current()` supplies the fixed-block profile. `MaterialSample` and `MaterialForm` remain identity/form contracts, not individual cell state.

Densities in kg/m³: sand 1600, soil 1400, gravel 1700, stone 2600, granite 2700, limestone 2500, marble 2700, water 1000, wood 600. Grit inherits its rock's value. One granite cell is 2.7 kg; 4×4 and 8×8 blocks are 43.2 kg/16 L and 172.8 kg/64 L. These are game parameters, not geological measurements.

Mass and volume are derived longs in mg and mm³. Checked multiplication and addition throw `ArithmeticException` when a valid store cannot be represented; the UI displays an overflow indication rather than throwing on the EDT. Aggregate component mass uses exact `BigDecimal` milligrams, with a `BigInteger` intermediate, from existing cell·ppm sums. Ore IDs represent game ore components, not guaranteed pure chemical elements or recoverable processing output. No fraction traversal is required. MSIM v6 continues to store the underlying counts and exact compositions only; future density changes can change derived mass of old saves.

Exploratory `gradlew.bat physicalSummaryBenchmark`, Windows, Ryzen 9 5900X, Corretto 25.0.5, 20,000 warmup and 100,000 measured iterations, one process, one run: 50,000 cells in one fraction, summary 326.1 ns/op, physical 124.1 ns/op, combined 203.9 ns/op; 50,000 cells in 10,000 fractions, 138.7, 152.5 and 192.4 ns/op respectively. These noisy microbenchmarks do not establish absence of regression; there is no world in the scenario, and simulation and rendering are excluded.

## Roadmap (not implemented)

M6.4b Item Foundation → M6.4c Unified Inventory → M6.4d Inventory UI → M6.5 UI/UX Foundation → M7 Player & Tools, followed by equipment, lighting, atmosphere, transport and industry. A future unified inventory separates bulk material from ordinary item slots and stacks, retains exact ore fractions, supports common mass/volume budgets and configurable container limits, and atomic transfers. Sandbox remains unlimited. DUMP, DROP/PICK UP and PLACE are separate mechanics.

Future extensible equipment may include helmets, protective clothing, boots and gloves, backpacks, headlamps, respirators, breathing apparatus and gas cylinders, gas detectors, batteries, self-rescuers and other protective or life-support equipment. Specialized extensible slots, compatibility, installed components, individual charge, wear, breathing gas and filter life are prospective. Worn mass contributes to character load, independently of backpack contents; equipment can interact with future lighting, atmosphere, dust and ventilation. No definitive slot list is approved.

## User acceptance and independent review

M6.4a was accepted by the user: **10/10 PASS**. On 8×8, all seven material collection, granite mining, partial dumping, full dumping, re-collection, save/load, interface readability, large quantities and a procedural world passed. Granite mining on 4×4 also passed. GUI acceptance was performed by the user.

Independent static review of commit `1f79a2f69b11dfd6b6849d505853c34d93833855` found no blocking defects. No further functional or visual changes were requested.
