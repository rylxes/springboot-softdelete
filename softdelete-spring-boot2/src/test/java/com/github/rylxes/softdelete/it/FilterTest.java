package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDelete;
import com.github.rylxes.softdelete.SoftDeletableEntity;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Trashed rows stay out of every kind of query unless a scope asks for them. */
class FilterTest extends AbstractIT {

    @Autowired TestEntityRepository repo;
    @Autowired CustomerRepository customers;
    @Autowired PurchaseOrderRepository orders;

    @Test
    void derivedQuery_outsideTransaction_excludesTrashed() {
        TestEntity a = repo.save(new TestEntity("a"));
        repo.save(new TestEntity("a"));
        repo.softDelete(a);

        assertThat(repo.findByName("a")).hasSize(1);
    }

    @Test
    void jpqlQuery_excludesTrashed() {
        TestEntity a = repo.save(new TestEntity("alpha"));
        repo.save(new TestEntity("alpine"));
        repo.softDelete(a);

        assertThat(repo.jpqlByPrefix("alp")).extracting(TestEntity::getName).containsExactly("alpine");
    }

    @Test
    void entityManagerQuery_insideTransaction_excludesTrashed() {
        TestEntity a = repo.save(new TestEntity("a"));
        repo.save(new TestEntity("b"));
        repo.softDelete(a);

        List<TestEntity> found = inTx(() -> em.createQuery("select t from TestEntity t", TestEntity.class).getResultList());
        assertThat(found).extracting(TestEntity::getName).containsExactly("b");
    }

    @Test
    void collection_excludesTrashedChildren() {
        Customer c = customers.save(new Customer("c"));
        PurchaseOrder o1 = new PurchaseOrder("o1");
        o1.setCustomer(c);
        PurchaseOrder o2 = new PurchaseOrder("o2");
        o2.setCustomer(c);
        orders.save(o1);
        orders.save(o2);
        orders.softDelete(o1);

        int size = inTx(() -> em.find(Customer.class, c.getId()).getOrders().size());
        assertThat(size).isEqualTo(1);
    }

    @Test
    void withTrashed_scope_includesTrashed_inDerivedQueries() {
        TestEntity a = repo.save(new TestEntity("a"));
        repo.softDelete(a);

        assertThat(repo.findByName("a")).isEmpty();
        assertThat(SoftDelete.withTrashed(() -> repo.findByName("a"))).hasSize(1);
        assertThat(repo.findByName("a")).isEmpty();
    }

    @Test
    void onlyTrashed_scope_returnsOnlyTrashed() {
        TestEntity a = repo.save(new TestEntity("x"));
        repo.save(new TestEntity("x"));
        repo.softDelete(a);

        List<TestEntity> trashed = SoftDelete.onlyTrashed(() -> repo.findByName("x"));
        assertThat(trashed).extracting(TestEntity::getId).containsExactly(a.getId());
    }

    @Test
    void scopeInsideTransaction_restoresPreviousFilterState() {
        TestEntity a = repo.save(new TestEntity("a"));
        repo.softDelete(a);

        inTx(() -> {
            assertThat(SoftDelete.withTrashed(() -> repo.findByName("a"))).hasSize(1);
            Session session = em.unwrap(Session.class);
            assertThat(session.getEnabledFilter(SoftDeletableEntity.FILTER_NAME)).isNotNull();
            assertThat(repo.findByName("a")).isEmpty();
        });
    }

    @Test
    void findAllTrashedPaged() {
        for (int i = 0; i < 5; i++) {
            repo.softDelete(repo.save(new TestEntity("t" + i)));
        }
        repo.save(new TestEntity("live"));

        assertThat(repo.findAllTrashed(org.springframework.data.domain.PageRequest.of(0, 2)).getTotalElements()).isEqualTo(5);
        assertThat(repo.findAllTrashed(org.springframework.data.domain.PageRequest.of(0, 2)).getContent()).hasSize(2);
    }
}
