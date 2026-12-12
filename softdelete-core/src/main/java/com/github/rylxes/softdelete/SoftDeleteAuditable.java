package com.github.rylxes.softdelete;

/**
 * Implemented by entities that record who soft-deleted them ({@code SoftDeletableAuditedEntity}).
 * The value comes from the {@link SoftDeleteActorProvider} bean and is cleared on restore.
 */
public interface SoftDeleteAuditable {

    String getDeletedBy();

    void setDeletedBy(String deletedBy);
}
