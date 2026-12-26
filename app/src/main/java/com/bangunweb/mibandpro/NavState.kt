package com.bangunweb.mibandpro

data class NavUiState(
    val active: Boolean = false,
    val arrived: Boolean = false,
    val instruction: String = "",
    val distToTurnM: Float = 0f,
    val nextInstruction: String = "",
    val remainingM: Double = 0.0,
    val remainingSec: Double = 0.0,
    val speedKmh: Float = 0f,
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val offRoute: Boolean = false,
    val mode: String = "Mobil",
    val steps: List<NavStep> = emptyList(),
    val targetIdx: Int = 1,
    val points: List<Pair<Double, Double>> = emptyList()
)

object NavState {
    private val listeners = mutableSetOf<(NavUiState) -> Unit>()

    var state: NavUiState = NavUiState()
        private set

    fun update(s: NavUiState) {
        state = s
        listeners.toList().forEach { it(s) }
    }

    fun addListener(l: (NavUiState) -> Unit) {
        listeners.add(l)
        l(state)
    }

    fun removeListener(l: (NavUiState) -> Unit) {
        listeners.remove(l)
    }
}
