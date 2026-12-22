package dev.stockflow;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.Locale;

@Entity
@Table(name = "products")
class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String sku;
    String name;
    @Column(precision = 12, scale = 2)
    BigDecimal price;
    long stock;
    int threshold;

    protected Product() {}

    Product(Api.NewProduct input) {
        sku = input.sku().toUpperCase(Locale.ROOT);
        name = input.name().strip();
        price = input.price().setScale(2);
        stock = input.stock();
        threshold = input.threshold();
    }

    void allocate(int units) {
        if (stock < units) throw new Conflict(sku + " has only " + stock + " units available.");
        stock -= units;
    }

    Api.Item view() {
        return new Api.Item(id, sku, name, price, stock, threshold, stock <= threshold);
    }
}
