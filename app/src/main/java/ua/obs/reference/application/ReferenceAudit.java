package ua.obs.reference.application;

import java.util.UUID;
import ua.obs.reference.domain.DirectoryInfo;

/** Port to the central audit; joins the caller's transaction. */
public interface ReferenceAudit {
    void replaced(UUID employee, DirectoryInfo directory);
}
