package no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode

import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import no.nav.familie.ba.sak.datagenerator.lagUtbetalingsperiode
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class UtbetalingsperiodeControllerTest {
    private val vedtaksperiodeService = mockk<VedtaksperiodeService>()
    private val tilgangService = mockk<TilgangService>()

    private val utbetalingsperiodeController =
        UtbetalingsperiodeController(
            vedtaksperiodeService = vedtaksperiodeService,
            tilgangService = tilgangService,
        )

    private val behandlingId = 1L

    @BeforeEach
    fun setUp() {
        justRun { tilgangService.validerTilgangTilBehandling(any(), any()) }
        justRun { tilgangService.verifiserHarTilgangTilHandling(any(), any()) }
    }

    @Nested
    inner class HentUtbetalingsperioder {
        @Test
        fun `skal returnere utbetalingsperiodene på behandlingen`() {
            // Arrange
            val utbetalingsperioder = listOf(lagUtbetalingsperiode())
            every { vedtaksperiodeService.hentUtbetalingsperioderForBehandling(behandlingId = behandlingId) } returns utbetalingsperioder

            // Act
            val respons = utbetalingsperiodeController.hentUtbetalingsperioder(behandlingId)

            // Assert
            assertThat(respons.body?.data).isEqualTo(utbetalingsperioder)
        }
    }
}
