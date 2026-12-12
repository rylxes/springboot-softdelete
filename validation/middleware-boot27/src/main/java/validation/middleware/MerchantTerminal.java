package validation.middleware;

import com.github.rylxes.softdelete.SoftDeleteUnique;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.Table;
import java.util.HashSet;
import java.util.Set;

/** middleware-domain MerchantTerminal (field name mMerchantDetail kept as in the real model). */
@Entity
@Table(name = "merchant_terminals")
public class MerchantTerminal extends AbstractBaseEntity {

    @ManyToOne()
    @JoinColumn(name = "merchant_detail_id")
    private MerchantDetail mMerchantDetail;

    @Column(name = "nibbs_terminal_id", nullable = false)
    private String nibbsTerminalId;

    @SoftDeleteUnique
    @Column(name = "terminal_serial_number", nullable = false, unique = true)
    private String terminalSerialNumber;

    @Column(name = "status")
    private String status;

    @OneToMany(cascade = CascadeType.ALL, mappedBy = "merchantTerminal", fetch = FetchType.LAZY)
    private Set<MerchantTerminalCurrencyLimit> terminalCurrencyLimits = new HashSet<>();

    public MerchantTerminal() { }
    public MerchantTerminal(MerchantDetail merchant, String nibbsTerminalId, String serial) {
        this.mMerchantDetail = merchant;
        this.nibbsTerminalId = nibbsTerminalId;
        this.terminalSerialNumber = serial;
        this.status = "ACTIVE";
    }
    public MerchantDetail getmMerchantDetail() { return mMerchantDetail; }
    public String getNibbsTerminalId() { return nibbsTerminalId; }
    public String getTerminalSerialNumber() { return terminalSerialNumber; }
    public Set<MerchantTerminalCurrencyLimit> getTerminalCurrencyLimits() { return terminalCurrencyLimits; }
}
