package no.nav.familie.ba.sak.kjerne.vilkårsvurdering

import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.common.Periode
import no.nav.familie.ba.sak.common.TIDENES_ENDE
import no.nav.familie.ba.sak.common.kanErstatte
import no.nav.familie.ba.sak.common.kanFlytteFom
import no.nav.familie.ba.sak.common.kanFlytteTom
import no.nav.familie.ba.sak.common.kanSplitte
import no.nav.familie.ba.sak.common.til18ÅrsVilkårsdato
import no.nav.familie.ba.sak.common.tilKortString
import no.nav.familie.ba.sak.common.toPeriode
import no.nav.familie.ba.sak.ekstern.restDomene.VedtakBegrunnelseTilknyttetVilkårDto
import no.nav.familie.ba.sak.ekstern.restDomene.VilkårResultatDto
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.brev.domene.SanityBegrunnelse
import no.nav.familie.ba.sak.kjerne.brev.domene.SanityEØSBegrunnelse
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.Person
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.sivilstand.GrSivilstand.Companion.sisteSivilstand
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vedtak.begrunnelser.EØSStandardbegrunnelse
import no.nav.familie.ba.sak.kjerne.vedtak.begrunnelser.Standardbegrunnelse
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.AnnenVurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.SØKER_HAR_OPPGITT_AT_BARNET_HAR_OPPHOLDT_SEG_UTENFOR_NORGE
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.SØKER_HAR_OPPGITT_AT_BARNET_IKKE_BOR_FAST_MED_SØKER
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår.SØKER_HAR_OPPGITT_AT_SØKER_IKKE_HAR_OPPHOLDT_SEG_SAMMENHENGENDE_I_NORGE
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import java.time.LocalDate

object VilkårsvurderingUtils {
    private val BEGRUNNELSER_FOR_Å_VURDERE_VILKÅR_PÅ_NYTT =
        setOf(
            SØKER_HAR_OPPGITT_AT_BARNET_IKKE_BOR_FAST_MED_SØKER,
            SØKER_HAR_OPPGITT_AT_SØKER_IKKE_HAR_OPPHOLDT_SEG_SAMMENHENGENDE_I_NORGE,
            SØKER_HAR_OPPGITT_AT_BARNET_HAR_OPPHOLDT_SEG_UTENFOR_NORGE,
        )

    /**
     * Funksjon som forsøker å slette en periode på et vilkår.
     * Dersom det kun finnes en periode eller perioden som skal slettes
     * lager en glippe. Isåfall nullstiller vi bare perioden.
     */
    fun muterPersonResultatDelete(
        personResultat: PersonResultat,
        vilkårResultatId: Long,
    ) {
        personResultat.slettEllerNullstill(vilkårResultatId = vilkårResultatId)
    }

    /**
     * Funksjon som forsøker å legge til en periode på et vilkår.
     * Dersom det allerede finnes en uvurdet periode med samme vilkårstype
     * skal det kastes en feil.
     */
    fun muterPersonResultatPost(
        personResultat: PersonResultat,
        vilkårType: Vilkår,
    ) {
        val nyttVilkårResultat =
            VilkårResultat(
                personResultat = personResultat,
                vilkårType = vilkårType,
                resultat = Resultat.IKKE_VURDERT,
                begrunnelse = "",
                sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
            )
        if (harUvurdertePerioder(personResultat, vilkårType)) {
            throw FunksjonellFeil(
                melding = "Det finnes allerede uvurderte vilkår av samme vilkårType",
                frontendFeilmelding = "Du må ferdigstille vilkårsvurderingen på en periode som allerede er påbegynt, før du kan legge til en ny periode",
            )
        }
        personResultat.addVilkårResultat(vilkårResultat = nyttVilkårResultat)
    }

    /**
     * Funksjon som tar inn endret vilkår og muterer personens vilkårresultater til å få plass til den endrede perioden.
     * @param[personResultat] Person med vilkår som eventuelt justeres
     * @param[vilkårResultatDto] Det endrede vilkårresultatet
     * @return VilkårResultater før og etter mutering
     */
    fun muterPersonVilkårResultaterPut(
        personResultat: PersonResultat,
        vilkårResultatDto: VilkårResultatDto,
    ): Pair<List<VilkårResultat>, List<VilkårResultat>> {
        validerAvslagUtenPeriodeMedLøpende(
            personSomEndres = personResultat,
            vilkårSomEndres = vilkårResultatDto,
        )
        val kopiAvVilkårResultater = personResultat.vilkårResultater.toList()

        kopiAvVilkårResultater
            .filter { !(it.erEksplisittAvslagUtenPeriode() && it.id != vilkårResultatDto.id) }
            .forEach {
                tilpassVilkårForEndretVilkår(
                    personResultat = personResultat,
                    vilkårResultat = it,
                    vilkårResultatDto = vilkårResultatDto,
                )
            }

        return Pair(kopiAvVilkårResultater, personResultat.vilkårResultater.toList())
    }

    fun validerAvslagUtenPeriodeMedLøpende(
        personSomEndres: PersonResultat,
        vilkårSomEndres: VilkårResultatDto,
    ) {
        val resultaterPåVilkår =
            personSomEndres.vilkårResultater.filter { it.vilkårType == vilkårSomEndres.vilkårType && it.id != vilkårSomEndres.id }
        when {
            // For bor med søker-vilkåret kan avslag og innvilgelse være overlappende, da man kan f.eks. avslå full barnetrygd, men innvilge delt
            vilkårSomEndres.vilkårType == Vilkår.BOR_MED_SØKER -> {
                return
            }

            vilkårSomEndres.erAvslagUtenPeriode() && resultaterPåVilkår.any { it.resultat == Resultat.OPPFYLT && it.harFremtidigTom() } -> {
                throw FunksjonellFeil(
                    "Finnes løpende oppfylt ved forsøk på å legge til avslag uten periode ",
                    "Du kan ikke legge til avslag uten datoer fordi det finnes oppfylt løpende periode på vilkåret.",
                )
            }

            vilkårSomEndres.harFremtidigTom() && resultaterPåVilkår.any { it.erEksplisittAvslagUtenPeriode() } -> {
                throw FunksjonellFeil(
                    "Finnes avslag uten periode ved forsøk på å legge til løpende oppfylt",
                    "Du kan ikke legge til løpende periode fordi det er vurdert avslag uten datoer på vilkåret.",
                )
            }
        }
    }

    private fun harUvurdertePerioder(
        personResultat: PersonResultat,
        vilkårType: Vilkår,
    ): Boolean {
        val uvurdetePerioderMedSammeVilkårType =
            personResultat.vilkårResultater
                .filter { it.vilkårType == vilkårType }
                .find { it.resultat == Resultat.IKKE_VURDERT }
        return uvurdetePerioderMedSammeVilkårType != null
    }

    /**
     * @param [personResultat] person vilkårresultatet tilhører
     * @param [vilkårResultat] vilkårresultat som skal oppdaters på person
     * @param [vilkårResultatDto] oppdatert resultat fra frontend
     */
    fun tilpassVilkårForEndretVilkår(
        personResultat: PersonResultat,
        vilkårResultat: VilkårResultat,
        vilkårResultatDto: VilkårResultatDto,
    ) {
        val periodePåNyttVilkår: Periode = vilkårResultatDto.toPeriode()

        if (vilkårResultat.id == vilkårResultatDto.id) {
            vilkårResultat.oppdater(vilkårResultatDto)
        } else if (vilkårResultat.vilkårType == vilkårResultatDto.vilkårType && !vilkårResultatDto.erAvslagUtenPeriode()) {
            val periode: Periode = vilkårResultat.toPeriode()

            var nyFom = periodePåNyttVilkår.tom
            if (periodePåNyttVilkår.tom != TIDENES_ENDE) {
                nyFom = periodePåNyttVilkår.tom.plusDays(1)
            }

            val nyTom = periodePåNyttVilkår.fom.minusDays(1)

            when {
                periodePåNyttVilkår.kanErstatte(periode) -> {
                    personResultat.removeVilkårResultat(vilkårResultatId = vilkårResultat.id)
                }

                periodePåNyttVilkår.kanSplitte(periode) -> {
                    personResultat.removeVilkårResultat(vilkårResultatId = vilkårResultat.id)
                    personResultat.addVilkårResultat(
                        vilkårResultat.kopierMedNyPeriode(
                            fom = periode.fom,
                            tom = nyTom,
                            behandlingId = personResultat.vilkårsvurdering.behandling.id,
                        ),
                    )
                    personResultat.addVilkårResultat(
                        vilkårResultat.kopierMedNyPeriode(
                            fom = nyFom,
                            tom = periode.tom,
                            behandlingId = personResultat.vilkårsvurdering.behandling.id,
                        ),
                    )
                }

                periodePåNyttVilkår.kanFlytteFom(periode) -> {
                    vilkårResultat.periodeFom = nyFom
                    vilkårResultat.erAutomatiskVurdert = false
                    vilkårResultat.oppdaterPekerTilBehandling()
                }

                periodePåNyttVilkår.kanFlytteTom(periode) -> {
                    vilkårResultat.periodeTom = nyTom
                    vilkårResultat.erAutomatiskVurdert = false
                    vilkårResultat.oppdaterPekerTilBehandling()
                }
            }
        }
    }

    /**
     * Dersom personer i initieltResultat har vurderte vilkår i aktivtResultat vil disse flyttes til initieltResultat
     * (altså vil tilsvarende vilkår overskrives i initieltResultat og slettes fra aktivtResultat).
     *
     * @param initiellVilkårsvurdering - Vilkårsvurdering med vilkår basert på siste behandlignsgrunnlag. Skal bli neste aktive.
     * @param aktivVilkårsvurdering -  Vilkårsvurdering med vilkår basert på forrige behandlingsgrunnlag
     * @param løpendeUnderkategori - Den løpende underkategorien for fagsaken. Brukes for å sjekke om utvidet-vilkåret skal kopieres med videre.
     * @param aktørerMedUtvidetAndelerIForrigeBehandling - Liste med aktører som hadde utvidet andeler i forrige behandling
     *
     * @return oppdaterte versjoner av initieltResultat og aktivtResultat:
     * initieltResultat (neste aktivt) med vilkår som skal benyttes videre
     * aktivtResultat med hvilke vilkår som ikke skal benyttes videre
     */
    fun flyttResultaterTilInitielt(
        initiellVilkårsvurdering: Vilkårsvurdering,
        aktivVilkårsvurdering: Vilkårsvurdering,
        løpendeUnderkategori: BehandlingUnderkategori? = null,
        aktørerMedUtvidetAndelerIForrigeBehandling: List<Aktør> = emptyList(),
    ): Pair<Vilkårsvurdering, Vilkårsvurdering> {
        // OBS!! MÅ jobbe på kopier av vilkårsvurderingen her for å ikke oppdatere databasen
        // Viktig at det er vår egen implementasjon av kopier som brukes, da kotlin sin copy-funksjon er en shallow copy
        val initiellVilkårsvurderingKopi = initiellVilkårsvurdering.kopier()
        val aktivVilkårsvurderingKopi = aktivVilkårsvurdering.kopier(inkluderAndreVurderinger = true)

        // Identifiserer hvilke vilkår som skal legges til og hvilke som kan fjernes
        val personResultaterAktivt = aktivVilkårsvurderingKopi.personResultater.toMutableSet()
        val personResultaterOppdatert = mutableSetOf<PersonResultat>()
        initiellVilkårsvurderingKopi.personResultater.forEach { personFraInit ->
            val personTilOppdatert =
                PersonResultat(
                    vilkårsvurdering = initiellVilkårsvurderingKopi,
                    aktør = personFraInit.aktør,
                )
            val personenSomFinnes = personResultaterAktivt.firstOrNull { it.aktør == personFraInit.aktør }

            if (personenSomFinnes == null) {
                // Legg til ny person
                personTilOppdatert.setSortedVilkårResultater(
                    personFraInit.vilkårResultater
                        .map { it.kopierMedParent(personTilOppdatert) }
                        .toSet(),
                )
            } else {
                // Fyll inn den initierte med person fra aktiv
                oppdaterEksisterendePerson(
                    personenSomFinnes = personenSomFinnes,
                    personFraInit = personFraInit,
                    kopieringSkjerFraForrigeBehandling = initiellVilkårsvurderingKopi.behandling.id != aktivVilkårsvurderingKopi.behandling.id,
                    personTilOppdatert = personTilOppdatert,
                    løpendeUnderkategori = løpendeUnderkategori,
                    personResultaterAktivt = personResultaterAktivt,
                    aktørerMedUtvidetAndelerIForrigeBehandling = aktørerMedUtvidetAndelerIForrigeBehandling,
                )
            }
            personResultaterOppdatert.add(personTilOppdatert)
        }

        aktivVilkårsvurderingKopi.personResultater = personResultaterAktivt
        initiellVilkårsvurderingKopi.personResultater = personResultaterOppdatert

        return Pair(initiellVilkårsvurderingKopi, aktivVilkårsvurderingKopi)
    }

    private fun oppdaterEksisterendePerson(
        personenSomFinnes: PersonResultat,
        personFraInit: PersonResultat,
        kopieringSkjerFraForrigeBehandling: Boolean,
        personTilOppdatert: PersonResultat,
        løpendeUnderkategori: BehandlingUnderkategori?,
        personResultaterAktivt: MutableSet<PersonResultat>,
        aktørerMedUtvidetAndelerIForrigeBehandling: List<Aktør>,
    ) {
        val personsVilkårAktivt = personenSomFinnes.vilkårResultater.toMutableSet()
        val personsAndreVurderingerAktivt = personenSomFinnes.andreVurderinger.toMutableSet()
        val personsVilkårOppdatert = mutableSetOf<VilkårResultat>()
        val personsAndreVurderingerOppdatert = mutableSetOf<AnnenVurdering>()

        personFraInit.vilkårResultater.forEach { vilkårFraInit ->
            val vilkårSomFinnes =
                personenSomFinnes.vilkårResultater.filter { it.vilkårType == vilkårFraInit.vilkårType }

            val vilkårSomSkalKopieresOver =
                if (kopieringSkjerFraForrigeBehandling && vilkårFraInit.begrunnelseForManuellKontroll in BEGRUNNELSER_FOR_Å_VURDERE_VILKÅR_PÅ_NYTT) {
                    // Søker har oppgitt noe i søknaden som gjør at vilkåret skal vurderes på nytt i stedet for å kopieres fra forrige behandling
                    emptyList()
                } else {
                    vilkårSomFinnes.filtrerVilkårÅKopiere(
                        kopieringSkjerFraForrigeBehandling = kopieringSkjerFraForrigeBehandling,
                    )
                }
            val vilkårSomSkalFjernesFraAktivt = vilkårSomFinnes - vilkårSomSkalKopieresOver
            personsVilkårAktivt.removeAll(vilkårSomSkalFjernesFraAktivt)

            if (vilkårSomSkalKopieresOver.isEmpty()) {
                // Legg til nytt vilkår på person
                personsVilkårOppdatert.add(vilkårFraInit.kopierMedParent(personTilOppdatert))
            } else {
                /*  Vilkår er vurdert på person - flytt fra aktivt og overskriv initierte
                            ikke oppfylte eller ikke vurdert perioder skal ikke kopieres om minst en oppfylt
                            periode eksisterer. */

                personsVilkårOppdatert.addAll(
                    vilkårSomSkalKopieresOver.map { it.kopierMedParent(personTilOppdatert) },
                )
                personsVilkårAktivt.removeAll(vilkårSomSkalKopieresOver)
            }
        }
        if (!kopieringSkjerFraForrigeBehandling) {
            personenSomFinnes.andreVurderinger.forEach {
                personsAndreVurderingerOppdatert.add(it.kopierMedParent(personTilOppdatert))
                personsAndreVurderingerAktivt.remove(it)
            }
        }

        val personHaddeUtvidetIForrigeBehandling = aktørerMedUtvidetAndelerIForrigeBehandling.contains(personFraInit.aktør)

        // Hvis forrige behandling hadde utbetaling av utvidet på personen eller underkategorien er utvidet skal
        // utvidet-vilkåret kopieres med videre uansett nåværende underkategori
        if (personsVilkårOppdatert.none { vilkårResultat -> vilkårResultat.vilkårType == Vilkår.UTVIDET_BARNETRYGD } &&
            (personHaddeUtvidetIForrigeBehandling || løpendeUnderkategori == BehandlingUnderkategori.UTVIDET)
        ) {
            val utvidetVilkår =
                personenSomFinnes.vilkårResultater.filter { vilkårResultat -> vilkårResultat.vilkårType == Vilkår.UTVIDET_BARNETRYGD }
            if (utvidetVilkår.isNotEmpty()) {
                personsVilkårOppdatert.addAll(
                    utvidetVilkår
                        .filtrerVilkårÅKopiere(kopieringSkjerFraForrigeBehandling = kopieringSkjerFraForrigeBehandling)
                        .map { it.kopierMedParent(personTilOppdatert) },
                )
                personsVilkårAktivt.removeAll(utvidetVilkår)
            }
        }

        personTilOppdatert.setSortedVilkårResultater(personsVilkårOppdatert.toSet())
        personTilOppdatert.setAndreVurderinger(personsAndreVurderingerOppdatert.toSet())

        // Fjern person fra aktivt dersom alle vilkår er fjernet, ellers oppdater
        if (personsVilkårAktivt.isEmpty()) {
            personResultaterAktivt.remove(personenSomFinnes)
        } else {
            personenSomFinnes.setSortedVilkårResultater(personsVilkårAktivt.toSet())
        }
    }

    fun lagFjernAdvarsel(personResultater: Set<PersonResultat>): String {
        var advarsel =
            "Du har gjort endringer i behandlingsgrunnlaget. Dersom du går videre vil vilkår for følgende personer fjernes:"
        personResultater.forEach {
            advarsel = advarsel.plus("\n${it.aktør.aktivFødselsnummer()}:")
            it.vilkårResultater.forEach { vilkårResultat ->
                advarsel = advarsel.plus("\n   - ${vilkårResultat.vilkårType.beskrivelse}")
            }
            advarsel = advarsel.plus("\n")
        }
        return advarsel
    }
}

fun standardbegrunnelserTilNedtrekksmenytekster(
    sanityBegrunnelser: Map<Standardbegrunnelse, SanityBegrunnelse>,
) = Standardbegrunnelse
    .entries
    .groupBy { it.vedtakBegrunnelseType }
    .mapValues { begrunnelseGruppe ->
        begrunnelseGruppe.value
            .flatMap { vedtakBegrunnelse ->
                vedtakBegrunnelseTilVedtakBegrunnelseTilknyttetVilkårDto(
                    sanityBegrunnelser,
                    vedtakBegrunnelse,
                )
            }
    }

fun eøsStandardbegrunnelserTilNedtrekksmenytekster(
    sanityEØSBegrunnelser: Map<EØSStandardbegrunnelse, SanityEØSBegrunnelse>,
) = EØSStandardbegrunnelse.entries
    .groupBy { it.vedtakBegrunnelseType }
    .mapValues { begrunnelseGruppe ->
        begrunnelseGruppe.value.flatMap { vedtakBegrunnelse ->
            eøsBegrunnelseTilVedtakBegrunnelseTilknyttetVilkårDto(
                sanityEØSBegrunnelser,
                vedtakBegrunnelse,
            )
        }
    }

fun vedtakBegrunnelseTilVedtakBegrunnelseTilknyttetVilkårDto(
    sanityBegrunnelser: Map<Standardbegrunnelse, SanityBegrunnelse>,
    vedtakBegrunnelse: Standardbegrunnelse,
): List<VedtakBegrunnelseTilknyttetVilkårDto> {
    val sanityBegrunnelse = sanityBegrunnelser[vedtakBegrunnelse] ?: return emptyList()

    val visningsnavn = sanityBegrunnelse.navnISystem

    return if (sanityBegrunnelse.vilkår.isEmpty()) {
        listOf(
            VedtakBegrunnelseTilknyttetVilkårDto(
                id = vedtakBegrunnelse.enumnavnTilString(),
                navn = visningsnavn,
                vilkår = null,
            ),
        )
    } else {
        sanityBegrunnelse.vilkår.map {
            VedtakBegrunnelseTilknyttetVilkårDto(
                id = vedtakBegrunnelse.enumnavnTilString(),
                navn = visningsnavn,
                vilkår = it,
            )
        }
    }
}

fun eøsBegrunnelseTilVedtakBegrunnelseTilknyttetVilkårDto(
    sanityEØSBegrunnelser: Map<EØSStandardbegrunnelse, SanityEØSBegrunnelse>,
    vedtakBegrunnelse: EØSStandardbegrunnelse,
): List<VedtakBegrunnelseTilknyttetVilkårDto> {
    val eøsSanityBegrunnelse = sanityEØSBegrunnelser[vedtakBegrunnelse] ?: return emptyList()

    return if (eøsSanityBegrunnelse.vilkår.isEmpty()) {
        listOf(
            VedtakBegrunnelseTilknyttetVilkårDto(
                id = vedtakBegrunnelse.enumnavnTilString(),
                navn = eøsSanityBegrunnelse.navnISystem,
                vilkår = null,
            ),
        )
    } else {
        eøsSanityBegrunnelse.vilkår.map {
            VedtakBegrunnelseTilknyttetVilkårDto(
                id = vedtakBegrunnelse.enumnavnTilString(),
                navn = eøsSanityBegrunnelse.navnISystem,
                vilkår = it,
            )
        }
    }
}

private fun List<VilkårResultat>.filtrerVilkårÅKopiere(kopieringSkjerFraForrigeBehandling: Boolean): List<VilkårResultat> =
    if (kopieringSkjerFraForrigeBehandling) {
        this.filter { it.resultat == Resultat.OPPFYLT }
    } else {
        this
    }

fun genererPersonResultatForPerson(
    vilkårsvurdering: Vilkårsvurdering,
    person: Person,
): PersonResultat {
    val personResultat =
        PersonResultat(
            vilkårsvurdering = vilkårsvurdering,
            aktør = person.aktør,
        )

    val vilkårForPerson =
        Vilkår.hentVilkårFor(
            personType = person.type,
            fagsakType = vilkårsvurdering.behandling.fagsak.type,
            behandlingUnderkategori = vilkårsvurdering.behandling.underkategori,
        )

    val vilkårResultater =
        vilkårForPerson
            .map { vilkår ->
                val fom = if (vilkår.gjelderAlltidFraBarnetsFødselsdato()) person.fødselsdato else null

                val tom: LocalDate? =
                    when {
                        person.erDød() -> person.dødsfall!!.dødsfallDato
                        vilkår == Vilkår.UNDER_18_ÅR -> person.fødselsdato.til18ÅrsVilkårsdato()
                        else -> null
                    }

                VilkårResultat(
                    personResultat = personResultat,
                    erAutomatiskVurdert =
                        when (vilkår) {
                            Vilkår.UNDER_18_ÅR, Vilkår.GIFT_PARTNERSKAP -> true
                            else -> false
                        },
                    resultat = utledResultat(vilkår, person),
                    vilkårType = vilkår,
                    periodeFom = fom,
                    periodeTom = tom,
                    begrunnelse = utledBegrunnelse(vilkår, person),
                    sistEndretIBehandlingId = personResultat.vilkårsvurdering.behandling.id,
                )
            }.toSortedSet(VilkårResultat.VilkårResultatComparator)

    personResultat.setSortedVilkårResultater(vilkårResultater)

    return personResultat
}

private fun utledResultat(
    vilkår: Vilkår,
    person: Person,
) = when (vilkår) {
    Vilkår.UNDER_18_ÅR -> Resultat.OPPFYLT
    Vilkår.GIFT_PARTNERSKAP -> utledResultatForGiftPartnerskap(person)
    else -> Resultat.IKKE_VURDERT
}

private fun utledResultatForGiftPartnerskap(person: Person) =
    if (person.sivilstander.isEmpty() ||
        person.sivilstander
            .sisteSivilstand()
            ?.type
            ?.somForventetHosBarn() == true
    ) {
        Resultat.OPPFYLT
    } else {
        Resultat.IKKE_VURDERT
    }

private fun utledBegrunnelse(
    vilkår: Vilkår,
    person: Person,
) = when {
    person.erDød() -> {
        "Dødsfall"
    }

    vilkår == Vilkår.UNDER_18_ÅR -> {
        "Vurdert og satt automatisk"
    }

    vilkår == Vilkår.GIFT_PARTNERSKAP -> {
        val sisteSivilstand = person.sivilstander.sisteSivilstand()
        when {
            sisteSivilstand?.type?.somForventetHosBarn() == false -> {
                val sivilstand =
                    sisteSivilstand.type.name
                        .lowercase()
                        .replace("_", " ")
                "$IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Barnet er registrert som $sivilstand i folkeregisteret. " +
                    "Vurder hvilke konsekvenser dette skal ha for behandlingen."
            }

            person.sivilstander.isNotEmpty() && sisteSivilstand == null -> {
                "$IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- Uavklart sivilstand i folkeregisteret."
            }

            else -> {
                ""
            }
        }
    }

    else -> {
        ""
    }
}

fun validerVilkårStarterIkkeFørMigreringsdatoForMigreringsbehandling(
    vilkårsvurdering: Vilkårsvurdering,
    vilkårResultat: VilkårResultat,
    migreringsdato: LocalDate?,
) {
    val behandling = vilkårsvurdering.behandling
    if (migreringsdato != null &&
        vilkårResultat.vilkårType !in listOf(Vilkår.UNDER_18_ÅR, Vilkår.GIFT_PARTNERSKAP) &&
        vilkårResultat.periodeFom?.isBefore(migreringsdato) == true
    ) {
        throw FunksjonellFeil(
            melding =
                "${vilkårResultat.vilkårType} kan ikke endres før $migreringsdato " +
                    "for fagsak=${behandling.fagsak.id}",
            frontendFeilmelding =
                "F.o.m. kan ikke settes tidligere " +
                    "enn migreringsdato ${migreringsdato.tilKortString()}. " +
                    "Ved behov for vurdering før dette, må behandlingen henlegges, " +
                    "og migreringstidspunktet endres ved å opprette en ny migreringsbehandling.",
        )
    }
}
