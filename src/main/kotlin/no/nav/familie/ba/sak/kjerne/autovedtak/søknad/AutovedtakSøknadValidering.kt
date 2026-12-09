package no.nav.familie.ba.sak.kjerne.autovedtak.søknad

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.common.Utils.slåSammen
import no.nav.familie.ba.sak.common.førsteDagIInneværendeMåned
import no.nav.familie.ba.sak.common.secureLogger
import no.nav.familie.ba.sak.common.sisteDagIInneværendeMåned
import no.nav.familie.ba.sak.common.tilKortString
import no.nav.familie.ba.sak.integrasjoner.infotrygd.opphørtFomSomYearMonth
import no.nav.familie.ba.sak.integrasjoner.infotrygd.virkningFomSomYearMonth
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.BEHANDLINGSRESULTAT_IKKE_INNVILGET
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.ENDREDE_ANDELER_FOR_BARN_UTEN_FREMSTILT_KRAV
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.FEILUTBETALING
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.INGEN_UTBETALING
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.OVERLAPP_INFOTRYGD
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.OVERLAPP_TIDLIGERE_UTBETALING
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.VILKÅRSVURDERING_INNEHOLDER_BEGRUNNELSE_FOR_MANUELL_KONTROLL
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat.DELVIS_INNVILGET
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat.INNVILGET
import no.nav.familie.ba.sak.kjerne.beregning.domene.AndelTilkjentYtelse
import no.nav.familie.ba.sak.kjerne.beregning.domene.tilTidslinjerPerAktørOgType
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.simulering.domene.ØkonomiSimuleringMottaker
import no.nav.familie.ba.sak.kjerne.simulering.vedtakSimuleringMottakereTilSimuleringDto
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår.BOR_MED_SØKER
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.kontrakter.ba.infotrygd.Stønad
import no.nav.familie.tidslinje.Periode
import no.nav.familie.tidslinje.harOverlappMed
import no.nav.familie.tidslinje.tilTidslinje
import no.nav.familie.tidslinje.utvidelser.kombiner
import no.nav.familie.tidslinje.utvidelser.outerJoin
import no.nav.familie.tidslinje.utvidelser.tilPerioder
import java.math.BigDecimal
import java.time.LocalDate

object AutovedtakSøknadValidering {
    private const val MÅ_HÅNDTERES_MANUELT = "Behandling av søknad må håndteres manuelt."

    fun validerAtVilkårsvurderingErOppfylt(
        vilkårsvurdering: Vilkårsvurdering,
        fødselsdatoer: Map<Aktør, LocalDate>,
    ) {
        val feiledeVilkår =
            vilkårsvurdering.personResultater
                .flatMap { personResultat ->
                    personResultat.vilkårResultater
                        .filterNot { it.erOppfylt() }
                        .distinctBy { it.vilkårType }
                        .map { personResultat to it }
                }

        if (feiledeVilkår.isNotEmpty()) {
            val årsaker =
                feiledeVilkår.map { (personResultat, vilkårResultat) ->
                    AutovedtakSøknadMåBehandlesManueltÅrsak.fraVilkår(
                        vilkår = vilkårResultat.vilkårType,
                        erSøker = personResultat.erSøkersResultater(),
                    )
                }
            val fødselsdatoerForBarnMedFeiletBorMedSøkerVilkår = fødselsdatoerForBarnMedFeiletVilkår(feiledeVilkår, fødselsdatoer, BOR_MED_SØKER)
            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Vilkårsvurderingen er ikke oppfylt.",
                oppgavebeskrivelse =
                    buildString {
                        appendLine("Vilkårsvurderingen er ikke oppfylt.")
                        appendLine(MÅ_HÅNDTERES_MANUELT)
                        fødselsdatoerForBarnMedFeiletBorMedSøkerVilkår?.let { appendLine("- Du må vurdere om barn født $it bor fast hos søker.") }
                    }.trim(),
                årsaker = årsaker,
            )
        }
    }

    fun validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(vilkårsvurdering: Vilkårsvurdering) {
        val vilkårMedBegrunnelseForManuellKontroll =
            vilkårsvurdering.personResultater
                .flatMap { it.vilkårResultater }
                .filter { it.begrunnelseForManuellKontroll != null }

        if (vilkårMedBegrunnelseForManuellKontroll.isNotEmpty()) {
            val vilkårSomMåSesNærmerePå =
                vilkårMedBegrunnelseForManuellKontroll
                    .sortedBy { it.vilkårType.ordinal }
                    .map { it.vilkårType.beskrivelse }
                    .distinct()
                    .joinToString(", ")

            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Det finnes vilkår som må ses nærmere på: $vilkårSomMåSesNærmerePå.\n$MÅ_HÅNDTERES_MANUELT",
                årsak = VILKÅRSVURDERING_INNEHOLDER_BEGRUNNELSE_FOR_MANUELL_KONTROLL,
            )
        }
    }

    private fun fødselsdatoerForBarnMedFeiletVilkår(
        feiledeVilkår: List<Pair<PersonResultat, VilkårResultat>>,
        fødselsdatoer: Map<Aktør, LocalDate>,
        vilkår: Vilkår,
    ): String? =
        feiledeVilkår
            .filter { (_, vilkårResultat) -> vilkårResultat.vilkårType == vilkår }
            .map { (personResultat, _) -> personResultat.aktør }
            .distinct()
            .ifEmpty { return null }
            .map { aktør -> fødselsdatoer[aktør] ?: throw Feil("Fant ikke fødselsdato for barn for vilkår $vilkår.") }
            .sorted()
            .map { it.tilKortString() }
            .slåSammen()

    fun validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(behandlingsresultat: Behandlingsresultat) {
        val gyldigeBehandlingsresultater = setOf(INNVILGET, DELVIS_INNVILGET)
        if (behandlingsresultat !in gyldigeBehandlingsresultater) {
            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Automatisk behandling av søknad gir behandlingsresultatet '${behandlingsresultat.displayName}'.\n$MÅ_HÅNDTERES_MANUELT",
                årsak = BEHANDLINGSRESULTAT_IKKE_INNVILGET,
            )
        }
    }

    fun validerAtKunPersonerFremstiltKravForHarEndringIAndeler(
        behandlingId: Long,
        andelerDenneBehandlingen: Collection<AndelTilkjentYtelse>,
        andelerForrigeBehandling: Collection<AndelTilkjentYtelse>,
        personerFremstiltKravFor: Set<Aktør>,
    ) {
        val endringIAndelerTidslinjer =
            andelerDenneBehandlingen.tilTidslinjerPerAktørOgType().outerJoin(andelerForrigeBehandling.tilTidslinjerPerAktørOgType()) { nyAndel, gammelAndel ->
                when {
                    nyAndel == null && gammelAndel == null -> false
                    nyAndel == null || gammelAndel == null -> true
                    else -> nyAndel.felterHarEndretSegSidenForrigeBehandling(forrigeAndel = gammelAndel)
                }
            }

        val personerMedEndringIAndelerUtenKrav =
            endringIAndelerTidslinjer
                .filterValues { endringTidslinje -> endringTidslinje.tilPerioder().any { it.verdi == true } }
                .keys
                .map { (aktør, _) -> aktør }
                .toSet() - personerFremstiltKravFor

        if (personerMedEndringIAndelerUtenKrav.isNotEmpty()) {
            secureLogger.warn(
                "Automatisk behandling av søknad i behandling $behandlingId gir endring i andeler for personer det ikke er fremstilt krav for. " +
                    "AktørIder: ${personerMedEndringIAndelerUtenKrav.map { it.aktørId }}",
            )
            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Automatisk behandling av søknad gir endring i andeler for ${personerMedEndringIAndelerUtenKrav.size} person(er) det ikke er fremstilt krav for.\n$MÅ_HÅNDTERES_MANUELT",
                årsak = ENDREDE_ANDELER_FOR_BARN_UTEN_FREMSTILT_KRAV,
            )
        }
    }

    fun validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(
        andelerDenneBehandlingen: Collection<AndelTilkjentYtelse>,
        andelerForrigeBehandling: Collection<AndelTilkjentYtelse>,
        infotrygdstønaderTilSøker: Collection<Stønad>,
    ) {
        val innvilgetTidslinje =
            andelerDenneBehandlingen
                .tilTidslinjerPerAktørOgType()
                .outerJoin(andelerForrigeBehandling.tilTidslinjerPerAktørOgType()) { nyAndel, forrigeAndel ->
                    nyAndel?.takeIf { it.erInnvilgetSidenForrigeBehandling(forrigeAndel) }
                }.values
                .kombiner { true }

        val tidligereAndelerTidslinje =
            andelerForrigeBehandling
                .tilTidslinjerPerAktørOgType()
                .values
                .kombiner { true }

        if (innvilgetTidslinje.harOverlappMed(tidligereAndelerTidslinje)) {
            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Automatisk behandling av søknad innvilger for periode(r) som overlapper med tidligere utbetaling til søker.\n$MÅ_HÅNDTERES_MANUELT",
                årsak = OVERLAPP_TIDLIGERE_UTBETALING,
            )
        }

        val infotrygdstønaderTidslinje =
            infotrygdstønaderTilSøker
                .mapNotNull { it.tilPeriode() }
                .map { it.tilTidslinje() }
                .kombiner { true }

        if (innvilgetTidslinje.harOverlappMed(infotrygdstønaderTidslinje)) {
            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Automatisk behandling av søknad innvilger for periode(r) som overlapper med tidligere utbetaling til søker i Infotrygd.\n$MÅ_HÅNDTERES_MANUELT",
                årsak = OVERLAPP_INFOTRYGD,
            )
        }
    }

    private fun AndelTilkjentYtelse.erInnvilgetSidenForrigeBehandling(forrigeAndel: AndelTilkjentYtelse?): Boolean = kalkulertUtbetalingsbeløp > 0 && (forrigeAndel == null || felterHarEndretSegSidenForrigeBehandling(forrigeAndel))

    private fun Stønad.tilPeriode(): Periode<Boolean>? {
        val fom = virkningFomSomYearMonth ?: return null
        val tom = opphørtFomSomYearMonth?.minusMonths(1)

        val erFeilregistrert = tom != null && tom.isBefore(fom)
        if (erFeilregistrert) return null

        return Periode(verdi = true, fom = fom.førsteDagIInneværendeMåned(), tom = tom?.sisteDagIInneværendeMåned())
    }

    fun validerAtSimuleringGirUtbetaling(simulering: List<ØkonomiSimuleringMottaker>) {
        val harIngenUtbetaling = simulering.flatMap { it.økonomiSimuleringPostering }.all { it.beløp.compareTo(BigDecimal.ZERO) == 0 }

        if (harIngenUtbetaling) {
            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Automatisk behandling av søknad fører til ingen utbetaling.\n$MÅ_HÅNDTERES_MANUELT",
                årsak = INGEN_UTBETALING,
            )
        }
    }

    fun validerAtDetIkkeErFeilutbetaling(simulering: List<ØkonomiSimuleringMottaker>) {
        val feilutbetaling = vedtakSimuleringMottakereTilSimuleringDto(simulering).feilutbetaling
        if (feilutbetaling > BigDecimal.ZERO) {
            throw AutovedtakSøknadMåBehandlesManueltFeil(
                beskrivelse = "Automatisk behandling av søknad fører til feilutbetaling.\n$MÅ_HÅNDTERES_MANUELT",
                årsak = FEILUTBETALING,
            )
        }
    }
}
