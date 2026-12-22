package dev.stockflow;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "sales")
class Sale {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    Instant placed = Instant.now();
    Instant cancelled;

    @ElementCollection
    @CollectionTable(name = "sale_lines", joinColumns = @JoinColumn(name = "sale_id"))
    @OrderBy("productId ASC")
    List<Line> lines = new ArrayList<>();

    Api.Receipt view() {
        var rows = lines.stream().map(Line::view).toList();
        var sum = rows.stream().map(Api.Row::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Api.Receipt(id, placed, cancelled, rows, sum);
    }
}

@Embeddable
class Line {
    Long productId;
    String sku;
    String name;
    @Column(precision = 12, scale = 2)
    BigDecimal price;
    int quantity;

    protected Line() {}

    Line(Product product, int units) {
        productId = product.id;
        sku = product.sku;
        name = product.name;
        price = product.price;
        quantity = units;
    }

    Api.Row view() {
        return new Api.Row(productId, sku, name, price, quantity, price.multiply(BigDecimal.valueOf(quantity)));
    }
}
