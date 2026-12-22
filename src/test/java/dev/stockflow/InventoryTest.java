package dev.stockflow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import java.util.*;
import java.util.concurrent.*;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:inventory;DB_CLOSE_DELAY=-1")
class InventoryTest {
    @Autowired TestRestTemplate http;
    @Autowired Products products;
    @Autowired Sales sales;

    long product(String sku, int stock) {
        var response = http.postForEntity("/api/products",
            new Api.NewProduct(sku, "Fixture", new BigDecimal("19.95"), stock, 3), Api.Item.class);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        return response.getBody().id();
    }

    long stock(long id) { return products.findById(id).orElseThrow().stock; }

    Api.Order cart(long id, int count) {
        return new Api.Order(List.of(new Api.RequestLine(id, count)));
    }

    @Test void createAndRestock() {
        long id = product("part-a", 1);
        var item = http.postForObject("/api/products/{id}/restock", new Api.Restock(4), Api.Item.class, id);
        assertThat(item.sku()).isEqualTo("PART-A");
        assertThat(item.low()).isFalse();
        assertThat(stock(id)).isEqualTo(5);
    }

    @Test void rejectDuplicateAndInvalidInput() {
        long id = product("unique", 2);
        var duplicate = new Api.NewProduct("UNIQUE", "Copy", BigDecimal.ONE, 1, 1);
        assertThat(http.postForEntity("/api/products", duplicate, String.class).getStatusCode().value()).isEqualTo(409);
        var bad = http.postForEntity("/api/orders", cart(id, 0), String.class);
        assertThat(bad.getStatusCode().value()).isEqualTo(400);
        assertThat(bad.getBody()).contains("quantity");
        assertThat(stock(id)).isEqualTo(2);
    }

    @Test void allocateAndReadMultiLineReceipt() {
        long a = product("P1", 8), b = product("P2", 4);
        var order = new Api.Order(List.of(new Api.RequestLine(b, 1), new Api.RequestLine(a, 3)));
        var receipt = http.postForObject("/api/orders", order, Api.Receipt.class);
        var result = http.getForObject("/api/orders/{id}", Api.Receipt.class, receipt.id());
        assertThat(result.total()).isEqualByComparingTo("79.80");
        assertThat(result.lines()).hasSize(2);
        assertThat(stock(a)).isEqualTo(5);
        assertThat(stock(b)).isEqualTo(3);
    }

    @Test void insufficientStockRollsBackEveryLine() {
        long a = product("R1", 8), b = product("R2", 1);
        long before = sales.count();
        var order = new Api.Order(List.of(new Api.RequestLine(a, 4), new Api.RequestLine(b, 2)));
        assertThat(http.postForEntity("/api/orders", order, String.class).getStatusCode().value()).isEqualTo(409);
        assertThat(stock(a)).isEqualTo(8);
        assertThat(stock(b)).isEqualTo(1);
        assertThat(sales.count()).isEqualTo(before);
    }

    @Test void repeatedCancellationRestoresOnce() {
        long id = product("C1", 10);
        var sale = http.postForObject("/api/orders", cart(id, 7), Api.Receipt.class);
        String url = "/api/orders/" + sale.id() + "/cancel";
        var first = http.postForObject(url, null, Api.Receipt.class);
        var second = http.postForObject(url, null, Api.Receipt.class);
        assertThat(first.cancelled()).isNotNull().isEqualTo(second.cancelled());
        assertThat(stock(id)).isEqualTo(10);
    }

    @Test void competingBuyersCannotOversell() throws Exception {
        long id = product("LAST", 5);
        var barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> buy = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return http.postForEntity("/api/orders", cart(id, 4), String.class).getStatusCode().value();
            };
            var a = pool.submit(buy);
            var b = pool.submit(buy);
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(201, 409);
            assertThat(stock(id)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
