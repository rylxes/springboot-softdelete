package validation.websocket;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;
import java.math.BigDecimal;

/** websocket-service PayWithSendTransactions (trimmed). Retention 30d in application.yml. */
@Entity
@Table(name = "pay_with_send_txns")
public class PayWithSendTransactions extends AbstractBaseEntity {

    @Column(name = "txn_id")
    private String txnId;
    @Column(name = "f4b_mid", nullable = false)
    private String f4bMid;
    @Column(name = "merchant_id", nullable = false)
    private String merchantId;
    @Column(name = "terminal_id", nullable = false)
    private String terminalId;
    private BigDecimal amount;
    private String status;

    public PayWithSendTransactions() { }
    public PayWithSendTransactions(String txnId, String terminalId, BigDecimal amount) {
        this.txnId = txnId;
        this.f4bMid = "F4B-1";
        this.merchantId = "M1";
        this.terminalId = terminalId;
        this.amount = amount;
        this.status = "SUCCESS";
    }
    public String getTxnId() { return txnId; }
}
