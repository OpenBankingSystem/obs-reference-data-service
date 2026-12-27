package ua.obs.reference.application;

import java.util.List;
import ua.obs.reference.domain.DirectoryContent;
import ua.obs.reference.domain.Entry;

/** Port to data shipped with the service. */
public interface BuiltInDirectories {
    List<DirectoryContent> all();
    /** The National Bank and the Treasury take part in settlements but are absent from the register of banks. */
    List<Entry> settlementParticipants();
}
