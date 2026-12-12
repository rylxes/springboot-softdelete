package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRestoreConflictException;
import com.github.rylxes.softdelete.SoftDeleteTombstoneOverflowException;
import com.github.rylxes.softdelete.event.EntityRevivedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Creating a record again after it was deleted. */
class RecreateTest extends AbstractIT {

    @Autowired AccountRepository accounts;
    @Autowired MemberRepository members;
    @Autowired ShortCodeRepository codes;

    // ── FREE_UNIQUE (default) ──────────────────────────────

    @Test
    void freeUnique_sameEmailCanBeCreatedAgain() {
        Account old = accounts.save(new Account("ada@x.com"));
        accounts.delete(old);
        Account again = accounts.save(new Account("ada@x.com"));

        assertThat(again.getId()).isNotEqualTo(old.getId());
        assertThat(accounts.findByEmail("ada@x.com")).get().extracting(Account::getId).isEqualTo(again.getId());
        String tombstoned = accounts.findByIdWithTrashed(old.getId()).get().getEmail();
        assertThat(tombstoned).startsWith("ada@x.com~del~");
    }

    @Test
    void freeUnique_deleteAndRecreateInOneTransaction() {
        Account old = accounts.save(new Account("bob@x.com"));
        inTx(() -> {
            accounts.delete(accounts.findById(old.getId()).get());
            accounts.save(new Account("bob@x.com"));
        });
        assertThat(rows("account")).isEqualTo(2);
    }

    @Test
    void freeUnique_entityManagerRemoveThenPersistInOneTransaction() {
        Account old = accounts.save(new Account("cy@x.com"));
        inTx(() -> {
            em.remove(em.find(Account.class, old.getId()));
            em.persist(new Account("cy@x.com"));
        });
        assertThat(rows("account")).isEqualTo(2);
    }

    @Test
    void restore_removesTombstone() {
        Account a = accounts.save(new Account("dee@x.com"));
        accounts.delete(a);
        accounts.restoreById(a.getId());

        Account restored = accounts.findById(a.getId()).get();
        assertThat(restored.getEmail()).isEqualTo("dee@x.com");
        assertThat(restored.getDeletedAt()).isNull();
    }

    @Test
    void restore_conflictWithActiveRow_throws_andRowStaysTrashed() {
        Account old = accounts.save(new Account("eve@x.com"));
        accounts.delete(old);
        accounts.save(new Account("eve@x.com"));

        assertThatThrownBy(() -> accounts.restoreById(old.getId()))
                .isInstanceOf(SoftDeleteRestoreConflictException.class)
                .hasMessageContaining("eve@x.com");
        assertThat(accounts.findByIdWithTrashed(old.getId()).get().isDeleted()).isTrue();
    }

    @Test
    void tombstoneOverflow_throws_andLeavesRowActive() {
        ShortCode code = codes.save(new ShortCode("ABCDEFGHIJ"));

        assertThatThrownBy(() -> codes.delete(code))
                .isInstanceOf(SoftDeleteTombstoneOverflowException.class)
                .hasMessageContaining("12");
        assertThat(codes.findById(code.getId())).isPresent();
        assertThat(trashedRows("short_code")).isZero();
    }

    @Test
    void deletedBy_isRecorded_andClearedOnRestore() {
        Account a = accounts.save(new Account("fay@x.com"));
        accounts.softDelete(a);
        assertThat(accounts.findByIdWithTrashed(a.getId()).get().getDeletedBy()).isEqualTo("tester");

        accounts.restore(accounts.findByIdWithTrashed(a.getId()).get());
        assertThat(accounts.findById(a.getId()).get().getDeletedBy()).isNull();
    }

    // ── REVIVE ─────────────────────────────────────────────

    @Test
    void revive_bringsBackTrashedRow_withNewValues() {
        Member m = new Member("gus@x.com");
        m.setName("Old");
        m.setNickname("g");
        Member old = members.save(m);
        members.delete(old);

        Member fresh = new Member("gus@x.com");
        fresh.setName("New");
        Member saved = members.save(fresh);

        assertThat(saved.getId()).isEqualTo(old.getId());
        assertThat(saved.getDeletedAt()).isNull();
        Member reloaded = members.findById(old.getId()).get();
        assertThat(reloaded.getName()).isEqualTo("New");
        assertThat(reloaded.getNickname()).isEqualTo("g");
        assertThat(rows("member")).isEqualTo(1);
        assertThat(recorder.events).hasAtLeastOneElementOfType(EntityRevivedEvent.class);
    }

    @Test
    void revive_withoutTrashedMatch_insertsNormally() {
        members.save(new Member("hal@x.com"));
        members.save(new Member("ivy@x.com"));
        assertThat(rows("member")).isEqualTo(2);
    }
}
