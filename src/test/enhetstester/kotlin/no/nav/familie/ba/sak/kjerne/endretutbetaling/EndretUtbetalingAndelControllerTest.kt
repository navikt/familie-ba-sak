package no.nav.familie.ba.sak.kjerne.endretutbetaling

import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagEndretUtbetalingAndelDto
import no.nav.familie.ba.sak.datagenerator.lagEndretUtbetalingAndelMedAndelerTilkjentYtelse
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.ekstern.restDomene.EndretUtbetalingAndelDto
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.beregning.domene.AndelerTilkjentYtelseOgEndreteUtbetalingerService
import no.nav.familie.ba.sak.kjerne.strengtfortrolig.StrengtFortroligService
import no.nav.familie.ba.sak.kjerne.strengtfortrolig.StrengtFortroligService.Companion.SKJERMET_BARN
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class EndretUtbetalingAndelControllerTest {
    private val tilgangService = mockk<TilgangService>()
    private val behandlingHentOgPersisterService = mockk<BehandlingHentOgPersisterService>()
    private val andelerTilkjentYtelseOgEndreteUtbetalingerService = mockk<AndelerTilkjentYtelseOgEndreteUtbetalingerService>()
    private val strengtFortroligService = mockk<StrengtFortroligService>()

    private val endretUtbetalingAndelController =
        EndretUtbetalingAndelController(
            endretUtbetalingAndelService = mockk(),
            tilgangService = tilgangService,
            behandlingHentOgPersisterService = behandlingHentOgPersisterService,
            utvidetBehandlingService = mockk(),
            tilbakestillBehandlingTilBehandlingsresultatService = mockk(),
            andelerTilkjentYtelseOgEndreteUtbetalingerService = andelerTilkjentYtelseOgEndreteUtbetalingerService,
            strengtFortroligService = strengtFortroligService,
        )

    private val behandling = lagBehandling()

    @BeforeEach
    fun setUp() {
        justRun { tilgangService.validerTilgangTilBehandling(any(), any()) }
        justRun { tilgangService.verifiserHarTilgangTilHandling(any(), any()) }
        every { behandlingHentOgPersisterService.hent(behandling.id) } returns behandling
    }

    @Nested
    inner class HentEndretUtbetalingAndelerPåBehandling {
        @Test
        fun `skal mappe endrede utbetalingsandeler til dto og returnere dem anonymisert`() {
            // Arrange
            val barnAktør = randomAktør()
            every { andelerTilkjentYtelseOgEndreteUtbetalingerService.finnEndreteUtbetalingerMedAndelerTilkjentYtelse(behandling.id) } returns
                listOf(
                    lagEndretUtbetalingAndelMedAndelerTilkjentYtelse(
                        id = 1,
                        behandlingId = behandling.id,
                        aktører = setOf(barnAktør),
                    ),
                )

            val mappedeEndretUtbetalingAndeler = slot<List<EndretUtbetalingAndelDto>>()
            val anonymiserteEndretUtbetalingAndeler =
                listOf(lagEndretUtbetalingAndelDto(id = 1, personIdenter = listOf("$SKJERMET_BARN 1")))
            every {
                strengtFortroligService.anonymiserEndretUtbetalingAndeler(capture(mappedeEndretUtbetalingAndeler), behandling.fagsak)
            } returns anonymiserteEndretUtbetalingAndeler

            // Act
            val respons = endretUtbetalingAndelController.hentEndretUtbetalingAndelerPåBehandling(behandling.id)

            // Assert
            val mappetEndretUtbetalingAndel = mappedeEndretUtbetalingAndeler.captured.single()
            assertThat(mappetEndretUtbetalingAndel.id).isEqualTo(1)
            assertThat(mappetEndretUtbetalingAndel.personIdenter).containsExactly(barnAktør.aktivFødselsnummer())

            assertThat(respons.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
            assertThat(respons.body?.data).isEqualTo(anonymiserteEndretUtbetalingAndeler)
        }

        @Test
        fun `skal returnere tom liste når behandlingen ikke har endrede utbetalingsandeler`() {
            // Arrange
            every { andelerTilkjentYtelseOgEndreteUtbetalingerService.finnEndreteUtbetalingerMedAndelerTilkjentYtelse(behandling.id) } returns emptyList()
            every { strengtFortroligService.anonymiserEndretUtbetalingAndeler(emptyList(), behandling.fagsak) } returns emptyList()

            // Act
            val respons = endretUtbetalingAndelController.hentEndretUtbetalingAndelerPåBehandling(behandling.id)

            // Assert
            assertThat(respons.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
            assertThat(respons.body?.data).isEmpty()
        }

        @Test
        fun `skal kreve veilederrolle og tilgang til behandlingen`() {
            // Arrange
            every { andelerTilkjentYtelseOgEndreteUtbetalingerService.finnEndreteUtbetalingerMedAndelerTilkjentYtelse(behandling.id) } returns emptyList()
            every { strengtFortroligService.anonymiserEndretUtbetalingAndeler(emptyList(), behandling.fagsak) } returns emptyList()

            // Act
            endretUtbetalingAndelController.hentEndretUtbetalingAndelerPåBehandling(behandling.id)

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
                    handling = "hente endrede utbetalingsperioder",
                )
            }
        }
    }
}
