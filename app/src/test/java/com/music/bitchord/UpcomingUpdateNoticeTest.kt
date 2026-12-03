package com.music.bitchord

import com.music.bitchord.data.UpcomingUpdateNotice
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpcomingUpdateNoticeTest {

    @Test
    fun appliesOnlyToTheAnnouncingVersion() {
        assertTrue(UpcomingUpdateNotice.appliesTo("1.8.7"))
        assertTrue(UpcomingUpdateNotice.appliesTo("1.8.7-beta"))
        assertFalse(UpcomingUpdateNotice.appliesTo("1.8.6"))
        assertFalse(UpcomingUpdateNotice.appliesTo("1.8.70"))
        assertFalse(UpcomingUpdateNotice.appliesTo("1.9.0"))
    }

    @Test
    fun showsAfterAnUpdateNotAfterANewInstall() {
        assertTrue(UpcomingUpdateNotice.isUpdate(firstInstallTime = 1_000L, lastUpdateTime = 5_000L))
        assertFalse(UpcomingUpdateNotice.isUpdate(firstInstallTime = 1_000L, lastUpdateTime = 1_000L))
    }
}
