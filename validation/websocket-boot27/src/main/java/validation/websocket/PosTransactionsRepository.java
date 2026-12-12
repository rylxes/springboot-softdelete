package validation.websocket;

import com.github.rylxes.softdelete.SoftDeleteRepository;

import java.util.List;
import java.util.Optional;

public interface PosTransactionsRepository extends SoftDeleteRepository<PosTransactions, Long> {
    Optional<PosTransactions> findByUniqueId(String uniqueId);
}
