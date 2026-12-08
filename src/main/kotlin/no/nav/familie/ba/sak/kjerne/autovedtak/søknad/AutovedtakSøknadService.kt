package no.nav.familie.ba.sak.kjerne.autovedtak.søknad

import no.nav.familie.ba.sak.common.AutovedtakMåBehandlesManueltFeil
import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.kjerne.autovedtak.AutovedtakBehandlingService
import no.nav.familie.ba.sak.kjerne.autovedtak.AutovedtakService
import no.nav.familie.ba.sak.kjerne.autovedtak.AutovedtakStegService
import no.nav.familie.ba.sak.kjerne.autovedtak.SøknadData
import no.nav.familie.ba.sak.kjerne.behandling.HenleggBehandlingInfoDto
import no.nav.familie.ba.sak.kjerne.behandling.HenleggÅrsak
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.simulering.SimuleringService
import no.nav.familie.ba.sak.kjerne.steg.FiltrerAutomatiskBehandlingData
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.kjerne.steg.StegType
import no.nav.familie.ba.sak.sikkerhet.SikkerhetContext
import no.nav.familie.ba.sak.statistikk.automatiskbehandlingavSoknadStatistikk.AutovedtakSøknadStatistikkService
import no.nav.familie.ba.sak.task.IverksettMotOppdragTask
import no.nav.familie.prosessering.internal.TaskService
import org.springframework.stereotype.Service

@Service
class AutovedtakSøknadService(
    private val autovedtakService: AutovedtakService,
    private val simuleringService: SimuleringService,
    private val taskService: TaskService,
    private val autovedtakSøknadBegrunnelseService: AutovedtakSøknadBegrunnelseService,
    private val autovedtakSøknadValideringService: AutovedtakSøknadValideringService,
    private val stegService: StegService,
    private val autovedtakSøknadStatistikkService: AutovedtakSøknadStatistikkService,
    private val filtreringsreglerSøknadService: FiltreringsreglerSøknadService,
) : AutovedtakBehandlingService<SøknadData> {
    override fun skalAutovedtakBehandles(behandlingsdata: SøknadData): Boolean = true

    override fun kjørBehandling(behandlingsdata: SøknadData): String {
        val automatiskBehandling = opprettAutomatiskBehandlingOgKjørFiltreringsregler(behandlingsdata)

        if (automatiskBehandling.steg == StegType.HENLEGG_BEHANDLING) {
            return henleggBehandlingOgOpprettManuellBehandling(
                automatiskBehandling = automatiskBehandling,
                behandlingsdata = behandlingsdata,
                begrunnelse = "Søknaden oppfyller ikke filtreringsreglene for automatisk behandling.",
                begrunnelseIOppgave = filtreringsreglerSøknadService.hentBegrunnelseForStoppIFiltreringsreglene(automatiskBehandling.id),
            )
        }

        return try {
            vedtaAutomatisk(behandling = automatiskBehandling, behandlingsdata = behandlingsdata)
        } catch (feil: AutovedtakMåBehandlesManueltFeil) {
            val feil = feil as? AutovedtakSøknadMåBehandlesManueltFeil
            if (feil == null || feil.årsaker.isEmpty()) {
                throw Feil("Manglende eller tom liste med statistikkårsaker for automatisk behandling av søknad")
            }

            autovedtakSøknadStatistikkService.lagreÅrsaker(automatiskBehandling.id, feil.årsaker)
            // Kaster ikke videre fordi henleggelsen må committes sammen med resten av transaksjonen.
            henleggBehandlingOgOpprettManuellBehandling(
                automatiskBehandling = automatiskBehandling,
                behandlingsdata = behandlingsdata,
                begrunnelse = feil.beskrivelse,
                begrunnelseIOppgave = feil.oppgavebeskrivelse,
            )
        }
    }

    private fun opprettAutomatiskBehandlingOgKjørFiltreringsregler(behandlingsdata: SøknadData): Behandling {
        val behandling =
            stegService.håndterNyBehandling(
                behandlingsdata.nyBehandling.copy(
                    behandlingType = BehandlingType.FØRSTEGANGSBEHANDLING,
                    behandlingÅrsak = BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD,
                    skalBehandlesAutomatisk = true,
                ),
            )

        return stegService.håndterFiltreringsreglerForAutomatiskeBehandlinger(
            behandling = behandling,
            filtrerAutomatiskBehandlingData =
                FiltrerAutomatiskBehandlingData(
                    søkersIdent = behandlingsdata.søkersIdent,
                    barnasIdenter = behandlingsdata.nyBehandling.barnasIdenter,
                ),
        )
    }

    private fun vedtaAutomatisk(
        behandling: Behandling,
        behandlingsdata: SøknadData,
    ): String {
        val behandlingEtterVilkårsvurdering = stegService.håndterVilkårsvurdering(behandling)
        autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(behandlingEtterVilkårsvurdering)
        autovedtakSøknadValideringService.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(behandlingEtterVilkårsvurdering)

        val behandlingEtterBehandlingsresultat = stegService.håndterBehandlingsresultat(behandlingEtterVilkårsvurdering)
        autovedtakSøknadValideringService.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(behandlingEtterBehandlingsresultat)
        autovedtakSøknadValideringService.validerAtBehandlingIkkeHarOverlappendeAndeler(behandlingEtterBehandlingsresultat)
        autovedtakSøknadValideringService.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(behandlingEtterBehandlingsresultat)
        autovedtakSøknadValideringService.validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(behandlingEtterBehandlingsresultat)
        autovedtakSøknadValideringService.validerAtIngenUtbetalingerOverstiger100Prosent(behandlingEtterBehandlingsresultat)

        val simulering = simuleringService.oppdaterSimuleringPåBehandling(behandlingEtterBehandlingsresultat)
        autovedtakSøknadValideringService.validerAtSimuleringGirUtbetalingUtenFeilutbetaling(simulering)

        if (behandlingEtterBehandlingsresultat.steg != StegType.IVERKSETT_MOT_OPPDRAG) {
            throw Feil("Ugyldig neste steg ${behandlingEtterBehandlingsresultat.steg} for behandlingsårsak ${BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD} for fagsak=${behandlingsdata.nyBehandling.fagsakId}")
        }

        autovedtakSøknadBegrunnelseService.begrunnAutovedtakForSøknad(behandlingEtterBehandlingsresultat)

        val opprettetVedtak = autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(behandlingEtterBehandlingsresultat)

        taskService.save(
            IverksettMotOppdragTask.opprettTask(
                behandlingEtterBehandlingsresultat,
                opprettetVedtak,
                SikkerhetContext.hentSaksbehandler(),
            ),
        )

        return AutovedtakStegService.BEHANDLING_FERDIG
    }

    private fun henleggBehandlingOgOpprettManuellBehandling(
        automatiskBehandling: Behandling,
        behandlingsdata: SøknadData,
        begrunnelse: String,
        begrunnelseIOppgave: String,
    ): String {
        stegService.håndterHenleggBehandling(
            behandling = automatiskBehandling,
            henleggBehandlingInfo =
                HenleggBehandlingInfoDto(
                    årsak = HenleggÅrsak.AUTOMATISK_HENLAGT,
                    begrunnelse = begrunnelse,
                ),
        )

        stegService.håndterNyBehandling(
            behandlingsdata.nyBehandling.copy(
                behandlingÅrsak = BehandlingÅrsak.SØKNAD,
                oppgavebeskrivelse = begrunnelseIOppgave,
            ),
        )

        return "Automatisk behandling av søknad er henlagt og sendt til manuell behandling: $begrunnelse"
    }
}
