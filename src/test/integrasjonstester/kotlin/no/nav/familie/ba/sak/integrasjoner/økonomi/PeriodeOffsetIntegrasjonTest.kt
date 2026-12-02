package no.nav.familie.ba.sak.integrasjoner.økonomi

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagPerson
import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingService
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.beregning.BeregningService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonopplysningGrunnlagRepository
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.personident.PersonidentService
import no.nav.familie.ba.sak.kjerne.simulering.SimuleringService
import no.nav.familie.ba.sak.kjerne.steg.IverksettMotOppdrag
import no.nav.familie.ba.sak.kjerne.vedtak.VedtakService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.VilkårsvurderingService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.task.dto.IverksettingTaskDTO
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDate
import java.time.LocalDateTime

class PeriodeOffsetIntegrasjonTest(
    @param:Autowired
    private val behandlingService: BehandlingService,
    @param:Autowired
    private val vilkårsvurderingService: VilkårsvurderingService,
    @param:Autowired
    private val fagsakService: FagsakService,
    @param:Autowired
    private val personopplysningGrunnlagRepository: PersonopplysningGrunnlagRepository,
    @param:Autowired
    private val beregningService: BeregningService,
    @param:Autowired
    private val personidentService: PersonidentService,
    @param:Autowired
    private val vedtakService: VedtakService,
    @param:Autowired
    private val simuleringService: SimuleringService,
    @param:Autowired
    private val iverksettMotOppdrag: IverksettMotOppdrag,
) : AbstractSpringIntegrationTest() {
    @Test
    @Tag("integration")
    fun `Sjekk at offset settes på andel tilkjent ytelse når behandlingen iverksettes`() {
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

        beregningService
            .hentAndelerTilkjentYtelseForBehandling(behandling.id)
            .forEach {
                Assertions.assertNull(it.periodeOffset)
                Assertions.assertNull(it.forrigePeriodeOffset)
                Assertions.assertNull(it.kildeBehandlingId)
            }

        // Act & Assert
        assertDoesNotThrow {
            iverksettMotOppdrag.utførStegOgAngiNeste(
                behandling,
                IverksettingTaskDTO(
                    behandlingsId = behandling.id,
                    vedtaksId = vedtak.id,
                    saksbehandlerId = "ansvarligSaksbehandler",
                    personIdent = fagsak.aktør.aktivFødselsnummer(),
                ),
            )
        }

        // Assert
        beregningService
            .hentAndelerTilkjentYtelseForBehandling(behandling.id)
            .forEach {
                Assertions.assertNotNull(it.periodeOffset)
                Assertions.assertNotNull(it.kildeBehandlingId)
            }
    }

    @Test
    @Tag("integration")
    fun `Sjekk at offset IKKE settes på andel tilkjent ytelse når behandlingen simuleres`() {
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

        beregningService
            .hentAndelerTilkjentYtelseForBehandling(behandling.id)
            .forEach {
                Assertions.assertNull(it.periodeOffset)
                Assertions.assertNull(it.forrigePeriodeOffset)
                Assertions.assertNull(it.kildeBehandlingId)
            }

        // Act & Assert
        assertDoesNotThrow {
            simuleringService.oppdaterSimuleringPåBehandling(behandling)
        }

        // Assert
        beregningService
            .hentAndelerTilkjentYtelseForBehandling(behandling.id)
            .forEach {
                Assertions.assertNull(it.periodeOffset)
                Assertions.assertNull(it.forrigePeriodeOffset)
                Assertions.assertNull(it.kildeBehandlingId)
            }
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
