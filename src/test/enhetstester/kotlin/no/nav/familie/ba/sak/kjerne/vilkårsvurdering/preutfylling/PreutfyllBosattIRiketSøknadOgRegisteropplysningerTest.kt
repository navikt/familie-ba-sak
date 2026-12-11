package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import io.mockk.every
import io.mockk.mockk
import no.nav.familie.ba.sak.common.DatoIntervallEntitet
import no.nav.familie.ba.sak.cucumber.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.lagAktør
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagGrVegadresseBostedsadresse
import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagSøknad
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat.IKKE_OPPFYLT
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat.IKKE_VURDERT
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat.OPPFYLT
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.vilkårsvurdering.utfall.VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.opphold.GrOpphold
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.MOTSTRID_MELLOM_SØKNAD_OG_REGISTEROPPLYSNINGER
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.MIDLERTIDIG
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.PERMANENT
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate

class PreutfyllBosattIRiketSøknadOgRegisteropplysningerTest {
    private val iDag = LocalDate.now()
    private val persongrunnlagService: PersongrunnlagService = mockk(relaxed = true)
    private val preutfyllBosattIRiketService = PreutfyllBosattIRiketService(persongrunnlagService)

    @Nested
    @DisplayName("Motstridende historisk opphold i søknad og registeropplysninger")
    inner class MotstridendeHistoriskOpphold {
        @ParameterizedTest(name = "Opphold over 12 måneder: søknad={0}, registeropplysninger={1}")
        @CsvSource(
            "true,false",
            "false,true",
        )
        fun `skal sette vilkår til ikke vurdert for søker ved motstridende historisk opphold`(
            oppholdMerEnn12MndISøknad: Boolean,
            oppholdMerEnn12MndIRegisteropplysninger: Boolean,
        ) {
            // Arrange
            val bosattFom = if (oppholdMerEnn12MndIRegisteropplysninger) iDag.minusMonths(15) else iDag.minusMonths(3)
            val opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3)))
            val vilkårsvurdering = lagVilkårsvurderingForSøkerMedOpphold(bosattFom, opphold)
            val søkerAktør = vilkårsvurdering.personResultater.single().aktør
            val digitalSøknad = lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = oppholdMerEnn12MndISøknad)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.erAutomatiskVurdert).isFalse()
            assertThat(vilkårResultat.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(MOTSTRID_MELLOM_SØKNAD_OG_REGISTEROPPLYSNINGER)
        }

        @ParameterizedTest(name = "Opphold over 12 måneder: søknad={0}, registeropplysninger={1}")
        @CsvSource(
            "true,false",
            "false,true",
        )
        fun `skal sette vilkår til ikke vurdert for barn ved motstridende historisk opphold`(
            oppholdMerEnn12MndISøknad: Boolean,
            oppholdMerEnn12MndIRegisteropplysninger: Boolean,
        ) {
            // Arrange
            val bosattFom = if (oppholdMerEnn12MndIRegisteropplysninger) iDag.minusMonths(15) else iDag.minusMonths(3)
            val opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3)))
            val barnAktør = randomAktør()
            val barnetsFnr = barnAktør.aktivFødselsnummer()
            val vilkårsvurdering = lagVilkårsvurderingForBarnMedOpphold(listOf(barnAktør), bosattFom, opphold)
            val digitalSøknad =
                lagSøknad(
                    barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnetsFnr to true),
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnetsFnr to !oppholdMerEnn12MndISøknad),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.erAutomatiskVurdert).isFalse()
            assertThat(vilkårResultat.begrunnelse).isEqualTo("Opplysninger i søknad og registeropplysninger er motstridende")
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(MOTSTRID_MELLOM_SØKNAD_OG_REGISTEROPPLYSNINGER)
        }

        @Test
        fun `skal sette vilkåret til ikke vurdert når søker svarer nei til sammenhengende opphold men bostedsperiodene dekker mer enn 12 måneder tilsammen`() {
            // Arrange
            val førsteFom = iDag.minusMonths(13)
            val bostedsperioder =
                listOf(
                    DatoIntervallEntitet(fom = førsteFom, tom = iDag.minusDays(1)),
                    DatoIntervallEntitet(fom = iDag, tom = null),
                )
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = førsteFom,
                    opphold = emptyList(),
                    bostedsperioder = bostedsperioder,
                )
            val søkerAktør = vilkårsvurdering.personResultater.single().aktør
            val digitalSøknad = lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfylteBosattIRiket().single()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
        }

        @Test
        fun `skal sette nyeste periode til ikke vurdert når bostedsperioden etter et hull er kortere enn 12 måneder`() {
            // Arrange
            val bostedsperioder =
                listOf(
                    DatoIntervallEntitet(fom = iDag.minusYears(2), tom = iDag.minusMonths(2)),
                    DatoIntervallEntitet(fom = iDag.minusMonths(1), tom = null),
                )
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusYears(2),
                    opphold = emptyList(),
                    bostedsperioder = bostedsperioder,
                )
            val søkerAktør = vilkårsvurdering.personResultater.single().aktør
            val digitalSøknad = lagSøknad(søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfylteBosattIRiket().maxBy { it.periodeFom ?: LocalDate.MIN }
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @ParameterizedTest
        @CsvSource("false", "true")
        fun `skal sette vilkåret til ikke vurdert for barn under 12 måneder bosatt siden fødselen ved oppgitt opphold utenfor Norge`(
            harOppholdtSegUtenforNorge: Boolean,
        ) {
            // Arrange
            val fødselsdato = iDag.minusMonths(6)
            val barnAktør = randomAktør()
            val barnetsFnr = barnAktør.aktivFødselsnummer()
            val vilkårsvurdering =
                lagVilkårsvurderingForBarnMedOpphold(
                    barnAktører = listOf(barnAktør),
                    bosattFom = fødselsdato,
                    opphold = emptyList(),
                    fødselsdato = fødselsdato,
                    bostedsperioder = listOf(DatoIntervallEntitet(fom = fødselsdato, tom = null)),
                )
            val digitalSøknad =
                lagSøknad(
                    barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnetsFnr to true),
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnetsFnr to harOppholdtSegUtenforNorge),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfylteBosattIRiket().single()
            assertThat(vilkårResultat.resultat).isEqualTo(if (harOppholdtSegUtenforNorge) IKKE_VURDERT else OPPFYLT)
        }

        @Test
        fun `skal sette vilkåret til ikke vurdert for barn under 12 måneder når bostedshistorikken har et hull, selv om søknaden oppgir sammenhengende opphold i Norge`() {
            // Arrange
            val fødselsdato = iDag.minusMonths(6)
            val barnAktør = randomAktør()
            val barnetsFnr = barnAktør.aktivFødselsnummer()
            val bostedsperioder =
                listOf(
                    DatoIntervallEntitet(fom = fødselsdato, tom = fødselsdato.plusMonths(2)),
                    DatoIntervallEntitet(fom = iDag.minusMonths(3), tom = null),
                )
            val vilkårsvurdering =
                lagVilkårsvurderingForBarnMedOpphold(
                    barnAktører = listOf(barnAktør),
                    bosattFom = fødselsdato,
                    opphold = emptyList(),
                    fødselsdato = fødselsdato,
                    bostedsperioder = bostedsperioder,
                )
            val digitalSøknad =
                lagSøknad(
                    barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnetsFnr to true),
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnetsFnr to false),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfylteBosattIRiket().single()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
        }

        @Test
        fun `skal sette vilkåret til ikke vurdert når digital søknad mangler`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = emptyList(),
                )
            val søkerAktør = vilkårsvurdering.personResultater.single().aktør
            val digitalSøknad = null

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfylteBosattIRiket().single()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
        }
    }

    @Nested
    @DisplayName("Søknad og registeropplysninger samsvarer om historisk opphold på 12 mnd eller kortere")
    inner class HistoriskOppholdUnder12Måneder {
        @Test
        fun `skal gi oppfylt for søker ved planlagt opphold over 12 måneder og lang nok oppholdstillatelse`() {
            // Arrange
            val bosattFom = iDag.minusMonths(3)
            val opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = bosattFom))
            val vilkårsvurdering = lagVilkårsvurderingForSøkerMedOpphold(bosattFom, opphold)
            val søkerAktør = vilkårsvurdering.personResultater.single().aktør
            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
            assertThat(vilkårResultat.periodeFom).isEqualTo(bosattFom)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(INFORMASJON_OM_OPPHOLDSTILLATELSE)
            assertThat(vilkårResultat.begrunnelse).isEqualTo("${PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT}- Norsk bostedsadresse og gyldig oppholdstillatelse i mer enn 12 måneder.")
        }

        @Test
        fun `skal gi oppfylt for barn ved planlagt opphold over 12 måneder og lang nok oppholdstillatelse`() {
            // Arrange
            val bosattFom = iDag.minusMonths(3)
            val opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = bosattFom))
            val barnAktør = randomAktør()
            val barnetsFnr = barnAktør.aktivFødselsnummer()
            val vilkårsvurdering = lagVilkårsvurderingForBarnMedOpphold(listOf(barnAktør), bosattFom, opphold)
            val digitalSøknad =
                lagSøknad(
                    søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false,
                    barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnetsFnr to true),
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnetsFnr to true),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
            assertThat(vilkårResultat.periodeFom).isEqualTo(bosattFom)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(INFORMASJON_OM_OPPHOLDSTILLATELSE)
            assertThat(vilkårResultat.begrunnelse).isEqualTo("${PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT}- Norsk bostedsadresse og gyldig oppholdstillatelse i mer enn 12 måneder.")
        }

        @Test
        fun `skal gi ikke vurdert for søker ved planlagt opphold over 12 måneder, men oppholdstillatelsen utløper mindre enn 12 måneder etter bostedsstart`() {
            // Arrange
            val bosattFom = iDag.minusMonths(3)
            val opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(10), tom = iDag.plusMonths(8)))
            val vilkårsvurdering = lagVilkårsvurderingForSøkerMedOpphold(bosattFom, opphold)
            val søkerAktør = vilkårsvurdering.personResultater.single().aktør
            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @Test
        fun `skal gi ikke vurdert for barn ved planlagt opphold over 12 måneder, men oppholdstillatelsen utløper mindre enn 12 måneder etter bostedsstart`() {
            // Arrange
            val bosattFom = iDag.minusMonths(3)
            val opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(10), tom = iDag.plusMonths(8)))
            val barnAktør = randomAktør()
            val barnetsFnr = barnAktør.aktivFødselsnummer()
            val vilkårsvurdering = lagVilkårsvurderingForBarnMedOpphold(listOf(barnAktør), bosattFom, opphold)
            val digitalSøknad =
                lagSøknad(
                    søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false,
                    barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnetsFnr to true),
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnetsFnr to true),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @Test
        fun `skal gi ikke oppfylt for søker ved nei til opphold over 12 måneder selv med lang nok tillatelse`() {
            // Arrange
            val bosattFom = iDag.minusMonths(3)
            val opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = bosattFom))
            val vilkårsvurdering = lagVilkårsvurderingForSøkerMedOpphold(bosattFom, opphold)
            val søkerAktør = vilkårsvurdering.personResultater.single().aktør
            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = false, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(søkerAktør), digitalSøknad)

            // Assert
            assertThat(vilkårsvurdering.hentPreutfyltBosattIRiket().resultat).isEqualTo(IKKE_OPPFYLT)
        }

        @Test
        fun `skal gi ikke oppfylt for barn ved nei til opphold over 12 måneder selv med lang nok tillatelse`() {
            // Arrange
            val bosattFom = iDag.minusMonths(3)
            val opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = bosattFom))
            val barnAktør = randomAktør()
            val barnetsFnr = barnAktør.aktivFødselsnummer()
            val vilkårsvurdering = lagVilkårsvurderingForBarnMedOpphold(listOf(barnAktør), bosattFom, opphold)
            val digitalSøknad =
                lagSøknad(
                    søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false,
                    barneIdenterTilPlanleggerBoINorge12Mnd = mapOf(barnetsFnr to false),
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = mapOf(barnetsFnr to true),
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, listOf(barnAktør), digitalSøknad)

            // Assert
            assertThat(vilkårsvurdering.hentPreutfyltBosattIRiket().resultat).isEqualTo(IKKE_OPPFYLT)
        }

        @ParameterizedTest(name = "Søker planlagt opphold mer enn 12 mnd: {0}, barn planlagt opphold mer enn 12 mnd: {1}, forventet resultat: {2}")
        @CsvSource(
            "false,true,OPPFYLT",
            "true,false,IKKE_OPPFYLT",
        )
        fun `skal bruke svaret for hvert barn når søker har et annet svar om planlagt opphold`(
            søkerPlanleggerÅBoINorge: Boolean,
            barnaPlanleggerÅBoINorge: Boolean,
            forventetResultat: Resultat,
        ) {
            // Arrange
            val barnAktører = listOf(randomAktør(), randomAktør())
            val barnasIdenter = barnAktører.map { it.aktivFødselsnummer() }
            val vilkårsvurdering =
                lagVilkårsvurderingForBarnMedOpphold(
                    barnAktører = barnAktører,
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )
            val digitalSøknad =
                lagSøknad(
                    søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false,
                    søkerPlanleggerÅBoINorge12Mnd = søkerPlanleggerÅBoINorge,
                    barneIdenterTilPlanleggerBoINorge12Mnd = barnasIdenter.associateWith { barnaPlanleggerÅBoINorge },
                    barneIdenterTilHarOppholdtSegUtenforNorgeSiste12Mnd = barnasIdenter.associateWith { true },
                )

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, barnAktører, digitalSøknad)

            // Assert
            barnAktører.forEach { aktør ->
                val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket(aktør)
                assertThat(vilkårResultat.resultat).isEqualTo(forventetResultat)
                val harKontrollbegrunnelseForOppholdstillatelse = vilkårResultat.begrunnelseForManuellKontroll == INFORMASJON_OM_OPPHOLDSTILLATELSE
                assertThat(harKontrollbegrunnelseForOppholdstillatelse).isEqualTo(barnaPlanleggerÅBoINorge)
            }
        }

        @Test
        fun `skal gi oppfylt når planlagt opphold mer enn 12 mnd og midlertidig oppholdstillatelse varer i mer enn 12 mnd`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(1), tom = iDag.plusMonths(23))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen varer i mindre enn 12 mnd selv om det er mer enn 12 mnd fra bosatt fom til oppholdstillatelse tom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(1), tom = iDag.plusMonths(10))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen er utløpt`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(24), tom = iDag.minusDays(1))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen starter frem i tid`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.plusMonths(1))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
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

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(INFORMASJON_OM_OPPHOLDSTILLATELSE)
        }

        @Test
        fun `skal gi oppfylt når bosatt-perioden slutter i fremtiden`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    bosattTom = iDag.plusMonths(2),
                    opphold = listOf(PERMANENT to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(INFORMASJON_OM_OPPHOLDSTILLATELSE)
        }

        @Test
        fun `skal ignorere oppholdstillatelse med type OPPLYSNING_MANGLER`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(OPPHOLDSTILLATELSE.OPPLYSNING_MANGLER to DatoIntervallEntitet(fom = iDag.minusMonths(3))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @Test
        fun `skal gi oppfylt når bostedsperioden avsluttes i dag`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(10),
                    bosattTom = iDag,
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(10), tom = iDag.plusYears(2))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(INFORMASJON_OM_OPPHOLDSTILLATELSE)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen utløper nøyaktig 12 måneder etter bosatt fom`() {
            // Arrange
            val bosattFom = iDag.withDayOfMonth(1).minusMonths(6)
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = bosattFom,
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = bosattFom.minusMonths(18), tom = bosattFom.plusMonths(12))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }

        @Test
        fun `skal gi oppfylt når oppholdstillatelsen utløper én dag etter 12 måneder fra bosatt fom`() {
            // Arrange
            val bosattFom = iDag.withDayOfMonth(1).minusMonths(6)
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = bosattFom,
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = bosattFom.minusMonths(18), tom = bosattFom.plusMonths(12).plusDays(1))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isEqualTo(INFORMASJON_OM_OPPHOLDSTILLATELSE)
        }

        @Test
        fun `skal ikke gi oppfylt basert på oppholdstillatelse når bosatt-perioden er avsluttet`() {
            // Arrange
            val bosattFom = iDag.minusMonths(6)
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = bosattFom,
                    bosattTom = iDag.minusDays(1),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = iDag.minusMonths(24), tom = iDag.plusYears(2))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val resultater =
                vilkårsvurdering.personResultater
                    .single()
                    .vilkårResultater
                    .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }

            assertThat(resultater).isNotEmpty()
            assertThat(resultater).noneSatisfy {
                assertThat(it.begrunnelseForManuellKontroll).isEqualTo(INFORMASJON_OM_OPPHOLDSTILLATELSE)
            }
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

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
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

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(OPPFYLT)
        }

        @Test
        fun `skal ikke gi oppfylt når oppholdstillatelsen mangler fom`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingForSøkerMedOpphold(
                    bosattFom = iDag.minusMonths(3),
                    opphold = listOf(MIDLERTIDIG to DatoIntervallEntitet(fom = null, tom = iDag.plusMonths(2))),
                )

            val digitalSøknad = lagSøknad(søkerPlanleggerÅBoINorge12Mnd = true, søkerHarOppholdtSegSammenhengendeINorgeSiste12Mnd = false)

            // Act
            preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, vilkårsvurdering.personResultater.map { it.aktør }, digitalSøknad)

            // Assert
            val vilkårResultat = vilkårsvurdering.hentPreutfyltBosattIRiket()
            assertThat(vilkårResultat.resultat).isEqualTo(IKKE_VURDERT)
            assertThat(vilkårResultat.evalueringÅrsaker).containsExactly(BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND.hentNavn())
            assertThat(vilkårResultat.begrunnelseForManuellKontroll).isNull()
        }
    }

    private fun lagVilkårsvurderingForBarnMedOpphold(
        barnAktører: List<Aktør>,
        bosattFom: LocalDate,
        opphold: List<Pair<OPPHOLDSTILLATELSE, DatoIntervallEntitet>>,
        fødselsdato: LocalDate = iDag.minusYears(2),
        bostedsperioder: List<DatoIntervallEntitet> = listOf(DatoIntervallEntitet(fom = bosattFom)),
    ): Vilkårsvurdering {
        val behandling = lagBehandling(årsak = BehandlingÅrsak.SØKNAD)
        val persongrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                barnasFødselsdatoer = List(barnAktører.size) { fødselsdato },
                søkerPersonIdent = randomFnr(),
                barnasIdenter = barnAktører.map { it.aktivFødselsnummer() },
                barnAktør = barnAktører,
            ).also { grunnlag ->
                grunnlag.barna.forEach { barn ->
                    barn.statsborgerskap = mutableListOf()
                    barn.bostedsadresser =
                        bostedsperioder
                            .mapIndexed { index, periode -> lagGrVegadresseBostedsadresse(periode = periode, matrikkelId = index.toLong()) }
                            .toMutableList()
                    barn.opphold =
                        opphold
                            .map { (type, periode) -> GrOpphold(type = type, gyldigPeriode = periode, person = barn) }
                            .toMutableList()
                }
            }
        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = it.personResultater.filter { personResultat -> personResultat.aktør in barnAktører }.toSet()
            }
        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag
        return vilkårsvurdering
    }

    private fun lagVilkårsvurderingForSøkerMedOpphold(
        bosattFom: LocalDate,
        opphold: List<Pair<OPPHOLDSTILLATELSE, DatoIntervallEntitet>>,
        bosattTom: LocalDate? = null,
        bostedsperioder: List<DatoIntervallEntitet> = listOf(DatoIntervallEntitet(fom = bosattFom, tom = bosattTom)),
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
                grunnlag.søker.statsborgerskap = mutableListOf()
                grunnlag.søker.bostedsadresser =
                    bostedsperioder
                        .mapIndexed { index, periode -> lagGrVegadresseBostedsadresse(periode = periode, matrikkelId = index.toLong()) }
                        .toMutableList()
                grunnlag.søker.opphold =
                    opphold
                        .map { (type, periode) -> GrOpphold(type = type, gyldigPeriode = periode, person = grunnlag.søker) }
                        .toMutableList()
            }

        val vilkårsvurdering =
            lagVilkårsvurdering(persongrunnlag, behandling).also {
                it.personResultater = setOf(lagPersonResultat(vilkårsvurdering = it, aktør = søkerAktør))
            }

        every { persongrunnlagService.hentAktivThrows(behandling.id) } returns persongrunnlag

        return vilkårsvurdering
    }

    private fun Vilkårsvurdering.hentPreutfyltBosattIRiket(aktør: Aktør? = null): VilkårResultat = hentPreutfylteBosattIRiket(aktør).minBy { it.periodeFom!! }

    private fun Vilkårsvurdering.hentPreutfylteBosattIRiket(aktør: Aktør? = null): List<VilkårResultat> =
        personResultater
            .single { aktør == null || it.aktør == aktør }
            .vilkårResultater
            .filter { it.vilkårType == Vilkår.BOSATT_I_RIKET }
}
