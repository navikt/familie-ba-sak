package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import java.time.LocalDate

internal sealed class Vilkårbeskrivelsegrunnlag {
    abstract val vilkår: Vilkår
    abstract val utfall: Utfall

    enum class Utfall {
        IKKE_OPPFYLT,
        KUNNE_IKKE_VURDERES,
        ;

        companion object {
            fun opprett(
                personResultat: PersonResultat,
                vilkår: Vilkår,
            ): Utfall {
                val erIkkeOppfylt = personResultat.vilkårResultater.filter { it.vilkårType == vilkår }.any { it.resultat == Resultat.IKKE_OPPFYLT }
                return if (erIkkeOppfylt) {
                    IKKE_OPPFYLT
                } else {
                    KUNNE_IKKE_VURDERES
                }
            }
        }
    }

    data class Søker(
        override val vilkår: Vilkår,
        override val utfall: Utfall,
    ) : Vilkårbeskrivelsegrunnlag() {
        companion object {
            fun opprett(vilkårSomKreverManuellBehandling: Pair<PersonResultat, VilkårResultat>): Søker {
                val personResultat = vilkårSomKreverManuellBehandling.first
                val vilkår = vilkårSomKreverManuellBehandling.second.vilkårType

                return Søker(
                    vilkår = vilkår,
                    utfall = Utfall.opprett(personResultat, vilkår),
                )
            }
        }
    }

    data class Barn(
        override val vilkår: Vilkår,
        override val utfall: Utfall,
        val fødselsdato: LocalDate,
    ) : Vilkårbeskrivelsegrunnlag() {
        companion object {
            fun opprett(
                vilkårSomKreverManuellBehandling: Pair<PersonResultat, VilkårResultat>,
                fødselsdatoerForBarn: Map<Aktør, LocalDate>,
            ): Barn {
                val personResultat = vilkårSomKreverManuellBehandling.first
                val vilkår = vilkårSomKreverManuellBehandling.second.vilkårType
                val fødselsdato = fødselsdatoerForBarn[personResultat.aktør]

                if (fødselsdato == null) {
                    throw Feil("Fant ikke fødselsdato for barn for vilkår $vilkår.")
                }

                return Barn(
                    vilkår = vilkår,
                    utfall = Utfall.opprett(personResultat, vilkår),
                    fødselsdato = fødselsdato,
                )
            }
        }
    }
}
