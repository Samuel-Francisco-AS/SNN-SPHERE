package dev.snnsphere.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/** Thread-safe owner of the small, user-controlled Beacon experiment. */
class BeaconExperimentController(
    private val maximumBeacons: Int = 2,
) {
    private val sequence = AtomicLong(0L)
    private val mutableBeacons = MutableStateFlow<List<StimulusBeacon>>(emptyList())
    val beacons: StateFlow<List<StimulusBeacon>> = mutableBeacons.asStateFlow()

    init {
        require(maximumBeacons > 0)
    }

    @Synchronized
    fun create(position: HabitatPoint, valence: BeaconValence, intensity: Double): StimulusBeacon {
        require(mutableBeacons.value.size < maximumBeacons) {
            "No máximo $maximumBeacons Beacons podem ficar ativos no habitat."
        }
        val beacon = StimulusBeacon(
            id = "beacon-${sequence.incrementAndGet()}",
            position = position,
            valence = valence,
            intensity = intensity,
        )
        mutableBeacons.value = mutableBeacons.value + beacon
        return beacon
    }

    @Synchronized
    fun update(beacon: StimulusBeacon) {
        require(mutableBeacons.value.any { it.id == beacon.id }) { "Beacon não encontrado." }
        mutableBeacons.value = mutableBeacons.value.map { if (it.id == beacon.id) beacon else it }
    }

    @Synchronized
    fun remove(id: String) {
        mutableBeacons.value = mutableBeacons.value.filterNot { it.id == id }
    }
}
