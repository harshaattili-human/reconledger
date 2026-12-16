# Stalled request-body timeout

The 512 KiB JSON limit bounds bytes after they arrive. It does not stop a client
that sends part of a body and then keeps the connection open. ReconLedger can
optionally give Tomcat a separate socket-read timeout while a request body is in
progress:

```sh
java -jar target/reconledger-0.1.0-SNAPSHOT-app.jar \
  --recon.request-upload-timeout.enabled=true \
  --recon.request-upload-timeout.millis=30000
```

The policy is disabled by default. When enabled, `millis` defaults to 30,000 and
must be between 1 and 600,000. Invalid enabled settings prevent startup. The
customizer sets Tomcat's `disableUploadTimeout` to false and assigns
`connectionUploadTimeout`; it leaves the general connection timeout unchanged.

This is a read-inactivity boundary. A sender that goes longer than the configured
interval without delivering more body bytes loses the connection while the body
advice is reading it. Tomcat may close or reset that connection rather than return
a JSON problem response, so callers must treat the result as an uncertain transport
outcome. Batch retries remain safe when the caller reuses the same idempotency key.

## Verification scope

The real-HTTP test starts embedded Tomcat with a 300 ms upload timeout. It opens raw
HTTP/1.1 sockets, sends an incomplete fixed-length body and an incomplete chunked
body, and then stops sending. Each connection ends before the test's three-second
client deadline, no batch or idempotency key is stored, and a complete retry with
the same key succeeds. Configuration tests cover the disabled default, the valid
range, startup failure outside that range, and the exact protocol-handler settings.

These are controlled loopback correctness checks. They are not a slow-client load
test, capacity measurement, or proof of behavior through a proxy or TLS terminator.
The timer resets when bytes arrive, so a client that continually trickles data can
take longer than the configured interval. There is no total upload deadline, global
network-buffer bound, fair scheduling, or distributed request quota. An ingress
layer should enforce its own compatible limits before public deployment.

## Observed verification — December 16, 2026

[Run 49839068883](https://github.com/harshaattili-human/reconledger/actions/runs/49839068883)
passed the same 152 Java cases on H2 2.3.232 and PostgreSQL 16.16, with zero
failures, errors or skips on each engine. Four added cases cover configuration and
the real fixed-length/chunked HTTP behavior above; 152 is the shared suite count,
not 304 distinct cases. The existing packaged default/secured checks, retained-data
upgrades, PostgreSQL restore, browser matrix and 73-library Java audit also passed.
The enabled upload timeout was exercised through embedded Tomcat, while packaged
workflows retained the disabled default.

The first H2 attempt compiled the code and then stopped before test execution when
Maven Central returned HTTP 429 for an uncached Surefire descriptor. The exact job
rerun passed without a source change; PostgreSQL had already passed the new tests.
Execution used Java 17.0.21.1, Spring Boot 4.0.8 and Tomcat 11.0.26 on GitHub's
hosted Linux runner. Local Java execution was unavailable because the Maven wrapper
could not fetch its distribution in the restricted workspace.

References: Apache Tomcat's [HTTP connector configuration](https://tomcat.apache.org/tomcat-11.0-doc/config/http.html)
and Spring Boot's [Tomcat web-server customization API](https://docs.spring.io/spring-boot/4.0/api/java/org/springframework/boot/tomcat/servlet/TomcatServletWebServerFactory.html).

Optional interview exercise: why can an inactivity timeout stop a stalled upload
without imposing a maximum total upload duration, and why should a retry reuse the
original idempotency key after a connection reset?
