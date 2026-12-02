package no.nav.familie.ba.sak.config

import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import no.nav.familie.ba.sak.integrasjoner.samhandler.SamhandlerKlient
import no.nav.familie.kontrakter.felles.tss.SamhandlerAdresse
import no.nav.familie.kontrakter.felles.tss.SamhandlerInfo
import no.nav.familie.kontrakter.felles.tss.SøkSamhandlerInfo
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.context.annotation.Profile

@TestConfiguration
class SamhandlerTestConfig {
    @Bean
    @Profile("fake-økonomi-klient")
    @Primary
    fun mockSamhandlerKlient(): SamhandlerKlient {
        val mockSamhandlerKlient: SamhandlerKlient = mockk()

        clearSamhandlerKlient(mockSamhandlerKlient)

        return mockSamhandlerKlient
    }

    companion object {
        fun clearSamhandlerKlient(samhandlerKlient: SamhandlerKlient) {
            clearMocks(samhandlerKlient)
            every { samhandlerKlient.hentSamhandler(any()) } returns samhandlereInfoMock.first()
            every { samhandlerKlient.hentSamhandler("312962594") } returns samhandlereInfoMock.last()
            every { samhandlerKlient.søkSamhandlere(any(), any(), any(), any()) } returns
                SøkSamhandlerInfo(
                    false,
                    samhandlereInfoMock,
                )
        }
    }
}

val samhandlereInfoMock =
    listOf(
        SamhandlerInfo(
            "80000999999",
            "INSTUTISJON 1",
            listOf(
                SamhandlerAdresse(listOf("Instutisjonsnsveien 1"), "0110", "Oslo", "Arbeidsadresse"),
                SamhandlerAdresse(listOf("Postboks 123"), "0110", "Oslo", "Postadresse"),
            ),
            orgNummer = "312539756",
        ),
        SamhandlerInfo(
            "80000888888",
            "INSTUTISJON 2",
            listOf(SamhandlerAdresse(listOf("Instutisjonsnsveien 2"), "1892", "Degernes", "Arbeidsadresse")),
            orgNummer = "312962594",
        ),
    )
