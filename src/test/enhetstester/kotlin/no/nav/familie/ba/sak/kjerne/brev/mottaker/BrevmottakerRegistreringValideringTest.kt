package no.nav.familie.ba.sak.kjerne.brev.mottaker

import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.datagenerator.lagBrevmottakerDb
import no.nav.familie.ba.sak.kjerne.brev.domene.ManuellBrevmottaker
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class BrevmottakerRegistreringValideringTest {
    @Nested
    inner class ValiderFelter {
        @Test
        fun `skal godta navn og adresselinje 1 og 2 på 80 tegn`() {
            // Arrange
            val brevmottaker =
                lagMottaker(
                    navn = "N".repeat(80),
                    adresselinje1 = "A".repeat(80),
                    adresselinje2 = "B".repeat(80),
                )

            // Act & Assert
            assertThatCode { BrevmottakerRegistreringValidering.validerFelter(brevmottaker) }.doesNotThrowAnyException()
        }

        @Test
        fun `skal avvise navn som er tomt, bare blanktegn eller over 80 tegn`() {
            // Arrange
            val ugyldigeNavn = listOf("", "   ", "N".repeat(81))

            // Act & Assert
            ugyldigeNavn.forEach { navn ->
                forventAvvist { BrevmottakerRegistreringValidering.validerFelter(lagMottaker(navn = navn)) }
            }
        }

        @Test
        fun `skal avvise adresselinje 1 som er tom, bare blanktegn eller over 80 tegn`() {
            // Arrange
            val ugyldigeAdresselinjer = listOf("", "   ", "A".repeat(81))

            // Act & Assert
            ugyldigeAdresselinjer.forEach { adresselinje ->
                forventAvvist {
                    BrevmottakerRegistreringValidering.validerFelter(lagMottaker(adresselinje1 = adresselinje))
                }
            }
        }

        @Test
        fun `skal godta valgfri adresselinje 2 som null tom eller blank`() {
            // Arrange
            val valgfriAdresselinjer: List<String?> = listOf(null, "", "   ")

            // Act & Assert
            valgfriAdresselinjer.forEach { adresselinje ->
                assertThatCode {
                    BrevmottakerRegistreringValidering.validerFelter(lagMottaker(adresselinje2 = adresselinje))
                }.doesNotThrowAnyException()
            }
        }

        @Test
        fun `skal avvise adresselinje 2 på 81 tegn`() {
            // Arrange
            val brevmottaker = lagMottaker(adresselinje2 = "B".repeat(81))

            // Act & Assert
            forventAvvist { BrevmottakerRegistreringValidering.validerFelter(brevmottaker) }
        }

        @Test
        fun `skal godta landkode med to tegn som ikke er reservert`() {
            // Arrange
            val landkoder = listOf("NO", "SE")

            // Act & Assert
            landkoder.forEach { landkode ->
                assertThatCode {
                    BrevmottakerRegistreringValidering.validerFelter(
                        if (landkode == "NO") lagMottaker(landkode = landkode) else lagUtenlandskMottaker(landkode = landkode),
                    )
                }.doesNotThrowAnyException()
            }
        }

        @Test
        fun `skal avvise landkode som er blank, ikke har to tegn eller er XU`() {
            // Arrange
            val ugyldigeLandkoder = listOf("", "  ", "N", "NOR", "XU")

            // Act & Assert
            ugyldigeLandkoder.forEach { landkode ->
                forventAvvist {
                    BrevmottakerRegistreringValidering.validerFelter(lagUtenlandskMottaker(landkode = landkode))
                }
            }
        }

        @Test
        fun `skal avvise bruker med utenlandsk adresse og norsk landkode`() {
            // Arrange
            val brevmottaker = lagMottaker(type = MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE)

            // Act & Assert
            forventAvvist { BrevmottakerRegistreringValidering.validerFelter(brevmottaker) }
        }

        @Test
        fun `skal avvise norsk postnummer som ikke er fire ASCII-sifre`() {
            // Arrange
            val ugyldigePostnumre = listOf("", "123", "12345", "12A4", " 123", "１２３４", "١٢٣٤")

            // Act & Assert
            ugyldigePostnumre.forEach { postnummer ->
                forventAvvist {
                    BrevmottakerRegistreringValidering.validerFelter(lagMottaker(postnummer = postnummer))
                }
            }
        }

        @Test
        fun `skal godta poststed på 50 tegn`() {
            // Arrange
            val brevmottaker = lagMottaker(poststed = "P".repeat(50))

            // Act & Assert
            assertThatCode { BrevmottakerRegistreringValidering.validerFelter(brevmottaker) }.doesNotThrowAnyException()
        }

        @Test
        fun `skal avvise poststed som er tomt, bare blanktegn eller over 50 tegn`() {
            // Arrange
            val ugyldigePoststeder = listOf("", "   ", "P".repeat(51))

            // Act & Assert
            ugyldigePoststeder.forEach { poststed ->
                forventAvvist {
                    BrevmottakerRegistreringValidering.validerFelter(lagMottaker(poststed = poststed))
                }
            }
        }

        @Test
        fun `skal godta utenlandsk adresse med tomt postnummer og poststed`() {
            // Arrange
            val brevmottaker = lagUtenlandskMottaker(postnummer = "", poststed = "")

            // Act & Assert
            assertThatCode { BrevmottakerRegistreringValidering.validerFelter(brevmottaker) }.doesNotThrowAnyException()
        }

        @Test
        fun `skal avvise utenlandsk adresse med utfylt postnummer eller poststed`() {
            // Arrange
            val ugyldigeMottakere =
                listOf(
                    lagUtenlandskMottaker(postnummer = "1234"),
                    lagUtenlandskMottaker(poststed = "Oslo"),
                    lagUtenlandskMottaker(postnummer = " "),
                    lagUtenlandskMottaker(poststed = " "),
                )

            // Act & Assert
            ugyldigeMottakere.forEach { brevmottaker ->
                forventAvvist { BrevmottakerRegistreringValidering.validerFelter(brevmottaker) }
            }
        }
    }

    @Nested
    inner class ValiderMottakerkombinasjon {
        @Test
        fun `skal godta alle enkelttyper når dødsbo er tillatt`() {
            // Arrange
            val mottakertyper = MottakerType.entries

            // Act & Assert
            mottakertyper.forEach { mottakertype ->
                assertThatCode {
                    BrevmottakerRegistreringValidering.validerMottakerkombinasjon(listOf(mottakertype), tillatDødsbo = true)
                }.doesNotThrowAnyException()
            }
        }

        @Test
        fun `skal godta alle enkelttyper unntatt dødsbo når dødsbo ikke er tillatt`() {
            // Arrange
            val mottakertyper = MottakerType.entries

            // Act & Assert
            mottakertyper.forEach { mottakertype ->
                if (mottakertype == MottakerType.DØDSBO) {
                    forventAvvist {
                        BrevmottakerRegistreringValidering.validerMottakerkombinasjon(listOf(mottakertype), tillatDødsbo = false)
                    }
                } else {
                    assertThatCode {
                        BrevmottakerRegistreringValidering.validerMottakerkombinasjon(listOf(mottakertype), tillatDødsbo = false)
                    }.doesNotThrowAnyException()
                }
            }
        }

        @Test
        fun `skal godta bare utenlandsk bruker med fullmektig eller verge i begge rekkefølger`() {
            // Arrange
            val tillattePar =
                listOf(
                    listOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.FULLMEKTIG),
                    listOf(MottakerType.FULLMEKTIG, MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE),
                    listOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.VERGE),
                    listOf(MottakerType.VERGE, MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE),
                )

            // Act & Assert
            tillattePar.forEach { mottakertyper ->
                assertThatCode {
                    BrevmottakerRegistreringValidering.validerMottakerkombinasjon(mottakertyper, tillatDødsbo = false)
                }.doesNotThrowAnyException()
            }
        }

        @Test
        fun `skal avvise par utenom utenlandsk bruker med fullmektig eller verge`() {
            // Arrange
            val tillattePar =
                setOf(
                    setOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.FULLMEKTIG),
                    setOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.VERGE),
                )
            val allePar = MottakerType.entries.flatMap { første -> MottakerType.entries.map { andre -> listOf(første, andre) } }

            // Act & Assert
            allePar.filterNot { it.toSet() in tillattePar && it.distinct().size == 2 }.forEach { mottakertyper ->
                forventAvvist {
                    BrevmottakerRegistreringValidering.validerMottakerkombinasjon(mottakertyper, tillatDødsbo = true)
                }
            }
        }

        @Test
        fun `skal avvise dødsbo sammen med andre mottakere uansett rekkefølge`() {
            // Arrange
            val parMedDødsbo =
                listOf(
                    listOf(MottakerType.DØDSBO, MottakerType.FULLMEKTIG),
                    listOf(MottakerType.FULLMEKTIG, MottakerType.DØDSBO),
                )

            // Act & Assert
            parMedDødsbo.forEach { mottakertyper ->
                val feil =
                    forventAvvist {
                        BrevmottakerRegistreringValidering.validerMottakerkombinasjon(mottakertyper, tillatDødsbo = true)
                    }
                assertThat(feil.message).isEqualTo("Dødsbo kan ikke kombineres med andre brevmottakere.")
            }
        }

        @Test
        fun `skal avvise tre unike mottakertyper`() {
            // Arrange
            val mottakertyper =
                listOf(
                    MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE,
                    MottakerType.FULLMEKTIG,
                    MottakerType.VERGE,
                )

            // Act & Assert
            forventAvvist {
                BrevmottakerRegistreringValidering.validerMottakerkombinasjon(mottakertyper, tillatDødsbo = true)
            }
        }

        @Test
        fun `skal godta tom mottakerliste`() {
            // Arrange
            val mottakertyper = emptyList<MottakerType>()

            // Act & Assert
            assertThatCode {
                BrevmottakerRegistreringValidering.validerMottakerkombinasjon(mottakertyper, tillatDødsbo = false)
            }.doesNotThrowAnyException()
        }
    }

    @Nested
    inner class ValiderFagsakMottakere {
        @Test
        fun `skal godta alle gyldige enkeltmottakere unntatt dødsbo`() {
            // Arrange
            val mottakertyper = MottakerType.entries.filterNot { it == MottakerType.DØDSBO }

            // Act & Assert
            mottakertyper.forEach { mottakertype ->
                assertThatCode {
                    BrevmottakerRegistreringValidering.validerFagsakMottakere(listOf(lagGyldigMottaker(mottakertype)))
                }.doesNotThrowAnyException()
            }
        }

        @Test
        fun `skal godta bare utenlandsk bruker med fullmektig eller verge i begge rekkefølger`() {
            // Arrange
            val tillatteTyper =
                listOf(
                    listOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.FULLMEKTIG),
                    listOf(MottakerType.FULLMEKTIG, MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE),
                    listOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.VERGE),
                    listOf(MottakerType.VERGE, MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE),
                )

            // Act & Assert
            tillatteTyper.forEach { mottakertyper ->
                assertThatCode {
                    BrevmottakerRegistreringValidering.validerFagsakMottakere(mottakertyper.map(::lagGyldigMottaker))
                }.doesNotThrowAnyException()
            }
        }

        @Test
        fun `skal avvise par utenom utenlandsk bruker med fullmektig eller verge`() {
            // Arrange
            val tillattePar =
                setOf(
                    setOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.FULLMEKTIG),
                    setOf(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE, MottakerType.VERGE),
                )
            val allePar = MottakerType.entries.flatMap { første -> MottakerType.entries.map { andre -> listOf(første, andre) } }

            // Act & Assert
            allePar.filterNot { it.toSet() in tillattePar && it.distinct().size == 2 }.forEach { mottakertyper ->
                forventAvvist {
                    BrevmottakerRegistreringValidering.validerFagsakMottakere(mottakertyper.map(::lagGyldigMottaker))
                }
            }
        }

        @Test
        fun `skal avvise dødsbo og tre unike mottakertyper`() {
            // Arrange
            val dødsbo = listOf(lagMottaker(type = MottakerType.DØDSBO))
            val treMottakere =
                listOf(
                    MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE,
                    MottakerType.FULLMEKTIG,
                    MottakerType.VERGE,
                ).map(::lagGyldigMottaker)

            // Act & Assert
            val feil = forventAvvist { BrevmottakerRegistreringValidering.validerFagsakMottakere(dødsbo) }
            assertThat(feil.message).isEqualTo("Dødsbo kan ikke registreres som brevmottaker på fagsak.")
            forventAvvist { BrevmottakerRegistreringValidering.validerFagsakMottakere(treMottakere) }
        }

        @Test
        fun `skal avvise mottaker med navn som bare består av blanktegn`() {
            // Arrange
            val brevmottaker = lagMottaker(navn = " ")

            // Act & Assert
            forventAvvist { BrevmottakerRegistreringValidering.validerFagsakMottakere(listOf(brevmottaker)) }
        }

        @Test
        fun `skal godta tom mottakerliste`() {
            // Arrange
            val brevmottakere = emptyList<ManuellBrevmottaker>()

            // Act & Assert
            assertThatCode { BrevmottakerRegistreringValidering.validerFagsakMottakere(brevmottakere) }.doesNotThrowAnyException()
        }
    }

    private fun lagMottaker(
        type: MottakerType = MottakerType.FULLMEKTIG,
        navn: String = "Test Testesen",
        adresselinje1: String = "En adresse her",
        adresselinje2: String? = null,
        postnummer: String = "0661",
        poststed: String = "Oslo",
        landkode: String = "NO",
    ): ManuellBrevmottaker =
        ManuellBrevmottaker(
            lagBrevmottakerDb(
                behandlingId = 1,
                type = type,
                navn = navn,
                adresselinje1 = adresselinje1,
                adresselinje2 = adresselinje2,
                postnummer = postnummer,
                poststed = poststed,
                landkode = landkode,
            ),
        )

    private fun lagUtenlandskMottaker(
        type: MottakerType = MottakerType.FULLMEKTIG,
        navn: String = "Test Testesen",
        adresselinje1: String = "En adresse her",
        adresselinje2: String? = null,
        postnummer: String = "",
        poststed: String = "",
        landkode: String = "SE",
    ): ManuellBrevmottaker = lagMottaker(type, navn, adresselinje1, adresselinje2, postnummer, poststed, landkode)

    private fun lagGyldigMottaker(type: MottakerType): ManuellBrevmottaker =
        if (type == MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE) {
            lagUtenlandskMottaker(type = type)
        } else {
            lagMottaker(type = type)
        }

    private fun forventAvvist(handling: () -> Unit): FunksjonellFeil {
        // Act & Assert
        val feil = assertThrows<FunksjonellFeil> { handling() }
        assertThat(feil.message).isNotBlank()
        return feil
    }
}
