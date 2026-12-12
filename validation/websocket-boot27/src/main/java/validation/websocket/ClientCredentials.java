package validation.websocket;

import com.github.rylxes.softdelete.SoftDeletableEntity;
import com.github.rylxes.softdelete.SoftDeleteUnique;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

/** websocket-service ClientCredentials (own id, no base class); client_id made unique. */
@Entity
@Table(name = "client_credentials")
public class ClientCredentials extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @SoftDeleteUnique
    @Column(name = "client_id", unique = true)
    private String clientId;
    @Column(name = "active")
    private Boolean active;

    public ClientCredentials() { }
    public ClientCredentials(String clientId) { this.clientId = clientId; this.active = true; }
    public Long getId() { return id; }
    public String getClientId() { return clientId; }
}
