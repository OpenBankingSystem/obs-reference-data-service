package ua.obs.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.StreamObserver;
import io.netty.handler.ssl.ClientAuth;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.server.lifecycle.GrpcServerLifecycle;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ua.obs.nbu.api.v1.Directory;
import ua.obs.nbu.api.v1.DirectoryEntry;
import ua.obs.nbu.api.v1.GetDirectoryRequest;
import ua.obs.nbu.api.v1.NbuDataServiceGrpc;
import ua.obs.reference.api.v1.*;
import ua.obs.reference.application.BuiltInDirectories;
import ua.obs.reference.application.DirectoryLoader;
import ua.obs.reference.application.NbuRefresh;

/** Real PostgreSQL, migrations and mTLS on both sides; only the National Bank adapter is a controlled stand-in. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ReferenceDataIntegrationTest {
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");
    private static final Map<String, List<DirectoryEntry>> DIRECTORIES = new ConcurrentHashMap<>();
    private static final Map<String, String> REVISIONS = new ConcurrentHashMap<>();
    private static final Map<String, String> RATES = new ConcurrentHashMap<>();
    private static final List<String> FETCHED = new CopyOnWriteArrayList<>();
    private static volatile boolean outage;
    private static final TlsTestMaterial tls;
    private static final Server nbu;
    static {
        try {
            tls = new TlsTestMaterial();
            postgres.start();
            nbu = NettyServerBuilder.forPort(0).sslContext(GrpcSslContexts.forServer(tls.authorized.certificate().toFile(), tls.authorized.key().toFile())
                    .trustManager(tls.caCertificate.toFile()).clientAuth(ClientAuth.REQUIRE).build()).addService(new NbuStandIn()).build().start();
        } catch (Exception failure) { throw new ExceptionInInitializerError(failure); }
    }

    private static final class NbuStandIn extends NbuDataServiceGrpc.NbuDataServiceImplBase {
        @Override public void listDirectories(ua.obs.nbu.api.v1.ListDirectoriesRequest request, StreamObserver<ua.obs.nbu.api.v1.ListDirectoriesResponse> observer) {
            if (outage) { observer.onError(Status.UNAVAILABLE.asRuntimeException()); return; }
            var response = ua.obs.nbu.api.v1.ListDirectoriesResponse.newBuilder();
            new TreeMap<>(REVISIONS).forEach((code, revision) -> response.addDirectories(
                    ua.obs.nbu.api.v1.DirectoryInfo.newBuilder().setCode(code).setName("Довідник " + code).setRevision(revision)));
            observer.onNext(response.build()); observer.onCompleted();
        }
        @Override public void getDirectory(GetDirectoryRequest request, StreamObserver<Directory> observer) {
            FETCHED.add(request.getCode());
            var entries = DIRECTORIES.get(request.getCode());
            if (entries == null) { observer.onError(Status.FAILED_PRECONDITION.asRuntimeException()); return; }
            observer.onNext(Directory.newBuilder().setCode(request.getCode()).addAllEntries(entries).build()); observer.onCompleted();
        }
        @Override public void getOfficialRates(ua.obs.nbu.api.v1.GetOfficialRatesRequest request, StreamObserver<ua.obs.nbu.api.v1.OfficialRates> observer) {
            FETCHED.add(request.getDate());
            var response = ua.obs.nbu.api.v1.OfficialRates.newBuilder().setDate(request.getDate());
            var usd = RATES.get(request.getDate());
            if (usd != null) response.addRates(rate("USD", "840", usd)).addRates(rate("IRR", "364", "0.000000012345"));
            observer.onNext(response.build()); observer.onCompleted();
        }
        private static ua.obs.nbu.api.v1.OfficialRate rate(String currency, String numeric, String value) {
            return ua.obs.nbu.api.v1.OfficialRate.newBuilder().setCurrency(currency).setNumericCode(numeric).setName(currency).setUahPerUnit(value).build();
        }
    }

    @DynamicPropertySource static void properties(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url", postgres::getJdbcUrl);
        p.add("spring.datasource.username", postgres::getUsername);
        p.add("spring.datasource.password", postgres::getPassword);
        p.add("spring.grpc.server.port", () -> 0);
        p.add("spring.ssl.bundle.pem.grpc-server.keystore.certificate", () -> tls.authorized.certificate().toString());
        p.add("spring.ssl.bundle.pem.grpc-server.keystore.private-key", () -> tls.authorized.key().toString());
        p.add("spring.ssl.bundle.pem.grpc-server.truststore.certificate", () -> tls.caCertificate.toString());
        p.add("reference.grpc.administrators", () -> "spiffe://obs.test/backoffice-service");
        p.add("reference.grpc.readers", () -> "spiffe://obs.test/payment-service");
        p.add("reference.nbu.address", () -> "localhost:" + nbu.getPort());
        p.add("reference.nbu.certificate", () -> tls.reader.certificate().toString());
        p.add("reference.nbu.private-key", () -> tls.reader.key().toString());
        p.add("reference.nbu.ca", () -> tls.caCertificate.toString());
        p.add("reference.refresh.enabled", () -> false);
        p.add("reference.refresh.rate-history-days", () -> 5);
        p.add("obs.audit.relay-enabled", () -> false);
    }

    @Autowired GrpcServerLifecycle server;
    @Autowired JdbcTemplate sql;
    @Autowired NbuRefresh refresh;
    @Autowired BuiltInDirectories builtIn;
    @Autowired DirectoryLoader loader;
    @Autowired ua.obs.reference.application.OfficialRates rates;
    private static ManagedChannel readerChannel, adminChannel;

    @BeforeEach void reset() {
        sql.execute("TRUNCATE reference.directories, reference.official_rates, reference.audit_outbox CASCADE");
        DIRECTORIES.clear(); REVISIONS.clear(); RATES.clear(); FETCHED.clear(); outage = false;
    }
    @AfterAll static void close() {
        for (var channel : new ManagedChannel[] {readerChannel, adminChannel}) if (channel != null) channel.shutdownNow();
        nbu.shutdownNow(); postgres.stop();
    }

    @Test void changesAreVersionedAndRemovedCodesStayExplainable() throws Exception {
        publish("kl_r040", "r1", entry("2507", "Послуги", "R041", "2"), entry("8443", "Конверсія", "R041", "D"));
        refresh.refreshDirectories();
        assertThat(statuses("kl_r040", "2507", "9999")).containsExactly(LookupStatus.LOOKUP_STATUS_FOUND, LookupStatus.LOOKUP_STATUS_NOT_FOUND);
        assertThat(statuses("kl_unknown", "1")).containsExactly(LookupStatus.LOOKUP_STATUS_UNAVAILABLE);
        assertThat(directory("kl_r040").getVersion()).isEqualTo(1);

        FETCHED.clear();
        refresh.refreshDirectories();
        assertThat(FETCHED).as("an unchanged revision is not downloaded again").isEmpty();

        publish("kl_r040", "r2", entry("2507", "Інші послуги", "R041", "2"));
        refresh.refreshDirectories();
        var info = directory("kl_r040");
        assertThat(info.getVersion()).isEqualTo(2);
        assertThat(info.getActiveEntries()).isEqualTo(1);
        var found = lookup("kl_r040", "2507", "8443");
        assertThat(found.get(0).getEntry().getName()).isEqualTo("Інші послуги");
        assertThat(found.get(1).getEntry()).satisfies(removed -> {
            assertThat(removed.getActive()).isFalse();
            assertThat(removed.getName()).isEqualTo("Конверсія");
        });
        publish("kl_r040", "r3", entry("2507", "Інші послуги", "R041", "2"));
        refresh.refreshDirectories();
        assertThat(directory("kl_r040").getVersion()).as("a new revision with the same content").isEqualTo(2);
    }

    @Test void brokenDownloadsKeepTheLastGoodVersionAndDoNotStopOthers() throws Exception {
        var full = new ArrayList<DirectoryEntry>();
        for (int i = 0; i < 30; i++) full.add(entry("%02d".formatted(i), "Код " + i));
        DIRECTORIES.put("kl_a", full); REVISIONS.put("kl_a", "1");
        publish("kl_b", "1", entry("1", "Б"));
        refresh.refreshDirectories();
        DIRECTORIES.put("kl_a", full.subList(0, 10)); REVISIONS.put("kl_a", "2");
        publish("kl_b", "2", entry("1", "Б2"));
        REVISIONS.put("kl_missing", "1");
        refresh.refreshDirectories();
        assertThat(directory("kl_a").getLastError()).isEqualTo("SUSPICIOUS_SHRINK");
        assertThat(directory("kl_a").getActiveEntries()).isEqualTo(30);
        assertThat(statuses("kl_a", "29")).containsExactly(LookupStatus.LOOKUP_STATUS_FOUND);
        assertThat(directory("kl_b").getVersion()).isEqualTo(2);
        assertThat(directory("kl_missing").getLastError()).isEqualTo("NBU_DATA_REJECTED");
        assertThat(statuses("kl_missing", "1")).containsExactly(LookupStatus.LOOKUP_STATUS_UNAVAILABLE);
        DIRECTORIES.put("kl_a", full);
        refresh.refreshDirectories();
        assertThat(directory("kl_a").hasLastError()).as("a failed directory is retried without a new revision").isFalse();
        outage = true;
        refresh.refreshDirectories();
        assertThat(statuses("kl_b", "1")).containsExactly(LookupStatus.LOOKUP_STATUS_FOUND);
    }

    @Test void banksIncludeTheTreasuryAndTheNationalBank() throws Exception {
        publish("banks", "1", entry("322001", "Універсал", "ACTIVE", "true"), entry("300012", "Закритий", "ACTIVE", "false"));
        refresh.refreshDirectories();
        assertThat(lookup("banks", "899998", "300001", "322001")).allSatisfy(result ->
                assertThat(result.getEntry().getAttributesOrThrow("ACTIVE")).isEqualTo("true"));
        assertThat(lookup("banks", "899998").getFirst().getEntry().getAttributesOrThrow("TYPE")).isEqualTo("TREASURY");
    }

    @Test void ratesFallBackToTheNearestEarlierDayAndAcceptCorrections() throws Exception {
        var today = rates.today();
        RATES.put(today.minusDays(1).toString(), "44.98");
        RATES.put(today.minusDays(4).toString(), "45.1");
        refresh.refreshRates();
        var current = reader().getOfficialRates(GetOfficialRatesRequest.newBuilder().addCurrencies("USD").addCurrencies("UAH").addCurrencies("ZZZ").build());
        assertThat(current.getDate()).isEqualTo(today.minusDays(1).toString());
        assertThat(current.getRatesList()).extracting(rate -> rate.getCurrency() + rate.getUahPerUnit()).containsExactly("UAH1", "USD44.98");
        assertThat(rate(today.minusDays(2), "USD")).isEqualTo("45.1");
        assertThat(rate(today, "IRR")).isEqualTo("0.000000012345");
        assertThat(FETCHED).contains(today.plusDays(1).toString(), today.minusDays(5).toString());

        RATES.put(today.toString(), "44.9557");
        FETCHED.clear();
        refresh.refreshRates();
        assertThat(rate(today, "USD")).isEqualTo("44.9557");
        assertThat(FETCHED).as("loaded earlier days are final").doesNotContain(today.minusDays(1).toString());
        RATES.put(today.toString(), "44.9558");
        refresh.refreshRates();
        assertThat(rate(today, "USD")).isEqualTo("44.9558");
        assertStatus(Status.Code.NOT_FOUND, () -> rate(today.minusDays(30), "USD"));
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> reader().getOfficialRates(GetOfficialRatesRequest.newBuilder().setDate("25.12.2026").build()));
    }

    @Test void bankMaintainedDirectoriesAreReplacedOnceAndAudited() throws Exception {
        var request = ReplaceDirectoryRequest.newBuilder().setDirectory("bic").setEmployeeId(UUID.randomUUID().toString())
                .addEntries(NewEntry.newBuilder().setCode("COBADEFFXXX").setName("Commerzbank").putAttributes("COUNTRY", "DE")).build();
        assertThat(statuses("bic", "COBADEFFXXX")).containsExactly(LookupStatus.LOOKUP_STATUS_UNAVAILABLE);
        assertThat(admin().replaceDirectory(request).getVersion()).isEqualTo(1);
        assertThat(admin().replaceDirectory(request).getVersion()).as("a retried request").isEqualTo(1);
        assertThat(sql.queryForObject("select count(*) from reference.audit_outbox where payload::jsonb->>'action' = 'REFERENCE_DIRECTORY_REPLACED'", Long.class)).isEqualTo(1);
        var next = request.toBuilder().clearEntries().addEntries(NewEntry.newBuilder().setCode("CHASUS33").setName("JPMorgan")).build();
        assertStatus(Status.Code.ABORTED, () -> admin().replaceDirectory(next));
        assertThat(admin().replaceDirectory(next.toBuilder().setExpectedVersion(1).build()).getVersion()).isEqualTo(2);
        for (var invalid : List.of(next.toBuilder().setDirectory("kl_r040").build(), next.toBuilder().setEmployeeId("me").build(),
                next.toBuilder().clearEntries().build(), next.toBuilder().addEntries(NewEntry.newBuilder().setCode("bad").setName("x")).build(),
                next.toBuilder().addEntries(next.getEntries(0)).build()))
            assertStatus(Status.Code.INVALID_ARGUMENT, () -> admin().replaceDirectory(invalid));
        assertStatus(Status.Code.PERMISSION_DENIED, () -> ReferenceDataAdminServiceGrpc.newBlockingStub(readerChannel).replaceDirectory(request));
        assertStatus(Status.Code.PERMISSION_DENIED, () -> ReferenceDataServiceGrpc.newBlockingStub(adminChannel).listDirectories(ListDirectoriesRequest.getDefaultInstance()));
    }

    @Test void searchIsLiteralAndPaged() throws Exception {
        publish("kl_c", "1", entry("A1", "Послуги 100%"), entry("A2", "Товари"), entry("B1", "ПОСЛУГИ зв'язку"), entry("Б1", "Інше"));
        refresh.refreshDirectories();
        assertThat(search("послуги", "", 10).getEntriesList()).extracting(Entry::getCode).containsExactly("A1", "B1");
        assertThat(search("a", "", 10).getEntriesList()).extracting(Entry::getCode).containsExactly("A1", "A2");
        assertThat(search("%", "", 10).getEntriesList()).extracting(Entry::getCode).containsExactly("A1");
        var codes = new ArrayList<String>();
        var token = "";
        do { var page = search("", token, 3); page.getEntriesList().forEach(entry -> codes.add(entry.getCode())); token = page.getNextPageToken(); } while (!token.isEmpty());
        assertThat(codes).containsExactly("A1", "A2", "B1", "Б1");
        assertStatus(Status.Code.INVALID_ARGUMENT, () -> search("", "", 501));
        assertStatus(Status.Code.NOT_FOUND, () -> reader().listEntries(ListEntriesRequest.newBuilder().setDirectory("nope").build()));
    }

    @Test void shippedDirectoriesLoadOnEveryStartWithoutNewVersions() throws Exception {
        builtIn.all().forEach(loader::load);
        builtIn.all().forEach(loader::load);
        assertThat(directory("iban_countries").getVersion()).isEqualTo(1);
        assertThat(lookup("iban_countries", "UA").getFirst().getEntry().getAttributesOrThrow("LENGTH")).isEqualTo("29");
        assertThat(lookup("tax_payment_codes", "101").getFirst().getEntry().getAttributesOrThrow("USED_BY")).isEqualTo("PAYER");
        assertThat(directory("tax_payment_codes").getActiveEntries()).isEqualTo(48);
    }

    private static void publish(String code, String revision, DirectoryEntry... entries) { DIRECTORIES.put(code, List.of(entries)); REVISIONS.put(code, revision); }
    private static DirectoryEntry entry(String code, String name, String... attributes) {
        var entry = DirectoryEntry.newBuilder().setCode(code).setName(name);
        for (int i = 0; i < attributes.length; i += 2) entry.putAttributes(attributes[i], attributes[i + 1]);
        return entry.build();
    }
    private DirectoryInfo directory(String code) throws Exception {
        return reader().listDirectories(ListDirectoriesRequest.getDefaultInstance()).getDirectoriesList().stream().filter(info -> info.getCode().equals(code)).findFirst().orElseThrow();
    }
    private List<LookupResult> lookup(String directory, String... codes) throws Exception {
        var request = LookupEntriesRequest.newBuilder();
        for (var code : codes) request.addKeys(EntryKey.newBuilder().setDirectory(directory).setCode(code));
        return reader().lookupEntries(request.build()).getResultsList();
    }
    private List<LookupStatus> statuses(String directory, String... codes) throws Exception { return lookup(directory, codes).stream().map(LookupResult::getStatus).toList(); }
    private ListEntriesResponse search(String query, String token, int size) throws Exception {
        return reader().listEntries(ListEntriesRequest.newBuilder().setDirectory("kl_c").setQuery(query).setPageToken(token).setPageSize(size).build());
    }
    private String rate(LocalDate date, String currency) throws Exception {
        return reader().getOfficialRates(GetOfficialRatesRequest.newBuilder().setDate(date.toString()).addCurrencies(currency).build()).getRates(0).getUahPerUnit();
    }
    private ReferenceDataServiceGrpc.ReferenceDataServiceBlockingStub reader() throws Exception {
        if (readerChannel == null) readerChannel = channel(tls.reader);
        return ReferenceDataServiceGrpc.newBlockingStub(readerChannel).withDeadlineAfter(20, TimeUnit.SECONDS);
    }
    private ReferenceDataAdminServiceGrpc.ReferenceDataAdminServiceBlockingStub admin() throws Exception {
        if (adminChannel == null) adminChannel = channel(tls.authorized);
        return ReferenceDataAdminServiceGrpc.newBlockingStub(adminChannel).withDeadlineAfter(20, TimeUnit.SECONDS);
    }
    private ManagedChannel channel(TlsTestMaterial.Leaf leaf) throws Exception {
        return NettyChannelBuilder.forAddress("localhost", server.getPort()).sslContext(GrpcSslContexts.forClient()
                .trustManager(tls.caCertificate.toFile()).keyManager(leaf.certificate().toFile(), leaf.key().toFile()).build()).build();
    }
    private static void assertStatus(Status.Code code, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(StatusRuntimeException.class, e -> assertThat(e.getStatus().getCode()).isEqualTo(code));
    }
}
