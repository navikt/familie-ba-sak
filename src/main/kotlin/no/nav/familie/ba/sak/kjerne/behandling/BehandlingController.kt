package no.nav.familie.ba.sak.kjerne.behandling

import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.common.RessursUtils.illegalState
import no.nav.familie.ba.sak.common.RessursUtils.ok
import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.config.TaskRepositoryWrapper
import no.nav.familie.ba.sak.ekstern.restDomene.UtvidetBehandlingDto
import no.nav.familie.ba.sak.ekstern.restDomene.VisningBehandlingDto
import no.nav.familie.ba.sak.kjerne.behandling.behandlingstema.BehandlingstemaService
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.behandling.domene.NyEksternBehandlingRelasjon
import no.nav.familie.ba.sak.kjerne.beregning.TilkjentYtelseValideringService
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.Utbetalingsperiode
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.VedtaksperiodeService
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.ba.sak.task.BehandleFødselshendelseTask
import no.nav.familie.ba.sak.task.dto.BehandleFødselshendelseTaskDTO
import no.nav.familie.kontrakter.felles.Ressurs
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate

@RestController
@RequestMapping("/api/behandlinger")
@Validated
class BehandlingController(
    private val stegService: StegService,
    private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    private val behandlingService: BehandlingService,
    private val behandlingstemaService: BehandlingstemaService,
    private val taskRepository: TaskRepositoryWrapper,
    private val tilgangService: TilgangService,
    private val utvidetBehandlingService: UtvidetBehandlingService,
    private val tilkjentYtelseValideringService: TilkjentYtelseValideringService,
    private val vedtaksperiodeService: VedtaksperiodeService,
) {
    @GetMapping(path = ["fagsak/{fagsakId}"])
    fun hentBehandlinger(
        @PathVariable fagsakId: Long,
    ): ResponseEntity<Ressurs<List<VisningBehandlingDto>>> {
        tilgangService.validerTilgangTilFagsak(event = AuditLoggerEvent.ACCESS, fagsakId = fagsakId)
        tilgangService.verifiserHarTilgangTilHandling(minimumBehandlerRolle = BehandlerRolle.VEILEDER, handling = "hent behandlinger")
        val behandlinger = behandlingHentOgPersisterService.hentVisningsbehandlinger(fagsakId).map { VisningBehandlingDto.opprettFraVisningsbehandling(it) }
        return ResponseEntity.ok(Ressurs.success(behandlinger))
    }

    @PostMapping(produces = [MediaType.APPLICATION_JSON_VALUE])
    fun opprettBehandling(
        @RequestBody nyBehandling: NyBehandling,
    ): ResponseEntity<Ressurs<UtvidetBehandlingDto>> {
        tilgangService.validerTilgangTilFagsak(
            fagsakId = nyBehandling.fagsakId,
            event = AuditLoggerEvent.CREATE,
        )
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.SAKSBEHANDLER,
            handling = "opprette behandling",
        )
        // Basert på hvilke personer som ble hentet inn på behandlingen kan saksbehandler ha mistet tilgangen til behandlingen
        val behandling = stegService.håndterNyBehandling(nyBehandling)

        // Basert på hvilke personer som ble hentet inn på behandlingen kan saksbehandler ha mistet tilgangen til behandlingen
        tilgangService.validerTilgangTilBehandling(behandlingId = behandling.id, AuditLoggerEvent.UPDATE)
        return ResponseEntity.ok(
            Ressurs.success(
                utvidetBehandlingService
                    .lagUtvidetBehandlingDto(behandlingId = behandling.id),
            ),
        )
    }

    @PutMapping(produces = [MediaType.APPLICATION_JSON_VALUE])
    fun opprettEllerOppdaterBehandlingFraHendelse(
        @RequestBody
        nyBehandling: NyBehandlingHendelse,
    ): ResponseEntity<Ressurs<String>> {
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.SYSTEM,
            handling = "opprette behandling fra hendelse",
        )

        return try {
            val task = BehandleFødselshendelseTask.opprettTask(BehandleFødselshendelseTaskDTO(nyBehandling))
            taskRepository.save(task)
            ok("Task opprettet for behandling av fødselshendelse.")
        } catch (ex: Throwable) {
            illegalState("Task kunne ikke opprettes for behandling av fødselshendelse: ${ex.message}", ex)
        }
    }

    @PutMapping(path = ["/{behandlingId}/behandlingstema"], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun endreBehandlingstema(
        @PathVariable behandlingId: Long,
        @RequestBody endreBehandlingstema: EndreBehandlingstemaDto,
    ): ResponseEntity<Ressurs<UtvidetBehandlingDto>> {
        tilgangService.validerTilgangTilBehandling(behandlingId = behandlingId, event = AuditLoggerEvent.UPDATE)
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.SAKSBEHANDLER,
            handling = "endre behandlingstema",
        )
        tilgangService.validerKanRedigereBehandling(behandlingId)

        val behandling =
            behandlingstemaService.oppdaterSaksbehandletBehandlingstema(
                behandling = behandlingHentOgPersisterService.hent(behandlingId),
                nyUnderkategori = endreBehandlingstema.behandlingUnderkategori,
                nyKategori = endreBehandlingstema.behandlingKategori,
            )

        return ResponseEntity.ok(
            Ressurs.success(
                utvidetBehandlingService
                    .lagUtvidetBehandlingDto(behandlingId = behandling.id),
            ),
        )
    }

    @GetMapping(path = ["/{behandlingId}/personer-med-ugyldig-etterbetalingsperiode"])
    fun hentPersonerMedUgyldigEtterbetalingsperiode(
        @PathVariable behandlingId: Long,
    ): ResponseEntity<Ressurs<List<String>>> {
        tilgangService.validerTilgangTilBehandling(behandlingId = behandlingId, event = AuditLoggerEvent.ACCESS)
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.VEILEDER,
            handling = "hent gyldig etterbetaling",
        )

        val aktørerMedUgyldigEtterbetalingsperiode =
            tilkjentYtelseValideringService.finnAktørerMedUgyldigEtterbetalingsperiode(
                behandlingId = behandlingId,
            )
        val personerMedUgyldigEtterbetalingsperiode =
            aktørerMedUgyldigEtterbetalingsperiode.map { it.aktivFødselsnummer() }

        return ResponseEntity.ok(Ressurs.success(personerMedUgyldigEtterbetalingsperiode))
    }

    @GetMapping(path = ["/{behandlingId}/migreringsdato"])
    fun hentMigreringsdato(
        @PathVariable behandlingId: Long,
    ): ResponseEntity<Ressurs<LocalDate?>> {
        tilgangService.validerTilgangTilBehandling(behandlingId = behandlingId, event = AuditLoggerEvent.ACCESS)
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.VEILEDER,
            handling = "hent migreringsdato",
        )

        return ResponseEntity.ok(Ressurs.success(behandlingService.hentMigreringsdatoIBehandling(behandlingId = behandlingId)))
    }

    @GetMapping(path = ["/{behandlingId}/utbetalingsperioder"])
    fun hentUtbetalingsperioder(
        @PathVariable behandlingId: Long,
    ): ResponseEntity<Ressurs<List<Utbetalingsperiode>>> {
        tilgangService.validerTilgangTilBehandling(behandlingId = behandlingId, event = AuditLoggerEvent.ACCESS)
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.VEILEDER,
            handling = "hente utbetalingsperioder",
        )

        return ResponseEntity.ok(Ressurs.success(vedtaksperiodeService.hentUtbetalingsperioderForBehandling(behandlingId = behandlingId)))
    }
}

data class NyBehandling(
    val kategori: BehandlingKategori? = null,
    val underkategori: BehandlingUnderkategori? = null,
    val behandlingType: BehandlingType,
    val behandlingÅrsak: BehandlingÅrsak = BehandlingÅrsak.SØKNAD,
    val skalBehandlesAutomatisk: Boolean = false,
    val navIdent: String? = null,
    val barnasIdenter: List<String> = emptyList(),
    val nyMigreringsdato: LocalDate? = null,
    val søknadMottattDato: LocalDate? = null,
    val søknadsinfo: Søknadsinfo? = null,
    val fagsakId: Long,
    val nyEksternBehandlingRelasjon: NyEksternBehandlingRelasjon? = null,
    val begrunnelse: String? = null,
    val oppgavebeskrivelse: String? = null,
) {
    init { // Initiell validering på request
        when {
            BehandlingType.MIGRERING_FRA_INFOTRYGD == behandlingType &&
                behandlingÅrsak.erManuellMigreringsårsak() &&
                nyMigreringsdato == null -> {
                throw FunksjonellFeil(
                    melding = "Du må sette ny migreringsdato før du kan fortsette videre",
                    frontendFeilmelding = "Du må sette ny migreringsdato før du kan fortsette videre",
                )
            }

            behandlingType in listOf(BehandlingType.FØRSTEGANGSBEHANDLING, BehandlingType.REVURDERING) &&
                behandlingÅrsak == BehandlingÅrsak.SØKNAD &&
                søknadMottattDato == null -> {
                throw FunksjonellFeil(
                    melding = "Du må sette søknads mottatt dato før du kan fortsette videre",
                    frontendFeilmelding = "Du må sette søknads mottatt dato før du kan fortsette videre",
                )
            }
        }
    }
}

data class NyBehandlingHendelse(
    val morsIdent: String,
    val barnasIdenter: List<String>,
)

data class EndreBehandlingstemaDto(
    val behandlingUnderkategori: BehandlingUnderkategori,
    val behandlingKategori: BehandlingKategori,
)

data class Søknadsinfo(
    val journalpostId: String,
    val brevkode: String? = null,
    val erDigital: Boolean,
)
