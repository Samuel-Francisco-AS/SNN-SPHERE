# Spatial memory motor bridge — Runtime integration

## Decision and status

The two-dimensional gain-surface experiment (16 paired seeds, 15 gain/scale pairs, ACTIVE/FROZEN/DISABLED) showed that the contextual memory gradient changes spatial occupancy consistently. A conservative operating point was selected for the first Runtime integration:

- maximum bias magnitude: 0.16
- gradient probe distance: 0.02
- gradient scale: 0.20
- influence mode: ACTIVE

At this point the setting is an experimental starting point, not a validated optimum. The paired causal acceptance experiment must use this same operating point; it must not silently use a more aggressive calibration point. At this operating point, the isolated controller increased preferred-region occupancy by about 5.5 percentage points versus DISABLED while retaining about 7.3 mean midline transitions versus 7.4 in the disabled condition. The 0.30 gain settings produced substantially stronger occupancy concentration and fewer transitions, so they were not selected.

## Calibration-to-causal consistency correction

The first execution of `SpatialMemoryMotorCausalExperimentTest` used a different, substantially stronger setting (maximum bias 0.30, gradient scale 0.12) than the selected Runtime setting (0.16, 0.20). Seed 98612 in ACTIVE remained in the positive half for 96.54% of samples, crossed the midline once, and had a mean bias magnitude of 0.275 while still moving for 100% of samples. This is spatial over-concentration, not locomotor collapse. The causal test configuration has therefore been aligned to 0.16/0.20. Its per-seed exploration criteria remain unchanged; the experiment must demonstrate that the selected setting preserves exploration rather than relaxing the acceptance threshold.

## Runtime change

The Android Runtime now composes commands in this order:

1. Neural actor output at 65%.
2. Goal-free exploratory command at 35%.
3. A bounded contextual-memory gradient added to that combined baseline.
4. Final vector magnitude clamped to 1.0.

The bridge reads the existing session-local `SpatialExperienceMemory` at the current Sphere position and simulation time. It does not create experiences, change Beacon contact semantics, modify SNN synaptic weights, or persist its own memory. The experience ledger remains session-local and is lost when the Runtime session is recreated.

The Runtime diagnostic line now reports `memoryMotorBias`, its magnitude, and `memoryInfluenceMode` alongside the existing neural, exploration, and final motor commands. This is intended to make the causal contribution observable rather than infer it from occupancy alone.

## Automated validation — 2026-12-03

After aligning the causal experiment to the selected Runtime operating point (0.16 maximum bias, 0.20 gradient scale, 0.02 probe distance), the user ran:

- `./gradlew :core:domain:test --tests dev.snnsphere.domain.SpatialMemoryMotorCausalExperimentTest` — BUILD SUCCESSFUL.
- `./gradlew :core:domain:test` — BUILD SUCCESSFUL.

The per-seed exploration and locomotion acceptance criteria were not relaxed. This closes the automated domain-test gate for the isolated causal bridge at the selected configuration. It does not establish live-SNN behavioral acquisition, behavioral reversal, or persistent memory.

## Required validation

The integration is not considered accepted until the following are checked on the same Runtime build and comparable initial conditions:

- Domain tests for the memory bridge and its conservative gain calibration pass.
- Android debug compilation succeeds.
- The Sphere continues moving with no Beacon experiences; memory bias should remain zero.
- Positive and negative contacts produce a spatially directed bias consistent with the recorded contextual evidence.
- With memory disabled, the bias is exactly zero and baseline neural/exploratory locomotion remains.
- With memory active, preference acquisition is gradual and does not collapse transitions, path length, or movement.
- Repeated negative experience can reverse or reduce a previously positive spatial bias; a single event must not cause an abrupt switch.
- Removing or deactivating Beacons does not erase already recorded session experiences.
- Diagnostics show the memory vector separately from the neural and exploratory components.

## Interpretation limits

The gain-surface experiment used an exploratory controller and SphereMotor with neural drive held at zero. It demonstrated a causal memory-to-motor path in isolation, not behavior with the live SNN. The Runtime integration is the first combined test. It does not establish synaptic learning, durable memory across process/session restoration, or H1 acceptance.

ACTIVE and FROZEN were nearly indistinguishable in the gain-surface experiment. Therefore, this integration must not be presented as evidence that recency weighting has a demonstrated behavioral effect. That question remains open for a targeted experiment.

## Final mobile outcome — 2026-12-03: approach rejected

The maintainer performed a qualitative closed-loop observation on the Moto G06 using the Runtime integration:

- The Sphere showed sustained movement during approximately the first 30 seconds before Beacon placement.
- After a positive Beacon was placed in a corner of the habitat, the Sphere did not show reliable attraction toward it. The maintainer instead perceived avoidance of the positive Beacon.
- A similar avoidance-like response was observed with a negative Beacon; the response to the positive Beacon appeared stronger.
- After the Beacon interaction, the Sphere's movement appeared to become excessively concentrated around that location, described by the maintainer as becoming "addicted" to the position.

No synchronized telemetry/log bundle or controlled trajectory measurements were supplied for this mobile observation. The avoidance and location fixation are therefore recorded as qualitative operator observations, not quantified measurements or proof of a specific neural mechanism.

### Outcome and decision

**H1 / behavioral objective: NOT ACCEPTED. This experimental approach is closed as a failure.**

The live Runtime did not demonstrate the required positive-reward attraction, reliable positive/negative valence differentiation, or healthy spatial exploration. The observed apparent avoidance of the positive Beacon and subsequent location fixation contradict the intended behavior. The isolated automated causal tests remain valid as tests of a bounded memory-to-motor mechanism under their simulated conditions, but they did not predict successful behavior with the live SNN and must not be represented as evidence of reward learning.

The implementation and experiments are retained for traceability and future analysis. They are not endorsed as the next development path. No further gain tuning or incremental rescue of this approach is planned. A future attempt should begin with a materially different approach and a fresh behavioral criterion, rather than inheriting this memory-gradient design as an assumption.

This closure does not invalidate the earlier automated test results; it distinguishes isolated mechanism validation from failure against the actual behavioral objective.
