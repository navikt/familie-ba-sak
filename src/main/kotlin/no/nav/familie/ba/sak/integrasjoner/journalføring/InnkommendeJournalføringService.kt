package no.nav.familie.ba.sak.integrasjoner.journalføring

import jakarta.transaction.Transactional
import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.common.secureLogger
import no.nav.familie.ba.sak.ekstern.restDomene.FerdigstillOppgaveKnyttJournalpostDto
import no.nav.familie.ba.sak.ekstern.restDomene.JournalføringDto
import no.nav.familie.ba.sak.ekstern.restDomene.JournalpostDokumentDto
import no.nav.familie.ba.sak.ekstern.restDomene.TilknyttetBehandling
import no.nav.familie.ba.sak.integrasjoner.familieintegrasjoner.IntegrasjonKlient
import no.nav.familie.ba.sak.integrasjoner.journalføring.domene.FagsakSystem
import no.nav.familie.ba.sak.integrasjoner.journalføring.domene.Journalføringsbehandlingstype
import no.nav.familie.ba.sak.integrasjoner.journalføring.domene.OppdaterJournalpostRequest
import no.nav.familie.ba.sak.integrasjoner.journalføring.domene.Sakstype.FAGSAK
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.NyBehandling
import no.nav.familie.ba.sak.kjerne.behandling.Søknadsinfo
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingSøknadsinfoService
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.klage.KlageService
import no.nav.familie.ba.sak.kjerne.logg.LoggService
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.kontrakter.ba.søknad.v4.Søknadstype
import no.nav.familie.kontrakter.felles.BrukerIdType
import no.nav.familie.kontrakter.felles.Tema
import no.nav.familie.kontrakter.felles.dokarkiv.BulkOppdaterLogiskVedleggRequest
import no.nav.familie.kontrakter.felles.journalpost.Bruker
import no.nav.familie.kontrakter.felles.journalpost.Journalpost
import no.nav.familie.kontrakter.felles.journalpost.JournalposterForBrukerRequest
import no.nav.familie.kontrakter.felles.journalpost.Journalstatus.FERDIGSTILT
import no.nav.familie.kontrakter.felles.journalpost.Sak
import no.nav.familie.kontrakter.felles.journalpost.TilgangsstyrtJournalpost
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
class InnkommendeJournalføringService(
    private val integrasjonKlient: IntegrasjonKlient,
    private val fagsakService: FagsakService,
    private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    private val loggService: LoggService,
    private val stegService: StegService,
    private val journalføringMetrikk: JournalføringMetrikk,
    private val behandlingSøknadsinfoService: BehandlingSøknadsinfoService,
    private val klageService: KlageService,
) {
    fun hentDokument(
        journalpostId: String,
        dokumentInfoId: String,
    ): ByteArray = integrasjonKlient.hentDokument(dokumentInfoId, journalpostId)

    fun hentJournalpost(journalpostId: String): Journalpost = integrasjonKlient.hentJournalpost(journalpostId)

    fun hentJournalposterForBruker(brukerId: String): List<TilgangsstyrtJournalpost> =
        integrasjonKlient
            .hentTilgangsstyrteJournalposterForBruker(
                JournalposterForBrukerRequest(
                    antall = 1000,
                    brukerId = Bruker(id = brukerId, type = BrukerIdType.FNR),
                    tema = listOf(Tema.BAR),
                ),
            )

    private fun oppdaterLogiskeVedlegg(
        request: JournalføringDto,
        journalpost: Journalpost,
    ) {
        request.dokumenter.forEach { dokument ->
            val nyeTitler = dokument.hentTitlerPåLogiskeVedlegg() ?: return@forEach
            val eksisterendeTitler = journalpost.hentTitlerPåLogiskeVedlegg(dokument.dokumentInfoId)

            if (nyeTitler != eksisterendeTitler) {
                integrasjonKlient.oppdaterLogiskeVedlegg(
                    dokumentInfoId = dokument.dokumentInfoId,
                    request = BulkOppdaterLogiskVedleggRequest(titler = nyeTitler),
                )
            }
        }
    }

    private fun JournalpostDokumentDto.hentTitlerPåLogiskeVedlegg(): List<String>? = logiskeVedlegg?.map { it.tittel }

    private fun Journalpost.hentTitlerPåLogiskeVedlegg(dokumentInfoId: String): List<String> =
        dokumenter
            ?.find { it.dokumentInfoId == dokumentInfoId }
            ?.logiskeVedlegg
            .orEmpty()
            .map { it.tittel }

    private fun opprettBehandlingForJournalføring(
        navIdent: String,
        type: BehandlingType,
        årsak: BehandlingÅrsak,
        kategori: BehandlingKategori? = null,
        underkategori: BehandlingUnderkategori? = null,
        søknadMottattDato: LocalDate? = null,
        søknadsinfo: Søknadsinfo? = null,
        fagsakId: Long,
    ): Behandling =
        stegService.håndterNyBehandling(
            NyBehandling(
                kategori = kategori,
                underkategori = underkategori,
                behandlingType = type,
                behandlingÅrsak = årsak,
                navIdent = navIdent,
                søknadMottattDato = søknadMottattDato,
                søknadsinfo = søknadsinfo,
                fagsakId = fagsakId,
            ),
        )

    @Transactional
    fun journalfør(
        request: JournalføringDto,
        journalpostId: String,
        behandlendeEnhet: String,
        oppgaveId: String,
    ): String {
        val fagsak =
            fagsakService.hentEllerOpprettFagsak(
                personIdent = request.bruker.id,
                type = request.fagsakType,
                institusjon = request.institusjon,
            )

        val tilknyttedeBehandlinger: MutableList<TilknyttetBehandling> = request.tilknyttedeBehandlinger.toMutableList()
        val journalpost = integrasjonKlient.hentJournalpost(journalpostId)
        val brevkode = journalpost.dokumenter?.firstNotNullOfOrNull { it.brevkode }

        // Oppdateres før klage eller behandling opprettes, slik at en feil her ikke etterlater en klagebehandling i familie-klage.
        // Trygt å gjenta ved nytt forsøk, siden vi sammenligner med journalposten i Joark og erstatter hele listen.
        oppdaterLogiskeVedlegg(request, journalpost)

        if (request.opprettOgKnyttTilNyBehandling) {
            if (request.nyBehandlingstype == Journalføringsbehandlingstype.KLAGE) {
                val klageMottattDato = request.datoMottatt?.toLocalDate() ?: throw Feil("Dato mottatt ikke satt ved journalføring for journalpostId $journalpostId og oppgaveId $oppgaveId. for fagsak ${fagsak.id}")
                val klagebehandlingId = klageService.opprettKlage(fagsak, klageMottattDato)
                tilknyttedeBehandlinger.add(TilknyttetBehandling(Journalføringsbehandlingstype.KLAGE, klagebehandlingId.toString()))
            } else {
                val nyBehandling =
                    opprettBehandlingForJournalføring(
                        navIdent = request.navIdent,
                        type = request.nyBehandlingstype.tilBehandingType(),
                        årsak = request.nyBehandlingsårsak,
                        kategori = request.kategori,
                        underkategori = request.underkategori,
                        søknadMottattDato = request.datoMottatt?.toLocalDate(),
                        søknadsinfo =
                            brevkode?.let {
                                Søknadsinfo(
                                    journalpostId = journalpost.journalpostId,
                                    brevkode = it,
                                    erDigital = journalpost.kanal == NAV_NO,
                                )
                            },
                        fagsakId = fagsak.id,
                    )
                tilknyttedeBehandlinger.add(TilknyttetBehandling(request.nyBehandlingstype, nyBehandling.id.toString()))
            }
        }

        val barnetrygdBehandlinger =
            tilknyttedeBehandlinger
                .filter { !it.behandlingstype.skalBehandlesIEksternApplikasjon() }
                .map { behandlingHentOgPersisterService.hent(it.behandlingId.toLong()) }

        val erSøknad = brevkode != null && brevkode in BREVKODER_FOR_SØKNAD

        if (erSøknad && !request.opprettOgKnyttTilNyBehandling) {
            barnetrygdBehandlinger.forEach { tidligereBehandling ->
                lagreNedSøknadsinfoKnyttetTilBehandling(journalpost, brevkode, tidligereBehandling)
            }
        }

        val sak =
            Sak(
                fagsakId = fagsak.id.toString(),
                fagsaksystem = FagsakSystem.BA.name,
                sakstype = FAGSAK.type,
                arkivsaksystem = null,
                arkivsaksnummer = null,
            )

        oppdaterOgFerdigstill(
            request = request.oppdaterMedDokumentOgSak(sak, journalpost),
            journalpostId = journalpostId,
            behandlendeEnhet = behandlendeEnhet,
            oppgaveId = oppgaveId,
            barnetrygdBehandlinger = barnetrygdBehandlinger,
        )

        journalføringMetrikk.tellManuellJournalføringsmetrikker(request.journalpostTittel, tilknyttedeBehandlinger)

        return fagsak.id.toString()
    }

    fun knyttJournalpostTilFagsakOgFerdigstillOppgave(
        request: FerdigstillOppgaveKnyttJournalpostDto,
        oppgaveId: Long,
    ): String {
        val fagsak =
            fagsakService.hentEllerOpprettFagsak(
                personIdent = request.bruker.id,
            )
        val tilknyttedeBehandlinger: MutableList<TilknyttetBehandling> = request.tilknyttedeBehandlinger.toMutableList()
        val journalpost = hentJournalpost(request.journalpostId)

        if (request.opprettOgKnyttTilNyBehandling) {
            if (request.nyBehandlingstype == Journalføringsbehandlingstype.KLAGE) {
                val klageMottattDato = request.datoMottatt?.toLocalDate() ?: throw Feil("Dato mottatt ikke satt ved ferdigstilling av opppgave med oppgaveId $oppgaveId for fagsak ${fagsak.id}")
                val klagebehandlingId = klageService.opprettKlage(fagsak, klageMottattDato)
                tilknyttedeBehandlinger.add(TilknyttetBehandling(Journalføringsbehandlingstype.KLAGE, klagebehandlingId.toString()))
            } else {
                val brevkode = journalpost.dokumenter?.firstNotNullOfOrNull { it.brevkode }
                val nyBehandling =
                    opprettBehandlingForJournalføring(
                        navIdent = request.navIdent,
                        type = request.nyBehandlingstype.tilBehandingType(),
                        årsak = request.nyBehandlingsårsak,
                        kategori = request.kategori,
                        underkategori = request.underkategori,
                        søknadMottattDato = request.datoMottatt?.toLocalDate(),
                        søknadsinfo =
                            brevkode?.let {
                                Søknadsinfo(
                                    journalpostId = journalpost.journalpostId,
                                    brevkode = it,
                                    erDigital = journalpost.kanal == NAV_NO,
                                )
                            },
                        fagsakId = fagsak.id,
                    )
                tilknyttedeBehandlinger.add(TilknyttetBehandling(request.nyBehandlingstype, nyBehandling.id.toString()))
            }
        }

        integrasjonKlient.ferdigstillOppgave(oppgaveId = oppgaveId)

        return fagsak.id.toString()
    }

    private fun oppdaterOgFerdigstill(
        request: OppdaterJournalpostRequest,
        journalpostId: String,
        behandlendeEnhet: String,
        oppgaveId: String,
        barnetrygdBehandlinger: List<Behandling>,
    ) {
        runCatching {
            secureLogger.info("Oppdaterer journalpost $journalpostId med $request")
            integrasjonKlient.oppdaterJournalpost(request, journalpostId)
            genererOgOpprettLogg(journalpostId, barnetrygdBehandlinger)
            secureLogger.info("Ferdigstiller journalpost $journalpostId")
            integrasjonKlient.ferdigstillJournalpost(
                journalpostId = journalpostId,
                journalførendeEnhet = behandlendeEnhet,
            )
            integrasjonKlient.ferdigstillOppgave(oppgaveId = oppgaveId.toLong())
        }.onFailure {
            hentJournalpost(journalpostId).journalstatus.apply {
                if (this == FERDIGSTILT) {
                    integrasjonKlient.ferdigstillOppgave(oppgaveId = oppgaveId.toLong())
                } else {
                    throw it
                }
            }
        }
    }

    private fun genererOgOpprettLogg(
        journalpostId: String,
        behandlinger: List<Behandling>,
    ) {
        val journalpost = hentJournalpost(journalpostId)
        val loggTekst =
            journalpost.dokumenter?.fold("") { loggTekst, dokumentInfo ->
                loggTekst +
                    "${dokumentInfo.tittel}" +
                    dokumentInfo.logiskeVedlegg?.fold("") { logiskeVedleggTekst, logiskVedlegg ->
                        logiskeVedleggTekst +
                            "\n\u2002\u2002${logiskVedlegg.tittel}"
                    } + "\n"
            } ?: throw FunksjonellFeil(
                "Fant ingen dokumenter",
                frontendFeilmelding = "Noe gikk galt. Prøv igjen eller kontakt brukerstøtte hvis problemet vedvarer.",
            )

        val datoMottatt =
            journalpost.datoMottatt ?: throw FunksjonellFeil(
                "Fant ingen dokumenter",
                frontendFeilmelding = "Noe gikk galt. Prøv igjen eller kontakt brukerstøtte hvis problemet vedvarer.",
            )
        behandlinger.forEach {
            loggService.opprettMottattDokument(
                behandling = it,
                tekst = loggTekst,
                mottattDato = datoMottatt,
            )
        }
    }

    private fun lagreNedSøknadsinfoKnyttetTilBehandling(
        journalpost: Journalpost,
        brevkode: String,
        behandling: Behandling,
    ) {
        behandlingSøknadsinfoService.lagreSøknadsinfo(
            mottattDato = journalpost.datoMottatt?.toLocalDate() ?: LocalDate.now(),
            søknadsinfo =
                Søknadsinfo(
                    journalpostId = journalpost.journalpostId,
                    brevkode = brevkode,
                    erDigital = journalpost.kanal == NAV_NO,
                ),
            behandling = behandling,
        )
    }

    companion object {
        const val NAV_NO = "NAV_NO"

        private val BREVKODER_FOR_SØKNAD =
            setOf(
                Søknadstype.ORDINÆR.søknadskode,
                Søknadstype.UTVIDET.søknadskode,
                "NAVp 33-00.07",
                "NAVp 33-00.09",
            )
    }
}
