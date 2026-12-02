package no.nav.familie.ba.sak.kjerne.verdikjedetester

import no.nav.familie.ba.sak.datagenerator.lagSøknadDTO
import no.nav.familie.ba.sak.ekstern.restDomene.EndretUtbetalingAndelDto
import no.nav.familie.ba.sak.ekstern.restDomene.PersonResultatDto
import no.nav.familie.ba.sak.ekstern.restDomene.RegistrerSøknadDto
import no.nav.familie.ba.sak.ekstern.restDomene.UtvidetBehandlingDto
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.beregning.domene.AndelTilkjentYtelseRepository
import no.nav.familie.ba.sak.kjerne.endretutbetaling.domene.Årsak
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.ScenarioDto
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.ScenarioPersonDto
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.stubScenario
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.UtdypendeVilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.kontrakter.felles.Ressurs
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class EndretUtbetalingAndelTest(
    @param:Autowired private val andelTilkjentYtelseRepository: AndelTilkjentYtelseRepository,
    @param:Autowired private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
) : AbstractVerdikjedetest() {
    @Test
    fun `Skal teste at endret utbetalingsandel overskriver eksisterende utbetalingsandel`() {
        // Arrange
        val (scenario, utvidetBehandlingDto) = genererBehandlingsresultat()

        val endretFom = YearMonth.of(2021, 9)
        val endretTom = YearMonth.of(2021, 11)

        val endretUtbetalingAndelDto =
            EndretUtbetalingAndelDto(
                id = null,
                personIdenter = listOf(scenario.barna.first().ident),
                prosent = BigDecimal(0),
                fom = endretFom,
                tom = endretTom,
                årsak = Årsak.DELT_BOSTED,
                avtaletidspunktDeltBosted = LocalDate.now(),
                søknadstidspunkt = LocalDate.now(),
                begrunnelse = "begrunnelse",
                erTilknyttetAndeler = true,
            )

        // Act
        familieBaSakKlient().leggTilEndretUtbetalingAndel(
            utvidetBehandlingDto.data!!.behandlingId,
            endretUtbetalingAndelDto,
        )

        // Assert
        val andelerTilkjentYtelseMedEndretPeriode =
            andelTilkjentYtelseRepository.finnAndelerTilkjentYtelseForBehandling(behandlingId = utvidetBehandlingDto.data!!.behandlingId)

        val endretAndeleTilkjentYtelse =
            andelerTilkjentYtelseMedEndretPeriode.single { it.kalkulertUtbetalingsbeløp == 0 }

        Assertions.assertEquals(
            endretFom,
            endretAndeleTilkjentYtelse.stønadFom,
        )

        Assertions.assertEquals(
            endretTom,
            endretAndeleTilkjentYtelse.stønadTom,
        )

        val utbetalingAndeleTilkjentYtelse =
            andelerTilkjentYtelseMedEndretPeriode.filter { it.kalkulertUtbetalingsbeløp != 0 }

        Assertions.assertNotNull(
            utbetalingAndeleTilkjentYtelse.firstOrNull { it.stønadTom == endretFom.minusMonths(1) },
        )

        Assertions.assertNotNull(
            utbetalingAndeleTilkjentYtelse.firstOrNull { it.stønadFom == endretTom.plusMonths(1) },
        )
    }

    @Test
    fun `Skal teste at fjernet endret utbetalingsandel oppretter tidligere eksisterende utbetalingsandel`() {
        // Arrange
        val (scenario, utvidetBehandlingDto) = genererBehandlingsresultat()

        val endretFom = YearMonth.of(2021, 9)
        val endretTom = YearMonth.of(2021, 11)

        val endretUtbetalingAndelDto =
            EndretUtbetalingAndelDto(
                id = null,
                personIdenter = listOf(scenario.barna.first().ident),
                prosent = BigDecimal(0),
                fom = endretFom,
                tom = endretTom,
                årsak = Årsak.DELT_BOSTED,
                avtaletidspunktDeltBosted = LocalDate.now(),
                søknadstidspunkt = LocalDate.now(),
                begrunnelse = "begrunnelse",
                erTilknyttetAndeler = true,
            )

        val utvidetBehandlingDtoEtterEndretPeriode =
            familieBaSakKlient().leggTilEndretUtbetalingAndel(
                utvidetBehandlingDto.data!!.behandlingId,
                endretUtbetalingAndelDto,
            )

        val endretUtbetalingAndelId =
            utvidetBehandlingDtoEtterEndretPeriode.data!!
                .endretUtbetalingAndeler
                .first()
                .id

        // Act
        familieBaSakKlient().fjernEndretUtbetalingAndel(
            utvidetBehandlingDto.data!!.behandlingId,
            endretUtbetalingAndelId!!,
        )

        // Assert
        val andelerTilkjentYtelseEtterFjeringAvEndretUtbetaling =
            andelTilkjentYtelseRepository.finnAndelerTilkjentYtelseForBehandling(behandlingId = utvidetBehandlingDto.data!!.behandlingId)

        Assertions.assertNotNull(
            andelerTilkjentYtelseEtterFjeringAvEndretUtbetaling.firstOrNull { it.stønadFom == endretFom },
        )

        Assertions.assertNotNull(
            andelerTilkjentYtelseEtterFjeringAvEndretUtbetaling.firstOrNull { it.stønadTom == YearMonth.of(2021, 12) },
        )
    }

    private fun genererBehandlingsresultat(): Pair<ScenarioDto, Ressurs<UtvidetBehandlingDto>> {
        val barnFødselsdato = LocalDate.of(2020, 1, 3)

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
            ).also { stubScenario(it) }

        val søkersIdent = scenario.søker.ident

        val fagsak = familieBaSakKlient().opprettFagsak(søkersIdent = søkersIdent)
        val fagsakDtoMedBehandling =
            familieBaSakKlient().opprettBehandling(
                behandlingUnderkategori = BehandlingUnderkategori.ORDINÆR,
                fagsakId = fagsak.data!!.id,
            )

        val behandling = behandlingHentOgPersisterService.hent(fagsakDtoMedBehandling.data!!.behandlingId)
        val registrerSøknadDto =
            RegistrerSøknadDto(
                søknad =
                    lagSøknadDTO(
                        søkerIdent = scenario.søker.ident,
                        barnasIdenter = scenario.barna.map { it.ident },
                        underkategori = BehandlingUnderkategori.ORDINÆR,
                    ),
                bekreftEndringerViaFrontend = false,
            )
        val utvidetBehandlingDto: Ressurs<UtvidetBehandlingDto> =
            familieBaSakKlient().registrererSøknad(
                behandlingId = behandling.id,
                registrerSøknadDto = registrerSøknadDto,
            )

        utvidetBehandlingDto.data!!.personResultater.forEach { personResultatDto ->
            personResultatDto.vilkårResultater.forEach {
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
                                        utdypendeVilkårsvurderinger =
                                            listOfNotNull(
                                                if (it.vilkårType == Vilkår.BOR_MED_SØKER) UtdypendeVilkårsvurdering.DELT_BOSTED else null,
                                            ),
                                        begrunnelse = "Oppfylt",
                                    ),
                                ),
                        ),
                )
            }
        }

        familieBaSakKlient().validerVilkårsvurdering(
            behandlingId = utvidetBehandlingDto.data!!.behandlingId,
        )

        val fagsakDtoEtterBehandlingsresultat =
            familieBaSakKlient().behandlingsresultatStegOgGåVidereTilNesteSteg(
                behandlingId = utvidetBehandlingDto.data!!.behandlingId,
            )
        return Pair(scenario, fagsakDtoEtterBehandlingsresultat)
    }
}
