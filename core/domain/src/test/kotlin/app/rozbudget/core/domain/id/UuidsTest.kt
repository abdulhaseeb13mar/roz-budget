package app.rozbudget.core.domain.id

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.util.UUID

class UuidsTest {
    @Test fun `v7 has version 7 and sorts by time`() {
        val early = Uuids.v7(Instant.parse("2026-01-01T00:00:00Z"))
        val late = Uuids.v7(Instant.parse("2026-12-17T10:00:00Z"))
        assertThat(UUID.fromString(early).version()).isEqualTo(7)
        assertThat(UUID.fromString(early).variant()).isEqualTo(2)
        assertThat(early < late).isTrue()
        assertThat(Uuids.v7()).isNotEqualTo(Uuids.v7())
    }
}
