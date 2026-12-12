package validation.websocket;

import com.github.rylxes.softdelete.SoftDeleteRepository;

import java.util.List;
import java.util.Optional;

public interface ClientCredentialsRepository extends SoftDeleteRepository<ClientCredentials, Long> {
    Optional<ClientCredentials> findByClientIdAndActiveTrue(String clientId);
}
