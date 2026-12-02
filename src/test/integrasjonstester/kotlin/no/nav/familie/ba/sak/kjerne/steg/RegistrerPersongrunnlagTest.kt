package no.nav.familie.ba.sak.kjerne.steg

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.integrasjoner.pdl.PersonopplysningerService
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonopplysningGrunnlagRepository
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class RegistrerPersongrunnlagTest(
    @param:Autowired
    private val stegService: StegService,
    @param:Autowired
    private val fagsakService: FagsakService,
    @param:Autowired
    private val behandlingService: BehandlingService,
    @param:Autowired
    private val personopplysningGrunnlagRepository: PersonopplysningGrunnlagRepository,
    @param:Autowired
    private val mockPersonopplysningerService: PersonopplysningerService,
) : AbstractSpringIntegrationTest() {
    @Test
    @Tag("integration")
    fun `Legg til personer på behandling`() {
        // Arrange
        val morId = randomFnr()
        val barn1Id = randomFnr()
        val barn2Id = randomFnr()

        val fagsak = fagsakService.hentEllerOpprettFagsakForPersonIdent(morId)
        val behandling1 =
            behandlingService.lagreNyOgDeaktiverGammelBehandling(lagBehandlingUtenId(fagsak))

        // Act
        stegService.håndterPersongrunnlag(
            behandling = behandling1,
            registrerPersongrunnlagDTO =
                RegistrerPersongrunnlagDTO(
                    ident = morId,
                    barnasIdenter = listOf(barn1Id, barn2Id),
                ),
        )

        // Assert
        val grunnlag1 = personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandlingId = behandling1.id)

        Assertions.assertEquals(3, grunnlag1!!.personer.size)
        Assertions.assertTrue(grunnlag1.personer.any { it.aktør.aktivFødselsnummer() == morId })
        Assertions.assertTrue(grunnlag1.personer.any { it.aktør.aktivFødselsnummer() == barn1Id })
        Assertions.assertTrue(grunnlag1.personer.any { it.aktør.aktivFødselsnummer() == barn2Id })
        Assertions.assertEquals(
            1,
            grunnlag1.personer
                .first { it.type == PersonType.SØKER }
                .bostedsadresser.size,
        )

        Assertions.assertTrue(grunnlag1.personer.any { it.aktør.aktivFødselsnummer() == barn1Id })
    }

    @Test
    @Tag("integration")
    fun `Legg til barn på eksisterende behandling`() {
        // Arrange
        val morId = randomFnr()
        val barn1Id = randomFnr()
        val barn2Id = randomFnr()

        val fagsak = fagsakService.hentEllerOpprettFagsakForPersonIdent(morId)
        val behandling1 =
            behandlingService.lagreNyOgDeaktiverGammelBehandling(lagBehandlingUtenId(fagsak))

        // Act
        stegService.håndterPersongrunnlag(
            behandling = behandling1,
            registrerPersongrunnlagDTO =
                RegistrerPersongrunnlagDTO(
                    ident = morId,
                    barnasIdenter = listOf(barn1Id),
                ),
        )

        // Assert
        val grunnlag1 = personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandlingId = behandling1.id)

        Assertions.assertEquals(2, grunnlag1!!.personer.size)
        Assertions.assertTrue(grunnlag1.personer.any { it.aktør.aktivFødselsnummer() == morId })
        Assertions.assertTrue(grunnlag1.personer.any { it.aktør.aktivFødselsnummer() == barn1Id })

        // Act
        stegService.håndterPersongrunnlag(
            behandling = behandling1,
            registrerPersongrunnlagDTO =
                RegistrerPersongrunnlagDTO(
                    ident = morId,
                    barnasIdenter =
                        listOf(
                            barn1Id,
                            barn2Id,
                        ),
                ),
        )

        // Assert
        val grunnlag2 = personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandlingId = behandling1.id)

        Assertions.assertEquals(3, grunnlag2!!.personer.size)
        Assertions.assertTrue(grunnlag2.personer.any { it.aktør.aktivFødselsnummer() == morId })
        Assertions.assertTrue(grunnlag2.personer.any { it.aktør.aktivFødselsnummer() == barn1Id })
        Assertions.assertTrue(grunnlag2.personer.any { it.aktør.aktivFødselsnummer() == barn2Id })

        // Act
        // Skal ikke føre til flere personer på persongrunnlaget
        stegService.håndterPersongrunnlag(
            behandling = behandling1,
            registrerPersongrunnlagDTO =
                RegistrerPersongrunnlagDTO(
                    ident = morId,
                    barnasIdenter =
                        listOf(
                            barn1Id,
                            barn2Id,
                        ),
                ),
        )

        // Assert
        val grunnlag3 = personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandlingId = behandling1.id)

        Assertions.assertEquals(3, grunnlag3!!.personer.size)
        Assertions.assertTrue(grunnlag3.personer.any { it.aktør.aktivFødselsnummer() == morId })
        Assertions.assertTrue(grunnlag3.personer.any { it.aktør.aktivFødselsnummer() == barn1Id })
        Assertions.assertTrue(grunnlag3.personer.any { it.aktør.aktivFødselsnummer() == barn2Id })
    }
}
