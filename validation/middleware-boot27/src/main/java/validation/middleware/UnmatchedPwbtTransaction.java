package validation.middleware;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

/** middleware-domain UnmatchedPwbtTransaction; retention 90d set in application.yml. */
@Entity
@Table(name = "unmatched_pwbt_transaction")
public class UnmatchedPwbtTransaction extends AbstractBaseEntity {

    @Column(name = "flw_ref")
    private String flwRef;

    @Column(name = "terminal_id")
    private String terminalId;

    @Column(name = "raw_payload", nullable = false, columnDefinition = "longtext")
    private String rawPayload;

    public UnmatchedPwbtTransaction() { }
    public UnmatchedPwbtTransaction(String flwRef, String terminalId) { this.flwRef = flwRef; this.terminalId = terminalId; this.rawPayload = "{}"; }
    public String getFlwRef() { return flwRef; }
}
