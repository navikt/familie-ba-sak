package no.nav.familie.ba.sak.kjerne.vedtak.refusjonEøs

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagFagsakUtenId
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.ekstern.restDomene.RefusjonEøsDto
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRepository
import no.nav.familie.ba.sak.kjerne.personident.AktørIdRepository
import org.assertj.core.api.Assertions
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDate
import java.time.Month

class RefusjonEøsServiceIT(
    @param:Autowired val refusjonEøsService: RefusjonEøsService,
    @param:Autowired val aktørIdRepository: AktørIdRepository,
    @param:Autowired val fagsakRepository: FagsakRepository,
    @param:Autowired val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
) : AbstractSpringIntegrationTest() {
    @Test
    fun kanLagreEndreOgSlette() {
        // Arrange
        val fagsak =
            lagFagsakUtenId(aktør = randomAktør().also { aktørIdRepository.save(it) }).let { fagsakRepository.save(it) }
        val behandling =
            lagBehandlingUtenId(fagsak = fagsak).let { behandlingHentOgPersisterService.lagreEllerOppdater(it, false) }
        val refusjonEøs =
            RefusjonEøsDto(
                id = 0,
                fom = LocalDate.of(2020, Month.JANUARY, 1),
                tom = LocalDate.of(2021, Month.MAY, 31),
                refusjonsbeløp = 1234,
                land = "SE",
                refusjonAvklart = true,
            )

        // Act
        val id = refusjonEøsService.leggTilRefusjonEøsPeriode(refusjonEøs = refusjonEøs, behandlingId = behandling.id)

        // Assert
        refusjonEøsService
            .hentRefusjonEøsPerioder(behandlingId = behandling.id)
            .also { Assertions.assertThat(it[0].id).isEqualTo(id) }
            .also { Assertions.assertThat(it[0].fom).isEqualTo("2020-01-01") }
            .also { Assertions.assertThat(it[0].tom).isEqualTo("2021-05-31") }

        // Act
        refusjonEøsService.oppdaterRefusjonEøsPeriode(
            refusjonEøsDto =
                RefusjonEøsDto(
                    id = id,
                    fom = LocalDate.of(2020, Month.JANUARY, 1),
                    tom = LocalDate.of(2020, Month.MAY, 31),
                    refusjonsbeløp = 1,
                    land = "NL",
                    refusjonAvklart = false,
                ),
            id = id,
            behandlingId = behandling.id,
        )

        // Assert
        refusjonEøsService
            .hentRefusjonEøsPerioder(behandlingId = behandling.id)
            .also { Assertions.assertThat(it[0].id).isEqualTo(id) }
            .also { Assertions.assertThat(it[0].tom).isEqualTo("2020-05-31") }
            .also { Assertions.assertThat(it[0].refusjonsbeløp).isEqualTo(1) }
            .also { Assertions.assertThat(it[0].land).isEqualTo("NL") }
            .also { Assertions.assertThat(it[0].refusjonAvklart).isEqualTo(false) }

        // Arrange
        val refusjonEøs2 =
            RefusjonEøsDto(
                id = 0,
                fom = LocalDate.of(2019, Month.DECEMBER, 1),
                tom = LocalDate.of(2019, Month.DECEMBER, 31),
                refusjonsbeløp = 100,
                land = "DK",
                refusjonAvklart = false,
            )

        // Act
        val id2 = refusjonEøsService.leggTilRefusjonEøsPeriode(refusjonEøs = refusjonEøs2, behandlingId = behandling.id)

        // Assert
        refusjonEøsService
            .hentRefusjonEøsPerioder(behandlingId = behandling.id)
            .also { Assertions.assertThat(it.size).isEqualTo(2) }
            .also { Assertions.assertThat(it[0].id).isEqualTo(id2) }

        // Act
        refusjonEøsService.fjernRefusjonEøsPeriode(id = id, behandlingId = behandling.id)

        // Assert
        refusjonEøsService
            .hentRefusjonEøsPerioder(behandlingId = behandling.id)
            .also { Assertions.assertThat(it.size).isEqualTo(1) }
            .also { Assertions.assertThat(it[0].id).isEqualTo(id2) }
    }
}
