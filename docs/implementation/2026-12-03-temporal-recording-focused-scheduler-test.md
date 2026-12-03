# Temporal recording — focused scheduler test result

**Date:** 2026-12-03  
**Branch:** `feat/neural-observatory-2d`

## Evidence supplied by Sam

The focused lifecycle test was executed with:

```bash
./gradlew :core:neural:test --tests 'dev.snnsphere.neural.TemporalRecordingTest.schedulerFreezesCaptureOnPauseAndResumesItWithoutResettingTicks' --no-daemon --info
```

Result: **BUILD SUCCESSFUL in 16s**. Gradle reported that the test executor started and finished, and generated the XML and HTML test reports.

This confirms that the scheduler lifecycle test passes in isolation, including capture start, pause/freeze, resume, and continued tick progression.

## Remaining uncertainty

A previous broader test invocation appeared to remain at two completed tests for an extended period and was interrupted. The available output does not identify the test that was active at interruption. The focused scheduler test passing means that this method has not reproduced the stall; it does not establish the cause of the earlier behavior.

## Next verification

Run the complete `TemporalRecordingTest` class using an unambiguous single-line Gradle command. Do not change implementation or classify the temporal core as accepted until the class result and the separate sensorimotor experiment failure are understood.
