package ua.obs.reference.infrastructure.nbu;

import com.google.rpc.ErrorInfo;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.NettyChannelBuilder;
import io.grpc.protobuf.StatusProto;
import jakarta.annotation.PreDestroy;
import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import ua.obs.nbu.api.v1.GetDirectoryRequest;
import ua.obs.nbu.api.v1.GetOfficialRatesRequest;
import ua.obs.nbu.api.v1.ListDirectoriesRequest;
import ua.obs.nbu.api.v1.NbuDataServiceGrpc;
import ua.obs.reference.application.NbuSource;
import ua.obs.reference.domain.Entry;
import ua.obs.reference.domain.OfficialRate;
import ua.obs.reference.domain.ReferenceProblem;

/** mTLS client of obs-nbu-adapter. */
@Component
public class GrpcNbuSource implements NbuSource {
    private static final int MAX_MESSAGE = 32 * 1024 * 1024;
    private final ManagedChannel channel;

    public GrpcNbuSource(NbuProperties properties) {
        if (!properties.configured()) { channel = null; return; }
        try {
            channel = NettyChannelBuilder.forTarget(properties.address()).maxInboundMessageSize(MAX_MESSAGE)
                    .sslContext(GrpcSslContexts.forClient().trustManager(new File(properties.ca()))
                            .keyManager(new File(properties.certificate()), new File(properties.privateKey())).build()).build();
        } catch (Exception invalid) { throw new IllegalStateException("Invalid NBU adapter mTLS configuration", invalid); }
    }

    @Override public boolean configured() { return channel != null; }

    @Override public List<OfficialRate> rates(LocalDate date) {
        var response = call(stub -> stub.getOfficialRates(GetOfficialRatesRequest.newBuilder().setDate(date.toString()).build()));
        if (!date.toString().equals(response.getDate())) throw rejected("RATE_DATE_MISMATCH");
        try {
            return response.getRatesList().stream().map(rate -> new OfficialRate(rate.getCurrency(), rate.getNumericCode(), rate.getName(),
                    new BigDecimal(rate.getUahPerUnit()))).toList();
        } catch (NumberFormatException malformed) { throw rejected("INVALID_RATE"); }
    }

    @Override public List<Listed> directories() {
        return call(stub -> stub.listDirectories(ListDirectoriesRequest.getDefaultInstance())).getDirectoriesList().stream()
                .map(info -> new Listed(info.getCode(), info.getName(), info.hasRevision() ? info.getRevision() : null)).toList();
    }

    @Override public List<Entry> entries(String directory) {
        var response = call(stub -> stub.getDirectory(GetDirectoryRequest.newBuilder().setCode(directory).build()));
        if (!directory.equals(response.getCode())) throw rejected("DIRECTORY_MISMATCH");
        return response.getEntriesList().stream().map(entry -> new Entry(entry.getCode(), entry.getName(), entry.getAttributesMap())).toList();
    }

    private <T> T call(Function<NbuDataServiceGrpc.NbuDataServiceBlockingStub, T> request) {
        if (channel == null) throw new ReferenceProblem(ReferenceProblem.Kind.SOURCE_UNAVAILABLE, "NBU_NOT_CONFIGURED");
        try { return request.apply(NbuDataServiceGrpc.newBlockingStub(channel).withDeadlineAfter(150, TimeUnit.SECONDS)); }
        catch (StatusRuntimeException failure) {
            throw switch (failure.getStatus().getCode()) {
                case FAILED_PRECONDITION, NOT_FOUND, INVALID_ARGUMENT -> rejected(reason(failure));
                default -> new ReferenceProblem(ReferenceProblem.Kind.SOURCE_UNAVAILABLE, "NBU_UNAVAILABLE");
            };
        }
    }

    private static String reason(StatusRuntimeException failure) {
        var status = StatusProto.fromThrowable(failure);
        if (status != null) for (var detail : status.getDetailsList()) {
            try {
                var reason = detail.is(ErrorInfo.class) ? detail.unpack(ErrorInfo.class).getReason() : "";
                if (reason.matches("[A-Z][A-Z0-9_]{2,63}")) return reason;
            } catch (com.google.protobuf.InvalidProtocolBufferException ignored) { /* fall through to the generic code */ }
        }
        return "NBU_DATA_REJECTED";
    }
    private static ReferenceProblem rejected(String code) { return new ReferenceProblem(ReferenceProblem.Kind.REJECTED, code); }

    @PreDestroy public void close() { if (channel != null) channel.shutdownNow(); }
}
