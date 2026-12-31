package com.pixie.zepto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One product card from the zepto.com search-results page.
 *
 * <p>Field names follow the spec: id (a simple application-related unique number such as
 * 1, 2, 3), url (the {@code href} of the {@code data-testid="product-card"} anchor, e.g.
 * "/pn/mysore-sandal-bathing-soap/pvid/..."), description, price, weight (e.g. "250 g",
 * "500 g", "1 kg") and rating (e.g. "4.2*").
 */
public class Product {

    private int id;
    private String url;
    private String description;
    private String price;
    private String weight;
    private String rating;

    public Product() {
    }

    public Product(String url, String description, String price, String weight, String rating) {
        this.url = url;
        this.description = description;
        this.price = price;
        this.weight = weight;
        this.rating = rating;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getPrice() {
        return price;
    }

    public void setPrice(String price) {
        this.price = price;
    }

    public String getWeight() {
        return weight;
    }

    public void setWeight(String weight) {
        this.weight = weight;
    }

    public String getRating() {
        return rating;
    }

    public void setRating(String rating) {
        this.rating = rating;
    }

    /** Stable insertion-ordered view used for JSON serialization. */
    Map<String, Object> toJsonMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("url", url);
        map.put("description", description);
        map.put("price", price);
        map.put("weight", weight);
        map.put("rating", rating);
        return map;
    }

    /** Convenience for tests/debugging. */
    @Override
    public String toString() {
        return "Product{id=" + id + ", url='" + url + "', description='" + description + "', price='" + price
                + "', weight='" + weight + "', rating='" + rating + "'}";
    }

    /** Parses price strings such as "₹134", "Rs. 134.50" or "134" into a BigDecimal. */
    static BigDecimal parsePrice(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.replaceAll("[^0-9.]", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Convenience list builder used by the parser. */
    static List<Map<String, Object>> toMaps(List<Product> products) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Product p : products) {
            out.add(p.toJsonMap());
        }
        return out;
    }
}