package no.nav.familie.ba.sak.integrasjoner.økonomi

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagPerson
import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingService
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingStatus
import no.nav.familie.ba.sak.kjerne.beregning.BeregningService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakStatus
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonopplysningGrunnlagRepository
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.personident.PersonidentService
import no.nav.familie.ba.sak.kjerne.vedtak.Vedtak
import no.nav.familie.ba.sak.kjerne.vedtak.VedtakService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.VilkårsvurderingService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDate
import java.time.LocalDateTime

class ØkonomiIntegrasjonTest(
    @param:Autowired
    private val behandlingService: BehandlingService,
    @param:Autowired
    private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    @param:Autowired
    private val vilkårsvurderingService: VilkårsvurderingService,
    @param:Autowired
    private val fagsakService: FagsakService,
    @param:Autowired
    private val personopplysningGrunnlagRepository: PersonopplysningGrunnlagRepository,
    @param:Autowired
    private val økonomiService: ØkonomiService,
    @param:Autowired
    private val beregningService: BeregningService,
    @param:Autowired
    private val personidentService: PersonidentService,
    @param:Autowired
    private val vedtakService: VedtakService,
) : AbstractSpringIntegrationTest() {
    @Test
    @Tag("integration")
    fun `Iverksett vedtak på aktiv behandling`() {
        // Arrange
        val fnr = randomFnr()
        val barnFnr = randomFnr()
        val stønadFom = LocalDate.now()
        val stønadTom = stønadFom.plusYears(17)

        val fagsak = fagsakService.hentEllerOpprettFagsakForPersonIdent(fnr)
        val behandling = behandlingService.lagreNyOgDeaktiverGammelBehandling(lagBehandlingUtenId(fagsak))
        val barnAktørId = personidentService.hentOgLagreAktør(barnFnr, true)

        val vilkårsvurdering =
            lagVilkårsvurdering(behandling, fagsak.aktør, barnAktørId, stønadFom, stønadTom)

        vilkårsvurderingService.lagreNyOgDeaktiverGammel(vilkårsvurdering = vilkårsvurdering)
        Assertions.assertNotNull(behandling.fagsak.id)

        val barnAktør = personidentService.hentAktørIder(listOf(barnFnr))
        val personopplysningGrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                fnr,
                listOf(barnFnr),
                søkerAktør = fagsak.aktør,
                barnAktør = barnAktør,
            )
        personopplysningGrunnlagRepository.save(personopplysningGrunnlag)

        behandlingService.opprettOgInitierNyttVedtakForBehandling(behandling = behandling)

        val vedtak = vedtakService.hentAktivForBehandling(behandlingId = behandling.id)
        Assertions.assertNotNull(vedtak)
        vedtak!!.vedtaksdato = LocalDateTime.now()
        vedtakService.oppdater(vedtak)

        beregningService.oppdaterBehandlingMedBeregning(behandling, personopplysningGrunnlag)

        // Act & Assert
        assertDoesNotThrow {
            økonomiService.oppdaterTilkjentYtelseMedUtbetalingsoppdragOgIverksett(
                vedtak,
                "ansvarligSaksbehandler",
            )
        }
    }

    @Test
    @Tag("integration")
    fun `Hent behandlinger for løpende fagsaker til konsistensavstemming mot økonomi`() {
        // Arrange
        val fnr = randomFnr()
        val barnFnr = randomFnr()
        val stønadFom = LocalDate.now()
        val stønadTom = stønadFom.plusYears(17)

        // Lag fagsak med behandling og personopplysningsgrunnlag og Iverksett.
        val fagsak = fagsakService.hentEllerOpprettFagsakForPersonIdent(fnr)
        val behandling = behandlingService.lagreNyOgDeaktiverGammelBehandling(lagBehandlingUtenId(fagsak))
        val barnAktørId = personidentService.hentAktør(barnFnr)

        val vedtak =
            Vedtak(
                behandling = behandling,
                vedtaksdato = LocalDateTime.of(2020, 1, 1, 4, 35),
            )

        val barnAktør = personidentService.hentOgLagreAktørIder(listOf(barnFnr), true)
        val personopplysningGrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                fnr,
                listOf(barnFnr),
                søkerAktør = fagsak.aktør,
                barnAktør = barnAktør,
            )
        personopplysningGrunnlagRepository.save(personopplysningGrunnlag)
        behandlingService.opprettOgInitierNyttVedtakForBehandling(behandling)

        val vilkårsvurdering =
            lagVilkårsvurdering(behandling, fagsak.aktør, barnAktørId, stønadFom, stønadTom)
        vilkårsvurderingService.lagreNyOgDeaktiverGammel(vilkårsvurdering = vilkårsvurdering)

        beregningService.oppdaterBehandlingMedBeregning(behandling, personopplysningGrunnlag)

        økonomiService.oppdaterTilkjentYtelseMedUtbetalingsoppdragOgIverksett(
            vedtak,
            "ansvarligSaksbehandler",
        )
        behandlingService.oppdaterStatusPåBehandling(behandling.id, BehandlingStatus.AVSLUTTET)

        fagsak.status = FagsakStatus.LØPENDE
        fagsakService.lagre(fagsak)

        // Act
        val behandlingerMedAndelerTilAvstemming =
            behandlingHentOgPersisterService.hentSisteIverksatteBehandlingerFraLøpendeFagsaker()

        // Assert
        Assertions.assertTrue(behandlingerMedAndelerTilAvstemming.contains(behandling.id))
    }

    private fun lagVilkårsvurdering(
        behandling: Behandling,
        søkerAktør: Aktør,
        barnAktør: Aktør,
        stønadFom: LocalDate,
        stønadTom: LocalDate,
    ): Vilkårsvurdering {
        val vilkårsvurdering =
            Vilkårsvurdering(behandling = behandling)
        vilkårsvurdering.personResultater =
            setOf(
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    person = lagPerson(type = PersonType.SØKER, aktør = søkerAktør),
                    resultat = Resultat.OPPFYLT,
                    periodeFom = stønadFom,
                    periodeTom = stønadTom,
                    lagFullstendigVilkårResultat = true,
                    personType = PersonType.SØKER,
                ),
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    person = lagPerson(type = PersonType.BARN, aktør = barnAktør, fødselsdato = stønadFom),
                    resultat = Resultat.OPPFYLT,
                    periodeFom = stønadFom,
                    periodeTom = stønadTom,
                    lagFullstendigVilkårResultat = true,
                    personType = PersonType.BARN,
                ),
            )
        return vilkårsvurdering
    }
}
