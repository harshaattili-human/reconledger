package dev.harshaattili.reconledger;

import static org.assertj.core.api.Assertions.*;

import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.mock.env.MockEnvironment;

class TenantMembershipsTest {
    private final DefaultResourceLoader resources = new DefaultResourceLoader();

    @Test void omissionPreservesSignedTenantBehavior() {
        var memberships = new TenantMemberships(new MockEnvironment(), resources);
        assertThat(memberships.enabled()).isFalse();
        assertThatCode(() -> memberships.require("any-subject", "any-tenant")).doesNotThrowAnyException();
    }

    @Test void anExplicitBlankSettingCannotDisableMembershipChecks() {
        for (String location : new String[]{"", " \t", "\n"}) {
            var environment = new MockEnvironment().withProperty("recon.security.membership-file", location);
            assertThatThrownBy(() -> new TenantMemberships(environment, resources))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("file: URI");
        }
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
        assertThatThrownBy(() -> new TenantMemberships(environment, resources))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("file: URI");
    }

    @Test void rejectsDuplicateDecodedFieldsTrailingRootsAndOverflowedVersions() throws Exception {
        String valid = "{\"version\":1,\"memberships\":[{\"subject\":\"reviewer\",\"tenants\":[\"tenant-a\"]}]}";
        for (String document : new String[]{
            valid.replace("\"version\":1", "\"version\":1,\"version\":1"),
            valid.replace("\"subject\":\"reviewer\"", "\"subject\":\"reviewer\",\"subje" + "\\u0063t\":\"outsider\""),
            valid + " {}", valid + " true",
            valid.replace("\"version\":1", "\"version\":4294967297"),
            valid.replace("\"version\":1", "\"version\":18446744073709551617")
        }) assertThatThrownBy(() -> load(document)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void enforcesTheByteBoundaryIncludingTrailingWhitespace() throws Exception {
        String valid = "{\"version\":1,\"memberships\":[{\"subject\":\"reviewer\",\"tenants\":[\"tenant-a\"]}]}";
        String exact = valid + " ".repeat(TenantMemberships.MAX_BYTES - valid.length());
        assertThat(load(exact).enabled()).isTrue();
        assertThatThrownBy(() -> load(exact + " "))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("65536 bytes");
    }

    private TenantMemberships load(String document) throws Exception {
        var path = Files.createTempFile("recon-memberships-", ".json");
        try {
            Files.writeString(path, document);
            var environment = new MockEnvironment().withProperty("recon.security.membership-file", path.toUri().toString());
            return new TenantMemberships(environment, resources);
        } finally { Files.deleteIfExists(path); }
    }
}
