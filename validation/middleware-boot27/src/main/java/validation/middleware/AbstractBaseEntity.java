package validation.middleware;

import com.github.rylxes.softdelete.SoftDeletableAuditedEntity;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import javax.persistence.Column;
import javax.persistence.EntityListeners;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.MappedSuperclass;
import javax.persistence.Version;
import java.time.LocalDateTime;

/** middleware-domain AbstractBaseEntity; only change: extends SoftDeletableAuditedEntity. */
@MappedSuperclass
@EntityListeners({AuditingEntityListener.class})
public class AbstractBaseEntity extends SoftDeletableAuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    protected Long id;

    @Version
    private long version = 0;

    @CreatedDate
    @Column(name = "created_date")
    private LocalDateTime createdDate;

    @CreatedBy
    @Column(name = "created_by")
    private String createdBy = "SYSTEM";

    @LastModifiedDate
    @Column(name = "last_modified_date")
    private LocalDateTime lastModifiedDate;

    @LastModifiedBy
    @Column(name = "last_modified_by")
    private String lastModifiedBy = "SYSTEM";

    public Long getId() { return id; }
    public long getVersion() { return version; }
    public LocalDateTime getCreatedDate() { return createdDate; }
    public String getCreatedBy() { return createdBy; }
    public LocalDateTime getLastModifiedDate() { return lastModifiedDate; }
    public String getLastModifiedBy() { return lastModifiedBy; }
}
