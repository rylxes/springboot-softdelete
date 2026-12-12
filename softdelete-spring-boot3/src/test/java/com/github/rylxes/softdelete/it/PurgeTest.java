package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.event.TrashPurgedEvent;
import com.github.rylxes.softdelete.purge.PurgeResult;
import com.github.rylxes.softdelete.purge.SoftDeletePurgeScheduler;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PurgeTest extends AbstractIT {

    @Autowired SoftDeletePurger purger;
    @Autowired ApplicationContext context;
    @Autowired TestEntityRepository repo;
    @Autowired AlbumRepository albums;
    @Autowired TrackRepository tracks;
    @Autowired WarehouseRepository warehouses;
    @Autowired StockNoteRepository stockNotes;
    @Autowired CustomerRepository customers;
    @Autowired CustomerNoteRepository notes;
    @Autowired AuthorRepository authors;
    @Autowired BookRepository books;

    private void deleteAt(java.time.Instant when, Runnable delete) {
        at(when);
        delete.run();
        at(T0);
    }

    @Test
    void purge_removesOnlyRowsOlderThanRetention() {
        TestEntity old = repo.save(new TestEntity("old"));
        TestEntity recent = repo.save(new TestEntity("recent"));
        deleteAt(T0.minus(Duration.ofDays(400)), () -> repo.softDelete(old));
        deleteAt(T0.minus(Duration.ofDays(10)), () -> repo.softDelete(recent));

        PurgeResult result = purger.purge(TestEntity.class);

        assertThat(result.getPurged()).isEqualTo(1);
        assertThat(repo.findByIdWithTrashed(old.getId())).isEmpty();
        assertThat(repo.findByIdWithTrashed(recent.getId())).isPresent();
        assertThat(recorder.events).hasAtLeastOneElementOfType(TrashPurgedEvent.class);
    }

    @Test
    void repositoryPurge_withExplicitRetention() {
        TestEntity t = repo.save(new TestEntity("t"));
        deleteAt(T0.minus(Duration.ofDays(40)), () -> repo.softDelete(t));

        assertThat(repo.countTrashedOlderThan("6M")).isZero();
        assertThat(repo.countTrashedOlderThan("30d")).isEqualTo(1);
        assertThat(repo.purgeTrashedOlderThan("30d")).isEqualTo(1);
        assertThat(rows("test_entity")).isZero();
    }

    @Test
    void dryRun_deletesNothing() {
        TestEntity t = repo.save(new TestEntity("t"));
        deleteAt(T0.minus(Duration.ofDays(400)), () -> repo.softDelete(t));
        properties.getPurge().setDryRun(true);

        PurgeResult result = purger.purge(TestEntity.class);

        assertThat(result.isDryRun()).isTrue();
        assertThat(result.getPurged()).isEqualTo(1);
        assertThat(rows("test_entity")).isEqualTo(1);
    }

    @Test
    void purge_pagesThroughBatches() {
        properties.getPurge().setBatchSize(2);
        for (int i = 0; i < 5; i++) {
            TestEntity t = repo.save(new TestEntity("t" + i));
            deleteAt(T0.minus(Duration.ofDays(400)), () -> repo.softDelete(t));
        }
        assertThat(purger.purge(TestEntity.class).getPurged()).isEqualTo(5);
        assertThat(rows("test_entity")).isZero();
    }

    @Test
    void purge_fkFailureOnOneRow_continuesWithOthers() {
        Warehouse blocked = warehouses.save(new Warehouse("blocked"));
        Warehouse free = warehouses.save(new Warehouse("free"));
        StockNote note = new StockNote("n");
        note.setWarehouse(blocked);
        stockNotes.save(note);
        deleteAt(T0.minus(Duration.ofDays(400)), () -> {
            warehouses.softDelete(blocked);
            warehouses.softDelete(free);
        });

        PurgeResult result = purger.purge(Warehouse.class);

        assertThat(result.getPurged()).isEqualTo(1);
        assertThat(result.getFailed()).isEqualTo(1);
        assertThat(warehouses.findByIdWithTrashed(blocked.getId())).isPresent();
    }

    @Test
    void childWithLongerRetention_postponesParent() {
        Album album = albums.save(new Album("a"));
        Track track = new Track("t");
        track.setAlbum(album);
        tracks.save(track);
        deleteAt(T0.minus(Duration.ofDays(800)), () -> albums.softDelete(album));

        PurgeResult result = purger.purge(Album.class);

        assertThat(result.getPostponed()).isEqualTo(1);
        assertThat(rows("album")).isEqualTo(1);
        assertThat(rows("track")).isEqualTo(1);
    }

    @Test
    void safe_hardChild_postponesParent_andCascadeRemovesIt() {
        Customer c = customers.save(new Customer("c"));
        CustomerNote n = new CustomerNote("n");
        n.setCustomer(c);
        notes.save(n);
        Author a = authors.save(new Author("a"));
        Book b = new Book("b");
        b.setAuthor(a);
        books.save(b);
        deleteAt(T0.minus(Duration.ofDays(400)), () -> {
            customers.softDelete(c);
            authors.softDelete(a);
        });

        assertThat(purger.purge(Customer.class).getPostponed()).isEqualTo(1);
        assertThat(purger.purge(Author.class).getPurged()).isEqualTo(1);
        assertThat(rows("customer")).isEqualTo(1);
        assertThat(rows("author")).isZero();
        assertThat(rows("book")).isZero();
    }

    @Test
    void neverRetention_isSkipped_andLockSkipsRun() {
        Album album = albums.save(new Album("a"));
        Track track = new Track("t");
        track.setAlbum(album);
        tracks.save(track);
        deleteAt(T0.minus(Duration.ofDays(4000)), () -> tracks.softDelete(track));

        List<PurgeResult> results = purger.purgeAll();
        assertThat(results).extracting(r -> r.getEntityType().getSimpleName()).doesNotContain("Track");
        assertThat(rows("track")).isEqualTo(1);

        purgeLock.available = false;
        assertThat(purger.purgeAll()).isEmpty();
    }

    @Test
    void scheduler_isOffByDefault() {
        assertThat(context.getBeanProvider(SoftDeletePurgeScheduler.class).getIfAvailable()).isNull();
    }
}
