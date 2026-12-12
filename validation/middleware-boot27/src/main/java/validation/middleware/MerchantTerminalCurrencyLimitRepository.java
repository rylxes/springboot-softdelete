package validation.middleware;

import com.github.rylxes.softdelete.SoftDeleteRepository;

import java.util.List;
import java.util.Optional;

public interface MerchantTerminalCurrencyLimitRepository extends SoftDeleteRepository<MerchantTerminalCurrencyLimit, Long> {
    
}
