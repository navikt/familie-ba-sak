package no.nav.familie.ba.sak.kjerne.verdikjedetester

import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import no.nav.familie.ba.sak.common.nesteMåned
import no.nav.familie.ba.sak.common.toYearMonth
import no.nav.familie.ba.sak.datagenerator.lagSøknadDTO
import no.nav.familie.ba.sak.ekstern.restDomene.PersonResultatDto
import no.nav.familie.ba.sak.ekstern.restDomene.PutVedtaksperiodeMedStandardbegrunnelserDto
import no.nav.familie.ba.sak.ekstern.restDomene.RegistrerSøknadDto
import no.nav.familie.ba.sak.ekstern.restDomene.TilbakekrevingDto
import no.nav.familie.ba.sak.ekstern.restDomene.UtvidetBehandlingDto
import no.nav.familie.ba.sak.fake.FakeEfSakRestKlient
import no.nav.familie.ba.sak.fake.FakeTaskRepositoryWrapper
import no.nav.familie.ba.sak.fake.tilPayload
import no.nav.familie.ba.sak.kjerne.autovedtak.AutovedtakStegService
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.HenleggBehandlingInfoDto
import no.nav.familie.ba.sak.kjerne.behandling.HenleggÅrsak
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingStatus
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.beregning.SatsTidspunkt
import no.nav.familie.ba.sak.kjerne.beregning.domene.AndelTilkjentYtelseRepository
import no.nav.familie.ba.sak.kjerne.beregning.domene.YtelseType
import no.nav.familie.ba.sak.kjerne.brev.BrevmalService
import no.nav.familie.ba.sak.kjerne.fagsak.Beslutning
import no.nav.familie.ba.sak.kjerne.fagsak.BeslutningPåVedtakDto
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.personident.PersonidentService
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.kjerne.steg.StegType
import no.nav.familie.ba.sak.kjerne.vedtak.VedtakService
import no.nav.familie.ba.sak.kjerne.vedtak.begrunnelser.Standardbegrunnelse
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.VedtaksperiodeService
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.ScenarioDto
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.ScenarioPersonDto
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.stubScenario
import no.nav.familie.ba.sak.task.OpprettOppgaveTask
import no.nav.familie.ba.sak.task.OpprettTaskService
import no.nav.familie.ba.sak.task.dto.ManuellOppgaveType
import no.nav.familie.ba.sak.task.dto.OpprettOppgaveTaskDTO
import no.nav.familie.ba.sak.util.ordinærSatsNesteMånedTilTester
import no.nav.familie.ba.sak.util.sisteSmåbarnstilleggSatsTilTester
import no.nav.familie.ba.sak.util.sisteUtvidetSatsTilTester
import no.nav.familie.kontrakter.felles.Ressurs
import no.nav.familie.kontrakter.felles.ef.Datakilde
import no.nav.familie.kontrakter.felles.ef.EksternPeriode
import no.nav.familie.kontrakter.felles.ef.EksternePerioderResponse
import no.nav.familie.kontrakter.felles.tilbakekreving.Tilbakekrevingsvalg
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import java.time.LocalDate
import java.time.YearMonth

@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class BehandleSmåbarnstilleggTest(
    @param:Autowired private val fagsakService: FagsakService,
    @param:Autowired private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    @param:Autowired private val vedtakService: VedtakService,
    @param:Autowired private val stegService: StegService,
    @param:Autowired private val andelTilkjentYtelseRepository: AndelTilkjentYtelseRepository,
    @param:Autowired private val personidentService: PersonidentService,
    @param:Autowired private val efSakRestKlient: FakeEfSakRestKlient,
    @param:Autowired private val autovedtakStegService: AutovedtakStegService,
    @param:Autowired private val vedtaksperiodeService: VedtaksperiodeService,
    @param:Autowired private val opprettTaskService: OpprettTaskService,
    @param:Autowired private val brevmalService: BrevmalService,
    @param:Autowired private val fakeTaskRepositoryWrapper: FakeTaskRepositoryWrapper,
) : AbstractVerdikjedetest() {
    private val barnFødselsdato = LocalDate.now().minusYears(2)
    private val periodeMedFullOvergangsstønadFom = barnFødselsdato.plusYears(1)

    val scenario =
        ScenarioDto(
            søker = ScenarioPersonDto(fødselsdato = "1996-01-12", fornavn = "Mor", etternavn = "Søker"),
            barna =
                listOf(
                    ScenarioPersonDto(
                        fødselsdato = barnFødselsdato.toString(),
                        fornavn = "Barn",
                        etternavn = "Barnesen",
                    ),
                ),
        )

    @BeforeEach
    fun førHverTest() {
        stubScenario(scenario)
        mockkObject(SatsTidspunkt)
        every { SatsTidspunkt.senesteSatsTidspunkt } returns LocalDate.of(2024, 9, 1)
    }

    @AfterEach
    fun etterHverTest() {
        unmockkObject(SatsTidspunkt)
    }

    private fun settOppefSakMockForDeFørste2Testene(søkersIdent: String) {
        efSakRestKlient.leggTilEksternPeriode(
            personIdent = søkersIdent,
            eksternePerioderResponse =
                EksternePerioderResponse(
                    perioder =
                        listOf(
                            EksternPeriode(
                                personIdent = søkersIdent,
                                fomDato = periodeMedFullOvergangsstønadFom,
                                tomDato = barnFødselsdato.plusYears(18),
                                datakilde = Datakilde.EF,
                            ),
                        ),
                ),
        )
    }

    @Test
    @Order(1)
    fun `Skal behandle utvidet nasjonal sak med småbarnstillegg`() {
        val søkersIdent = scenario.søker.ident
        settOppefSakMockForDeFørste2Testene(søkersIdent)

        val fagsak = familieBaSakKlient().opprettFagsak(søkersIdent = søkersIdent)
        val behandlingDto =
            familieBaSakKlient().opprettBehandling(
                behandlingUnderkategori = BehandlingUnderkategori.UTVIDET,
                fagsakId = fagsak.data!!.id,
            )

        val behandling = behandlingHentOgPersisterService.hent(behandlingDto.data!!.behandlingId)
        val registrerSøknadDto =
            RegistrerSøknadDto(
                søknad =
                    lagSøknadDTO(
                        søkerIdent = søkersIdent,
                        barnasIdenter = scenario.barna.map { it.ident },
                        underkategori = BehandlingUnderkategori.UTVIDET,
                    ),
                bekreftEndringerViaFrontend = false,
            )
        val utvidetBehandlingDto: Ressurs<UtvidetBehandlingDto> =
            familieBaSakKlient().registrererSøknad(
                behandlingId = behandling.id,
                registrerSøknadDto = registrerSøknadDto,
            )
        generellAssertUtvidetBehandlingDto(
            utvidetBehandlingDto = utvidetBehandlingDto,
            behandlingStatus = BehandlingStatus.UTREDES,
            behandlingStegType = StegType.VILKÅRSVURDERING,
        )

        utvidetBehandlingDto.data!!.personResultater.forEach { personResultatDto ->
            personResultatDto.vilkårResultater.filter { it.resultat == Resultat.IKKE_VURDERT }.forEach {
                familieBaSakKlient().putVilkår(
                    behandlingId = utvidetBehandlingDto.data!!.behandlingId,
                    vilkårId = it.id,
                    personResultatDto =
                        PersonResultatDto(
                            personIdent = personResultatDto.personIdent,
                            vilkårResultater =
                                listOf(
                                    it.copy(
                                        resultat = Resultat.OPPFYLT,
                                        periodeFom = barnFødselsdato,
                                    ),
                                ),
                        ),
                )
            }
        }

        familieBaSakKlient().validerVilkårsvurdering(
            behandlingId = utvidetBehandlingDto.data!!.behandlingId,
        )

        val utvidetBehandlingDtoEtterBehandlingsResultat =
            familieBaSakKlient().behandlingsresultatStegOgGåVidereTilNesteSteg(
                behandlingId = utvidetBehandlingDto.data!!.behandlingId,
            )

        assertEquals(
            ordinærSatsNesteMånedTilTester().beløp + sisteUtvidetSatsTilTester() + sisteSmåbarnstilleggSatsTilTester(),
            hentNåværendeEllerNesteMånedsUtbetaling(
                utbetalingsperioder = familieBaSakKlient().hentUtbetalingsperioder(behandlingId = utvidetBehandlingDtoEtterBehandlingsResultat.data!!.behandlingId).data!!,
            ),
        )

        val andelerTilkjentYtelse =
            andelTilkjentYtelseRepository.finnAndelerTilkjentYtelseForBehandling(
                behandlingId = utvidetBehandlingDtoEtterBehandlingsResultat.data!!.behandlingId,
            )
        val utvidedeAndeler = andelerTilkjentYtelse.filter { it.type == YtelseType.UTVIDET_BARNETRYGD }
        val småbarnstilleggAndel = andelerTilkjentYtelse.single { it.type == YtelseType.SMÅBARNSTILLEGG }

        assertEquals(
            barnFødselsdato.plusMonths(1).toYearMonth(),
            utvidedeAndeler.minByOrNull { it.stønadFom }?.stønadFom,
        )
        assertEquals(
            periodeMedFullOvergangsstønadFom.toYearMonth(),
            småbarnstilleggAndel.stønadFom,
        )
        assertEquals(
            barnFødselsdato.plusYears(3).toYearMonth(),
            småbarnstilleggAndel.stønadTom,
        )

        generellAssertUtvidetBehandlingDto(
            utvidetBehandlingDto = utvidetBehandlingDtoEtterBehandlingsResultat,
            behandlingStatus = BehandlingStatus.UTREDES,
            behandlingStegType = StegType.VURDER_TILBAKEKREVING,
        )

        val utvidetBehandlingDtoEtterVurderTilbakekreving =
            familieBaSakKlient().lagreTilbakekrevingOgGåVidereTilNesteSteg(
                utvidetBehandlingDtoEtterBehandlingsResultat.data!!.behandlingId,
                TilbakekrevingDto(Tilbakekrevingsvalg.IGNORER_TILBAKEKREVING, begrunnelse = "begrunnelse"),
            )
        generellAssertUtvidetBehandlingDto(
            utvidetBehandlingDto = utvidetBehandlingDtoEtterVurderTilbakekreving,
            behandlingStatus = BehandlingStatus.UTREDES,
            behandlingStegType = StegType.SEND_TIL_BESLUTTER,
        )

        val vedtaksperioderMedBegrunnelser =
            vedtaksperiodeService.hentUtvidetVedtaksperiodeMedBegrunnelserDto(
                utvidetBehandlingDtoEtterVurderTilbakekreving.data!!.behandlingId,
            )

        val vedtaksperiode = vedtaksperioderMedBegrunnelser.sortedBy { it.fom }.first()
        familieBaSakKlient().oppdaterVedtaksperiodeMedStandardbegrunnelser(
            vedtaksperiodeId = vedtaksperiode.id,
            putVedtaksperiodeMedStandardbegrunnelserDto =
                PutVedtaksperiodeMedStandardbegrunnelserDto(
                    standardbegrunnelser =
                        listOf(
                            Standardbegrunnelse.INNVILGET_BOR_HOS_SØKER.enumnavnTilString(),
                        ),
                ),
        )

        val utvidetBehandlingDtoEtterSendTilBeslutter =
            familieBaSakKlient().sendTilBeslutter(behandlingId = utvidetBehandlingDtoEtterVurderTilbakekreving.data!!.behandlingId)

        generellAssertUtvidetBehandlingDto(
            utvidetBehandlingDto = utvidetBehandlingDtoEtterSendTilBeslutter,
            behandlingStatus = BehandlingStatus.FATTER_VEDTAK,
            behandlingStegType = StegType.BESLUTTE_VEDTAK,
        )

        val utvidetBehandlingDtoEtterIverksetting =
            familieBaSakKlient().iverksettVedtak(
                behandlingId = utvidetBehandlingDtoEtterSendTilBeslutter.data!!.behandlingId,
                beslutningPåVedtakDto =
                    BeslutningPåVedtakDto(
                        Beslutning.GODKJENT,
                    ),
                beslutterHeaders =
                    HttpHeaders().apply {
                        setBearerAuth(
                            token(
                                mapOf(
                                    "groups" to listOf("SAKSBEHANDLER", "BESLUTTER"),
                                    "azp" to "azp-test",
                                    "name" to "Mock McMockface Beslutter",
                                    "NAVident" to "Z0000",
                                ),
                            ),
                        )
                    },
            )
        generellAssertUtvidetBehandlingDto(
            utvidetBehandlingDto = utvidetBehandlingDtoEtterIverksetting,
            behandlingStatus = BehandlingStatus.IVERKSETTER_VEDTAK,
            behandlingStegType = StegType.IVERKSETT_MOT_OPPDRAG,
        )

        håndterIverksettingAvBehandling(
            behandlingEtterVurdering = behandlingHentOgPersisterService.finnAktivForFagsak(fagsakId = fagsak.data!!.id)!!,
            søkerFnr = søkersIdent,
            fagsakService = fagsakService,
            vedtakService = vedtakService,
            stegService = stegService,
            brevmalService = brevmalService,
        )
    }

    @Test
    @Order(2)
    fun `Skal ikke opprette behandling når det ikke finnes endringer på perioder med full overgangsstønad`() {
        val søkersIdent = scenario.søker.ident
        settOppefSakMockForDeFørste2Testene(søkersIdent)

        val søkersAktør = personidentService.hentAktør(søkersIdent)
        autovedtakStegService.kjørBehandlingSmåbarnstillegg(
            mottakersAktør = søkersAktør,
            aktør = søkersAktør,
        )
        val fagsak = fagsakService.hentFagsakPåPerson(aktør = søkersAktør)
        val aktivBehandling = behandlingHentOgPersisterService.finnAktivForFagsak(fagsakId = fagsak!!.id)!!

        assertEquals(BehandlingStatus.AVSLUTTET, aktivBehandling.status)
        assertNotEquals(BehandlingÅrsak.SMÅBARNSTILLEGG, aktivBehandling.opprettetÅrsak)
    }

    @Test
    @Order(3)
    fun `Skal stoppe automatisk behandling som må fortsette manuelt pga tilbakekreving`() {
        efSakRestKlient.reset()
        val søkersAktør = personidentService.hentAktør(scenario.søker.aktørId)

        val periodeOvergangsstønadTom = LocalDate.now().minusMonths(3)
        efSakRestKlient.leggTilEksternPeriode(
            personIdent = scenario.søker.ident,
            eksternePerioderResponse =
                EksternePerioderResponse(
                    perioder =
                        listOf(
                            EksternPeriode(
                                personIdent = søkersAktør.aktivFødselsnummer(),
                                fomDato = periodeMedFullOvergangsstønadFom,
                                tomDato = periodeOvergangsstønadTom,
                                datakilde = Datakilde.EF,
                            ),
                        ),
                ),
        )

        // Act
        autovedtakStegService.kjørBehandlingSmåbarnstillegg(
            mottakersAktør = søkersAktør,
            aktør = søkersAktør,
        )

        // Assert
        val fagsak = fagsakService.hentFagsakPåPerson(aktør = søkersAktør)
        val aktivBehandling = behandlingHentOgPersisterService.finnAktivForFagsak(fagsakId = fagsak!!.id)!!

        // Vedtaksperioder skal være slettet etter at den er blitt omgjort til manuell behandling
        assertEquals(
            0,
            vedtaksperiodeService
                .hentPersisterteVedtaksperioder(
                    vedtak = vedtakService.hentAktivForBehandlingThrows(behandlingId = aktivBehandling.id),
                ).size,
        )

        val lagredeOpprettOppgaveTasks = fakeTaskRepositoryWrapper.hentLagredeTaskerAvType(OpprettOppgaveTask.TASK_STEP_TYPE).tilPayload<OpprettOppgaveTaskDTO>()

        val lagretOpprettOppgave = lagredeOpprettOppgaveTasks.singleOrNull { it.behandlingId == aktivBehandling.id && it.beskrivelse == "Småbarnstillegg: endring i overgangsstønad må behandles manuelt" && it.manuellOppgaveType == ManuellOppgaveType.SMÅBARNSTILLEGG }
        assertThat(lagretOpprettOppgave).isNotNull

        assertEquals(StegType.BEHANDLINGSRESULTAT, aktivBehandling.steg)
        assertEquals(BehandlingStatus.UTREDES, aktivBehandling.status)

        val behandlingEtterHenleggelse =
            stegService.håndterHenleggBehandling(
                behandling = aktivBehandling,
                henleggBehandlingInfo =
                    HenleggBehandlingInfoDto(
                        årsak = HenleggÅrsak.FEILAKTIG_OPPRETTET,
                        begrunnelse = "",
                    ),
            )
        assertEquals(false, behandlingEtterHenleggelse.aktiv)
    }

    @Test
    @Order(4)
    fun `Skal automatisk endre småbarnstilleggperioder`() {
        efSakRestKlient.reset()

        val søkersIdent = scenario.søker.ident
        val søkersAktør = personidentService.hentAktør(søkersIdent)

        val periodeOvergangsstønadTom = LocalDate.now()
        efSakRestKlient.leggTilEksternPeriode(
            personIdent = søkersIdent,
            eksternePerioderResponse =
                EksternePerioderResponse(
                    perioder =
                        listOf(
                            EksternPeriode(
                                personIdent = søkersIdent,
                                fomDato = periodeMedFullOvergangsstønadFom,
                                tomDato = periodeOvergangsstønadTom,
                                datakilde = Datakilde.EF,
                            ),
                        ),
                ),
        )
        autovedtakStegService.kjørBehandlingSmåbarnstillegg(
            mottakersAktør = søkersAktør,
            aktør = søkersAktør,
        )

        val fagsak = fagsakService.hentFagsakPåPerson(aktør = søkersAktør)
        val aktivBehandling = behandlingHentOgPersisterService.finnAktivForFagsak(fagsakId = fagsak!!.id)!!

        val andelerTilkjentYtelse =
            andelTilkjentYtelseRepository.finnAndelerTilkjentYtelseForBehandling(
                behandlingId = aktivBehandling.id,
            )
        val småbarnstilleggAndel = andelerTilkjentYtelse.single { it.type == YtelseType.SMÅBARNSTILLEGG }
        assertEquals(
            periodeMedFullOvergangsstønadFom.toYearMonth(),
            småbarnstilleggAndel.stønadFom,
        )
        assertEquals(
            periodeOvergangsstønadTom.toYearMonth(),
            småbarnstilleggAndel.stønadTom,
        )

        val vedtaksperioderMedBegrunnelser =
            vedtaksperiodeService.hentPersisterteVedtaksperioder(
                vedtak = vedtakService.hentAktivForBehandlingThrows(behandlingId = aktivBehandling.id),
            )

        val aktuellVedtaksperiode =
            vedtaksperioderMedBegrunnelser.find { it.fom?.toYearMonth() == YearMonth.now().nesteMåned() }
        assertNotNull(aktuellVedtaksperiode)
        assertTrue(aktuellVedtaksperiode?.begrunnelser?.any { it.standardbegrunnelse == Standardbegrunnelse.REDUKSJON_SMÅBARNSTILLEGG_IKKE_LENGER_FULL_OVERGANGSSTØNAD } == true)

        håndterIverksettingAvBehandling(
            behandlingEtterVurdering = behandlingHentOgPersisterService.finnAktivForFagsak(fagsakId = fagsak.id)!!,
            søkerFnr = søkersIdent,
            fagsakService = fagsakService,
            vedtakService = vedtakService,
            stegService = stegService,
            brevmalService = brevmalService,
        )
    }
}
