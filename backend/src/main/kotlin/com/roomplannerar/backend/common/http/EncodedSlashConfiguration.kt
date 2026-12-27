package com.roomplannerar.backend.common.http

import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory
import org.springframework.boot.web.server.WebServerFactoryCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * За замовчуванням Tomcat відповідає на `%2F` у шляху власною 400. Контракт `getAsset` вимагає 404 для будь-якого
 * невалідного `assetId`, зокрема `..%2F`: `passthrough` лишає `%2F` у сегменті й не нормалізує такий шлях.
 */
@Configuration
class EncodedSlashConfiguration {
    @Bean
    fun encodedSlashCustomizer() =
        WebServerFactoryCustomizer<TomcatServletWebServerFactory> { factory ->
            factory.addConnectorCustomizers({ connector -> connector.encodedSolidusHandling = "passthrough" })
        }
}
