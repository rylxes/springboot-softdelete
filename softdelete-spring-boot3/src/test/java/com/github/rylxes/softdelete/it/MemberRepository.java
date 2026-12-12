package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;

public interface MemberRepository extends SoftDeleteRepository<Member, Long> {
}
