package no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagBostedsadresse
import no.nav.familie.ba.sak.datagenerator.lagDeltBosted
import no.nav.familie.ba.sak.datagenerator.lagOppholdsadresse
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.lagVegadresse
import no.nav.familie.ba.sak.datagenerator.nyOrdinærBehandling
import no.nav.familie.ba.sak.datagenerator.randomBarnFødselsdato
import no.nav.familie.ba.sak.datagenerator.randomSøkerFødselsdato
import no.nav.familie.ba.sak.fake.FakePdlRestKlient
import no.nav.familie.ba.sak.fake.FakePersonopplysningerService
import no.nav.familie.ba.sak.fake.FakePersonopplysningerService.Companion.leggTilPersonInfo
import no.nav.familie.ba.sak.fake.FakePersonopplysningerService.Companion.leggTilRelasjonIPersonInfo
import no.nav.familie.ba.sak.integrasjoner.pdl.domene.DødsfallData
import no.nav.familie.ba.sak.integrasjoner.pdl.domene.PdlKontaktinformasjonForDødsbo
import no.nav.familie.ba.sak.integrasjoner.pdl.domene.PdlKontaktinformasjonForDødsboAdresse
import no.nav.familie.ba.sak.integrasjoner.pdl.domene.PersonInfo
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingService
import no.nav.familie.ba.sak.kjerne.behandling.NyBehandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingRepository
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRepository
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRequest
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.adresser.bostedsadresse.GrVegadresseBostedsadresse
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.adresser.oppholdsadresse.GrVegadresseOppholdsadresse
import no.nav.familie.ba.sak.kjerne.personident.PersonidentService
import no.nav.familie.ba.sak.kjerne.verdikjedetester.scenario.defaultBostedsadresseHistorikk
import no.nav.familie.kontrakter.felles.personopplysning.Bostedsadresse
import no.nav.familie.kontrakter.felles.personopplysning.FORELDERBARNRELASJONROLLE
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE
import no.nav.familie.kontrakter.felles.personopplysning.Opphold
import no.nav.familie.kontrakter.felles.personopplysning.Statsborgerskap
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDate

class PersongrunnlagIntegrationTest(
    @param:Autowired private val persongrunnlagService: PersongrunnlagService,
    @param:Autowired private val personidentService: PersonidentService,
    @param:Autowired private val fagsakService: FagsakService,
    @param:Autowired private val fagsakRepository: FagsakRepository,
    @param:Autowired private val behandlingService: BehandlingService,
    @param:Autowired private val behandlingRepository: BehandlingRepository,
    @param:Autowired private val personopplysningGrunnlagRepository: PersonopplysningGrunnlagRepository,
    @param:Autowired private val personRepository: PersonRepository,
    @param:Autowired private val fakePersonopplysningerService: FakePersonopplysningerService,
) : AbstractSpringIntegrationTest() {
    @Test
    fun `Skal lagre dødsfall på person når person er død`() {
        val dødsdato = "2020-04-04"
        val adresselinje1 = "Gatenavn 1"
        val poststedsnavn = "Oslo"
        val postnummer = "1234"

        val søker1Fnr =
            leggTilPersonInfo(
                randomSøkerFødselsdato(),
                PersonInfo(
                    fødselsdato = LocalDate.of(1990, 1, 1),
                    dødsfall = DødsfallData(erDød = true, dødsdato = dødsdato),
                    kontaktinformasjonForDoedsbo =
                        PdlKontaktinformasjonForDødsbo(
                            adresse =
                                PdlKontaktinformasjonForDødsboAdresse(
                                    adresselinje1 = adresselinje1,
                                    poststedsnavn = poststedsnavn,
                                    postnummer = postnummer,
                                ),
                        ),
                ),
            )

        val barn1Fnr =
            leggTilPersonInfo(
                randomBarnFødselsdato(),
                PersonInfo(fødselsdato = LocalDate.of(2009, 1, 1)),
            )

        val søkerAktør = personidentService.hentOgLagreAktør(søker1Fnr, true)
        val barn1Aktør = personidentService.hentOgLagreAktør(barn1Fnr, true)

        val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
        val behandling =
            behandlingService.opprettBehandling(
                nyOrdinærBehandling(
                    fagsakId = fagsak.data!!.id,
                ),
            )

        val personopplysningGrunnlag =
            persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                aktør = søkerAktør,
                barnFraInneværendeBehandling = listOf(barn1Aktør),
                behandling = behandling,
                målform = Målform.NB,
            )

        Assertions.assertTrue(personopplysningGrunnlag.søker.erDød())
        assertEquals(LocalDate.parse(dødsdato), personopplysningGrunnlag.søker.dødsfall?.dødsfallDato)
        assertEquals(adresselinje1, personopplysningGrunnlag.søker.dødsfall?.dødsfallAdresse)
        assertEquals(postnummer, personopplysningGrunnlag.søker.dødsfall?.dødsfallPostnummer)
        assertEquals(poststedsnavn, personopplysningGrunnlag.søker.dødsfall?.dødsfallPoststed)

        Assertions.assertFalse(personopplysningGrunnlag.barna.single().erDød())
        assertEquals(null, personopplysningGrunnlag.barna.single().dødsfall)
    }

    @Test
    fun `Skal hente arbeidsforhold for mor når hun er EØS-borger og det er en automatisk behandling`() {
        val fødselsnrMor =
            leggTilPersonInfo(
                randomSøkerFødselsdato(),
                PersonInfo(
                    fødselsdato = LocalDate.of(1990, 1, 1),
                    statsborgerskap =
                        listOf(
                            Statsborgerskap(
                                land = "POL",
                                gyldigFraOgMed = null,
                                gyldigTilOgMed = null,
                                bekreftelsesdato = null,
                            ),
                        ),
                ),
            )
        val morAktør = personidentService.hentOgLagreAktør(fødselsnrMor, true)

        val barn1Fnr =
            leggTilPersonInfo(
                randomBarnFødselsdato(),
                PersonInfo(fødselsdato = LocalDate.of(2009, 1, 1)),
            )

        leggTilRelasjonIPersonInfo(fødselsnrMor, barn1Fnr, FORELDERBARNRELASJONROLLE.BARN)

        val barn1Aktør = personidentService.hentOgLagreAktør(barn1Fnr, true)

        val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = morAktør.aktivFødselsnummer()))
        val behandling =
            behandlingService.opprettBehandling(
                NyBehandling(
                    skalBehandlesAutomatisk = true,
                    behandlingÅrsak = BehandlingÅrsak.FØDSELSHENDELSE,
                    behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
                    // alltid NASJONAL for fødselshendelse
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    fagsakId = fagsak.data!!.id,
                ),
            )

        val personopplysningGrunnlag =
            persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                aktør = morAktør,
                barnFraInneværendeBehandling = listOf(barn1Aktør),
                behandling = behandling,
                målform = Målform.NB,
            )

        val søker = personopplysningGrunnlag.personer.single { it.type == PersonType.SØKER }

        assertThat(søker.arbeidsforhold).isNotEmpty()
    }

    @Test
    fun `Skal ikke hente arbeidsforhold for mor når det er en automatisk behandling, men hun er norsk statsborger`() {
        val fødselsnrMor =
            leggTilPersonInfo(
                randomSøkerFødselsdato(),
                PersonInfo(
                    fødselsdato = LocalDate.of(1990, 1, 1),
                    statsborgerskap =
                        listOf(
                            Statsborgerskap(
                                land = "NOR",
                                gyldigFraOgMed = null,
                                gyldigTilOgMed = null,
                                bekreftelsesdato = null,
                            ),
                        ),
                ),
            )
        val morAktør = personidentService.hentOgLagreAktør(fødselsnrMor, true)

        val fødselsnrBarn =
            leggTilPersonInfo(
                randomBarnFødselsdato(),
                PersonInfo(fødselsdato = LocalDate.of(2009, 1, 1)),
            )
        val barn1Aktør = personidentService.hentOgLagreAktør(fødselsnrBarn, true)

        val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = morAktør.aktivFødselsnummer()))
        val behandling =
            behandlingService.opprettBehandling(
                NyBehandling(
                    skalBehandlesAutomatisk = true,
                    behandlingÅrsak = BehandlingÅrsak.FØDSELSHENDELSE,
                    behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    fagsakId = fagsak.data!!.id,
                ),
            )

        val personopplysningGrunnlag =
            persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                aktør = morAktør,
                barnFraInneværendeBehandling = listOf(barn1Aktør),
                behandling = behandling,
                målform = Målform.NB,
            )

        val søker = personopplysningGrunnlag.personer.single { it.type == PersonType.SØKER }

        assertThat(søker.arbeidsforhold).isEmpty()
    }

    @Test
    fun `Skal filtrere ut bostedsadresse uten verdier når de mappes inn`() {
        val fødselsdatoSøker = LocalDate.of(1990, 1, 1)
        val søkerFnr =
            leggTilPersonInfo(
                fødselsdatoSøker,
                PersonInfo(
                    fødselsdato = fødselsdatoSøker,
                    bostedsadresser = listOf(Bostedsadresse()) + defaultBostedsadresseHistorikk(fødselsdatoSøker),
                ),
            )
        val søkerAktør = personidentService.hentOgLagreAktør(søkerFnr, true)

        val fødselsdatoBarn = LocalDate.of(2009, 1, 1)
        val barnFnr =
            leggTilPersonInfo(
                fødselsdatoBarn,
                PersonInfo(
                    fødselsdato = fødselsdatoBarn,
                    bostedsadresser = listOf(Bostedsadresse()) + defaultBostedsadresseHistorikk(fødselsdatoBarn),
                ),
            )
        val barn1Aktør = personidentService.hentOgLagreAktør(barnFnr, true)

        val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
        val behandling =
            behandlingService.opprettBehandling(
                nyOrdinærBehandling(
                    fagsakId = fagsak.data!!.id,
                ),
            )

        val personopplysningGrunnlag =
            persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                søkerAktør,
                listOf(barn1Aktør),
                behandling,
                Målform.NB,
            )

        personopplysningGrunnlag.personer.forEach {
            assertEquals(defaultBostedsadresseHistorikk(it.fødselsdato).size, it.bostedsadresser.size)
        }
    }

    @Nested
    inner class OppdaterAdresserPåPersonerTest {
        @Test
        fun `Skal oppdatere adresser på personer med det nyeste fra PDL`() {
            // Arrange
            val søkerfødselsdato = randomSøkerFødselsdato()
            val fødselsnrMor =
                leggTilPersonInfo(
                    søkerfødselsdato,
                    PersonInfo(
                        fødselsdato = LocalDate.of(1990, 1, 1),
                        bostedsadresser = emptyList(),
                    ),
                )
            val morAktør = personidentService.hentOgLagreAktør(fødselsnrMor, true)

            val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = morAktør.aktivFødselsnummer()))
            val behandling =
                behandlingService.opprettBehandling(
                    NyBehandling(
                        skalBehandlesAutomatisk = true,
                        behandlingÅrsak = BehandlingÅrsak.FØDSELSHENDELSE,
                        behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
                        kategori = BehandlingKategori.NASJONAL,
                        underkategori = BehandlingUnderkategori.ORDINÆR,
                        fagsakId = fagsak.data!!.id,
                    ),
                )

            val personopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = morAktør,
                    barnFraInneværendeBehandling = emptyList(),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            val søker = personopplysningGrunnlag.personer.single { it.type == PersonType.SØKER }
            assertThat(søker.bostedsadresser).isEmpty()
            assertThat(søker.oppholdsadresser).isEmpty()

            FakePdlRestKlient.leggTilBostedsadresseIPDL(
                personIdenter =
                    listOf(
                        fødselsnrMor,
                    ),
                lagBostedsadresse(
                    vegadresse = lagVegadresse(kommunenummer = "9601"),
                ),
            )
            FakePdlRestKlient.leggTilOppholdsadresseIPDL(
                personIdenter =
                    listOf(
                        fødselsnrMor,
                    ),
                lagOppholdsadresse(
                    vegadresse = lagVegadresse(kommunenummer = "9601"),
                ),
            )

            // Act
            persongrunnlagService.oppdaterAdresserPåPersoner(personopplysningGrunnlag)

            // Assert
            val søkerOppdatert = personopplysningGrunnlag.personer.single { it.type == PersonType.SØKER }

            val bostedsadresseForSøker = søkerOppdatert.bostedsadresser.single() as GrVegadresseBostedsadresse
            val oppholdsadresseForSøker = søkerOppdatert.oppholdsadresser.single() as GrVegadresseOppholdsadresse

            assertThat(bostedsadresseForSøker.kommunenummer).isEqualTo("9601")
            assertThat(oppholdsadresseForSøker.kommunenummer).isEqualTo("9601")
        }
    }

    @Test
    fun `Skal oppdatere adresser på søker med det nyeste fra PDL og filtrere bort adresser som opphørte mer enn 12 måneder før eldste barns fødselsdato`() {
        // Arrange
        val søkerfødselsdato = randomSøkerFødselsdato()
        val fødselsnrMor =
            leggTilPersonInfo(
                søkerfødselsdato,
                PersonInfo(
                    fødselsdato = LocalDate.of(1990, 1, 1),
                    bostedsadresser = emptyList(),
                ),
            )
        val morAktør = personidentService.hentOgLagreAktør(fødselsnrMor, true)

        val barnFødselsdato = LocalDate.of(2018, 1, 2)
        val fødselsnrBarn =
            leggTilPersonInfo(
                barnFødselsdato,
                PersonInfo(
                    fødselsdato = barnFødselsdato,
                    bostedsadresser = emptyList(),
                ),
            )

        val barnAktør = personidentService.hentOgLagreAktør(fødselsnrBarn, true)

        val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = morAktør.aktivFødselsnummer()))
        val behandling =
            behandlingService.opprettBehandling(
                NyBehandling(
                    skalBehandlesAutomatisk = true,
                    behandlingÅrsak = BehandlingÅrsak.FØDSELSHENDELSE,
                    behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    fagsakId = fagsak.data!!.id,
                    barnasIdenter = listOf(barnAktør.aktivFødselsnummer()),
                ),
            )

        val personopplysningGrunnlag =
            persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                aktør = morAktør,
                barnFraInneværendeBehandling = listOf(barnAktør),
                behandling = behandling,
                målform = Målform.NB,
            )

        val søker = personopplysningGrunnlag.personer.single { it.type == PersonType.SØKER }
        assertThat(søker.bostedsadresser).isEmpty()
        assertThat(søker.oppholdsadresser).isEmpty()
        assertThat(søker.deltBosted).isEmpty()

        FakePdlRestKlient.leggTilBostedsadresseIPDL(
            personIdenter =
                listOf(
                    fødselsnrMor,
                    fødselsnrBarn,
                ),
            lagBostedsadresse(
                gyldigFraOgMed = LocalDate.of(2018, 1, 1),
                gyldigTilOgMed = null,
                vegadresse = lagVegadresse(kommunenummer = "9601"),
            ),
        )

        FakePdlRestKlient.leggTilBostedsadresseIPDL(
            personIdenter =
                listOf(
                    fødselsnrMor,
                ),
            lagBostedsadresse(
                gyldigTilOgMed = LocalDate.of(2017, 1, 1),
                gyldigFraOgMed = LocalDate.of(2016, 1, 1),
                vegadresse = lagVegadresse(kommunenummer = "9601"),
            ),
        )

        FakePdlRestKlient.leggTilOppholdsadresseIPDL(
            personIdenter =
                listOf(
                    fødselsnrMor,
                    fødselsnrBarn,
                ),
            lagOppholdsadresse(
                gyldigTilOgMed = LocalDate.of(2020, 1, 1),
                gyldigFraOgMed = LocalDate.of(2018, 1, 1),
                vegadresse = lagVegadresse(kommunenummer = "9601"),
            ),
        )

        FakePdlRestKlient.leggTilOppholdsadresseIPDL(
            personIdenter =
                listOf(
                    fødselsnrMor,
                ),
            lagOppholdsadresse(
                gyldigTilOgMed = LocalDate.of(2017, 1, 1),
                gyldigFraOgMed = LocalDate.of(2016, 1, 1),
                vegadresse = lagVegadresse(kommunenummer = "9601"),
            ),
        )

        FakePdlRestKlient.leggTilDeltBostedIPDL(
            personIdenter =
                listOf(
                    fødselsnrMor,
                    fødselsnrBarn,
                ),
            lagDeltBosted(
                sluttdatoForKontrakt = LocalDate.of(2020, 1, 1),
                startdatoForKontrakt = LocalDate.of(2018, 1, 1),
                vegadresse = lagVegadresse(kommunenummer = "9601"),
            ),
        )

        FakePdlRestKlient.leggTilDeltBostedIPDL(
            personIdenter =
                listOf(
                    fødselsnrMor,
                ),
            lagDeltBosted(
                sluttdatoForKontrakt = LocalDate.of(2018, 1, 1),
                startdatoForKontrakt = LocalDate.of(2016, 1, 1),
                vegadresse = lagVegadresse(kommunenummer = "9601"),
            ),
        )
        // Act
        persongrunnlagService.oppdaterAdresserPåPersoner(personopplysningGrunnlag)

        // Assert
        val søkerOppdatert = personopplysningGrunnlag.personer.single { it.type == PersonType.SØKER }
        val barnOppdatert = personopplysningGrunnlag.personer.single { it.type == PersonType.BARN }

        val bostedsadresseForSøker = søkerOppdatert.bostedsadresser
        val oppholdsadresseForSøker = søkerOppdatert.oppholdsadresser
        val deltBostedForSøker = søkerOppdatert.deltBosted

        val bostedsadresseForBarn = barnOppdatert.bostedsadresser
        val oppholdsadresseForBarn = barnOppdatert.oppholdsadresser
        val deltBostedForBarn = barnOppdatert.deltBosted

        assertThat(bostedsadresseForSøker).hasSize(1)
        assertThat(oppholdsadresseForSøker).hasSize(1)
        assertThat(deltBostedForSøker).isEmpty()

        assertThat(bostedsadresseForBarn).hasSize(1)
        assertThat(oppholdsadresseForBarn).hasSize(1)
        assertThat(deltBostedForBarn).hasSize(1)
    }

    @Nested
    inner class HentOgLagreSøkerOgBarnINyttGrunnlag {
        @Test
        fun `Skal returnere aktivt personopplysninggrunnlag når nytt personopplysninggrunnlag er uendret`() {
            // Arrange
            val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
            val søkerAktør = personidentService.hentOgLagreAktør(søkerFnr, true)
            val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
            val barnAktør = personidentService.hentOgLagreAktør(barnFnr, true)

            val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
            val behandling =
                behandlingService.opprettBehandling(
                    nyOrdinærBehandling(
                        fagsakId = fagsak.data!!.id,
                    ),
                )

            val forrigePersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            // Act
            val nyttPersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            // Assert
            assertThat(nyttPersonopplysningGrunnlag).isEqualTo(forrigePersonopplysningGrunnlag)
            assertThat(nyttPersonopplysningGrunnlag.id).isEqualTo(forrigePersonopplysningGrunnlag.id)
            assertThat(personopplysningGrunnlagRepository.findById(forrigePersonopplysningGrunnlag.id)).isPresent()
        }

        @Test
        fun `Skal returnere aktivt personopplysninggrunnlag når opphold uten datoer er uendret`() {
            // Arrange
            val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
            val søkerAktør = personidentService.hentOgLagreAktør(søkerFnr, true)
            val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
            val barnAktør = personidentService.hentOgLagreAktør(barnFnr, true)

            fakePersonopplysningerService.hentPersoninfoEnkel(søkerAktør).also {
                leggTilPersonInfo(
                    fødselsdato = it.fødselsdato,
                    egendefinertMock = it.copy(opphold = listOf(Opphold(type = OPPHOLDSTILLATELSE.OPPLYSNING_MANGLER, oppholdFra = null, oppholdTil = null))),
                    personIdent = søkerFnr,
                )
            }

            val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
            val behandling =
                behandlingService.opprettBehandling(
                    nyOrdinærBehandling(
                        fagsakId = fagsak.data!!.id,
                    ),
                )

            val forrigePersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            // Act
            val nyttPersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            // Assert
            assertThat(forrigePersonopplysningGrunnlag.søker.opphold).hasSize(1)
            assertThat(nyttPersonopplysningGrunnlag.id).isEqualTo(forrigePersonopplysningGrunnlag.id)
        }

        @Test
        fun `Skal lagre og returnere nytt personopplysninggrunnlag når barn legges til`() {
            // Arrange
            val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
            val søkerAktør = personidentService.hentOgLagreAktør(søkerFnr, true)
            val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
            val barnAktør = personidentService.hentOgLagreAktør(barnFnr, true)

            val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
            val behandling =
                behandlingService.opprettBehandling(
                    nyOrdinærBehandling(
                        fagsakId = fagsak.data!!.id,
                    ),
                )

            val forrigePersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = emptyList(),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            val gammelPersonId = forrigePersonopplysningGrunnlag.personer.single().id

            // Act
            val nyttPersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            // Assert
            assertThat(nyttPersonopplysningGrunnlag.id).isNotEqualTo(forrigePersonopplysningGrunnlag.id)
            assertThat(nyttPersonopplysningGrunnlag.personer).extracting("aktør").containsExactlyInAnyOrder(søkerAktør, barnAktør)

            assertThat(personopplysningGrunnlagRepository.findById(forrigePersonopplysningGrunnlag.id)).isEmpty()
            assertThat(personRepository.findById(gammelPersonId)).isEmpty()
            assertThat(personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandling.id)?.id).isEqualTo(nyttPersonopplysningGrunnlag.id)
        }

        @Test
        fun `Skal lagre og returnere nytt personopplysninggrunnlag når barn fjernes`() {
            // Arrange
            val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
            val søkerAktør = personidentService.hentOgLagreAktør(søkerFnr, true)
            val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
            val barnAktør = personidentService.hentOgLagreAktør(barnFnr, true)

            val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
            val behandling =
                behandlingService.opprettBehandling(
                    nyOrdinærBehandling(
                        fagsakId = fagsak.data!!.id,
                    ),
                )

            val forrigePersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            val gammelPersonId = forrigePersonopplysningGrunnlag.personer.first().id

            // Act
            val nyttPersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = emptyList(),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            // Assert
            assertThat(nyttPersonopplysningGrunnlag.id).isNotEqualTo(forrigePersonopplysningGrunnlag.id)
            assertThat(nyttPersonopplysningGrunnlag.personer).extracting("aktør").containsExactly(søkerAktør)

            assertThat(personopplysningGrunnlagRepository.findById(forrigePersonopplysningGrunnlag.id)).isEmpty()
            assertThat(personRepository.findById(gammelPersonId)).isEmpty()
            assertThat(personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandling.id)?.id).isEqualTo(nyttPersonopplysningGrunnlag.id)
        }

        @Test
        fun `Skal lagre og returnere nytt personopplysninggrunnlag når person endres`() {
            // Arrange
            val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
            val søkerAktør = personidentService.hentOgLagreAktør(søkerFnr, true)
            val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
            val barnAktør = personidentService.hentOgLagreAktør(barnFnr, true)

            val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
            val behandling =
                behandlingService.opprettBehandling(
                    nyOrdinærBehandling(
                        fagsakId = fagsak.data!!.id,
                    ),
                )

            val forrigePersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            val gammelPersonId = forrigePersonopplysningGrunnlag.personer.first().id

            fakePersonopplysningerService.hentPersoninfoEnkel(søkerAktør).also {
                leggTilPersonInfo(
                    fødselsdato = it.fødselsdato,
                    egendefinertMock = it.copy(navn = "Søker sitt nye navn"),
                    personIdent = søkerFnr,
                )
            }

            // Act
            val nyttPersonopplysningGrunnlag =
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )

            // Assert
            assertThat(nyttPersonopplysningGrunnlag.id).isNotEqualTo(forrigePersonopplysningGrunnlag.id)
            assertThat(nyttPersonopplysningGrunnlag.personer).extracting("aktør").containsExactlyInAnyOrder(søkerAktør, barnAktør)
            assertThat(nyttPersonopplysningGrunnlag.personer.first { it.aktør == søkerAktør }.navn).isEqualTo("Søker sitt nye navn")

            assertThat(personopplysningGrunnlagRepository.findById(forrigePersonopplysningGrunnlag.id)).isEmpty()
            assertThat(personRepository.findById(gammelPersonId)).isEmpty()
            assertThat(personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandling.id)?.id).isEqualTo(nyttPersonopplysningGrunnlag.id)
        }

        @Test
        fun `Skal rulle tilbake sletting av gammelt grunnlag når fastsettBehandlendeEnhet feiler etter at nytt grunnlag er lagret`() {
            // Arrange
            val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
            val søkerAktør = personidentService.hentOgLagreAktør(søkerFnr, true)
            val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
            val barnAktør = personidentService.hentOgLagreAktør(barnFnr, true)
            val nyttBarnFnr = leggTilPersonInfo(randomBarnFødselsdato())
            val nyttBarnAktør = personidentService.hentOgLagreAktør(nyttBarnFnr, true)

            val fagsak = fagsakService.hentEllerOpprettFagsak(FagsakRequest(personIdent = søkerAktør.aktivFødselsnummer()))
            val fagsakEntitet = fagsakRepository.finnFagsak(fagsak.data!!.id)!!

            val behandling =
                behandlingRepository.save(
                    lagBehandlingUtenId(
                        fagsak = fagsakEntitet,
                        årsak = BehandlingÅrsak.SATSENDRING,
                    ),
                )

            val gammeltPersonopplysningGrunnlag =
                persongrunnlagService.lagreOgSlettGammelt(
                    lagTestPersonopplysningGrunnlag(
                        behandlingId = behandling.id,
                        søkerPersonIdent = søkerFnr,
                        barnasIdenter = listOf(barnFnr),
                        søkerAktør = søkerAktør,
                        barnAktør = listOf(barnAktør),
                    ),
                )
            val gammelSøkerPersonId = gammeltPersonopplysningGrunnlag.personer.single { it.aktør == søkerAktør }.id
            val gammelBarnPersonId = gammeltPersonopplysningGrunnlag.personer.single { it.aktør == barnAktør }.id

            // Act & Assert
            assertThrows<Feil> {
                persongrunnlagService.hentOgLagreSøkerOgBarnINyttGrunnlag(
                    aktør = søkerAktør,
                    barnFraInneværendeBehandling = listOf(barnAktør, nyttBarnAktør),
                    behandling = behandling,
                    målform = Målform.NB,
                )
            }

            // Assert
            assertThat(personopplysningGrunnlagRepository.findById(gammeltPersonopplysningGrunnlag.id)).isPresent()
            assertThat(personRepository.findById(gammelSøkerPersonId)).isPresent()
            assertThat(personRepository.findById(gammelBarnPersonId)).isPresent()
            assertThat(personopplysningGrunnlagRepository.findByBehandlingAndAktiv(behandling.id)?.id).isEqualTo(gammeltPersonopplysningGrunnlag.id)
            assertThat(personRepository.findAll().map { it.aktør }).doesNotContain(nyttBarnAktør)
        }
    }
}
