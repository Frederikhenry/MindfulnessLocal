package bo.com.fdx.mindfulnesslocal.domain.time

import java.time.Instant

fun interface TimeProvider {
    fun now(): Instant
}
