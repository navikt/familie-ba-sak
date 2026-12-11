package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse.Vilkårbeskrivelsegrunnlag.Utfall
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDate

class VilkårbeskrivelsesetningrekkefølgeTest {
    @Nested
    inner class Compare {
        @Test
        fun `skal sortere ikke oppfylt før kunne ikke vurderes`() {
            // Arrange
            val kunneIkkeVurderes = Vilkårbeskrivelsesetning.Søker(Vilkår.BOSATT_I_RIKET, Utfall.KUNNE_IKKE_VURDERES)
            val ikkeOppfylt = Vilkårbeskrivelsesetning.Barn(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT, listOf(LocalDate.of(2024, 1, 1)))

            // Act
            val sortert = listOf(kunneIkkeVurderes, ikkeOppfylt).sortedWith(Vilkårbeskrivelsesetningrekkefølge)

            // Assert
            assertThat(sortert).containsExactly(ikkeOppfylt, kunneIkkeVurderes)
        }

        @Test
        fun `skal sortere søker før søker og barn, og søker og barn før barn`() {
            // Arrange
            val søker = Vilkårbeskrivelsesetning.Søker(Vilkår.UTVIDET_BARNETRYGD, Utfall.IKKE_OPPFYLT)

            val fødselsdato = LocalDate.of(2024, 1, 1)
            val søkerOgBarn = Vilkårbeskrivelsesetning.SøkerOgBarn(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT, listOf(fødselsdato))
            val barn = Vilkårbeskrivelsesetning.Barn(Vilkår.UNDER_18_ÅR, Utfall.IKKE_OPPFYLT, listOf(fødselsdato))

            // Act
            val sortert = listOf(barn, søkerOgBarn, søker).sortedWith(Vilkårbeskrivelsesetningrekkefølge)

            // Assert
            assertThat(sortert).containsExactly(søker, søkerOgBarn, barn)
        }

        @Test
        fun `skal sortere setninger for barn med eldste barn først`() {
            // Arrange
            val yngsteBarn = Vilkårbeskrivelsesetning.Barn(Vilkår.UNDER_18_ÅR, Utfall.IKKE_OPPFYLT, listOf(LocalDate.of(2026, 2, 2)))
            val eldsteBarn = Vilkårbeskrivelsesetning.Barn(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT, listOf(LocalDate.of(2019, 5, 10)))

            // Act
            val sortert = listOf(yngsteBarn, eldsteBarn).sortedWith(Vilkårbeskrivelsesetningrekkefølge)

            // Assert
            assertThat(sortert).containsExactly(eldsteBarn, yngsteBarn)
        }

        @Test
        fun `skal sortere setninger for søker og barn med eldste barn først`() {
            // Arrange
            val yngsteBarn = Vilkårbeskrivelsesetning.SøkerOgBarn(Vilkår.BOSATT_I_RIKET, Utfall.IKKE_OPPFYLT, listOf(LocalDate.of(2026, 2, 2)))
            val eldsteBarn = Vilkårbeskrivelsesetning.SøkerOgBarn(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT, listOf(LocalDate.of(2019, 5, 10)))

            // Act
            val sortert = listOf(yngsteBarn, eldsteBarn).sortedWith(Vilkårbeskrivelsesetningrekkefølge)

            // Assert
            assertThat(sortert).containsExactly(eldsteBarn, yngsteBarn)
        }

        @Test
        fun `skal bruke eldste barn selv om fødselsdatoene ikke er sortert`() {
            // Arrange
            val usortert = Vilkårbeskrivelsesetning.Barn(Vilkår.UNDER_18_ÅR, Utfall.IKKE_OPPFYLT, listOf(LocalDate.of(2026, 2, 2), LocalDate.of(2019, 5, 10)))
            val mellomste = Vilkårbeskrivelsesetning.Barn(Vilkår.BOR_MED_SØKER, Utfall.IKKE_OPPFYLT, listOf(LocalDate.of(2022, 6, 15)))

            // Act
            val sortert = listOf(mellomste, usortert).sortedWith(Vilkårbeskrivelsesetningrekkefølge)

            // Assert
            assertThat(sortert).containsExactly(usortert, mellomste)
        }

        @Test
        fun `skal sortere etter vilkår når resten er likt`() {
            // Arrange
            val fødselsdato = LocalDate.of(2026, 2, 2)
            val lovligOpphold = Vilkårbeskrivelsesetning.Barn(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT, listOf(fødselsdato))
            val bosattIRiket = Vilkårbeskrivelsesetning.Barn(Vilkår.BOSATT_I_RIKET, Utfall.IKKE_OPPFYLT, listOf(fødselsdato))

            // Act
            val sortert = listOf(lovligOpphold, bosattIRiket).sortedWith(Vilkårbeskrivelsesetningrekkefølge)

            // Assert
            assertThat(sortert).containsExactly(bosattIRiket, lovligOpphold)
        }

        @Test
        fun `skal sortere mange vilkår riktig`() {
            // Arrange
            val fødselsdatoYngsteBarn = LocalDate.of(2024, 2, 2)
            val fødselsdatoEldsteBarn = LocalDate.of(2020, 1, 1)

            val lovligOppholdForSøker = Vilkårbeskrivelsesetning.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT)

            val bosattIRiketForSøkerOgEldsteBarn = Vilkårbeskrivelsesetning.SøkerOgBarn(Vilkår.BOSATT_I_RIKET, Utfall.IKKE_OPPFYLT, listOf(fødselsdatoEldsteBarn))

            val under18ÅrForEldsteBarn = Vilkårbeskrivelsesetning.Barn(Vilkår.UNDER_18_ÅR, Utfall.IKKE_OPPFYLT, listOf(fødselsdatoEldsteBarn))
            val borMedSøkerForEldsteBarn = Vilkårbeskrivelsesetning.Barn(Vilkår.BOR_MED_SØKER, Utfall.IKKE_OPPFYLT, listOf(fødselsdatoEldsteBarn))

            val giftPartnerskapForYngsteBarn = Vilkårbeskrivelsesetning.Barn(Vilkår.GIFT_PARTNERSKAP, Utfall.IKKE_OPPFYLT, listOf(fødselsdatoYngsteBarn))
            val bosattIRiketForYngsteBarn = Vilkårbeskrivelsesetning.Barn(Vilkår.BOSATT_I_RIKET, Utfall.KUNNE_IKKE_VURDERES, listOf(fødselsdatoYngsteBarn))

            // Act
            val sortert =
                listOf(
                    bosattIRiketForYngsteBarn,
                    giftPartnerskapForYngsteBarn,
                    borMedSøkerForEldsteBarn,
                    under18ÅrForEldsteBarn,
                    bosattIRiketForSøkerOgEldsteBarn,
                    lovligOppholdForSøker,
                ).sortedWith(Vilkårbeskrivelsesetningrekkefølge)

            // Assert
            assertThat(sortert).containsExactly(
                lovligOppholdForSøker,
                bosattIRiketForSøkerOgEldsteBarn,
                under18ÅrForEldsteBarn,
                borMedSøkerForEldsteBarn,
                giftPartnerskapForYngsteBarn,
                bosattIRiketForYngsteBarn,
            )
        }
    }
}
