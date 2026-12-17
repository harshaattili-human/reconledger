package dev.harshaattili.reconledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"test", "secured"})
class TenantMembershipHttpTest {
    private static final String ISSUER = "https://issuer.example.invalid/membership-test";
    private static final String AUDIENCE = "membership-test";
    private static final KeyPair KEY = keyPair();
    private static final Path PUBLIC_KEY = publicKeyFile();
    private static final Path MEMBERSHIPS = membershipFile();
    private static final String BATCH = """
        {"businessDate":"2026-12-17","currency":"USD",
         "leftRecords":[{"recordId":"left-1","reference":"MEMBER-1","amount":"10.00"}],
         "rightRecords":[]}
        """;

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired TenantMemberships memberships;
    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(Duration.ofSeconds(5)).build();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("recon.security.public-key", () -> PUBLIC_KEY.toUri().toString());
        registry.add("recon.security.issuer", () -> ISSUER);
        registry.add("recon.security.audience", () -> AUDIENCE);
        registry.add("recon.security.membership-file", () -> MEMBERSHIPS.toUri().toString());
    }

    @AfterAll static void cleanup() throws Exception {
        Files.deleteIfExists(PUBLIC_KEY);
        Files.deleteIfExists(MEMBERSHIPS);
    }

    @Test void permitsOnlyConfiguredSubjectTenantPairsWithoutTrustingHeaders() throws Exception {
        assertThat(memberships.enabled()).isTrue();
        assertThat(call("GET", "/actuator/health", null, null, null).statusCode()).isEqualTo(200);
        String key = "membership-" + UUID.randomUUID();
        String member = token("member-a", "tenant-a", "recon:read recon:write");
        var created = call("POST", "/api/batches", BATCH, member, key);
        assertThat(created.statusCode()).isEqualTo(201);
        String id = json.readTree(created.body()).get("id").asText();
        assertThat(call("GET", "/api/batches/" + id, null, member, null).statusCode()).isEqualTo(200);

        String unlistedTenant = token("member-a", "tenant-b", "recon:read recon:write");
        String unlistedSubject = token("outsider", "tenant-a", "recon:read recon:write");
        for (String authorization : new String[]{unlistedTenant, unlistedSubject}) {
            String rejectedKey = "membership-" + UUID.randomUUID();
            var denied = call("POST", "/api/batches", BATCH, authorization, rejectedKey);
            assertThat(denied.statusCode()).isEqualTo(403);
            assertThat(denied.body()).doesNotContain("member-a", "outsider", "tenant-a", "tenant-b");
            assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM recon_batch WHERE idempotency_key = ?", Integer.class, rejectedKey)).isZero();
        }

        var forged = HttpRequest.newBuilder(uri("/api/batches")).timeout(Duration.ofSeconds(10))
            .header("Authorization", unlistedTenant).header("X-Tenant-Id", "tenant-a").GET().build();
        assertThat(client.send(forged, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject(
            "SELECT COUNT(*) FROM recon_batch WHERE tenant_id = 'tenant-a' AND idempotency_key = ?",
            Integer.class, key)).isEqualTo(1);
    }

    private HttpResponse<String> call(String method, String path, String body, String authorization, String key)
            throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10))
            .header("Content-Type", "application/json");
        if (authorization != null) request.header("Authorization", authorization);
        if (key != null) request.header("Idempotency-Key", key);
        request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(body));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }

    private static String token(String subject, String tenant, String scopes) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject(subject)
            .expirationTime(Date.from(Instant.now().plusSeconds(300)))
            .claim("scope", scopes).claim("tenant_id", tenant).build();
        var token = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        token.sign(new RSASSASigner(KEY.getPrivate()));
        return "Bearer " + token.serialize();
    }

    private static KeyPair keyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception failure) { throw new IllegalStateException(failure); }
    }

    private static Path publicKeyFile() {
        try {
            Path path = Files.createTempFile("recon-membership-public-", ".pem");
            String encoded = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(KEY.getPublic().getEncoded());
            Files.writeString(path, "-----BEGIN PUBLIC KEY-----\n" + encoded + "\n-----END PUBLIC KEY-----\n");
            return path;
        } catch (Exception failure) { throw new IllegalStateException(failure); }
    }

    private static Path membershipFile() {
        try {
            Path path = Files.createTempFile("recon-memberships-", ".json");
            Files.writeString(path, """
                {"version":1,"memberships":[{"subject":"member-a","tenants":["tenant-a"]}]}
                """);
            return path;
        } catch (Exception failure) { throw new IllegalStateException(failure); }
    }
}
