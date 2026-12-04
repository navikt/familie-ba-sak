package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import no.nav.familie.ba.sak.common.secureLogger
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.vilkårsvurdering.utfall.VilkårKanskjeOppfyltÅrsak
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.adresser.Adresse
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.adresser.Adresser
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.adresser.erSammeAdresse
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.adresser.filtrereUgyldigeOppholdsadresser
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.tilPerson
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.søknad.Søknad
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår.BOR_MED_SØKER
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_DELT_BOSTED
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.SØKER_HAR_OPPGITT_AT_BARNET_IKKE_BOR_FAST_MED_SØKER
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.PREUTFYLLING_FEILET_ÅRSAK
import no.nav.familie.tidslinje.PRAKTISK_TIDLIGSTE_DAG
import no.nav.familie.tidslinje.Periode
import no.nav.familie.tidslinje.Tidslinje
import no.nav.familie.tidslinje.tilTidslinje
import no.nav.familie.tidslinje.utvidelser.beskjærFraOgMed
import no.nav.familie.tidslinje.utvidelser.kombiner
import no.nav.familie.tidslinje.utvidelser.kombinerMed
import no.nav.familie.tidslinje.utvidelser.tilPerioderIkkeNull
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Service
class PreutfyllBorMedSøkerService(
    private val persongrunnlagService: PersongrunnlagService,
) {
    fun preutfyllBorMedSøker(
        vilkårsvurdering: Vilkårsvurdering,
        aktørerVilkårSkalPreutfyllesFor: List<Aktør>,
        digitalSøknad: Søknad?,
    ) {
        val personopplysningGrunnlag = persongrunnlagService.hentAktivThrows(vilkårsvurdering.behandling.id)
        val bostedsadresserSøker = Adresser.opprettFra(personopplysningGrunnlag.søker)

        vilkårsvurdering.personResultater
            .filterNot { it.erSøkersResultater() }
            .filter { it.aktør in aktørerVilkårSkalPreutfyllesFor }
            .forEach { personResultat ->
                try {
                    val nyeBorMedSøkerVilkårResultat =
                        if (erOppgittISøknadAtBarnetIkkeBorFastMedSøker(digitalSøknad, personResultat)) {
                            setOf(lagIkkeVurdertBorMedSøkerVilkårResultat(personResultat))
                        } else {
                            val barn = personResultat.aktør.tilPerson(personopplysningGrunnlag)
                            val adresserForBarn = Adresser.opprettFra(barn)

                            genererBorMedSøkerVilkårResultat(
                                personResultat = personResultat,
                                bostedsadresserBarn = adresserForBarn,
                                bostedsadresserSøker = bostedsadresserSøker,
                                barnFødselsdato = barn.fødselsdato,
                            )
                        }

                    if (nyeBorMedSøkerVilkårResultat.isNotEmpty()) {
                        personResultat.vilkårResultater.removeIf { it.vilkårType == BOR_MED_SØKER }
                        personResultat.vilkårResultater.addAll(nyeBorMedSøkerVilkårResultat)
                    } else {
                        personResultat.settVilkårTilIkkeVurdert(vilkårType = BOR_MED_SØKER, årsak = "Mangler adresseopplysninger for søker og/eller barn.")
                    }
                } catch (exception: Exception) {
                    secureLogger.warn(
                        "Preutfylling av bor med søker feilet for aktør ${personResultat.aktør.aktørId} i behandling ${vilkårsvurdering.behandling.id}, fortsetter med neste person",
                        exception,
                    )
                    personResultat.settVilkårTilIkkeVurdert(vilkårType = BOR_MED_SØKER, årsak = PREUTFYLLING_FEILET_ÅRSAK)
                }
            }
    }

    private fun erOppgittISøknadAtBarnetIkkeBorFastMedSøker(
        digitalSøknad: Søknad?,
        personResultat: PersonResultat,
    ): Boolean = digitalSøknad?.barn?.find { personResultat.aktør.harIdent(it.fnr) }?.borFastMedSøker == false

    private fun lagIkkeVurdertBorMedSøkerVilkårResultat(personResultat: PersonResultat): VilkårResultat =
        VilkårResultat(
            personResultat = personResultat,
            erAutomatiskVurdert = false,
            resultat = Resultat.IKKE_VURDERT,
            vilkårType = BOR_MED_SØKER,
            begrunnelse = IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT + "- Søker har oppgitt i søknaden at barnet ikke bor fast med søker.",
            sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
            erOpprinneligPreutfyltIBehandling = personResultat.vilkårsvurdering.behandling.id,
            begrunnelseForManuellKontroll = SØKER_HAR_OPPGITT_AT_BARNET_IKKE_BOR_FAST_MED_SØKER,
        )

    private fun genererBorMedSøkerVilkårResultat(
        personResultat: PersonResultat,
        bostedsadresserBarn: Adresser,
        bostedsadresserSøker: Adresser,
        barnFødselsdato: LocalDate,
    ): Set<VilkårResultat> {
        val harSammeBostedsadresseTidslinje =
            lagBorMedSøkerTidslinje(
                bostedsadresserBarn = bostedsadresserBarn,
                bostedsadresserSøker = bostedsadresserSøker,
                datoForBeskjæringAvFom = finnDatoForBeskjæringAvFom(bostedsadresserBarn.bostedsadresser, bostedsadresserSøker.bostedsadresser),
                barnFødselsdato = barnFødselsdato,
            )

        return harSammeBostedsadresseTidslinje
            .tilPerioderIkkeNull()
            .map { periode ->
                VilkårResultat(
                    personResultat = personResultat,
                    erAutomatiskVurdert = periode.verdi !is IkkeVurdertVilkår,
                    resultat = periode.verdi.tilResultat(),
                    vilkårType = BOR_MED_SØKER,
                    periodeFom = periode.fom,
                    periodeTom = periode.tom,
                    begrunnelse = periode.verdi.tilBegrunnelse(),
                    sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
                    erOpprinneligPreutfyltIBehandling = personResultat.vilkårsvurdering.behandling.id,
                    begrunnelseForManuellKontroll = periode.verdi.begrunnelseForManuellKontroll,
                    evalueringÅrsaker = periode.verdi.evalueringÅrsaker.map { it.hentNavn() },
                )
            }.toSet()
    }

    private fun finnDatoForBeskjæringAvFom(
        bostedsadresserBarn: List<Adresse>,
        bostedsadresserSøker: List<Adresse>,
    ): LocalDate {
        val tidligsteFomDatoPåBostedadresseBarn =
            bostedsadresserBarn
                .mapNotNull { it.gyldigFraOgMed }
                .minOrNull() ?: PRAKTISK_TIDLIGSTE_DAG

        val tidligsteFomDatoPåBostedadresseSøker =
            bostedsadresserSøker
                .mapNotNull { it.gyldigFraOgMed }
                .minOrNull() ?: PRAKTISK_TIDLIGSTE_DAG

        return maxOf(tidligsteFomDatoPåBostedadresseBarn, tidligsteFomDatoPåBostedadresseSøker)
    }

    private fun lagBorMedSøkerTidslinje(
        bostedsadresserBarn: Adresser,
        bostedsadresserSøker: Adresser,
        datoForBeskjæringAvFom: LocalDate,
        barnFødselsdato: LocalDate,
    ): Tidslinje<Delvilkår> {
        val bostedsadresserBarnTidslinje = lagBostedsadresseTidslinje(bostedsadresserBarn.bostedsadresser)
        val bostedsadresserSøkerTidslinje = lagBostedsadresseTidslinje(bostedsadresserSøker.bostedsadresser)
        val oppholdsadresserSvalbardBarnTidslinje = lagOppholdsadresserPåSvalbardTidslinje(bostedsadresserBarn.oppholdsadresse)
        val oppholdsadresserSvalbardSøkerTidslinje = lagOppholdsadresserPåSvalbardTidslinje(bostedsadresserSøker.oppholdsadresse)
        val førsteNorskeAdresseFomForBarn =
            bostedsadresserBarn.bostedsadresser
                .mapNotNull { it.gyldigFraOgMed }
                .minOrNull()

        val deltBostedsadresserBarnTidslinjer =
            bostedsadresserBarn.delteBosteder
                .map {
                    Periode(
                        verdi = it,
                        fom = it.gyldigFraOgMed,
                        tom = it.gyldigTilOgMed,
                    ).tilTidslinje()
                }.kombiner { it.toList() }

        return bostedsadresserSøkerTidslinje
            .kombinerMed(bostedsadresserBarnTidslinje, deltBostedsadresserBarnTidslinjer) { søkerAdresse, barnBostedAdresse, barnDeltBostedAdresser ->
                when {
                    barnBostedAdresse != null && `harVærtSammeAdresseMinst3MndEllerBarnUnder3MndOgBoddSidenFødselEllerBarnFlyttetTilNorgeForUnder3MndSiden`(barnBostedAdresse, søkerAdresse, barnFødselsdato, førsteNorskeAdresseFomForBarn) -> {
                        OppfyltDelvilkår(begrunnelse = "- Har samme bostedsadresse som søker.")
                    }

                    !barnDeltBostedAdresser.isNullOrEmpty() && harVærtSammeDeltbostedAdresseMinst3MndEllerBarnUnder3MndOgBoddSidenFødsel(barnDeltBostedAdresser, søkerAdresse, barnFødselsdato, førsteNorskeAdresseFomForBarn) -> {
                        OppfyltDelvilkår(
                            begrunnelse = "- Har delt bostedsadresse hos søker.",
                            begrunnelseForManuellKontroll = INFORMASJON_OM_DELT_BOSTED,
                        )
                    }

                    else -> {
                        IkkeOppfyltDelvilkår(begrunnelse = "- Har ikke hatt samme fast eller delt bostedsadresse som søker i minst 3 måneder")
                    }
                }
            }.kombinerMed(oppholdsadresserSvalbardBarnTidslinje, oppholdsadresserSvalbardSøkerTidslinje) { delvilkår, oppholdsadresserSvalbardBarn, oppholdsadresserSvalbardSøker ->
                when {
                    delvilkår == null -> {
                        null
                    }

                    delvilkår is OppfyltDelvilkår && harUlikeOppholdsadresserPåSvalbard(oppholdsadresserSvalbardBarn, oppholdsadresserSvalbardSøker) -> {
                        IkkeVurdertVilkår(begrunnelse = "- Barn og søker er ikke registrert med samme oppholdsadresse på Svalbard", evalueringÅrsaker = setOf(VilkårKanskjeOppfyltÅrsak.BOR_MED_SØKER_ULIK_OPPHOLDSADRESSE_SVALBARD))
                    }

                    else -> {
                        delvilkår
                    }
                }
            }.beskjærFraOgMed(datoForBeskjæringAvFom)
    }

    private fun harUlikeOppholdsadresserPåSvalbard(
        oppholdsadresserSvalbardBarn: List<Adresse>?,
        oppholdsadresserSvalbardSøker: List<Adresse>?,
    ): Boolean =
        !oppholdsadresserSvalbardBarn.isNullOrEmpty() && !oppholdsadresserSvalbardSøker.isNullOrEmpty() &&
            oppholdsadresserSvalbardBarn.none { barnAdresse -> oppholdsadresserSvalbardSøker.any { barnAdresse.erSammeAdresse(it) } }

    private fun lagOppholdsadresserPåSvalbardTidslinje(oppholdsadresser: List<Adresse>): Tidslinje<List<Adresse>> =
        oppholdsadresser
            .filtrereUgyldigeOppholdsadresser()
            .windowed(size = 2, step = 1, partialWindows = true) {
                val denne = it.first()
                val neste = it.getOrNull(1)

                Periode(
                    verdi = denne,
                    fom = denne.gyldigFraOgMed,
                    tom = denne.gyldigTilOgMed ?: neste?.gyldigFraOgMed?.minusDays(1),
                ).tilTidslinje()
            }.kombiner { adresser -> adresser.filter { it.erPåSvalbard() } }

    private fun lagBostedsadresseTidslinje(
        bostedsadresser: List<Adresse>,
    ): Tidslinje<Adresse> =
        bostedsadresser
            .sortedBy { it.gyldigFraOgMed }
            .windowed(size = 2, step = 1, partialWindows = true) {
                val denne = it.first()
                val neste = it.getOrNull(1)

                Periode(
                    verdi = denne,
                    fom = denne.gyldigFraOgMed,
                    tom = denne.gyldigTilOgMed ?: neste?.gyldigFraOgMed?.minusDays(1),
                )
            }.tilTidslinje()

    private fun harVærtSammeAdresseMinst3MndEllerBarnUnder3MndOgBoddSidenFødselEllerBarnFlyttetTilNorgeForUnder3MndSiden(
        barnAdresse: Adresse,
        søkerAdresse: Adresse?,
        barnFødselsdato: LocalDate,
        førsteNorskeAdresseFomForBarn: LocalDate?,
    ): Boolean {
        if (!barnAdresse.erSammeAdresse(søkerAdresse)) return false

        val fom = barnAdresse.gyldigFraOgMed
        val tom = barnAdresse.gyldigTilOgMed ?: LocalDate.now()

        val boddMinstTreMnd = ChronoUnit.MONTHS.between(fom, tom) >= 3

        return boddMinstTreMnd || barnUnder3MndOgBoddSidenFødsel(fom, barnFødselsdato) || barnFyttetTilNorgeForUnder3MndSiden(førsteNorskeAdresseFomForBarn)
    }

    private fun harVærtSammeDeltbostedAdresseMinst3MndEllerBarnUnder3MndOgBoddSidenFødsel(
        barnAdresser: List<Adresse>,
        søkerAdresse: Adresse?,
        barnFødselsdato: LocalDate,
        førsteNorskeAdresseFomForBarn: LocalDate?,
    ): Boolean =
        barnAdresser.any {
            `harVærtSammeAdresseMinst3MndEllerBarnUnder3MndOgBoddSidenFødselEllerBarnFlyttetTilNorgeForUnder3MndSiden`(it, søkerAdresse, barnFødselsdato, førsteNorskeAdresseFomForBarn)
        }

    private fun barnUnder3MndOgBoddSidenFødsel(
        adresseFom: LocalDate?,
        fødselsdato: LocalDate,
    ): Boolean =
        ChronoUnit.MONTHS.between(fødselsdato, LocalDate.now()) < 3 &&
            adresseFom != null &&
            adresseFom <= fødselsdato

    private fun barnFyttetTilNorgeForUnder3MndSiden(
        førsteNorskeAdresseFom: LocalDate?,
    ): Boolean =
        førsteNorskeAdresseFom != null &&
            ChronoUnit.MONTHS.between(førsteNorskeAdresseFom, LocalDate.now()) < 3
}
