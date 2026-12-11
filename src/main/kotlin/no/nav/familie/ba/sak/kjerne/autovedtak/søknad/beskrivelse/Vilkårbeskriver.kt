package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.SØKNADEN_MÅ_BEHANDLES_MANUELT
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import java.time.LocalDate

object Vilkårbeskriver {
    fun lagBeskrivelseForVilkårSomKreverManuellKontroll(
        vilkårSomKreverManuellBehandling: List<Pair<PersonResultat, VilkårResultat>>,
        fødselsdatoerForBarn: Map<Aktør, LocalDate>,
    ): String {
        val søkersVilkårSomKreverManuellBehandling = vilkårSomKreverManuellBehandling.filter { it.first.erSøkersResultater() }
        val barnasVilkårSomKreverManuellBehandling = vilkårSomKreverManuellBehandling.filterNot { it.first.erSøkersResultater() }

        val vilkårbeskrivelsegrunnlagForSøker = søkersVilkårSomKreverManuellBehandling.map { Vilkårbeskrivelsegrunnlag.Søker.opprett(it) }
        val vilkårbeskrivelsegrunnlagForBarna = barnasVilkårSomKreverManuellBehandling.map { Vilkårbeskrivelsegrunnlag.Barn.opprett(it, fødselsdatoerForBarn) }

        val vilkårbeskrivelsegrunnlag = vilkårbeskrivelsegrunnlagForSøker + vilkårbeskrivelsegrunnlagForBarna

        val vilkårbeskrivelsesetninger =
            vilkårbeskrivelsegrunnlag
                .groupBy { it.vilkår to it.utfall }
                .values
                .map { Vilkårbeskrivelsesetning.opprett(it) }
                .sortedWith(Vilkårbeskrivelsesetningrekkefølge)
                .map { it.tilTekst() }

        val setninger = mutableListOf<String>()
        setninger.addAll(vilkårbeskrivelsesetninger)
        setninger.add(SØKNADEN_MÅ_BEHANDLES_MANUELT)

        return setninger.joinToString("\n")
    }
}
