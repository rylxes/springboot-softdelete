package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteRestrictedException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Related tables with different settings never leave orphans silently. */
class RelationTest extends AbstractIT {

    @Autowired CustomerRepository customers;
    @Autowired PurchaseOrderRepository orders;
    @Autowired CustomerNoteRepository notes;
    @Autowired ShopRepository shops;
    @Autowired ItemRepository items;
    @Autowired CategoryRepository categories;
    @Autowired ProductRepository products;
    @Autowired TeamRepository teams;
    @Autowired PlayerRepository players;
    @Autowired FolderRepository folders;
    @Autowired AuthorRepository authors;
    @Autowired BookRepository books;

    private PurchaseOrder order(Customer c, String ref) {
        PurchaseOrder o = new PurchaseOrder(ref);
        o.setCustomer(c);
        return orders.save(o);
    }

    // ── SAFE (default) ─────────────────────────────────────

    @Test
    void safe_softDelete_cascadesToSoftChildren_withSameTimestamp() {
        Customer c = customers.save(new Customer("c"));
        PurchaseOrder o1 = order(c, "o1");
        PurchaseOrder o2 = order(c, "o2");
        customers.softDelete(c);

        assertThat(orders.findByIdWithTrashed(o1.getId()).get().getDeletedAt()).isEqualTo(T0);
        assertThat(orders.findByIdWithTrashed(o2.getId()).get().getDeletedAt()).isEqualTo(T0);
        assertThat(customers.findByIdWithTrashed(c.getId()).get().getDeletedAt()).isEqualTo(T0);
    }

    @Test
    void safe_softDelete_leavesHardChildren() {
        Customer c = customers.save(new Customer("c"));
        CustomerNote n = new CustomerNote("note");
        n.setCustomer(c);
        notes.save(n);
        customers.softDelete(c);

        assertThat(notes.findAll()).hasSize(1);
    }

    @Test
    void restoreParent_restoresChildrenDeletedWithIt_leavesEarlierDeletedChildTrashed() {
        Customer c = customers.save(new Customer("c"));
        PurchaseOrder early = order(c, "early");
        PurchaseOrder later = order(c, "later");
        orders.softDelete(early);
        at(T0.plusSeconds(60));
        customers.softDelete(c);

        customers.restoreById(c.getId());

        assertThat(orders.findById(later.getId())).isPresent();
        assertThat(orders.findById(early.getId())).isEmpty();
    }

    @Test
    void safe_forceDelete_withActiveSoftChild_isRefused() {
        Customer c = customers.save(new Customer("c"));
        order(c, "o");
        assertThatThrownBy(() -> customers.forceDelete(c)).isInstanceOf(SoftDeleteRestrictedException.class);
        assertThat(rows("customer")).isEqualTo(1);
    }

    @Test
    void safe_forceDelete_removesTrashedSoftChildren() {
        Customer c = customers.save(new Customer("c"));
        PurchaseOrder o = order(c, "o");
        orders.softDelete(o);
        customers.forceDelete(customers.findById(c.getId()).get());

        assertThat(rows("customer")).isZero();
        assertThat(rows("purchase_order")).isZero();
    }

    @Test
    void safe_hardParentDelete_removesTrashedSoftChildren() {
        Shop shop = shops.save(new Shop("s"));
        Item item = new Item("i");
        item.setShop(shop);
        items.softDelete(items.save(item));

        shops.delete(shop);

        assertThat(rows("shop")).isZero();
        assertThat(rows("item")).isZero();
    }

    @Test
    void safe_hardParentDelete_withActiveSoftChild_isLeftToTheDatabase() {
        Shop shop = shops.save(new Shop("s"));
        Item item = new Item("i");
        item.setShop(shop);
        items.save(item);

        assertThatThrownBy(() -> shops.delete(shop)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(rows("item")).isEqualTo(1);
    }

    // ── Declared actions ───────────────────────────────────

    @Test
    void restrict_refusesWhileActiveChildrenExist() {
        Category cat = categories.save(new Category("cat"));
        Product p = new Product("p");
        p.setCategory(cat);
        products.save(p);

        assertThatThrownBy(() -> categories.softDelete(cat)).isInstanceOf(SoftDeleteRestrictedException.class);
        assertThat(categories.findById(cat.getId())).isPresent();

        products.softDelete(products.findAll().get(0));
        categories.softDelete(categories.findById(cat.getId()).get());
        assertThat(categories.findById(cat.getId())).isEmpty();
    }

    @Test
    void detach_nullsTheForeignKey() {
        Team team = teams.save(new Team("t"));
        Player p = new Player("p");
        p.setTeam(team);
        players.save(p);
        teams.softDelete(team);

        assertThat(players.findById(p.getId()).get().getTeam()).isNull();
        assertThat(players.findById(p.getId())).isPresent();
    }

    @Test
    void cascade_selfReference_terminates() {
        Folder root = folders.save(new Folder("root"));
        Folder child = new Folder("child");
        child.setParent(root);
        child = folders.save(child);
        Folder grandchild = new Folder("grandchild");
        grandchild.setParent(child);
        folders.save(grandchild);

        folders.softDelete(root);

        assertThat(folders.count()).isZero();
        assertThat(folders.countTrashed()).isEqualTo(3);
        folders.restoreById(root.getId());
        assertThat(folders.count()).isEqualTo(3);
    }

    @Test
    void cascade_forceDelete_removesHardChildren() {
        Author a = authors.save(new Author("a"));
        Book b = new Book("b");
        b.setAuthor(a);
        books.save(b);
        authors.softDelete(a);
        assertThat(books.count()).isEqualTo(1);

        authors.forceDeleteById(a.getId());
        assertThat(rows("book")).isZero();
        assertThat(rows("author")).isZero();
    }
}
