package dev.stockflow;

import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo & !postgres")
class Demo implements CommandLineRunner {
    private final Inventory inventory;
    Demo(Inventory inventory) { this.inventory = inventory; }

    @Override @Transactional
    public void run(String... args) {
        if (!inventory.products().isEmpty()) return;
        seed("DSK-101", "Ash desk tray", "850", 32, 8);
        seed("LGT-024", "Arc reading lamp", "2499", 4, 5);
        seed("PPR-207", "Grid notebook", "179.50", 84, 20);
        seed("ORG-012", "Cable clips · set of 6", "299", 0, 10);
        seed("DSK-103", "Felt desk mat", "1290", 15, 5);
        seed("PEN-006", "Fine liner · black", "95", 6, 10);
    }

    private void seed(String sku, String name, String price, int stock, int threshold) {
        inventory.create(new Api.NewProduct(sku, name, new BigDecimal(price), stock, threshold));
    }
}
