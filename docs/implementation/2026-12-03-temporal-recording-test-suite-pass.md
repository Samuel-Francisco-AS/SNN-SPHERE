# Temporal recording test suite — validation evidence

Date: 2026-12-03

## Result

The complete `TemporalRecordingTest` class passed locally on Sam's Fedora development environment.

Command:

```bash
./gradlew :core:neural:test --tests dev.snnsphere.neural.TemporalRecordingTest --no-daemon --info
```

Observed result:

- `BUILD SUCCESSFUL in 14s`
- 6 actionable tasks: 1 executed, 5 up-to-date.
- Gradle Test Executor 1 started and finished executing tests.
- XML and HTML test reports were generated under `core/neural/build/test-results/test` and `core/neural/build/reports/tests/test`.

## Scope covered

All six tests in `TemporalRecordingTest` passed:

1. Rolling-window retention of recent state samples and spike events.
2. Explicit accounting of state-sample and event capacity loss.
3. Frozen-buffer behavior and capture resumption.
4. Validation of strictly increasing sample ticks.
5. Playback speed, direction, and seeking on the independent playback clock.
6. Scheduler capture freeze on pause and resumption without resetting ticks.

The scheduler lifecycle test had also passed in an earlier isolated run. This full-class run independently confirms the six-test suite completes successfully.

## Validation boundary

This evidence validates the `TemporalRecordingTest` class only. It does not establish that the entire `:core:neural:test` suite passes, resolve the separately observed failure in `SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest`, validate Android integration, or establish device behavior.

The temporal recording core is therefore **unit-test validated at class scope**, but broader module validation and integration/device acceptance remain pending. No APK build or device test is claimed by this record.

## Next step

Investigate the previously reported associative motor recruitment experiment failure with its exact assertion context and experimental conditions. Preserve the current passing temporal tests and do not weaken experiment expectations without evidence.


## Follow-up inspection of the unrelated experiment failure

The previously reported failure points to the assertion that every directional condition must produce a positive target-associative firing rate (`targetAssociativeHz > 0.0`). This assertion is evaluated for intact, matching-ablation, and nonmatching-ablation conditions across all paired seeds. The test separately checks structural projection counts, but does not yet print the failing seed/condition at this assertion. No experiment expectation or model behavior was changed during this inspection.

Next diagnostic action: rerun `SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest` in isolation and capture the complete failure output before changing the experiment or its assertions.


## Isolated reproduction of the associative experiment failure

Sam reran the experiment in isolation:

```bash
./gradlew :core:neural:test \
  --tests 'dev.snnsphere.neural.SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest' \
  --no-daemon --info
```

Observed result: one test completed and failed in 19 seconds. The failure is reproducible independently of the temporal recording test class.

The failing source assertion at line 99 is `row.targetAssociativeHz > 0.0`. The assertion is applied to every directional observation across intact, matching-ablation, and nonmatching-ablation conditions. The preceding sensory assertion is separate and was not reported as the failing line.

This identifies the failed invariant but not yet the failing seed/direction/condition. The experiment writes its CSV artifacts only after the assertions, so the failure may occur before those reports are emitted.

Next diagnostic: add assertion messages containing seed, condition ID, direction, target associative rate, sensory/associative spike totals, and first associative tick, then rerun this test in isolation. Do not change topology, stimulus current, simulation duration, seed set, or expected positive-rate invariant until the failing observation is identified.


## Diagnostic assertion update

The assertion block in `SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest.kt` was updated remotely on `feat/neural-observatory-2d` to include failure messages for both sensory recruitment and target-associative recruitment. The associative diagnostic reports seed, condition ID, direction, target associative rate, sensory and total associative spike counts, and first associative tick.

This is a diagnostic-only test change. No model dynamics, topology, stimulus parameters, recording duration, seed set, or pass/fail expectations were changed.

Commit: `4e0da72faa9ae6979e4a97733f3e4d99cbdd961a`.

Pending: pull the branch locally and rerun the isolated experiment to identify the failing observation.


## Kotlin assertion API correction

The first remote diagnostic edit used trailing lambda messages with `assertTrue(actual)`, which did not match the Kotlin test assertion overloads used by this module. The compiler reported errors at lines 98 and 104 before the experiment could run.

Corrected both assertions to pass the diagnostic as the explicit second argument: `assertTrue(condition, message)`. The conditions and experimental expectations remain unchanged.

Correction commit: `c18d7955c91d727cb6a9f60bd511e79a6fb02cc6`.

Pending: pull the correction and rerun the isolated experiment. No test execution is claimed for this remote edit.


## Diagnostic experiment rerun

After correcting the Kotlin assertion calls, the isolated experiment compiled and executed. Sam reported one failed test in 21 seconds, at the target-associative activity assertion (line 105 in the corrected file). The abbreviated Gradle output did not include the assertion message, so the failing seed, condition, direction, and observed activity values are not yet known.

No model or experimental parameters have been changed. Next step is to retrieve the full assertion message from the generated JUnit XML report before investigating the failing condition.


## Harness audit after diagnostic failure

The JUnit report identified the first failing row as seed `98201`, condition `LEFT_INTACT`: 167 sensory spikes, zero associative spikes, and no first associative tick.

Inspection found a harness inconsistency: `BeaconSensorEncoder.encode()` is stateful and accumulates fractional neuron recruitment across calls, but the selective-ablation experiment called it only once before the 500-step recording window and reused that initial target set at every step. The existing `Sphere500BeaconEvokedPropagationExperimentTest` correctly invokes the encoder on each simulation step. Freezing the first output can under-recruit the intended directional channel and makes the selective-ablation harness inconsistent with the encoder's temporal contract.

The selective-ablation test was corrected to call `encoder.encode()` on each recording step, matching the established Beacon propagation harness. The stimulus remains a one-step 32 nA current pulse per simulation step, and the network/topology/seed/recording duration and pass criteria remain unchanged. This is a harness correction, not a neural-dynamics change.

Commit: `28e908c77d81215f7e757ecae0cb9d8c6c749461`.

Pending: rerun the isolated experiment. This diagnosis is a plausible explanation for under-recruitment, not yet a confirmed explanation of the zero associative response; the new run must establish whether the correction restores propagation.


## Selective-ablation experiment passes after harness correction

Sam reran the isolated test after commit `28e908c` updated the Beacon encoder to be evaluated on every recording step.

Command:
```bash
./gradlew :core:neural:test \
  --tests 'dev.snnsphere.neural.SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest' \
  --no-daemon
```

Observed result: `BUILD SUCCESSFUL in 21s` (6 actionable tasks: 2 executed, 4 up-to-date). The experiment now completes with its existing assertions, including positive sensory and target-associative activity for every directional observation.

Interpretation: this confirms the test harness correction removed the previously observed failure. It does not by itself establish the magnitude or quality of directional selectivity, nor does it validate the full neural test suite. The generated experiment report should be inspected before drawing stronger conclusions.

Validation performed by Sam on Fedora on 2026-12-03. No full-suite pass or APK build is claimed.


## Quantitative review of the natural Beacon selective-ablation report

Sam supplied the generated summary CSV from the isolated experiment on 2026-12-03:

`core/neural/build/reports/experiments/sensorimotor-natural-beacon-associative-motor-selective-ablation.csv`

The report contains 8 paired seeds (98201–98208), 4 directions, and 3 structural conditions per direction, plus a no-Beacon control: 32 directional observations.

### Observed outcomes

- Every directional observation recorded exactly 535 sensory spikes.
- All eight no-Beacon controls recorded zero sensory, associative, and motor spikes.
- Matching associative-to-motor projection counts were 880 for LEFT/RIGHT and 856 for UP/DOWN in intact and nonmatching-ablation conditions; they were zero in every matching-ablation condition.
- Across the 32 directional observations, intact conditions produced 177 motor spikes in total.
- Matching-ablation conditions produced 0 motor spikes in all 32 observations.
- Nonmatching-ablation conditions preserved the exact intact motor-spike total (177), observation by observation.
- Off-target motor spikes were zero in every reported condition.
- In the cases where intact conditions produced motor activity, matching ablation removed it and nonmatching ablation preserved it.

### Interpretation

The unchanged associative activity across intact, matching-ablation, and nonmatching-ablation rows is expected: the intervention removes the associative-to-motor projection, not the sensory-to-associative input. The experiment's `targetAssociativeHz` measures firing within the directional associative population; it is not expected to fall when only its outgoing motor projection is removed.

The report therefore provides strong evidence, within this harness and these tested seeds, that observed target motor recruitment depends on the matching associative-to-motor projection. The nonmatching-ablation comparison supports pathway specificity, while zero off-target motor spikes supports directional isolation under these conditions.

This is not evidence that all four directions reliably produce motor activity: only 14 of the 32 intact directional observations had nonzero target motor spikes. The experiment establishes conditional projection dependence when motor recruitment occurs, not robust motor recruitment across seeds/directions, nor successful physical movement or closed-loop behavior. The test's existing pass criteria only require positive associative activity and structural projection invariants; the motor result is quantitative report evidence, not a newly enforced assertion.

### Validation boundary and next investigation

This report review does not establish a full `:core:neural:test` suite pass, Android integration, device behavior, or temporal-observatory Stage 2 acceptance. No APK build or device test is claimed.

A follow-up experiment should investigate why motor recruitment is intermittent across seeds/directions while preserving the demonstrated matching-projection dependency. Use the step-level CSV to inspect timing and consistency of associative-to-motor recruitment; do not tune dynamics or weaken the current ablation comparison without new evidence.

Report supplied and reviewed by Sam on Fedora, 2026-12-03.
