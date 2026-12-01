package tn.cinema.cards;

public class InsufficientBalanceException extends RuntimeException {
    public InsufficientBalanceException() { super("Insufficient balance"); }
}
