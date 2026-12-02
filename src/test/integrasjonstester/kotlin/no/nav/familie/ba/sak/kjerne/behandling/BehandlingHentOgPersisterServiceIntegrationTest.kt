package no.nav.familie.ba.sak.kjerne.behandling

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakStatus
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class BehandlingHentOgPersisterServiceIntegrationTest(
    @param:Autowired private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    @param:Autowired private val fagsakService: FagsakService,
) : AbstractSpringIntegrationTest() {
    @Test
    fun `skal hente aktiv fødselsnummere`() {
        // Arrange
        val fødselsnummere = listOf(randomFnr(), randomFnr())
        val fagsak1 = fagsakService.hentEllerOpprettFagsakForPersonIdent(fødselsnummere[0])
        fagsakService.oppdaterStatus(fagsak1, FagsakStatus.LØPENDE)
        val behandling1 = behandlingHentOgPersisterService.lagreEllerOppdater(lagBehandlingUtenId(fagsak1), false)

        val fagsak2 = fagsakService.hentEllerOpprettFagsakForPersonIdent(fødselsnummere[1])
        fagsakService.oppdaterStatus(fagsak2, FagsakStatus.LØPENDE)
        val behandling2 = behandlingHentOgPersisterService.lagreEllerOppdater(lagBehandlingUtenId(fagsak2), false)

        // Act
        val aktivFødselsnummere =
            behandlingHentOgPersisterService.hentAktivtFødselsnummerForBehandlinger(
                listOf(
                    behandling1.id,
                    behandling2.id,
                ),
            )

        // Assert
        assertEquals(fødselsnummere[0], aktivFødselsnummere[behandling1.id])
        assertEquals(fødselsnummere[1], aktivFødselsnummere[behandling2.id])
    }

    @Test
    fun `skal hente status på behandling`() {
        // Arrange
        val fnr = randomFnr()
        val fagsak1 = fagsakService.hentEllerOpprettFagsakForPersonIdent(fnr)
        val behandling1 = behandlingHentOgPersisterService.lagreEllerOppdater(lagBehandlingUtenId(fagsak1), false)

        // Act & Assert
        assertThat(behandlingHentOgPersisterService.hentStatus(behandling1.id)).isEqualTo(behandling1.status)
    }
}
