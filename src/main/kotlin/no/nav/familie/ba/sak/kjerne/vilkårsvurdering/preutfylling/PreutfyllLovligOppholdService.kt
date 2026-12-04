package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import no.nav.familie.ba.sak.common.secureLogger
import no.nav.familie.ba.sak.common.toYearMonth
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Medlemskap
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Person
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonopplysningGrunnlag
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.arbeidsforhold.GrArbeidsforhold
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.opphold.GrOpphold
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.statsborgerskap.GrStatsborgerskap
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.statsborgerskap.iUkraina
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.statsborgerskap.lagErNordiskStatsborgerTidslinje
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.tilPerson
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår.LOVLIG_OPPHOLD
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_ARBEIDSFORHOLD
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLLING_FEILET_ÅRSAK
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.UKRAINSK_STATSBORGERSKAP_ÅRSAK
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.MIDLERTIDIG
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.PERMANENT
import no.nav.familie.tidslinje.PRAKTISK_TIDLIGSTE_DAG
import no.nav.familie.tidslinje.Periode
import no.nav.familie.tidslinje.Tidslinje
import no.nav.familie.tidslinje.Verdi
import no.nav.familie.tidslinje.isSameOrBefore
import no.nav.familie.tidslinje.tilTidslinje
import no.nav.familie.tidslinje.tomTidslinje
import no.nav.familie.tidslinje.utvidelser.beskjærFraOgMed
import no.nav.familie.tidslinje.utvidelser.kombiner
import no.nav.familie.tidslinje.utvidelser.kombinerMed
import no.nav.familie.tidslinje.utvidelser.tilPerioderIkkeNull
import no.nav.familie.tidslinje.utvidelser.trimVenstre
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
class PreutfyllLovligOppholdService(
    private val persongrunnlagService: PersongrunnlagService,
) {
    fun preutfyllLovligOpphold(
        vilkårsvurdering: Vilkårsvurdering,
        aktørerVilkårSkalPreutfyllesFor: List<Aktør>,
    ) {
        val personopplysningGrunnlag = persongrunnlagService.hentAktivThrows(vilkårsvurdering.behandling.id)

        val søkerErEøsBorgerOgHarArbeidsforholdTidslinje = lagErEøsBorgerOgHarArbeidsforholdTidslinje(personopplysningGrunnlag.søker)
        val søkerErNordiskStatsborgerTidslinje = lagSøkerErNordiskStatsborgerTidslinje(personopplysningGrunnlag.søker, vilkårsvurdering.behandling.id)

        vilkårsvurdering.personResultater
            .filter { it.aktør in aktørerVilkårSkalPreutfyllesFor }
            .forEach { personResultat ->
                try {
                    val person = personResultat.aktør.tilPerson(personopplysningGrunnlag)
                    if (person.statsborgerskap.iUkraina()) {
                        personResultat.settVilkårTilIkkeVurdert(vilkårType = LOVLIG_OPPHOLD, årsak = UKRAINSK_STATSBORGERSKAP_ÅRSAK)
                        return@forEach
                    }

                    val datoForBeskjæringAvFom = finnDatoForBeskjæringAvFom(person, personopplysningGrunnlag)

                    val nyeLovligOppholdVilkårResultat =
                        genererLovligOppholdVilkårResultat(
                            personResultat = personResultat,
                            person = person,
                            søkerErEøsBorgerOgHarArbeidsforholdTidslinje = søkerErEøsBorgerOgHarArbeidsforholdTidslinje,
                            søkerErNordiskStatsborgerTidslinje = søkerErNordiskStatsborgerTidslinje,
                            datoForBeskjæringAvFom = datoForBeskjæringAvFom,
                        )

                    if (nyeLovligOppholdVilkårResultat.isNotEmpty()) {
                        personResultat.vilkårResultater.removeIf { it.vilkårType == LOVLIG_OPPHOLD }
                        personResultat.vilkårResultater.addAll(nyeLovligOppholdVilkårResultat)
                    } else {
                        personResultat.settVilkårTilIkkeVurdert(vilkårType = LOVLIG_OPPHOLD, årsak = "Fant ikke tilstrekkelig grunnlag i registrene for å vurdere lovlig opphold.")
                    }
                } catch (exception: Exception) {
                    secureLogger.warn("Preutfylling av lovlig opphold feilet for aktør ${personResultat.aktør.aktørId} i behandling ${vilkårsvurdering.behandling.id}, fortsetter med neste person", exception)
                    personResultat.settVilkårTilIkkeVurdert(vilkårType = LOVLIG_OPPHOLD, årsak = PREUTFYLLING_FEILET_ÅRSAK)
                }
            }
    }

    private fun genererLovligOppholdVilkårResultat(
        personResultat: PersonResultat,
        person: Person,
        søkerErEøsBorgerOgHarArbeidsforholdTidslinje: Tidslinje<Boolean>,
        søkerErNordiskStatsborgerTidslinje: Tidslinje<Boolean>,
        datoForBeskjæringAvFom: LocalDate,
    ): Set<VilkårResultat> {
        val erNordiskStatsborgerTidslinje = lagErNordiskStatsborgerTidslinje(person.statsborgerskap)
        val harOppholdstillatelseTidslinje = lagHarOppholdstillatelseTidslinje(person.opphold)

        val harLovligOppholdTidslinje =
            erNordiskStatsborgerTidslinje
                .kombinerMed(søkerErEøsBorgerOgHarArbeidsforholdTidslinje, harOppholdstillatelseTidslinje) { erNordisk, erEØSBorgerOgArbeidsforhold, harOppholdstillatelse ->
                    when {
                        erNordisk == true -> OppfyltDelvilkår("- Norsk/nordisk statsborgerskap.")
                        erEØSBorgerOgArbeidsforhold == true -> OppfyltDelvilkår("- EØS-borger og har arbeidsforhold i Norge.", begrunnelseForManuellKontroll = INFORMASJON_OM_ARBEIDSFORHOLD)
                        harOppholdstillatelse == true -> OppfyltDelvilkår("- Har gyldig oppholdstillatelse i Norge.", begrunnelseForManuellKontroll = INFORMASJON_OM_OPPHOLDSTILLATELSE)
                        else -> IkkeOppfyltDelvilkår()
                    }
                }.let { lovligOppholdTidslinje ->
                    if (person.type == PersonType.BARN) {
                        lovligOppholdTidslinje.arvLovligOppholdFraNordiskSøkerForEøsBarn(person, søkerErNordiskStatsborgerTidslinje)
                    } else {
                        lovligOppholdTidslinje
                    }
                }.trimVenstre(Verdi(IkkeOppfyltDelvilkår()))
                .beskjærFraOgMed(datoForBeskjæringAvFom)

        return harLovligOppholdTidslinje
            .tilPerioderIkkeNull()
            .map { periode ->
                VilkårResultat(
                    personResultat = personResultat,
                    erAutomatiskVurdert = true,
                    resultat = periode.verdi.tilResultat(),
                    vilkårType = LOVLIG_OPPHOLD,
                    periodeFom = periode.fom,
                    periodeTom = periode.tom,
                    begrunnelse = PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT + periode.verdi.begrunnelse,
                    sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
                    begrunnelseForManuellKontroll = periode.verdi.begrunnelseForManuellKontroll,
                    erOpprinneligPreutfyltIBehandling = personResultat.vilkårsvurdering.behandling.id,
                )
            }.toSet()
    }

    /**
     * EØS-barn arver lovlig opphold fra søker som er norsk/nordisk statsborger. Barnet får oppfylt i perioder der det
     * selv ikke har lovlig opphold, men er EØS-borger og søker er norsk/nordisk statsborger.
     */
    private fun Tidslinje<Delvilkår>.arvLovligOppholdFraNordiskSøkerForEøsBarn(
        barn: Person,
        søkerErNordiskStatsborgerTidslinje: Tidslinje<Boolean>,
    ): Tidslinje<Delvilkår> =
        kombinerMed(lagErEøsBorgerTidslinje(barn.statsborgerskap), søkerErNordiskStatsborgerTidslinje) { lovligOpphold, erEøsBorger, søkerErNordisk ->
            val skalArveLovligOpphold = lovligOpphold !is OppfyltDelvilkår && erEøsBorger == true && søkerErNordisk == true
            if (skalArveLovligOpphold) OppfyltDelvilkår("- EØS-borger og søker har norsk/nordisk statsborgerskap.") else lovligOpphold
        }

    private fun lagSøkerErNordiskStatsborgerTidslinje(
        søker: Person,
        behandlingId: Long,
    ): Tidslinje<Boolean> =
        try {
            lagErNordiskStatsborgerTidslinje(søker.statsborgerskap)
        } catch (exception: Exception) {
            secureLogger.warn("Klarte ikke å lage tidslinje for nordisk statsborgerskap for søker ${søker.aktør.aktørId} i behandling $behandlingId, EØS-barn arver ikke lovlig opphold", exception)
            tomTidslinje()
        }

    private fun finnDatoForBeskjæringAvFom(
        person: Person,
        personopplysningGrunnlag: PersonopplysningGrunnlag,
    ): LocalDate =
        maxOf(
            personopplysningGrunnlag.eldsteBarnSinFødselsdato ?: PRAKTISK_TIDLIGSTE_DAG,
            person.fødselsdato,
        )

    private fun lagErEøsBorgerOgHarArbeidsforholdTidslinje(
        person: Person,
    ): Tidslinje<Boolean> {
        val erEøsBorgerTidslinje = lagErEøsBorgerTidslinje(person.statsborgerskap)
        val harArbeidsforholdTidslinje = lagHarArbeidsforholdTidslinje(person.arbeidsforhold)

        return erEøsBorgerTidslinje
            .kombinerMed(harArbeidsforholdTidslinje) { erEØSBorger, harArbeidsforhold ->
                erEØSBorger == true && harArbeidsforhold == true
            }
    }

    private fun lagErEøsBorgerTidslinje(alleStatsborgerskap: List<GrStatsborgerskap>): Tidslinje<Boolean> =
        alleStatsborgerskap
            .map { statsborgerskap ->
                Periode(
                    verdi = statsborgerskap.medlemskap == Medlemskap.EØS,
                    fom = statsborgerskap.gyldigPeriode?.fom,
                    tom = statsborgerskap.gyldigPeriode?.tom,
                ).tilTidslinje()
            }.kombiner { erEøsBorger -> erEøsBorger.any { it } }

    private fun lagHarArbeidsforholdTidslinje(
        arbeidsforhold: List<GrArbeidsforhold>,
    ): Tidslinje<Boolean> =
        arbeidsforhold
            .mapNotNull { it.periode }
            .map {
                Periode(
                    verdi = true,
                    fom = it.fom,
                    tom = it.tom?.takeIf { it.isSameOrBefore(LocalDate.now()) },
                ).tilTidslinje()
            }.kombiner { it.any() }

    private fun lagHarOppholdstillatelseTidslinje(
        oppholdstillatelse: List<GrOpphold>,
    ): Tidslinje<Boolean> =
        oppholdstillatelse
            .filter { it.type in setOf(PERMANENT, MIDLERTIDIG) && it.gyldigPeriode?.fom != null }
            .map {
                Periode(
                    verdi = true,
                    fom = it.gyldigPeriode?.fom,
                    tom = it.gyldigPeriode?.tom?.takeIf { tom -> tom.isSameOrBefore(LocalDate.now()) },
                )
            }.slåSammenPerioderInnenforSammeMåned()
            .map { it.tilTidslinje() }
            .kombiner { it.any() }
}

/**
 * Slår sammen perioder som overlapper eller har mellomrom innenfor samme måned.
 * F.eks. 14.feb→16.feb + 19.feb→28.feb → 14.feb→28.feb
 */
internal fun List<Periode<Boolean>>.slåSammenPerioderInnenforSammeMåned(): List<Periode<Boolean>> =
    sortedBy { it.fom }.fold(emptyList()) { acc, periode ->
        val forrigePeriode = acc.lastOrNull()
        val forrigePeriodeTom = forrigePeriode?.tom
        val dennePeriodeFom = periode.fom
        val kanSlåsSammen = forrigePeriode != null && (forrigePeriodeTom == null || dennePeriodeFom == null || dennePeriodeFom.toYearMonth() <= forrigePeriodeTom.toYearMonth())

        if (kanSlåsSammen) {
            val nyTom = forrigePeriode.tom?.let { forrigePeriodeTom -> periode.tom?.let { dennePeriodeTom -> maxOf(forrigePeriodeTom, dennePeriodeTom) } }

            acc.dropLast(1) + Periode(verdi = true, fom = forrigePeriode.fom, tom = nyTom)
        } else {
            acc + periode
        }
    }
