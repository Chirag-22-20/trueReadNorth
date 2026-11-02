package com.sujanix.truereadlink.ui.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A new visit (or a reopened billing screen) must search for a fresh location. */
class LocationTrackerTest {

    @Test fun keepsSearchingForTheSameConsumer() =
        assertTrue(LocationTracker.keepCurrentSearch("2151", "2151", searching = true, best = Float.MAX_VALUE))

    @Test fun sameConsumerWithGoodFixIsKeptWithinOneVisit() =
        assertTrue(LocationTracker.keepCurrentSearch("2151", "2151", searching = false, best = 12f))

    @Test fun otherConsumerStartsANewSearch() =
        assertFalse(LocationTracker.keepCurrentSearch("2151", "2152", searching = false, best = 12f))

    @Test fun afterForgetTheSameConsumerIsSearchedAgain() {
        LocationTracker.forget()
        assertNull(LocationTracker.trackedConsumer)
        assertFalse(LocationTracker.keepCurrentSearch(LocationTracker.trackedConsumer, "2151", searching = false, best = 12f))
    }
}
