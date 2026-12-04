package no.nav.familie.ba.sak.kjerne.eøs.kompetanse

import no.nav.familie.ba.sak.kjerne.eøs.felles.PeriodeOgBarnSkjemaEndringAbonnent
import no.nav.familie.ba.sak.kjerne.eøs.felles.PeriodeOgBarnSkjemaRepository
import no.nav.familie.ba.sak.kjerne.eøs.felles.PeriodeOgBarnSkjemaService
import no.nav.familie.ba.sak.kjerne.eøs.kompetanse.domene.Kompetanse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class KompetanseService(
    kompetanseRepository: PeriodeOgBarnSkjemaRepository<Kompetanse>,
    endringsabonnenter: Collection<PeriodeOgBarnSkjemaEndringAbonnent<Kompetanse>>,
) {
    val skjemaService =
        PeriodeOgBarnSkjemaService(
            kompetanseRepository,
            endringsabonnenter,
        )

    fun hentKompetanser(behandlingId: Long) = skjemaService.hentMedBehandlingId(behandlingId)

    @Transactional
    fun oppdaterKompetanse(
        behandlingId: Long,
        oppdatering: Kompetanse,
    ) = skjemaService.endreSkjemaer(behandlingId, oppdatering)

    @Transactional
    fun slettKompetanse(
        behandlingId: Long,
        kompetanseId: Long,
    ) = skjemaService.slettSkjema(behandlingId, kompetanseId)

    @Transactional
    fun kopierOgErstattKompetanser(
        fraBehandlingId: Long,
        tilBehandlingId: Long,
    ) = skjemaService.kopierOgErstattSkjemaer(fraBehandlingId, tilBehandlingId)
}
