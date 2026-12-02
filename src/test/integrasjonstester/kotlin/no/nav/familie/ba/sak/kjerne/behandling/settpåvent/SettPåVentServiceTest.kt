package no.nav.familie.ba.sak.kjerne.behandling.settpåvent

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.datagenerator.randomBarnFødselsdato
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.datagenerator.randomSøkerFødselsdato
import no.nav.familie.ba.sak.fake.FakePersonopplysningerService.Companion.leggTilPersonInfo
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingService
import no.nav.familie.ba.sak.kjerne.behandling.SettPåMaskinellVentÅrsak
import no.nav.familie.ba.sak.kjerne.behandling.SnikeIKøenService
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingRepository
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingStatus
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.brev.BrevmalService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.kjerne.steg.StegType
import no.nav.familie.ba.sak.kjerne.vedtak.VedtakService
import no.nav.familie.ba.sak.kjerne.vedtak.tilbakekrevingsvedtakmotregning.TilbakekrevingsvedtakMotregningService
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.VedtaksperiodeService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.VilkårsvurderingService
import no.nav.familie.ba.sak.kjørbehandling.kjørStegprosessForFGB
import no.nav.familie.ba.sak.task.TaBehandlingerEtterVentefristAvVentTask
import no.nav.familie.prosessering.domene.Task
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.catchThrowable
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.repository.findByIdOrNull
import java.time.LocalDate

class SettPåVentServiceTest(
    @param:Autowired private val fagsakService: FagsakService,
    @param:Autowired private val behandlingService: BehandlingService,
    @param:Autowired private val behandlingRepository: BehandlingRepository,
    @param:Autowired private val stegService: StegService,
    @param:Autowired private val settPåVentService: SettPåVentService,
    @param:Autowired private val vedtakService: VedtakService,
    @param:Autowired private val persongrunnlagService: PersongrunnlagService,
    @param:Autowired private val vilkårsvurderingService: VilkårsvurderingService,
    @param:Autowired private val vedtaksperiodeService: VedtaksperiodeService,
    @param:Autowired private val settPåVentRepository: SettPåVentRepository,
    @param:Autowired private val taBehandlingerEtterVentefristAvVentTask: TaBehandlingerEtterVentefristAvVentTask,
    @param:Autowired private val brevmalService: BrevmalService,
    @param:Autowired private val snikeIKøenService: SnikeIKøenService,
    @param:Autowired private val tilbakekrevingsvedtakMotregningService: TilbakekrevingsvedtakMotregningService,
) : AbstractSpringIntegrationTest() {
    private val frist = LocalDate.now().plusDays(DAGER_FRIST_FOR_AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING)

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `Kan sette en behandling på vent hvis statusen er utredes`(årsak: SettPåVentÅrsak) {
        // Arrange
        val behandling = opprettBehandling()

        // Act
        val settBehandlingPåVent =
            settPåVentService.settBehandlingPåVent(
                behandling.id,
                frist,
                årsak,
            )

        // Assert
        assertThat(settBehandlingPåVent.behandling.id).isEqualTo(behandling.id)
        assertThat(settBehandlingPåVent.frist).isEqualTo(frist)
        assertThat(settBehandlingPåVent.årsak).isEqualTo(årsak)
        assertThat(settBehandlingPåVent.aktiv).isTrue()

        assertThat(behandlingRepository.finnBehandling(behandling.id).status).isEqualTo(BehandlingStatus.SATT_PÅ_VENT)
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `gjenopprett behandling skal sette status til utredes på nytt`(årsak: SettPåVentÅrsak) {
        // Arrange
        val behandling = opprettBehandling()

        // Act
        settPåVentService.settBehandlingPåVent(
            behandling.id,
            frist,
            årsak,
        )
        val behandlingEtterSattPåVent = behandlingRepository.finnBehandling(behandling.id).status
        val gjenopptattSettPåVent = settPåVentService.gjenopptaBehandling(behandling.id)

        // Assert
        assertThat(gjenopptattSettPåVent.aktiv).isFalse()
        assertThat(behandling.status).isEqualTo(BehandlingStatus.UTREDES)
        assertThat(behandlingEtterSattPåVent).isEqualTo(BehandlingStatus.SATT_PÅ_VENT)
        assertThat(behandlingRepository.finnBehandling(behandling.id).status).isEqualTo(BehandlingStatus.UTREDES)
    }

    @ParameterizedTest
    @EnumSource(
        value = BehandlingStatus::class,
        names = ["UTREDES"],
        mode = EnumSource.Mode.EXCLUDE,
    )
    fun `Skal ikke kunne sette en behandling på vent hvis den ikke har status utredes`(status: BehandlingStatus) {
        assertThatThrownBy {
            settPåVentService.settBehandlingPåVent(
                opprettBehandling(status).id,
                LocalDate.now().plusDays(3),
                SettPåVentÅrsak.AVVENTER_DOKUMENTASJON,
            )
        }.hasMessageContaining("har status=$status og kan ikke settes på vent")
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `Kan ikke endre på behandling etter at den er satt på vent`(årsak: SettPåVentÅrsak) {
        // Arrange
        val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
        val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())

        val behandlingEtterVilkårsvurderingSteg =
            kjørStegprosessForFGB(
                søkerFnr = søkerFnr,
                barnasIdenter = listOf(barnFnr),
                tilSteg = StegType.VILKÅRSVURDERING,
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                persongrunnlagService = persongrunnlagService,
                vilkårsvurderingService = vilkårsvurderingService,
                stegService = stegService,
                vedtaksperiodeService = vedtaksperiodeService,
                brevmalService = brevmalService,
            )

        val behandlingId = behandlingEtterVilkårsvurderingSteg.id
        settPåVentService.settBehandlingPåVent(
            behandlingId = behandlingId,
            frist = frist,
            årsak = årsak,
        )

        // Act & Assert
        assertThrows<FunksjonellFeil> {
            stegService.håndterBehandlingsresultat(behandlingRepository.finnBehandling(behandlingId))
        }
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `Kan endre på behandling etter venting er deaktivert`(årsak: SettPåVentÅrsak) {
        // Arrange
        val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
        val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
        val behandlingEtterVilkårsvurderingSteg =
            kjørStegprosessForFGB(
                søkerFnr = søkerFnr,
                barnasIdenter = listOf(barnFnr),
                tilSteg = StegType.VILKÅRSVURDERING,
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                persongrunnlagService = persongrunnlagService,
                vilkårsvurderingService = vilkårsvurderingService,
                stegService = stegService,
                vedtaksperiodeService = vedtaksperiodeService,
                brevmalService = brevmalService,
            )

        settPåVentService.settBehandlingPåVent(
            behandlingId = behandlingEtterVilkårsvurderingSteg.id,
            frist = frist,
            årsak = årsak,
        )

        val nå = LocalDate.now()

        // Act
        val settPåVent =
            settPåVentService.gjenopptaBehandling(
                behandlingId = behandlingEtterVilkårsvurderingSteg.id,
                nå = nå,
            )

        // Assert
        Assertions.assertEquals(
            nå,
            settPåVentRepository.findByIdOrNull(settPåVent.id)!!.tidTattAvVent,
        )

        assertDoesNotThrow {
            stegService.håndterBehandlingsresultat(behandlingEtterVilkårsvurderingSteg)
        }
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `Kan ikke sette ventefrist til før dagens dato`(årsak: SettPåVentÅrsak) {
        // Arrange
        val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
        val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())
        val behandlingEtterVilkårsvurderingSteg =
            kjørStegprosessForFGB(
                søkerFnr = søkerFnr,
                barnasIdenter = listOf(barnFnr),
                tilSteg = StegType.VILKÅRSVURDERING,
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                persongrunnlagService = persongrunnlagService,
                vilkårsvurderingService = vilkårsvurderingService,
                stegService = stegService,
                vedtaksperiodeService = vedtaksperiodeService,
                brevmalService = brevmalService,
            )

        // Act & Assert
        assertThrows<FunksjonellFeil> {
            settPåVentService.settBehandlingPåVent(
                behandlingId = behandlingEtterVilkårsvurderingSteg.id,
                frist = LocalDate.now().minusDays(1),
                årsak = årsak,
            )
        }
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `Kan oppdatere sett på vent på behandling`(årsak: SettPåVentÅrsak) {
        // Arrange
        val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
        val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())

        val behandlingEtterVilkårsvurderingSteg =
            kjørStegprosessForFGB(
                søkerFnr = søkerFnr,
                barnasIdenter = listOf(barnFnr),
                tilSteg = StegType.VILKÅRSVURDERING,
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                persongrunnlagService = persongrunnlagService,
                vilkårsvurderingService = vilkårsvurderingService,
                stegService = stegService,
                vedtaksperiodeService = vedtaksperiodeService,
                brevmalService = brevmalService,
            )

        val behandlingId = behandlingEtterVilkårsvurderingSteg.id

        val settPåVent =
            settPåVentRepository.save(
                SettPåVent(
                    behandling = behandlingEtterVilkårsvurderingSteg,
                    frist = frist,
                    årsak = årsak,
                ),
            )

        Assertions.assertEquals(frist, settPåVentService.finnAktivSettPåVentPåBehandling(behandlingId)!!.frist)

        val nyFrist = LocalDate.now().plusDays(9)

        // Act
        settPåVent.frist = nyFrist
        settPåVentRepository.save(settPåVent)

        // Assert
        Assertions.assertEquals(nyFrist, settPåVentService.finnAktivSettPåVentPåBehandling(behandlingId)!!.frist)
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `Skal gjennopta behandlinger etter ventefristen`(årsak: SettPåVentÅrsak) {
        // Arrange
        val søkerFnr = leggTilPersonInfo(randomSøkerFødselsdato())
        val barnFnr = leggTilPersonInfo(randomBarnFødselsdato())

        val behandling1 =
            kjørStegprosessForFGB(
                søkerFnr = søkerFnr,
                barnasIdenter = listOf(barnFnr),
                tilSteg = StegType.VILKÅRSVURDERING,
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                persongrunnlagService = persongrunnlagService,
                vilkårsvurderingService = vilkårsvurderingService,
                stegService = stegService,
                vedtaksperiodeService = vedtaksperiodeService,
                brevmalService = brevmalService,
            )

        val søker2Fnr = leggTilPersonInfo(randomSøkerFødselsdato())
        val behandling2 =
            kjørStegprosessForFGB(
                søkerFnr = søker2Fnr,
                barnasIdenter = listOf(barnFnr),
                tilSteg = StegType.VILKÅRSVURDERING,
                fagsakService = fagsakService,
                vedtakService = vedtakService,
                persongrunnlagService = persongrunnlagService,
                vilkårsvurderingService = vilkårsvurderingService,
                stegService = stegService,
                vedtaksperiodeService = vedtaksperiodeService,
                brevmalService = brevmalService,
            )

        settPåVentService
            .settBehandlingPåVent(
                behandlingId = behandling1.id,
                frist = frist,
                årsak = årsak,
            ).let {
                settPåVentRepository.save(it.copy(frist = LocalDate.now().minusDays(1)))
            }

        settPåVentService.settBehandlingPåVent(
            behandlingId = behandling2.id,
            frist = frist,
            årsak = årsak,
        )

        // Act
        taBehandlingerEtterVentefristAvVentTask.doTask(
            Task(
                type = TaBehandlingerEtterVentefristAvVentTask.TASK_STEP_TYPE,
                payload = "",
            ),
        )

        // Assert
        Assertions.assertNull(settPåVentRepository.findByBehandlingIdAndAktiv(behandling1.id, true))
        Assertions.assertNotNull(settPåVentRepository.findByBehandlingIdAndAktiv(behandling2.id, true))
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class)
    fun `Skal ikke kunne gjenoppta behandlingen hvis den er satt på maskinell vent`(årsak: SettPåVentÅrsak) {
        // Arrange
        val behandling = opprettBehandling()

        settPåVentService.settBehandlingPåVent(
            behandling.id,
            frist,
            årsak,
        )
        snikeIKøenService.settAktivBehandlingPåMaskinellVent(behandling.id, SettPåMaskinellVentÅrsak.SATSENDRING)

        // Act
        val throwable =
            catchThrowable {
                settPåVentService.gjenopptaBehandling(behandling.id)
            }

        // Assert
        assertThat(throwable).isInstanceOf(FunksjonellFeil::class.java)
        assertThat((throwable as FunksjonellFeil).frontendFeilmelding)
            .isEqualTo("Behandlingen er under maskinell vent, og kan gjenopptas senere.")
    }

    @Test
    fun `Skal kaste feil for årsak AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING med annen frist enn 5 dager`() {
        // Arrange
        val behandling = opprettBehandling()

        // Act & Assert
        val feil =
            assertThrows<Feil> {
                settPåVentService.settBehandlingPåVent(
                    behandlingId = behandling.id,
                    frist = LocalDate.now().plusDays(1),
                    årsak = SettPåVentÅrsak.AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING,
                )
            }

        assertThat(feil.message).isEqualTo(
            "Uventet frist for SettPåVent med årsak AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING for behandling ${behandling.id}. " +
                "Forventet frist er $DAGER_FRIST_FOR_AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING dager, faktisk frist er 1 dager.",
        )
    }

    @Test
    fun `Skal opprette Tilbakekrevingsvedtak motregning for behandlinger som settes på vent med årsak AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING`() {
        // Arrange
        val behandling = opprettBehandling()

        // Act
        val settPåVent =
            settPåVentService.settBehandlingPåVent(
                behandlingId = behandling.id,
                frist = frist,
                årsak = SettPåVentÅrsak.AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING,
            )

        // Assert
        assertThat(settPåVent.årsak).isEqualTo(SettPåVentÅrsak.AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING)
        assertThat(settPåVent.frist).isEqualTo(frist)

        val tilbakekrevingsvedtakMotregning = tilbakekrevingsvedtakMotregningService.finnTilbakekrevingsvedtakMotregning(behandling.id)

        assertThat(tilbakekrevingsvedtakMotregning).isNotNull()
        assertThat(tilbakekrevingsvedtakMotregning!!.behandling.id).isEqualTo(behandling.id)
    }

    @ParameterizedTest
    @EnumSource(value = SettPåVentÅrsak::class, mode = EnumSource.Mode.EXCLUDE, names = ["AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING"])
    fun `Skal ikke opprette Tilbakekrevingsvedtak motregning for behandlinger som settes på vent med annen årsak enn AVVENTER_SAMTYKKE_ULOVFESTET_MOTREGNING`(årsak: SettPåVentÅrsak) {
        // Arrange
        val behandling = opprettBehandling()

        // Act
        settPåVentService.settBehandlingPåVent(
            behandlingId = behandling.id,
            frist = frist,
            årsak = årsak,
        )

        // Assert
        val tilbakekrevingsvedtakMotregning = tilbakekrevingsvedtakMotregningService.finnTilbakekrevingsvedtakMotregning(behandling.id)

        assertThat(tilbakekrevingsvedtakMotregning).isNull()
    }

    private fun opprettBehandling(status: BehandlingStatus = BehandlingStatus.UTREDES): Behandling {
        val fagsak = fagsakService.hentEllerOpprettFagsak(randomFnr())
        val behandling =
            Behandling(
                fagsak = fagsak,
                kategori = BehandlingKategori.NASJONAL,
                underkategori = BehandlingUnderkategori.ORDINÆR,
                type = BehandlingType.REVURDERING,
                opprettetÅrsak = BehandlingÅrsak.NYE_OPPLYSNINGER,
                status = status,
            ).initBehandlingStegTilstand()
        return behandlingService.lagreNyOgDeaktiverGammelBehandling(behandling)
    }
}
