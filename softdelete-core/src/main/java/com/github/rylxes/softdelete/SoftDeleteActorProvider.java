package com.github.rylxes.softdelete;

/**
 * Supplies the value written to {@code deleted_by}. Define a bean to replace the default, which
 * uses Spring Data's {@code AuditorAware} if present, then Spring Security's principal name.
 */
public interface SoftDeleteActorProvider {

    /** The current actor, or {@code null} if unknown. */
    String currentActor();
}
