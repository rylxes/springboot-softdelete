package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDelete;
import com.github.rylxes.softdelete.support.RelationPolicy;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Regression tests for the issues found in code review. */
class ReviewFindingsTest extends AbstractIT {

    @Autowired EntityManagerFactory emf;
    @Autowired CustomerRepository customers;
    @Autowired AccountRepository accounts;
    @Autowired LabelRepository labels;
    @Autowired BasketRepository baskets;
    @Autowired ShelfRepository shelves;
    @Autowired WalletRepository wallets;
    @Autowired TestEntityRepository repo;

    @Test
    void scopes_applyToOpenSessionInViewEntityManager() {
        customers.save(new Customer("active"));
        customers.delete(customers.save(new Customer("trashed")));
        EntityManagerHolder holder = new EntityManagerHolder(emf.createEntityManager());
        TransactionSynchronizationManager.bindResource(emf, holder);
        try {
            assertThat(SoftDelete.onlyTrashed(() -> customers.findAll())).extracting(Customer::getName).containsExactly("trashed");
            assertThat(SoftDelete.withTrashed(() -> customers.findAll())).hasSize(2);
            assertThat(customers.findAll()).extracting(Customer::getName).containsExactly("active");
        } finally {
            TransactionSynchronizationManager.unbindResource(emf);
            holder.getEntityManager().close();
        }
    }

    @Test
    void joinTableCollections_hideTrashed() {
        Long articleId = inTx(() -> {
            Label keep = new Label("keep");
            Label gone = new Label("gone");
            em.persist(keep);
            em.persist(gone);
            Article a = new Article();
            a.getLabels().add(keep);
            a.getLabels().add(gone);
            a.getPinned().add(gone);
            em.persist(a);
            return a.getId();
        });
        labels.softDelete(labels.findAll().stream().filter(l -> l.getName().equals("gone")).findFirst().get());

        inTx(() -> {
            Article a = em.find(Article.class, articleId);
            assertThat(a.getLabels()).extracting(Label::getName).containsExactly("keep");
            assertThat(a.getPinned()).isEmpty();
        });
    }

    @Test
    void sameValueDeletedTwiceInOneSecond_doesNotCollide() {
        accounts.delete(accounts.save(new Account("z@x.com")));
        accounts.delete(accounts.save(new Account("z@x.com")));
        accounts.save(new Account("z@x.com"));
        assertThat(rows("account")).isEqualTo(3);
    }

    /** With IDENTITY ids Hibernate inserts the new child during the flush, before orphans: flush in between. */
    @Test
    void orphanRemoval_replaceWithSameUniqueValue_inOneTransaction() {
        Long id = inTx(() -> {
            Basket b = new Basket();
            b.getEggs().add(new Egg("C1", b));
            em.persist(b);
            return b.getId();
        });
        inTx(() -> {
            Basket b = em.find(Basket.class, id);
            b.getEggs().clear();
            em.flush();
            b.getEggs().add(new Egg("C1", b));
        });
        assertThat(rows("egg")).isEqualTo(2);
        assertThat(trashedRows("egg")).isEqualTo(1);
    }

    @Test
    void hardParentWithJpaCascadeRemove_removesChildrenAsJpaDeclares() {
        Long id = inTx(() -> {
            Basket b = new Basket();
            b.getEggs().add(new Egg("K1", b));
            em.persist(b);
            return b.getId();
        });
        inTx(() -> em.remove(em.find(Basket.class, id)));
        assertThat(rows("basket")).isZero();
        assertThat(rows("egg")).isZero();
    }

    @Test
    void findById_keepsRepositoryLockMetadata() {
        Wallet w = wallets.save(new Wallet());
        inTx(() -> {
            Wallet locked = wallets.findById(w.getId()).get();
            assertThat(em.getLockMode(locked)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        });
        wallets.softDelete(wallets.findById(w.getId()).get());
        assertThat(wallets.findById(w.getId())).isEmpty();
        assertThat(wallets.findByIdWithTrashed(w.getId())).isPresent();
    }

    @Test
    void ownerCollectionWithReadOnlyBackReference_isOneRelation_withDeclaredAction() {
        List<RelationPolicy> binderRelations = engine.getRegistry().relations().stream()
                .filter(r -> r.getChildType() == Binder.class).collect(Collectors.toList());
        assertThat(binderRelations).hasSize(1);
        assertThat(binderRelations.get(0).getAction().name()).isEqualTo("NONE");

        Long shelfId = inTx(() -> {
            Shelf s = new Shelf();
            Binder b = new Binder();
            em.persist(b);
            s.getBinders().add(b);
            em.persist(s);
            return s.getId();
        });
        shelves.softDeleteById(shelfId);
        assertThat(trashedRows("binder")).isZero();
    }

    @Test
    void staleDetachedCopyOfTrashedRow_isNoOp_andTransientRemoveIsIgnored() {
        TestEntity t = repo.save(new TestEntity("t"));
        TestEntity stale = repo.findById(t.getId()).get();
        repo.softDelete(t);
        at(T0.plusSeconds(60));
        repo.delete(stale);
        assertThat(repo.findByIdWithTrashed(t.getId()).get().getDeletedAt()).isEqualTo(T0);

        inTx(() -> em.remove(new TestEntity("never-saved")));
        assertThat(rows("test_entity")).isEqualTo(1);
    }
}
