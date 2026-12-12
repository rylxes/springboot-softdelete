package com.github.rylxes.softdelete.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Every ORM delete path becomes a soft delete. */
class DeleteInterceptionTest extends AbstractIT {

    @Autowired TestEntityRepository repo;
    @Autowired BoxRepository boxes;
    @Autowired CrateRepository crates;

    @Test
    void entityManagerRemove_softDeletes() {
        TestEntity t = repo.save(new TestEntity("t"));
        inTx(() -> em.remove(em.find(TestEntity.class, t.getId())));

        assertThat(rows("test_entity")).isEqualTo(1);
        assertThat(trashedRows("test_entity")).isEqualTo(1);
        assertThat(repo.findAll()).isEmpty();
    }

    @Test
    void derivedDelete_softDeletes() {
        repo.save(new TestEntity("dup"));
        repo.save(new TestEntity("dup"));
        repo.deleteByName("dup");

        assertThat(trashedRows("test_entity")).isEqualTo(2);
    }

    @Test
    void repositoryDeletes_softDelete() {
        TestEntity a = repo.save(new TestEntity("a"));
        TestEntity b = repo.save(new TestEntity("b"));
        TestEntity c = repo.save(new TestEntity("c"));
        TestEntity d = repo.save(new TestEntity("d"));
        repo.delete(a);
        repo.deleteById(b.getId());
        repo.deleteAllInBatch(Arrays.asList(c));
        repo.deleteAllByIdInBatch(Arrays.asList(d.getId()));

        assertThat(rows("test_entity")).isEqualTo(4);
        assertThat(trashedRows("test_entity")).isEqualTo(4);
    }

    @Test
    void deleteAllInBatch_noArgs_softDeletes() {
        repo.save(new TestEntity("a"));
        repo.save(new TestEntity("b"));
        repo.deleteAllInBatch();

        assertThat(trashedRows("test_entity")).isEqualTo(2);
    }

    @Test
    void orphanRemoval_softDeletesChild() {
        Long boxId = inTx(() -> {
            Box box = new Box("box");
            Crate c1 = new Crate("c1");
            c1.setBox(box);
            Crate c2 = new Crate("c2");
            c2.setBox(box);
            box.getCrates().add(c1);
            box.getCrates().add(c2);
            em.persist(box);
            return box.getId();
        });
        inTx(() -> {
            Box box = em.find(Box.class, boxId);
            box.getCrates().remove(0);
        });

        assertThat(rows("crate")).isEqualTo(2);
        assertThat(trashedRows("crate")).isEqualTo(1);
    }

    @Test
    void cascadeRemove_softDeletesParentAndChildren() {
        Long boxId = inTx(() -> {
            Box box = new Box("box");
            Crate c1 = new Crate("c1");
            c1.setBox(box);
            box.getCrates().add(c1);
            em.persist(box);
            return box.getId();
        });
        inTx(() -> em.remove(em.find(Box.class, boxId)));

        assertThat(trashedRows("box")).isEqualTo(1);
        assertThat(trashedRows("crate")).isEqualTo(1);
    }

    @Test
    void softDelete_alreadyTrashed_isNoOp() {
        TestEntity t = repo.save(new TestEntity("t"));
        repo.softDelete(t);
        at(T0.plusSeconds(3600));
        repo.delete(repo.findByIdWithTrashed(t.getId()).get());
        repo.softDelete(repo.findByIdWithTrashed(t.getId()).get());

        assertThat(repo.findByIdWithTrashed(t.getId()).get().getDeletedAt()).isEqualTo(T0);
        assertThat(recorder.events).hasSize(1);
    }
}
