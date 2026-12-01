package tn.cinema.cards;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "cards")
public class Card {
    @Id
    private String id;
    private BigDecimal balance;

    protected Card() {}

    public Card(String id, BigDecimal balance) {
        this.id = id;
        this.balance = balance;
    }

    public String getId() { return id; }
    public BigDecimal getBalance() { return balance; }

    public void debit(BigDecimal amount) {
        balance = balance.subtract(amount);
    }
}
