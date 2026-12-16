package dev.harshaattili.reconledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.coyote.http11.Http11NioProtocol;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;

class RequestUploadTimeoutConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withUserConfiguration(RequestUploadTimeoutConfiguration.class);

    @Test void configurationIsOptInAndAcceptsTheDocumentedBounds() {
        context.run(app -> assertThat(app).doesNotHaveBean(WebServerFactoryCustomizer.class));
        context.withPropertyValues("recon.request-upload-timeout.enabled=true")
            .run(app -> assertThat(app).hasSingleBean(WebServerFactoryCustomizer.class));
        for (int valid : new int[]{1, 30_000, 600_000}) {
            context.withPropertyValues("recon.request-upload-timeout.enabled=true",
                    "recon.request-upload-timeout.millis=" + valid)
                .run(app -> assertThat(app).hasSingleBean(WebServerFactoryCustomizer.class));
        }
    }

    @Test void invalidEnabledTimeoutPreventsStartup() {
        for (int invalid : new int[]{-1, 0, 600_001}) {
            context.withPropertyValues("recon.request-upload-timeout.enabled=true",
                    "recon.request-upload-timeout.millis=" + invalid)
                .run(app -> assertThat(app).hasFailed());
        }
    }

    @Test void customizerEnablesTheSeparateUploadTimeoutOnly() {
        var protocol = new Http11NioProtocol();
        int connectionTimeout = protocol.getConnectionTimeout();
        RequestUploadTimeoutConfiguration.configure(protocol, 12_345);
        assertThat(protocol.getDisableUploadTimeout()).isFalse();
        assertThat(protocol.getConnectionUploadTimeout()).isEqualTo(12_345);
        assertThat(protocol.getConnectionTimeout()).isEqualTo(connectionTimeout);
    }
}
