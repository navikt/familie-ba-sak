package no.nav.familie.ba.sak.datagenerator

import no.nav.familie.ba.sak.ekstern.restDomene.PersonDto
import no.nav.familie.ba.sak.ekstern.restDomene.tilPersonDto
import no.nav.familie.ba.sak.integrasjoner.økonomi.sats
import no.nav.familie.ba.sak.kjerne.beregning.domene.YtelseType
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.Utbetalingsperiode
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.UtbetalingsperiodeDetalj
import java.math.BigDecimal
import java.time.LocalDate

fun lagUtbetalingsperiode(
    periodeFom: LocalDate = LocalDate.now().minusYears(1),
    periodeTom: LocalDate = LocalDate.now().plusYears(1),
    utbetalingsperiodeDetaljer: List<UtbetalingsperiodeDetalj> = emptyList(),
    ytelseTyper: List<YtelseType> = listOf(YtelseType.ORDINÆR_BARNETRYGD),
    antallBarn: Int = 1,
    utbetaltPerMnd: Int = sats(YtelseType.ORDINÆR_BARNETRYGD),
) = Utbetalingsperiode(
    periodeFom = periodeFom,
    periodeTom = periodeTom,
    utbetalingsperiodeDetaljer = utbetalingsperiodeDetaljer,
    ytelseTyper = ytelseTyper,
    antallBarn = antallBarn,
    utbetaltPerMnd = utbetaltPerMnd,
)

fun lagUtbetalingsperiodeDetalj(
    person: PersonDto = tilfeldigSøker().tilPersonDto(),
    ytelseType: YtelseType = YtelseType.ORDINÆR_BARNETRYGD,
    utbetaltPerMnd: Int = sats(YtelseType.ORDINÆR_BARNETRYGD),
    prosent: BigDecimal = BigDecimal.valueOf(100),
) = UtbetalingsperiodeDetalj(
    person = person,
    ytelseType = ytelseType,
    utbetaltPerMnd = utbetaltPerMnd,
    erPåvirketAvEndring = false,
    endringsårsak = null,
    prosent = prosent,
)
