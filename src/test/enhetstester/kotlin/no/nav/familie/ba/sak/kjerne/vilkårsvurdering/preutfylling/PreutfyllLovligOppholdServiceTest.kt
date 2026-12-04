package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.mockk.every
import io.mockk.mockk
import no.nav.familie.ba.sak.common.DatoIntervallEntitet
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagPerson
import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.integrasjoner.familieintegrasjoner.domene.ArbeidsgiverType
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Medlemskap
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Person
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonopplysningGrunnlag
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.arbeidsforhold.GrArbeidsforhold
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.domene.PersonIdent
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.opphold.GrOpphold
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.statsborgerskap.GrStatsborgerskap
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import java.time.LocalDate

class PreutfyllLovligOppholdServiceTest {
    @Nested
    inner class GenererLovligOppholdVilkårResultatTest {
        private val persongrunnlagService: PersongrunnlagService = mockk(relaxed = true)
        private val preutfyllLovligOppholdService = PreutfyllLovligOppholdService(persongrunnlagService)

        private val behandling = lagBehandling()
        private val søkerAktør = behandling.fagsak.aktør
        private val barn = lagPerson(aktør = randomAktør(), type = PersonType.BARN, fødselsdato = LocalDate.now().minusYears(8))
        private val sisteTiÅr = DatoIntervallEntitet(fom = LocalDate.now().minusYears(10), tom = null)
        private val periodeUtenFomOgTom = DatoIntervallEntitet(fom = null, tom = null)

        @Test
        fun `skal preutfylle oppfylt lovlig opphold vilkår basert på norsk eller nordisk statsborgerskap`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn {
                    it.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "SWE",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.NORDEN,
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdVilkår =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(lovligOppholdVilkår.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @Test
        fun `skal preutfylle lovlig opphold med ikke-oppfylte perioder når statsborgerskap ikke er norsk eller nordisk, og ingen arbeidsforhold`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "ES",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(2).plusDays(1), tom = null),
                                    medlemskap = Medlemskap.NORDEN,
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(lovligOppholdResultater).hasSize(1)
            assertThat(lovligOppholdResultater.first { it.resultat == Resultat.OPPFYLT }).isNotNull
            assertThat(lovligOppholdResultater.first { it.periodeFom == LocalDate.now().minusYears(2).plusDays(1) })
        }

        @Test
        fun `skal gi riktig fom og tom på lovlig opphold vilkår på nordisk statsborger`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "ES",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(5).plusDays(1), tom = null),
                                    medlemskap = Medlemskap.NORDEN,
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater).hasSize(1)
            assertThat(lovligOppholdResultater.first { it.resultat == Resultat.OPPFYLT }).isNotNull
            assertThat(lovligOppholdResultater.first().periodeFom).isEqualTo(LocalDate.now().minusYears(5).plusDays(1))
            assertThat(lovligOppholdResultater.first().periodeTom).isNull()
        }

        @Test
        fun `skal sette fom på lovlig opphold vilkår lik første bostedsadresse i Norge, om fom ikke finnes på statsborgerskap`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "SWE",
                                    gyldigPeriode = periodeUtenFomOgTom,
                                    medlemskap = Medlemskap.NORDEN,
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater.periodeFom).isEqualTo(barn.fødselsdato)
            assertThat(lovligOppholdResultater.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @Test
        fun `skal gi riktig begrunnelse for oppfylt lovlig opphold vilkår hvis nordisk statsborger`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "NOR",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.NORDEN,
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater.begrunnelse)
                .isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Norsk/nordisk statsborgerskap.")
        }

        @Test
        fun `skal preutfylle oppfylt lovlig opphold vilkår hvis EØS borger og har arbeidsforhold`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "BE",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                            )
                        arbeidsforhold =
                            mutableListOf(
                                GrArbeidsforhold(
                                    arbeidsgiverId = null,
                                    periode = sisteTiÅr,
                                    person = this,
                                    arbeidsgiverType = ArbeidsgiverType.Person.name,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater.periodeFom).isEqualTo(barn.fødselsdato)
            assertThat(lovligOppholdResultater.periodeTom).isNull()
            assertThat(lovligOppholdResultater.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultater.begrunnelse)
                .isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- EØS-borger og har arbeidsforhold i Norge.")
        }

        @Test
        fun `skal ikke preutfylle oppfylt lovlig opphold hvis tredjelandsborger har arbeidsforhold`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = { vilkårsvurdering ->
                        setOf(
                            lagPersonResultat(
                                vilkårsvurdering = vilkårsvurdering,
                                aktør = søkerAktør,
                                lagVilkårResultater = { emptySet() },
                            ),
                        )
                    },
                )

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.TREDJELANDSBORGER,
                                    person = this,
                                ),
                            )
                        arbeidsforhold =
                            mutableListOf(
                                GrArbeidsforhold(
                                    arbeidsgiverId = null,
                                    periode = sisteTiÅr,
                                    person = this,
                                    arbeidsgiverType = ArbeidsgiverType.Person.name,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Fant ikke tilstrekkelig grunnlag i registrene for å vurdere lovlig opphold.")
        }

        @Test
        fun `skal håndtere overlappende arbeidsforhold ved preutfylling av lovlig opphold vilkår`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "BE",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                            )
                        arbeidsforhold =
                            mutableListOf(
                                GrArbeidsforhold(
                                    arbeidsgiverId = null,
                                    periode = sisteTiÅr,
                                    person = this,
                                    arbeidsgiverType = ArbeidsgiverType.Person.name,
                                ),
                                GrArbeidsforhold(
                                    arbeidsgiverId = null,
                                    periode = sisteTiÅr,
                                    person = this,
                                    arbeidsgiverType = ArbeidsgiverType.Organisasjon.name,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater.periodeFom).isEqualTo(barn.fødselsdato)
            assertThat(lovligOppholdResultater.periodeTom).isNull()
            assertThat(lovligOppholdResultater.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultater.begrunnelse)
                .isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- EØS-borger og har arbeidsforhold i Norge.")
        }

        @Test
        fun `skal håndtere flere av samme statsborgerskap ved EØS-sjekk`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "BE",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                                GrStatsborgerskap(
                                    landkode = "BE",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                                GrStatsborgerskap(
                                    landkode = "GUF",
                                    gyldigPeriode = periodeUtenFomOgTom,
                                    medlemskap = Medlemskap.TREDJELANDSBORGER,
                                    person = this,
                                ),
                                GrStatsborgerskap(
                                    landkode = "GUF",
                                    gyldigPeriode = periodeUtenFomOgTom,
                                    medlemskap = Medlemskap.TREDJELANDSBORGER,
                                    person = this,
                                ),
                            )
                        arbeidsforhold =
                            mutableListOf(
                                GrArbeidsforhold(
                                    arbeidsgiverId = null,
                                    periode = sisteTiÅr,
                                    person = this,
                                    arbeidsgiverType = ArbeidsgiverType.Person.name,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .find { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(lovligOppholdResultater?.periodeFom).isEqualTo(barn.fødselsdato)
            assertThat(lovligOppholdResultater?.periodeTom).isNull()
            assertThat(lovligOppholdResultater?.resultat).isEqualTo(Resultat.OPPFYLT)
        }

        @Test
        fun `skal ikke oppfylle lovlig opphold hvis oppholdstillatelse mangler fom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = { vilkårsvurdering ->
                        setOf(
                            lagPersonResultat(
                                vilkårsvurdering = vilkårsvurdering,
                                aktør = søkerAktør,
                                lagVilkårResultater = { emptySet() },
                            ),
                        )
                    },
                )

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.TREDJELANDSBORGER,
                                    person = this,
                                ),
                            )
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.PERMANENT,
                                    gyldigPeriode = periodeUtenFomOgTom,
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Fant ikke tilstrekkelig grunnlag i registrene for å vurdere lovlig opphold.")
        }

        @Test
        fun `skal preutfylle lovlig opphold basert på oppholdstillatelser med fom`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val gyldigFom = LocalDate.now().minusYears(3)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.TREDJELANDSBORGER,
                                    person = this,
                                ),
                            )
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = periodeUtenFomOgTom,
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.PERMANENT,
                                    gyldigPeriode = DatoIntervallEntitet(fom = gyldigFom, tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultat =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultat.periodeFom).isEqualTo(gyldigFom)
            assertThat(lovligOppholdResultat.periodeTom).isNull()
        }

        @Test
        fun `skal kun preutfylle oppfylt periode fra oppholdstillatelse med fom når en annen oppholdstillatelse mangler fom og tom`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val gyldigFom = barn.fødselsdato.plusYears(2)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.TREDJELANDSBORGER,
                                    person = this,
                                ),
                            )
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = periodeUtenFomOgTom,
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.PERMANENT,
                                    gyldigPeriode = DatoIntervallEntitet(fom = gyldigFom, tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater).hasSize(1)
            val lovligOppholdResultat = lovligOppholdResultater.single()
            assertThat(lovligOppholdResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultat.periodeFom).isEqualTo(gyldigFom)
            assertThat(lovligOppholdResultat.periodeTom).isNull()
        }

        @Test
        fun `skal ikke preutfylle lovlig opphold om personen har ukrainsk statsborgerskap`() {
            // Arrange
            val aktør = randomAktør()
            val persongrunnlag =
                lagPersonopplysningGrunnlag {
                    setOf(
                        lagPerson(
                            personIdent = PersonIdent(aktør.aktivFødselsnummer()),
                            aktør = aktør,
                        ).also { person ->
                            person.opphold =
                                mutableListOf(
                                    GrOpphold(
                                        type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                        gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(1), tom = LocalDate.now().plusYears(1)),
                                        person = person,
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
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdVilkårResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == aktør }
                    .vilkårResultater

            assertThat(lovligOppholdVilkårResultater.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Personen har ukrainsk statsborgerskap og må vurderes manuelt.")
        }

        @Test
        fun `skal sette lovlig opphold til ikke oppfylt fra dato oppholdstillatelsen her utløpt`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val personopplysningsgrunnlag =
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(10), tom = LocalDate.now().minusYears(1)),
                                    person = this,
                                ),
                            )
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(10), tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns personopplysningsgrunnlag

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater).hasSize(2)

            val oppfyltPeriode = lovligOppholdResultater.single { it.resultat == Resultat.OPPFYLT }
            val ikkeOppfyltPeriode = lovligOppholdResultater.single { it.resultat == Resultat.IKKE_OPPFYLT }

            assertThat(oppfyltPeriode.periodeFom).isEqualTo(barn.fødselsdato)
            assertThat(oppfyltPeriode.periodeTom).isEqualTo(LocalDate.now().minusYears(1))

            assertThat(ikkeOppfyltPeriode.periodeFom).isEqualTo(LocalDate.now().minusYears(1).plusDays(1))
            assertThat(ikkeOppfyltPeriode.periodeTom).isNull()
        }

        @Test
        fun `skal håndtere overlappende perioder i oppholdstillatelser `() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val personopplysningsgrunnlag =
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(10), tom = null),
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.PERMANENT,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(2), tom = null),
                                    person = this,
                                ),
                            )
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(10), tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns personopplysningsgrunnlag

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultat =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultat.periodeFom).isEqualTo(barn.fødselsdato)
            assertThat(lovligOppholdResultat.periodeTom).isNull()
        }

        @Test
        fun `skal fjerne tom på oppholdstillatelse hvis tom er frem i tid`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val personopplysningsgrunnlag =
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(5), tom = LocalDate.now().minusYears(3)),
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3).plusDays(1), tom = LocalDate.now().minusYears(1)),
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(1).plusDays(1), tom = LocalDate.now().plusYears(3)),
                                    person = this,
                                ),
                            )
                    }
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns personopplysningsgrunnlag

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .flatMap { it.vilkårResultater }
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
                    .sortedBy { it.periodeFom }

            val oppfylteVilkår = lovligOppholdResultater.filter { it.resultat == Resultat.OPPFYLT }
            assertThat(oppfylteVilkår).hasSize(1)
            assertThat(oppfylteVilkår.single().periodeTom).isNull()
        }

        @Test
        fun `skal ikke fjerne tom på oppholdstillatelse hvis tom ikke er frem i tid`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val personopplysningsgrunnlag =
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(10), tom = LocalDate.now().minusYears(1)),
                                    person = this,
                                ),
                            )
                    }
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns personopplysningsgrunnlag

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .flatMap { it.vilkårResultater }
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            val oppfyltPeriode = lovligOppholdResultater.single { it.resultat == Resultat.OPPFYLT }
            assertThat(oppfyltPeriode.periodeTom).isNotNull
        }

        @Test
        fun `skal fjerne tom på arbeidsforhold hvis tom er frem i tid`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "BE",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                            )
                        arbeidsforhold =
                            mutableListOf(
                                GrArbeidsforhold(
                                    arbeidsgiverId = null,
                                    periode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(1), tom = LocalDate.now().plusYears(1)),
                                    person = this,
                                    arbeidsgiverType = ArbeidsgiverType.Person.name,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .flatMap { it.vilkårResultater }
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            val sisteOppfylteVilkår = lovligOppholdResultater.last { it.resultat == Resultat.OPPFYLT }
            assertThat(sisteOppfylteVilkår.periodeTom).isNull()
        }

        @Test
        fun `skal ikke fjerne tom på arbeidsforhold hvis tom er før dagens dato`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "BE",
                                    gyldigPeriode = sisteTiÅr,
                                    medlemskap = Medlemskap.EØS,
                                    person = this,
                                ),
                            )
                        arbeidsforhold =
                            mutableListOf(
                                GrArbeidsforhold(
                                    arbeidsgiverId = null,
                                    periode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(2), tom = LocalDate.now().minusYears(1)),
                                    person = this,
                                    arbeidsgiverType = ArbeidsgiverType.Person.name,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .flatMap { it.vilkårResultater }
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            val oppfyltPeriode = lovligOppholdResultater.single { it.resultat == Resultat.OPPFYLT }
            assertThat(oppfyltPeriode.periodeTom).isEqualTo(LocalDate.now().minusYears(1))
        }

        @Test
        fun `skal ikke preutfylle perioder før oppholdstillatelse for søker som innvandret etter eldste barns fødselsdato`() {
            // Arrange
            val innvandringstidspunkt = LocalDate.now().minusYears(3)
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = DatoIntervallEntitet(fom = innvandringstidspunkt, tom = null),
                                    person = this,
                                ),
                            )
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = innvandringstidspunkt, tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater).hasSize(1)
            assertThat(lovligOppholdResultater.single().resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultater.single().periodeFom).isEqualTo(innvandringstidspunkt)
        }

        @Test
        fun `skal ikke preutfylle perioder før oppholdstillatelse for barn som innvandret etter fødselsdato`() {
            // Arrange
            val barnFødselsdato = LocalDate.now().minusYears(5)
            val innvandringstidspunkt = LocalDate.now().minusYears(2)
            val barnAktør = randomAktør()
            val barnMedOpphold =
                lagPerson(aktør = barnAktør, type = PersonType.BARN, fødselsdato = barnFødselsdato).apply {
                    statsborgerskap =
                        mutableListOf(
                            GrStatsborgerskap(
                                landkode = "AFG",
                                gyldigPeriode = DatoIntervallEntitet(fom = barnFødselsdato, tom = null),
                                person = this,
                            ),
                        )
                    opphold =
                        mutableListOf(
                            GrOpphold(
                                type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                gyldigPeriode = DatoIntervallEntitet(fom = innvandringstidspunkt, tom = null),
                                person = this,
                            ),
                        )
                }

            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = {
                        setOf(
                            lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør),
                            lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør),
                        )
                    },
                )

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlag(behandlingId = behandling.id) { grunnlag ->
                    setOf(
                        barnMedOpphold,
                        lagPerson(aktør = søkerAktør, personopplysningGrunnlag = grunnlag).apply {
                            statsborgerskap =
                                mutableListOf(
                                    GrStatsborgerskap(
                                        landkode = "NOR",
                                        gyldigPeriode = sisteTiÅr,
                                        medlemskap = Medlemskap.NORDEN,
                                        person = this,
                                    ),
                                )
                        },
                    )
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barnAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater).hasSize(1)
            assertThat(lovligOppholdResultater.single().resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultater.single().periodeFom).isEqualTo(innvandringstidspunkt)
        }

        @Test
        fun `skal preutfylle oppfylt lovlig opphold fra fødselsdato for EØS-barn når søker er norsk statsborger`() {
            // Arrange
            val barnFødselsdato = LocalDate.now().minusYears(5)
            val barnAktør = randomAktør()
            val eøsBarn = lagEøsBarn(barnAktør, barnFødselsdato)

            val vilkårsvurdering = lagVilkårsvurderingMedSøkerOgBarn(barnAktør)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn(barn = eøsBarn) { søker -> søker.medNorskStatsborgerskap(sisteTiÅr) }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultat =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barnAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultat.periodeFom).isEqualTo(barnFødselsdato)
            assertThat(lovligOppholdResultat.periodeTom).isNull()
            assertThat(lovligOppholdResultat.begrunnelseForManuellKontroll).isNull()
            assertThat(lovligOppholdResultat.begrunnelse)
                .isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- EØS-borger og søker har norsk/nordisk statsborgerskap.")
        }

        @Test
        fun `skal preutfylle oppfylt lovlig opphold for EØS-barn fra datoen søker ble norsk statsborger`() {
            // Arrange
            val barnFødselsdato = LocalDate.now().minusYears(5)
            val søkerBleNorskStatsborger = barnFødselsdato.plusYears(2)
            val barnAktør = randomAktør()
            val eøsBarn = lagEøsBarn(barnAktør, barnFødselsdato)

            val vilkårsvurdering = lagVilkårsvurderingMedSøkerOgBarn(barnAktør)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn(barn = eøsBarn) { søker ->
                    søker.medNorskStatsborgerskap(DatoIntervallEntitet(fom = søkerBleNorskStatsborger, tom = null))
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultat =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barnAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultat.periodeFom).isEqualTo(søkerBleNorskStatsborger)
            assertThat(lovligOppholdResultat.periodeTom).isNull()
        }

        @Test
        fun `skal beholde barnets egen begrunnelse når EØS-barn også er norsk statsborger`() {
            // Arrange
            val barnFødselsdato = LocalDate.now().minusYears(5)
            val barnAktør = randomAktør()
            val eøsBarnMedNorskStatsborgerskap =
                lagEøsBarn(barnAktør, barnFødselsdato).medNorskStatsborgerskap(DatoIntervallEntitet(fom = barnFødselsdato, tom = null))

            val vilkårsvurdering = lagVilkårsvurderingMedSøkerOgBarn(barnAktør)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn(barn = eøsBarnMedNorskStatsborgerskap) { søker -> søker.medNorskStatsborgerskap(sisteTiÅr) }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultat =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barnAktør }
                    .vilkårResultater
                    .single { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultat.resultat).isEqualTo(Resultat.OPPFYLT)
            assertThat(lovligOppholdResultat.begrunnelse)
                .isEqualTo("$PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Norsk/nordisk statsborgerskap.")
        }

        @Test
        fun `skal ikke preutfylle lovlig opphold for barn som ikke er EØS-borger selv om søker er norsk statsborger`() {
            // Arrange
            val barnFødselsdato = LocalDate.now().minusYears(5)
            val barnAktør = randomAktør()
            val tredjelandsBarn =
                lagPerson(aktør = barnAktør, type = PersonType.BARN, fødselsdato = barnFødselsdato).apply {
                    statsborgerskap =
                        mutableListOf(
                            GrStatsborgerskap(
                                landkode = "AFG",
                                gyldigPeriode = DatoIntervallEntitet(fom = barnFødselsdato, tom = null),
                                medlemskap = Medlemskap.TREDJELANDSBORGER,
                                person = this,
                            ),
                        )
                }

            val vilkårsvurdering = lagVilkårsvurderingMedSøkerOgBarn(barnAktør)

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlagMedSøkerOgBarn(barn = tredjelandsBarn) { søker -> søker.medNorskStatsborgerskap(sisteTiÅr) }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barnAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            assertThat(lovligOppholdResultater.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Fant ikke tilstrekkelig grunnlag i registrene for å vurdere lovlig opphold.")
        }

        @Test
        fun `skal kun preutfylle lovlig opphold for aktører i aktørerVilkårSkalPreutfyllesFor`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = {
                        setOf(
                            lagPersonResultat(
                                vilkårsvurdering = it,
                                aktør = søkerAktør,
                                lagVilkårResultater = { emptySet() },
                                lagAnnenVurderinger = { emptySet() },
                            ),
                            lagPersonResultat(
                                vilkårsvurdering = it,
                                aktør = barn.aktør,
                                lagVilkårResultater = { emptySet() },
                                lagAnnenVurderinger = { emptySet() },
                            ),
                        )
                    },
                )

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlag(behandlingId = behandling.id) { grunnlag ->
                    val norskStatsborgerskap: (Person) -> GrStatsborgerskap = { person ->
                        GrStatsborgerskap(
                            landkode = "NOR",
                            gyldigPeriode = sisteTiÅr,
                            medlemskap = Medlemskap.NORDEN,
                            person = person,
                        )
                    }
                    setOf(
                        lagPerson(aktør = søkerAktør, personopplysningGrunnlag = grunnlag).apply {
                            statsborgerskap = mutableListOf(norskStatsborgerskap(this))
                        },
                        lagPerson(
                            aktør = barn.aktør,
                            type = PersonType.BARN,
                            fødselsdato = barn.fødselsdato,
                            personopplysningGrunnlag = grunnlag,
                        ).apply {
                            statsborgerskap = mutableListOf(norskStatsborgerskap(this))
                        },
                    )
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(
                vilkårsvurdering = vilkårsvurdering,
                aktørerVilkårSkalPreutfyllesFor = listOf(barn.aktør),
            )

            // Assert
            val søkerLovligOpphold =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(søkerLovligOpphold).isEmpty()

            val barnLovligOpphold =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barn.aktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(barnLovligOpphold).isNotEmpty
            assertThat(barnLovligOpphold).allMatch { it.erAutomatiskVurdert }
        }

        @Test
        fun `Ved preutfylling feil skal personen få ikke vurdert med begrunnelse og preutfyllingen fortsette med neste`() {
            // Arrange
            val secureLogger = LoggerFactory.getLogger("secureLogger") as Logger
            val listAppender = ListAppender<ILoggingEvent>().apply { start() }
            secureLogger.addAppender(listAppender)

            val barnSomMangler = lagPerson(aktør = randomAktør(), type = PersonType.BARN, fødselsdato = LocalDate.now().minusYears(5))

            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = {
                        setOf(
                            lagPersonResultat(
                                vilkårsvurdering = it,
                                aktør = søkerAktør,
                                lagVilkårResultater = { emptySet() },
                                lagAnnenVurderinger = { emptySet() },
                            ),
                            lagPersonResultat(
                                vilkårsvurdering = it,
                                aktør = barnSomMangler.aktør,
                                lagVilkårResultater = { emptySet() },
                                lagAnnenVurderinger = { emptySet() },
                            ),
                            lagPersonResultat(
                                vilkårsvurdering = it,
                                aktør = barn.aktør,
                                lagVilkårResultater = { emptySet() },
                                lagAnnenVurderinger = { emptySet() },
                            ),
                        )
                    },
                )

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns
                lagPersonopplysningGrunnlag(behandlingId = behandling.id) { grunnlag ->
                    val norskStatsborgerskap: (Person) -> GrStatsborgerskap = { person ->
                        GrStatsborgerskap(
                            landkode = "NOR",
                            gyldigPeriode = sisteTiÅr,
                            medlemskap = Medlemskap.NORDEN,
                            person = person,
                        )
                    }
                    setOf(
                        lagPerson(aktør = søkerAktør, personopplysningGrunnlag = grunnlag).apply {
                            statsborgerskap = mutableListOf(norskStatsborgerskap(this))
                        },
                        lagPerson(
                            aktør = barn.aktør,
                            type = PersonType.BARN,
                            fødselsdato = barn.fødselsdato,
                            personopplysningGrunnlag = grunnlag,
                        ).apply {
                            statsborgerskap = mutableListOf(norskStatsborgerskap(this))
                        },
                    )
                }

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(
                vilkårsvurdering = vilkårsvurdering,
                aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør },
            )

            // Assert
            val søkerLovligOpphold =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(søkerLovligOpphold).isNotEmpty

            val barnSomManglerLovligOpphold =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barnSomMangler.aktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(barnSomManglerLovligOpphold.map { it.begrunnelse }).containsExactly("Ikke fylt ut automatisk\n- Automatisk behandling kunne ikke gjennomføres på grunn av feil ved innhenting av registerdata.")

            val barnLovligOpphold =
                vilkårsvurdering.personResultater
                    .first { it.aktør == barn.aktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }
            assertThat(barnLovligOpphold).isNotEmpty

            assertThat(listAppender.list).anySatisfy {
                assertThat(it.level.toString()).isEqualTo("WARN")
                assertThat(it.formattedMessage).contains("Preutfylling av lovlig opphold feilet for aktør ${barnSomMangler.aktør.aktørId}")
            }
        }

        @Test
        fun `skal slå sammen oppholdstillatelser med gap innenfor samme måned til én sammenhengende oppfylt periode`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val førsteOppholdstillatelseFom = LocalDate.of(2022, 12, 1)
            val personopplysningsgrunnlag =
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = førsteOppholdstillatelseFom, tom = LocalDate.of(2023, 12, 15)),
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.of(2023, 12, 20), tom = LocalDate.of(2024, 12, 15)),
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.of(2024, 12, 20), tom = null),
                                    person = this,
                                ),
                            )
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = DatoIntervallEntitet(fom = førsteOppholdstillatelseFom, tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns personopplysningsgrunnlag

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            val oppfylteVilkår = lovligOppholdResultater.filter { it.resultat == Resultat.OPPFYLT }
            assertThat(oppfylteVilkår).hasSize(1)
            assertThat(oppfylteVilkår.single().periodeFom).isEqualTo(førsteOppholdstillatelseFom)
            assertThat(oppfylteVilkår.single().periodeTom).isNull()
        }

        @Test
        fun `skal ikke slå sammen oppholdstillatelser med gap på mer enn en måned`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val personopplysningsgrunnlag =
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(5), tom = LocalDate.now().minusYears(3)),
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(3).plusMonths(2), tom = LocalDate.now().minusYears(1)),
                                    person = this,
                                ),
                            )
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(5), tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns personopplysningsgrunnlag

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            val oppfylteVilkår = lovligOppholdResultater.filter { it.resultat == Resultat.OPPFYLT }
            assertThat(oppfylteVilkår).hasSize(2)
        }

        @Test
        fun `skal ikke slå sammen oppholdstillatelser som går kant i kant over månedsskifte`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)
            val personopplysningsgrunnlag =
                lagPersonopplysningGrunnlagMedSøkerOgBarn { søker ->
                    søker.apply {
                        opphold =
                            mutableListOf(
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(5), tom = LocalDate.of(2024, 1, 15)),
                                    person = this,
                                ),
                                GrOpphold(
                                    type = OPPHOLDSTILLATELSE.MIDLERTIDIG,
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.of(2024, 2, 5), tom = LocalDate.now().minusMonths(1)),
                                    person = this,
                                ),
                            )
                        statsborgerskap =
                            mutableListOf(
                                GrStatsborgerskap(
                                    landkode = "AFG",
                                    gyldigPeriode = DatoIntervallEntitet(fom = LocalDate.now().minusYears(5), tom = null),
                                    person = this,
                                ),
                            )
                    }
                }

            every { persongrunnlagService.hentAktivThrows(behandling.id) } returns personopplysningsgrunnlag

            // Act
            preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering = vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor = vilkårsvurdering.personResultater.map { it.aktør })

            // Assert
            val lovligOppholdResultater =
                vilkårsvurdering.personResultater
                    .first { it.aktør == søkerAktør }
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.LOVLIG_OPPHOLD }

            val oppfylteVilkår = lovligOppholdResultater.filter { it.resultat == Resultat.OPPFYLT }
            assertThat(oppfylteVilkår).hasSize(2)
        }

        private fun lagPersonopplysningGrunnlagMedSøkerOgBarn(
            barn: Person = this.barn,
            søker: (Person) -> Person = { it },
        ): PersonopplysningGrunnlag =
            lagPersonopplysningGrunnlag(behandlingId = behandling.id) { grunnlag ->
                setOf(
                    barn,
                    søker(lagPerson(aktør = søkerAktør, personopplysningGrunnlag = grunnlag)),
                )
            }

        private fun Person.medNorskStatsborgerskap(gyldigPeriode: DatoIntervallEntitet): Person =
            apply {
                statsborgerskap.add(
                    GrStatsborgerskap(
                        landkode = "NOR",
                        gyldigPeriode = gyldigPeriode,
                        medlemskap = Medlemskap.NORDEN,
                        person = this,
                    ),
                )
            }

        private fun lagEøsBarn(
            barnAktør: Aktør,
            barnFødselsdato: LocalDate,
        ): Person =
            lagPerson(aktør = barnAktør, type = PersonType.BARN, fødselsdato = barnFødselsdato).apply {
                statsborgerskap =
                    mutableListOf(
                        GrStatsborgerskap(
                            landkode = "POL",
                            gyldigPeriode = DatoIntervallEntitet(fom = barnFødselsdato, tom = null),
                            medlemskap = Medlemskap.EØS,
                            person = this,
                        ),
                    )
            }

        private fun lagVilkårsvurderingMedSøkerOgBarn(barnAktør: Aktør) =
            lagVilkårsvurdering(
                behandling = behandling,
                lagPersonResultater = {
                    setOf(
                        lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør),
                        lagPersonResultat(vilkårsvurdering = it, aktør = barnAktør, lagVilkårResultater = { emptySet() }),
                    )
                },
            )
    }
}
