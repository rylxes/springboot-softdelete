package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

public interface AccountRepository extends SoftDeleteRepository<Account, Long> {

    Optional<Account> findByEmail(String email);
}
