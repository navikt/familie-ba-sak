package no.nav.familie.ba.sak.kjerne.totrinnskontroll

import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.kjerne.totrinnskontroll.domene.Totrinnskontroll
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class TotrinnskontrollControllerTest {
    private val tilgangService = mockk<TilgangService>()
    private val totrinnskontrollService = mockk<TotrinnskontrollService>()

    private val totrinnskontrollController =
        TotrinnskontrollController(
            tilgangService = tilgangService,
            totrinnskontrollService = totrinnskontrollService,
        )

    private val behandling = lagBehandling()
    private val totrinnskontroll =
        Totrinnskontroll(
            behandling = behandling,
            saksbehandler = "Saksbehandler Saksbehandlersen",
            saksbehandlerId = "Z123456",
            beslutter = "Beslutter Besluttersen",
            beslutterId = "Z654321",
        )

    @BeforeEach
    fun setUp() {
        justRun { tilgangService.validerTilgangTilBehandling(any(), any()) }
        justRun { tilgangService.verifiserHarTilgangTilHandling(any(), any()) }
    }

    @Nested
    inner class HentTotrinnskontrollPåBehandling {
        @Test
        fun `skal returnere totrinnskontrollen på behandlingen`() {
            // Arrange
            every { totrinnskontrollService.hentAktivForBehandling(behandlingId = behandling.id) } returns totrinnskontroll

            // Act
            val respons = totrinnskontrollController.hentTotrinnskontrollPåBehandling(behandling.id)

            // Assert
            val totrinnskontrollDto = respons.body?.data
            assertThat(totrinnskontrollDto?.saksbehandler).isEqualTo(totrinnskontroll.saksbehandler)
            assertThat(totrinnskontrollDto?.saksbehandlerId).isEqualTo(totrinnskontroll.saksbehandlerId)
            assertThat(totrinnskontrollDto?.beslutter).isEqualTo(totrinnskontroll.beslutter)
            assertThat(totrinnskontrollDto?.godkjent).isFalse()
        }

        @Test
        fun `skal returnere null når behandlingen ikke har totrinnskontroll`() {
            // Arrange
            every { totrinnskontrollService.hentAktivForBehandling(behandlingId = behandling.id) } returns null

            // Act
            val respons = totrinnskontrollController.hentTotrinnskontrollPåBehandling(behandling.id)

            // Assert
            assertThat(respons.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
            assertThat(respons.body?.data).isNull()
        }

        @Test
        fun `skal kreve veilederrolle og tilgang til behandlingen`() {
            // Arrange
            every { totrinnskontrollService.hentAktivForBehandling(behandlingId = behandling.id) } returns null

            // Act
            totrinnskontrollController.hentTotrinnskontrollPåBehandling(behandling.id)

            // Assert
            verify(exactly = 1) {
                tilgangService.validerTilgangTilBehandling(
                    behandlingId = behandling.id,
                    event = AuditLoggerEvent.ACCESS,
                )
            }
            verify(exactly = 1) {
                tilgangService.verifiserHarTilgangTilHandling(
                    minimumBehandlerRolle = BehandlerRolle.VEILEDER,
                    handling = "hente totrinnskontroll",
                )
            }
        }
    }
}
