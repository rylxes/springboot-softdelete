package validation.coralpay;

import com.github.rylxes.softdelete.SoftDeletableEntity;
import com.github.rylxes.softdelete.SoftDeleteUnique;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

/**
 * coralpay-proxy HostConfiguration. The real table has a boolean 'deleted' column filtered by hand
 * (findByTerminalIdAndDeleted); here deleted_at replaces it.
 */
@Entity
@Table(name = "host_configuration")
public class HostConfiguration extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;
    @SoftDeleteUnique
    @Column(name = "terminal_id", unique = true, length = 40)
    private String terminalId;
    @Column(name = "ip_address")
    private String ipAddress;
    @Column(name = "config_port")
    private String port;
    @Column(name = "is_ssl")
    private boolean isSsl;
    @Column(name = "timeout")
    private int timeout;

    public HostConfiguration() { }
    public HostConfiguration(String terminalId, String ipAddress, String port) {
        this.terminalId = terminalId;
        this.ipAddress = ipAddress;
        this.port = port;
        this.timeout = 30;
    }
    public Long getId() { return id; }
    public String getTerminalId() { return terminalId; }
    public String getIpAddress() { return ipAddress; }
}
