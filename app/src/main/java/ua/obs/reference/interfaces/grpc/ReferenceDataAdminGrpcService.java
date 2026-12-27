package ua.obs.reference.interfaces.grpc;

import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;
import ua.obs.reference.api.v1.DirectoryInfo;
import ua.obs.reference.api.v1.ReferenceDataAdminServiceGrpc;
import ua.obs.reference.api.v1.ReplaceDirectoryRequest;
import ua.obs.reference.application.ManagedDirectories;
import ua.obs.reference.domain.Entry;

@GrpcService
public class ReferenceDataAdminGrpcService extends ReferenceDataAdminServiceGrpc.ReferenceDataAdminServiceImplBase {
    private final ManagedDirectories directories;
    public ReferenceDataAdminGrpcService(ManagedDirectories directories) { this.directories = directories; }

    @Override public void replaceDirectory(ReplaceDirectoryRequest request, StreamObserver<DirectoryInfo> observer) {
        Calls.respond(observer, () -> ReferenceMessages.directory(directories.replace(ReferenceMessages.uuid(request.getEmployeeId()),
                request.getDirectory(), request.getExpectedVersion(), request.getEntriesList().stream()
                        .map(entry -> new Entry(entry.getCode(), entry.getName(), entry.getAttributesMap())).toList())));
    }
}
