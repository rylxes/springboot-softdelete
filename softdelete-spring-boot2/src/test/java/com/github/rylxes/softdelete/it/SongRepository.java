package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;

public interface SongRepository extends SoftDeleteRepository<Song, Long> {
}
