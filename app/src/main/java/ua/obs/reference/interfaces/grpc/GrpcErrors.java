package ua.obs.reference.interfaces.grpc;

import com.google.protobuf.Any;
import com.google.rpc.ErrorInfo;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;
import ua.obs.reference.domain.ReferenceProblem;

/** Status plus an ErrorInfo reason under domain obs.reference.v1. */
public final class GrpcErrors {
    private static final Logger LOG = LoggerFactory.getLogger(GrpcErrors.class);

    private GrpcErrors() { }

    public static StatusRuntimeException failure(Status status, String reason, String message) {
        var details = ErrorInfo.newBuilder().setDomain("obs.reference.v1").setReason(reason).build();
        return StatusProto.toStatusRuntimeException(com.google.rpc.Status.newBuilder()
                .setCode(status.getCode().value()).setMessage(message).addDetails(Any.pack(details)).build());
    }

    public static StatusRuntimeException translate(RuntimeException error) {
        return switch (error) {
            case StatusRuntimeException grpc -> grpc;
            case ReferenceProblem problem -> switch (problem.kind()) {
                case INVALID -> failure(Status.INVALID_ARGUMENT, problem.code(), "Invalid request");
                case NOT_FOUND -> failure(Status.NOT_FOUND, problem.code(), "Not available");
                case CONFLICT -> failure(Status.ABORTED, problem.code(), "Changed concurrently; reload before retrying");
                case REJECTED -> failure(Status.FAILED_PRECONDITION, problem.code(), "Precondition failed");
                case SOURCE_UNAVAILABLE -> failure(Status.UNAVAILABLE, problem.code(), "Source unavailable");
            };
            case DataAccessException store -> failure(Status.UNAVAILABLE, "STORE_UNAVAILABLE", "Reference data store unavailable");
            case CannotCreateTransactionException store -> failure(Status.UNAVAILABLE, "STORE_UNAVAILABLE", "Reference data store unavailable");
            default -> {
                LOG.error("Reference data operation failed: {}", error.getClass().getName());
                yield failure(Status.INTERNAL, "REFERENCE_OPERATION_FAILED", "Operation failed");
            }
        };
    }
}
