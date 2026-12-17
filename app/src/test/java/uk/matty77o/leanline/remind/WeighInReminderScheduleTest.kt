package uk.matty77o.leanline.remind

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeighInReminderScheduleTest {
    @Test fun waitsUntilAFullWeekAfterLastReading() {
        assertFalse(WeighInReminderSchedule.shouldRemind(107, 101, null))
        assertTrue(WeighInReminderSchedule.shouldRemind(108, 101, null))
    }

    @Test fun doesNotRepeatWithinSevenDaysOfReminder() {
        assertFalse(WeighInReminderSchedule.shouldRemind(115, 101, 109))
        assertTrue(WeighInReminderSchedule.shouldRemind(116, 101, 109))
    }

    @Test fun newWeighInResetsTheSevenDayInterval() {
        assertFalse(WeighInReminderSchedule.shouldRemind(116, 112, 109))
    }
}
