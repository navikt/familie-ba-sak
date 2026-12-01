package no.nav.familie.ba.sak.kjerne.vedtak

import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagVedtakMedId
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class VedtakControllerTest {
    private val tilgangService = mockk<TilgangService>()
    private val vedtakService = mockk<VedtakService>()

    private val vedtakController =
        VedtakController(
            tilgangService = tilgangService,
            vedtakService = vedtakService,
        )

    private val behandling = lagBehandling()
    private val vedtak = lagVedtakMedId(behandling = behandling, vedtaksdato = LocalDateTime.of(2026, 1, 1, 10, 0), id = 2L)

    @BeforeEach
    fun setUp() {
        justRun { tilgangService.validerTilgangTilBehandling(any(), any()) }
        justRun { tilgangService.verifiserHarTilgangTilHandling(any(), any()) }
    }

    @Nested
    inner class HentVedtakPåBehandling {
        @Test
        fun `skal returnere aktivt vedtak på behandlingen`() {
            // Arrange
            every { vedtakService.hentAktivForBehandling(behandlingId = behandling.id) } returns vedtak

            // Act
            val respons = vedtakController.hentVedtakPåBehandling(behandling.id)

            // Assert
            assertThat(respons.body?.data?.id).isEqualTo(vedtak.id)
            assertThat(respons.body?.data?.vedtaksdato).isEqualTo(vedtak.vedtaksdato)
        }

        @Test
        fun `skal returnere null når behandlingen ikke har aktivt vedtak`() {
            // Arrange
            every { vedtakService.hentAktivForBehandling(behandlingId = behandling.id) } returns null

            // Act
            val respons = vedtakController.hentVedtakPåBehandling(behandling.id)

            // Assert
            assertThat(respons.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
            assertThat(respons.body?.data).isNull()
        }
    }
}
