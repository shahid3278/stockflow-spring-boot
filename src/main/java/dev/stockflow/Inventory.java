package dev.stockflow;

import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class Inventory {
    private final Products products;
    private final Sales sales;

    Inventory(Products products, Sales sales) {
        this.products = products;
        this.sales = sales;
    }

    @Transactional(readOnly = true)
    public List<Api.Item> products() {
        return products.findAll(Sort.by("name", "sku")).stream().map(Product::view).toList();
    }

    public Api.Item create(Api.NewProduct input) {
        return products.saveAndFlush(new Product(input)).view();
    }

    private Product locked(long id) {
        return products.lock(id).orElseThrow(() -> new Missing("Product", id));
    }

    public Api.Item restock(long id, int units) {
        Product product = locked(id);
        product.stock = Math.addExact(product.stock, units);
        return product.view();
    }

    public Api.Receipt place(Api.Order input) {
        // All writers acquire product locks in ascending ID order, regardless of cart order.
        var quantities = new TreeMap<Long, Integer>();
        for (var row : input.lines()) {
            if (quantities.putIfAbsent(row.productId(), row.quantity()) != null)
                throw new Conflict("Combine duplicate products into one order line.");
        }
        Sale sale = new Sale();
        quantities.forEach((id, units) -> {
            Product product = locked(id);
            product.allocate(units);
            sale.lines.add(new Line(product, units));
        });
        return sales.save(sale).view();
    }

    @Transactional(readOnly = true)
    public List<Api.Receipt> orders() {
        return sales.findAllByOrderByIdDesc().stream().map(Sale::view).toList();
    }

    @Transactional(readOnly = true)
    public Api.Receipt detail(long id) {
        return sales.findById(id).orElseThrow(() -> new Missing("Order", id)).view();
    }

    public Api.Receipt cancel(long id) {
        // Serialize retries on the order before touching any product.
        Sale sale = sales.lock(id).orElseThrow(() -> new Missing("Order", id));
        if (sale.cancelled == null) {
            sale.lines.stream().sorted(Comparator.comparingLong(line -> line.productId))
                .forEach(line -> restock(line.productId, line.quantity));
            sale.cancelled = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        }
        return sale.view();
    }
}
