package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;

public interface PersonRepository extends SoftDeleteRepository<Person, Long> {
}
