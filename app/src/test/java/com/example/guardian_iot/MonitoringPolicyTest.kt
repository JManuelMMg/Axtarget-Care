package com.example.guardian_iot

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoringPolicyTest {
    @Test fun smsAloneIsEnoughToMonitor() = assertTrue(MonitoringPolicy.canMonitor(hasSms = true, hasCall = false, hasContacts = true))
    @Test fun callsAloneAreEnoughToMonitor() = assertTrue(MonitoringPolicy.canMonitor(hasSms = false, hasCall = true, hasContacts = true))
    @Test fun noChannelMeansNoMonitoring() = assertFalse(MonitoringPolicy.canMonitor(hasSms = false, hasCall = false, hasContacts = true))
    @Test fun noContactsMeansNoMonitoring() = assertFalse(MonitoringPolicy.canMonitor(hasSms = true, hasCall = true, hasContacts = false))
}
