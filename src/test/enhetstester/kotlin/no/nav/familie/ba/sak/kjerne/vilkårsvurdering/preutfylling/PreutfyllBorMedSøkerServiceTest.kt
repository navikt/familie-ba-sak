package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.mockk.every
import io.mockk.mockk
import no.nav.familie.ba.sak.common.DatoIntervallEntitet
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagGrVegadresse
import no.nav.familie.ba.sak.datagenerator.lagGrVegadresseDeltBosted
import no.nav.familie.ba.sak.datagenerator.lagPerson
import no.nav.familie.ba.sak.datagenerator.lagSøknad
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.lagVilkårResultat
import no.nav.familie.ba.sak.datagenerator.lagVilkårsvurderingMedOverstyrendeResultater
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.personident.Personident
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import java.time.LocalDate
import java.time.LocalDateTime

class PreutfyllBorMedSøkerServiceTest {
    private val persongrunnlagService: PersongrunnlagService = mockk(relaxed = true)

    private val preutfyllBorMedSøkerService =
        PreutfyllBorMedSøkerService(
            persongrunnlagService,
        )

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til oppfylt om barn bor på samme adresse som søker`() {
        // Arrange
        val nåDato = LocalDate.now()

        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()

        val behandling = lagBehandling()

        val persongrunnlagMedSammeAdresseForAllePersoner =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L).also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(10),
                                        tom = null,
                                    )
                                it.person = person
                            },
                        )
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagMedSammeAdresseForAllePersoner

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = persongrunnlagMedSammeAdresseForAllePersoner.søker,
                barna = persongrunnlagMedSammeAdresseForAllePersoner.barna,
                overstyrendeVilkårResultater = emptyMap(),
            )

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single {
                    it.vilkårType == Vilkår.BOR_MED_SØKER
                }
        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(nåDato.minusYears(10))
        assertThat(borFastHosSøkerVilkår.periodeTom).isNull()
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til ikke oppfylt om barn ikke bor på samme adresse som søker`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoSøker = LocalDate.now().minusYears(30)
        val fødselsdatoBarn = LocalDate.now().minusYears(10)

        val behandling = lagBehandling()

        val under18ÅrVilkårResultat = lagVilkårResultat(vilkårType = Vilkår.UNDER_18_ÅR, resultat = Resultat.OPPFYLT, periodeFom = fødselsdatoBarn, periodeTom = fødselsdatoBarn.plusYears(18))

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker, fødselsdato = fødselsdatoSøker),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn, fødselsdato = fødselsdatoBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater =
                    mapOf(
                        aktørBarn.aktørId to listOf(under18ÅrVilkårResultat),
                    ),
            )

        val persongrunnlagForskjelligAdresseForSøkerOgBarn =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = if (person.type == PersonType.SØKER) 12345L else 98765L)
                                .also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = if (person.type == PersonType.SØKER) fødselsdatoSøker else fødselsdatoBarn,
                                            tom = null,
                                        )
                                    it.person = person
                                },
                        )
                    person.deltBosted = mutableListOf()
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagForskjelligAdresseForSøkerOgBarn

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.IKKE_OPPFYLT)
        assertThat(borFastHosSøkerVilkår.begrunnelse).isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Har ikke hatt samme fast eller delt bostedsadresse som søker i minst 3 måneder")
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til ikke oppfylt om barn har bodd på samme adresse i mindre enn 3 mnd og det er ikke første adresse i Norge`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoSøker = LocalDate.now().minusYears(30)
        val fødselsdatoBarn = LocalDate.now().minusYears(5)

        val behandling = lagBehandling()

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker, fødselsdato = fødselsdatoSøker),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn, fødselsdato = fødselsdatoBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        val persongrunnlagBarnHarBoddKun2MånederPåSammeAdresseSomSøker =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    if (person.type == PersonType.BARN) {
                        person.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresse(matrikkelId = 54321L).also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = fødselsdatoBarn,
                                            tom = LocalDate.now().minusMonths(2).minusDays(1),
                                        )
                                    it.person = person
                                },
                                lagGrVegadresse(matrikkelId = 12345L).also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusMonths(2),
                                            tom = null,
                                        )
                                    it.person = person
                                },
                            )
                    } else {
                        person.bostedsadresser =
                            mutableListOf(
                                lagGrVegadresse(matrikkelId = 12345L).also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusYears(1),
                                            tom = null,
                                        )
                                    it.person = person
                                },
                            )
                    }
                    person.deltBosted = mutableListOf()
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagBarnHarBoddKun2MånederPåSammeAdresseSomSøker

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår).allMatch { it.resultat == Resultat.IKKE_OPPFYLT }
    }

    @Test
    fun `skal gi riktig fom og tom på forskjellige perioder for bor fast hos søker vilkår`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoSøker = LocalDate.now().minusYears(30)
        val fødselsdatoBarn = LocalDate.now().minusYears(10)
        val behandling = lagBehandling()
        val søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker, fødselsdato = fødselsdatoSøker)
        val barn = lagPerson(type = PersonType.BARN, aktør = aktørBarn, fødselsdato = fødselsdatoBarn)

        val under18ÅrVilkårResultat = lagVilkårResultat(vilkårType = Vilkår.UNDER_18_ÅR, resultat = Resultat.OPPFYLT, periodeFom = fødselsdatoBarn, periodeTom = fødselsdatoBarn.plusYears(18))

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = søker,
                barna = listOf(barn),
                overstyrendeVilkårResultater =
                    mapOf(
                        aktørBarn.aktørId to listOf(under18ÅrVilkårResultat),
                    ),
            )

        val persongrunnlagSøkerOgBarnFLyttetMellomDiverseAdresser =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = if (person.type == PersonType.SØKER) 12345L else 6789L)
                                .also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = if (person.type == PersonType.SØKER) fødselsdatoSøker else fødselsdatoBarn,
                                            tom = null,
                                        )
                                    it.person = person
                                },
                            lagGrVegadresse(matrikkelId = if (person.type == PersonType.SØKER) 6789L else 98765L)
                                .also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = if (person.type == PersonType.SØKER) LocalDate.now().minusYears(15) else LocalDate.now().minusYears(5),
                                            tom = null,
                                        )
                                    it.person = person
                                },
                        )
                    person.deltBosted = mutableListOf()
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagSøkerOgBarnFLyttetMellomDiverseAdresser

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår).hasSize(2)
        assertThat(borFastHosSøkerVilkår.first { it.resultat == Resultat.IKKE_OPPFYLT }).isNotNull
        assertThat(borFastHosSøkerVilkår.first().periodeFom).isEqualTo(LocalDate.now().minusYears(10))
        assertThat(borFastHosSøkerVilkår.first().periodeTom).isEqualTo(LocalDate.now().minusYears(5).minusDays(1))
        assertThat(borFastHosSøkerVilkår.last { it.resultat == Resultat.OPPFYLT }).isNotNull
        assertThat(borFastHosSøkerVilkår.last().periodeFom).isEqualTo(LocalDate.now().minusYears(5))
        assertThat(borFastHosSøkerVilkår.last().periodeTom).isNull()
    }

    @Test
    fun `skal gi riktig begrunnelse for oppfylt bor fast hos søker vilkår`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()

        val behandling = lagBehandling()

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        val persongrunnlagAlleHarSammeAdresse =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L)
                                .also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = LocalDate.now().minusYears(10),
                                            tom = null,
                                        )
                                    it.person = person
                                },
                        )
                    person.deltBosted = mutableListOf()
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagAlleHarSammeAdresse

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single {
                    it.vilkårType == Vilkår.BOR_MED_SØKER
                }

        assertThat(borFastHosSøkerVilkår.begrunnelse)
            .isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Har samme bostedsadresse som søker.")
    }

    @Test
    fun `Skal filtrere vekk perioder før barn har sin første adresse i Norge`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()

        val behandling = lagBehandling()

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        val persongrunnlagBarnHarBoddKortereEnnSøkerPåSammeAdresse =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L)
                                .also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = if (person.type == PersonType.SØKER) LocalDate.now().minusYears(10) else LocalDate.now().minusYears(2),
                                            tom = null,
                                        )
                                    it.person = person
                                },
                        )
                    person.deltBosted = mutableListOf()
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagBarnHarBoddKortereEnnSøkerPåSammeAdresse

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single {
                    it.vilkårType == Vilkår.BOR_MED_SØKER
                }

        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(LocalDate.now().minusYears(2))
    }

    @Test
    fun `Skal filtrere vekk perioder før søker har sin første adresse i Norge`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()

        val behandling = lagBehandling()

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        val persongrunnlagBarnHarBoddLengerEnnSøkerPåSammeAdresse =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L)
                                .also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            fom = if (person.type == PersonType.SØKER) LocalDate.now().minusYears(2) else LocalDate.now().minusYears(10),
                                            tom = null,
                                        )
                                    it.person = person
                                },
                        )
                    person.deltBosted = mutableListOf()
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagBarnHarBoddLengerEnnSøkerPåSammeAdresse

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single {
                    it.vilkårType == Vilkår.BOR_MED_SØKER
                }

        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(LocalDate.now().minusYears(2))
    }

    @Test
    fun `Skal sette 'oppfylt' og bor fast med søker ved delt-bosted-adresse`() {
        // Arrange
        val nåDato = LocalDate.now()

        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()

        val behandling = lagBehandling()

        val persongrunnlagMedSammeAdresseForAllePersoner =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                val søker = persongrunnlag.personer.single { it.type == PersonType.SØKER }
                søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 12345L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = null,
                                    )
                                it.person = søker
                            },
                    )
                val barn = persongrunnlag.personer.single { it.type == PersonType.BARN }
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 54321L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
                barn.deltBosted =
                    mutableListOf(
                        lagGrVegadresseDeltBosted(matrikkelId = 12345L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagMedSammeAdresseForAllePersoner

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = persongrunnlagMedSammeAdresseForAllePersoner.søker,
                barna = persongrunnlagMedSammeAdresseForAllePersoner.barna,
                overstyrendeVilkårResultater = emptyMap(),
            )
        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val personResultat =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }

        val borFastHosSøkerVilkår =
            personResultat
                .vilkårResultater
                .single {
                    it.vilkårType == Vilkår.BOR_MED_SØKER
                }

        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(LocalDate.now().minusYears(2))
        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(borFastHosSøkerVilkår.begrunnelse).isEqualTo("Fylt ut automatisk fra registerdata i PDL\n- Har delt bostedsadresse hos søker.")
        assertThat(borFastHosSøkerVilkår.begrunnelseForManuellKontroll).isEqualTo(BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_DELT_BOSTED)
    }

    @Test
    fun `Skal sette 'oppfylt' og bor fast med søker ved delt-bosted-adresse og så lenge en av adressene er lik søkers adresse`() {
        // Arrange
        val nåDato = LocalDate.now()

        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()

        val behandling = lagBehandling()

        val persongrunnlagMedSammeAdresseForAllePersoner =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                val søker = persongrunnlag.personer.single { it.type == PersonType.SØKER }
                søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 1L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = nåDato,
                                    )
                                it.person = søker
                            },
                    )
                val barn = persongrunnlag.personer.single { it.type == PersonType.BARN }
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 2L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = nåDato,
                                    )
                                it.person = barn
                            },
                    )
                barn.deltBosted =
                    mutableListOf(
                        lagGrVegadresseDeltBosted(matrikkelId = 1L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = nåDato,
                                    )
                                it.person = barn
                            },
                        lagGrVegadresseDeltBosted(matrikkelId = 3L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = nåDato,
                                    )
                                it.person = barn
                            },
                        lagGrVegadresseDeltBosted(matrikkelId = 4L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(2),
                                        tom = nåDato,
                                    )
                                it.person = barn
                            },
                    )
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagMedSammeAdresseForAllePersoner

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = persongrunnlagMedSammeAdresseForAllePersoner.søker,
                barna = persongrunnlagMedSammeAdresseForAllePersoner.barna,
                overstyrendeVilkårResultater = emptyMap(),
            )
        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val personResultat =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }

        val borFastHosSøkerVilkår =
            personResultat
                .vilkårResultater
                .single {
                    it.vilkårType == Vilkår.BOR_MED_SØKER
                }

        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(LocalDate.now().minusYears(2))
        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(borFastHosSøkerVilkår.begrunnelse).isEqualTo("Fylt ut automatisk fra registerdata i PDL\n- Har delt bostedsadresse hos søker.")
        assertThat(borFastHosSøkerVilkår.begrunnelseForManuellKontroll).isEqualTo(BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_DELT_BOSTED)
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til oppfylt for barn under 3 måneder som har samme bostedsadresse som søker fra fødsel`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoBarn = LocalDate.now().minusMonths(1)

        val behandling = lagBehandling()

        val persongrunnlagMedSammeAdresseFraFødsel =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                barnasFødselsdatoer = listOf(fødselsdatoBarn),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                val søker = persongrunnlag.personer.single { it.type == PersonType.SØKER }
                søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 1L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(2),
                                        tom = null,
                                    )
                                it.person = søker
                            },
                    )
                val barn = persongrunnlag.personer.single { it.type == PersonType.BARN }
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 1L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = fødselsdatoBarn,
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
                barn.deltBosted = mutableListOf()
            }

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = persongrunnlagMedSammeAdresseFraFødsel.søker,
                barna = persongrunnlagMedSammeAdresseFraFødsel.barna,
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagMedSammeAdresseFraFødsel

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(fødselsdatoBarn)
        assertThat(borFastHosSøkerVilkår.periodeTom).isNull()
        assertThat(borFastHosSøkerVilkår.begrunnelse).isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Har samme bostedsadresse som søker.")
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til oppfylt for barn som er akkurat 3 måneder gammelt og har hatt samme bostedadresse i 3 måneder`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()

        val fødselsdatoBarn = LocalDate.now().minusMonths(3)

        val behandling = lagBehandling()

        val persongrunnlagMedSammeAdresseI3Måneder =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                barnasFødselsdatoer = listOf(fødselsdatoBarn),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L)
                                .also {
                                    it.periode =
                                        DatoIntervallEntitet(
                                            // Både søker og barn har samme adresse fra barnets fødsel
                                            fom = fødselsdatoBarn,
                                            tom = null,
                                        )
                                    it.person = person
                                },
                        )
                    person.deltBosted = mutableListOf()
                }
            }

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = persongrunnlagMedSammeAdresseI3Måneder.søker,
                barna = persongrunnlagMedSammeAdresseI3Måneder.barna,
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagMedSammeAdresseI3Måneder

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(fødselsdatoBarn)
        assertThat(borFastHosSøkerVilkår.periodeTom).isNull()
        assertThat(borFastHosSøkerVilkår.begrunnelse).isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Har samme bostedsadresse som søker.")
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til oppfylt for barn under 3 måneder som har delt bostedsadresse hos søker fra fødsel`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoBarn = LocalDate.now().minusMonths(1)

        val behandling = lagBehandling()

        val persongrunnlagMedSammeDeltBostedAdresseFraFødsel =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                barnasFødselsdatoer = listOf(fødselsdatoBarn),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { persongrunnlag ->
                val søker = persongrunnlag.personer.single { it.type == PersonType.SØKER }
                søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 1L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(2),
                                        tom = null,
                                    )
                                it.person = søker
                            },
                    )
                val barn = persongrunnlag.personer.single { it.type == PersonType.BARN }
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 2L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = fødselsdatoBarn,
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
                barn.deltBosted =
                    mutableListOf(
                        lagGrVegadresseDeltBosted(matrikkelId = 1L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = fødselsdatoBarn,
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
            }

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = persongrunnlagMedSammeDeltBostedAdresseFraFødsel.søker,
                barna = persongrunnlagMedSammeDeltBostedAdresseFraFødsel.barna,
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagMedSammeDeltBostedAdresseFraFødsel

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(borFastHosSøkerVilkår.periodeFom).isEqualTo(fødselsdatoBarn)
        assertThat(borFastHosSøkerVilkår.periodeTom).isNull()
        assertThat(borFastHosSøkerVilkår.begrunnelse).isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Har delt bostedsadresse hos søker.")
    }

    @Test
    fun `skal kun preutfylle bor fast hos søker for barn i aktørerVilkårSkalPreutfyllesFor`() {
        // Arrange
        val nåDato = LocalDate.now()

        val aktørSøker = randomAktør()
        val aktørBarn1 = randomAktør()
        val aktørBarn2 = randomAktør()

        val behandling = lagBehandling()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn1.aktivFødselsnummer(), aktørBarn2.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn1, aktørBarn2),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L).also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(10),
                                        tom = null,
                                    )
                                it.person = person
                            },
                        )
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlag

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = persongrunnlag.søker,
                barna = persongrunnlag.barna,
                overstyrendeVilkårResultater = emptyMap(),
            )

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(
            vilkårsvurdering,
            listOf(aktørBarn1),
            digitalSøknad = null,
        )

        // Assert
        val barn1BorMedSøker =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn1 }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(barn1BorMedSøker).isNotEmpty
        assertThat(barn1BorMedSøker).allMatch { it.erAutomatiskVurdert }

        val barn2BorMedSøker =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn2 }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(barn2BorMedSøker).allMatch { !it.erAutomatiskVurdert }
    }

    @Test
    fun `Ved preutfylling feil skal barnet få ikke vurdert med begrunnelse og preutfyllingen fortsette med neste`() {
        // Arrange
        val secureLogger = LoggerFactory.getLogger("secureLogger") as Logger
        val listAppender = ListAppender<ILoggingEvent>().apply { start() }
        secureLogger.addAppender(listAppender)

        val nåDato = LocalDate.now()

        val aktørSøker = randomAktør()
        val aktørBarnIGrunnlag = randomAktør()
        val aktørBarnSomManglerIGrunnlag = randomAktør()

        val behandling = lagBehandling()

        val persongrunnlagUtenDetEneBarnet =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarnIGrunnlag.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarnIGrunnlag),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L).also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = nåDato.minusYears(10),
                                        tom = null,
                                    )
                                it.person = person
                            },
                        )
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagUtenDetEneBarnet

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = persongrunnlagUtenDetEneBarnet.søker,
                barna = persongrunnlagUtenDetEneBarnet.barna + lagPerson(type = PersonType.BARN, aktør = aktørBarnSomManglerIGrunnlag),
                overstyrendeVilkårResultater = emptyMap(),
            )

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val barnIGrunnlagBorMedSøker =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarnIGrunnlag }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(barnIGrunnlagBorMedSøker).isNotEmpty
        assertThat(barnIGrunnlagBorMedSøker).allMatch { it.erAutomatiskVurdert }

        val barnSomManglerBorMedSøker =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarnSomManglerIGrunnlag }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(barnSomManglerBorMedSøker.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Automatisk behandling kunne ikke gjennomføres på grunn av feil ved innhenting av registerdata.")
        assertThat(barnSomManglerBorMedSøker).allMatch { !it.erAutomatiskVurdert }

        assertThat(listAppender.list).anySatisfy {
            assertThat(it.level.toString()).isEqualTo("WARN")
            assertThat(it.formattedMessage).contains("Preutfylling av bor med søker feilet for aktør ${aktørBarnSomManglerIGrunnlag.aktørId}")
        }
    }

    @Test
    fun `skal sette bor med søker til ikke vurdert med begrunnelse når verken søker eller barn har bostedsadresse`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val behandling = lagBehandling()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { it.personer.forEach { person -> person.bostedsadresser = mutableListOf() } }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlag

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = persongrunnlag.søker,
                barna = persongrunnlag.barna,
                overstyrendeVilkårResultater = emptyMap(),
            )

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borMedSøker =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(borMedSøker.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Mangler adresseopplysninger for søker og/eller barn.")
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til oppfylt for barn som er ny-innflyttet til Norge og bor på samme adresse som søker`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoBarn = LocalDate.now().minusYears(5)

        val behandling = lagBehandling()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { grunnlag ->
                val søker = grunnlag.personer.single { it.type == PersonType.SØKER }
                søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 12345L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(1),
                                        tom = null,
                                    )
                                it.person = søker
                            },
                    )
                val barn = grunnlag.personer.single { it.type == PersonType.BARN }
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 12345L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusMonths(2),
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
                barn.deltBosted = mutableListOf()
            }

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker, fødselsdato = LocalDate.now().minusYears(30)),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn, fødselsdato = fødselsdatoBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlag

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til ikke oppfylt for barn som er ny-innflyttet til Norge men bor på ulik adresse enn søker`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoBarn = LocalDate.now().minusYears(5)

        val behandling = lagBehandling()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { grunnlag ->
                val søker = grunnlag.personer.single { it.type == PersonType.SØKER }
                søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 12345L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(1),
                                        tom = null,
                                    )
                                it.person = søker
                            },
                    )
                val barn = grunnlag.personer.single { it.type == PersonType.BARN }
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 98765L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusMonths(2),
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
                barn.deltBosted = mutableListOf()
            }

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker, fødselsdato = LocalDate.now().minusYears(30)),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn, fødselsdato = fødselsdatoBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlag

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår).allMatch { it.resultat == Resultat.IKKE_OPPFYLT }
    }

    @Test
    fun `skal preutfylle bor fast hos søker vilkår til ikke oppfylt for barn som har hatt norsk adresse lenge men flyttet til søkers adresse for 2 mnd siden`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarn = randomAktør()
        val fødselsdatoBarn = LocalDate.now().minusYears(5)

        val behandling = lagBehandling()

        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarn.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarn),
            ).also { grunnlag ->
                val søker = grunnlag.personer.single { it.type == PersonType.SØKER }
                søker.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 12345L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(1),
                                        tom = null,
                                    )
                                it.person = søker
                            },
                    )
                val barn = grunnlag.personer.single { it.type == PersonType.BARN }
                barn.bostedsadresser =
                    mutableListOf(
                        lagGrVegadresse(matrikkelId = 99999L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = fødselsdatoBarn,
                                        tom = LocalDate.now().minusMonths(2).minusDays(1),
                                    )
                                it.person = barn
                            },
                        lagGrVegadresse(matrikkelId = 12345L)
                            .also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusMonths(2),
                                        tom = null,
                                    )
                                it.person = barn
                            },
                    )
                barn.deltBosted = mutableListOf()
            }

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                søker = lagPerson(type = PersonType.SØKER, aktør = aktørSøker, fødselsdato = LocalDate.now().minusYears(30)),
                barna = listOf(lagPerson(type = PersonType.BARN, aktør = aktørBarn, fødselsdato = fødselsdatoBarn)),
                behandling = behandling,
                overstyrendeVilkårResultater = emptyMap(),
            )

        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlag

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad = null)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == aktørBarn }
                .vilkårResultater
                .filter { it.vilkårType == Vilkår.BOR_MED_SØKER }

        assertThat(borFastHosSøkerVilkår).allMatch { it.resultat == Resultat.IKKE_OPPFYLT }
    }

    @Test
    fun `skal sette bor med søker til ikke vurdert for barnet søker har svart nei på i søknaden selv om barnet har samme adresse som søker`() {
        // Arrange
        val aktørSøker = randomAktør()
        val aktørBarnSomIkkeBorFastMedSøker = randomAktør()
        val aktørBarnSomBorFastMedSøker = randomAktør()

        val behandling = lagBehandling()

        val persongrunnlagMedSammeAdresseForAllePersoner =
            lagTestPersonopplysningGrunnlag(
                behandlingId = behandling.id,
                søkerPersonIdent = aktørSøker.aktivFødselsnummer(),
                barnasIdenter = listOf(aktørBarnSomIkkeBorFastMedSøker.aktivFødselsnummer(), aktørBarnSomBorFastMedSøker.aktivFødselsnummer()),
                søkerAktør = aktørSøker,
                barnAktør = listOf(aktørBarnSomIkkeBorFastMedSøker, aktørBarnSomBorFastMedSøker),
            ).also { persongrunnlag ->
                persongrunnlag.personer.forEach { person ->
                    person.bostedsadresser =
                        mutableListOf(
                            lagGrVegadresse(matrikkelId = 12345L).also {
                                it.periode =
                                    DatoIntervallEntitet(
                                        fom = LocalDate.now().minusYears(10),
                                        tom = null,
                                    )
                                it.person = person
                            },
                        )
                }
            }
        every { persongrunnlagService.hentAktivThrows(behandlingId = behandling.id) } returns persongrunnlagMedSammeAdresseForAllePersoner
        val digitalSøknad =
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd =
                    mapOf(
                        aktørBarnSomIkkeBorFastMedSøker.aktivFødselsnummer() to true,
                        aktørBarnSomBorFastMedSøker.aktivFødselsnummer() to true,
                    ),
                barneIdenterTilBorFastMedSøker =
                    mapOf(
                        aktørBarnSomIkkeBorFastMedSøker.aktivFødselsnummer() to false,
                        aktørBarnSomBorFastMedSøker.aktivFødselsnummer() to true,
                    ),
            )

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = persongrunnlagMedSammeAdresseForAllePersoner.søker,
                barna = persongrunnlagMedSammeAdresseForAllePersoner.barna,
                overstyrendeVilkårResultater = emptyMap(),
            )

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val borMedSøkerForBarnSomIkkeBorFastMedSøker =
            vilkårsvurdering.personResultater
                .single { it.aktør == aktørBarnSomIkkeBorFastMedSøker }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(borMedSøkerForBarnSomIkkeBorFastMedSøker.resultat).isEqualTo(Resultat.IKKE_VURDERT)
        assertThat(borMedSøkerForBarnSomIkkeBorFastMedSøker.begrunnelse).isEqualTo("Ikke fylt ut automatisk\n- Søker har oppgitt i søknaden at barnet ikke bor fast med søker.")
        assertThat(borMedSøkerForBarnSomIkkeBorFastMedSøker.begrunnelseForManuellKontroll).isEqualTo(BegrunnelseForManuellKontrollAvVilkår.SØKER_HAR_OPPGITT_AT_BARNET_IKKE_BOR_FAST_MED_SØKER)
        assertThat(borMedSøkerForBarnSomIkkeBorFastMedSøker.erOpprinneligPreutfyltIBehandling).isEqualTo(behandling.id)

        val borMedSøkerForBarnSomBorFastMedSøker =
            vilkårsvurdering.personResultater
                .single { it.aktør == aktørBarnSomBorFastMedSøker }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(borMedSøkerForBarnSomBorFastMedSøker.resultat).isEqualTo(Resultat.OPPFYLT)
        assertThat(borMedSøkerForBarnSomBorFastMedSøker.erAutomatiskVurdert).isTrue()
    }

    @Test
    fun `skal sette bor med søker til ikke vurdert når søker har svart nei i søknaden for barnets tidligere ident`() {
        // Arrange
        val søker = lagPerson(type = PersonType.SØKER)
        val barn = lagPerson(type = PersonType.BARN)
        val tidligereIdentBarn = randomFnr()
        barn.aktør.personidenter.add(Personident(fødselsnummer = tidligereIdentBarn, aktør = barn.aktør, aktiv = false, gjelderTil = LocalDateTime.now().minusMonths(1)))

        val behandling = lagBehandling()

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns lagTestPersonopplysningGrunnlag(behandling.id, søker, barn)
        val digitalSøknad =
            lagSøknad(
                barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(tidligereIdentBarn to true),
                barneIdenterTilBorFastMedSøker = mapOf(tidligereIdentBarn to false),
            )

        val vilkårsvurdering =
            lagVilkårsvurderingMedOverstyrendeResultater(
                behandling = behandling,
                søker = søker,
                barna = listOf(barn),
                overstyrendeVilkårResultater = emptyMap(),
            )

        // Act
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

        // Assert
        val borFastHosSøkerVilkår =
            vilkårsvurdering.personResultater
                .first { it.aktør == barn.aktør }
                .vilkårResultater
                .single { it.vilkårType == Vilkår.BOR_MED_SØKER }
        assertThat(borFastHosSøkerVilkår.resultat).isEqualTo(Resultat.IKKE_VURDERT)
    }
}
