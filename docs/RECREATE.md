# Re-creating a record after deleting it

A soft-deleted row still holds its unique values, so inserting the same email, terminal serial or account
number again normally fails with a duplicate-key error. Mark the fields with `@SoftDeleteUnique` and pick a
strategy.

## FREE_UNIQUE (default)

On soft delete, each `@SoftDeleteUnique` **String** field gets a suffix: `ada@x.com` becomes
`ada@x.com~del~lq3k9x2a` (separator + deletion time in base 36). The original value is free, so the new row
is an ordinary insert. Restore removes the suffix.

- If value + suffix would not fit the column (`@Column(length)`), the delete is refused with
  `SoftDeleteTombstoneOverflowException` and nothing changes. Widen the column or use REVIVE.
- Restore is refused with `SoftDeleteRestoreConflictException` while an active row holds the value.
- A non-String `@SoftDeleteUnique` field fails startup under FREE_UNIQUE (use REVIVE).
- Delete and re-create in one transaction work: the delete is flushed at once. The same value deleted twice
  within a millisecond still gets distinct suffixes.
- Replacing a child through `orphanRemoval` with one that has the same unique value: with IDENTITY ids,
  Hibernate inserts the new child before it processes the orphan, so call `flush()` after removing the old
  child and before adding the new one.
- Rows deleted before tombstones existed (1.x, or before the annotation was added) keep their values.
  `SoftDeleteMaintenance.tombstoneExistingTrash(Post.class, dryRun)` frees them on demand.

## REVIVE

`save()` of a **new** entity whose `@SoftDeleteUnique` values all match a deleted row brings that row back:
the new entity's non-null values are copied onto it (id, `@Version` and the soft-delete fields excepted),
`deleted_at` is cleared, the id is kept, and `EntityRevivedEvent` is published. Use the returned entity.

Suits composite keys and short or non-string columns, e.g. a limit unique on `(terminal_id, currency_code)`
with a 3-character currency column. Children of the revived row are not restored.

```java
@Entity
@SoftDeleteRecreate(RecreateStrategy.REVIVE)
public class TerminalCurrencyLimit extends SoftDeletableEntity {
    @SoftDeleteUnique @ManyToOne private Terminal terminal;
    @SoftDeleteUnique @Column(length = 3) private String currencyCode;
}
```

REVIVE also finds rows that were tombstoned under FREE_UNIQUE earlier.
