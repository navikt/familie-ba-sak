package no.nav.familie.ba.sak.internal

import no.nav.familie.ba.sak.config.AbstractSpringIntegrationTest
import no.nav.familie.ba.sak.config.getCacheOrThrow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.cache.CacheManager
import org.springframework.test.context.ActiveProfiles

@ActiveProfiles("integrasjonstest")
class PreprodControllerIntegrasjonstest(
    @param:Autowired
    val preprodController: PreprodController,
    @param:Autowired
    @param:Qualifier("shortCache")
    val cacheManager: CacheManager,
) : AbstractSpringIntegrationTest() {
    @Test
    fun `tømPersonopplysningerCache tømmer cache`() {
        // Arrange
        val cache = cacheManager.getCacheOrThrow("personopplysninger")

        cache.put("personopplysninger", "verdi")
        assertThat(cache.get("personopplysninger")?.get()).isEqualTo("verdi")

        // Act
        val response = preprodController.tømPersonopplysningerCache()

        // Assert
        assertThat(response.body).isEqualTo("Personopplysninger-cache er tømt")
        assertThat(cache.get("personopplysninger")).isNull()
    }
}
