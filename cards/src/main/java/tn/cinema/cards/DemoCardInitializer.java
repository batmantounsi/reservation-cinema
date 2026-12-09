package tn.cinema.cards;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;

@Component
@Profile("demo")
public class DemoCardInitializer implements CommandLineRunner {
    private final CardRepository repository;

    public DemoCardInitializer(CardRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (!repository.existsById("card-demo")) {
            repository.save(new Card("card-demo", new BigDecimal("100.00")));
        }
        if (!repository.existsById("card-low")) {
            repository.save(new Card("card-low", new BigDecimal("5.00")));
        }
    }
}
