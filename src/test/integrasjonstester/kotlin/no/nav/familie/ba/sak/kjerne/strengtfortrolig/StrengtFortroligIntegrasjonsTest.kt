package no.nav.familie.ba.sak.kjerne.strengtfortrolig

import no.nav.familie.ba.sak.WebSpringAuthTestRunner
import no.nav.familie.ba.sak.datagenerator.lagAndelTilkjentYtelse
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagFagsakUtenId
import no.nav.familie.ba.sak.datagenerator.lagInitiellTilkjentYtelse
import no.nav.familie.ba.sak.datagenerator.lagPerson
import no.nav.familie.ba.sak.datagenerator.lagPersonTilgangAvvistGrunnetStrengtFortrolig
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingRepository
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingStatus
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat
import no.nav.familie.ba.sak.kjerne.beregning.domene.AndelTilkjentYtelseRepository
import no.nav.familie.ba.sak.kjerne.beregning.domene.TilkjentYtelseRepository
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRepository
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Person
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonopplysningGrunnlag
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonopplysningGrunnlagRepository
import no.nav.familie.ba.sak.kjerne.personident.AktørIdRepository
import no.nav.familie.ba.sak.mock.FakeTilgangsmaskinTilgangskontrollKlient
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.test.context.ActiveProfiles
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.toEntity
import java.time.YearMonth

@ActiveProfiles(
    "postgres",
    "integrasjonstest",
    "testcontainers",
    "mock-pdl",
    "mock-pdl-klient",
    "mock-ident-klient",
    "mock-infotrygd-barnetrygd",
    "fake-tilbakekreving-klient",
    "mock-brev-klient",
    "fake-økonomi-klient",
    "mock-task-repository",
    "mock-task-service",
    "mock-unleash",
)
class StrengtFortroligIntegrasjonsTest(
    @param:Autowired private val aktørIdRepository: AktørIdRepository,
    @param:Autowired private val fagsakRepository: FagsakRepository,
    @param:Autowired private val behandlingRepository: BehandlingRepository,
    @param:Autowired private val personopplysningGrunnlagRepository: PersonopplysningGrunnlagRepository,
    @param:Autowired private val tilkjentYtelseRepository: TilkjentYtelseRepository,
    @param:Autowired private val andelTilkjentYtelseRepository: AndelTilkjentYtelseRepository,
    @param:Autowired private val fakeTilgangsmaskinTilgangskontrollKlient: FakeTilgangsmaskinTilgangskontrollKlient,
) : WebSpringAuthTestRunner() {
    @AfterEach
    fun tearDown() {
        fakeTilgangsmaskinTilgangskontrollKlient.reset()
    }

    @Test
    fun `skal anonymisere skjermet barn uten løpende andeler i utbetalingsperiodene`() {
        // Arrange
        val (behandling, barn) = lagreBehandlingMedAndelForBarn(tom = YearMonth.of(2020, 12))
        avvisTilgangTil(barn)

        // Act
        val response = hentUtbetalingsperioder(behandlingId = behandling.id)

        // Assert
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        assertThat(response.body).contains("\"personIdent\":\"SKJERMET BARN 1\"")
        assertThat(response.body).doesNotContain(barn.aktør.aktivFødselsnummer(), barn.navn)
    }

    @Test
    fun `skal ikke anonymisere barnet i utbetalingsperiodene når saksbehandler har tilgang til barnet`() {
        // Arrange
        val (behandling, barn) = lagreBehandlingMedAndelForBarn(tom = YearMonth.of(2020, 12))

        // Act
        val response = hentUtbetalingsperioder(behandlingId = behandling.id)

        // Assert
        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        assertThat(response.body).contains("\"personIdent\":\"${barn.aktør.aktivFødselsnummer()}\"", barn.navn)
    }

    @Test
    fun `skal avvise henting av utbetalingsperioder når skjermet barn har løpende andeler`() {
        // Arrange
        val (behandling, barn) = lagreBehandlingMedAndelForBarn(tom = YearMonth.now().plusYears(1))
        avvisTilgangTil(barn)

        // Act & Assert
        val feil = assertThrows<HttpClientErrorException> { hentUtbetalingsperioder(behandlingId = behandling.id) }

        assertThat(feil.statusCode).isEqualTo(HttpStatus.FORBIDDEN)
    }

    private fun hentUtbetalingsperioder(behandlingId: Long): ResponseEntity<String> =
        restClient
            .get()
            .uri(hentUrl("/api/behandlinger/$behandlingId/utbetalingsperioder"))
            .headers { it.addAll(hentHeaders()) }
            .retrieve()
            .toEntity<String>()

    private fun avvisTilgangTil(barn: Person) {
        fakeTilgangsmaskinTilgangskontrollKlient.leggTilTilganger(
            personIdentTilHarTilgang = listOf(lagPersonTilgangAvvistGrunnetStrengtFortrolig(barn.aktør.aktivFødselsnummer())),
            godkjennDefault = true,
        )
    }

    private fun lagreBehandlingMedAndelForBarn(tom: YearMonth): Pair<Behandling, Person> {
        val søkerAktør = aktørIdRepository.save(randomAktør())
        val barnAktør = aktørIdRepository.save(randomAktør())
        val fagsak = fagsakRepository.save(lagFagsakUtenId(aktør = søkerAktør))
        val behandling =
            behandlingRepository.save(
                lagBehandlingUtenId(fagsak = fagsak, status = BehandlingStatus.AVSLUTTET, resultat = Behandlingsresultat.INNVILGET),
            )

        val personopplysningGrunnlag = PersonopplysningGrunnlag(behandlingId = behandling.id)
        val søker = lagPerson(type = PersonType.SØKER, personopplysningGrunnlag = personopplysningGrunnlag, aktør = søkerAktør)
        val barn = lagPerson(type = PersonType.BARN, navn = "Barn Barnesen", personopplysningGrunnlag = personopplysningGrunnlag, aktør = barnAktør)
        personopplysningGrunnlag.personer.addAll(listOf(søker, barn))
        personopplysningGrunnlagRepository.save(personopplysningGrunnlag)

        val tilkjentYtelse = tilkjentYtelseRepository.save(lagInitiellTilkjentYtelse(behandling = behandling))
        andelTilkjentYtelseRepository.save(
            lagAndelTilkjentYtelse(
                fom = YearMonth.of(2020, 1),
                tom = tom,
                behandling = behandling,
                tilkjentYtelse = tilkjentYtelse,
                person = barn,
                aktør = barnAktør,
            ),
        )

        return behandling to barn
    }
}
