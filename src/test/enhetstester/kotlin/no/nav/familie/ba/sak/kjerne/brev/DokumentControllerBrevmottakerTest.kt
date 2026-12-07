package no.nav.familie.ba.sak.kjerne.brev

import io.mockk.Called
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import io.mockk.verifyOrder
import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagBrevmottakerDb
import no.nav.familie.ba.sak.datagenerator.lagFagsak
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.brev.domene.ManuellBrevmottaker
import no.nav.familie.ba.sak.kjerne.brev.domene.ManueltBrevRequest
import no.nav.familie.ba.sak.kjerne.brev.domene.maler.Brevmal
import no.nav.familie.ba.sak.kjerne.brev.mottaker.MottakerType
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class DokumentControllerBrevmottakerTest {
    private val fagsakService = mockk<FagsakService>(relaxed = true)
    private val behandlingService = mockk<BehandlingHentOgPersisterService>()
    private val dokumentService = mockk<DokumentService>()
    private val tilgangService = mockk<TilgangService>(relaxed = true)
    private val controller =
        DokumentController(
            fagsakService = fagsakService,
            behandlingHentOgPersisterService = behandlingService,
            dokumentService = dokumentService,
            dokumentGenereringService = mockk(),
            vedtakService = mockk(),
            tilgangService = tilgangService,
            utvidetBehandlingService = mockk(relaxed = true),
            dokumentDistribueringService = mockk(),
        )
    private val fagsak = lagFagsak()
    private val mottaker = ManuellBrevmottaker(lagBrevmottakerDb(behandlingId = 1))

    @Test
    fun `skal avvise navn med bare blanktegn før mottakerdata bygges eller brev sendes`() {
        // Arrange
        val request = brevrequest(listOf(mottaker.copy(navn = " ")))

        // Act & Assert
        assertThatThrownBy { controller.sendBrevPåFagsak(fagsak.id, request) }
            .isInstanceOf(FunksjonellFeil::class.java)
        verify(exactly = 1) { tilgangService.validerTilgangTilFagsak(fagsak.id, AuditLoggerEvent.UPDATE) }
        verify(exactly = 1) {
            tilgangService.verifiserHarTilgangTilHandling(
                minimumBehandlerRolle = BehandlerRolle.SAKSBEHANDLER,
                handling = "sende brev",
            )
        }
        verify { dokumentService wasNot Called }
        verify { fagsakService wasNot Called }
    }

    @Test
    fun `skal avvise dødsbo på fagsak før brev sendes`() {
        // Arrange
        val request = brevrequest(listOf(mottaker.copy(type = MottakerType.DØDSBO)))

        // Act & Assert
        assertThatThrownBy { controller.sendBrevPåFagsak(fagsak.id, request) }
            .isInstanceOf(FunksjonellFeil::class.java)
        verify { dokumentService wasNot Called }
    }

    @Test
    fun `skal avvise fullmektig sammen med verge før brev sendes`() {
        // Arrange
        val request = brevrequest(listOf(mottaker, mottaker.copy(type = MottakerType.VERGE)))

        // Act & Assert
        assertThatThrownBy { controller.sendBrevPåFagsak(fagsak.id, request) }
            .isInstanceOf(FunksjonellFeil::class.java)
        verify { dokumentService wasNot Called }
    }

    @Test
    fun `skal avvise to fullmektiger før brev sendes`() {
        // Arrange
        val request = brevrequest(listOf(mottaker, mottaker.copy(navn = "Annen mottaker")))

        // Act & Assert
        assertThatThrownBy { controller.sendBrevPåFagsak(fagsak.id, request) }
            .isInstanceOf(FunksjonellFeil::class.java)
        verify { dokumentService wasNot Called }
    }

    @ParameterizedTest
    @EnumSource(value = MottakerType::class, names = ["FULLMEKTIG", "VERGE"])
    fun `skal sende brev til utenlandsbruker sammen med fullmektig eller verge`(type: MottakerType) {
        // Arrange
        val utenlandsbruker =
            mottaker.copy(
                type = MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE,
                landkode = "SE",
                postnummer = "",
                poststed = "",
            )
        val request = brevrequest(listOf(utenlandsbruker, mottaker.copy(type = type)))
        klargjørFagsakutsending(request)

        // Act
        val response = controller.sendBrevPåFagsak(fagsak.id, request)

        // Assert
        assertThat(response.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
        verifyOrder {
            tilgangService.validerTilgangTilFagsak(fagsak.id, AuditLoggerEvent.UPDATE)
            tilgangService.verifiserHarTilgangTilHandling(
                minimumBehandlerRolle = BehandlerRolle.SAKSBEHANDLER,
                handling = "sende brev",
            )
            dokumentService.byggMottakerdataFraFagsak(fagsak, request)
            dokumentService.sendManueltBrev(request, null, fagsak.id)
        }
    }

    @Test
    fun `skal fortsatt tillate utsending uten manuelle mottakere`() {
        // Arrange
        val request = brevrequest(emptyList())
        klargjørFagsakutsending(request)

        // Act
        val response = controller.sendBrevPåFagsak(fagsak.id, request)

        // Assert
        assertThat(response.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
        verify(exactly = 1) { dokumentService.sendManueltBrev(request, null, fagsak.id) }
    }

    @Test
    fun `skal kontrollere tilgang til fagsak før navn valideres`() {
        // Arrange
        val avvisning = IllegalStateException("Ingen tilgang")
        every { tilgangService.validerTilgangTilFagsak(fagsak.id, AuditLoggerEvent.UPDATE) } throws avvisning
        val request = brevrequest(listOf(mottaker.copy(navn = "")))

        // Act & Assert
        assertThatThrownBy { controller.sendBrevPåFagsak(fagsak.id, request) }.isSameAs(avvisning)
        verify { dokumentService wasNot Called }
    }

    @Test
    fun `skal kontrollere saksbehandlerrolle før navn valideres`() {
        // Arrange
        val avvisning = IllegalStateException("Feil rolle")
        every {
            tilgangService.verifiserHarTilgangTilHandling(
                minimumBehandlerRolle = BehandlerRolle.SAKSBEHANDLER,
                handling = "sende brev",
            )
        } throws avvisning
        val request = brevrequest(listOf(mottaker.copy(navn = "")))

        // Act & Assert
        assertThatThrownBy { controller.sendBrevPåFagsak(fagsak.id, request) }.isSameAs(avvisning)
        verify { dokumentService wasNot Called }
    }

    @Test
    fun `skal videresende behandlingsbrev med navn på 81 tegn uten ny feltvalidering`() {
        // Arrange
        val behandling = lagBehandling(fagsak = fagsak)
        val request = brevrequest(listOf(mottaker.copy(navn = "A".repeat(81))))
        every { behandlingService.hent(behandling.id) } returns behandling
        every { dokumentService.byggMottakerdataFraBehandling(behandling, request) } returns request
        every { dokumentService.sendManueltBrev(request, behandling, fagsak.id) } just runs

        // Act
        val response = controller.sendBrev(behandling.id, request)

        // Assert
        assertThat(response.body?.status).isEqualTo(Ressurs.Status.SUKSESS)
        verify(exactly = 1) { dokumentService.sendManueltBrev(request, behandling, fagsak.id) }
    }

    private fun brevrequest(mottakere: List<ManuellBrevmottaker>) =
        ManueltBrevRequest(
            brevmal = Brevmal.INNHENTE_OPPLYSNINGER,
            manuelleBrevmottakere = mottakere,
        )

    private fun klargjørFagsakutsending(request: ManueltBrevRequest) {
        every { fagsakService.hentPåFagsakId(fagsak.id) } returns fagsak
        every { dokumentService.byggMottakerdataFraFagsak(fagsak, request) } returns request
        every { dokumentService.sendManueltBrev(request, null, fagsak.id) } just runs
    }
}
