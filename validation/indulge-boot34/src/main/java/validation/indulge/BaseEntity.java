package validation.indulge;

import com.github.rylxes.softdelete.SoftDeletableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.sql.Timestamp;

/** indulge-account-service BaseEntity; only change: extends SoftDeletableEntity. */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public class BaseEntity extends SoftDeletableEntity {

    @Id
    @Column(name = "id", nullable = false)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreatedDate
    @Column(name = "created_date")
    private Timestamp createdDate;

    @LastModifiedDate
    @Column(name = "last_modified_date")
    private Timestamp lastModifiedDate;

    @Version
    private Integer version;

    public Long getId() { return id; }
    public Integer getVersion() { return version; }
}
