package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.mockk.every
import io.mockk.mockk
import no.nav.familie.ba.sak.common.DatoIntervallEntitet
import no.nav.familie.ba.sak.config.featureToggle.FeatureToggle
import no.nav.familie.ba.sak.config.featureToggle.FeatureToggleService
import no.nav.familie.ba.sak.cucumber.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.lagAktør
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagGrUkjentBostedBostedsadresse
import no.nav.familie.ba.sak.datagenerator.lagGrVegadresseBostedsadresse
import no.nav.familie.ba.sak.datagenerator.lagGrVegadresseDeltBosted
import no.nav.familie.ba.sak.datagenerator.lagGrVegadresseOppholdsadresse
import no.nav.familie.ba.sak.datagenerator.lagPerson
import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.lagSøknad
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.vilkårsvurdering.utfall.VilkårIkkeOppfyltÅrsak
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.vilkårsvurdering.utfall.VilkårKanskjeOppfyltÅrsak
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Medlemskap
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.domene.PersonIdent
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.opphold.GrOpphold
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.statsborgerskap.GrStatsborgerskap
import no.nav.familie.ba.sak.kjerne.personident.Personident
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.UtdypendeVilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.MIDLERTIDIG
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.PERMANENT
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.slf4j.LoggerFactory
import java.time.LocalDate

class PreutfyllBosattIRiketServiceTest {
    private val persongrunnlagService: PersongrunnlagService = mockk(relaxed = true)
    private val featureToggleService: FeatureToggleService = mockk()

    private val preutfyllBosattIRiketService =
        PreutfyllBosattIRiketService(
            persongrunnlagService = persongrunnlagService,
            featureToggleService = featureToggleService,
        )

    @BeforeEach
    fun setUp() {
        every { featureToggleService.isEnabled(FeatureToggle.OPPFYLL_BOSATT_I_RIKET_BASERT_PÅ_OPPHOLDSTILLATELSE) } returns false
    }

    @Test
    fun `skal lage preutfylt vilkårresultat basert på data fra pdl`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also {
                    it.barna.forEach { barn ->
                        barn.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusYears(4),
                                            tom = LocalDate.now().minusYears(3),
                                        ),
                                    matrikkelId = 12345L,
                                ),
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusYears(3).plusDays(1),
                                            tom = LocalDate.now().minusYears(2),
                                        ),
                                    matrikkelId = 54321L,
                                ),
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusYears(1),
                                            tom = null,
                                        ),
                                    matrikkelId = 98765L,
                                ),
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusMonths(6),
                                            tom = null,
                                        ),
                                    matrikkelId = 98764L,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET } ?: emptyList()

        assertThat(vilkårResultat).hasSize(3)
        assertThat(vilkårResultat.first().periodeFom).isEqualTo(LocalDate.now().minusYears(4))
        assertThat(vilkårResultat.first().periodeTom).isEqualTo(LocalDate.now().minusYears(2))
        assertThat(vilkårResultat.last().periodeFom).isEqualTo(LocalDate.now().minusYears(1))
        assertThat(vilkårResultat.find { it.resultat == Resultat.IKKE_OPPFYLT }).isNotNull
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.begrunnelseForManuellKontroll).isNull()
            assertThat(it.erOpprinneligPreutfyltIBehandling).isEqualTo(behandling.id)
        }
    }

    @Test
    fun `skal gi ett oppfylt bosatt i riket vilkår fra eldste barns fødselsdato for søker som flyttet innenfor Norge mindre enn 12 mnd før fødselen`() {
        // Arrange
        val behandling = lagBehandling()
        val barnFødselsdato = LocalDate.now().minusMonths(1)
        val søkerAktør = lagAktør()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                barnasFødselsdatoer = listOf(barnFødselsdato),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnAktør = listOf(barnAktør),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.personer.forEach {
                    it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                    when (it.type) {
                        PersonType.SØKER -> {
                            // Historiske adresser fra PDL mangler til-og-med og avsluttes av neste adresse
                            it.bostedsadresser =
                                mutableListOf(
                                    lagGrVegadresseBostedsadresse(
                                        periode = DatoIntervallEntitet(fom = barnFødselsdato.minusMonths(5)),
                                        matrikkelId = 22222L,
                                    ),
                                    lagGrVegadresseBostedsadresse(
                                        periode = DatoIntervallEntitet(fom = barnFødselsdato.minusYears(3)),
                                        matrikkelId = 11111L,
                                    ),
                                )
                        }

                        else -> {
                            it.bostedsadresser =
                                mutableListOf(
                                    lagGrVegadresseBostedsadresse(
                                        periode = DatoIntervallEntitet(fom = barnFødselsdato),
                                        matrikkelId = 22222L,
                                    ),
                                )
                        }
                    }
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad = null)

        // Assert
        val vilkårResultater =
            vilkårsvurdering.personResultater
                .single { it.aktør == søkerAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultater).hasSize(1)

        val vilkårResultat = vilkårResultater.single()
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(vilkårResultat.periodeFom).isEqualTo(barnFødselsdato)
        assertThat(vilkårResultat.periodeTom).isNull()
        assertThat(vilkårResultat.begrunnelse).isEqualTo(PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT + "- Norsk bostedsadresse i mer enn 12 måneder.")
    }

    @Test
    fun `skal gi vilkårsresultat IKKE_OPPFYLT hvis bosatt i riket er mindre enn 12 mnd`() {
        // Arrange
        val behandling = lagBehandling()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, søkerPersonIdent = randomFnr(), barnasIdenter = listOf(randomFnr())).also { grunnlag ->
                grunnlag.personer.forEach { person ->
                    person.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusMonths(6),
                                        tom = LocalDate.now().minusMonths(4),
                                    ),
                                matrikkelId = 12345L,
                            ),
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusMonths(4).plusDays(1),
                                        tom = LocalDate.now().minusMonths(2),
                                    ),
                                matrikkelId = 54321L,
                            ),
                        )
                }
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = persongrunnlag.barna.first().aktør),
                    )
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag
        val barn = persongrunnlag.barna.first()
        val digitalSøknad =
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barn.aktør.aktivFødselsnummer() to false),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barn.aktør.aktivFødselsnummer() to true),
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        vilkårsvurdering.personResultater.forEach { personResultat ->
            val bosattIRiketVilkårResultat = personResultat.vilkårResultater.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
            assertThat(bosattIRiketVilkårResultat.first().resultat).isEqualTo(Resultat.IKKE_OPPFYLT)
            assertThat(bosattIRiketVilkårResultat.find { it.resultat == Resultat.IKKE_OPPFYLT }).isNotNull
            assertThat(bosattIRiketVilkårResultat).allSatisfy {
                assertThat(it.begrunnelseForManuellKontroll).isNull()
            }
        }
    }

    @Test
    fun `skal filterer bort adresser hvor fom og tom er null`() {
        // Arrange
        val behandling = lagBehandling()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, søkerPersonIdent = randomFnr(), barnasIdenter = listOf(randomFnr()))
                .also { grunnlag ->
                    grunnlag.personer.forEach { person ->
                        person.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.of(1980, 1, 1),
                                            tom = null,
                                        ),
                                    matrikkelId = 1L,
                                ),
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            fom = null,
                                            tom = null,
                                        ),
                                    matrikkelId = 2L,
                                ),
                            )
                    }
                }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = persongrunnlag.barna.first().aktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .first()
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat).hasSize(1)
        assertThat(vilkårResultat.first().resultat).isEqualTo(Resultat.OPPFYLT)
    }

    @Test
    fun `skal ikke gi oppfylt i siste periode hvis den er under 12 mnd og søker ikke planlegger å bo i Norge neste 12`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also {
                    it.personer.forEach { it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList() }
                    it.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            LocalDate.now().minusMonths(6),
                                            LocalDate.now().minusMonths(4),
                                        ),
                                    matrikkelId = 12345L,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør),
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad =
            lagSøknad(
                søkerPlanleggerÅBoINorge12Mnd = false,
                søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false,
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnAktør.aktivFødselsnummer() to false),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnAktør.aktivFødselsnummer() to true),
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET } ?: emptyList()
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.resultat).isEqualTo(Resultat.IKKE_OPPFYLT)
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Test
    fun `skal sette søkers bosatt i riket til ikke vurdert selv om søker planlegger å bo i Norge neste 12 mnd, fordi spørsmålet bare stilles etter nei på opphold i Norge`() {
        // Arrange
        val behandling = lagBehandling()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(randomFnr()),
            ).also {
                it.personer.forEach {
                    it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(LocalDate.now().minusMonths(8), null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = persongrunnlag.søker.aktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single { it.erSøkersResultater() }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
    }

    @Test
    fun `skal gi ikke vurdert i siste periode hvis den er under 12 mnd og søker planlegger å bo i Norge neste 12`() {
        // Arrange
        val behandling = lagBehandling()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(randomFnr()),
            ).also {
                it.personer.forEach {
                    it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(LocalDate.now().minusMonths(8), null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = persongrunnlag.søker.aktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.erSøkersResultater() }
                ?.vilkårResultater
                ?.find { it.vilkårType == Vilkår.BOSATT_I_RIKET }!!
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(vilkårResultat.begrunnelse).isEqualTo("Ikke fylt ut automatisk\n- Personen har oppgitt at hen planlegger å bo i Norge i minst 12 måneder, men registeropplysningene gir ikke grunnlag for å oppfylle vilkåret.")
        assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
    }

    @Test
    fun `skal sette barnets bosatt i riket til ikke vurdert selv om barnet planlegger å bo i Norge neste 12 mnd, fordi spørsmålet bare stilles når barnet har oppholdt seg utenfor Norge`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnAktør = listOf(barnAktør),
            ).also {
                it.personer.forEach {
                    it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(LocalDate.now().minusMonths(2), null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            person = lagPerson(personIdent = PersonIdent(barnAktør.aktivFødselsnummer()), type = PersonType.BARN),
                            resultat = Resultat.OPPFYLT,
                            periodeFom = LocalDate.now().minusMonths(2),
                            periodeTom = null,
                            lagFullstendigVilkårResultat = true,
                            personType = PersonType.BARN,
                            vilkårType = Vilkår.BOSATT_I_RIKET,
                            erDeltBosted = false,
                            erDeltBostedSkalIkkeDeles = false,
                            erEksplisittAvslagPåSøknad = false,
                        ),
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad =
            lagSøknad(
                søkerPlanleggerÅBoINorge12Mnd = false,
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnAktør.aktivFødselsnummer() to true),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnAktør.aktivFødselsnummer() to true),
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single { it.aktør == barnAktør }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(vilkårResultat.begrunnelse).isEqualTo("Ikke fylt ut automatisk\n- Personen har oppgitt at hen planlegger å bo i Norge i minst 12 måneder, men registeropplysningene gir ikke grunnlag for å oppfylle vilkåret.")
        assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
    }

    @Test
    fun `skal sette barnets vilkår til ikke vurdert ved motstrid mellom søknad og registeropplysninger`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnAktør = listOf(barnAktør),
            ).also {
                it.personer.forEach {
                    it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(LocalDate.now().minusMonths(2), null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            person = lagPerson(personIdent = PersonIdent(barnAktør.aktivFødselsnummer()), type = PersonType.BARN),
                            resultat = Resultat.OPPFYLT,
                            periodeFom = LocalDate.now().minusMonths(2),
                            periodeTom = null,
                            lagFullstendigVilkårResultat = true,
                            personType = PersonType.BARN,
                            vilkårType = Vilkår.BOSATT_I_RIKET,
                            erDeltBosted = false,
                            erDeltBostedSkalIkkeDeles = false,
                            erEksplisittAvslagPåSøknad = false,
                        ),
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad =
            lagSøknad(
                søkerPlanleggerÅBoINorge12Mnd = false,
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnAktør.aktivFødselsnummer() to true),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnAktør.aktivFødselsnummer() to false),
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single { it.aktør == barnAktør }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(vilkårResultat.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
        assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
    }

    @Test
    fun `ved ingen digital søknad skal vurdering settes til ikke vurdert ved adresse som ikke har vart lengre enn 12 mnd omfatter fødselsdato`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnAktør = listOf(barnAktør),
            ).also {
                it.personer.forEach {
                    it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(LocalDate.now().minusMonths(2), null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            person = lagPerson(personIdent = PersonIdent(barnAktør.aktivFødselsnummer()), type = PersonType.BARN),
                            resultat = Resultat.OPPFYLT,
                            periodeFom = LocalDate.now().minusMonths(2),
                            periodeTom = null,
                            lagFullstendigVilkårResultat = true,
                            personType = PersonType.BARN,
                            vilkårType = Vilkår.BOSATT_I_RIKET,
                            erDeltBosted = false,
                            erDeltBostedSkalIkkeDeles = false,
                            erEksplisittAvslagPåSøknad = false,
                        ),
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.first { it.vilkårType == Vilkår.BOSATT_I_RIKET }!!
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(vilkårResultat.evalueringÅrsaker.first()).isEqualTo(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
        assertThat(vilkårResultat.erAutomatiskVurdert).isFalse()
        assertThat(vilkårResultat.begrunnelse).isEqualTo(
            "Ikke fylt ut automatisk\n- Personen har hatt norsk bostedsadresse i 12 måneder eller mindre. Det finnes ingen digital søknad som viser om personen planlegger å bo i Norge i minst 12 måneder.",
        )
    }

    @Test
    fun `skal ikke ta med perioder før angitt dato`() {
        // Arrange
        val søkerFnr = randomFnr()
        val barnFnr = randomFnr()
        val behandling = lagBehandling()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                søkerPersonIdent = søkerFnr,
                barnasIdenter = listOf(barnFnr),
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(10)),
            ).also { grunnlag ->
                grunnlag.personer.forEach {
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        LocalDate.now().minusYears(20),
                                        LocalDate.now().minusYears(15),
                                    ),
                                matrikkelId = 12345L,
                            ),
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        LocalDate.now().minusYears(12),
                                        LocalDate.now().minusYears(5),
                                    ),
                                matrikkelId = 54321L,
                            ),
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        LocalDate.now().minusYears(1),
                                        null,
                                    ),
                                matrikkelId = 98765L,
                            ),
                        )
                }
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = persongrunnlag.søker.aktør),
                    )
            }

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.erSøkersResultater() }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET } ?: emptyList()
        assertThat(vilkårResultat).hasSize(3)
        assertThat(vilkårResultat.first().periodeFom).isEqualTo(LocalDate.now().minusYears(10))
        assertThat(vilkårResultat.first().periodeTom).isEqualTo(LocalDate.now().minusYears(5))
        assertThat(vilkårResultat.first().vilkårType).isEqualTo(Vilkår.BOSATT_I_RIKET)

        assertThat(vilkårResultat.last().periodeFom).isEqualTo(LocalDate.now().minusYears(1))
        assertThat(vilkårResultat.find { it.resultat == Resultat.IKKE_OPPFYLT }).isNotNull

        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["NOR", "USA"])
    fun `skal sette søkers bosatt i riket til ikke vurdert når søker har svart nei på sammenhengende opphold i Norge selv om registerdata gir oppfylt`(
        statsborgerskap: String,
    ) {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val barnAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                søkerAktør = søkerAktør,
                barnAktør = listOf(barnAktør),
            ).also { grunnlag ->
                grunnlag.personer.forEach { person ->
                    person.statsborgerskap = mutableListOf(GrStatsborgerskap(landkode = statsborgerskap, person = person))
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(fom = person.fødselsdato, tom = null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør),
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør),
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad =
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnAktør.aktivFødselsnummer() to true),
                søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false,
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør, barnAktør), digitalSøknad)

        // Assert
        val bosattIRiketForSøker =
            vilkårsvurdering.personResultater
                .single { it.aktør == søkerAktør }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(bosattIRiketForSøker.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(bosattIRiketForSøker.periodeFom).isNull()
        assertThat(bosattIRiketForSøker.periodeTom).isNull()
        assertThat(bosattIRiketForSøker.erAutomatiskVurdert).isFalse()
        assertThat(bosattIRiketForSøker.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
        assertThat(bosattIRiketForSøker.begrunnelseForManuellKontroll).isNull()
        assertThat(bosattIRiketForSøker.erOpprinneligPreutfyltIBehandling).isEqualTo(behandling.id)

        val bosattIRiketForBarn =
            vilkårsvurdering.personResultater
                .single { it.aktør == barnAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(bosattIRiketForBarn).isNotEmpty().allSatisfy { assertThat(it.resultat).isEqualTo(Resultat.OPPFYLT) }
    }

    @Test
    fun `skal sette bosatt i riket til ikke vurdert kun for barnet søker har oppgitt har oppholdt seg utenfor Norge selv om registerdata gir oppfylt`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val barnSomHarOppholdtSegUtenforNorge = randomAktør()
        val barnSomHarOppholdtSegINorge = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(barnSomHarOppholdtSegUtenforNorge.aktivFødselsnummer(), barnSomHarOppholdtSegINorge.aktivFødselsnummer()),
                søkerAktør = søkerAktør,
                barnAktør = listOf(barnSomHarOppholdtSegUtenforNorge, barnSomHarOppholdtSegINorge),
            ).also { grunnlag ->
                grunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(fom = person.fødselsdato, tom = null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør),
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnSomHarOppholdtSegUtenforNorge),
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnSomHarOppholdtSegINorge),
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad =
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd =
                    mapOf(
                        barnSomHarOppholdtSegUtenforNorge.aktivFødselsnummer() to false,
                        barnSomHarOppholdtSegINorge.aktivFødselsnummer() to false,
                    ),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd =
                    mapOf(
                        barnSomHarOppholdtSegUtenforNorge.aktivFødselsnummer() to true,
                        barnSomHarOppholdtSegINorge.aktivFødselsnummer() to false,
                    ),
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val bosattIRiketForBarnSomHarOppholdtSegUtenforNorge =
            vilkårsvurdering.personResultater
                .single { it.aktør == barnSomHarOppholdtSegUtenforNorge }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(bosattIRiketForBarnSomHarOppholdtSegUtenforNorge.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(bosattIRiketForBarnSomHarOppholdtSegUtenforNorge.periodeFom).isNull()
        assertThat(bosattIRiketForBarnSomHarOppholdtSegUtenforNorge.erAutomatiskVurdert).isFalse()
        assertThat(bosattIRiketForBarnSomHarOppholdtSegUtenforNorge.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
        assertThat(bosattIRiketForBarnSomHarOppholdtSegUtenforNorge.begrunnelseForManuellKontroll).isNull()
        assertThat(bosattIRiketForBarnSomHarOppholdtSegUtenforNorge.erOpprinneligPreutfyltIBehandling).isEqualTo(behandling.id)

        listOf(søkerAktør, barnSomHarOppholdtSegINorge).forEach { aktør ->
            val bosattIRiket =
                vilkårsvurdering.personResultater
                    .single { it.aktør == aktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
            assertThat(bosattIRiket).isNotEmpty().allSatisfy { assertThat(it.resultat).isEqualTo(Resultat.OPPFYLT) }
        }
    }

    @Test
    fun `skal sette barnets bosatt i riket til ikke vurdert når søknaden har barnets tidligere ident`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = randomAktør()
        val tidligereIdentBarn = randomFnr()
        barnAktør.personidenter.add(Personident(fødselsnummer = tidligereIdentBarn, aktør = barnAktør, aktiv = false))
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnAktør = listOf(barnAktør),
            ).also { grunnlag ->
                grunnlag.barna.single().bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = grunnlag.barna.single().fødselsdato, tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad =
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(tidligereIdentBarn to false),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(tidligereIdentBarn to true),
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad)

        // Assert
        val bosattIRiketForBarn =
            vilkårsvurdering.personResultater
                .single { it.aktør == barnAktør }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(bosattIRiketForBarn.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(bosattIRiketForBarn.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
        assertThat(bosattIRiketForBarn.begrunnelseForManuellKontroll).isNull()
    }

    @Test
    fun `skal preutfylle søkers bosatt i riket fra registerdata når søker har svart ja på sammenhengende opphold i Norge`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = grunnlag.søker.fødselsdato, tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = true),
        )

        // Assert
        val bosattIRiketForSøker =
            vilkårsvurdering.personResultater
                .single { it.aktør == søkerAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(bosattIRiketForSøker).isNotEmpty().allSatisfy {
            assertThat(it.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1])
    fun `skal kreve strengt mer enn 12 måneders sammenhengende botid`(ekstraDager: Int) {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val bostedsperiodeFom = LocalDate.now().minusMonths(12).minusDays(ekstraDager.toLong())
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = bostedsperiodeFom, tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag
        val digitalSøknad =
            lagSøknad(
                søkerPlanleggerÅBoINorge12Mnd = true,
                søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = ekstraDager == 1,
            )

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(if (ekstraDager == 1) Resultat.OPPFYLT else Resultat.IKKE_VURDERT)
    }

    @Test
    fun `skal gi nøyaktig motstridsbegrunnelse når søker svarer ja men registeret viser kortere sammenhengende botid`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = LocalDate.now().minusMonths(4), tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = true),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(vilkårResultat.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `skal sammenligne barnets utenlandsopphold motsatt vei også når barnet er under 12 måneder`(harOppholdtSegUtenforNorge: Boolean) {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = randomAktør()
        val fødselsdato = LocalDate.now().minusMonths(2)
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(fødselsdato),
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnAktør = listOf(barnAktør),
            ).also { grunnlag ->
                grunnlag.barna.single().statsborgerskap = mutableListOf()
                grunnlag.barna.single().bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = fødselsdato, tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(barnAktør),
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnAktør.aktivFødselsnummer() to true),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnAktør.aktivFødselsnummer() to harOppholdtSegUtenforNorge),
            ),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        if (harOppholdtSegUtenforNorge) {
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
            assertThat(vilkårResultat.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
        } else {
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `skal vurdere planlagt opphold når bostedsopplysninger mangler`(planleggerÅBoINorge: Boolean) {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.personer.forEach {
                    it.statsborgerskap = mutableListOf()
                    it.bostedsadresser = mutableListOf()
                }
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = planleggerÅBoINorge, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(if (planleggerÅBoINorge) Resultat.IKKE_VURDERT else Resultat.IKKE_OPPFYLT)
        if (planleggerÅBoINorge) {
            assertThat(vilkårResultat.periodeFom).isNull()
        } else {
            assertThat(vilkårResultat.periodeFom).isEqualTo(LocalDate.now().minusYears(2))
        }
    }

    @Test
    fun `skal ikke tolke fremtidig åpen bostedsperiode som opptjent botid`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = LocalDate.now().plusYears(2), tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
    }

    @Test
    fun `skal ikke summere historisk botid over adressehull ved sammenligning med søknaden`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = LocalDate.now().minusYears(2)),
                            matrikkelId = 12345L,
                        ),
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = LocalDate.now().minusMonths(3), tom = null),
                            matrikkelId = 54321L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = true),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(vilkårResultat.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
    }

    @Test
    fun `skal beholde historisk oppfylt periode og vurdere nåværende kort botid separat ved ja på planlagt opphold`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val historiskFom = LocalDate.now().minusYears(4)
        val historiskTom = LocalDate.now().minusYears(2)
        val gjeldendeFom = LocalDate.now().minusMonths(3)
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(10)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = historiskFom, tom = historiskTom),
                            matrikkelId = 12345L,
                        ),
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = gjeldendeFom, tom = null),
                            matrikkelId = 54321L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false),
        )

        // Assert
        val resultater =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(resultater.single { it.periodeFom == historiskFom }.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(resultater.single { it.periodeFom == gjeldendeFom }.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(resultater.single { it.periodeFom == historiskFom }.periodeTom).isEqualTo(historiskTom)
    }

    @Test
    fun `skal beholde historisk oppfylt periode og legge til ikke vurdert når søker ikke er bosatt nå`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val historiskFom = LocalDate.now().minusYears(4)
        val historiskTom = LocalDate.now().minusYears(2)
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(10)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = historiskFom, tom = historiskTom),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false),
        )

        // Assert
        val resultater =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(resultater.single { it.periodeFom == historiskFom }.resultat).isEqualTo(Resultat.OPPFYLT)
        val gjeldendeResultat = resultater.single { it.resultat == Resultat.IKKE_VURDERT }
        assertThat(gjeldendeResultat.periodeFom).isEqualTo(historiskTom.plusDays(1))
        assertThat(gjeldendeResultat.periodeTom).isNull()
        assertThat(gjeldendeResultat.begrunnelse).contains("ingen gjeldende bostedsperiode i Norge")
        assertThat(resultater).allSatisfy { assertThat(it.periodeFom).isNotNull() }
        resultater.sortedBy { it.periodeFom }.zipWithNext().forEach { (forrige, neste) ->
            assertThat(forrige.periodeTom).isNotNull().isBefore(neste.periodeFom)
        }
    }

    @Test
    fun `skal la nei på planlagt opphold overstyre mer enn 12 måneders registrert botid`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(10)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = LocalDate.now().minusMonths(13), tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = false, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = true),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_OPPFYLT)
        assertThat(vilkårResultat.begrunnelse).contains("Personen har oppgitt i søknaden at hen ikke planlegger å bo i Norge i minst 12 måneder.")
        assertThat(vilkårResultat.evalueringÅrsaker).isEmpty()
    }

    @Test
    fun `skal la nei på planlagt opphold overstyre fødsel og nordisk statsborgerskap`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = randomAktør()
        val fødselsdato = LocalDate.now().minusMonths(2)
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(fødselsdato),
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnAktør = listOf(barnAktør),
            ).also { grunnlag ->
                grunnlag.barna.single().statsborgerskap =
                    mutableListOf(
                        GrStatsborgerskap(
                            landkode = "DNK",
                            gyldigPeriode = DatoIntervallEntitet(fom = fødselsdato, tom = null),
                            person = grunnlag.barna.single(),
                        ),
                    )
                grunnlag.barna.single().bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = fødselsdato, tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(barnAktør),
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnAktør.aktivFødselsnummer() to false),
                barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnAktør.aktivFødselsnummer() to false),
            ),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_OPPFYLT)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `skal oppfylle botid for ukjent eller statsløst statsborgerskap`(erStatsløs: Boolean) {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(randomFnr()),
                søkerAktør = søkerAktør,
            ).also { grunnlag ->
                grunnlag.søker.statsborgerskap =
                    mutableListOf(
                        GrStatsborgerskap(
                            landkode = "ZZZ",
                            medlemskap = if (erStatsløs) Medlemskap.STATSLØS else Medlemskap.UKJENT,
                            person = grunnlag.søker,
                        ),
                    )
                grunnlag.søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(
                            periode = DatoIntervallEntitet(fom = LocalDate.now().minusMonths(12).minusDays(1), tom = null),
                            matrikkelId = 12345L,
                        ),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering,
            listOf(søkerAktør),
            lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = true),
        )

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
    }

    @Test
    fun `skal gi oppfylt på 12 måneders krav for nordiske statsborgere`() {
        // Arrange
        val behandling = lagBehandling()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(randomFnr()),
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(10)),
            ).also { grunnlag ->
                grunnlag.personer.forEach {
                    it.statsborgerskap =
                        mutableListOf(
                            GrStatsborgerskap(
                                landkode = "DNK",
                                gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                id = 0,
                                person = it,
                            ),
                        )
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(LocalDate.now().minusMonths(12), LocalDate.now().minusMonths(5)),
                                matrikkelId = 12345L,
                            ),
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(LocalDate.now().minusMonths(1), null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = persongrunnlag.søker.aktør),
                    )
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad = lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val vilkårResultat = vilkårsvurdering.personResultater.find { it.erSøkersResultater() }?.vilkårResultater ?: emptyList()
        val ikkeOppfyltPeriode = vilkårResultat.find { it.resultat == Resultat.IKKE_OPPFYLT }
        assertThat(ikkeOppfyltPeriode).`as`("Forventer én IKKE_OPPFYLT periode").isNotNull
        assertThat(ikkeOppfyltPeriode?.periodeFom).`as`("Ikke oppfylt periode fom").isEqualTo(LocalDate.now().minusMonths(5).plusDays(1))
        assertThat(ikkeOppfyltPeriode?.periodeTom).`as`("Ikke oppfylt periode tom").isEqualTo(LocalDate.now().minusMonths(1).minusDays(1))

        val oppfyltPeriode1 = vilkårResultat.find { it.periodeFom == LocalDate.now().minusMonths(12) }
        assertThat(oppfyltPeriode1?.resultat).`as`("Forventer OPPFYLT periode for 12 måneder siden").isEqualTo(Resultat.OPPFYLT)
        assertThat(oppfyltPeriode1?.periodeTom).`as`("Oppfylt periode for 12 måneder siden tom").isEqualTo(LocalDate.now().minusMonths(5))

        val oppfyltPeriode2 = vilkårResultat.find { it.periodeFom == LocalDate.now().minusMonths(1) }
        assertThat(oppfyltPeriode2?.resultat).`as`("Forventer OPPFYLT periode for 1 måned siden").isEqualTo(Resultat.OPPFYLT)
        assertThat(oppfyltPeriode2?.periodeTom).`as`("Oppfylt periode for 1 måned siden tom").isNull()

        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Test
    fun `skal gi oppfylt på 12 måneders krav for nordiske statsborgere selv hvis det er dobbelt statsborgerskap`() {
        // Arrange
        val behandling = lagBehandling()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(randomFnr()),
            ).also { grunnlag ->
                grunnlag.personer.forEach {
                    it.statsborgerskap =
                        mutableListOf(
                            GrStatsborgerskap(landkode = "DNK", gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null), person = it),
                            GrStatsborgerskap(landkode = "NOR", gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(1), tom = null), person = it),
                            GrStatsborgerskap(landkode = "AUT", gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(5), tom = LocalDate.now().minusYears(1)), person = it),
                        )
                    it.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        LocalDate.now().minusYears(5),
                                        LocalDate.now().minusYears(4).minusMonths(2),
                                    ),
                                matrikkelId = 12345L,
                            ),
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        LocalDate.now().minusYears(1),
                                        null,
                                    ),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = persongrunnlag.søker.aktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        val digitalSøknad = lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.erSøkersResultater() }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET } ?: emptyList()
        val ikkeOppfyltPeriode = vilkårResultat.filter { it.resultat == Resultat.IKKE_OPPFYLT }
        assertThat(ikkeOppfyltPeriode.size).isEqualTo(2)

        val oppfyltPeriode = vilkårResultat.find { it.resultat == Resultat.OPPFYLT }
        assertThat(oppfyltPeriode).`as`("Forventer én OPPFYLT periode").isNotNull
        assertThat(oppfyltPeriode?.periodeFom).`as`("Oppfylt periode fom").isEqualTo(LocalDate.now().minusYears(1))
        assertThat(oppfyltPeriode?.periodeTom).`as`("Oppfylt periode tom").isNull()
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Test
    fun `skal oppfylle vilkår hvis barn er født i Norge og er bosatt i Norge i mindre enn 12 mnd`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also {
                    it.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(2)),
                                    matrikkelId = 12345L,
                                ),
                            )
                    }
                }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET } ?: emptyList()
        assertThat(vilkårResultat).hasSize(1)

        val barnsVilkårResultat = vilkårResultat.singleOrNull()
        assertThat(barnsVilkårResultat?.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Test
    fun `skal gi begrunnelse Norsk bostedsadresse i 12 måneder for oppfylt periode`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            LocalDate.now().minusYears(4),
                                            LocalDate.now().minusYears(3),
                                        ),
                                    matrikkelId = 12345L,
                                ),
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            LocalDate.now().minusYears(2).plusDays(1),
                                            null,
                                        ),
                                    matrikkelId = 54321L,
                                ),
                            )
                    }
                }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør),
                    )
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET } ?: emptyList()
        val begrunnelse = vilkårResultat.firstOrNull { it.resultat == Resultat.OPPFYLT }?.begrunnelse

        assertThat(begrunnelse).isEqualTo(PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT + "- Norsk bostedsadresse i mer enn 12 måneder.")
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Test
    fun `skal ikke gi oppfylt delvilkår dersom det eksisterer opphold samtidig som man har adresse i norge for oppfylt periode når behandlingsårsak ikke er fødselshendelse`() {
        // Arrange
        val behandling = lagBehandling(årsak = BehandlingÅrsak.SØKNAD)
        val barnAktør = lagAktør()
        val søkerPersonIdent = randomFnr()

        val søkerAktør =
            lagAktør(søkerPersonIdent).also {
                it.personidenter.add(
                    Personident(
                        fødselsnummer = søkerPersonIdent,
                        aktør = it,
                        aktiv = søkerPersonIdent == it.personidenter.first().fødselsnummer,
                    ),
                )
            }

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = søkerPersonIdent, barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør), søkerAktør = søkerAktør)
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusMonths(5),
                                        ),
                                    matrikkelId = 12345L,
                                ),
                            )
                        it.opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = PERMANENT,
                                    gyldigPeriode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusMonths(6),
                                        ),
                                    person = it,
                                ),
                            )
                    }
                }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør),
                        lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør),
                    )
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag
        val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = false, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val søkerBosattIRiketVilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == søkerAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }!!
                .single()

        assertThat(søkerBosattIRiketVilkårResultat.resultat).isEqualTo(Resultat.IKKE_OPPFYLT)

        assertThat(søkerBosattIRiketVilkårResultat.evalueringÅrsaker).isEmpty()
        assertThat(søkerBosattIRiketVilkårResultat.begrunnelse).contains("ikke planlegger å bo i Norge i minst 12 måneder")
    }

    @Test
    fun `skal gi begrunnelse Bosatt i Norge siden fødsel for oppfylt periode`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(5)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.statsborgerskap = emptyList<GrStatsborgerskap>().toMutableList()
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode =
                                        DatoIntervallEntitet(
                                            LocalDate.now().minusMonths(10),
                                            null,
                                        ),
                                    matrikkelId = 12345L,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET } ?: emptyList()
        val begrunnelse = vilkårResultat.firstOrNull { it.resultat == Resultat.OPPFYLT }?.begrunnelse
        assertThat(begrunnelse).isEqualTo(
            PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT +
                "- Bosatt i Norge siden fødsel.",
        )
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Test
    fun `Skal automatisk sette bosatt i finnmark i utdypendevilkårsvurdering dersom vegadresse er i en av de relevante kommunene`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(2)),
                                    matrikkelId = 12345L,
                                    kommunenummer = "5601",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf<GrStatsborgerskap>(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_I_FINNMARK_NORD_TROMS)).isTrue()
        }
    }

    @Test
    fun `Skal automatisk sette bosatt på svalbard i utdypendevilkårsvurdering dersom vegadresse er på svalbard`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(4)),
                                    matrikkelId = 12345L,
                                ),
                            )
                        it.oppholdsadresser =
                            mutableListOf(
                                lagGrVegadresseOppholdsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(13)),
                                    matrikkelId = 12345L,
                                    kommunenummer = "2100",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf<GrStatsborgerskap>(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).anySatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_PÅ_SVALBARD)).isTrue()
        }
    }

    @Test
    fun `Skal automatisk sette bosatt på svalbard i utdypendevilkårsvurdering dersom vegadresse er på svalbard selv uten bostedsadresse`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.oppholdsadresser =
                            mutableListOf(
                                lagGrVegadresseOppholdsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(13)),
                                    matrikkelId = 12345L,
                                    kommunenummer = "2100",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf<GrStatsborgerskap>(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).anySatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_PÅ_SVALBARD)).isTrue()
        }
    }

    @Test
    fun `Skal bare ta hensyn til perioder i svalbard når vi sjekker på oppholdsadresse`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.oppholdsadresser =
                            mutableListOf(
                                lagGrVegadresseOppholdsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(12)),
                                    matrikkelId = 12345L,
                                    kommunenummer = "2100",
                                ),
                                lagGrVegadresseOppholdsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(13), LocalDate.now().minusMonths(3)),
                                    matrikkelId = 12345L,
                                    kommunenummer = "0001",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf<GrStatsborgerskap>(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).anySatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_PÅ_SVALBARD)).isTrue()
        }
    }

    @Test
    fun `Skal automatisk sette bosatt i finnmark i utdypendevilkårsvurdering dersom matrikkeladresse er i en av de relevante kommunene`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(4)),
                                    matrikkelId = 12345L,
                                    kommunenummer = "5601",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf<GrStatsborgerskap>(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_I_FINNMARK_NORD_TROMS)).isTrue()
        }
    }

    @Test
    fun `Skal automatisk sette bosatt i finnmark i utdypendevilkårsvurdering dersom ukjent bosted er i en av de relevante kommunene`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrUkjentBostedBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(4)),
                                    bostedskommune = "5601",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_I_FINNMARK_NORD_TROMS)).isTrue()
        }
    }

    @Test
    fun `Skal ikke automatisk sette bosatt i finnmark i utdypendevilkårsvurdering dersom matrikkeladresse ikke er i en av de relevante kommunene`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(4)),
                                    kommunenummer = "404",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_I_FINNMARK_NORD_TROMS)).isFalse()
        }
    }

    @Test
    fun `Skal automatisk sette bosatt i finnmark i utdypendevilkårsvurdering dersom vilkår er oppfylt basert på øvrige vilkår`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(4)),
                                    kommunenummer = "5601",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "VNM",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger).contains(UtdypendeVilkårsvurdering.BOSATT_I_FINNMARK_NORD_TROMS)
        }
    }

    @Test
    fun `skal oppfylle vilkår hvis barn har to delt bosted-adresser med lik fom og tom i Finnmark`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusYears(3)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.deltBosted =
                            mutableListOf(
                                lagGrVegadresseDeltBosted(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusYears(2)),
                                    kommunenummer = "5601",
                                ),
                                lagGrVegadresseDeltBosted(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusYears(2)),
                                    kommunenummer = "5603",
                                ),
                            )
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(12)),
                                    kommunenummer = "0301",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).isNotEmpty
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger).contains(UtdypendeVilkårsvurdering.BOSATT_I_FINNMARK_NORD_TROMS)
        }
    }

    @Test
    fun `skal prioritere adresse i Finnmark ved like perioder og automatisk sette bosatt i finnmark i utdypendevilkårsvurdering`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val periodeFom = LocalDate.now().minusYears(2)
        val periodeTom = null

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusYears(3)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(periodeFom, periodeTom),
                                    kommunenummer = "5601",
                                ),
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(periodeFom, periodeTom),
                                    kommunenummer = "0301",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).hasSize(1)
        assertThat(vilkårResultat?.single()?.periodeFom).isEqualTo(periodeFom)
        assertThat(vilkårResultat?.single()?.periodeTom).isNull()
        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger).contains(UtdypendeVilkårsvurdering.BOSATT_I_FINNMARK_NORD_TROMS)
        }
    }

    @Test
    fun `skal justere tom-dato hvis den er lik fom-dato på neste adresse`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val dato1 = LocalDate.now().minusYears(3)
        val dato2 = LocalDate.now().minusYears(1)

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusYears(3)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(dato1, dato2),
                                    kommunenummer = "5601",
                                ),
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(dato2, null),
                                    kommunenummer = "0301",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).hasSize(2)

        val førstePeriode = vilkårResultat?.first()
        assertThat(førstePeriode?.periodeFom).isEqualTo(dato1)
        assertThat(førstePeriode?.periodeTom).isEqualTo(dato2.minusDays(1))

        val andrePeriode = vilkårResultat?.last()

        assertThat(andrePeriode?.periodeFom).isEqualTo(dato2)
        assertThat(andrePeriode?.periodeTom).isNull()
    }

    @Test
    fun `Skal automatisk sette bosatt på svalbard i utdypendevilkårsvurdering dersom vilkår er oppfylt basert på øvrige vilkår`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(4)),
                                    matrikkelId = 12345L,
                                ),
                            )
                        it.oppholdsadresser =
                            mutableListOf(
                                lagGrVegadresseOppholdsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(4)),
                                    kommunenummer = "2100",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "VNM",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(vilkårResultat).allSatisfy {
            assertThat(it.utdypendeVilkårsvurderinger).contains(UtdypendeVilkårsvurdering.BOSATT_PÅ_SVALBARD)
        }
    }

    @Test
    fun `Skal automatisk sette bosatt på svalbard i utdypendevilkårsvurdering om person har bostedsadresse i finnmark og oppholdsadresse på svalbard`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(behandling.id, barnasFødselsdatoer = listOf(LocalDate.now().minusMonths(2)), søkerPersonIdent = randomFnr(), barnasIdenter = listOf(barnAktør.aktivFødselsnummer()), barnAktør = listOf(barnAktør))
                .also { grunnlag ->
                    grunnlag.personer.forEach {
                        it.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusYears(4)),
                                    kommunenummer = "5601",
                                ),
                            )
                        it.oppholdsadresser =
                            mutableListOf(
                                lagGrVegadresseOppholdsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusMonths(13)),
                                    matrikkelId = 12345L,
                                    kommunenummer = "2100",
                                ),
                            )
                        it.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3), tom = null),
                                    person = it,
                                ),
                            )
                    }
                }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling)
                .also { it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør)) }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val vilkårResultat =
            vilkårsvurdering.personResultater
                .find { it.aktør == barnAktør }
                ?.vilkårResultater
                ?.filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(vilkårResultat).anySatisfy {
            assertThat(it.utdypendeVilkårsvurderinger.contains(UtdypendeVilkårsvurdering.BOSATT_PÅ_SVALBARD)).isTrue()
        }
    }

    @Test
    fun `skal ikke preutfylle bosatt i riket om personen har ukrainsk statsborgerskap`() {
        // Arrange
        val aktør = randomAktør()
        val persongrunnlag =
            lagPersonopplysningGrunnlag {
                setOf(
                    lagPerson(
                        personIdent = PersonIdent(aktør.aktivFødselsnummer()),
                        aktør = aktør,
                    ).also { person ->
                        person.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(LocalDate.now().minusYears(2)),
                                    matrikkelId = 12345L,
                                ),
                            )
                        person.statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "UKR",
                                    gyldigPeriode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusYears(10),
                                            tom = null,
                                        ),
                                    person = person,
                                ),
                            )
                    },
                )
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(
                lagPersonResultater = {
                    setOf(
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            aktør = aktør,
                            lagVilkårResultater = { emptySet() },
                            lagAnnenVurderinger = { emptySet() },
                        ),
                    )
                },
            )

        every { persongrunnlagService.hentAktivThrows(vilkårsvurdering.behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering = vilkårsvurdering,
            aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør },
            digitalSøknad =
                lagSøknad(
                    søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false,
                    barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(aktør.aktivFødselsnummer() to false),
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(aktør.aktivFødselsnummer() to true),
                ),
        )

        // Assert
        val bosattIRiketResultater =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktør }
                .vilkårResultater

        assertThat(bosattIRiketResultater.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Personen har ukrainsk statsborgerskap og må vurderes manuelt.")
    }

    @Test
    fun `skal kun preutfylle bosatt i riket for aktører i aktørerVilkårSkalPreutfyllesFor`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val barnAktør = randomAktør()
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                søkerAktør = søkerAktør,
                barnAktør = listOf(barnAktør),
            ).also {
                it.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(5),
                                        tom = null,
                                    ),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(behandling = behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            aktør = søkerAktør,
                            lagVilkårResultater = { emptySet() },
                            lagAnnenVurderinger = { emptySet() },
                        ),
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            aktør = barnAktør,
                            lagVilkårResultater = { emptySet() },
                            lagAnnenVurderinger = { emptySet() },
                        ),
                    )
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering = vilkårsvurdering,
            aktørerVilkårSkalPreutfyllesFor = listOf(barnAktør),
            digitalSøknad = null,
        )

        // Assert
        val søkerBosattIRiket =
            vilkårsvurdering.personResultater
                .first { it.aktør == søkerAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(søkerBosattIRiket).isEmpty()

        val barnBosattIRiket =
            vilkårsvurdering.personResultater
                .first { it.aktør == barnAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(barnBosattIRiket).isNotEmpty
        assertThat(barnBosattIRiket).allMatch { it.erAutomatiskVurdert }
    }

    @Test
    fun `Ved preutfylling feil skal personen få ikke vurdert med begrunnelse og preutfyllingen fortsette med neste`() {
        // Arrange
        val secureLogger = LoggerFactory.getLogger("secureLogger") as Logger
        val listAppender = ListAppender<ILoggingEvent>().apply { start() }
        secureLogger.addAppender(listAppender)

        val behandling = lagBehandling()
        val søkerAktør = randomAktør()
        val barnIGrunnlagAktør = randomAktør()
        val barnSomManglerIGrunnlagAktør = randomAktør()

        val persongrunnlagUtenDetEneBarnet =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(barnIGrunnlagAktør.aktivFødselsnummer()),
                søkerAktør = søkerAktør,
                barnAktør = listOf(barnIGrunnlagAktør),
            ).also {
                it.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(5),
                                        tom = null,
                                    ),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(behandling = behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            aktør = søkerAktør,
                            lagVilkårResultater = { emptySet() },
                            lagAnnenVurderinger = { emptySet() },
                        ),
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            aktør = barnSomManglerIGrunnlagAktør,
                            lagVilkårResultater = { emptySet() },
                            lagAnnenVurderinger = { emptySet() },
                        ),
                        lagPersonResultat(
                            vilkårsvurdering = it,
                            aktør = barnIGrunnlagAktør,
                            lagVilkårResultater = { emptySet() },
                            lagAnnenVurderinger = { emptySet() },
                        ),
                    )
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlagUtenDetEneBarnet

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(
            vilkårsvurdering = vilkårsvurdering,
            aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør },
            digitalSøknad = null,
        )

        // Assert
        val søkerBosattIRiket =
            vilkårsvurdering.personResultater
                .first { it.aktør == søkerAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(søkerBosattIRiket).isNotEmpty

        val barnSomManglerBosattIRiket =
            vilkårsvurdering.personResultater
                .first { it.aktør == barnSomManglerIGrunnlagAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(barnSomManglerBosattIRiket.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Automatisk behandling kunne ikke gjennomføres på grunn av feil ved innhenting av registerdata.")

        val barnIGrunnlagBosattIRiket =
            vilkårsvurdering.personResultater
                .first { it.aktør == barnIGrunnlagAktør }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
        assertThat(barnIGrunnlagBosattIRiket).isNotEmpty

        assertThat(listAppender.list).anySatisfy {
            assertThat(it.level.toString()).isEqualTo("WARN")
            assertThat(it.formattedMessage).contains("Preutfylling av bosatt i riket feilet for aktør ${barnSomManglerIGrunnlagAktør.aktørId}")
        }
    }

    @Test
    fun `skal oppfylle bosatt i riket fra innflytting for EØS-borger`() {
        // Arrange
        val behandling = lagBehandling()
        val søkerAktør = lagAktør()
        val barnAktør = lagAktør()
        val adresseFom = LocalDate.now().minusMonths(4)
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(2)),
                søkerAktør = søkerAktør,
                barnAktør = listOf(barnAktør),
            ).also { grunnlag ->
                grunnlag.personer.forEach { person ->
                    person.statsborgerskap =
                        mutableListOf(
                            GrStatsborgerskap(
                                landkode = "AUT",
                                gyldigPeriode = DatoIntervallEntitet(fom = person.fødselsdato, tom = null),
                                medlemskap = Medlemskap.EØS,
                                person = person,
                            ),
                        )
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresseBostedsadresse(
                                periode = DatoIntervallEntitet(fom = adresseFom, tom = null),
                                matrikkelId = 12345L,
                            ),
                        )
                }
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater =
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør),
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør),
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør, barnAktør), digitalSøknad = null)

        // Assert
        listOf(søkerAktør, barnAktør).forEach { aktør ->
            val resultat =
                vilkårsvurdering.personResultater
                    .single { it.aktør == aktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }

            assertThat(resultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(resultat.periodeFom).isEqualTo(adresseFom)
            assertThat(resultat.periodeTom).isNull()
            assertThat(resultat.begrunnelse).isEqualTo(PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT + "- EØS-statsborgerskap")
            assertThat(resultat.evalueringÅrsaker).isEmpty()
            assertThat(resultat.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Test
    fun `skal oppfylle bosatt i riket ved tilbakeflytting for EØS-barn, men ikke perioden uten norsk adresse`() {
        // Arrange
        val behandling = lagBehandling()
        val barnAktør = lagAktør()
        val førsteFom = LocalDate.now().minusMonths(10)
        val førsteTom = LocalDate.now().minusMonths(9)
        val andreFom = LocalDate.now().minusMonths(7)
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = randomFnr(),
                barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                barnasFødselsdatoer = listOf(LocalDate.now().minusYears(3)),
                barnAktør = listOf(barnAktør),
            ).also { grunnlag ->
                val barn = grunnlag.barna.single()
                barn.statsborgerskap =
                    mutableListOf(
                        GrStatsborgerskap(
                            landkode = "AUT",
                            gyldigPeriode = DatoIntervallEntitet(fom = barn.fødselsdato, tom = null),
                            medlemskap = Medlemskap.EØS,
                            person = barn,
                        ),
                    )
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresseBostedsadresse(periode = DatoIntervallEntitet(fom = førsteFom, tom = førsteTom), matrikkelId = 12345L),
                        lagGrVegadresseBostedsadresse(periode = DatoIntervallEntitet(fom = andreFom, tom = null), matrikkelId = 54321L),
                    )
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør))
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        // Act
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad = null)

        // Assert
        val resultater =
            vilkårsvurdering.personResultater
                .single()
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

        assertThat(resultater).hasSize(3)
        assertThat(resultater.single { it.periodeFom == førsteFom }.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(resultater.single { it.periodeFom == førsteFom }.periodeTom).isEqualTo(førsteTom)
        assertThat(resultater.single { it.periodeFom == førsteTom.plusDays(1) }.resultat).isEqualTo(Resultat.IKKE_OPPFYLT)
        assertThat(resultater.single { it.periodeFom == førsteTom.plusDays(1) }.periodeTom).isEqualTo(andreFom.minusDays(1))
        assertThat(resultater.single { it.periodeFom == førsteTom.plusDays(1) }.evalueringÅrsaker).containsExactly(VilkårIkkeOppfyltÅrsak.BOR_IKKE_I_RIKET.name)
        assertThat(resultater.single { it.periodeFom == andreFom }.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(resultater.single { it.periodeFom == andreFom }.periodeTom).isNull()
        assertThat(resultater.filter { it.resultat == Resultat.OPPFYLT }).allSatisfy {
            assertThat(it.begrunnelse).isEqualTo(PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT + "- EØS-statsborgerskap")
            assertThat(it.evalueringÅrsaker).isEmpty()
            assertThat(it.begrunnelseForManuellKontroll).isNull()
        }
    }

    @Nested
    inner class OppholdstillatelseTest {
        private val iDag = LocalDate.now()

        @BeforeEach
        fun setUp() {
            every { featureToggleService.isEnabled(FeatureToggle.OPPFYLL_BOSATT_I_RIKET_BASERT_PÅ_OPPHOLDSTILLATELSE) } returns true
        }

        @Test
        fun `skal gi oppfylt når bosatt under 12 mnd og har permanent oppholdstillatelse uten tom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(vilkårResultat.periodeFom).isEqualTo(iDag.minusMonths(3))
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE)
            assertThat(vilkårResultat.begrunnelse).isEqualTo(PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT + "- Norsk bostedsadresse og gyldig oppholdstillatelse i mer enn 12 måneder.")
        }

        @Test
        fun `skal gi oppfylt når midlertidig oppholdstillatelse varer i mer enn 12 mnd`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(1), tom = iDag.plusMonths(23))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen varer i mindre enn 12 mnd selv om det er mer enn 12 mnd fra bosatt fom til tom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(1), tom = iDag.plusMonths(10))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen varer i mer enn 12 mnd men under 12 mnd fra bosatt fom til tom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(14), tom = iDag.plusMonths(8))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen er utløpt`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(24), tom = iDag.minusDays(1))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen starter frem i tid`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.plusMonths(1))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal slå sammen oppholdstillatelser som følger hverandre når ingen av dem alene varer i mer enn 12 mnd`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold =
                        listOf(
                            MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(2), tom = iDag.plusMonths(4)),
                            MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.plusMonths(4), tom = iDag.plusMonths(11)),
                        ),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE)
        }

        @Test
        fun `skal gi oppfylt når personen er bosatt nå selv om bostedsperioden har tom-dato`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    bosattTom = iDag.plusMonths(2),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @Test
        fun `skal ignorere oppholdstillatelse med type OPPLYSNING_MANGLER`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(OPPHOLDSTILLATELSE.OPPLYSNING_MANGLER to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal gi oppfylt på oppholdstillatelse uavhengig av toggle`() {
            // Arrange
            every { featureToggleService.isEnabled(FeatureToggle.OPPFYLL_BOSATT_I_RIKET_BASERT_PÅ_OPPHOLDSTILLATELSE) } returns false
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @Test
        fun `skal gi oppfylt når bostedsperioden omfatter i dag og oppholdstillatelsen varer lenge`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(10),
                    bosattTom = iDag,
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(10), tom = iDag.plusYears(2))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen varer i nøyaktig 12 mnd`() {
            // Arrange
            val oppholdFom = iDag.withDayOfMonth(1).minusMonths(3)
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = oppholdFom,
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = oppholdFom, tom = oppholdFom.plusMonths(12))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal gi oppfylt når oppholdstillatelsen varer i 12 mnd og én dag`() {
            // Arrange
            val oppholdFom = iDag.withDayOfMonth(1).minusMonths(3)
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = oppholdFom,
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = oppholdFom, tom = oppholdFom.plusMonths(12).plusDays(1))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @ParameterizedTest
        @ValueSource(ints = [0, 1])
        fun `skal kreve mer enn 12 måneder fra bostedsperiodens start til oppholdstillatelsens tom`(ekstraDager: Int) {
            // Arrange
            val bostedsperiodeFom = iDag.minusMonths(3)
            val oppholdstillatelseFom = iDag.minusYears(2)
            val oppholdstillatelseTom = bostedsperiodeFom.plusMonths(12).plusDays(ekstraDager.toLong())
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = bostedsperiodeFom,
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = oppholdstillatelseFom, tom = oppholdstillatelseTom)),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(
                vilkårsvurdering,
                vilkårsvurdering.personResultater.map { it.aktør },
                lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false),
            )
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(if (ekstraDager == 1) Resultat.OPPFYLT else Resultat.IKKE_VURDERT)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen mangler fom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = null, tom = iDag.plusMonths(2))),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen mangler både fom og tom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = null, tom = null)),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false))
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat)
        }

        @Test
        fun `skal ikke gi oppfylt på oppholdstillatelse når søker har oppgitt at hen ikke planlegger å bo i Norge i 12 mnd`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )
            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = false, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @Test
        fun `skal gi oppfylt på oppholdstillatelse når registeret samsvarer med nei på opphold og søker planlegger å bo i Norge i 12 mnd`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )
            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)
            val vilkårResultat =
                vilkårsvurdering.personResultater
                    .single()
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.BOSATT_I_RIKET }

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE)
        }

        @Test
        fun `skal prioritere oppholdstillatelse foran søknad når søker planlegger å bo i Norge i 12 mnd`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )
            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()

            // Assert
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE)
        }

        private fun assertIkkeOppfyltPåOppholdstillatelse(vilkårResultat: VilkårResultat) {
            assertThat(vilkårResultat.resultat).isEqualTo(Resultat.IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        private fun lagVilkårsvurderingForSøkerMedOpphold(
            bosattFom: LocalDate,
            opphold: List<Pair<OPPHOLDSTILLATELSE, DatoIntervallEntitet>>,
            bosattTom: LocalDate? = null,
        ): Vilkårsvurdering {
            val behandling = lagBehandling(årsak = BehandlingÅrsak.SØKNAD)
            val søkerAktør = lagAktør()
            val persongrunnlag =
                lagTestPersonopplysningGrunnlag(
                    behandling.id,
                    barnasFødselsdatoer = listOf(iDag.minusYears(2)),
                    søkerPersonIdent = søkerAktør.aktivFødselsnummer(),
                    barnasIdenter = listOf(randomFnr()),
                    søkerAktør = søkerAktør,
                ).also { grunnlag ->
                    grunnlag.søker.also { søker ->
                        søker.statsborgerskap = mutableListOf()
                        søker.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresseBostedsadresse(
                                    periode = DatoIntervallEntitet(fom = bosattFom, tom = bosattTom),
                                    matrikkelId = 12345L,
                                ),
                            )
                        søker.opphold =
                            opphold
                                .map { (type, periode) -> GrOpphold(type = type, gyldigPeriode = periode, person = søker) }
                                .toMutableList()
                    }
                }

            val vilkårsvurdering =
                lagVilkårsvurdering(persongrunnlag, behandling).also {
                    it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

            return vilkårsvurdering
        }

        private fun Vilkårsvurdering.hentPreutfyltBosattIRiket(): VilkårResultat =
            personResultater
                .single()
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
                .minBy { it.periodeFom!! }
    }
}
