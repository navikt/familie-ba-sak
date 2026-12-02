package no.nav.familie.ba.sak.kjerne.vedtak

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.config.TaskRepositoryWrapper
import no.nav.familie.ba.sak.datagenerator.lagBehandlingUtenId
import no.nav.familie.ba.sak.datagenerator.lagTestPersonopplysningGrunnlag
import no.nav.familie.ba.sak.datagenerator.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.datagenerator.randomFnr
import no.nav.familie.ba.sak.kjerne.arbeidsfordeling.ArbeidsfordelingService
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingHentOgPersisterService
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingMetrikker
import no.nav.familie.ba.sak.kjerne.behandling.BehandlingService
import no.nav.familie.ba.sak.kjerne.behandling.EksternBehandlingRelasjonService
import no.nav.familie.ba.sak.kjerne.behandling.behandlingstema.BehandlingstemaService
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingMigreringsinfoRepository
import no.nav.familie.ba.sak.kjerne.behandling.domene.BehandlingSøknadsinfoService
import no.nav.familie.ba.sak.kjerne.beregning.domene.AndelTilkjentYtelseRepository
import no.nav.familie.ba.sak.kjerne.fagsak.Beslutning
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakRepository
import no.nav.familie.ba.sak.kjerne.fagsak.FagsakService
import no.nav.familie.ba.sak.kjerne.fagsaklåsing.FagsakLåsingService
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersongrunnlagService
import no.nav.familie.ba.sak.kjerne.logg.LoggService
import no.nav.familie.ba.sak.kjerne.personident.PersonidentService
import no.nav.familie.ba.sak.kjerne.totrinnskontroll.TotrinnskontrollService
import no.nav.familie.ba.sak.kjerne.vedtak.vedtaksperiode.VedtaksperiodeService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.VilkårsvurderingService
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.PersonResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.VilkårResultat.Companion.VilkårResultatComparator
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkårsvurdering
import no.nav.familie.ba.sak.statistikk.saksstatistikk.SaksstatistikkEventPublisher
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDate
import java.time.LocalDateTime

class VedtakServiceTest(
    @param:Autowired
    private val behandlingHentOgPersisterService: BehandlingHentOgPersisterService,
    @param:Autowired
    private val behandlingstemaService: BehandlingstemaService,
    @param:Autowired
    private val behandlingSøknadsinfoService: BehandlingSøknadsinfoService,
    @param:Autowired
    private val vedtakRepository: VedtakRepository,
    @param:Autowired
    private val behandlingMetrikker: BehandlingMetrikker,
    @param:Autowired
    private val vilkårsvurderingService: VilkårsvurderingService,
    @param:Autowired
    private val arbeidsfordelingService: ArbeidsfordelingService,
    @param:Autowired
    private val vedtakService: VedtakService,
    @param:Autowired
    private val vedtaksperiodeService: VedtaksperiodeService,
    @param:Autowired
    private val personidentService: PersonidentService,
    @param:Autowired
    private val persongrunnlagService: PersongrunnlagService,
    @param:Autowired
    private val fagsakService: FagsakService,
    @param:Autowired
    private val fagsakRepository: FagsakRepository,
    @param:Autowired
    private val totrinnskontrollService: TotrinnskontrollService,
    @param:Autowired
    private val loggService: LoggService,
    @param:Autowired
    private val saksstatistikkEventPublisher: SaksstatistikkEventPublisher,
    @param:Autowired
    private val andelTilkjentYtelseRepository: AndelTilkjentYtelseRepository,
    @param:Autowired
    private val taskRepository: TaskRepositoryWrapper,
    @param:Autowired
    private val behandlingMigreringsinfoRepository: BehandlingMigreringsinfoRepository,
    @param:Autowired
    private val eksternBehandlingRelasjonService: EksternBehandlingRelasjonService,
    @param:Autowired
    private val fagsakLåsingService: FagsakLåsingService,
) : AbstractSpringIntegrationTest() {
    lateinit var behandlingService: BehandlingService
    lateinit var vilkårResultat1: VilkårResultat
    lateinit var vilkårResultat2: VilkårResultat
    lateinit var vilkårResultat3: VilkårResultat
    lateinit var vilkårsvurdering: Vilkårsvurdering
    lateinit var personResultat: PersonResultat
    lateinit var vilkår: Vilkår
    lateinit var resultat: Resultat
    lateinit var behandling: Behandling

    @BeforeEach
    fun setup() {
        behandlingService =
            BehandlingService(
                behandlingHentOgPersisterService,
                behandlingstemaService,
                behandlingSøknadsinfoService,
                behandlingMigreringsinfoRepository,
                behandlingMetrikker,
                saksstatistikkEventPublisher,
                fagsakRepository,
                vedtakRepository,
                andelTilkjentYtelseRepository,
                loggService,
                arbeidsfordelingService,
                vedtaksperiodeService,
                taskRepository,
                vilkårsvurderingService,
                eksternBehandlingRelasjonService,
                fagsakLåsingService,
            )

        val personAktørId = randomAktør()

        behandling = lagBehandlingUtenId()

        vilkår = Vilkår.LOVLIG_OPPHOLD
        resultat = Resultat.OPPFYLT

        vilkårsvurdering = lagVilkårsvurdering(personAktørId, behandling, resultat)

        personResultat =
            PersonResultat(
                vilkårsvurdering = vilkårsvurdering,
                aktør = personAktørId,
            )

        vilkårResultat1 =
            VilkårResultat(
                id = 1,
                personResultat = personResultat,
                vilkårType = vilkår,
                resultat = resultat,
                resultatBegrunnelse = null,
                periodeFom = LocalDate.of(2010, 1, 1),
                periodeTom = LocalDate.of(2010, 6, 1),
                begrunnelse = "",
                sistEndretIBehandlingId = vilkårsvurdering.behandling.id,
            )
        vilkårResultat2 =
            VilkårResultat(
                id = 2,
                personResultat = personResultat,
                vilkårType = vilkår,
                resultat = resultat,
                resultatBegrunnelse = null,
                periodeFom = LocalDate.of(2010, 6, 2),
                periodeTom = LocalDate.of(2010, 8, 1),
                begrunnelse = "",
                sistEndretIBehandlingId = vilkårsvurdering.behandling.id,
            )
        vilkårResultat3 =
            VilkårResultat(
                id = 3,
                personResultat = personResultat,
                vilkårType = vilkår,
                resultat = resultat,
                resultatBegrunnelse = null,
                periodeFom = LocalDate.of(2010, 8, 2),
                periodeTom = LocalDate.of(2010, 12, 1),
                begrunnelse = "",
                sistEndretIBehandlingId = vilkårsvurdering.behandling.id,
            )
        personResultat.setSortedVilkårResultater(
            setOf(
                vilkårResultat1,
                vilkårResultat2,
                vilkårResultat3,
            ).toSortedSet(VilkårResultatComparator),
        )
    }

    @Test
    @Tag("integration")
    fun `Opprett behandling med vedtak`() {
        // Arrange
        val fnr = randomFnr()
        val barnFnr = randomFnr()

        val fnrAktørNr = personidentService.hentAktør(fnr)

        val fagsak = fagsakService.hentEllerOpprettFagsakForPersonIdent(fnr)

        val behandling = behandlingService.lagreNyOgDeaktiverGammelBehandling(lagBehandlingUtenId(fagsak))

        val vilkårsvurdering = lagVilkårsvurdering(fnrAktørNr, behandling, Resultat.OPPFYLT)

        vilkårsvurderingService.lagreNyOgDeaktiverGammel(vilkårsvurdering = vilkårsvurdering)

        val barnAktør = personidentService.hentOgLagreAktørIder(listOf(barnFnr), true)
        val personopplysningGrunnlag =
            lagTestPersonopplysningGrunnlag(
                behandling.id,
                fnr,
                listOf(barnFnr),
                søkerAktør = fagsak.aktør,
                barnAktør = barnAktør,
            )
        persongrunnlagService.lagreOgSlettGammelt(personopplysningGrunnlag)

        // Act
        behandlingService.opprettOgInitierNyttVedtakForBehandling(behandling = behandling)

        totrinnskontrollService.opprettTotrinnskontrollMedSaksbehandler(
            behandling,
            "ansvarligSaksbehandler",
            "saksbehandlerId",
        )
        totrinnskontrollService.besluttTotrinnskontroll(
            behandling,
            "ansvarligBeslutter",
            "beslutterId",
            Beslutning.GODKJENT,
        )

        // Assert
        val hentetVedtak = vedtakService.hentAktivForBehandling(behandling.id)
        Assertions.assertNotNull(hentetVedtak)
        Assertions.assertNull(hentetVedtak!!.vedtaksdato)
        Assertions.assertEquals(null, hentetVedtak.stønadBrevPdF)

        val totrinnskontroll = totrinnskontrollService.hentAktivForBehandling(behandlingId = behandling.id)
        Assertions.assertNotNull(totrinnskontroll)
        Assertions.assertEquals("ansvarligSaksbehandler", totrinnskontroll!!.saksbehandler)
        Assertions.assertEquals("saksbehandlerId", totrinnskontroll.saksbehandlerId)
        Assertions.assertEquals("ansvarligBeslutter", totrinnskontroll.beslutter)
        Assertions.assertEquals("beslutterId", totrinnskontroll.beslutterId)
    }

    @Test
    @Tag("integration")
    fun `Kast feil når det forsøkes å oppdatere et vedtak som ikke er lagret`() {
        // Arrange
        val fnr = randomFnr()

        val fagsak = fagsakService.hentEllerOpprettFagsakForPersonIdent(fnr)
        val behandling = behandlingService.lagreNyOgDeaktiverGammelBehandling(lagBehandlingUtenId(fagsak))

        // Act & Assert
        assertThrows<Feil> {
            vedtakService.oppdater(
                Vedtak(
                    behandling = behandling,
                    vedtaksdato = LocalDateTime.now(),
                ),
            )
        }
    }
}
