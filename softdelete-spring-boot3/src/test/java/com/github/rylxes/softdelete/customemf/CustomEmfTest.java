package com.github.rylxes.softdelete.customemf;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = CustomEmfApplication.class, properties = "spring.main.web-application-type=none")
class CustomEmfTest {

    @Autowired GizmoRepository gizmos;
    @Autowired JdbcTemplate jdbc;

    @Test
    void ownEntityManagerFactory_getsSoftDelete_andKeepsItsInitializer() {
        Gizmo g = gizmos.save(new Gizmo());
        gizmos.delete(g);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gizmo", Long.class)).isEqualTo(1);
        assertThat(gizmos.findAll()).isEmpty();
        assertThat(CustomEmfApplication.APP_INITIALIZER_CALLS.get()).isPositive();
    }
}
