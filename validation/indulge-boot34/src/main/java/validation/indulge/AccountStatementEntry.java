package validation.indulge;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Harness-only child of a virtual account (not in indulge). */
@Entity
@Table(name = "account_statement_entries")
public class AccountStatementEntry extends BaseEntity {

    @ManyToOne
    @JoinColumn(name = "virtual_account_id", nullable = false)
    private VirtualAccountEntity virtualAccount;
    @Column(name = "amount")
    private BigDecimal amount;

    public AccountStatementEntry() { }
    public AccountStatementEntry(VirtualAccountEntity account, BigDecimal amount) { this.virtualAccount = account; this.amount = amount; }
}
