package no.nav.familie.ba.sak.kjerne.totrinnskontroll

import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.ekstern.restDomene.TotrinnskontrollDto
import no.nav.familie.ba.sak.ekstern.restDomene.tilTotrinnskontrollDto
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
@RequestMapping("/api/totrinnskontroll")
@Validated
class TotrinnskontrollController(
    private val tilgangService: TilgangService,
    private val totrinnskontrollService: TotrinnskontrollService,
) {
    @GetMapping(path = ["/behandling/{behandlingId}"], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun hentTotrinnskontrollPåBehandling(
        @PathVariable behandlingId: Long,
    ): ResponseEntity<Ressurs<TotrinnskontrollDto?>> {
        tilgangService.validerTilgangTilBehandling(behandlingId = behandlingId, event = AuditLoggerEvent.ACCESS)
        tilgangService.verifiserHarTilgangTilHandling(
            minimumBehandlerRolle = BehandlerRolle.VEILEDER,
            handling = "hente totrinnskontroll",
        )

        return ResponseEntity.ok(Ressurs.success(totrinnskontrollService.hentAktivForBehandling(behandlingId)?.tilTotrinnskontrollDto()))
    }
}
