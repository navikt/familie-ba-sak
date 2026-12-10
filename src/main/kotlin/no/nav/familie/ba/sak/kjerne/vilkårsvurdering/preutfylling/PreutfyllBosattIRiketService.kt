package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import no.nav.familie.ba.sak.common.secureLogger
import no.nav.familie.ba.sak.config.featureToggle.FeatureToggleService
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.vilkårsvurdering.utfall.VilkårIkkeOppfyltÅrsak
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.vilkårsvurdering.utfall.VilkårKanskjeOppfyltÅrsak
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Medlemskap
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Person
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.adresser.Adresser
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.statsborgerskap.iUkraina
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.statsborgerskap.lagNordiskEllerEØSStatsborgerskapTidslinje
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.tilPerson
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.søknad.Søknad
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår.BOSATT_I_RIKET
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLLING_FEILET_ÅRSAK
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.UKRAINSK_STATSBORGERSKAP_ÅRSAK
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.MIDLERTIDIG
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.PERMANENT
import no.nav.familie.tidslinje.Periode
import no.nav.familie.tidslinje.Tidslinje
import no.nav.familie.tidslinje.omfatter
import no.nav.familie.tidslinje.tilTidslinje
import no.nav.familie.tidslinje.utvidelser.beskjærFraOgMed
import no.nav.familie.tidslinje.utvidelser.kombinerMed
import no.nav.familie.tidslinje.utvidelser.slåSammenLikePerioder
import no.nav.familie.tidslinje.utvidelser.tilPerioder
import no.nav.familie.tidslinje.utvidelser.tilPerioderIkkeNull
import org.springframework.stereotype.Service
import java.time.LocalDate

@Service
class PreutfyllBosattIRiketService(
    private val persongrunnlagService: PersongrunnlagService,
    private val featureToggleService: FeatureToggleService,
) {
    fun preutfyllBosattIRiket(
        vilkårsvurdering: Vilkårsvurdering,
        aktørerVilkårSkalPreutfyllesFor: List<Aktør>,
        digitalSøknad: Søknad?,
    ) {
        val behandling = vilkårsvurdering.behandling

        val personopplysningGrunnlag = persongrunnlagService.hentAktivThrows(behandling.id)

        vilkårsvurdering.personResultater
            .filter { it.aktør in aktørerVilkårSkalPreutfyllesFor }
            .forEach { personResultat ->
                try {
                    val person = personResultat.aktør.tilPerson(personopplysningGrunnlag)
                    if (person.statsborgerskap.iUkraina()) {
                        personResultat.settVilkårTilIkkeVurdert(vilkårType = BOSATT_I_RIKET, årsak = UKRAINSK_STATSBORGERSKAP_ÅRSAK)
                        return@forEach
                    }

                    val erBosattINorgeEllerPåSvalbardTidslinje = Adresser.opprettFra(person).lagErBosattINorgeEllerSvalbardTidslinje().slåSammenLikePerioder()
                    if (harMotstridendeOpplysninger(person, erBosattINorgeEllerPåSvalbardTidslinje, digitalSøknad)) {
                        personResultat.vilkårResultater.removeIf { it.vilkårType == BOSATT_I_RIKET }
                        personResultat.vilkårResultater.add(lagMotstridendeOpplysningerVilkårResultat(personResultat))
                        return@forEach
                    }

                    val datoForBeskjæringAvFom =
                        if (person.type == PersonType.SØKER) {
                            personopplysningGrunnlag.eldsteBarnSinFødselsdato ?: person.fødselsdato
                        } else {
                            person.fødselsdato
                        }

                    val nyeBosattIRiketVilkårResultater =
                        genererBosattIRiketVilkårResultat(
                            personResultat = personResultat,
                            datoForBeskjæringAvFom = datoForBeskjæringAvFom,
                            person = person,
                            erBosattINorgeEllerPåSvalbardTidslinje = erBosattINorgeEllerPåSvalbardTidslinje,
                            digitalSøknad = digitalSøknad,
                        )

                    if (nyeBosattIRiketVilkårResultater.isNotEmpty()) {
                        personResultat.vilkårResultater.removeIf { it.vilkårType == BOSATT_I_RIKET }
                        personResultat.vilkårResultater.addAll(nyeBosattIRiketVilkårResultater)
                    }
                } catch (exception: Exception) {
                    secureLogger.warn("Preutfylling av bosatt i riket feilet for aktør ${personResultat.aktør.aktørId} i behandling ${behandling.id}", exception)
                    personResultat.settVilkårTilIkkeVurdert(vilkårType = BOSATT_I_RIKET, årsak = PREUTFYLLING_FEILET_ÅRSAK)
                }
            }
    }

    private fun harMotstridendeOpplysninger(
        person: Person,
        erBosattINorgeEllerPåSvalbardTidslinje: Tidslinje<Boolean>,
        digitalSøknad: Søknad?,
    ): Boolean {
        if (digitalSøknad == null) return false

        val svarOmSammenhengendeOpphold =
            when (person.type) {
                PersonType.SØKER -> {
                    digitalSøknad.søker.harOppholdtSegSammenhengendeINorgeSiste12Mnd
                }

                PersonType.BARN -> {
                    digitalSøknad.barn
                        .find { person.aktør.harIdent(it.fnr) }
                        ?.harOppholdtSegUtenforNorgeSiste12Mnd
                        ?.not()
                }

                else -> {
                    null
                }
            } ?: return false

        val bosattPeriodeNå = finnSammenhengendeBosattPeriodeNå(erBosattINorgeEllerPåSvalbardTidslinje)
        val registerViserSammenhengendeOpphold =
            when {
                person.type == PersonType.BARN &&
                    bosattPeriodeNå?.fom?.let { it <= person.fødselsdato } == true &&
                    person.fødselsdato.isAfter(LocalDate.now().minusMonths(12)) -> true

                else -> bosattPeriodeNå?.fom?.let { harMerEnn12Måneder(it, LocalDate.now()) } ?: false
            }

        return svarOmSammenhengendeOpphold != registerViserSammenhengendeOpphold
    }

    private fun finnSammenhengendeBosattPeriodeNå(erBosattINorgeEllerPåSvalbardTidslinje: Tidslinje<Boolean>): Periode<Boolean?>? {
        val iDag = LocalDate.now()
        return erBosattINorgeEllerPåSvalbardTidslinje
            .slåSammenLikePerioder()
            .tilPerioder()
            .firstOrNull { it.verdi == true && it.omfatter(iDag) }
    }

    private fun lagMotstridendeOpplysningerVilkårResultat(personResultat: PersonResultat): VilkårResultat =
        VilkårResultat(
            personResultat = personResultat,
            erAutomatiskVurdert = false,
            resultat = Resultat.IKKE_VURDERT,
            vilkårType = BOSATT_I_RIKET,
            begrunnelse = "Opplysninger i søknad og registeropplysninger er motstridende",
            sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
            erOpprinneligPreutfyltIBehandling = personResultat.vilkårsvurdering.behandling.id,
        )

    private fun lagJaPlanleggerUtenBostedsperiodeVilkårResultat(
        personResultat: PersonResultat,
        periodeFom: LocalDate? = null,
        periodeTom: LocalDate? = null,
    ): VilkårResultat =
        VilkårResultat(
            personResultat = personResultat,
            erAutomatiskVurdert = false,
            resultat = Resultat.IKKE_VURDERT,
            vilkårType = BOSATT_I_RIKET,
            periodeFom = periodeFom,
            periodeTom = periodeTom,
            begrunnelse = "$IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Personen har oppgitt at hen planlegger å bo i Norge i minst 12 måneder, men registeropplysningene viser ingen gjeldende bostedsperiode i Norge.",
            sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
            erOpprinneligPreutfyltIBehandling = personResultat.vilkårsvurdering.behandling.id,
        )

    private fun genererBosattIRiketVilkårResultat(
        personResultat: PersonResultat,
        datoForBeskjæringAvFom: LocalDate,
        person: Person,
        erBosattINorgeEllerPåSvalbardTidslinje: Tidslinje<Boolean>,
        digitalSøknad: Søknad?,
    ): Set<VilkårResultat> {
        val planleggerÅBoINorge = digitalSøknad?.let { erOppgittAtPlanleggerÅBoINorge12Måneder(it, personResultat) }
        val iDag = LocalDate.now()
        val harHistoriskEllerGjeldendeBosattPeriode =
            erBosattINorgeEllerPåSvalbardTidslinje
                .tilPerioder()
                .any { periode -> periode.verdi == true && periode.fom?.let { !it.isAfter(iDag) } == true }
        if (planleggerÅBoINorge == true && !harHistoriskEllerGjeldendeBosattPeriode) {
            return setOf(lagJaPlanleggerUtenBostedsperiodeVilkårResultat(personResultat))
        }

        val adresserForPerson = Adresser.opprettFra(person)

        val statsborgerskapTidslinje = lagNordiskEllerEØSStatsborgerskapTidslinje(person.statsborgerskap)

        val erNordiskEllerEØSStatsborgerOgBosattINorgeTidslinje =
            statsborgerskapTidslinje.kombinerMed(erBosattINorgeEllerPåSvalbardTidslinje) { medlemskap, erBosattINorge ->
                when {
                    medlemskap == Medlemskap.NORDEN && erBosattINorge == true -> OppfyltDelvilkår(begrunnelse = "- Norsk/nordisk statsborgerskap")
                    medlemskap == Medlemskap.EØS && erBosattINorge == true -> OppfyltDelvilkår(begrunnelse = "- EØS-statsborgerskap")
                    else -> IkkeOppfyltDelvilkår()
                }
            }

        val erØvrigeKravForBosattIRiketOppfyltTidslinje =
            lagErØvrigeKravForBosattIRiketOppfyltTidslinje(
                erBosattINorgeEllerPåSvalbardTidslinje = erBosattINorgeEllerPåSvalbardTidslinje,
                person = person,
                digitalSøknad = digitalSøknad,
                planleggerÅBoINorge = planleggerÅBoINorge,
            )

        val førsteBosattINorgeDato =
            erBosattINorgeEllerPåSvalbardTidslinje
                .tilPerioder()
                .filter { it.verdi == true }
                .minOfOrNull { it.fom ?: LocalDate.MIN }
                ?: datoForBeskjæringAvFom

        return erNordiskEllerEØSStatsborgerOgBosattINorgeTidslinje
            .kombinerMed(erØvrigeKravForBosattIRiketOppfyltTidslinje) { erNordiskEllerEØSOgBosatt, erØvrigeKravOppfylt ->
                when {
                    planleggerÅBoINorge == false -> {
                        IkkeOppfyltDelvilkår(
                            begrunnelse = "- Personen har oppgitt i søknaden at hen ikke planlegger å bo i Norge i minst 12 måneder.",
                        )
                    }

                    erNordiskEllerEØSOgBosatt is OppfyltDelvilkår -> {
                        erNordiskEllerEØSOgBosatt
                    }

                    erØvrigeKravOppfylt is OppfyltDelvilkår || erØvrigeKravOppfylt is IkkeVurdertVilkår -> {
                        erØvrigeKravOppfylt
                    }

                    else -> {
                        IkkeOppfyltDelvilkår(evalueringÅrsaker = (erNordiskEllerEØSOgBosatt?.evalueringÅrsaker.orEmpty() + erØvrigeKravOppfylt?.evalueringÅrsaker.orEmpty()))
                    }
                }
            }.vurderFinnmarkOgSvalbardtillegg(adresserForPerson)
            .beskjærFraOgMed(maxOf(datoForBeskjæringAvFom, førsteBosattINorgeDato))
            .tilPerioderIkkeNull()
            .tilBosattIRiketVilkårResultater(personResultat)
            .let { resultater ->
                val harPeriodeSomOmfatterIDag =
                    resultater.any {
                        (it.periodeFom?.isAfter(iDag) != true) && (it.periodeTom?.isBefore(iDag) != true)
                    }
                if (planleggerÅBoINorge == true && !harPeriodeSomOmfatterIDag) {
                    val forrigeTom = resultater.mapNotNull { it.periodeTom }.filter { it.isBefore(iDag) }.maxOrNull()
                    val nesteFom = resultater.mapNotNull { it.periodeFom }.filter { it.isAfter(iDag) }.minOrNull()
                    resultater +
                        lagJaPlanleggerUtenBostedsperiodeVilkårResultat(
                            personResultat = personResultat,
                            periodeFom = maxOf(datoForBeskjæringAvFom, forrigeTom?.plusDays(1) ?: iDag),
                            periodeTom = nesteFom?.minusDays(1),
                        )
                } else {
                    resultater
                }
            }
    }

    private fun lagErØvrigeKravForBosattIRiketOppfyltTidslinje(
        erBosattINorgeEllerPåSvalbardTidslinje: Tidslinje<Boolean>,
        person: Person,
        digitalSøknad: Søknad?,
        planleggerÅBoINorge: Boolean?,
    ): Tidslinje<Delvilkår> =
        erBosattINorgeEllerPåSvalbardTidslinje
            .tilPerioder()
            .map { erBosattINorgePeriode ->
                Periode(
                    verdi =
                        when (erBosattINorgePeriode.verdi) {
                            true -> {
                                sjekkØvrigeKravForPeriode(erBosattINorgePeriode, person, digitalSøknad, planleggerÅBoINorge)
                            }

                            else -> {
                                if (erBosattINorgePeriode.omfatter(LocalDate.now()) && planleggerÅBoINorge == true) {
                                    IkkeVurdertVilkår(
                                        begrunnelse = "- Personen har oppgitt at hen planlegger å bo i Norge i minst 12 måneder, men registeropplysningene viser ingen gjeldende bostedsperiode i Norge.",
                                        evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND),
                                    )
                                } else {
                                    IkkeOppfyltDelvilkår(evalueringÅrsaker = setOf(VilkårIkkeOppfyltÅrsak.BOR_IKKE_I_RIKET))
                                }
                            }
                        },
                    fom = erBosattINorgePeriode.fom,
                    tom = erBosattINorgePeriode.tom,
                )
            }.tilTidslinje()

    private fun sjekkØvrigeKravForPeriode(
        erBosattINorgePeriode: Periode<Boolean?>,
        person: Person,
        digitalSøknad: Søknad?,
        planleggerÅBoINorge: Boolean?,
    ): Delvilkår {
        val erBosattNå = erBosattINorgePeriode.omfatter(LocalDate.now())
        return when {
            erAdressePeriodeMerEnn12Måneder(erBosattINorgePeriode) -> {
                OppfyltDelvilkår("- Norsk bostedsadresse i mer enn 12 måneder.")
            }

            erBosattINorgePeriode.omfatter(person.fødselsdato) -> {
                OppfyltDelvilkår("- Bosatt i Norge siden fødsel.")
            }

            erBosattNå && planleggerÅBoINorge == true && erBosattINorgeNåOgHarOppholdstillatelseIMerEnn12Måneder(erBosattINorgePeriode, person) -> {
                OppfyltDelvilkår("- Norsk bostedsadresse og gyldig oppholdstillatelse i mer enn 12 måneder.", INFORMASJON_OM_OPPHOLDSTILLATELSE)
            }

            erBosattNå && planleggerÅBoINorge == true -> {
                IkkeVurdertVilkår(
                    begrunnelse = "- Personen har oppgitt at hen planlegger å bo i Norge i minst 12 måneder, men registeropplysningene gir ikke grunnlag for å oppfylle vilkåret.",
                    evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND),
                )
            }

            digitalSøknad == null -> {
                IkkeVurdertVilkår(
                    begrunnelse = "- Personen har hatt norsk bostedsadresse i 12 måneder eller mindre. Det finnes ingen digital søknad som viser om personen planlegger å bo i Norge i minst 12 måneder.",
                    evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND),
                )
            }

            erBosattNå && planleggerÅBoINorge == null -> {
                IkkeVurdertVilkår(
                    begrunnelse = "- Søknaden mangler svar på om personen planlegger å bo i Norge i minst 12 måneder.",
                    evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND),
                )
            }

            else -> {
                IkkeOppfyltDelvilkår(evalueringÅrsaker = setOf(VilkårIkkeOppfyltÅrsak.HAR_IKKE_BODD_I_RIKET_12_MND))
            }
        }
    }

    private fun erAdressePeriodeMerEnn12Måneder(periode: Periode<Boolean?>): Boolean {
        val fom = periode.fom ?: return false
        val iDag = LocalDate.now()
        if (fom.isAfter(iDag)) return false
        val effektivTom = minOf(periode.tom ?: iDag, iDag)
        return harMerEnn12Måneder(fom, effektivTom)
    }

    private fun harMerEnn12Måneder(
        fom: LocalDate,
        tom: LocalDate,
    ): Boolean = tom.isAfter(fom.plusMonths(12))

    private fun erBosattINorgeNåOgHarOppholdstillatelseIMerEnn12Måneder(
        erBosattINorgePeriode: Periode<Boolean?>,
        person: Person,
    ): Boolean =
        person.opphold
            .filter { it.type in setOf(PERMANENT, MIDLERTIDIG) && it.gyldigPeriode?.fom != null }
            .map {
                Periode(
                    verdi = true,
                    fom = it.gyldigPeriode?.fom,
                    tom = it.gyldigPeriode?.tom,
                )
            }.slåSammenPerioderInnenforSammeMåned()
            .filter { periode ->
                periode.omfatter(LocalDate.now()) && periode.fom?.let { fom -> !fom.isAfter(LocalDate.now()) } == true
            }.any { oppholdstillatelse ->
                val fom = oppholdstillatelse.fom
                val tom = oppholdstillatelse.tom
                val bostedsperiodeFom = erBosattINorgePeriode.fom
                fom != null &&
                    bostedsperiodeFom != null &&
                    (tom == null || harMerEnn12Måneder(fom, tom)) &&
                    (tom == null || harMerEnn12Måneder(bostedsperiodeFom, tom))
            }

    private fun erOppgittAtPlanleggerÅBoINorge12Måneder(
        digitalSøknad: Søknad,
        personResultat: PersonResultat,
    ): Boolean? =
        if (personResultat.erSøkersResultater()) {
            digitalSøknad.søker.planleggerÅBoINorge12Mnd
        } else {
            digitalSøknad.barn.find { personResultat.aktør.harIdent(it.fnr) }?.planleggerÅBoINorge12Mnd
        }
}
