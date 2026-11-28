package com.gpsswitch.locationchanger.domain.model

/** What the simulation is doing right now. */
sealed interface SimulationState {
    data object Idle : SimulationState
    data class Running(val place: Place, val startedAt: Long) : SimulationState
}
