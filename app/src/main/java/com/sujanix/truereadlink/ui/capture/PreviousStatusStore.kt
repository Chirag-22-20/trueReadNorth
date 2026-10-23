package com.sujanix.truereadlink.ui.capture

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Each consumer's previous billing status ("Passed" / "Failed") from cons_prev_status_check.
 *
 * The check takes about 2 s. The status used to be passed to a reading screen as a navigation
 * argument at the moment it opened, so opening kWh before the answer arrived froze it as ""
 * and Edit (which needs "Failed" for kWh / kVAh) never unlocked on that visit. Screens now
 * observe this store and pick the status up whenever it arrives.
 */
@Singleton
class PreviousStatusStore @Inject constructor() {
    private val statuses = MutableStateFlow<Map<String, String>>(emptyMap())

    fun publish(consumerNo: String, status: String) {
        if (consumerNo.isBlank() || status.isBlank()) return
        statuses.update { it + (consumerNo to status) }
    }

    fun current(consumerNo: String): String = statuses.value[consumerNo].orEmpty()

    fun observe(consumerNo: String): Flow<String> =
        statuses.map { it[consumerNo].orEmpty() }.filter { it.isNotBlank() }.distinctUntilChanged()
}
