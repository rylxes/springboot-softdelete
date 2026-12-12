package com.github.rylxes.softdelete;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

/**
 * {@link SoftDeletableEntity} that also records who deleted the row, in {@code deleted_by}.
 * The value comes from the {@link SoftDeleteActorProvider} bean and is cleared on restore.
 */
@MappedSuperclass
public abstract class SoftDeletableAuditedEntity extends SoftDeletableEntity implements SoftDeleteAuditable {

    @Column(name = "deleted_by")
    private String deletedBy;

    @Override
    public String getDeletedBy() {
        return deletedBy;
    }

    @Override
    public void setDeletedBy(String deletedBy) {
        this.deletedBy = deletedBy;
    }
}
