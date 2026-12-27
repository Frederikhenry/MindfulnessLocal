package bo.com.fdx.mindfulnesslocal.domain.time

import java.time.Instant

object SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Instant.now()
}
