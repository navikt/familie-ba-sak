package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagVilkårResultat
import no.nav.familie.ba.sak.datagenerator.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDate

class VilkårbeskriverTest {
    private val vilkårsvurdering = lagVilkårsvurdering()
    private val fødselsdatoerForBarn = mutableMapOf<Aktør, LocalDate>()

    @Nested
    inner class LagBeskrivelseForVilkårSomKreverManuellKontroll {
        @Nested
        inner class IkkeOppfylt {
            @Test
            fun `skal beskrive vilkår for ett barn`() {
                // Arrange
                val fødselsdato = LocalDate.of(2025, 3, 14)

                val vilkårSomKreverManuellBehandling =
                    lagBarnetsVilkårSomKreverManuellBehandling(
                        fødselsdato,
                        Vilkår.BOR_MED_SØKER to Resultat.IKKE_OPPFYLT,
                    )

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bor med søker» for barnet født 14.03.2025 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive vilkår for bare søker`() {
                // Arrange
                val vilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.LOVLIG_OPPHOLD to Resultat.IKKE_OPPFYLT)

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Lovlig opphold» for søker er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive vilkår for utvidet barnetrygd`() {
                // Arrange
                val vilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.UTVIDET_BARNETRYGD to Resultat.IKKE_OPPFYLT)

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Utvidet barnetrygd» for søker er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive vilkår for søker og barn med søker først og eldste barn først`() {
                // Arrange
                val fødselsdatoEldsteBarn = LocalDate.of(2024, 1, 1)
                val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)

                val søkersVilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val yngsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoYngsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)
                val eldsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoEldsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = yngsteBarnetsVilkårSomKreverManuellBehandling + eldsteBarnetsVilkårSomKreverManuellBehandling + søkersVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for søker og for barna født 01.01.2024 og 02.02.2026 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive vilkår for søker og ett barn`() {
                // Arrange
                val fødselsdato = LocalDate.of(2026, 2, 2)

                val søkersVilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val barnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdato, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = barnetsVilkårSomKreverManuellBehandling + søkersVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for søker og for barnet født 02.02.2026 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive vilkår for to barn`() {
                // Arrange
                val fødselsdatoEldsteBarn = LocalDate.of(2024, 1, 1)
                val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)

                val yngsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoYngsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)
                val eldsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoEldsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = yngsteBarnetsVilkårSomKreverManuellBehandling + eldsteBarnetsVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for barna født 01.01.2024 og 02.02.2026 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive vilkår for tre barn sortert med eldste barn først`() {
                // Arrange
                val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)
                val fødselsdatoMellomsteBarn = LocalDate.of(2022, 6, 15)
                val fødselsdatoEldsteBarn = LocalDate.of(2019, 5, 10)

                val yngsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoYngsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)
                val mellomsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoMellomsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)
                val eldsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoEldsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = mellomsteBarnetsVilkårSomKreverManuellBehandling + yngsteBarnetsVilkårSomKreverManuellBehandling + eldsteBarnetsVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for barna født 10.05.2019, 15.06.2022 og 02.02.2026 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal skrive fødselsdatoen én gang for tvillinger`() {
                // Arrange
                val fødselsdatoTvillinger = LocalDate.of(2024, 1, 1)

                val førsteTvillingensVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoTvillinger, Vilkår.BOR_MED_SØKER to Resultat.IKKE_OPPFYLT)
                val andreTvillingensVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoTvillinger, Vilkår.BOR_MED_SØKER to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = førsteTvillingensVilkårSomKreverManuellBehandling + andreTvillingensVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bor med søker» for begge barna født 01.01.2024 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal skrive fødselsdatoen én gang for trillinger`() {
                // Arrange
                val fødselsdatoTrillinger = LocalDate.of(2024, 1, 1)

                val førsteTrillingensVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoTrillinger, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)
                val andreTrillingensVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoTrillinger, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)
                val tredjeTrillingensVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoTrillinger, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = førsteTrillingensVilkårSomKreverManuellBehandling + andreTrillingensVilkårSomKreverManuellBehandling + tredjeTrillingensVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for de tre barna født 01.01.2024 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive flere vilkår for ulike personer med søker først`() {
                // Arrange
                val fødselsdato = LocalDate.of(2026, 2, 2)

                val søkersVilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.LOVLIG_OPPHOLD to Resultat.IKKE_OPPFYLT)

                val barnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdato, Vilkår.BOR_MED_SØKER to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = barnetsVilkårSomKreverManuellBehandling + søkersVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Lovlig opphold» for søker er ikke oppfylt.\n" +
                        "Vilkår «Bor med søker» for barnet født 02.02.2026 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal skrive én setning per vilkår når samme person ikke oppfyller to vilkår`() {
                // Arrange
                val fødselsdato = LocalDate.of(2026, 2, 2)

                val vilkårSomKreverManuellBehandling =
                    lagBarnetsVilkårSomKreverManuellBehandling(
                        fødselsdato,
                        Vilkår.LOVLIG_OPPHOLD to Resultat.IKKE_OPPFYLT,
                        Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT,
                    )

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for barnet født 02.02.2026 er ikke oppfylt.\n" +
                        "Vilkår «Lovlig opphold» for barnet født 02.02.2026 er ikke oppfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }
        }

        @Nested
        inner class KunneIkkeVurderes {
            @Test
            fun `skal beskrive vilkår for søker`() {
                // Arrange
                val vilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.LOVLIG_OPPHOLD to Resultat.IKKE_VURDERT)

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Lovlig opphold» for søker kunne ikke vurderes automatisk og er ikke preutfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal beskrive vilkår for søker og barn`() {
                // Arrange
                val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)
                val fødselsdatoEldsteBarn = LocalDate.of(2024, 1, 1)

                val søkersVilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.BOSATT_I_RIKET to Resultat.IKKE_VURDERT)

                val yngsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoYngsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_VURDERT)
                val eldsteBarnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoEldsteBarn, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_VURDERT)

                val vilkårSomKreverManuellBehandling = søkersVilkårSomKreverManuellBehandling + yngsteBarnetsVilkårSomKreverManuellBehandling + eldsteBarnetsVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for søker og for barna født 01.01.2024 og 02.02.2026 kunne ikke vurderes automatisk og er ikke preutfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal skrive fødselsdatoen én gang for tvillinger`() {
                // Arrange
                val fødselsdatoTvillinger = LocalDate.of(2024, 1, 1)

                val førsteTvillingensVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoTvillinger, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_VURDERT)
                val andreTvillingensVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdatoTvillinger, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_VURDERT)

                val vilkårSomKreverManuellBehandling = førsteTvillingensVilkårSomKreverManuellBehandling + andreTvillingensVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for begge barna født 01.01.2024 kunne ikke vurderes automatisk og er ikke preutfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }
        }

        @Nested
        inner class Kombinasjon {
            @Test
            fun `skal beskrive ikke oppfylte vilkår før vilkår som ikke kunne vurderes`() {
                // Arrange
                val fødselsdato = LocalDate.of(2026, 2, 2)

                val søkersVilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.LOVLIG_OPPHOLD to Resultat.IKKE_VURDERT)

                val barnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdato, Vilkår.BOR_MED_SØKER to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = søkersVilkårSomKreverManuellBehandling + barnetsVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bor med søker» for barnet født 02.02.2026 er ikke oppfylt.\n" +
                        "Vilkår «Lovlig opphold» for søker kunne ikke vurderes automatisk og er ikke preutfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }

            @Test
            fun `skal skrive egne setninger når samme vilkår er ikke oppfylt for én person og ikke kunne vurderes for en annen`() {
                // Arrange
                val fødselsdato = LocalDate.of(2026, 2, 2)

                val søkersVilkårSomKreverManuellBehandling = lagSøkersVilkårSomKreverManuellBehandling(Vilkår.BOSATT_I_RIKET to Resultat.IKKE_VURDERT)

                val barnetsVilkårSomKreverManuellBehandling = lagBarnetsVilkårSomKreverManuellBehandling(fødselsdato, Vilkår.BOSATT_I_RIKET to Resultat.IKKE_OPPFYLT)

                val vilkårSomKreverManuellBehandling = søkersVilkårSomKreverManuellBehandling + barnetsVilkårSomKreverManuellBehandling

                // Act
                val beskrivelse = Vilkårbeskriver.lagBeskrivelseForVilkårSomKreverManuellKontroll(vilkårSomKreverManuellBehandling, fødselsdatoerForBarn)

                // Assert
                assertThat(beskrivelse).isEqualTo(
                    "Vilkår «Bosatt i riket» for barnet født 02.02.2026 er ikke oppfylt.\n" +
                        "Vilkår «Bosatt i riket» for søker kunne ikke vurderes automatisk og er ikke preutfylt.\n" +
                        "Søknaden må behandles manuelt.",
                )
            }
        }
    }

    private fun lagSøkersVilkårSomKreverManuellBehandling(vararg vilkårMedResultat: Pair<Vilkår, Resultat>): List<Pair<PersonResultat, VilkårResultat>> {
        val aktør = randomAktør()
        return lagVilkårSomKreverManuellBehandling(aktør, vilkårMedResultat.toList())
    }

    private fun lagBarnetsVilkårSomKreverManuellBehandling(
        fødselsdato: LocalDate,
        vararg vilkårMedResultat: Pair<Vilkår, Resultat>,
    ): List<Pair<PersonResultat, VilkårResultat>> {
        val aktør = randomAktør()
        fødselsdatoerForBarn[aktør] = fødselsdato
        // Barn har alltid vilkåret «Er under 18 år», som skiller dem fra søker
        val vilkårMedResultatForBarn = listOf(Vilkår.UNDER_18_ÅR to Resultat.OPPFYLT) + vilkårMedResultat
        return lagVilkårSomKreverManuellBehandling(aktør, vilkårMedResultatForBarn)
    }

    private fun lagVilkårSomKreverManuellBehandling(
        aktør: Aktør,
        vilkårMedResultat: List<Pair<Vilkår, Resultat>>,
    ): List<Pair<PersonResultat, VilkårResultat>> {
        val personResultat =
            lagPersonResultat(
                vilkårsvurdering = vilkårsvurdering,
                aktør = aktør,
                lagVilkårResultater = { personResultat ->
                    vilkårMedResultat
                        .map { lagVilkårResultat(personResultat = personResultat, vilkårType = it.first, resultat = it.second) }
                        .toSet()
                },
            )
        return personResultat.vilkårResultater
            .filter { it.resultat != Resultat.OPPFYLT }
            .map { personResultat to it }
    }
}
