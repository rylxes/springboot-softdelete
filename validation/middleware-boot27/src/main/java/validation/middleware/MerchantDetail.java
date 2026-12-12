package validation.middleware;

import com.github.rylxes.softdelete.SoftDeleteUnique;

import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.Table;
import java.util.HashSet;
import java.util.Set;

/** middleware-domain MerchantDetail, trimmed to the columns and relations under test. */
@Entity
@Table(name = "merchant_detail")
public class MerchantDetail extends AbstractBaseEntity {

    @SoftDeleteUnique
    @Column(name = "merchant_id", nullable = false, unique = true)
    private String merchantId;

    @Column(name = "business_name")
    private String businessName;

    @OneToMany(cascade = CascadeType.ALL, mappedBy = "mMerchantDetail")
    private Set<MerchantTerminal> merchantTerminals = new HashSet<>();

    @ManyToOne()
    @JoinColumn(name = "pwbt_source_id")
    private PwbtSource pwbtSource;

    public MerchantDetail() { }
    public MerchantDetail(String merchantId, String businessName) { this.merchantId = merchantId; this.businessName = businessName; }
    public String getMerchantId() { return merchantId; }
    public String getBusinessName() { return businessName; }
    public Set<MerchantTerminal> getMerchantTerminals() { return merchantTerminals; }
    public PwbtSource getPwbtSource() { return pwbtSource; }
    public void setPwbtSource(PwbtSource pwbtSource) { this.pwbtSource = pwbtSource; }
}
