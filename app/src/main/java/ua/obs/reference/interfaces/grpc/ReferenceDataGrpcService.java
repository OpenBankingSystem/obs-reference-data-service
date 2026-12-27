package ua.obs.reference.interfaces.grpc;

import io.grpc.stub.StreamObserver;
import java.util.Set;
import org.springframework.grpc.server.service.GrpcService;
import ua.obs.reference.api.v1.*;
import ua.obs.reference.application.DirectoryQueries;

@GrpcService
public class ReferenceDataGrpcService extends ReferenceDataServiceGrpc.ReferenceDataServiceImplBase {
    private final DirectoryQueries directories;
    private final ua.obs.reference.application.OfficialRates rates;

    public ReferenceDataGrpcService(DirectoryQueries directories, ua.obs.reference.application.OfficialRates rates) {
        this.directories = directories; this.rates = rates;
    }

    @Override public void listDirectories(ListDirectoriesRequest request, StreamObserver<ListDirectoriesResponse> observer) {
        Calls.respond(observer, () -> ListDirectoriesResponse.newBuilder()
                .addAllDirectories(directories.directories().stream().map(ReferenceMessages::directory).toList()).build());
    }

    @Override public void listEntries(ListEntriesRequest request, StreamObserver<ListEntriesResponse> observer) {
        Calls.respond(observer, () -> {
            var page = directories.entries(request.getDirectory(), request.getQuery(), request.getIncludeInactive(), request.getPageToken(),
                    request.hasPageSize() ? request.getPageSize() : 100);
            return ListEntriesResponse.newBuilder().addAllEntries(page.entries().stream().map(ReferenceMessages::entry).toList())
                    .setNextPageToken(page.next()).setVersion(page.version()).build();
        });
    }

    @Override public void lookupEntries(LookupEntriesRequest request, StreamObserver<LookupEntriesResponse> observer) {
        Calls.respond(observer, () -> {
            var found = directories.lookup(request.getKeysList().stream().map(key -> new DirectoryQueries.Key(key.getDirectory(), key.getCode())).toList());
            var response = LookupEntriesResponse.newBuilder();
            for (int i = 0; i < found.size(); i++) {
                var result = LookupResult.newBuilder().setKey(request.getKeys(i)).setStatus(LookupStatus.valueOf("LOOKUP_STATUS_" + found.get(i).status().name()));
                if (found.get(i).entry() != null) result.setEntry(ReferenceMessages.entry(found.get(i).entry()));
                response.addResults(result);
            }
            return response.build();
        });
    }

    @Override public void getOfficialRates(GetOfficialRatesRequest request, StreamObserver<OfficialRates> observer) {
        Calls.respond(observer, () -> {
            var day = rates.inForce(request.hasDate() ? ReferenceMessages.date(request.getDate()) : null, Set.copyOf(request.getCurrenciesList()));
            var response = OfficialRates.newBuilder().setDate(day.date().toString());
            for (var rate : day.rates()) response.addRates(OfficialRate.newBuilder().setCurrency(rate.currency())
                    .setNumericCode(rate.numericCode()).setName(rate.name()).setUahPerUnit(rate.uahPerUnit().toPlainString()));
            return response.build();
        });
    }
}
