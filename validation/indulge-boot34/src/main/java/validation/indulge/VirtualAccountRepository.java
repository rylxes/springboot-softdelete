package validation.indulge;

import com.github.rylxes.softdelete.SoftDeleteRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface VirtualAccountRepository extends SoftDeleteRepository<VirtualAccountEntity, Long> {
    Optional<VirtualAccountEntity> findByAccountNumber(String accountNumber);

    @Transactional
    long deleteByAccountNumber(String accountNumber);
}
