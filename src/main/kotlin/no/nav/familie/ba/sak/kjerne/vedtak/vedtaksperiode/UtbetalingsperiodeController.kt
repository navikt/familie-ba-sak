package no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode

import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.BehandlerRolle
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.springframework.http.ResponseEntity
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/behandlinger/{behandlingId}/utbetalingsperioder")
@Validated
class UtbetalingsperiodeController(
    private val vedtaksperiodeService: VedtaksperiodeService,
    private val tilgangService: TilgangService,
) {
    @GetMapping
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
