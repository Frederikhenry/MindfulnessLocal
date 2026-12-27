package bo.com.fdx.mindfulnesslocal.testing.fake

import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import java.time.Instant

class FakeTimeProvider(
    var currentInstant: Instant = Instant.parse("2024-01-01T12:00:00Z"),
) : TimeProvider {
    val calls = mutableListOf<String>()

    override fun now(): Instant {
        calls += "now"
        return currentInstant
    }
}
