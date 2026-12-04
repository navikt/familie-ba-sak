package no.nav.familie.ba.sak.internal

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.config.AuditLoggerEvent
import no.nav.familie.ba.sak.config.featureToggle.miljø.Profil
import no.nav.familie.ba.sak.kjerne.steg.TilbakestillBehandlingService
import no.nav.familie.ba.sak.sikkerhet.TilgangService
import no.nav.familie.kontrakter.felles.Ressurs
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.cache.CacheManager
import org.springframework.context.annotation.Profile
import org.springframework.core.env.Environment
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Profile("!prod")
@RestController
@RequestMapping("/api/preprod")
class PreprodController(
    private val testVerktøyService: TestVerktøyService,
    private val tilgangService: TilgangService,
    private val tilbakestillBehandlingService: TilbakestillBehandlingService,
    private val environment: Environment,
    @param:Qualifier("shortCache")
    private val shortCacheManager: CacheManager,
    @param:Value("\${APP_BRANCH:ukjent}") private val branch: String,
    @param:Value("\${APP_VERSION:ukjent}") private val versjon: String,
) {
    @GetMapping("/versjonsinfo")
    fun hentVersjonsinfo(): ResponseEntity<Ressurs<VersjonsinfoDto>> = ResponseEntity.ok(Ressurs.success(VersjonsinfoDto(branch = branch, versjon = versjon)))

    @PutMapping(path = ["/{behandlingId}/fyll-ut-vilkarsvurdering"])
    fun settFomPåTommeVilkårTilFødselsdato(
        @PathVariable behandlingId: Long,
    ): ResponseEntity<Ressurs<String>> {
        val erProd = environment.activeProfiles.any { it == Profil.Prod.navn.trim() }
        val erDevPostgresPreprod = environment.activeProfiles.any { it == Profil.DevPostgresPreprod.navn.trim() }
        val erPreprod = environment.activeProfiles.any { it == Profil.Preprod.navn.trim() }

        if (erProd) {
            throw Feil("Skal ikke være tilgjengelig i prod")
        } else if (!(erDevPostgresPreprod || erPreprod)) {
            throw Feil("Skal bare være tilgjengelig i for preprod eller lokalt")
        }

        tilgangService.validerTilgangTilBehandling(behandlingId = behandlingId, event = AuditLoggerEvent.CREATE)
        tilgangService.validerKanRedigereBehandling(behandlingId)

        testVerktøyService.oppdaterVilkårUtenFomTilFødselsdato(behandlingId)
        tilbakestillBehandlingService.resettStegVedEndringPåVilkår(behandlingId)

        return ResponseEntity.ok(Ressurs.success("Oppdaterte vilkårsvurdering"))
    }

    @PostMapping("/clear-personopplysninger-cache")
    fun tømPersonopplysningerCache(): ResponseEntity<String> {
        val erProd = environment.activeProfiles.any { it == Profil.Prod.navn.trim() }
        if (erProd) {
            throw Feil("Skal ikke være tilgjengelig i prod")
        }

        shortCacheManager.getCache("personopplysninger")?.clear()

        return ResponseEntity.ok("Personopplysninger-cache er tømt")
    }
}

data class VersjonsinfoDto(
    val branch: String,
    val versjon: String,
)
