package validation.websocket;

import com.github.rylxes.softdelete.SoftDeleteRepository;

import java.util.List;
import java.util.Optional;

public interface PayWithSendTransactionsRepository extends SoftDeleteRepository<PayWithSendTransactions, Long> {
    List<PayWithSendTransactions> findByTerminalId(String terminalId);
}
