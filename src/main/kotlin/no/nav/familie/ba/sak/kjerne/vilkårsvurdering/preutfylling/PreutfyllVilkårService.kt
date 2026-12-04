package no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling

import no.nav.familie.ba.sak.config.featureToggle.FeatureToggle
import no.nav.familie.ba.sak.config.featureToggle.FeatureToggleService
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType.FØRSTEGANGSBEHANDLING
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType.REVURDERING
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.søknad.SøknadService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.PreutfyllVilkårService.Companion.IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT
import org.springframework.stereotype.Service

@Service
class PreutfyllVilkårService(
    private val preutfyllLovligOppholdService: PreutfyllLovligOppholdService,
    private val preutfyllBorMedSøkerService: PreutfyllBorMedSøkerService,
    private val preutfyllBosattIRiketService: PreutfyllBosattIRiketService,
    private val preutfyllBosattIRiketForFødselshendelserService: PreutfyllBosattIRiketForFødselshendelserService,
    private val persongrunnlagService: PersongrunnlagService,
    private val søknadService: SøknadService,
    private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    private val featureToggleService: FeatureToggleService,
) {
    fun preutfyllVilkår(vilkårsvurdering: Vilkårsvurdering) {
        val behandling = vilkårsvurdering.behandling

        if (behandling.kategori == BehandlingKategori.EØS) return
        if (behandling.fagsak.type == FagsakType.SKJERMET_BARN) return

        val aktørerVilkårSkalPreutfyllesFor =
            when (behandling.type) {
                FØRSTEGANGSBEHANDLING -> {
                    hentSøkerOgBarnIBehandling(behandling)
                }

                REVURDERING -> {
                    if (!featureToggleService.isEnabled(FeatureToggle.PREUTFYLL_VILKÅR_REVURDERING_SØKNAD)) return
                    if (behandling.opprettetÅrsak != BehandlingÅrsak.SØKNAD) return

                    finnNyeAktørerIBehandling(behandling)
                }

                else -> {
                    return
                }
            }.ifEmpty { return }

        persongrunnlagService.oppdaterRegisteropplysninger(behandling.id)
        val digitalSøknad = søknadService.finnDigitalSøknad(behandling.id)

        preutfyllLovligOppholdService.preutfyllLovligOpphold(vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor)
        preutfyllBorMedSøkerService.preutfyllBorMedSøker(vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor, digitalSøknad)
        preutfyllBosattIRiketService.preutfyllBosattIRiket(vilkårsvurdering, aktørerVilkårSkalPreutfyllesFor, digitalSøknad)
    }

    private fun finnNyeAktørerIBehandling(behandling: Behandling): List<Aktør> {
        val aktørerIInneværendeBehandling = hentSøkerOgBarnIBehandling(behandling)

        val aktørerIForrigeBehandling =
            behandlingHentOgPersisterService
                .hentForrigeBehandlingSomErVedtatt(behandling)
                ?.let { hentSøkerOgBarnIBehandling(it) }
                ?: emptyList()

        return aktørerIInneværendeBehandling - aktørerIForrigeBehandling.toSet()
    }

    private fun hentSøkerOgBarnIBehandling(behandling: Behandling): List<Aktør> =
        persongrunnlagService
            .hentAktivThrows(behandling.id)
            .søkerOgBarn
            .map { it.aktør }

    fun preutfyllBosattIRiketForFødselshendelseBehandlinger(
        vilkårsvurdering: Vilkårsvurdering,
        barnSomSkalVurderesIFødselshendelse: List<String>? = null,
    ) {
        val identerVilkårSkalPreutfyllesFor =
            barnSomSkalVurderesIFødselshendelse?.let {
                if (vilkårsvurdering.behandling.type == FØRSTEGANGSBEHANDLING) {
                    it +
                        vilkårsvurdering.behandling.fagsak.aktør
                            .aktivFødselsnummer()
                } else {
                    it
                }
            }

        preutfyllBosattIRiketForFødselshendelserService.preutfyllBosattIRiket(
            vilkårsvurdering = vilkårsvurdering,
            identerVilkårSkalPreutfyllesFor = identerVilkårSkalPreutfyllesFor,
        )
    }

    companion object {
        const val PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT = "Fylt ut automatisk fra registerdata i PDL\n"
        const val IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT = "Ikke fylt ut automatisk\n"
        const val PREUTFYLLING_FEILET_ÅRSAK = "Automatisk behandling kunne ikke gjennomføres på grunn av feil ved innhenting av registerdata."
        const val UKRAINSK_STATSBORGERSKAP_ÅRSAK = "Personen har ukrainsk statsborgerskap og må vurderes manuelt."
    }
}

fun PersonResultat.settVilkårTilIkkeVurdert(
    vilkårType: Vilkår,
    årsak: String,
) {
    vilkårResultater.removeIf { it.vilkårType == vilkårType }
    vilkårResultater.add(
        VilkårResultat(
            personResultat = this,
            erAutomatiskVurdert = false,
            resultat = Resultat.IKKE_VURDERT,
            vilkårType = vilkårType,
            begrunnelse = "$IKKE_PREUTFYLT_VILKÅR_BEGRUNNELSE_OVERSKRIFT- $årsak",
            sistEndretIBehandlingId = vilkårsvurdering.behandling.id,
            erOpprinneligPreutfyltIBehandling = vilkårsvurdering.behandling.id,
        ),
    )
}
