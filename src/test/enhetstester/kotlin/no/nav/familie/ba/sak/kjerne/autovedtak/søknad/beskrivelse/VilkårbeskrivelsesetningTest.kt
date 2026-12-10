package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse.Vilkårbeskrivelsegrunnlag.Utfall
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate

class VilkårbeskrivelsesetningTest {
    @Nested
    inner class Opprett {
        @Test
        fun `skal opprette setning for søker når bare søker har vilkåret`() {
            // Arrange
            val vilkårbeskrivelsegrunnlag = listOf(Vilkårbeskrivelsegrunnlag.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT))

            // Act
            val vilkårbeskrivelsesetning = Vilkårbeskrivelsesetning.opprett(vilkårbeskrivelsegrunnlag)

            // Assert
            assertThat(vilkårbeskrivelsesetning).isEqualTo(Vilkårbeskrivelsesetning.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT))
        }

        @Test
        fun `skal opprette setning for barn med fødselsdatoene sortert når bare barn har vilkåret`() {
            // Arrange
            val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)
            val fødselsdatoEldsteBarn = LocalDate.of(2024, 1, 1)
            val barnasFødselsdatoer = listOf(fødselsdatoEldsteBarn, fødselsdatoYngsteBarn)

            val vilkårbeskrivelsegrunnlag =
                listOf(
                    Vilkårbeskrivelsegrunnlag.Barn(Vilkår.BOR_MED_SØKER, Utfall.IKKE_OPPFYLT, fødselsdatoYngsteBarn),
                    Vilkårbeskrivelsegrunnlag.Barn(Vilkår.BOR_MED_SØKER, Utfall.IKKE_OPPFYLT, fødselsdatoEldsteBarn),
                )

            // Act
            val vilkårbeskrivelsesetning = Vilkårbeskrivelsesetning.opprett(vilkårbeskrivelsegrunnlag)

            // Assert
            assertThat(vilkårbeskrivelsesetning).isEqualTo(
                Vilkårbeskrivelsesetning.Barn(Vilkår.BOR_MED_SØKER, Utfall.IKKE_OPPFYLT, barnasFødselsdatoer),
            )
        }

        @Test
        fun `skal opprette setning for søker og barn med fødselsdatoene sortert når både søker og barn har vilkåret`() {
            // Arrange
            val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)
            val fødselsdatoEldsteBarn = LocalDate.of(2024, 1, 1)
            val barnasFødselsdatoer = listOf(fødselsdatoEldsteBarn, fødselsdatoYngsteBarn)

            val vilkårbeskrivelsegrunnlag =
                listOf(
                    Vilkårbeskrivelsegrunnlag.Barn(Vilkår.BOSATT_I_RIKET, Utfall.KUNNE_IKKE_VURDERES, fødselsdatoYngsteBarn),
                    Vilkårbeskrivelsegrunnlag.Søker(Vilkår.BOSATT_I_RIKET, Utfall.KUNNE_IKKE_VURDERES),
                    Vilkårbeskrivelsegrunnlag.Barn(Vilkår.BOSATT_I_RIKET, Utfall.KUNNE_IKKE_VURDERES, fødselsdatoEldsteBarn),
                )

            // Act
            val vilkårbeskrivelsesetning = Vilkårbeskrivelsesetning.opprett(vilkårbeskrivelsegrunnlag)

            // Assert
            assertThat(vilkårbeskrivelsesetning).isEqualTo(
                Vilkårbeskrivelsesetning.SøkerOgBarn(Vilkår.BOSATT_I_RIKET, Utfall.KUNNE_IKKE_VURDERES, barnasFødselsdatoer),
            )
        }

        @Test
        fun `skal kaste feil når det ikke finnes vilkårbeskrivelsegrunnlag`() {
            // Act & Assert
            val feil = assertThrows<Feil> { Vilkårbeskrivelsesetning.opprett(emptyList()) }
            assertThat(feil.message).isEqualTo("Kan ikke opprette vilkårbeskrivelsesetning uten vilkårbeskrivelsegrunnlag.")
        }

        @Test
        fun `skal kaste feil når vilkårbeskrivelsegrunnlagene har ulike vilkår`() {
            // Arrange
            val vilkårbeskrivelsegrunnlag =
                listOf(
                    Vilkårbeskrivelsegrunnlag.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT),
                    Vilkårbeskrivelsegrunnlag.Søker(Vilkår.BOSATT_I_RIKET, Utfall.IKKE_OPPFYLT),
                )

            // Act & Assert
            val feil = assertThrows<Feil> { Vilkårbeskrivelsesetning.opprett(vilkårbeskrivelsegrunnlag) }
            assertThat(feil.message).isEqualTo("Alle vilkårbeskrivelsegrunnlag i en vilkårbeskrivelsesetning må ha samme vilkår.")
        }

        @Test
        fun `skal kaste feil når vilkårbeskrivelsegrunnlagene har ulike utfall`() {
            // Arrange
            val vilkårbeskrivelsegrunnlag =
                listOf(
                    Vilkårbeskrivelsegrunnlag.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT),
                    Vilkårbeskrivelsegrunnlag.Barn(Vilkår.LOVLIG_OPPHOLD, Utfall.KUNNE_IKKE_VURDERES, LocalDate.of(2024, 1, 1)),
                )

            // Act & Assert
            val feil = assertThrows<Feil> { Vilkårbeskrivelsesetning.opprett(vilkårbeskrivelsegrunnlag) }
            assertThat(feil.message).isEqualTo("Alle vilkårbeskrivelsegrunnlag i en vilkårbeskrivelsesetning må ha samme utfall.")
        }
    }

    @Nested
    inner class TilTekst {
        @Test
        fun `skal lage tekst for søker når vilkåret ikke er oppfylt`() {
            // Arrange
            val vilkårbeskrivelsesetning = Vilkårbeskrivelsesetning.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT)

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo("Vilkår «Lovlig opphold» for søker er ikke oppfylt.")
        }

        @Test
        fun `skal lage tekst for søker når vilkåret ikke kunne vurderes`() {
            // Arrange
            val vilkårbeskrivelsesetning = Vilkårbeskrivelsesetning.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.KUNNE_IKKE_VURDERES)

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo("Vilkår «Lovlig opphold» for søker kunne ikke vurderes automatisk og er ikke preutfylt.")
        }

        @Test
        fun `skal lage tekst for ett barn`() {
            // Arrange
            val fødselsdato = LocalDate.of(2025, 3, 14)
            val barnasFødselsdatoer = listOf(fødselsdato)

            val vilkårbeskrivelsesetning = Vilkårbeskrivelsesetning.Barn(Vilkår.BOR_MED_SØKER, Utfall.IKKE_OPPFYLT, barnasFødselsdatoer)

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo("Vilkår «Bor med søker» for barnet født 14.03.2025 er ikke oppfylt.")
        }

        @Test
        fun `skal lage tekst for to barn`() {
            // Arrange
            val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)
            val fødselsdatoEldsteBarn = LocalDate.of(2024, 1, 1)
            val barnasFødselsdatoer = listOf(fødselsdatoEldsteBarn, fødselsdatoYngsteBarn)

            val vilkårbeskrivelsesetning =
                Vilkårbeskrivelsesetning.Barn(Vilkår.BOSATT_I_RIKET, Utfall.IKKE_OPPFYLT, barnasFødselsdatoer)

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo("Vilkår «Bosatt i riket» for barna født 01.01.2024 og 02.02.2026 er ikke oppfylt.")
        }

        @Test
        fun `skal lage tekst for tre barn`() {
            // Arrange
            val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)
            val fødselsdatoMellomsteBarn = LocalDate.of(2022, 6, 15)
            val fødselsdatoEldsteBarn = LocalDate.of(2019, 5, 10)
            val barnasFødselsdatoer = listOf(fødselsdatoEldsteBarn, fødselsdatoMellomsteBarn, fødselsdatoYngsteBarn)

            val vilkårbeskrivelsesetning =
                Vilkårbeskrivelsesetning.Barn(
                    Vilkår.BOSATT_I_RIKET,
                    Utfall.IKKE_OPPFYLT,
                    barnasFødselsdatoer,
                )

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo("Vilkår «Bosatt i riket» for barna født 10.05.2019, 15.06.2022 og 02.02.2026 er ikke oppfylt.")
        }

        @ParameterizedTest
        @CsvSource(
            "2, begge barna",
            "3, de tre barna",
            "4, de fire barna",
            "5, de fem barna",
            "6, de 6 barna",
        )
        fun `skal skrive fødselsdatoen én gang når alle barna har samme fødselsdato`(
            antallBarn: Int,
            forventetAntallBarnTekst: String,
        ) {
            // Arrange
            val fødselsdato = LocalDate.of(2024, 1, 1)
            val barnasFødselsdatoer = List(antallBarn) { fødselsdato }

            val vilkårbeskrivelsesetning = Vilkårbeskrivelsesetning.Barn(Vilkår.BOR_MED_SØKER, Utfall.IKKE_OPPFYLT, barnasFødselsdatoer)

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo("Vilkår «Bor med søker» for $forventetAntallBarnTekst født 01.01.2024 er ikke oppfylt.")
        }

        @Test
        fun `skal skrive hver fødselsdato én gang når tvillinger har et søsken`() {
            // Arrange
            val fødselsdatoTvillinger = LocalDate.of(2024, 1, 1)
            val fødselsdatoSøsken = LocalDate.of(2026, 2, 2)

            val barnasFødselsdatoer = listOf(fødselsdatoTvillinger, fødselsdatoTvillinger, fødselsdatoSøsken)

            val vilkårbeskrivelsesetning =
                Vilkårbeskrivelsesetning.Barn(
                    Vilkår.BOSATT_I_RIKET,
                    Utfall.IKKE_OPPFYLT,
                    barnasFødselsdatoer,
                )

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo("Vilkår «Bosatt i riket» for barna født 01.01.2024 og 02.02.2026 er ikke oppfylt.")
        }

        @Test
        fun `skal lage tekst for søker og barn`() {
            // Arrange
            val fødselsdatoYngsteBarn = LocalDate.of(2026, 2, 2)
            val fødselsdatoEldsteBarn = LocalDate.of(2024, 1, 1)
            val barnasFødselsdatoer = listOf(fødselsdatoEldsteBarn, fødselsdatoYngsteBarn)

            val vilkårbeskrivelsesetning =
                Vilkårbeskrivelsesetning.SøkerOgBarn(Vilkår.BOSATT_I_RIKET, Utfall.KUNNE_IKKE_VURDERES, barnasFødselsdatoer)

            // Act
            val tekst = vilkårbeskrivelsesetning.tilTekst()

            // Assert
            assertThat(tekst).isEqualTo(
                "Vilkår «Bosatt i riket» for søker og for barna født 01.01.2024 og 02.02.2026 kunne ikke vurderes automatisk og er ikke preutfylt.",
            )
        }
    }
}
