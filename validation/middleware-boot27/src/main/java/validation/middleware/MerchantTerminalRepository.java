package validation.middleware;

import com.github.rylxes.softdelete.SoftDeleteRepository;

import java.util.List;
import java.util.Optional;

public interface MerchantTerminalRepository extends SoftDeleteRepository<MerchantTerminal, Long> {
    List<MerchantTerminal> findByNibbsTerminalId(String nibbsTerminalId);
}
