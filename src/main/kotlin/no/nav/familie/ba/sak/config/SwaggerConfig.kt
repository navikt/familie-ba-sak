package no.nav.familie.ba.sak.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.security.OAuthFlow
import io.swagger.v3.oas.models.security.OAuthFlows
import io.swagger.v3.oas.models.security.Scopes
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springdoc.core.models.GroupedOpenApi
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class SwaggerConfig(
    @param:Value("\${AUTHORIZATION_URL}")
    val authorizationUrl: String,
    @param:Value("\${TOKEN_URL}")
    val tokenUrl: String,
    @param:Value("\${API_SCOPE}")
    val apiScope: String,
) {
    @Bean
    fun openApi(): OpenAPI =
        OpenAPI()
            .components(Components().addSecuritySchemes("oauth2", securitySchemes()))
            .addSecurityItem(SecurityRequirement().addList("oauth2", listOf(apiScope)))

    @Bean
    fun eksternOpenApi(): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group("ekstern")
            .packagesToScan("no.nav.familie.ba.sak.ekstern.bisys", "no.nav.familie.ba.sak.ekstern.pensjon")
            .build()

    @Bean
    fun internOpenApi(): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group("intern")
            .packagesToScan("no.nav.familie.ba.sak")
            .build()

    @Bean
    fun forvalterOpenApi(): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group("forvalter")
            .packagesToScan("no.nav.familie.ba.sak.internal", "no.nav.familie.prosessering.rest")
            .build()

    private fun securitySchemes(): SecurityScheme =
        SecurityScheme()
            .name("oauth2")
            .type(SecurityScheme.Type.OAUTH2)
            .scheme("oauth2")
            .`in`(SecurityScheme.In.HEADER)
            .flows(
                OAuthFlows()
                    .authorizationCode(
                        OAuthFlow()
                            .authorizationUrl(authorizationUrl)
                            .tokenUrl(tokenUrl)
                            .scopes(Scopes().addString(apiScope, "read,write")),
                    ),
            )
}
