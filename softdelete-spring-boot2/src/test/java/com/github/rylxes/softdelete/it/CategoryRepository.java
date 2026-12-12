package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;

public interface CategoryRepository extends SoftDeleteRepository<Category, Long> {
}
