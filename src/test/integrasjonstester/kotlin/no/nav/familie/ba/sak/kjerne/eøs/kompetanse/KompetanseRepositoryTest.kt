package no.nav.familie.ba.sak.kjerne.eøs.kompetanse

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagKompetanse
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingRepository
import no.nav.familie.ba.sak.kjerne.eøs.kompetanse.domene.KompetanseAktivitet
import no.nav.familie.ba.sak.kjerne.fagsak.Fagsak
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRepository
import no.nav.familie.ba.sak.kjerne.personident.AktørIdRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.YearMonth

class KompetanseRepositoryTest(
    @param:Autowired private val aktørIdRepository: AktørIdRepository,
    @param:Autowired private val fagsakRepository: FagsakRepository,
    @param:Autowired private val behandlingRepository: BehandlingRepository,
    @param:Autowired private val kompetanseRepository: KompetanseRepository,
) : AbstractSpringIntegrationTest() {
    @Test
    fun `Skal lagre flere kompetanser med gjenbruk av flere aktører`() {
        // Arrange
        val søker = aktørIdRepository.save(randomAktør())
        val barn1 = aktørIdRepository.save(randomAktør())
        val barn2 = aktørIdRepository.save(randomAktør())

        val fagsak = fagsakRepository.save(Fagsak(aktør = søker))
        val behandling = behandlingRepository.save(lagBehandlingUtenId(fagsak))

        // Act
        val kompetanse =
            kompetanseRepository.save(
                lagKompetanse(
                    barnAktører = setOf(barn1, barn2),
                ).also { it.behandlingId = behandling.id },
            )

        val kompetanse2 =
            kompetanseRepository.save(
                lagKompetanse(
                    barnAktører = setOf(barn1, barn2),
                ).also { it.behandlingId = behandling.id },
            )

        // Assert
        assertEquals(kompetanse.barnAktører, kompetanse2.barnAktører)
    }

    @Test
    fun `Skal lagre skjema-feltene`() {
        // Arrange
        val søker = aktørIdRepository.save(randomAktør())
        val barn1 = aktørIdRepository.save(randomAktør())

        val fagsak = fagsakRepository.save(Fagsak(aktør = søker))
        val behandling = behandlingRepository.save(lagBehandlingUtenId(fagsak))

        val kompetanse =
            kompetanseRepository.save(
                lagKompetanse(
                    behandlingId = behandling.id,
                    barnAktører = setOf(barn1),
                    fom = YearMonth.of(2020, 1),
                    tom = YearMonth.of(2021, 12),
                    søkersAktivitet = KompetanseAktivitet.ARBEIDER,
                    annenForeldersAktivitet = KompetanseAktivitet.MOTTAR_PENSJON,
                    annenForeldersAktivitetsland = "pl",
                    barnetsBostedsland = "sl",
                ),
            )

        // Act
        val hentedeKompetanser = kompetanseRepository.finnFraBehandlingId(behandlingId = behandling.id)

        // Assert
        assertEquals(1, hentedeKompetanser.size)
        assertEquals(kompetanse, hentedeKompetanser.first())
    }
}
