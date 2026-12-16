package dev.harshaattili.reconledger;

import org.apache.coyote.ProtocolHandler;
import org.apache.coyote.http11.AbstractHttp11Protocol;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Optional socket-read timeout while Tomcat is receiving a request body. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "recon.request-upload-timeout.enabled", havingValue = "true")
class RequestUploadTimeoutConfiguration {
    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> requestUploadTimeout(
            @Value("${recon.request-upload-timeout.millis:30000}") int timeoutMillis) {
        validate(timeoutMillis);
        return factory -> factory.addConnectorCustomizers(
            connector -> configure(connector.getProtocolHandler(), timeoutMillis));
    }

    static void validate(int timeoutMillis) {
        if (timeoutMillis < 1 || timeoutMillis > 600_000) {
            throw new IllegalArgumentException("Request upload timeout must be 1..600000 milliseconds");
        }
    }

    static void configure(ProtocolHandler handler, int timeoutMillis) {
        if (!(handler instanceof AbstractHttp11Protocol<?> http)) {
            throw new IllegalStateException("Request upload timeout requires Tomcat HTTP/1.1");
        }
        http.setDisableUploadTimeout(false);
        http.setConnectionUploadTimeout(timeoutMillis);
    }
}
