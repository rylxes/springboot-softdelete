package com.github.rylxes.softdelete.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** 1.0.0 bug: softdelete.column-name was ignored. */
@SpringBootTest(classes = TestApplication.class, properties = {
        "softdelete.column-name=gone_at",
        "spring.datasource.url=jdbc:h2:mem:globalcol;DB_CLOSE_DELAY=-1"})
class GlobalColumnNameTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired TestEntityRepository repo;

    @Test
    void globalColumnName_appliesUnlessAnnotated() {
        TestEntity t = repo.save(new TestEntity("x"));
        repo.softDelete(t);

        assertThat(jdbc.queryForList("SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = 'TEST_ENTITY'", String.class))
                .contains("GONE_AT").doesNotContain("DELETED_AT");
        assertThat(jdbc.queryForList("SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = 'CUSTOM_COL_ENTITY'", String.class))
                .contains("REMOVED_AT");
        assertThat(repo.findAll()).isEmpty();
        assertThat(repo.countWithTrashed()).isEqualTo(1);
    }
}
