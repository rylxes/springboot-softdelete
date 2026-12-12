package validation.indulge;

import com.github.rylxes.softdelete.SoftDeleteUnique;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** indulge-account-service VirtualAccountEntity (trimmed). */
@Entity
@Table(name = "virtual_accounts")
public class VirtualAccountEntity extends BaseEntity {

    @Column(name = "client_id", nullable = false)
    private String clientId;
    @Column(name = "prefix", nullable = false)
    private String prefix;
    @Column(name = "account_name", nullable = false)
    private String accountName;
    @Column(name = "kyc_level", nullable = false)
    private Integer kycLevel;
    @Column(name = "amount")
    private BigDecimal amount;
    @SoftDeleteUnique
    @Column(name = "account_number", unique = true, nullable = false)
    private String accountNumber;

    /** Harness-only child to exercise relations on Boot 3 / MySQL. */
    @OneToMany(mappedBy = "virtualAccount")
    private List<AccountStatementEntry> entries = new ArrayList<>();

    public VirtualAccountEntity() { }
    public VirtualAccountEntity(String accountNumber, String accountName) {
        this.clientId = "client-1";
        this.prefix = "IND";
        this.accountName = accountName;
        this.kycLevel = 1;
        this.accountNumber = accountNumber;
    }
    public String getAccountNumber() { return accountNumber; }
    public String getAccountName() { return accountName; }
    public List<AccountStatementEntry> getEntries() { return entries; }
}
