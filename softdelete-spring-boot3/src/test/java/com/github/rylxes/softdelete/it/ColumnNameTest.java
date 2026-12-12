package com.github.rylxes.softdelete.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** 1.0.0 bug: @SoftDeleteColumn was ignored. */
class ColumnNameTest extends AbstractIT {

    @Autowired CustomColumnEntityRepository repo;

    @Test
    void softDeleteColumnAnnotation_isUsedForColumnAndFilter() {
        CustomColumnEntity gone = repo.save(new CustomColumnEntity("gone"));
        repo.save(new CustomColumnEntity("kept"));
        repo.softDelete(gone);

        assertThat(columnsOf("CUSTOM_COL_ENTITY")).contains("REMOVED_AT").doesNotContain("DELETED_AT");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM custom_col_entity WHERE removed_at IS NOT NULL", Long.class))
                .isEqualTo(1);
        assertThat(repo.findAll()).extracting(CustomColumnEntity::getLabel).containsExactly("kept");
        assertThat(repo.findAllTrashed()).extracting(CustomColumnEntity::getLabel).containsExactly("gone");
    }

    @Test
    void otherEntitiesKeepDefaultColumn() {
        assertThat(columnsOf("TEST_ENTITY")).contains("DELETED_AT");
    }

    java.util.List<String> columnsOf(String table) {
        return jdbc.queryForList("SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = ?", String.class, table);
    }
}
