package tn.cinema.seats;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@Profile("demo")
public class DemoSeatInitializer implements CommandLineRunner {
    public static final String SCREENING_ID = "demo-screening";
    private static final int ROW_COUNT = 10;
    private static final int SEATS_PER_ROW = 10;
    private final SeatRepository repository;

    public DemoSeatInitializer(SeatRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        Set<String> existingLabels = new HashSet<>();
        repository.findByScreeningIdOrderByLabel(SCREENING_ID)
                .forEach(seat -> existingLabels.add(seat.getLabel()));
        List<Seat> missingSeats = new ArrayList<>();
        for (int row = 0; row < ROW_COUNT; row++) {
            char rowLabel = (char) ('A' + row);
            for (int number = 1; number <= SEATS_PER_ROW; number++) {
                String label = rowLabel + Integer.toString(number);
                if (!existingLabels.contains(label)) {
                    missingSeats.add(new Seat(SCREENING_ID, label));
                }
            }
        }
        if (!missingSeats.isEmpty()) {
            repository.saveAll(missingSeats);
        }
    }
}
