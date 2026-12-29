package com.wedledger.core.common

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Qualifier

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class IoDispatcher

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class DefaultDispatcher

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ApplicationScope

/** The clock behind an interface, so everything that depends on the date can be tested. */
interface TimeSource {
    fun nowMillis(): Long

    fun today(): LocalDate

    fun zone(): ZoneId
}

class SystemTimeSource(private val clock: Clock = Clock.systemDefaultZone()) : TimeSource {
    override fun nowMillis(): Long = clock.millis()

    override fun today(): LocalDate = LocalDate.now(clock)

    override fun zone(): ZoneId = clock.zone
}
