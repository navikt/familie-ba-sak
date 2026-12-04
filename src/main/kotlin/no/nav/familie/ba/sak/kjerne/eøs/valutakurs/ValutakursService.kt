package no.nav.familie.ba.sak.kjerne.eøs.valutakurs

import no.nav.familie.ba.sak.kjerne.eøs.felles.PeriodeOgBarnSkjemaEndringAbonnent
import no.nav.familie.ba.sak.kjerne.eøs.felles.PeriodeOgBarnSkjemaRepository
import no.nav.familie.ba.sak.kjerne.eøs.felles.PeriodeOgBarnSkjemaService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ValutakursService(
    valutakursRepository: PeriodeOgBarnSkjemaRepository<Valutakurs>,
    endringsabonnenter: Collection<PeriodeOgBarnSkjemaEndringAbonnent<Valutakurs>>,
) {
    val skjemaService =
        PeriodeOgBarnSkjemaService(
            valutakursRepository,
            endringsabonnenter,
        )

    fun hentValutakurs(valutakursId: Long): Valutakurs = skjemaService.hentMedId(valutakursId)

    fun hentValutakurser(behandlingId: Long) = skjemaService.hentMedBehandlingId(behandlingId)

    @Transactional
    fun oppdaterValutakurs(
        behandlingId: Long,
        valutakurs: Valutakurs,
    ) = skjemaService.endreSkjemaer(behandlingId, valutakurs)

    @Transactional
    fun oppdaterValutakurser(
        behandlingId: Long,
        valutakurser: List<Valutakurs>,
    ) = skjemaService.endreSkjemaer(behandlingId = behandlingId, oppdateringer = valutakurser)

    @Transactional
    fun slettValutakurs(
        behandlingId: Long,
        valutakursId: Long,
    ) = skjemaService.slettSkjema(behandlingId, valutakursId)

    @Transactional
    fun kopierOgErstattValutakurser(
        fraBehandlingId: Long,
        tilBehandlingId: Long,
    ) = skjemaService.kopierOgErstattSkjemaer(fraBehandlingId, tilBehandlingId)
}
