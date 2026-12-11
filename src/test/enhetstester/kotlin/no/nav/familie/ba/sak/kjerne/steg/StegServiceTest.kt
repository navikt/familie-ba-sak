package no.nav.familie.ba.sak.kjerne.steg

import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.config.featureToggle.FeatureToggle
import no.nav.familie.ba.sak.config.featureToggle.FeatureToggleService
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagFagsak
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.integrasjoner.pdl.PersonopplysningerService
import no.nav.familie.ba.sak.kjerne.autovedtak.satsendring.SatsendringService
import no.nav.familie.ba.sak.kjerne.autovedtak.satsendring.domene.Satskjøring
import no.nav.familie.ba.sak.kjerne.autovedtak.satsendring.domene.SatskjøringRepository
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingService
import no.nav.familie.ba.sak.kjerne.behandling.NyBehandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingKategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingStatus
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingType
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingUnderkategori
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingÅrsak
import no.nav.familie.ba.sak.kjerne.behandlingsresultat.BehandlingsresultatStegValideringService
import no.nav.familie.ba.sak.kjerne.beregning.BeregningService
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakType
import no.nav.familie.ba.sak.kjerne.falskidentitet.FalskIdentitetService
import no.nav.familie.ba.sak.kjerne.skjermetbarnsøker.SkjermetBarnSøker
import no.nav.familie.ba.sak.kjerne.strengtfortrolig.StrengtFortroligService
import no.nav.familie.ba.sak.sikkerhet.SikkerhetContext
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.ba.sak.task.OpprettTaskService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class StegServiceTest {
    private val behandlingService: BehandlingService = mockk()
    private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService = mockk()
    private val satsendringService: SatsendringService = mockk()
    private val opprettTaskService: OpprettTaskService = mockk()
    private val satskjøringRepository: SatskjøringRepository = mockk()
    private val featureToggleService: FeatureToggleService = mockk()
    private val tilgangService: TilgangService = mockk()
    private val mocketRegistrerPersongrunnlag: RegistrerPersongrunnlag = mockk<RegistrerPersongrunnlag>(relaxed = true)
    private val mocketVilkårsvurderingSteg: VilkårsvurderingSteg = mockk<VilkårsvurderingSteg>(relaxed = true)
    private val mocketBehandlingsresultatSteg: BehandlingsresultatSteg = mockk<BehandlingsresultatSteg>(relaxed = true)
    private val strengtFortroligService: StrengtFortroligService = mockk()
    private val beregningService: BeregningService = mockk()
    private val personopplysningerService: PersonopplysningerService = mockk()
    private val behandlingsresultatStegValideringService: BehandlingsresultatStegValideringService = mockk()

    private val stegService =
        StegService(
            steg = listOf(mocketRegistrerPersongrunnlag, mocketVilkårsvurderingSteg, mocketBehandlingsresultatSteg),
            fagsakService = mockk(),
            behandlingService = behandlingService,
            behandlingHentOgPersisterService = behandlingHentOgPersisterService,
            beregningService = beregningService,
            søknadGrunnlagService = mockk(),
            tilgangService = tilgangService,
            satsendringService = satsendringService,
            personopplysningerService = personopplysningerService,
            automatiskBeslutningService = mockk(),
            opprettTaskService = opprettTaskService,
            satskjøringRepository = satskjøringRepository,
            featureToggleService = featureToggleService,
            automatiskRegistrerSøknadService = mockk(),
            strengtFortroligService = strengtFortroligService,
            behandlingsresultatStegValideringService = behandlingsresultatStegValideringService,
        )

    @BeforeEach
    fun setup() {
        every { tilgangService.validerTilgangTilBehandling(any(), any()) } just runs
        every { tilgangService.verifiserHarTilgangTilHandling(any(), any()) } just runs
        every { strengtFortroligService.hentSkjermedeBarnUtenLøpendeAndelerSaksbehandlerIkkeHarTilgangTil(any()) } returns emptySet()
    }

    @Nested
    inner class HåndterNyBehandlingTest {
        @Test
        fun `skal ikke feile validering av helmanuell migrering når fagsak har aktivt vedtak som er et opphør`() {
            // Arrange
            val foreldre = randomAktør()
            val barn = randomAktør()

            val forrigeBehandling = lagBehandling()

            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.MIGRERING_FRA_INFOTRYGD,
                    behandlingÅrsak = BehandlingÅrsak.HELMANUELL_MIGRERING,
                    barnasIdenter = listOf(barn.aktivFødselsnummer()),
                    nyMigreringsdato = LocalDate.now().minusMonths(6),
                    fagsakId = 1L,
                )

            val opprettetBehandling =
                lagBehandling(
                    fagsak =
                        lagFagsak(
                            id = nyBehandling.fagsakId,
                            aktør = foreldre,
                        ),
                    behandlingKategori = nyBehandling.kategori!!,
                    underkategori = nyBehandling.underkategori!!,
                    behandlingType = nyBehandling.behandlingType,
                    årsak = nyBehandling.behandlingÅrsak,
                )

            every { behandlingHentOgPersisterService.hent(opprettetBehandling.id) } returns opprettetBehandling
            every { behandlingHentOgPersisterService.hentSisteBehandlingSomErVedtatt(nyBehandling.fagsakId) } returns forrigeBehandling
            every { behandlingService.erLøpende(forrigeBehandling) } returns false
            every { behandlingService.opprettBehandling(nyBehandling) } returns opprettetBehandling
            every { opprettTaskService.opprettAktiverMinsideTask(opprettetBehandling.fagsak.aktør) } just runs
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(opprettetBehandling.id, any()) } returns opprettetBehandling
            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG
            every { mocketRegistrerPersongrunnlag.utførStegOgAngiNeste(opprettetBehandling, any()) } returns StegType.VILKÅRSVURDERING

            // Act
            val håndtertNyBehandling = stegService.håndterNyBehandling(nyBehandling)

            // Assert
            assertThat(håndtertNyBehandling.id).isNotNull()
            assertThat(håndtertNyBehandling.fagsak.id).isEqualTo(1L)
            assertThat(håndtertNyBehandling.behandlingStegTilstand).hasSize(1)
            assertThat(håndtertNyBehandling.resultat).isEqualTo(Behandlingsresultat.IKKE_VURDERT)
            assertThat(håndtertNyBehandling.type).isEqualTo(BehandlingType.MIGRERING_FRA_INFOTRYGD)
            assertThat(håndtertNyBehandling.opprettetÅrsak).isEqualTo(BehandlingÅrsak.HELMANUELL_MIGRERING)
            assertThat(håndtertNyBehandling.skalBehandlesAutomatisk).isFalse()
            assertThat(håndtertNyBehandling.kategori).isEqualTo(nyBehandling.kategori)
            assertThat(håndtertNyBehandling.underkategori).isEqualTo(nyBehandling.underkategori)
            assertThat(håndtertNyBehandling.aktiv).isTrue()
            assertThat(håndtertNyBehandling.status).isEqualTo(BehandlingStatus.UTREDES)
            assertThat(håndtertNyBehandling.overstyrtEndringstidspunkt).isNull()
            assertThat(håndtertNyBehandling.aktivertTidspunkt).isNotNull()
            assertThat(håndtertNyBehandling.opprettetAv).isEqualTo(SikkerhetContext.SYSTEM_FORKORTELSE)
            assertThat(håndtertNyBehandling.opprettetTidspunkt).isNotNull()
            assertThat(håndtertNyBehandling.endretAv).isEqualTo(SikkerhetContext.SYSTEM_FORKORTELSE)
            assertThat(håndtertNyBehandling.endretTidspunkt).isNotNull()
            assertThat(håndtertNyBehandling.versjon).isEqualTo(0L)
            assertThat(håndtertNyBehandling.steg).isEqualTo(StegType.REGISTRERE_PERSONGRUNNLAG)
        }

        @Test
        fun `Skal sende inn fagsak aktør som barnas ident dersom fagsak type er SKJERMET_BARN`() {
            // Arrange
            val barn = randomAktør()

            val forrigeBehandling = lagBehandling()
            val registrerPersongrunnlagDtoSlot = slot<RegistrerPersongrunnlagDTO>()

            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.MIGRERING_FRA_INFOTRYGD,
                    behandlingÅrsak = BehandlingÅrsak.HELMANUELL_MIGRERING,
                    barnasIdenter = emptyList(),
                    nyMigreringsdato = LocalDate.now().minusMonths(6),
                    fagsakId = 1L,
                )

            val opprettetBehandling =
                lagBehandling(
                    fagsak =
                        lagFagsak(
                            id = nyBehandling.fagsakId,
                            aktør = barn,
                            type = FagsakType.SKJERMET_BARN,
                        ),
                    behandlingKategori = nyBehandling.kategori!!,
                    underkategori = nyBehandling.underkategori!!,
                    behandlingType = nyBehandling.behandlingType,
                    årsak = nyBehandling.behandlingÅrsak,
                )

            every { behandlingHentOgPersisterService.hent(opprettetBehandling.id) } returns opprettetBehandling
            every { behandlingHentOgPersisterService.hentSisteBehandlingSomErVedtatt(nyBehandling.fagsakId) } returns forrigeBehandling
            every { behandlingService.erLøpende(forrigeBehandling) } returns false
            every { behandlingService.opprettBehandling(nyBehandling) } returns opprettetBehandling
            every { opprettTaskService.opprettAktiverMinsideTask(opprettetBehandling.fagsak.aktør) } just runs
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(opprettetBehandling.id, any()) } returns opprettetBehandling
            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG
            every { mocketRegistrerPersongrunnlag.utførStegOgAngiNeste(opprettetBehandling, capture(registrerPersongrunnlagDtoSlot)) } returns StegType.VILKÅRSVURDERING

            // Act
            stegService.håndterNyBehandling(nyBehandling)

            // Assert
            val registrerPersongrunnlagDTO = registrerPersongrunnlagDtoSlot.captured

            assertThat(registrerPersongrunnlagDTO.barnasIdenter.size).isEqualTo(1)
            assertThat(registrerPersongrunnlagDTO.barnasIdenter.single()).isEqualTo(barn.aktivFødselsnummer())
        }

        @Test
        fun `Skal sende inn skjermet barn søker sin ident som søkers ident dersom fagsak type er SKJERMET_BARN`() {
            // Arrange
            val barn = randomAktør()
            val søkerAktør = randomAktør()

            val forrigeBehandling = lagBehandling()
            val registrerPersongrunnlagDtoSlot = slot<RegistrerPersongrunnlagDTO>()

            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.MIGRERING_FRA_INFOTRYGD,
                    behandlingÅrsak = BehandlingÅrsak.HELMANUELL_MIGRERING,
                    barnasIdenter = emptyList(),
                    nyMigreringsdato = LocalDate.now().minusMonths(6),
                    fagsakId = 1L,
                )

            val opprettetBehandling =
                lagBehandling(
                    fagsak =
                        lagFagsak(
                            id = nyBehandling.fagsakId,
                            aktør = barn,
                            type = FagsakType.SKJERMET_BARN,
                            skjermetBarnSøker =
                                SkjermetBarnSøker(
                                    id = 1,
                                    aktør = søkerAktør,
                                ),
                        ),
                    behandlingKategori = nyBehandling.kategori!!,
                    underkategori = nyBehandling.underkategori!!,
                    behandlingType = nyBehandling.behandlingType,
                    årsak = nyBehandling.behandlingÅrsak,
                )

            every { behandlingHentOgPersisterService.hent(opprettetBehandling.id) } returns opprettetBehandling
            every { behandlingHentOgPersisterService.hentSisteBehandlingSomErVedtatt(nyBehandling.fagsakId) } returns forrigeBehandling
            every { behandlingService.erLøpende(forrigeBehandling) } returns false
            every { behandlingService.opprettBehandling(nyBehandling) } returns opprettetBehandling
            every { opprettTaskService.opprettAktiverMinsideTask(opprettetBehandling.fagsak.aktør) } just runs
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(opprettetBehandling.id, any()) } returns opprettetBehandling
            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG
            every { mocketRegistrerPersongrunnlag.utførStegOgAngiNeste(opprettetBehandling, capture(registrerPersongrunnlagDtoSlot)) } returns StegType.VILKÅRSVURDERING

            // Act
            stegService.håndterNyBehandling(nyBehandling)

            // Assert
            val registrerPersongrunnlagDTO = registrerPersongrunnlagDtoSlot.captured

            assertThat(registrerPersongrunnlagDTO.ident).isEqualTo(søkerAktør.aktivFødselsnummer())
        }

        @Test
        fun `skal feile validering av helmanuell migrering når fagsak har aktivt vedtak med løpende utbetalinger`() {
            // Arrange
            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.MIGRERING_FRA_INFOTRYGD,
                    behandlingÅrsak = BehandlingÅrsak.HELMANUELL_MIGRERING,
                    barnasIdenter = listOf(randomFnr()),
                    nyMigreringsdato = LocalDate.now().minusMonths(6),
                    fagsakId = 1L,
                )

            every { behandlingHentOgPersisterService.hentSisteBehandlingSomErVedtatt(nyBehandling.fagsakId) } returns lagBehandling()
            every { behandlingService.erLøpende(any()) } returns true

            // Act & assert
            val exception = assertThrows<FunksjonellFeil> { stegService.håndterNyBehandling(nyBehandling) }
            assertThat(exception.message).isEqualTo("Det finnes allerede en vedtatt behandling med løpende utbetalinger på fagsak 1.Behandling kan ikke opprettes med årsak Manuell migrering")
        }

        @Test
        fun `skal kaste feil dersom behandlingsårsak er FALSK_IDENTITET og toggle ikke er skrudd på`() {
            // Arrange
            val nyBehandling =
                NyBehandling(
                    behandlingType = BehandlingType.REVURDERING,
                    behandlingÅrsak = BehandlingÅrsak.FALSK_IDENTITET,
                    fagsakId = 1L,
                )

            every { featureToggleService.isEnabled(FeatureToggle.SKAL_HÅNDTERE_FALSK_IDENTITET) } returns false

            // Act & assert
            val exception = assertThrows<FunksjonellFeil> { stegService.håndterNyBehandling(nyBehandling) }
            assertThat(exception.melding).isEqualTo("Det er ikke mulig å opprette behandling med årsak 'Falsk identitet'. ${FalskIdentitetService.Companion.KAN_IKKE_HÅNDTERE_FALSK_IDENTITET}")
        }
    }

    @Nested
    inner class OpprettSatsendringTaskTest {
        @Test
        fun `Skal feile og trigge satsendring dersom vi har en gammel sats på forrige iverksatte behandling på endre migreringsdato behandling`() {
            // Arrange
            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.REVURDERING,
                    behandlingÅrsak = BehandlingÅrsak.ENDRE_MIGRERINGSDATO,
                    barnasIdenter = listOf(randomFnr()),
                    nyMigreringsdato = LocalDate.now().minusMonths(6),
                    fagsakId = 1L,
                )

            every { satsendringService.erFagsakOppdatertMedSisteSatser(nyBehandling.fagsakId) } returns false
            every { satskjøringRepository.findByFagsakIdAndSatsTidspunkt(nyBehandling.fagsakId, any()) } returns null
            every { opprettTaskService.opprettSatsendringTask(nyBehandling.fagsakId, any()) } just runs

            // Act & assert
            val exception = assertThrows<FunksjonellFeil> { stegService.håndterNyBehandling(nyBehandling) }
            assertThat(exception.melding).isEqualTo("Fagsaken har ikke siste sats. Det har automatisk blitt opprettet en behandling for satsendring. Vent til den er ferdig behandlet før du endrer migreringsdato.")
            verify(exactly = 1) { opprettTaskService.opprettSatsendringTask(any(), any()) }
        }

        @Test
        fun `Skal ikke trigge ny satsendring dersom vi har en gammel sats på forrige iverksatte behandling på endre migreringsdato behandling, og satsendring allerede er trigget`() {
            // Arrange
            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.REVURDERING,
                    behandlingÅrsak = BehandlingÅrsak.ENDRE_MIGRERINGSDATO,
                    barnasIdenter = listOf(randomFnr()),
                    nyMigreringsdato = LocalDate.now().minusMonths(6),
                    fagsakId = 1L,
                )

            every { satsendringService.erFagsakOppdatertMedSisteSatser(nyBehandling.fagsakId) } returns false
            every { satskjøringRepository.findByFagsakIdAndSatsTidspunkt(nyBehandling.fagsakId, any()) } returns Satskjøring(fagsakId = 1, startTidspunkt = LocalDateTime.now(), satsTidspunkt = YearMonth.now())

            // Act & assert
            val exception = assertThrows<FunksjonellFeil> { stegService.håndterNyBehandling(nyBehandling) }
            assertThat(exception.melding).isEqualTo("Det kjøres satsendring på fagsaken. Vennligst prøv igjen senere")
            verify(exactly = 0) { opprettTaskService.opprettSatsendringTask(any(), any()) }
        }
    }

    @Nested
    inner class HåndterPersongrunnlagTest {
        @Test
        fun `skal feile dersom behandlingen er satt på vent`() {
            // Arrange
            val behandling = lagBehandling(status = BehandlingStatus.SATT_PÅ_VENT)
            val grunnlag = RegistrerPersongrunnlagDTO("123", emptyList())

            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG

            // Act & assert
            val exception = assertThrows<FunksjonellFeil> { stegService.håndterPersongrunnlag(behandling, grunnlag) }
            assertThat(exception.message).isEqualTo("System prøver å utføre steg REGISTRERE_PERSONGRUNNLAG på behandling ${behandling.id} som er på vent.")
        }
    }

    @Nested
    inner class HåndterVilkårsvurderingTest {
        private val behandlingId = 1L

        @BeforeEach
        fun setup() {
            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG
            every { mocketVilkårsvurderingSteg.stegType() } returns StegType.VILKÅRSVURDERING
            every { mocketVilkårsvurderingSteg.utførStegOgAngiNeste(any(), any()) } returns StegType.BEHANDLINGSRESULTAT
            every { mocketBehandlingsresultatSteg.stegType() } returns StegType.BEHANDLINGSRESULTAT
            every { mocketBehandlingsresultatSteg.utførStegOgAngiNeste(any(), any()) } returns StegType.VURDER_TILBAKEKREVING
            every { behandlingsresultatStegValideringService.manglerUtenlandskBeløpEllerValutakursSomKanHentes(behandlingId) } returns false
        }

        @Test
        fun `skal kjøre behandlingsresultatsteget etter vilkårsvurderingssteget for andre automatiske behandlinger enn søknad`() {
            // Arrange
            val behandling = lagAutomatiskBehandling(årsak = BehandlingÅrsak.SATSENDRING, steg = StegType.VILKÅRSVURDERING)
            val behandlingEtterVilkårsvurdering = lagAutomatiskBehandling(årsak = BehandlingÅrsak.SATSENDRING, steg = StegType.BEHANDLINGSRESULTAT)
            every { behandlingHentOgPersisterService.hent(behandlingId) } returns behandling
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(behandlingId, any()) } returns behandlingEtterVilkårsvurdering

            // Act
            stegService.håndterVilkårsvurdering(behandling)

            // Assert
            verify(exactly = 1) { mocketBehandlingsresultatSteg.utførStegOgAngiNeste(behandlingEtterVilkårsvurdering, any()) }
        }

        @Test
        fun `skal ikke kjøre behandlingsresultatsteget etter vilkårsvurderingssteget for automatisk behandling av søknad`() {
            // Arrange
            val behandling = lagAutomatiskBehandling(årsak = BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD, steg = StegType.VILKÅRSVURDERING)
            val behandlingEtterVilkårsvurdering = lagAutomatiskBehandling(årsak = BehandlingÅrsak.AUTOMATISK_BEHANDLING_AV_SØKNAD, steg = StegType.BEHANDLINGSRESULTAT)
            every { behandlingHentOgPersisterService.hent(behandlingId) } returns behandling
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(behandlingId, StegType.BEHANDLINGSRESULTAT) } returns behandlingEtterVilkårsvurdering

            // Act
            val behandlingEtterHåndtering = stegService.håndterVilkårsvurdering(behandling)

            // Assert
            assertThat(behandlingEtterHåndtering).isEqualTo(behandlingEtterVilkårsvurdering)
            verify(exactly = 0) { mocketBehandlingsresultatSteg.utførStegOgAngiNeste(any(), any()) }
        }

        @Test
        fun `skal ikke rekjøre vilkårsvurderingssteget når behandlingen allerede er forbi steget`() {
            // Arrange
            val behandling = lagBehandling(id = behandlingId, førsteSteg = StegType.BEHANDLINGSRESULTAT)

            // Act
            val behandlingEtterHåndtering = stegService.håndterVilkårsvurdering(behandling)

            // Assert
            assertThat(behandlingEtterHåndtering).isSameAs(behandling)
            verify(exactly = 1) { mocketVilkårsvurderingSteg.preValiderSteg(behandling, stegService) }
            verify(exactly = 0) { mocketVilkårsvurderingSteg.utførStegOgAngiNeste(any(), any()) }
        }

        @Test
        fun `skal rekjøre vilkårsvurderingssteget når behandlingen er forbi steget og mangler valutakurs som kan hentes`() {
            // Arrange
            val behandling = lagBehandling(id = behandlingId, førsteSteg = StegType.BEHANDLINGSRESULTAT)
            every { behandlingsresultatStegValideringService.manglerUtenlandskBeløpEllerValutakursSomKanHentes(behandlingId) } returns true
            every { behandlingHentOgPersisterService.hent(behandlingId) } returns behandling
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(behandlingId, StegType.BEHANDLINGSRESULTAT) } returns behandling

            // Act
            stegService.håndterVilkårsvurdering(behandling)

            // Assert
            verify(exactly = 1) { mocketVilkårsvurderingSteg.utførStegOgAngiNeste(behandling, any()) }
        }

        @Test
        fun `skal kjøre vilkårsvurderingssteget når behandlingen er på steget`() {
            // Arrange
            val behandling = lagBehandling(id = behandlingId, førsteSteg = StegType.VILKÅRSVURDERING)
            val behandlingEtterVilkårsvurdering = lagBehandling(id = behandlingId, førsteSteg = StegType.BEHANDLINGSRESULTAT)
            every { behandlingHentOgPersisterService.hent(behandlingId) } returns behandling
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(behandlingId, StegType.BEHANDLINGSRESULTAT) } returns behandlingEtterVilkårsvurdering

            // Act
            val behandlingEtterHåndtering = stegService.håndterVilkårsvurdering(behandling)

            // Assert
            assertThat(behandlingEtterHåndtering).isEqualTo(behandlingEtterVilkårsvurdering)
            verify(exactly = 1) { mocketVilkårsvurderingSteg.utførStegOgAngiNeste(behandling, any()) }
        }

        @Test
        fun `skal rekjøre vilkårsvurderingssteget for automatisk behandling selv om behandlingen er forbi steget`() {
            // Arrange
            val behandling = lagAutomatiskBehandling(årsak = BehandlingÅrsak.SATSENDRING, steg = StegType.BEHANDLINGSRESULTAT)
            every { behandlingHentOgPersisterService.hent(behandlingId) } returns behandling
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(behandlingId, any()) } returns behandling

            // Act
            stegService.håndterVilkårsvurdering(behandling)

            // Assert
            verify(exactly = 1) { mocketVilkårsvurderingSteg.utførStegOgAngiNeste(behandling, any()) }
        }

        private fun lagAutomatiskBehandling(
            årsak: BehandlingÅrsak,
            steg: StegType,
        ) = lagBehandling(id = behandlingId, årsak = årsak, skalBehandlesAutomatisk = true, førsteSteg = steg)
    }

    @Nested
    inner class HåndterBehandlingsresultatTest {
        private val behandlingId = 1L

        @BeforeEach
        fun setup() {
            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG
            every { mocketVilkårsvurderingSteg.stegType() } returns StegType.VILKÅRSVURDERING
            every { mocketBehandlingsresultatSteg.stegType() } returns StegType.BEHANDLINGSRESULTAT
        }

        @Test
        fun `skal ikke rekjøre behandlingsresultatsteget når behandlingen allerede er forbi steget`() {
            // Arrange
            val behandling = lagBehandling(id = behandlingId, førsteSteg = StegType.SEND_TIL_BESLUTTER)

            // Act
            val behandlingEtterHåndtering = stegService.håndterBehandlingsresultat(behandling)

            // Assert
            assertThat(behandlingEtterHåndtering).isSameAs(behandling)
            verify(exactly = 1) { mocketBehandlingsresultatSteg.preValiderSteg(behandling, stegService) }
            verify(exactly = 0) { mocketBehandlingsresultatSteg.utførStegOgAngiNeste(any(), any()) }
            verify(exactly = 0) { behandlingsresultatStegValideringService.manglerUtenlandskBeløpEllerValutakursSomKanHentes(any()) }
        }
    }

    @Nested
    inner class HentBarnFraForrigeAvsluttedeBehandlingTest {
        @Test
        fun `skal ikke kalle PDL for skjermede barn saksbehandler ikke har tilgang til men fortsatt inkludere dem i barnasIdenter`() {
            // Arrange
            val søker = randomAktør()
            val skjermetBarn = randomAktør()
            val vanligBarn = randomAktør()

            val forrigeBehandling = lagBehandling()
            val registrerPersongrunnlagDtoSlot = slot<RegistrerPersongrunnlagDTO>()

            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.REVURDERING,
                    behandlingÅrsak = BehandlingÅrsak.NYE_OPPLYSNINGER,
                    barnasIdenter = emptyList(),
                    fagsakId = 1L,
                )

            val opprettetBehandling =
                lagBehandling(
                    fagsak = lagFagsak(id = nyBehandling.fagsakId, aktør = søker),
                    behandlingKategori = nyBehandling.kategori!!,
                    underkategori = nyBehandling.underkategori!!,
                    behandlingType = nyBehandling.behandlingType,
                    årsak = nyBehandling.behandlingÅrsak,
                )

            every { behandlingHentOgPersisterService.hent(opprettetBehandling.id) } returns opprettetBehandling
            every { behandlingHentOgPersisterService.hentSisteBehandlingSomErVedtatt(nyBehandling.fagsakId) } returns forrigeBehandling
            every { behandlingService.opprettBehandling(nyBehandling) } returns opprettetBehandling
            every { opprettTaskService.opprettAktiverMinsideTask(opprettetBehandling.fagsak.aktør) } just runs
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(opprettetBehandling.id, any()) } returns opprettetBehandling
            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG
            every { mocketRegistrerPersongrunnlag.utførStegOgAngiNeste(opprettetBehandling, capture(registrerPersongrunnlagDtoSlot)) } returns StegType.VILKÅRSVURDERING

            every { beregningService.finnBarnFraBehandlingMedTilkjentYtelse(forrigeBehandling.id) } returns listOf(skjermetBarn, vanligBarn)
            every { strengtFortroligService.hentSkjermedeBarnUtenLøpendeAndelerSaksbehandlerIkkeHarTilgangTil(opprettetBehandling.fagsak) } returns setOf(skjermetBarn.aktivFødselsnummer())
            every { personopplysningerService.hentPersoninfoEnkel(vanligBarn) } returns mockk()

            // Act
            stegService.håndterNyBehandling(nyBehandling)

            // Assert
            val barnasIdenter = registrerPersongrunnlagDtoSlot.captured.barnasIdenter
            assertThat(barnasIdenter).containsExactlyInAnyOrder(skjermetBarn.aktivFødselsnummer(), vanligBarn.aktivFødselsnummer())

            verify(exactly = 0) { personopplysningerService.hentPersoninfoEnkel(skjermetBarn) }
            verify(exactly = 1) { personopplysningerService.hentPersoninfoEnkel(vanligBarn) }
            verify(exactly = 1) { strengtFortroligService.hentSkjermedeBarnUtenLøpendeAndelerSaksbehandlerIkkeHarTilgangTil(opprettetBehandling.fagsak) }
        }

        @Test
        fun `skal kalle PDL for alle barn dersom saksbehandler har tilgang til alle`() {
            // Arrange
            val søker = randomAktør()
            val barn1 = randomAktør()
            val barn2 = randomAktør()

            val forrigeBehandling = lagBehandling()
            val registrerPersongrunnlagDtoSlot = slot<RegistrerPersongrunnlagDTO>()

            val nyBehandling =
                NyBehandling(
                    kategori = BehandlingKategori.NASJONAL,
                    underkategori = BehandlingUnderkategori.ORDINÆR,
                    behandlingType = BehandlingType.REVURDERING,
                    behandlingÅrsak = BehandlingÅrsak.NYE_OPPLYSNINGER,
                    barnasIdenter = emptyList(),
                    fagsakId = 1L,
                )

            val opprettetBehandling =
                lagBehandling(
                    fagsak = lagFagsak(id = nyBehandling.fagsakId, aktør = søker),
                    behandlingKategori = nyBehandling.kategori!!,
                    underkategori = nyBehandling.underkategori!!,
                    behandlingType = nyBehandling.behandlingType,
                    årsak = nyBehandling.behandlingÅrsak,
                )

            every { behandlingHentOgPersisterService.hent(opprettetBehandling.id) } returns opprettetBehandling
            every { behandlingHentOgPersisterService.hentSisteBehandlingSomErVedtatt(nyBehandling.fagsakId) } returns forrigeBehandling
            every { behandlingService.opprettBehandling(nyBehandling) } returns opprettetBehandling
            every { opprettTaskService.opprettAktiverMinsideTask(opprettetBehandling.fagsak.aktør) } just runs
            every { behandlingService.leggTilStegPåBehandlingOgSettTidligereStegSomUtført(opprettetBehandling.id, any()) } returns opprettetBehandling
            every { mocketRegistrerPersongrunnlag.stegType() } returns StegType.REGISTRERE_PERSONGRUNNLAG
            every { mocketRegistrerPersongrunnlag.utførStegOgAngiNeste(opprettetBehandling, capture(registrerPersongrunnlagDtoSlot)) } returns StegType.VILKÅRSVURDERING

            every { beregningService.finnBarnFraBehandlingMedTilkjentYtelse(forrigeBehandling.id) } returns listOf(barn1, barn2)
            every { personopplysningerService.hentPersoninfoEnkel(any()) } returns mockk()

            // Act
            stegService.håndterNyBehandling(nyBehandling)

            // Assert
            val barnasIdenter = registrerPersongrunnlagDtoSlot.captured.barnasIdenter
            assertThat(barnasIdenter).containsExactlyInAnyOrder(barn1.aktivFødselsnummer(), barn2.aktivFødselsnummer())

            verify(exactly = 1) { personopplysningerService.hentPersoninfoEnkel(barn1) }
            verify(exactly = 1) { personopplysningerService.hentPersoninfoEnkel(barn2) }
        }
    }
}
