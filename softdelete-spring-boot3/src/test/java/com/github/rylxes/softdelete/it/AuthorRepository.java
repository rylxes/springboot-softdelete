package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;

public interface AuthorRepository extends SoftDeleteRepository<Author, Long> {
}
