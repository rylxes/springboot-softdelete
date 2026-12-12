package validation.coralpay;

import com.github.rylxes.softdelete.SoftDeleteRepository;

import java.util.Optional;

public interface HostConfigurationRepository extends SoftDeleteRepository<HostConfiguration, Long> {
    /** Replaces the real findByTerminalIdAndDeleted(terminalId, false). */
    Optional<HostConfiguration> findByTerminalId(String terminalId);
}
