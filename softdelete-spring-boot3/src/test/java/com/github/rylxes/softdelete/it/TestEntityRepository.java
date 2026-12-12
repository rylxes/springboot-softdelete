package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

public interface TestEntityRepository extends SoftDeleteRepository<TestEntity, Long> {

    List<TestEntity> findByName(String name);

    @Transactional
    long deleteByName(String name);

    @Query("select t from TestEntity t where t.name like :prefix%")
    List<TestEntity> jpqlByPrefix(@Param("prefix") String prefix);
}
