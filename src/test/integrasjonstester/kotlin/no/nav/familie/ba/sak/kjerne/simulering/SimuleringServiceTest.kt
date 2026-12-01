package no.nav.familie.ba.sak.kjerne.simulering

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.randomBarnFødselsdato
import no.nav.familie.ba.sak.datagenerator.randomSøkerFødselsdato
import no.nav.familie.ba.sak.fake.FakeOppdragBackendKlient
import no.nav.familie.ba.sak.fake.FakePersonopplysningerService.Companion.leggTilPersonInfo
import no.nav.familie.ba.sak.kjerne.brev.BrevmalService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.kjerne.steg.StegType
import no.nav.familie.ba.sak.kjerne.vedtak.VedtakService
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.VedtaksperiodeService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.VilkårsvurderingService
import no.nav.familie.ba.sak.kjørbehandling.kjørStegprosessForFGB
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class SimuleringServiceTest(
    @param:Autowired private val fagsakService: FagsakService,
    @param:Autowired private val vilkårsvurderingService: VilkårsvurderingService,
    @param:Autowired private val persongrunnlagService: PersongrunnlagService,
    @param:Autowired private val vedtakService: VedtakService,
    @param:Autowired private val stegService: StegService,
    @param:Autowired private val simuleringService: SimuleringService,
    @param:Autowired private val vedtaksperiodeService: VedtaksperiodeService,
    @param:Autowired private val brevmalService: BrevmalService,
) : AbstractSpringIntegrationTest() {
    @Test
    fun `Skal verifisere at simulering blir lagert og oppdatert`() {
        // Arrange
        val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
        val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
        val behandlingEtterVilkårsvurderingSteg =
            kjørStegprosessForFGB(
                tilSteg = StegType.VURDER_TILBAKEKREVING,
                søkerFnr = søkerFnr,
                barnasIdenter = listOf(barnFnr),
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                persongrunnlagService = persongrunnlagService,
                vilkårsvurderingService = vilkårsvurderingService,
                stegService = stegService,
                vedtaksperiodeService = vedtaksperiodeService,
                brevmalService = brevmalService,
            )

        val vedtakSimuleringMottakerMock =
            FakeOppdragBackendKlient.simuleringsMottakere.map { it.tilBehandlingSimuleringMottaker(behandlingEtterVilkårsvurderingSteg) }

        // Act & Assert
        assertEquals(
            vedtakSimuleringMottakerMock.size,
            simuleringService.oppdaterSimuleringPåBehandlingVedBehov(behandlingEtterVilkårsvurderingSteg.id).size,
        )

        assertEquals(
            vedtakSimuleringMottakerMock.size,
            simuleringService.oppdaterSimuleringPåBehandling(behandlingEtterVilkårsvurderingSteg).size,
        )
    }
}
