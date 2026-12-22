package dev.stockflow;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("/api")
class Api {
    record NewProduct(
        @NotBlank @Pattern(regexp="[a-zA-Z0-9][a-zA-Z0-9_-]{0,31}") String sku,
        @NotBlank @Size(max=100) String name,
        @NotNull @Positive @Digits(integer=10, fraction=2) BigDecimal price,
        @NotNull @Min(0) @Max(1000000) Integer stock,
        @NotNull @Min(0) @Max(1000000) Integer threshold) {}
    record Restock(@NotNull @Min(1) @Max(1000000) Integer quantity) {}
    record RequestLine(@NotNull @Positive Long productId,
                       @NotNull @Min(1) @Max(1000000) Integer quantity) {}
    record Order(@NotEmpty @Size(max=50) List<@NotNull @Valid RequestLine> lines) {}
    record Item(long id, String sku, String name, BigDecimal price, long stock, int threshold, boolean low) {}
    record Row(long productId, String sku, String name, BigDecimal price, int quantity, BigDecimal amount) {}
    record Receipt(long id, Instant placed, Instant cancelled, List<Row> lines, BigDecimal total) {}

    private final Inventory inventory;
    Api(Inventory inventory) { this.inventory = inventory; }

    @GetMapping("/products")
    List<Item> products() { return inventory.products(); }

    @PostMapping("/products") @ResponseStatus(CREATED)
    Item create(@Valid @RequestBody NewProduct product) { return inventory.create(product); }

    @PostMapping("/products/{id}/restock")
    Item restock(@PathVariable long id, @Valid @RequestBody Restock input) {
        return inventory.restock(id, input.quantity());
    }

    @GetMapping("/orders")
    List<Receipt> orders() { return inventory.orders(); }

    @PostMapping("/orders") @ResponseStatus(CREATED)
    Receipt place(@Valid @RequestBody Order order) { return inventory.place(order); }

    @GetMapping("/orders/{id}")
    Receipt detail(@PathVariable long id) { return inventory.detail(id); }

    @PostMapping("/orders/{id}/cancel")
    Receipt cancel(@PathVariable long id) { return inventory.cancel(id); }
}
