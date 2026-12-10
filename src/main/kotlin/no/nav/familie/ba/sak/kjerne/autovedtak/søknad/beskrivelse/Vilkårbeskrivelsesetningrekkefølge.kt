package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse.Vilkårbeskrivelsegrunnlag.Utfall
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import java.time.LocalDate

/**
 * Bestemmer rekkefølgen på setningene i beskrivelsen som vises i Gosys-oppgaven og i historikken i BA-sak
 * når automatisk behandling av søknad stopper på vilkårsvurderingen.
 *
 * Setningene sorteres etter disse kriteriene, i prioritert rekkefølge:
 * 1. Utfall: Vilkår som er vurdert og «ikke oppfylt» kommer før vilkår som «kunne ikke vurderes automatisk».
 *    Saksbehandler ser dermed først hva systemet faktisk har tatt stilling til.
 * 2. Hvem setningen gjelder: Søker nevnes først. Setninger som bare gjelder søker kommer før setninger som
 *    gjelder både søker og barn, som igjen kommer før setninger som bare gjelder barn.
 * 3. Eldste barn: Blant setninger som gjelder barn, kommer setningen med det eldste barnet (tidligste
 *    fødselsdato) først. Setninger som bare gjelder søker har ingen fødselsdato og påvirkes ikke.
 * 4. Vilkår: Hvis alt over er likt, for eksempel når samme barn ikke oppfyller flere vilkår, sorteres
 *    setningene etter en fast rekkefølge på vilkårene: «Er under 18 år», «Bor med søker», «Gift/partnerskap»,
 *    «Bosatt i riket», «Lovlig opphold» og «Utvidet barnetrygd». Dette gir en stabil og forutsigbar rekkefølge.
 *
 * Eksempel:
 * - Vilkår «Lovlig opphold» for søker er ikke oppfylt.
 * - Vilkår «Bosatt i riket» for søker og for barnet født 01.01.2020 er ikke oppfylt.
 * - Vilkår «Er under 18 år» for barnet født 01.01.2020 er ikke oppfylt.
 * - Vilkår «Bor med søker» for barnet født 01.01.2020 er ikke oppfylt.
 * - Vilkår «Gift/partnerskap» for barnet født 02.02.2024 er ikke oppfylt.
 * - Vilkår «Bosatt i riket» for barnet født 02.02.2024 kunne ikke vurderes automatisk og er ikke preutfylt.
 */
internal object Vilkårbeskrivelsesetningrekkefølge : Comparator<Vilkårbeskrivelsesetning> {
    private val rekkefølge: Comparator<Vilkårbeskrivelsesetning> =
        compareBy<Vilkårbeskrivelsesetning> { utfallRekkefølge(it) }
            .thenBy { hvemRekkefølge(it) }
            .thenBy { eldsteBarnsFødselsdato(it) }
            .thenBy { vilkårRekkefølge(it) }

    override fun compare(
        a: Vilkårbeskrivelsesetning,
        b: Vilkårbeskrivelsesetning,
    ): Int = rekkefølge.compare(a, b)

    private fun utfallRekkefølge(vilkårbeskrivelsesetning: Vilkårbeskrivelsesetning): Int =
        when (vilkårbeskrivelsesetning.utfall) {
            Utfall.IKKE_OPPFYLT -> 0
            Utfall.KUNNE_IKKE_VURDERES -> 1
        }

    private fun vilkårRekkefølge(vilkårbeskrivelsesetning: Vilkårbeskrivelsesetning): Int =
        when (vilkårbeskrivelsesetning.vilkår) {
            Vilkår.UNDER_18_ÅR -> 0
            Vilkår.BOR_MED_SØKER -> 1
            Vilkår.GIFT_PARTNERSKAP -> 2
            Vilkår.BOSATT_I_RIKET -> 3
            Vilkår.LOVLIG_OPPHOLD -> 4
            Vilkår.UTVIDET_BARNETRYGD -> 5
        }

    private fun hvemRekkefølge(vilkårbeskrivelsesetning: Vilkårbeskrivelsesetning): Int =
        when (vilkårbeskrivelsesetning) {
            is Vilkårbeskrivelsesetning.Søker -> 0
            is Vilkårbeskrivelsesetning.SøkerOgBarn -> 1
            is Vilkårbeskrivelsesetning.Barn -> 2
        }

    private fun eldsteBarnsFødselsdato(vilkårbeskrivelsesetning: Vilkårbeskrivelsesetning): LocalDate? =
        when (vilkårbeskrivelsesetning) {
            is Vilkårbeskrivelsesetning.Søker -> null
            is Vilkårbeskrivelsesetning.Barn -> vilkårbeskrivelsesetning.barnasFødselsdatoer.min()
            is Vilkårbeskrivelsesetning.SøkerOgBarn -> vilkårbeskrivelsesetning.barnasFødselsdatoer.min()
        }
}
