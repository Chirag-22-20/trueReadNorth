package com.sujanix.truereadlink.ui.status

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sujanix.truereadlink.data.model.StatusAbnormality
import com.sujanix.truereadlink.session.ConsumerSession
import com.sujanix.truereadlink.ui.viewmodel.StatusViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Door Locked / Meter Defective reasons are exactly the old app's dataList() (given by the
 * user on 2 Nov 2026): same category, title, value sent and id, same order, for both statuses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OldAbnormalitiesTest {

    private val oldDataList = listOf(
        StatusAbnormality("Meter", "Inside the Premises", "Meter Shifting to Doorbell Loc", 2),
        StatusAbnormality("Meter", "On Height", "Meter On Height", 3),
        StatusAbnormality("Meter", "Dirty", "Dirty Meter", 4),
        StatusAbnormality("Meter", "Broken", "Meter Broken/Seal", 5),
        StatusAbnormality("Meter", "Broken Seal", "Meter Broken/Seal", 6),
        StatusAbnormality("Meter", "No Meter", "No Meter", 7),
        StatusAbnormality("Meter", "Bypass", "Meter Bypass", 8),
        StatusAbnormality("Meter", "Electro-Mechanical", "Electro-Mechanical Meter", 8),
        StatusAbnormality("Meter", "Serial Mismatch", "Meter Number Mismatch", 9),
        StatusAbnormality("Meter", "Digits Mismatch", "Mtr. Digit Mismatch", 10),
        StatusAbnormality("Suspected", "Theft", "Theft", 11),
        StatusAbnormality("Suspected", "Faulty", "Suspected Faulty", 12),
        StatusAbnormality("Consumer", "Refused Reading", "Reading Refused by Consumer", 13),
        StatusAbnormality("Consumer", "Untraceable", "Consumer Not Traceable", 14),
        StatusAbnormality("Consumer", "Category Mismatch", "Category Mismatch", 15),
    )

    private val vm = StatusViewModel(ConsumerSession(ApplicationProvider.getApplicationContext())) { null }

    @Test fun reasonsAreTheOldList() = assertEquals(oldDataList, vm.getAbnormalities())

    @Test fun sheetShowsTheOldListForBothStatuses() =
        assertEquals(oldDataList, StatusRules.specialReasons(vm.getAbnormalities()))
}
