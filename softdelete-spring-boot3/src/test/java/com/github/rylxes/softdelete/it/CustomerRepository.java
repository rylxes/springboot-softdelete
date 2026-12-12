package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;

public interface CustomerRepository extends SoftDeleteRepository<Customer, Long> {
}
