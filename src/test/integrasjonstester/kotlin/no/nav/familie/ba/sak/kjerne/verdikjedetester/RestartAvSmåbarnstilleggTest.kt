package no.nav.familie.ba.sak.kjerne.verdikjedetester

import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.common.førsteDagIInneværendeMåned
import no.nav.familie.ba.sak.common.sisteDagIInneværendeMåned
import no.nav.familie.ba.sak.common.toYearMonth
import no.nav.familie.ba.sak.datagenerator.lagSøknadDTO
import no.nav.familie.ba.sak.ekstern.restDomene.MinimalFagsakDto
import no.nav.familie.ba.sak.ekstern.restDomene.PersonResultatDto
import no.nav.familie.ba.sak.ekstern.restDomene.PutVedtaksperiodeMedStandardbegrunnelserDto
import no.nav.familie.ba.sak.ekstern.restDomene.RegistrerSøknadDto
import no.nav.familie.ba.sak.ekstern.restDomene.TilbakekrevingDto
import no.nav.familie.ba.sak.ekstern.restDomene.UtvidetBehandlingDto
import no.nav.familie.ba.sak.fake.FakeEfSakRestKlient
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.satsendring.AutovedtakSatsendringService
import no.nav.familie.ba.sak.kjerne.autovedtak.småbarnstillegg.RestartAvSmåbarnstilleggService
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.beregning.SatsService
import no.nav.familie.ba.sak.kjerne.beregning.SatsTidspunkt
import no.nav.familie.ba.sak.kjerne.beregning.domene.SatsType
import no.nav.familie.ba.sak.kjerne.beregning.domene.YtelseType
import no.nav.familie.ba.sak.kjerne.brev.BrevmalService
import no.nav.familie.ba.sak.kjerne.fagsak.Beslutning
import no.nav.familie.ba.sak.kjerne.fagsak.BeslutningPåVedtakDto
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.kjerne.vedtak.VedtakService
import no.nav.familie.ba.sak.kjerne.vedtak.begrunnelser.Standardbegrunnelse
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.VedtaksperiodeService
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.ScenarioDto
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.ScenarioPersonDto
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.stubScenario
import no.nav.familie.ba.sak.task.SatsendringTaskDto
import no.nav.familie.kontrakter.felles.Ressurs
import no.nav.familie.kontrakter.felles.ef.Datakilde
import no.nav.familie.kontrakter.felles.ef.EksternPeriode
import no.nav.familie.kontrakter.felles.ef.EksternePerioderResponse
import no.nav.familie.kontrakter.felles.tilbakekreving.Tilbakekrevingsvalg
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Disabled
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import java.time.LocalDate
import java.time.YearMonth

class RestartAvSmåbarnstilleggTest(
    @param:Autowired private val fagsakService: FagsakService,
    @param:Autowired private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    @param:Autowired private val vedtakService: VedtakService,
    @param:Autowired private val stegService: StegService,
    @param:Autowired private val efSakRestKlient: FakeEfSakRestKlient,
    @param:Autowired private val restartAvSmåbarnstilleggService: RestartAvSmåbarnstilleggService,
    @param:Autowired private val brevmalService: BrevmalService,
    @param:Autowired private val autovedtakSatsendringService: AutovedtakSatsendringService,
    @param:Autowired private val vedtaksperiodeService: VedtaksperiodeService,
) : AbstractVerdikjedetest() {
    private val barnFødselsdato: LocalDate = LocalDate.now().minusYears(2)

    @AfterEach
    fun etterHverTest() {
        unmockkObject(SatsTidspunkt)
    }

    @Test
    fun `Skal finne alle fagsaker hvor småbarnstillegg starter opp igjen inneværende måned, og ikke er begrunnet`() {
        // Arrange
        val restartSmåbarnstilleggMåned = LocalDate.now().plusMonths(4)

        // Fagsak 1 - har åpen behandling og skal ikke tas med
        val personScenario1: ScenarioDto = lagScenario(barnFødselsdato)
        val fagsak1: MinimalFagsakDto = lagFagsak(personScenario = personScenario1)
        fullførBehandling(
            fagsak = fagsak1,
            personScenario = personScenario1,
        )

        fullførRevurderingMedOvergangstonad(
            fagsak = fagsak1,
            personScenario = personScenario1,
            barnFødselsdato = barnFødselsdato,
            mockPerioderMedOvergangsstønad =
                listOf(
                    EksternPeriode(
                        personIdent = personScenario1.søker.ident,
                        fomDato = barnFødselsdato.plusYears(1),
                        tomDato = LocalDate.now().minusMonths(1).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                    EksternPeriode(
                        personIdent = personScenario1.søker.ident,
                        fomDato = restartSmåbarnstilleggMåned.førsteDagIInneværendeMåned(),
                        tomDato = LocalDate.now().plusYears(3).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                ),
        )
        startEnRevurderingNyeOpplysningerMenIkkeFullfør(
            fagsak = fagsak1,
            personScenario = personScenario1,
            barnFødselsdato = barnFødselsdato,
        )

        // Fagsak 2 - har restart av småbarnstillegg som ikke er begrunnet og skal være med i listen
        val personScenario2: ScenarioDto = lagScenario(barnFødselsdato)
        val fagsak2: MinimalFagsakDto = lagFagsak(personScenario = personScenario2)
        fullførBehandling(
            fagsak = fagsak2,
            personScenario = personScenario2,
        )
        fullførRevurderingMedOvergangstonad(
            fagsak = fagsak2,
            personScenario = personScenario2,
            barnFødselsdato = barnFødselsdato,
            mockPerioderMedOvergangsstønad =
                listOf(
                    EksternPeriode(
                        personIdent = personScenario2.søker.ident,
                        fomDato = barnFødselsdato.plusYears(1),
                        tomDato = LocalDate.now().minusMonths(1).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                    EksternPeriode(
                        personIdent = personScenario2.søker.ident,
                        fomDato = restartSmåbarnstilleggMåned.førsteDagIInneværendeMåned(),
                        tomDato = LocalDate.now().plusYears(3).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                ),
        )

        // Fagsak 3 - har restart av småbarnstillegg som allerede er begrunnet, skal ikke være med i listen
        val personScenario3: ScenarioDto = lagScenario(barnFødselsdato)
        val fagsak3: MinimalFagsakDto = lagFagsak(personScenario = personScenario3)
        fullførBehandling(
            fagsak = fagsak3,
            personScenario = personScenario3,
        )
        fullførRevurderingMedOvergangstonad(
            fagsak = fagsak3,
            personScenario = personScenario3,
            barnFødselsdato = barnFødselsdato,
            skalBegrunneSmåbarnstillegg = true,
            mockPerioderMedOvergangsstønad =
                listOf(
                    EksternPeriode(
                        personIdent = personScenario3.søker.ident,
                        fomDato = barnFødselsdato.plusYears(1),
                        tomDato = LocalDate.now().minusMonths(1).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                    EksternPeriode(
                        personIdent = personScenario3.søker.ident,
                        fomDato = restartSmåbarnstilleggMåned.førsteDagIInneværendeMåned(),
                        tomDato = LocalDate.now().plusYears(3).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                ),
        )

        // Act
        val fagsaker: List<Long> =
            restartAvSmåbarnstilleggService.finnAlleFagsakerMedRestartetSmåbarnstilleggIMåned(måned = restartSmåbarnstilleggMåned.toYearMonth())

        // Assert
        Assertions.assertTrue(fagsaker.containsAll(listOf(fagsak2.id)))
        Assertions.assertFalse(fagsaker.contains(fagsak1.id))
        Assertions.assertFalse(fagsaker.contains(fagsak3.id))
    }

    // TODO
    @Test
    @Disabled("TODO denne er ustabil i main og trenger å fikses. Sikkert pga månedskifte. Sees på senere")
    fun `Skal finne en fagsak hvor småbarnstillegg starter opp igjen inneværende måned selv om det er utført satsendring`() {
        // Arrange
        val satsendringDato = SatsService.finnSisteSatsFor(SatsType.SMA).gyldigFom.toYearMonth()

        val senesteSatsTidspunkt = LocalDate.of(2022, 12, 1)
        val barnFødselsdato = senesteSatsTidspunkt.minusYears(1).førsteDagIInneværendeMåned()

        mockkObject(SatsTidspunkt)
        every { SatsTidspunkt.senesteSatsTidspunkt } returns senesteSatsTidspunkt // Mocker slik at behandling får gammel sats

        // Fagsak - har restart dato på samme dato som satsendringen
        val personScenario: ScenarioDto = lagScenario(barnFødselsdato)
        val fagsakMedSatsendringOgSmåbarnstilleggSomSkalRestartes: MinimalFagsakDto =
            lagFagsak(personScenario = personScenario)
        fullførBehandling(
            fagsak = fagsakMedSatsendringOgSmåbarnstilleggSomSkalRestartes,
            personScenario = personScenario,
        )
        fullførRevurderingMedOvergangstonad(
            fagsak = fagsakMedSatsendringOgSmåbarnstilleggSomSkalRestartes,
            personScenario = personScenario,
            barnFødselsdato = barnFødselsdato,
            mockPerioderMedOvergangsstønad =
                listOf(
                    EksternPeriode(
                        personIdent = personScenario.søker.ident,
                        fomDato = barnFødselsdato.plusYears(1),
                        tomDato = satsendringDato.minusMonths(2).sisteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                    EksternPeriode(
                        personIdent = personScenario.søker.ident,
                        fomDato = satsendringDato.førsteDagIInneværendeMåned(),
                        tomDato = LocalDate.now().plusYears(3).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                ),
        )

        unmockkObject(SatsTidspunkt)

        // satsendring gjør at den får en ny andel på småbarnstillegg med gyldig fom satsendringsdatoen
        fullførSatsendring(fagsakMedSatsendringOgSmåbarnstilleggSomSkalRestartes.id, satsendringDato)

        // Act
        val fagsaker: List<Long> =
            restartAvSmåbarnstilleggService.finnAlleFagsakerMedRestartetSmåbarnstilleggIMåned(måned = satsendringDato)

        // Assert
        Assertions.assertTrue(fagsaker.contains(fagsakMedSatsendringOgSmåbarnstilleggSomSkalRestartes.id))
    }

    @Test
    fun `Satsendring skal ikke restarte småbarnstillegg på allerede løpende småbarnstillegg`() {
        // Arrange
        val satsendringDato = SatsService.finnSisteSatsFor(SatsType.SMA).gyldigFom.toYearMonth()

        mockkObject(SatsTidspunkt)
        every { SatsTidspunkt.senesteSatsTidspunkt } returns
            LocalDate.of(
                2022,
                12,
                1,
            ) // Mocker slik at behandling får gammel sats

        // Fagsak  - har løpende fagsak med småbarnstillegg og skal ikke restartes
        val personScenario2: ScenarioDto = lagScenario(barnFødselsdato)
        val fagsakMedSatsendringOgSmåbarnstilleggSomIkkeSkalRestartes: MinimalFagsakDto =
            lagFagsak(personScenario = personScenario2)
        fullførBehandling(
            fagsak = fagsakMedSatsendringOgSmåbarnstilleggSomIkkeSkalRestartes,
            personScenario = personScenario2,
        )
        fullførRevurderingMedOvergangstonad(
            fagsak = fagsakMedSatsendringOgSmåbarnstilleggSomIkkeSkalRestartes,
            personScenario = personScenario2,
            barnFødselsdato = barnFødselsdato,
            mockPerioderMedOvergangsstønad =
                listOf(
                    EksternPeriode(
                        personIdent = personScenario2.søker.ident,
                        fomDato = barnFødselsdato.plusYears(1),
                        tomDato = LocalDate.now().plusYears(3).førsteDagIInneværendeMåned(),
                        datakilde = Datakilde.EF,
                    ),
                ),
        )

        // satsendring gjør at den får en ny andel på småbarnstillegg med gyldig fom satsendringsdatoen
        fullførSatsendring(fagsakMedSatsendringOgSmåbarnstilleggSomIkkeSkalRestartes.id, satsendringDato)

        // Act
        val fagsaker: List<Long> =
            restartAvSmåbarnstilleggService.finnAlleFagsakerMedRestartetSmåbarnstilleggIMåned(måned = satsendringDato)

        // Assert
        Assertions.assertFalse(fagsaker.contains(fagsakMedSatsendringOgSmåbarnstilleggSomIkkeSkalRestartes.id))
    }

    fun lagScenario(barnFødselsdato: LocalDate): ScenarioDto =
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
        ).also { stubScenario(it) }

    fun lagFagsak(personScenario: ScenarioDto): MinimalFagsakDto = familieBaSakKlient().opprettFagsak(søkersIdent = personScenario.søker.ident).data!!

    fun fullførBehandling(
        fagsak: MinimalFagsakDto,
        personScenario: ScenarioDto,
    ): Behandling {
        val behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING
        efSakRestKlient.leggTilEksternPeriode(
            personScenario.søker.ident,
            EksternePerioderResponse(
                perioder = emptyList(),
            ),
        )

        val behandlingDto: Ressurs<UtvidetBehandlingDto> =
            familieBaSakKlient().opprettBehandling(
                behandlingType = behandlingType,
                behandlingUnderkategori = BehandlingUnderkategori.UTVIDET,
                fagsakId = fagsak.id,
            )
        val behandling = behandlingHentOgPersisterService.hent(behandlingDto.data!!.behandlingId)
        val registrerSøknadDto =
            RegistrerSøknadDto(
                søknad =
                    lagSøknadDTO(
                        søkerIdent = fagsak.søkerFødselsnummer,
                        barnasIdenter = personScenario.barna.map { it.ident },
                        underkategori = BehandlingUnderkategori.UTVIDET,
                    ),
                bekreftEndringerViaFrontend = false,
            )
        val utvidetBehandlingDto: Ressurs<UtvidetBehandlingDto> =
            familieBaSakKlient().registrererSøknad(
                behandlingId = behandling.id,
                registrerSøknadDto = registrerSøknadDto,
            )

        return fullførRestenAvBehandlingen(
            utvidetBehandlingDto = utvidetBehandlingDto.data!!,
            personScenario = personScenario,
            fagsak = fagsak,
        )
    }

    fun fullførRevurderingMedOvergangstonad(
        fagsak: MinimalFagsakDto,
        personScenario: ScenarioDto,
        barnFødselsdato: LocalDate,
        mockPerioderMedOvergangsstønad: List<EksternPeriode> =
            listOf(
                EksternPeriode(
                    personIdent = personScenario.søker.ident,
                    fomDato = barnFødselsdato.plusYears(1),
                    tomDato = LocalDate.now().minusMonths(1).førsteDagIInneværendeMåned(),
                    datakilde = Datakilde.EF,
                ),
            ),
        skalBegrunneSmåbarnstillegg: Boolean = false,
    ): Behandling {
        val behandlingType = BehandlingType.REVURDERING
        val behandlingÅrsak = BehandlingÅrsak.SMÅBARNSTILLEGG

        efSakRestKlient.leggTilEksternPeriode(
            personIdent = personScenario.søker.ident,
            eksternePerioderResponse =
                EksternePerioderResponse(
                    perioder = mockPerioderMedOvergangsstønad,
                ),
        )

        val utvidetBehandlingDto: Ressurs<UtvidetBehandlingDto> =
            familieBaSakKlient().opprettBehandling(
                behandlingType = behandlingType,
                behandlingÅrsak = behandlingÅrsak,
                behandlingUnderkategori = BehandlingUnderkategori.UTVIDET,
                fagsakId = fagsak.id,
            )

        return fullførRestenAvBehandlingen(
            utvidetBehandlingDto = utvidetBehandlingDto.data!!,
            personScenario = personScenario,
            fagsak = fagsak,
            skalBegrunneSmåbarnstillegg = skalBegrunneSmåbarnstillegg,
        )
    }

    private fun fullførSatsendring(
        fagsakId: Long,
        satsendringsTidspunkt: YearMonth,
    ) {
        unmockkObject(SatsTidspunkt)
        autovedtakSatsendringService.kjørBehandling(SatsendringTaskDto(fagsakId, satsendringsTidspunkt))
        val satsendring = behandlingHentOgPersisterService.hentBehandlinger(fagsakId).first { it.erSatsendringNasjonal() }

        val iverksattBehandling =
            håndterIverksettingAvBehandling(
                behandlingEtterVurdering = satsendring,
                søkerFnr = satsendring.fagsak.aktør.aktivFødselsnummer(),
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                stegService = stegService,
                brevmalService = brevmalService,
            )

        if (!iverksattBehandling.erVedtatt() && iverksattBehandling.aktiv) throw Feil("Satsendringen er ikke utført $iverksattBehandling")
    }

    fun settAlleVilkårTilOppfylt(
        utvidetBehandlingDto: UtvidetBehandlingDto,
        barnFødselsdato: LocalDate,
    ) {
        utvidetBehandlingDto.personResultater.forEach { personResultatDto ->
            personResultatDto.vilkårResultater.filter { it.resultat == Resultat.IKKE_VURDERT }.forEach {
                familieBaSakKlient().putVilkår(
                    behandlingId = utvidetBehandlingDto.behandlingId,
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
    }

    private fun startEnRevurderingNyeOpplysningerMenIkkeFullfør(
        fagsak: MinimalFagsakDto,
        personScenario: ScenarioDto,
        barnFødselsdato: LocalDate,
    ): Behandling {
        val behandlingType = BehandlingType.REVURDERING
        val behandlingÅrsak = BehandlingÅrsak.SMÅBARNSTILLEGG

        efSakRestKlient.leggTilEksternPeriode(
            personScenario.søker.ident,
            EksternePerioderResponse(
                perioder =
                    listOf(
                        EksternPeriode(
                            personIdent = personScenario.søker.ident,
                            fomDato = barnFødselsdato.plusYears(1),
                            tomDato = LocalDate.now().minusMonths(1).førsteDagIInneværendeMåned(),
                            datakilde = Datakilde.EF,
                        ),
                    ),
            ),
        )
        val utvidetBehandlingDto: Ressurs<UtvidetBehandlingDto> =
            familieBaSakKlient().opprettBehandling(
                behandlingType = behandlingType,
                behandlingÅrsak = behandlingÅrsak,
                behandlingUnderkategori = BehandlingUnderkategori.UTVIDET,
                fagsakId = fagsak.id,
            )
        return behandlingHentOgPersisterService.hent(utvidetBehandlingDto.data!!.behandlingId)
    }

    fun fullførRestenAvBehandlingen(
        utvidetBehandlingDto: UtvidetBehandlingDto,
        personScenario: ScenarioDto,
        fagsak: MinimalFagsakDto,
        skalBegrunneSmåbarnstillegg: Boolean = false,
    ): Behandling {
        settAlleVilkårTilOppfylt(
            utvidetBehandlingDto = utvidetBehandlingDto,
            barnFødselsdato = barnFødselsdato,
        )

        familieBaSakKlient().validerVilkårsvurdering(
            behandlingId = utvidetBehandlingDto.behandlingId,
        )

        val utvidetBehandlingDtoEtterBehandlingsResultat =
            familieBaSakKlient().behandlingsresultatStegOgGåVidereTilNesteSteg(
                behandlingId = utvidetBehandlingDto.behandlingId,
            )

        val utvidetBehandlingDtoEtterVurderTilbakekreving =
            familieBaSakKlient().lagreTilbakekrevingOgGåVidereTilNesteSteg(
                utvidetBehandlingDtoEtterBehandlingsResultat.data!!.behandlingId,
                TilbakekrevingDto(Tilbakekrevingsvalg.IGNORER_TILBAKEKREVING, begrunnelse = "begrunnelse"),
            )

        val vedtaksperioderMedBegrunnelser =
            vedtaksperiodeService.hentUtvidetVedtaksperiodeMedBegrunnelserDto(
                utvidetBehandlingDtoEtterVurderTilbakekreving.data!!.behandlingId,
            )

        val utvidetVedtaksperiodeMedBegrunnelser = vedtaksperioderMedBegrunnelser.sortedBy { it.fom }.first()

        familieBaSakKlient().oppdaterVedtaksperiodeMedStandardbegrunnelser(
            vedtaksperiodeId = utvidetVedtaksperiodeMedBegrunnelser.id,
            putVedtaksperiodeMedStandardbegrunnelserDto =
                PutVedtaksperiodeMedStandardbegrunnelserDto(
                    standardbegrunnelser = utvidetVedtaksperiodeMedBegrunnelser.gyldigeBegrunnelser.filter(String::isNotEmpty).take(5),
                ),
        )
        if (skalBegrunneSmåbarnstillegg) {
            val småbarnstilleggVedtaksperioder =
                vedtaksperioderMedBegrunnelser.filter {
                    it.utbetalingsperiodeDetaljer
                        .filter { utbetalingsperiodeDetalj -> utbetalingsperiodeDetalj.ytelseType == YtelseType.SMÅBARNSTILLEGG }
                        .isNotEmpty()
                }

            småbarnstilleggVedtaksperioder.forEach { periode ->
                familieBaSakKlient().oppdaterVedtaksperiodeMedStandardbegrunnelser(
                    vedtaksperiodeId = periode.id,
                    putVedtaksperiodeMedStandardbegrunnelserDto =
                        PutVedtaksperiodeMedStandardbegrunnelserDto(
                            standardbegrunnelser =
                                listOf(
                                    Standardbegrunnelse.INNVILGET_SMÅBARNSTILLEGG.enumnavnTilString(),
                                ),
                        ),
                )
            }
        }

        val utvidetBehandlingDtoEtterSendTilBeslutter =
            familieBaSakKlient().sendTilBeslutter(behandlingId = utvidetBehandlingDtoEtterVurderTilbakekreving.data!!.behandlingId)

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
        return håndterIverksettingAvBehandling(
            behandlingEtterVurdering = behandlingHentOgPersisterService.finnAktivForFagsak(fagsakId = fagsak.id)!!,
            søkerFnr = personScenario.søker.ident,
            fagsakService = fagsakService,
            vedtakService = vedtakService,
            stegService = stegService,
            brevmalService = brevmalService,
        )
    }
}
