package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;

public interface PlayerRepository extends SoftDeleteRepository<Player, Long> {
}
