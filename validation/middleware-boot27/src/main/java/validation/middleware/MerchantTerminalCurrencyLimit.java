package validation.middleware;

import com.github.rylxes.softdelete.RecreateStrategy;
import com.github.rylxes.softdelete.SoftDeleteRecreate;
import com.github.rylxes.softdelete.SoftDeleteUnique;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import java.math.BigDecimal;

/**
 * middleware-domain MerchantTerminalCurrencyLimit. Composite unique (terminal, currency) with a 3-char
 * currency column: a tombstone cannot fit, so this entity uses REVIVE.
 */
@Entity
@Table(name = "merchant_terminal_currency_limits",
        uniqueConstraints = @UniqueConstraint(columnNames = {"merchant_terminal_id", "currency_code"}))
@SoftDeleteRecreate(RecreateStrategy.REVIVE)
public class MerchantTerminalCurrencyLimit extends AbstractBaseEntity {

    @SoftDeleteUnique
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "merchant_terminal_id", nullable = false)
    private MerchantTerminal merchantTerminal;

    @SoftDeleteUnique
    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(name = "transaction_amount_limit")
    private BigDecimal transactionAmountLimit;

    @Column(name = "daily_cumulative_limit")
    private BigDecimal dailyCumulativeLimit;

    public MerchantTerminalCurrencyLimit() { }
    public MerchantTerminalCurrencyLimit(MerchantTerminal terminal, String currencyCode, BigDecimal txnLimit, BigDecimal dailyLimit) {
        this.merchantTerminal = terminal;
        this.currencyCode = currencyCode;
        this.transactionAmountLimit = txnLimit;
        this.dailyCumulativeLimit = dailyLimit;
    }
    public String getCurrencyCode() { return currencyCode; }
    public BigDecimal getTransactionAmountLimit() { return transactionAmountLimit; }
    public BigDecimal getDailyCumulativeLimit() { return dailyCumulativeLimit; }
}
