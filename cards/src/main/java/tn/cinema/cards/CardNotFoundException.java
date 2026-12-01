package tn.cinema.cards;

public class CardNotFoundException extends RuntimeException {
    public CardNotFoundException() { super("Card not found"); }
}
