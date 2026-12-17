package app.spendly.core.domain.id

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.util.UUID

class UuidsTest {
    @Test fun `v5 matches the RFC example`() {
        val dns = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8")
        assertThat(Uuids.v5(dns, "www.example.com")).isEqualTo("2ed6657d-e927-568b-95e1-2665a8aea6a2")
    }

    @Test fun `v5 is deterministic and sensitive to the name`() {
        val a = Uuids.v5(Uuids.SPENDLY_NAMESPACE, "wallet|2026-12-16 20:35:57|-140.00|Pharmacy")
        val b = Uuids.v5(Uuids.SPENDLY_NAMESPACE, "wallet|2026-12-16 20:35:57|-140.00|Pharmacy")
        val c = Uuids.v5(Uuids.SPENDLY_NAMESPACE, "wallet|2026-12-16 20:35:57|-141.00|Pharmacy")
        assertThat(a).isEqualTo(b)
        assertThat(a).isNotEqualTo(c)
        assertThat(UUID.fromString(a).version()).isEqualTo(5)
    }

    @Test fun `v7 has version 7 and sorts by time`() {
        val early = Uuids.v7(Instant.parse("2026-01-01T00:00:00Z"))
        val late = Uuids.v7(Instant.parse("2026-12-17T10:00:00Z"))
        assertThat(UUID.fromString(early).version()).isEqualTo(7)
        assertThat(UUID.fromString(early).variant()).isEqualTo(2)
        assertThat(early < late).isTrue()
        assertThat(Uuids.v7()).isNotEqualTo(Uuids.v7())
    }
}
