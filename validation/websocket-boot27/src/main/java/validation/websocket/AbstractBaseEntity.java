package validation.websocket;

import com.github.rylxes.softdelete.SoftDeletableEntity;

import javax.persistence.Column;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.MappedSuperclass;
import javax.persistence.Version;

/** websocket-service AbstractBaseEntity (id + version); only change: extends SoftDeletableEntity. */
@MappedSuperclass
public class AbstractBaseEntity extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    protected Long id;

    @Version
    private long version = 0;

    public Long getId() { return id; }
}
