package com.pixie.zepto;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Drives the zepto.com product search.
 *
 * <p>The homepage header carries a search-bar icon ({@code a[data-testid="search-bar-icon"]}
 * with href {@code /search}) instead of an inline input. Clicking it opens the search page
 * whose input has the placeholder "Search for over 70,000 products". Product cards are
 * anchors with {@code data-testid="product-card"}; the name, price, pack size and rating
 * live in slot elements tagged with {@code data-slot-id}.
 */
public final class SearchFlow {

    private static final Logger LOG = LogManager.getLogger(SearchFlow.class);

    private static final String SEARCH_ICON = "a[data-testid=\"search-bar-icon\"]";
    private static final String SEARCH_ICON_ALT = "a[aria-label=\"Search for products\"]";
    private static final String SEARCH_INPUT_PRIMARY = "input[placeholder=\"Search for over 70,000 products\"]";
    private static final String SEARCH_INPUT_ALT = "input[role=\"combobox\"]";
    private static final String SEARCH_INPUT_FALLBACK = "input[type=\"text\"]";
    private static final String PRODUCT_CARD = "a[data-testid=\"product-card\"]";
    private static final String PRODUCT_NAME_SLOT = "[data-slot-id=\"ProductName\"]";
    private static final String PRICE_SLOT = "[data-slot-id=\"EdlpPrice\"]";
    private static final String PACK_SIZE_SLOT = "[data-slot-id=\"PackSize\"]";
    private static final String RATING_SLOT = "[data-slot-id=\"RatingInformation\"]";

    /** "4.2" or "3.8" — a rating value with one decimal. */
    private static final Pattern RATING_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)");
    private static final Pattern RUPEE_PRICE = Pattern.compile("[₹Rs.]?\\s*([\\d,]+(?:\\.\\d+)?)");

    private final Page page;

    public SearchFlow(Page page) {
        this.page = page;
    }

    /**
     * Searches for {@code query} from the homepage: opens the search page via the header
     * search-bar icon, types the query and presses Enter.
     *
     * @return the parsed product list; empty when nothing was found or parsing failed
     */
    public List<Product> search(String query) {
        LOG.info("Opening search page via the header search bar");
        openSearchPage();

        Locator input = locateSearchInput();
        LOG.info("Typing '{}' into the search input", query);
        input.click();
        input.fill(query);
        input.press("Enter");

        waitForResults();
        List<Product> products = parseResults();
        LOG.info("Parsed {} product(s) for '{}'", products.size(), query);
        return products;
    }

    /** Clicks the header search-bar icon, falling back to the /search link or direct URL. */
    private void openSearchPage() {
        Locator icon = ZeptoAutomation.firstVisible(page, SEARCH_ICON, SEARCH_ICON_ALT);
        if (icon != null) {
            icon.click();
            page.waitForURL("**/search**", new Page.WaitForURLOptions().setTimeout(15000));
            return;
        }
        LOG.warn("Search-bar icon not clickable; navigating to /search directly");
        page.navigate("https://www.zepto.com/search");
    }

    /** Finds the search input on the search page. */
    private Locator locateSearchInput() {
        Locator input = ZeptoAutomation.firstVisible(
                page, SEARCH_INPUT_PRIMARY, SEARCH_INPUT_ALT, SEARCH_INPUT_FALLBACK);
        if (input == null) {
            throw new IllegalStateException("Could not find the search input on the search page");
        }
        return input;
    }

    /** Waits until at least one product card is present, or the empty state shows. */
    private void waitForResults() {
        Locator card = page.locator(PRODUCT_CARD).first();
        try {
            card.waitFor(new Locator.WaitForOptions()
                    .setTimeout(30000)
                    .setState(WaitForSelectorState.VISIBLE));
            // Give lazy slots (rating, price) a moment to fill in.
            page.waitForTimeout(2000);
            return;
        } catch (Exception e) {
            LOG.warn("No product card appeared within the timeout: {}", e.getMessage());
        }
    }

    /** Extracts every product card on the current page. */
    private List<Product> parseResults() {
        List<Locator> cards = page.locator(PRODUCT_CARD).all();
        List<Product> products = new ArrayList<>();
        for (Locator card : cards) {
            try {
                Product product = parseCard(card);
                if (product != null) {
                    products.add(product);
                }
            } catch (Exception e) {
                LOG.debug("Skipping unreadable product card: {}", e.getMessage());
            }
        }
        return products;
    }

    /** Reads one product card via its slot elements. */
    private Product parseCard(Locator card) {
        String description = slotText(card, PRODUCT_NAME_SLOT);
        if (description == null || description.isBlank()) {
            return null;
        }

        Product product = new Product();
        product.setDescription(description.trim());
        product.setPrice(cleanPrice(slotText(card, PRICE_SLOT)));
        product.setWeight(normalizeWeight(slotText(card, PACK_SIZE_SLOT)));
        product.setRating(normalizeRating(slotText(card, RATING_SLOT)));
        return product;
    }

    /** Text of the first slot element inside the card, or null. */
    private String slotText(Locator card, String slotSelector) {
        Locator slot = card.locator(slotSelector).first();
        try {
            if (slot.count() == 0) {
                return null;
            }
            return slot.innerText();
        } catch (Exception e) {
            return null;
        }
    }

    /** "₹33" -> "33", "Rs. 1,250.50" -> "1250.50". Null stays null. */
    private String cleanPrice(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher m = RUPEE_PRICE.matcher(raw.replace(",", ""));
        return m.find() ? m.group(1) : raw.trim();
    }

    /** "500 g" stays, "1 kg" stays; trims and collapses whitespace. Null stays null. */
    private String normalizeWeight(String raw) {
        if (raw == null) {
            return null;
        }
        return raw.trim().replaceAll("\\s+", " ");
    }

    /**
     * The rating slot renders as "5(3.2k)" (value then count) or may include "Avg Rating".
     * Extracts the first decimal number and appends an asterisk: "4.2*".
     */
    private String normalizeRating(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher m = RATING_PATTERN.matcher(raw);
        if (m.find()) {
            return m.group(1) + "*";
        }
        return raw.trim();
    }
}