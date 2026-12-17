package dev.harshaattili.reconledger;

import static org.assertj.core.api.Assertions.*;

import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

class TenantMembershipsTest {
    private final ObjectMapper json = new ObjectMapper();
    private final DefaultResourceLoader resources = new DefaultResourceLoader();

    @Test void omissionPreservesSignedTenantBehavior() {
        var memberships = new TenantMemberships(new MockEnvironment(), resources, json);
        assertThat(memberships.enabled()).isFalse();
        assertThatCode(() -> memberships.require("any-subject", "any-tenant")).doesNotThrowAnyException();
    }

    @Test void loadsExactSubjectTenantBindingsAndRejectsUnlistedPairs() throws Exception {
        var memberships = load("""
            {"version":1,"memberships":[
              {"subject":"reviewer-a","tenants":["tenant-a","tenant-b"]},
              {"subject":"reviewer-b","tenants":["tenant-b"]}
            ]}
            """);
        assertThat(memberships.enabled()).isTrue();
        assertThatCode(() -> memberships.require("reviewer-a", "tenant-a")).doesNotThrowAnyException();
        assertThatThrownBy(() -> memberships.require("reviewer-b", "tenant-a"))
            .isInstanceOfSatisfying(ApiException.class,
                failure -> assertThat(failure.status()).isEqualTo(org.springframework.http.HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> memberships.require("unknown", "tenant-b"))
            .isInstanceOf(ApiException.class).hasMessageNotContaining("unknown").hasMessageNotContaining("tenant-b");
    }

    @Test void failsClosedOnAmbiguousOrInvalidConfiguration() throws Exception {
        for (String document : new String[]{
            "{}", "{\"version\":1.0,\"memberships\":[]}",
            "{\"version\":1,\"memberships\":[{\"subject\":\" reviewer\",\"tenants\":[\"tenant-a\"]}]}",
            "{\"version\":1,\"memberships\":[{\"subject\":\"reviewer\",\"tenants\":[\"demo\"]}]}",
            "{\"version\":1,\"memberships\":[{\"subject\":\"reviewer\",\"tenants\":[\"tenant-a\",\"tenant-a\"]}]}",
            "{\"version\":1,\"memberships\":[{\"subject\":\"reviewer\",\"tenants\":[\"tenant-a\"]},{\"subject\":\"reviewer\",\"tenants\":[\"tenant-b\"]}]}"
        }) assertThatThrownBy(() -> load(document)).isInstanceOf(IllegalArgumentException.class);

        var environment = new MockEnvironment().withProperty("recon.security.membership-file", "classpath:members.json");
        assertThatThrownBy(() -> new TenantMemberships(environment, resources, json))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("file: URI");
    }

    private TenantMemberships load(String document) throws Exception {
        var path = Files.createTempFile("recon-memberships-", ".json");
        try {
            Files.writeString(path, document);
            var environment = new MockEnvironment().withProperty("recon.security.membership-file", path.toUri().toString());
            return new TenantMemberships(environment, resources, json);
        } finally { Files.deleteIfExists(path); }
    }
}
