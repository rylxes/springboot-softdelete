package com.github.rylxes.softdelete.legacy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = LegacyApplication.class, properties = "spring.datasource.url=jdbc:h2:mem:legacy;DB_CLOSE_DELAY=-1")
class LegacyFactoryBeanTest {

    @Autowired LegacyThingRepository repo;

    @Test
    void factoryBeanConfigurationStillWorks() {
        LegacyThing t = repo.save(new LegacyThing());
        repo.softDelete(t);
        assertThat(repo.findAll()).isEmpty();
        assertThat(repo.countWithTrashed()).isEqualTo(1);
    }
}
