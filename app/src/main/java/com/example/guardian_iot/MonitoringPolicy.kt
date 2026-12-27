package com.example.guardian_iot

/** Fall monitoring needs someone to tell and at least one way to tell them. */
object MonitoringPolicy {
    fun canMonitor(hasSms: Boolean, hasCall: Boolean, hasContacts: Boolean): Boolean = hasContacts && (hasSms || hasCall)

    fun channelLabel(hasSms: Boolean, hasCall: Boolean): String = when {
        hasSms && hasCall -> "SMS y llamada"
        hasSms -> "solo SMS"
        else -> "solo llamada"
    }
}
