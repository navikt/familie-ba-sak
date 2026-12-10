package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.common.Utils.slåSammen
import no.nav.familie.ba.sak.common.tilddMMyyyy
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse.Vilkårbeskrivelsegrunnlag.Utfall
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import java.time.LocalDate

internal sealed class Vilkårbeskrivelsesetning {
    abstract val vilkår: Vilkår
    abstract val utfall: Utfall
    protected abstract val hvem: String

    data class Søker(
        override val vilkår: Vilkår,
        override val utfall: Utfall,
    ) : Vilkårbeskrivelsesetning() {
        override val hvem = "søker"
    }

    data class Barn(
        override val vilkår: Vilkår,
        override val utfall: Utfall,
        val barnasFødselsdatoer: List<LocalDate>,
    ) : Vilkårbeskrivelsesetning() {
        override val hvem = lagBarnTekst(barnasFødselsdatoer)
    }

    data class SøkerOgBarn(
        override val vilkår: Vilkår,
        override val utfall: Utfall,
        val barnasFødselsdatoer: List<LocalDate>,
    ) : Vilkårbeskrivelsesetning() {
        override val hvem = "søker og for ${lagBarnTekst(barnasFødselsdatoer)}"
    }

    fun tilTekst(): String {
        val utfallTekst =
            when (utfall) {
                Utfall.IKKE_OPPFYLT -> "er ikke oppfylt"
                Utfall.KUNNE_IKKE_VURDERES -> "kunne ikke vurderes automatisk og er ikke preutfylt"
            }
        return "Vilkår «${vilkår.beskrivelse}» for $hvem $utfallTekst."
    }

    companion object {
        fun opprett(vilkårbeskrivelsegrunnlag: List<Vilkårbeskrivelsegrunnlag>): Vilkårbeskrivelsesetning {
            if (vilkårbeskrivelsegrunnlag.isEmpty()) {
                throw Feil("Kan ikke opprette vilkårbeskrivelsesetning uten vilkårbeskrivelsegrunnlag.")
            }

            val vilkår = vilkårbeskrivelsegrunnlag.first().vilkår
            val utfall = vilkårbeskrivelsegrunnlag.first().utfall

            if (vilkårbeskrivelsegrunnlag.any { it.vilkår != vilkår }) {
                throw Feil("Alle vilkårbeskrivelsegrunnlag i en vilkårbeskrivelsesetning må ha samme vilkår.")
            }

            if (vilkårbeskrivelsegrunnlag.any { it.utfall != utfall }) {
                throw Feil("Alle vilkårbeskrivelsegrunnlag i en vilkårbeskrivelsesetning må ha samme utfall.")
            }

            val gjelderSøker = vilkårbeskrivelsegrunnlag.any { it is Vilkårbeskrivelsegrunnlag.Søker }
            val gjelderBarna = vilkårbeskrivelsegrunnlag.any { it is Vilkårbeskrivelsegrunnlag.Barn }

            val barnasFødselsdatoer = vilkårbeskrivelsegrunnlag.filterIsInstance<Vilkårbeskrivelsegrunnlag.Barn>().map { it.fødselsdato }.sorted()

            return when {
                gjelderSøker && gjelderBarna -> SøkerOgBarn(vilkår, utfall, barnasFødselsdatoer)
                gjelderSøker -> Søker(vilkår, utfall)
                else -> Barn(vilkår, utfall, barnasFødselsdatoer)
            }
        }

        private fun lagBarnTekst(barnasFødselsdatoer: List<LocalDate>): String {
            val unikeFødselsdatoer = barnasFødselsdatoer.distinct().map { it.tilddMMyyyy() }
            return when {
                barnasFødselsdatoer.size == 1 -> "barnet født ${unikeFødselsdatoer.single()}"
                unikeFødselsdatoer.size == 1 -> "${antallBarnTekst(barnasFødselsdatoer.size)} født ${unikeFødselsdatoer.single()}"
                else -> "barna født ${unikeFødselsdatoer.slåSammen()}"
            }
        }

        private fun antallBarnTekst(antall: Int): String =
            when (antall) {
                2 -> "begge barna"
                3 -> "de tre barna"
                4 -> "de fire barna"
                5 -> "de fem barna"
                else -> "de $antall barna"
            }
    }
}
