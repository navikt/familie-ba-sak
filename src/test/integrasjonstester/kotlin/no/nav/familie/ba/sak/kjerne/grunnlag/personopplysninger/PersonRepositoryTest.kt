package no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagFagsakUtenId
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingRepository
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRepository
import no.nav.familie.ba.sak.kjerne.personident.AktørIdRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class PersonRepositoryTest(
    @param:Autowired private val aktørIdRepository: AktørIdRepository,
    @param:Autowired private val fagsakRepository: FagsakRepository,
    @param:Autowired private val behandlingRepository: BehandlingRepository,
    @param:Autowired private val personopplysningGrunnlagRepository: PersonopplysningGrunnlagRepository,
    @param:Autowired private val personRepository: PersonRepository,
) : AbstractSpringIntegrationTest() {
    @Test
    fun `skal hente personer fra grunnlag`() {
        // Arrange
        val aktør = aktørIdRepository.save(randomAktør())
        val fagsak = fagsakRepository.save(lagFagsakUtenId(aktør = aktør))
        val behandling = behandlingRepository.save(lagBehandlingUtenId(fagsak = fagsak))

        val grunnlag =
            personopplysningGrunnlagRepository.save(
                lagTestPersonopplysningGrunnlag(
                    behandlingId = behandling.id,
                    søkerPersonIdent = aktør.aktivFødselsnummer(),
                    barnasIdenter = emptyList(),
                    søkerAktør = aktør,
                    barnAktør = emptyList(),
                ),
            )

        // Act
        val personer = personRepository.finnPersonerIAktiveGrunnlag(aktør)

        // Assert
        assertThat(personer).hasSize(1)
        assertThat(personer.single().personopplysningGrunnlag.id).isEqualTo(grunnlag.id)
    }

    @Test
    fun `skal returnere personer fra nyeste aktive grunnlag først`() {
        // Arrange
        val aktør = aktørIdRepository.save(randomAktør())
        val førsteFagsak = fagsakRepository.save(lagFagsakUtenId(aktør = aktør))
        val andreFagsak = fagsakRepository.save(lagFagsakUtenId(aktør = aktørIdRepository.save(randomAktør())))
        val førsteBehandling = behandlingRepository.save(lagBehandlingUtenId(fagsak = førsteFagsak))
        val andreBehandling = behandlingRepository.save(lagBehandlingUtenId(fagsak = andreFagsak))

        val førsteGrunnlag =
            personopplysningGrunnlagRepository.save(
                lagTestPersonopplysningGrunnlag(
                    behandlingId = førsteBehandling.id,
                    søkerPersonIdent = aktør.aktivFødselsnummer(),
                    barnasIdenter = emptyList(),
                    søkerAktør = aktør,
                    barnAktør = emptyList(),
                ),
            )
        val andreGrunnlag =
            personopplysningGrunnlagRepository.save(
                lagTestPersonopplysningGrunnlag(
                    behandlingId = andreBehandling.id,
                    søkerPersonIdent = aktør.aktivFødselsnummer(),
                    barnasIdenter = emptyList(),
                    søkerAktør = aktør,
                    barnAktør = emptyList(),
                ),
            )

        // Act
        val personer = personRepository.finnPersonerIAktiveGrunnlag(aktør)

        // Assert
        assertThat(personer.map { it.personopplysningGrunnlag.id }).containsExactly(andreGrunnlag.id, førsteGrunnlag.id)
    }
}
