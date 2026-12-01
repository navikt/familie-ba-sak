package no.nav.familie.ba.sak.kjerne.logg

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.datagenerator.randomSøkerFødselsdato
import no.nav.familie.ba.sak.fake.FakePersonopplysningerService
import no.nav.familie.ba.sak.integrasjoner.pdl.domene.PersonInfo
import no.nav.familie.ba.sak.kjerne.behandling.NyBehandlingHendelse
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingRepository
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.behandling.domene.tilstand.BehandlingStegTilstand
import no.nav.familie.ba.sak.kjerne.fagsak.Beslutning
import no.nav.familie.ba.sak.kjerne.fagsak.Fagsak
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRepository
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Kjønn
import no.nav.familie.ba.sak.kjerne.personident.AktørIdRepository
import no.nav.familie.ba.sak.kjerne.steg.FØRSTE_STEG
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.sikkerhet.SikkerhetContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDate
import java.time.LocalDateTime

class LoggServiceTest(
    @param:Autowired
    private val loggService: LoggService,
    @param:Autowired
    private val stegService: StegService,
    @param:Autowired
    private val behandlingRepository: BehandlingRepository,
    @param:Autowired
    private val aktørIdRepository: AktørIdRepository,
    @param:Autowired
    private val fagsakRepository: FagsakRepository,
) : AbstractSpringIntegrationTest() {
    @Test
    fun `Skal lage noen logginnslag på forskjellige behandlinger og hente dem fra databasen`() {
        // Arrange
        val behandling: Behandling = lagBehandling()
        val behandling1: Behandling = lagBehandling()

        val logg1 =
            Logg(
                behandlingId = behandling.id,
                type = LoggType.BEHANDLING_OPPRETTET,
                tittel = "Førstegangsbehandling opprettet",
                rolle = BehandlerRolle.SYSTEM,
                tekst = "",
            )
        loggService.lagre(logg1)

        val logg2 =
            Logg(
                behandlingId = behandling.id,
                type = LoggType.BEHANDLING_OPPRETTET,
                tittel = "Revurdering opprettet",
                rolle = BehandlerRolle.SYSTEM,
                tekst = "",
            )
        loggService.lagre(logg2)

        val logg3 =
            Logg(
                behandlingId = behandling1.id,
                type = LoggType.BEHANDLING_OPPRETTET,
                tittel = "Førstegangsbehandling opprettet",
                rolle = BehandlerRolle.SYSTEM,
                tekst = "",
            )
        loggService.lagre(logg3)

        // Act
        val loggForBehandling = loggService.hentLoggForBehandling(behandling.id)

        // Assert
        assertEquals(2, loggForBehandling.size)

        val loggForBehandling1 = loggService.hentLoggForBehandling(behandling1.id)
        assertEquals(1, loggForBehandling1.size)
    }

    @Test
    fun `Skal lage logginnslag ved stegflyt for automatisk behandling`() {
        // Arrange
        val barnsFødselsdato = LocalDate.of(2020, 2, 29)
        val barnetsIdent =
            FakePersonopplysningerService.leggTilPersonInfo(
                fødselsdato = barnsFødselsdato,
            )

        val morsIdent =
            FakePersonopplysningerService.leggTilPersonInfo(
                fødselsdato = randomSøkerFødselsdato(),
                egendefinertMock = PersonInfo(fødselsdato = LocalDate.of(2020, 2, 29), kjønn = Kjønn.KVINNE, navn = "Mor Moresen"),
            )

        // Act
        val behandling =
            stegService.opprettNyBehandlingOgRegistrerPersongrunnlagForFødselhendelse(
                NyBehandlingHendelse(
                    morsIdent = morsIdent,
                    barnasIdenter = listOf(barnetsIdent),
                ),
            )

        // Assert
        val loggForBehandling = loggService.hentLoggForBehandling(behandlingId = behandling.id)
        assertEquals(2, loggForBehandling.size)
        assertTrue(loggForBehandling.any { it.type == LoggType.LIVSHENDELSE && it.tekst == "Gjelder barn 29.02.20" })
        assertTrue(loggForBehandling.any { it.type == LoggType.BEHANDLING_OPPRETTET })
        assertTrue(loggForBehandling.none { it.rolle != BehandlerRolle.SYSTEM })
    }

    @Test
    fun `skal lage behandlingsresultatlogg når behandlingsresultat settes`() {
        // Arrange
        val behandling = lagBehandling()

        // Act
        val behandlingsresultatLogg =
            loggService.opprettBehandlingsresultatLogg(
                behandling = behandling,
                forrigeBehandlingsresultat = Behandlingsresultat.IKKE_VURDERT,
                nyttBehandlingsresultat = Behandlingsresultat.INNVILGET,
            )

        // Assert
        assertEquals(LoggType.BEHANDLINGSRESULTAT, behandlingsresultatLogg.type)
        assertEquals("Behandlingsresultat satt", behandlingsresultatLogg.tittel)
        assertEquals("Resultat ble innvilget", behandlingsresultatLogg.tekst)
        assertEquals(listOf(behandlingsresultatLogg.id), loggService.hentLoggForBehandling(behandling.id).map { it.id })
    }

    @Test
    fun `skal lage behandlingsresultatlogg når behandlingsresultat endres`() {
        // Act
        val behandlingsresultatLogg =
            loggService.opprettBehandlingsresultatLogg(
                behandling = lagBehandling(),
                forrigeBehandlingsresultat = Behandlingsresultat.INNVILGET,
                nyttBehandlingsresultat = Behandlingsresultat.AVSLÅTT,
            )

        // Assert
        assertEquals(LoggType.BEHANDLINGSRESULTAT, behandlingsresultatLogg.type)
        assertEquals("Behandlingsresultat endret", behandlingsresultatLogg.tittel)
        assertEquals("Resultat gikk fra innvilget til avslått", behandlingsresultatLogg.tekst)
    }

    @Test
    fun `skal lage behandlingsresultatlogg også når behandlingsresultat er uendret`() {
        // Act
        val behandlingsresultatLogg =
            loggService.opprettBehandlingsresultatLogg(
                behandling = lagBehandling(),
                forrigeBehandlingsresultat = Behandlingsresultat.FORTSATT_INNVILGET,
                nyttBehandlingsresultat = Behandlingsresultat.FORTSATT_INNVILGET,
            )

        // Assert
        assertEquals(LoggType.BEHANDLINGSRESULTAT, behandlingsresultatLogg.type)
        assertEquals("Behandlingsresultat vurdert", behandlingsresultatLogg.tittel)
        assertEquals("Resultat er uendret: fortsatt innvilget", behandlingsresultatLogg.tekst)
    }

    @Test
    fun `Skal lage noen logginnslag på helmanuell migrering ved avvik innenfor beløpsgrenser`() {
        // Arrange
        val behandling =
            lagBehandling(
                behandlingType = BehandlingType.MIGRERING_FRA_INFOTRYGD,
                årsak = BehandlingÅrsak.HELMANUELL_MIGRERING,
            )

        // Act
        loggService.opprettBehandlingLogg(BehandlingLoggRequest(behandling))
        loggService.opprettBehandlingsresultatLogg(behandling, behandling.resultat, Behandlingsresultat.INNVILGET)
        loggService.opprettSendTilBeslutterLogg(behandling = behandling, skalAutomatiskBesluttes = true)
        loggService.opprettBeslutningOmVedtakLogg(
            behandling = behandling,
            beslutning = Beslutning.GODKJENT,
            begrunnelse = "begrunnelse",
            behandlingErAutomatiskBesluttet = true,
        )
        loggService.opprettFerdigstillBehandling(behandling)

        // Assert
        val logger = loggService.hentLoggForBehandling(behandling.id)
        assertEquals(5, logger.size)
        assertTrue {
            logger.any {
                it.type == LoggType.BEHANDLING_OPPRETTET && it.tittel == "Migrering fra infotrygd opprettet"
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.BEHANDLINGSRESULTAT &&
                    it.tittel == "Behandlingsresultat satt" &&
                    it.tekst == "Resultat ble innvilget"
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.SEND_TIL_SYSTEM &&
                    it.tittel == "Sendt til system"
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.MIGRERING_BEKREFTET &&
                    it.tittel == "Migrering bekreftet" &&
                    it.opprettetAv == SikkerhetContext.SYSTEM_NAVN
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.FERDIGSTILLE_BEHANDLING &&
                    it.tittel == "Ferdigstilt behandling"
            }
        }
    }

    @Test
    fun `Skal lage noen logginnslag på helmanuell migrering ved avvik utenfor beløpsgrenser`() {
        // Arrange
        val behandling =
            lagBehandling(
                behandlingType = BehandlingType.MIGRERING_FRA_INFOTRYGD,
                årsak = BehandlingÅrsak.HELMANUELL_MIGRERING,
            )

        // Act
        loggService.opprettBehandlingLogg(BehandlingLoggRequest(behandling))
        loggService.opprettBehandlingsresultatLogg(behandling, behandling.resultat, Behandlingsresultat.INNVILGET)
        loggService.opprettSendTilBeslutterLogg(behandling = behandling, skalAutomatiskBesluttes = false)
        loggService.opprettBeslutningOmVedtakLogg(
            behandling = behandling,
            beslutning = Beslutning.GODKJENT,
            begrunnelse = "begrunnelse",
            behandlingErAutomatiskBesluttet = false,
        )
        loggService.opprettFerdigstillBehandling(behandling)

        // Assert
        val logger = loggService.hentLoggForBehandling(behandling.id)
        assertEquals(5, logger.size)
        assertTrue {
            logger.any {
                it.type == LoggType.BEHANDLING_OPPRETTET && it.tittel == "Migrering fra infotrygd opprettet"
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.BEHANDLINGSRESULTAT &&
                    it.tittel == "Behandlingsresultat satt" &&
                    it.tekst == "Resultat ble innvilget"
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.SEND_TIL_BESLUTTER &&
                    it.tittel == "Sendt til beslutter"
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.GODKJENNE_VEDTAK &&
                    it.tittel == "Vedtak godkjent" &&
                    it.opprettetAv == SikkerhetContext.SYSTEM_NAVN
            }
        }
        assertTrue {
            logger.any {
                it.type == LoggType.FERDIGSTILLE_BEHANDLING &&
                    it.tittel == "Ferdigstilt behandling"
            }
        }
    }

    @Test
    fun `Om to logginnslag blir oppretta i samme sekund skal vi sortere med den første først`() {
        // Arrange
        val behandlingId =
            lagBehandling(
                behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
                årsak = BehandlingÅrsak.SØKNAD,
            ).id
        val tidspunkt = LocalDateTime.now()

        // Act
        val logg1 =
            loggService.lagre(
                Logg(
                    behandlingId = behandlingId,
                    type = LoggType.LIVSHENDELSE,
                    tittel = "Mottok fødselshendelse",
                    rolle = BehandlerRolle.SAKSBEHANDLER,
                    tekst = "",
                    opprettetTidspunkt = tidspunkt,
                ),
            )
        val logg2 =
            loggService.lagre(
                Logg(
                    behandlingId = behandlingId,
                    type = LoggType.BEHANDLING_OPPRETTET,
                    tittel = "Førstegangbehandling opprettet",
                    rolle = BehandlerRolle.SAKSBEHANDLER,
                    tekst = "",
                    opprettetTidspunkt = tidspunkt,
                ),
            )

        // Assert
        val logginnslag = loggService.hentLoggForBehandling(behandlingId)
        assertEquals(listOf(logg2.id, logg1.id), logginnslag.map { it.id })
    }

    @Test
    fun `eldste logginnslag skal komme sist og nyaste først`() {
        // Arrange
        val behandlingId =
            lagBehandling(
                behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
                årsak = BehandlingÅrsak.SØKNAD,
            ).id

        // Act
        val eldst =
            loggService.lagre(
                Logg(
                    behandlingId = behandlingId,
                    type = LoggType.BEHANDLING_OPPRETTET,
                    tittel = "Førstegangbehandling opprettet",
                    rolle = BehandlerRolle.SAKSBEHANDLER,
                    tekst = "",
                ),
            )
        val mellomst =
            loggService.lagre(
                Logg(
                    behandlingId = behandlingId,
                    type = LoggType.LIVSHENDELSE,
                    tittel = "Søknaden ble registrert",
                    rolle = BehandlerRolle.SAKSBEHANDLER,
                    tekst = "",
                ),
            )
        val nyast =
            loggService.lagre(
                Logg(
                    behandlingId = behandlingId,
                    type = LoggType.LIVSHENDELSE,
                    tittel = "Vilkårsvurdering gjennomført",
                    rolle = BehandlerRolle.SAKSBEHANDLER,
                    tekst = "",
                ),
            )

        // Assert
        val logginnslag = loggService.hentLoggForBehandling(behandlingId)
        assertEquals(listOf(nyast.id, mellomst.id, eldst.id), logginnslag.map { it.id })
    }

    fun lagBehandling(
        behandlingType: BehandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
        årsak: BehandlingÅrsak = BehandlingÅrsak.SØKNAD,
    ): Behandling {
        val aktør = randomAktør().also { aktørIdRepository.save(it) }
        val fagsak = Fagsak(aktør = aktør).also { fagsakRepository.save(it) }

        return Behandling(
            fagsak = fagsak,
            skalBehandlesAutomatisk = false,
            type = behandlingType,
            kategori = BehandlingKategori.NASJONAL,
            underkategori = BehandlingUnderkategori.ORDINÆR,
            opprettetÅrsak = årsak,
            resultat = Behandlingsresultat.IKKE_VURDERT,
        ).also {
            it.behandlingStegTilstand.add(BehandlingStegTilstand(0, it, FØRSTE_STEG))
        }.also { behandlingRepository.save(it) }
    }
}
