package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.common.secureLogger
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat.IKKE_VURDERT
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
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.MOTSTRID_MELLOM_SØKNAD_OG_REGISTEROPPLYSNINGER
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLLING_FEILET_ÅRSAK
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.UKRAINSK_STATSBORGERSKAP_ÅRSAK
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.MIDLERTIDIG
import no.nav.familie.kontrakter.felles.personopplysning.OPPHOLDSTILLATELSE.PERMANENT
import no.nav.familie.tidslinje.Periode
import no.nav.familie.tidslinje.Tidslinje
import no.nav.familie.tidslinje.omfatter
import no.nav.familie.tidslinje.tilTidslinje
import no.nav.familie.tidslinje.utvidelser.beskjærFraOgMed
import no.nav.familie.tidslinje.utvidelser.erMinst12Måneder
import no.nav.familie.tidslinje.utvidelser.filtrer
import no.nav.familie.tidslinje.utvidelser.kombinerMed
import no.nav.familie.tidslinje.utvidelser.slåSammenLikePerioder
import no.nav.familie.tidslinje.utvidelser.tilPerioder
import no.nav.familie.tidslinje.utvidelser.tilPerioderIkkeNull
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.temporal.ChronoUnit.MONTHS

@Service
class PreutfyllBosattIRiketService(
    private val persongrunnlagService: PersongrunnlagService,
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
                    val ikkeVurdertVilkårPgaMotstridendeDataISøknadOgRegisteropplysninger =
                        lagIkkeVurdertVilkårVedMotstridendeDataISøknadOgRegisteropplysninger(personResultat, person, digitalSøknad)

                    if (ikkeVurdertVilkårPgaMotstridendeDataISøknadOgRegisteropplysninger != null) {
                        personResultat.vilkårResultater.removeIf { it.vilkårType == BOSATT_I_RIKET }
                        personResultat.vilkårResultater.add(ikkeVurdertVilkårPgaMotstridendeDataISøknadOgRegisteropplysninger)
                        return@forEach
                    }

                    if (person.statsborgerskap.iUkraina()) {
                        personResultat.settVilkårTilIkkeVurdert(vilkårType = BOSATT_I_RIKET, årsak = UKRAINSK_STATSBORGERSKAP_ÅRSAK)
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

    private fun lagIkkeVurdertVilkårVedMotstridendeDataISøknadOgRegisteropplysninger(
        personResultat: PersonResultat,
        person: Person,
        digitalSøknad: Søknad?,
    ): VilkårResultat? {
        if (digitalSøknad == null) return null

        val personHarOppgittMerEnn12MndOppholdINorgeISøknad =
            when (person.type) {
                PersonType.SØKER -> {
                    digitalSøknad.søker.harOppholdtSegSammenhengendeINorgeSiste12Mnd
                }

                PersonType.BARN -> {
                    digitalSøknad.barn
                        .find { person.aktør.harIdent(it.fnr) }
                        ?.harOppholdtSegUtenforNorgeSiste12Mnd
                        ?.not()
                        ?: throw Feil("Fant ikke forventet svar i søknaden")
                }

                PersonType.ANNENPART -> {
                    return null
                }
            }

        val nå = LocalDate.now()
        val nåværendeBosattPeriode =
            Adresser
                .opprettFra(person)
                .lagErBosattINorgeEllerSvalbardTidslinje()
                .slåSammenLikePerioder()
                .tilPerioder()
                .firstOrNull { it.verdi == true && it.omfatter(nå) }

        val harVærtBosattSammenhengendeMerEnn12Måneder =
            nåværendeBosattPeriode?.fom?.let { nå.isAfter(it.plusMonths(12)) } == true

        val barnUnder12MånederHarVærtBosattSidenFødsel =
            person.type == PersonType.BARN &&
                person.fødselsdato.until(nå, MONTHS) <= 12 &&
                nåværendeBosattPeriode?.omfatter(person.fødselsdato) == true

        val bosattIMerEnn12MånederEllerSidenFødsel = harVærtBosattSammenhengendeMerEnn12Måneder || barnUnder12MånederHarVærtBosattSidenFødsel

        if (personHarOppgittMerEnn12MndOppholdINorgeISøknad == bosattIMerEnn12MånederEllerSidenFødsel) return null

        return VilkårResultat(
            personResultat = personResultat,
            erAutomatiskVurdert = false,
            resultat = IKKE_VURDERT,
            vilkårType = BOSATT_I_RIKET,
            begrunnelse = "Opplysninger i søknad og registeropplysninger er motstridende",
            sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
            erOpprinneligPreutfyltIBehandling = personResultat.vilkårsvurdering.behandling.id,
            begrunnelseForManuellKontroll = MOTSTRID_MELLOM_SØKNAD_OG_REGISTEROPPLYSNINGER,
        )
    }

    private fun genererBosattIRiketVilkårResultat(
        personResultat: PersonResultat,
        datoForBeskjæringAvFom: LocalDate,
        person: Person,
        digitalSøknad: Søknad?,
    ): Set<VilkårResultat> {
        val adresserForPerson = Adresser.opprettFra(person)

        val statsborgerskapTidslinje = lagNordiskEllerEØSStatsborgerskapTidslinje(person.statsborgerskap)

        val erBosattINorgeEllerPåSvalbardTidslinje = adresserForPerson.lagErBosattINorgeEllerSvalbardTidslinje()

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
                personResultat = personResultat,
                person = person,
                digitalSøknad = digitalSøknad,
            )

        val førsteBosattINorgeDato = erBosattINorgeEllerPåSvalbardTidslinje.filtrer { it == true }.startsTidspunkt

        return erNordiskEllerEØSStatsborgerOgBosattINorgeTidslinje
            .kombinerMed(erØvrigeKravForBosattIRiketOppfyltTidslinje) { erNordiskEllerEØSOgBosatt, erØvrigeKravOppfylt ->
                when {
                    erNordiskEllerEØSOgBosatt is OppfyltDelvilkår -> erNordiskEllerEØSOgBosatt
                    erØvrigeKravOppfylt is OppfyltDelvilkår || erØvrigeKravOppfylt is IkkeVurdertVilkår -> erØvrigeKravOppfylt
                    else -> IkkeOppfyltDelvilkår(evalueringÅrsaker = (erNordiskEllerEØSOgBosatt?.evalueringÅrsaker.orEmpty() + erØvrigeKravOppfylt?.evalueringÅrsaker.orEmpty()))
                }
            }.vurderFinnmarkOgSvalbardtillegg(adresserForPerson)
            .beskjærFraOgMed(maxOf(datoForBeskjæringAvFom, førsteBosattINorgeDato))
            .tilPerioderIkkeNull()
            .tilBosattIRiketVilkårResultater(personResultat)
    }

    private fun lagErØvrigeKravForBosattIRiketOppfyltTidslinje(
        erBosattINorgeEllerPåSvalbardTidslinje: Tidslinje<Boolean>,
        personResultat: PersonResultat,
        person: Person,
        digitalSøknad: Søknad?,
    ): Tidslinje<Delvilkår> =
        erBosattINorgeEllerPåSvalbardTidslinje
            .tilPerioder()
            .map { erBosattINorgePeriode ->
                Periode(
                    verdi =
                        when (erBosattINorgePeriode.verdi) {
                            true -> sjekkØvrigeKravForPeriode(erBosattINorgePeriode, personResultat, person, digitalSøknad)
                            else -> IkkeOppfyltDelvilkår(evalueringÅrsaker = setOf(VilkårIkkeOppfyltÅrsak.BOR_IKKE_I_RIKET))
                        },
                    fom = erBosattINorgePeriode.fom,
                    tom = erBosattINorgePeriode.tom,
                )
            }.tilTidslinje()

    private fun sjekkØvrigeKravForPeriode(
        erBosattINorgePeriode: Periode<Boolean?>,
        personResultat: PersonResultat,
        person: Person,
        digitalSøknad: Søknad?,
    ): Delvilkår =
        when {
            erBosattINorgePeriode.erMinst12Måneder() -> {
                OppfyltDelvilkår("- Norsk bostedsadresse i minst 12 måneder.")
            }

            erBosattINorgePeriode.omfatter(person.fødselsdato) -> {
                OppfyltDelvilkår("- Bosatt i Norge siden fødsel.")
            }

            digitalSøknad == null -> {
                IkkeVurdertVilkår(
                    begrunnelse = "- Personen har hatt norsk bostedsadresse i under 12 måneder, og det finnes ingen digital søknad som viser om personen planlegger å bo i Norge i minst 12 måneder.",
                    evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND),
                )
            }

            erOppgittAtPlanleggerÅBoINorge12Måneder(digitalSøknad, personResultat) -> {
                if (erBosattINorgeNåOgHarOppholdstillatelseIMerEnn12Måneder(erBosattINorgePeriode, person)) {
                    OppfyltDelvilkår("- Norsk bostedsadresse og gyldig oppholdstillatelse i mer enn 12 måneder.", INFORMASJON_OM_OPPHOLDSTILLATELSE)
                } else {
                    IkkeVurdertVilkår(
                        begrunnelse = "- Personen planlegger å bo i Norge i minst 12 måneder, men bosted og oppholdstillatelse gir ikke grunnlag for å oppfylle vilkåret.",
                        evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND),
                    )
                }
            }

            else -> {
                IkkeOppfyltDelvilkår(evalueringÅrsaker = setOf(VilkårIkkeOppfyltÅrsak.HAR_IKKE_BODD_I_RIKET_12_MND))
            }
        }

    private fun erBosattINorgeNåOgHarOppholdstillatelseIMerEnn12Måneder(
        erBosattINorgePeriode: Periode<Boolean?>,
        person: Person,
    ): Boolean =
        erBosattINorgePeriode.omfatter(LocalDate.now()) &&
            person.opphold
                .filter { it.type in setOf(PERMANENT, MIDLERTIDIG) && it.gyldigPeriode?.fom != null }
                .map {
                    Periode(
                        verdi = true,
                        fom = it.gyldigPeriode?.fom,
                        tom = it.gyldigPeriode?.tom,
                    )
                }.slåSammenPerioderInnenforSammeMåned()
                .filter { it.omfatter(LocalDate.now()) }
                .any { oppholdstillatelse ->
                    val fom = oppholdstillatelse.fom
                    val tom = oppholdstillatelse.tom
                    fom != null &&
                        (
                            tom == null ||
                                (
                                    tom.isAfter(fom.plusMonths(12)) &&
                                        erBosattINorgePeriode.fom?.let { bosattFom -> tom.isAfter(bosattFom.plusMonths(12)) } == true
                                )
                        )
                }

    private fun erOppgittAtPlanleggerÅBoINorge12Måneder(
        digitalSøknad: Søknad,
        personResultat: PersonResultat,
    ): Boolean =
        if (personResultat.erSøkersResultater()) {
            digitalSøknad.søker.planleggerÅBoINorge12Mnd
        } else {
            digitalSøknad.barn.find { personResultat.aktør.harIdent(it.fnr) }?.planleggerÅBoINorge12Mnd ?: false
        }
}
