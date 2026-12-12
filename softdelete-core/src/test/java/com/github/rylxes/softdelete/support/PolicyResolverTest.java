package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.OnSoftDelete;
import com.github.rylxes.softdelete.RecreateStrategy;
import com.github.rylxes.softdelete.RelationAction;
import com.github.rylxes.softdelete.SoftDeletable;
import com.github.rylxes.softdelete.SoftDeleteColumn;
import com.github.rylxes.softdelete.SoftDeleteConfigurationException;
import com.github.rylxes.softdelete.SoftDeleteRecreate;
import com.github.rylxes.softdelete.SoftDeleteRetention;
import com.github.rylxes.softdelete.SoftDeleteUnique;
import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PolicyResolverTest {

    abstract static class Base implements SoftDeletable {
        private Instant deletedAt;
        public Instant getDeletedAt() { return deletedAt; }
        public void setDeletedAt(Instant d) { deletedAt = d; }
    }

    static class Plain extends Base {
        @SoftDeleteUnique String email;
        String name;
    }

    @SoftDeleteColumn("removed_at")
    @SoftDeleteRetention("6M")
    @SoftDeleteRecreate(RecreateStrategy.REVIVE)
    static class Annotated extends Base {
        @SoftDeleteUnique Long accountNumber;
    }

    static class BadUnique extends Base {
        @SoftDeleteUnique Long accountNumber;
    }

    static class Child extends Base {
        @OnSoftDelete(RelationAction.RESTRICT) Plain parent;
        Plain other;
    }

    private final PolicyResolver.ColumnLengths len = f -> 40;

    @Test
    void defaults() {
        SoftDeleteProperties props = new SoftDeleteProperties();
        EntityPolicy p = new PolicyResolver(props).resolve(Plain.class, "Plain", "plain", "id", len);
        assertThat(p.getColumn()).isEqualTo("deleted_at");
        assertThat(p.isEnabled()).isTrue();
        assertThat(p.getRetention().toString()).isEqualTo("365d");
        assertThat(p.getStrategy()).isEqualTo(RecreateStrategy.FREE_UNIQUE);
        assertThat(p.getUniqueFields()).extracting("name").containsExactly("email");
        assertThat(p.lengthOf(p.getUniqueFields().get(0))).isEqualTo(40);
    }

    @Test
    void annotationsBeatGlobals_tablePropertiesBeatAnnotations() {
        SoftDeleteProperties props = new SoftDeleteProperties();
        props.setColumnName("gone_at");
        EntityPolicy p = new PolicyResolver(props).resolve(Annotated.class, "Annotated", "annotated", "id", len);
        assertThat(p.getColumn()).isEqualTo("removed_at");
        assertThat(p.getRetention().toString()).isEqualTo("6M");
        assertThat(p.getStrategy()).isEqualTo(RecreateStrategy.REVIVE);

        SoftDeleteProperties.TableSettings t = new SoftDeleteProperties.TableSettings();
        t.setEnabled(false);
        t.setRetention("never");
        t.setRecreateStrategy(RecreateStrategy.FREE_UNIQUE);
        props.getTables().put("ANNOTATED", t);
        assertThatThrownBy(() -> new PolicyResolver(props).resolve(Annotated.class, "Annotated", "annotated", "id", len))
                .isInstanceOf(SoftDeleteConfigurationException.class)
                .hasMessageContaining("accountNumber");
    }

    @Test
    void tableKeyMatchesTableOrEntityNameLoosely() {
        SoftDeleteProperties props = new SoftDeleteProperties();
        SoftDeleteProperties.TableSettings t = new SoftDeleteProperties.TableSettings();
        t.setEnabled(false);
        props.getTables().put("audit-log", t);
        EntityPolicy p = new PolicyResolver(props).resolve(Plain.class, "AuditLog", "some_table", "id", len);
        assertThat(p.isEnabled()).isFalse();
        assertThat(new PolicyResolver(props).unknownTableKeys(Arrays.asList("some_table", "AuditLog"))).isEmpty();
        assertThat(new PolicyResolver(props).unknownTableKeys(Collections.singletonList("x"))).containsExactly("audit-log");
    }

    @Test
    void freeUniqueOnNonStringFailsWithAdvice() {
        assertThatThrownBy(() -> new PolicyResolver(new SoftDeleteProperties()).resolve(BadUnique.class, "BadUnique", "bad", "id", len))
                .isInstanceOf(SoftDeleteConfigurationException.class)
                .hasMessageContaining("REVIVE");
    }

    @Test
    void relationAction_propertyBeatsAnnotationBeatsDefault() throws Exception {
        SoftDeleteProperties props = new SoftDeleteProperties();
        PolicyResolver r = new PolicyResolver(props);
        assertThat(r.resolveAction(Child.class.getDeclaredField("parent"), null, "Child", "Plain").getAction())
                .isEqualTo(RelationAction.RESTRICT);
        PolicyResolver.Resolved other = r.resolveAction(Child.class.getDeclaredField("other"), null, "Child", "Plain");
        assertThat(other.getAction()).isEqualTo(RelationAction.SAFE);
        assertThat(other.isDeclared()).isFalse();

        props.getRelations().getActions().put("Child", Collections.singletonMap("parent", RelationAction.DETACH));
        assertThat(r.resolveAction(Child.class.getDeclaredField("parent"), null, "Child", "Plain").getAction())
                .isEqualTo(RelationAction.DETACH);
    }
}
