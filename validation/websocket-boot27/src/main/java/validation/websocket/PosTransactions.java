package validation.websocket;

import com.github.rylxes.softdelete.SoftDeleteUnique;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;
import java.math.BigDecimal;

/** pwbt-websocket-notification PosTransactions (trimmed); unique_id made unique to exercise recreate. */
@Entity
@Table(name = "pos_transactions")
public class PosTransactions extends AbstractBaseEntity {

    @Column(name = "amount")
    private BigDecimal amount;
    @Column(name = "stan")
    private String stan;
    @Column(name = "terminal_id")
    private String terminalId;
    @SoftDeleteUnique
    @Column(name = "unique_id", unique = true)
    private String uniqueId;

    public PosTransactions() { }
    public PosTransactions(String uniqueId, String terminalId) { this.uniqueId = uniqueId; this.terminalId = terminalId; this.stan = "000001"; this.amount = BigDecimal.TEN; }
    public String getUniqueId() { return uniqueId; }
}
