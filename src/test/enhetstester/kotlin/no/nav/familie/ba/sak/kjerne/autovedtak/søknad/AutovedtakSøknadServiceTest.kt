package no.nav.familie.ba.sak.kjerne.autovedtak.søknad

import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import no.nav.familie.ba.sak.common.AutovedtakMåBehandlesManueltFeil
import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagFagsak
import no.nav.familie.ba.sak.datagenerator.lagVedtak
import no.nav.familie.ba.sak.datagenerator.lagØkonomiSimuleringMottaker
import no.nav.familie.ba.sak.kjerne.autovedtak.AutovedtakService
import no.nav.familie.ba.sak.kjerne.autovedtak.AutovedtakStegService
import no.nav.familie.ba.sak.kjerne.autovedtak.SøknadData
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.BARN_VILKÅR_BOSATT_I_RIKET
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.BEHANDLINGSRESULTAT_IKKE_INNVILGET
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.ENDREDE_ANDELER_FOR_BARN_UTEN_FREMSTILT_KRAV
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.INGEN_UTBETALING
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.OVERLAPP_ANDELER_FOR_BARN
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.OVERLAPP_TIDLIGERE_UTBETALING
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.SØKER_VILKÅR_BOSATT_I_RIKET
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.UTBETALING_OVER_100_PROSENT_BARN
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.VILKÅRSVURDERING_INNEHOLDER_BEGRUNNELSE_FOR_MANUELL_KONTROLL
import no.nav.familie.ba.sak.kjerne.behandling.HenleggBehandlingInfoDto
import no.nav.familie.ba.sak.kjerne.behandling.HenleggÅrsak
import no.nav.familie.ba.sak.kjerne.behandling.NyBehandling
import no.nav.familie.ba.sak.kjerne.behandling.Søknadsinfo
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.simulering.SimuleringService
import no.nav.familie.ba.sak.kjerne.steg.StegService
import no.nav.familie.ba.sak.kjerne.steg.StegType
import no.nav.familie.ba.sak.statistikk.automatiskbehandlingavSoknadStatistikk.AutovedtakSøknadStatistikkService
import no.nav.familie.ba.sak.task.IverksettMotOppdragTask
import no.nav.familie.prosessering.domene.Task
import no.nav.familie.prosessering.internal.TaskService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

class AutovedtakSøknadServiceTest {
    private val autovedtakService = mockk<AutovedtakService>()
    private val simuleringService = mockk<SimuleringService>()
    private val taskService = mockk<TaskService>()
    private val autovedtakSøknadBegrunnelseService = mockk<AutovedtakSøknadBegrunnelseService>()
    private val autovedtakSøknadValideringService = mockk<AutovedtakSøknadValideringService>()
    private val stegService = mockk<StegService>()
    private val statistikkService = mockk<AutovedtakSøknadStatistikkService>()
    private val filtreringsreglerSøknadService = mockk<FiltreringsreglerSøknadService>()

    private val autovedtakSøknadService =
        AutovedtakSøknadService(
            autovedtakService = autovedtakService,
            simuleringService = simuleringService,
            taskService = taskService,
            autovedtakSøknadBegrunnelseService = autovedtakSøknadBegrunnelseService,
            autovedtakSøknadValideringService = autovedtakSøknadValideringService,
            stegService = stegService,
            autovedtakSøknadStatistikkService = statistikkService,
            filtreringsreglerSøknadService = filtreringsreglerSøknadService,
        )

    private val fagsak = lagFagsak()
    private val automatiskBehandling =
        lagBehandling(
            fagsak = fagsak,
            årsak = BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD,
            skalBehandlesAutomatisk = true,
            førsteSteg = StegType.VILKÅRSVURDERING,
        )
    private val behandlingEtterVilkårsvurdering =
        lagBehandling(
            fagsak = fagsak,
            årsak = BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD,
            skalBehandlesAutomatisk = true,
            førsteSteg = StegType.BEHANDLINGSRESULTAT,
        )
    private val behandling = lagBehandling(fagsak = fagsak, førsteSteg = StegType.IVERKSETT_MOT_OPPDRAG, resultat = Behandlingsresultat.INNVILGET)
    private val simulering = listOf(lagØkonomiSimuleringMottaker(behandling = behandling))
    private val søkersIdent = "12345678910"
    private val nyBehandling =
        NyBehandling(
            behandlingType = BehandlingType.REVURDERING,
            behandlingÅrsak = BehandlingÅrsak.SØKNAD,
            kategori = BehandlingKategori.EØS,
            underkategori = BehandlingUnderkategori.UTVIDET,
            fagsakId = fagsak.id,
            barnasIdenter = listOf("12345678911"),
            søknadMottattDato = LocalDate.of(2026, 1, 1),
            søknadsinfo =
                Søknadsinfo(
                    journalpostId = "123456789",
                    brevkode = "NAV 33-00.07",
                    erDigital = true,
                ),
        )
    private val søknadData = SøknadData(nyBehandling = nyBehandling, søkersIdent = søkersIdent)

    @Nested
    inner class SkalAutovedtakBehandles {
        @Test
        fun `skal alltid returnere true`() {
            // Act
            val skalAutovedtakBehandles = autovedtakSøknadService.skalAutovedtakBehandles(søknadData)

            // Assert
            assertThat(skalAutovedtakBehandles).isTrue()
        }
    }

    @Nested
    inner class KjørBehandling {
        @BeforeEach
        fun setup() {
            every { stegService.håndterNyBehandling(match { it.behandlingÅrsak == BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD }) } returns automatiskBehandling
            every { stegService.håndterFiltreringsreglerForAutomatiskeBehandlinger(any(), any()) } returns automatiskBehandling
            every { stegService.håndterVilkårsvurdering(automatiskBehandling) } returns behandlingEtterVilkårsvurdering
            justRun { autovedtakSøknadValideringService.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(any()) }
            justRun { autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(any()) }
            every { stegService.håndterBehandlingsresultat(behandlingEtterVilkårsvurdering) } returns behandling
            justRun { autovedtakSøknadValideringService.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(any()) }
            justRun { autovedtakSøknadValideringService.validerAtBehandlingIkkeHarOverlappendeAndeler(any()) }
            justRun { autovedtakSøknadValideringService.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(any()) }
            justRun { autovedtakSøknadValideringService.validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(any()) }
            justRun { autovedtakSøknadValideringService.validerAtIngenUtbetalingerOverstiger100Prosent(any()) }
            every { simuleringService.oppdaterSimuleringPåBehandling(behandling) } returns simulering
            justRun { autovedtakSøknadValideringService.validerAtSimuleringGirUtbetalingUtenFeilutbetaling(any()) }
            justRun { autovedtakSøknadBegrunnelseService.begrunnAutovedtakForSøknad(any()) }
            every { autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(behandling) } returns lagVedtak(behandling = behandling)
            every { taskService.save(any()) } returns mockk()
            every { stegService.håndterHenleggBehandling(any(), any()) } returns behandling
            every { stegService.håndterNyBehandling(match { it.behandlingÅrsak == BehandlingÅrsak.SØKNAD }) } returns lagBehandling(fagsak = fagsak, årsak = BehandlingÅrsak.SØKNAD)
            justRun { statistikkService.lagreÅrsaker(any(), any()) }
        }

        @Test
        fun `skal sende videre én årsak per person og vilkårstype uten å fjerne like barnårsaker`() {
            // Arrange
            val årsaker = listOf(SØKER_VILKÅR_BOSATT_I_RIKET, BARN_VILKÅR_BOSATT_I_RIKET, BARN_VILKÅR_BOSATT_I_RIKET)
            every { autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(any()) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Vilkårsvurderingen er ikke oppfylt", årsaker)

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verifyOrder {
                statistikkService.lagreÅrsaker(automatiskBehandling.id, årsaker)
                stegService.håndterHenleggBehandling(automatiskBehandling, any())
                stegService.håndterNyBehandling(any())
            }
            verify(exactly = 1) { statistikkService.lagreÅrsaker(any(), any()) }
        }

        @Test
        fun `skal lagre kun første valideringsfeil utenfor vilkårsvurderingen`() {
            // Arrange
            every { autovedtakSøknadValideringService.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(any()) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Manuell", BEHANDLINGSRESULTAT_IKKE_INNVILGET)

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verify(exactly = 1) {
                statistikkService.lagreÅrsaker(automatiskBehandling.id, listOf(BEHANDLINGSRESULTAT_IKKE_INNVILGET))
            }
            verify(exactly = 0) { autovedtakSøknadValideringService.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(any()) }
        }

        @Test
        fun `skal la feil ved lagring av statistikk avbryte forsøket`() {
            // Arrange
            every { autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(any()) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Manuell", SØKER_VILKÅR_BOSATT_I_RIKET)
            every { statistikkService.lagreÅrsaker(any(), any()) } throws IllegalStateException("Lagring feilet")

            // Act & Assert
            assertThrows<IllegalStateException> { autovedtakSøknadService.kjørBehandling(søknadData) }
        }

        @Test
        fun `skal validere vilkårsvurderingen før behandlingsresultat, og behandlingen og simuleringen før vedtak`() {
            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verifyOrder {
                stegService.håndterNyBehandling(any())
                stegService.håndterFiltreringsreglerForAutomatiskeBehandlinger(automatiskBehandling, any())
                stegService.håndterVilkårsvurdering(automatiskBehandling)
                autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(behandlingEtterVilkårsvurdering)
                autovedtakSøknadValideringService.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(behandlingEtterVilkårsvurdering)
                stegService.håndterBehandlingsresultat(behandlingEtterVilkårsvurdering)
                autovedtakSøknadValideringService.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(behandling)
                autovedtakSøknadValideringService.validerAtBehandlingIkkeHarOverlappendeAndeler(behandling)
                autovedtakSøknadValideringService.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(behandling)
                autovedtakSøknadValideringService.validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(behandling)
                autovedtakSøknadValideringService.validerAtIngenUtbetalingerOverstiger100Prosent(behandling)
                simuleringService.oppdaterSimuleringPåBehandling(behandling)
                autovedtakSøknadValideringService.validerAtSimuleringGirUtbetalingUtenFeilutbetaling(simulering)
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(behandling)
            }
        }

        @Test
        fun `skal videreføre opplysningene om søknaden til den automatiske behandlingen`() {
            // Arrange
            val nyBehandlingSlot = slot<NyBehandling>()
            every { stegService.håndterNyBehandling(capture(nyBehandlingSlot)) } returns automatiskBehandling

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            assertThat(nyBehandlingSlot.captured.søknadsinfo).isEqualTo(nyBehandling.søknadsinfo)
            assertThat(nyBehandlingSlot.captured.søknadMottattDato).isEqualTo(nyBehandling.søknadMottattDato)
            assertThat(nyBehandlingSlot.captured.barnasIdenter).isEqualTo(nyBehandling.barnasIdenter)
            assertThat(nyBehandlingSlot.captured.fagsakId).isEqualTo(nyBehandling.fagsakId)
            assertThat(nyBehandlingSlot.captured.kategori).isEqualTo(BehandlingKategori.EØS)
            assertThat(nyBehandlingSlot.captured.underkategori).isEqualTo(BehandlingUnderkategori.UTVIDET)
            assertThat(nyBehandlingSlot.captured.behandlingType).isEqualTo(BehandlingType.FØRSTEGANGSBEHANDLING)
            assertThat(nyBehandlingSlot.captured.behandlingÅrsak).isEqualTo(BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD)
            assertThat(nyBehandlingSlot.captured.skalBehandlesAutomatisk).isTrue()
        }

        @Test
        fun `skal henlegge og opprette manuell behandling uten å kjøre behandlingsresultatsteget når vilkårsvurderingen ikke er oppfylt`() {
            // Arrange
            val henleggBehandlingInfoSlot = slot<HenleggBehandlingInfoDto>()
            val kortBeskrivelse = "Vilkårsvurderingen er ikke oppfylt."
            val oppgavebeskrivelse = "Vilkårsvurderingen er ikke oppfylt for barn født 01.01.2020."
            every { autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(behandlingEtterVilkårsvurdering) } throws
                AutovedtakSøknadMåBehandlesManueltFeil(
                    beskrivelse = kortBeskrivelse,
                    årsaker = listOf(SØKER_VILKÅR_BOSATT_I_RIKET),
                    oppgavebeskrivelse = oppgavebeskrivelse,
                )

            // Act
            val resultat = autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verify(exactly = 1) { stegService.håndterHenleggBehandling(automatiskBehandling, capture(henleggBehandlingInfoSlot)) }
            assertThat(henleggBehandlingInfoSlot.captured.årsak).isEqualTo(HenleggÅrsak.AUTOMATISK_HENLAGT)
            assertThat(henleggBehandlingInfoSlot.captured.begrunnelse).isEqualTo(kortBeskrivelse)
            assertThat(resultat).isEqualTo("Automatisk behandling av søknad er henlagt og sendt til manuell behandling: $kortBeskrivelse")
            verify(exactly = 1) { stegService.håndterNyBehandling(nyBehandling.copy(oppgavebeskrivelse = oppgavebeskrivelse)) }
            verify(exactly = 0) {
                autovedtakSøknadValideringService.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(any())
                stegService.håndterBehandlingsresultat(any())
                autovedtakSøknadValideringService.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(any())
                autovedtakSøknadValideringService.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(any())
                autovedtakSøknadValideringService.validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(any())
            }
        }

        @Test
        fun `skal henlegge og opprette manuell behandling når vilkårsvurderingen har begrunnelse for manuell kontroll`() {
            // Arrange
            val beskrivelse = "Det finnes vilkår som må ses nærmere på: Lovlig opphold.\nBehandling av søknad må håndteres manuelt."
            val henleggBehandlingInfoSlot = slot<HenleggBehandlingInfoDto>()

            every {
                autovedtakSøknadValideringService.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(behandlingEtterVilkårsvurdering)
            } throws AutovedtakSøknadMåBehandlesManueltFeil(beskrivelse, VILKÅRSVURDERING_INNEHOLDER_BEGRUNNELSE_FOR_MANUELL_KONTROLL)

            // Act
            val resultat = autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            assertThat(resultat).isEqualTo("Automatisk behandling av søknad er henlagt og sendt til manuell behandling: $beskrivelse")
            verifyOrder {
                autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(behandlingEtterVilkårsvurdering)
                autovedtakSøknadValideringService.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(behandlingEtterVilkårsvurdering)
                statistikkService.lagreÅrsaker(automatiskBehandling.id, listOf(VILKÅRSVURDERING_INNEHOLDER_BEGRUNNELSE_FOR_MANUELL_KONTROLL))
                stegService.håndterHenleggBehandling(automatiskBehandling, capture(henleggBehandlingInfoSlot))
                stegService.håndterNyBehandling(nyBehandling.copy(oppgavebeskrivelse = beskrivelse))
            }
            assertThat(henleggBehandlingInfoSlot.captured.årsak).isEqualTo(HenleggÅrsak.AUTOMATISK_HENLAGT)
            assertThat(henleggBehandlingInfoSlot.captured.begrunnelse).isEqualTo(beskrivelse)
            verify(exactly = 0) {
                stegService.håndterBehandlingsresultat(any())
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(any())
                taskService.save(any())
            }
        }

        @Test
        fun `skal henlegge og opprette manuell behandling i stedet for å simulere og vedta når innvilget periode overlapper med tidligere utbetaling`() {
            // Arrange
            val henleggBehandlingInfoSlot = slot<HenleggBehandlingInfoDto>()
            every { autovedtakSøknadValideringService.validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(behandling) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Automatisk behandling av søknad innvilger for periode(r) som overlapper med tidligere utbetaling til søker.", OVERLAPP_TIDLIGERE_UTBETALING)

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verify(exactly = 1) { stegService.håndterHenleggBehandling(automatiskBehandling, capture(henleggBehandlingInfoSlot)) }
            assertThat(henleggBehandlingInfoSlot.captured.årsak).isEqualTo(HenleggÅrsak.AUTOMATISK_HENLAGT)
            assertThat(henleggBehandlingInfoSlot.captured.begrunnelse).isEqualTo("Automatisk behandling av søknad innvilger for periode(r) som overlapper med tidligere utbetaling til søker.")
            verify(exactly = 1) { stegService.håndterNyBehandling(nyBehandling.copy(oppgavebeskrivelse = "Automatisk behandling av søknad innvilger for periode(r) som overlapper med tidligere utbetaling til søker.")) }
            verify(exactly = 0) {
                simuleringService.oppdaterSimuleringPåBehandling(any())
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(any())
                taskService.save(any())
            }
        }

        @Test
        fun `skal henlegge og opprette manuell behandling når barnet har overlappende historiske andeler`() {
            // Arrange
            val beskrivelse = "Barnet har andeler som overlapper med en tidligere iverksatt behandling."
            every { autovedtakSøknadValideringService.validerAtBehandlingIkkeHarOverlappendeAndeler(behandling) } throws
                AutovedtakSøknadMåBehandlesManueltFeil(beskrivelse, OVERLAPP_ANDELER_FOR_BARN)

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verifyOrder {
                statistikkService.lagreÅrsaker(automatiskBehandling.id, listOf(OVERLAPP_ANDELER_FOR_BARN))
                stegService.håndterHenleggBehandling(automatiskBehandling, any())
                stegService.håndterNyBehandling(nyBehandling.copy(oppgavebeskrivelse = beskrivelse))
            }
            verify(exactly = 0) {
                simuleringService.oppdaterSimuleringPåBehandling(any())
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(any())
                taskService.save(any())
            }
        }

        @Test
        fun `skal henlegge, lagre årsak og opprette manuell behandling i stedet for å simulere og vedta når utbetalingen overstiger 100 prosent`() {
            // Arrange
            every { autovedtakSøknadValideringService.validerAtIngenUtbetalingerOverstiger100Prosent(behandling) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Automatisk behandling av søknad gir utbetaling som overstiger 100% for ett eller flere barn.", UTBETALING_OVER_100_PROSENT_BARN)

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verifyOrder {
                statistikkService.lagreÅrsaker(automatiskBehandling.id, listOf(UTBETALING_OVER_100_PROSENT_BARN))
                stegService.håndterHenleggBehandling(automatiskBehandling, any())
                stegService.håndterNyBehandling(
                    nyBehandling.copy(oppgavebeskrivelse = "Automatisk behandling av søknad gir utbetaling som overstiger 100% for ett eller flere barn."),
                )
            }
            verify(exactly = 0) {
                simuleringService.oppdaterSimuleringPåBehandling(any())
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(any())
                taskService.save(any())
            }
        }

        @Test
        fun `skal avbryte før henleggelse når manuell behandling mangler statistikkårsak`() {
            // Arrange
            every { autovedtakSøknadValideringService.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(behandling) } throws
                AutovedtakMåBehandlesManueltFeil("Behandling av søknad må håndteres manuelt.")

            // Act & Assert
            assertThrows<Feil> { autovedtakSøknadService.kjørBehandling(søknadData) }
            verify(exactly = 0) {
                stegService.håndterHenleggBehandling(any(), any())
                stegService.håndterNyBehandling(match { it.behandlingÅrsak == BehandlingÅrsak.SØKNAD })
                statistikkService.lagreÅrsaker(any(), any())
            }
        }

        @Test
        fun `skal avbryte før henleggelse når listen med statistikkårsaker er tom`() {
            // Arrange
            every { autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(any()) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Manuell", emptyList())

            // Act & Assert
            assertThrows<Feil> { autovedtakSøknadService.kjørBehandling(søknadData) }
            verify(exactly = 0) {
                stegService.håndterHenleggBehandling(any(), any())
                stegService.håndterNyBehandling(match { it.behandlingÅrsak == BehandlingÅrsak.SØKNAD })
                statistikkService.lagreÅrsaker(any(), any())
            }
        }

        @Test
        fun `skal henlegge og opprette manuell behandling i stedet for å simulere og vedta når personer uten krav har endring i andeler`() {
            // Arrange
            val henleggBehandlingInfoSlot = slot<HenleggBehandlingInfoDto>()
            every { autovedtakSøknadValideringService.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(behandling) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Automatisk behandling av søknad gir endring i andeler for 1 person(er) det ikke er fremstilt krav for.", ENDREDE_ANDELER_FOR_BARN_UTEN_FREMSTILT_KRAV)

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verify(exactly = 1) { stegService.håndterHenleggBehandling(automatiskBehandling, capture(henleggBehandlingInfoSlot)) }
            assertThat(henleggBehandlingInfoSlot.captured.begrunnelse).isEqualTo("Automatisk behandling av søknad gir endring i andeler for 1 person(er) det ikke er fremstilt krav for.")
            verify(exactly = 1) { stegService.håndterNyBehandling(nyBehandling.copy(oppgavebeskrivelse = "Automatisk behandling av søknad gir endring i andeler for 1 person(er) det ikke er fremstilt krav for.")) }
            verify(exactly = 0) {
                simuleringService.oppdaterSimuleringPåBehandling(any())
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(any())
                taskService.save(any())
            }
        }

        @Test
        fun `skal henlegge og opprette manuell behandling i stedet for å vedta når simuleringen må behandles manuelt`() {
            // Arrange
            val henleggBehandlingInfoSlot = slot<HenleggBehandlingInfoDto>()
            every { autovedtakSøknadValideringService.validerAtSimuleringGirUtbetalingUtenFeilutbetaling(simulering) } throws
                AutovedtakSøknadMåBehandlesManueltFeil("Behandling av søknad må håndteres manuelt.", INGEN_UTBETALING)

            // Act
            autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            verify(exactly = 1) { stegService.håndterHenleggBehandling(automatiskBehandling, capture(henleggBehandlingInfoSlot)) }
            assertThat(henleggBehandlingInfoSlot.captured.begrunnelse).isEqualTo("Behandling av søknad må håndteres manuelt.")
            verify(exactly = 1) { stegService.håndterNyBehandling(nyBehandling.copy(oppgavebeskrivelse = "Behandling av søknad må håndteres manuelt.")) }
            verify(exactly = 0) {
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(any())
                taskService.save(any())
            }
        }

        @Test
        fun `skal begrunne vedtak og opprette IverksettMotOppdragTask når behandlingsteg er IVERKSETT_MOT_OPPDRAG`() {
            // Arrange
            val taskSlot = slot<Task>()
            every { taskService.save(capture(taskSlot)) } returns mockk()

            // Act
            val resultat = autovedtakSøknadService.kjørBehandling(søknadData)

            // Assert
            assertThat(resultat).isEqualTo(AutovedtakStegService.BEHANDLING_FERDIG)
            verify(exactly = 0) { statistikkService.lagreÅrsaker(any(), any()) }
            assertThat(taskSlot.captured.type).isEqualTo(IverksettMotOppdragTask.TASK_STEP_TYPE)
            verify(exactly = 1) {
                autovedtakSøknadBegrunnelseService.begrunnAutovedtakForSøknad(behandling)
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(behandling)
            }
        }

        @Test
        fun `skal kaste Feil når behandlingsteg etter behandlingsresultat ikke er IVERKSETT_MOT_OPPDRAG`() {
            // Arrange
            val behandlingUtenIverksettelse = lagBehandling(fagsak = fagsak, førsteSteg = StegType.FERDIGSTILLE_BEHANDLING, resultat = Behandlingsresultat.INNVILGET)
            every { stegService.håndterBehandlingsresultat(behandlingEtterVilkårsvurdering) } returns behandlingUtenIverksettelse
            every { simuleringService.oppdaterSimuleringPåBehandling(behandlingUtenIverksettelse) } returns simulering
            every {
                autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(behandlingUtenIverksettelse)
            } returns lagVedtak(behandling = behandlingUtenIverksettelse)

            // Act & Assert
            assertThrows<Feil> { autovedtakSøknadService.kjørBehandling(søknadData) }
            verify(exactly = 0) {
                autovedtakSøknadBegrunnelseService.begrunnAutovedtakForSøknad(any())
            }
        }

        @Nested
        inner class StoppetAvFiltreringsregler {
            private val behandlingStoppetAvFiltrering =
                lagBehandling(
                    fagsak = fagsak,
                    årsak = BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD,
                    skalBehandlesAutomatisk = true,
                    førsteSteg = StegType.HENLEGG_BEHANDLING,
                )
            private val manuellBehandling = lagBehandling(fagsak = fagsak, årsak = BehandlingÅrsak.SØKNAD)

            @BeforeEach
            fun setup() {
                every { stegService.håndterFiltreringsreglerForAutomatiskeBehandlinger(any(), any()) } returns behandlingStoppetAvFiltrering
                every { stegService.håndterHenleggBehandling(any(), any()) } returns behandlingStoppetAvFiltrering
                every { stegService.håndterNyBehandling(match { it.behandlingÅrsak == BehandlingÅrsak.SØKNAD }) } returns manuellBehandling
                every { filtreringsreglerSøknadService.hentBegrunnelseForStoppIFiltreringsreglene(behandlingStoppetAvFiltrering.id) } returns
                    "1) Søker har EØS-barnetrygd 2) Søknaden inneholder vedlegg"
            }

            @Test
            fun `skal henlegge den automatiske behandlingen med begrunnelse om at filtreringsreglene ikke er oppfylt`() {
                // Arrange
                val henleggBehandlingInfoSlot = slot<HenleggBehandlingInfoDto>()

                // Act
                autovedtakSøknadService.kjørBehandling(søknadData)

                // Assert
                verify(exactly = 1) { stegService.håndterHenleggBehandling(behandlingStoppetAvFiltrering, capture(henleggBehandlingInfoSlot)) }
                assertThat(henleggBehandlingInfoSlot.captured.årsak).isEqualTo(HenleggÅrsak.AUTOMATISK_HENLAGT)
                assertThat(henleggBehandlingInfoSlot.captured.begrunnelse).isEqualTo("Søknaden oppfyller ikke filtreringsreglene for automatisk behandling.")
                verify(exactly = 0) { statistikkService.lagreÅrsaker(any(), any()) }
            }

            @Test
            fun `skal opprette manuell behandling med filtreringsreglene som ikke er oppfylt i oppgaven etter henleggelsen`() {
                // Act
                val resultat = autovedtakSøknadService.kjørBehandling(søknadData)

                // Assert
                assertThat(resultat).isEqualTo("Automatisk behandling av søknad er henlagt og sendt til manuell behandling: Søknaden oppfyller ikke filtreringsreglene for automatisk behandling.")
                verifyOrder {
                    stegService.håndterHenleggBehandling(behandlingStoppetAvFiltrering, any())
                    stegService.håndterNyBehandling(
                        nyBehandling.copy(oppgavebeskrivelse = "1) Søker har EØS-barnetrygd 2) Søknaden inneholder vedlegg"),
                    )
                }
            }

            @Test
            fun `skal opprette den manuelle behandlingen med årsak SØKNAD selv om baks-mottak sendte årsak AUTOMATISK_BEHANDLING_AV_SØKNAD`() {
                // Arrange
                val søknadDataFraMottak =
                    søknadData.copy(
                        nyBehandling = nyBehandling.copy(behandlingÅrsak = BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD),
                    )
                val nyBehandlingSlot = slot<NyBehandling>()
                every { stegService.håndterNyBehandling(capture(nyBehandlingSlot)) } returns manuellBehandling

                // Act
                autovedtakSøknadService.kjørBehandling(søknadDataFraMottak)

                // Assert
                assertThat(nyBehandlingSlot.captured.behandlingÅrsak).isEqualTo(BehandlingÅrsak.SØKNAD)
            }

            @Test
            fun `skal ikke kjøre vilkårsvurdering eller behandlingsresultat, validere, simulere eller opprette vedtak når filtreringsreglene stopper behandlingen`() {
                // Act
                autovedtakSøknadService.kjørBehandling(søknadData)

                // Assert
                verify(exactly = 0) {
                    stegService.håndterVilkårsvurdering(any(), any())
                    autovedtakSøknadValideringService.validerAtVilkårsvurderingErOppfylt(any())
                    stegService.håndterBehandlingsresultat(any())
                    autovedtakSøknadValideringService.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(any())
                    autovedtakSøknadValideringService.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(any())
                    autovedtakSøknadValideringService.validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(any())
                    simuleringService.oppdaterSimuleringPåBehandling(any())
                    autovedtakService.opprettToTrinnskontrollOgVedtaksbrevForAutomatiskBehandling(any())
                    taskService.save(any())
                }
            }
        }
    }
}
