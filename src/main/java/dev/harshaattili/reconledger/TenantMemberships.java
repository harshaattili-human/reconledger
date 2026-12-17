package dev.harshaattili.reconledger;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Optional startup-loaded binding between verified subjects and signed tenants. */
@Component
public final class TenantMemberships {
    static final int MAX_BYTES = 65_536;
    private final Map<String, Set<String>> memberships;

    @Autowired
    public TenantMemberships(Environment environment, ResourceLoader resources, ObjectMapper json) {
        String location = environment.getProperty("recon.security.membership-file", "").strip();
        memberships = location.isEmpty() ? Map.of() : load(location, resources, json);
    }

    private TenantMemberships() { memberships = Map.of(); }

    static TenantMemberships disabled() { return new TenantMemberships(); }

    boolean enabled() { return !memberships.isEmpty(); }

    void require(String subject, String tenant) {
        if (enabled() && !memberships.getOrDefault(subject, Set.of()).contains(tenant)) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN,
                "Verified identity is not a member of the requested tenant.");
        }
    }

    private static Map<String, Set<String>> load(String location, ResourceLoader resources, ObjectMapper json) {
        Assert.isTrue(location.startsWith("file:"),
            "recon.security.membership-file must be an explicit file: URI");
        try {
            var resource = resources.getResource(location);
            var path = resource.getFile().toPath();
            Assert.isTrue(Files.isRegularFile(path) && !Files.isSymbolicLink(path),
                "recon.security.membership-file must be a regular, non-symlink file");
            Assert.isTrue(Files.size(path) <= MAX_BYTES,
                "recon.security.membership-file must be at most 65536 bytes");
            JsonNode root = json.readTree(Files.readAllBytes(path));
            Assert.isTrue(root != null && root.isObject() && root.size() == 2,
                "membership file must contain only version and memberships");
            JsonNode version = root.get("version");
            JsonNode entries = root.get("memberships");
            Assert.isTrue(version != null && version.isIntegralNumber() && version.asInt() == 1,
                "membership file version must be integer 1");
            Assert.isTrue(entries != null && entries.isArray() && !entries.isEmpty() && entries.size() <= 10_000,
                "membership file must contain 1..10000 memberships");

            var result = new HashMap<String, Set<String>>();
            for (JsonNode entry : entries) {
                Assert.isTrue(entry.isObject() && entry.size() == 2,
                    "each membership must contain only subject and tenants");
                JsonNode subjectNode = entry.get("subject");
                JsonNode tenantsNode = entry.get("tenants");
                Assert.isTrue(subjectNode != null && subjectNode.isTextual(), "membership subject must be a string");
                String subject = subjectNode.asText();
                Assert.isTrue(validSubject(subject), "membership subject does not satisfy the JWT subject contract");
                Assert.isTrue(tenantsNode != null && tenantsNode.isArray() && !tenantsNode.isEmpty(),
                    "membership tenants must be a nonempty array");
                var tenants = new HashSet<String>();
                for (JsonNode tenantNode : tenantsNode) {
                    Assert.isTrue(tenantNode.isTextual() && TenantAccess.validClaim(tenantNode.asText()),
                        "membership tenant does not satisfy the tenant_id contract");
                    Assert.isTrue(tenants.add(tenantNode.asText()), "membership tenants must be unique");
                }
                Assert.isTrue(result.putIfAbsent(subject, Set.copyOf(tenants)) == null,
                    "membership subjects must be unique");
            }
            return Map.copyOf(result);
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Cannot read recon.security.membership-file", failure);
        }
    }

    private static boolean validSubject(String subject) {
        return !subject.isBlank() && subject.length() <= 80 && subject.equals(subject.strip())
            && StoredText.valid(subject);
    }
}
