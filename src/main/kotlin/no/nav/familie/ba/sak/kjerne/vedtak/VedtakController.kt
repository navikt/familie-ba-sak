package no.nav.familie.ba.sak.kjerne.vedtak

import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.ekstern.restDomene.VedtakDto
import no.nav.familie.ba.sak.ekstern.restDomene.tilVedtakDto
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/vedtak")
@Validated
class VedtakController(
    private val tilgangService: TilgangService,
    private val vedtakService: VedtakService,
) {
    @GetMapping(path = ["/behandling/{behandlingId}"], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun hentVedtakPåBehandling(
        @PathVariable behandlingId: Long,
    ): ResponseEntity<Ressurs<VedtakDto?>> {
        tilgangService.validerTilgangTilBehandling(behandlingId = behandlingId, event = AuditLoggerEvent.ACCESS)
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.VEILEDER,
            handling = "Hent vedtak",
        )

        val vedtak = vedtakService.hentAktivForBehandling(behandlingId)

        return ResponseEntity.ok(Ressurs.success(vedtak?.tilVedtakDto()))
    }
}
