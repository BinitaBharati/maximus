package com.pixie.zepto;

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

    /** Convenience for debugging. */
    @Override
    public String toString() {
        return "Product{id=" + id + ", url='" + url + "', description='" + description + "', price='" + price
                + "', weight='" + weight + "', rating='" + rating + "'}";
    }
}