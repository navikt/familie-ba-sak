package no.nav.familie.ba.sak.kjerne.behandling.settpåvent

import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagSettPåVent
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDate

class SettPåVentControllerTest {
    private val tilgangService = mockk<TilgangService>()
    private val settPåVentService = mockk<SettPåVentService>()

    private val settPåVentController =
        SettPåVentController(
            tilgangService = tilgangService,
            settPåVentService = settPåVentService,
            utvidetBehandlingService = mockk(),
        )

    private val behandling = lagBehandling()

    @BeforeEach
    fun setUp() {
        justRun { tilgangService.validerTilgangTilBehandling(any(), any()) }
        justRun { tilgangService.verifiserHarTilgangTilHandling(any(), any()) }
    }

    @Nested
    inner class HentAktivSettPåVentPåBehandling {
        @Test
        fun `skal returnere frist og årsak når behandlingen er satt på vent`() {
            // Arrange
            val frist = LocalDate.of(2027, 1, 15)
            val settPåVent =
                lagSettPåVent(
                    behandling = behandling,
                    frist = frist,
                    årsak = SettPåVentÅrsak.AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING,
                )
            every { settPåVentService.finnAktivSettPåVentPåBehandling(behandlingId = behandling.id) } returns settPåVent

            // Act
            val respons = settPåVentController.hentAktivSettPåVentPåBehandling(behandling.id)

            // Assert
            val settPåVentDto = respons.body?.data
            assertThat(settPåVentDto?.frist).isEqualTo(frist)
            assertThat(settPåVentDto?.årsak).isEqualTo(SettPåVentÅrsak.AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING)
        }

        @Test
        fun `skal returnere null når behandlingen ikke er satt på vent`() {
            // Arrange
            every { settPåVentService.finnAktivSettPåVentPåBehandling(behandlingId = behandling.id) } returns null

            // Act
            val respons = settPåVentController.hentAktivSettPåVentPåBehandling(behandling.id)

            // Assert
            assertThat(respons.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
            assertThat(respons.body?.data).isNull()
        }

        @Test
        fun `skal kreve veilederrolle og tilgang til behandlingen`() {
            // Arrange
            every { settPåVentService.finnAktivSettPåVentPåBehandling(behandlingId = behandling.id) } returns null

            // Act
            settPåVentController.hentAktivSettPåVentPåBehandling(behandling.id)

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
                    handling = "hente ventefrist og venteårsak på behandling",
                )
            }
        }
    }
}
