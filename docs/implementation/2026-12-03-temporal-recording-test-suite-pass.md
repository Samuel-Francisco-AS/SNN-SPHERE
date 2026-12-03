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
