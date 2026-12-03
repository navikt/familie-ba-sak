package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import no.nav.familie.ba.sak.common.secureLogger
import no.nav.familie.ba.sak.config.featureToggle.FeatureToggle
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
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_FRA_SØKNAD
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_OPPHOLDSTILLATELSE
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.SØKER_HAR_OPPGITT_AT_BARNET_HAR_OPPHOLDT_SEG_UTENFOR_NORGE
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.SØKER_HAR_OPPGITT_AT_SØKER_IKKE_HAR_OPPHOLDT_SEG_SAMMENHENGENDE_I_NORGE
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
import no.nav.familie.tidslinje.utvidelser.erMinst12Måneder
import no.nav.familie.tidslinje.utvidelser.filtrer
import no.nav.familie.tidslinje.utvidelser.kombinerMed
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
                    val ikkeVurdertBosattIRiketPgaOppholdUtenforNorge = lagIkkeVurdertBosattIRiketHvisOppgittOppholdUtenforNorge(personResultat, person, digitalSøknad)
                    if (ikkeVurdertBosattIRiketPgaOppholdUtenforNorge != null) {
                        personResultat.vilkårResultater.removeIf { it.vilkårType == BOSATT_I_RIKET }
                        personResultat.vilkårResultater.add(ikkeVurdertBosattIRiketPgaOppholdUtenforNorge)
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

    private fun lagIkkeVurdertBosattIRiketHvisOppgittOppholdUtenforNorge(
        personResultat: PersonResultat,
        person: Person,
        digitalSøknad: Søknad?,
    ): VilkårResultat? =
        when {
            person.type == PersonType.SØKER && digitalSøknad?.søker?.harOppholdtSegSammenhengendeINorgeSiste12Mnd == false -> {
                lagIkkeVurdertBosattIRiketVilkårResultat(
                    personResultat = personResultat,
                    begrunnelseForManuellKontroll = SØKER_HAR_OPPGITT_AT_SØKER_IKKE_HAR_OPPHOLDT_SEG_SAMMENHENGENDE_I_NORGE,
                    svarISøknaden = "Søker har oppgitt i søknaden at søker ikke har oppholdt seg sammenhengende i Norge de siste 12 månedene.",
                )
            }

            person.type == PersonType.BARN && digitalSøknad?.barn?.find { person.aktør.harIdent(it.fnr) }?.harOppholdtSegUtenforNorgeSiste12Mnd == true -> {
                lagIkkeVurdertBosattIRiketVilkårResultat(
                    personResultat = personResultat,
                    begrunnelseForManuellKontroll = SØKER_HAR_OPPGITT_AT_BARNET_HAR_OPPHOLDT_SEG_UTENFOR_NORGE,
                    svarISøknaden = "Søker har oppgitt i søknaden at barnet har oppholdt seg utenfor Norge i løpet av de siste 12 månedene.",
                )
            }

            else -> {
                null
            }
        }

    private fun lagIkkeVurdertBosattIRiketVilkårResultat(
        personResultat: PersonResultat,
        begrunnelseForManuellKontroll: BegrunnelseForManuellKontrollAvVilkår,
        svarISøknaden: String,
    ): VilkårResultat =
        VilkårResultat(
            personResultat = personResultat,
            erAutomatiskVurdert = false,
            resultat = Resultat.IKKE_VURDERT,
            vilkårType = BOSATT_I_RIKET,
            begrunnelse = "$IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- $svarISøknaden",
            sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
            erOpprinneligPreutfyltIBehandling = personResultat.vilkårsvurdering.behandling.id,
            begrunnelseForManuellKontroll = begrunnelseForManuellKontroll,
        )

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

            featureToggleService.isEnabled(FeatureToggle.OPPFYLL_BOSATT_I_RIKET_BASERT_PÅ_OPPHOLDSTILLATELSE) &&
                erBosattINorgeNåOgHarOppholdstillatelseIMerEnn12Måneder(erBosattINorgePeriode, person) -> {
                OppfyltDelvilkår("- Norsk bostedsadresse og gyldig oppholdstillatelse i mer enn 12 måneder.", INFORMASJON_OM_OPPHOLDSTILLATELSE)
            }

            digitalSøknad == null -> {
                IkkeVurdertVilkår(
                    begrunnelse = "- Personen har hatt norsk bostedsadresse i under 12 måneder, og det finnes ingen digital søknad som viser om personen planlegger å bo i Norge i minst 12 måneder.",
                    evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOSATT_I_RIKET_IKKE_MULIG_Å_FASTSETTE_SKAL_BO_LENGRE_ENN_12_MND),
                )
            }

            erBosattINorgePeriode.omfatter(LocalDate.now()) && erOppgittAtPlanleggerÅBoINorge12Måneder(digitalSøknad, personResultat) -> {
                OppfyltDelvilkår("- Oppgitt i søknad at planlegger å bo i Norge i minst 12 måneder.", INFORMASJON_FRA_SØKNAD)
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
            erBosattINorgePeriode.tom == null &&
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
                    fom != null && (tom == null || tom.isAfter(fom.plusMonths(12)))
                }

    private fun erOppgittAtPlanleggerÅBoINorge12Måneder(
        digitalSøknad: Søknad,
        personResultat: PersonResultat,
    ): Boolean =
        if (personResultat.erSøkersResultater()) {
            digitalSøknad.søker.planleggerÅBoINorge12Mnd
        } else {
            digitalSøknad.barn.find { it.fnr == personResultat.aktør.aktivFødselsnummer() }?.planleggerÅBoINorge12Mnd ?: false
        }
}
