package validation.middleware;

import com.github.rylxes.softdelete.SoftDeleteRepository;

import java.util.List;
import java.util.Optional;

public interface MerchantDetailRepository extends SoftDeleteRepository<MerchantDetail, Long> {
    Optional<MerchantDetail> findByMerchantId(String merchantId);
}
