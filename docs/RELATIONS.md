# Related tables

Two tables can have different settings — both soft, one soft and one hard, or one switched off. Each
association gets an action that says what deleting the parent does to its children. Declare it on either
side:

```java
public class Order extends SoftDeletableEntity {
    @ManyToOne
    @OnSoftDelete(RelationAction.RESTRICT)
    private Customer customer;
}
```

or in properties: `softdelete.relations.actions.Order.customer=RESTRICT`.

| Action | Parent soft-deleted | Parent permanently deleted (force delete, purge, switched-off table) |
|---|---|---|
| `SAFE` *(default)* | Soft children are soft-deleted with it (same `deleted_at`); hard children stay | Deleted soft children go too; active children block force delete and purge (the purge waits); a plain `delete` of a hard parent leaves active children to the database |
| `CASCADE` | Soft children soft-deleted; hard children stay | Children (active and deleted) permanently deleted first. Purge still waits for soft children that are active or not yet due |
| `RESTRICT` | Refused while active children exist | Refused while active children exist; deleted soft children go with it |
| `DETACH` | Active children's foreign key set to null (restore does not re-attach) | All children's foreign key set to null |
| `NONE` | Nothing | Nothing (the database's foreign keys decide) |

**SAFE never permanently deletes an active row.** Nothing is lost without a declaration, and no purge fails
on a foreign key the library knows about.

JPA's own `cascade = REMOVE` / `ALL` counts as a declaration: when a parent is deleted **permanently**
(a plain entity, or a switched-off table), Hibernate removes its cascaded children permanently too, as JPA
specifies. When the parent is soft-deleted, the cascade soft-deletes them.

## Restore

Restoring a parent restores the children that were deleted **with it** (same `deleted_at`). Children
deleted earlier on their own stay deleted.

## Orphan report

`SoftDeleteOrphanScanner.scan()` and `/actuator/softdelete` list, per relation, active children whose parent
is deleted and children whose parent row no longer exists. At startup, each soft ↔ hard relation is logged
once with its effective action.

## Covered

- `@ManyToOne` / owning `@OneToOne` on the child, matched with the parent's `@OneToMany(mappedBy)`
- Unidirectional `@OneToMany` + `@JoinColumn`
- Self-references and cycles

Collections through a join table (`@ManyToMany`, or `@OneToMany` + `@JoinTable`) hide deleted rows, but
their join rows are not touched and no action applies to them.
