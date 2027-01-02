package com.pixie.zepto;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Adds one product to the logged-in user's cart and reads the cart's
 * "Bill Summary".
 *
 * <p>Flow: open the product page, click "Add to Cart", then click the "+"
 * / "-" quantity buttons until the cart badge shows the requested quantity.
 * Finally open the cart — either the drawer Zepto pops open on its own, or
 * by clicking the cart button ({@code data-testid="cart-btn"}) — and parse
 * the "Bill Summary" section.
 */
public final class CartFlow {

    private static final Logger LOG = LogManager.getLogger(CartFlow.class);

    private static final int STEP_TIMEOUT_MS = 30_000;
    private static final int BADGE_TIMEOUT_MS = 20_000;
    private static final String SITE_ORIGIN = "https://www.zepto.com";

    private final Page page;

    public CartFlow(Page page) {
        this.page = page;
    }

    /**
     * Adds {@code quantity} units of the product at {@code productUrl} to
     * the cart.
     *
     * @return "OK" on success, otherwise "FAILED. &lt;reason&gt;".
     */
    public String addProduct(String productUrl, int quantity) {
        // Search results carry relative hrefs like "/pn/..."; normalize
        // them against the site origin before navigating.
        String fullUrl = productUrl.startsWith("http") ? productUrl : SITE_ORIGIN + productUrl;
        LOG.info("Opening product page: {}", fullUrl);
        try {
            navigateToProductPage(fullUrl);
            page.waitForLoadState(LoadState.DOMCONTENTLOADED);
            // WAF interstitial can appear on any navigation; let it resolve.
            waitForWafToPass();

            // Read the badge before adding: the cart may already hold items
            // (e.g. from an earlier browse iteration), so the target badge
            // value is delta-based rather than the raw quantity.
            int initial = readBadgeCount();

            Locator add = addToCartButton();
            add.waitFor(new Locator.WaitForOptions()
                    .setTimeout(STEP_TIMEOUT_MS)
                    .setState(WaitForSelectorState.VISIBLE));
            clickLikeHuman(add, "Add to Cart");
            LOG.info("Clicked 'Add to Cart'");

            // The first click adds one unit; each further unit needs a "+"
            // click until the badge reaches initial + quantity.
            Locator badge = page.getByTestId("cart-items-number");
            int target = initial + quantity;
            for (int expected = initial + 1; expected < target; expected++) {
                waitForBadge(badge, expected);
                clickLikeHuman(plusButton(), "quantity +");
            }
            waitForBadge(badge, target);
            LOG.info("Cart badge reached {} ({} item(s) already in cart; {} unit(s) added)",
                    target, initial, quantity);
            return "OK";
        } catch (TimeoutError e) {
            String reason = "product could not be added within timeout";
            LOG.error("{}: {}", reason, ZeptoAutomation.reasonOf(e));
            LOG.debug("Timeout details", e);
            dumpFailureDiagnostics("add-to-cart-failed");
            return "FAILED. " + reason;
        } catch (Exception e) {
            String reason = ZeptoAutomation.reasonOf(e);
            LOG.error("Failed to add product to cart: {}", reason);
            LOG.debug("Add-to-cart failure details", e);
            dumpFailureDiagnostics("add-to-cart-failed");
            return "FAILED. " + reason;
        }
    }

    /**
     * Opens the cart modal.
     *
     * <p>Zepto can pop the cart drawer open on its own (the URL gains
     * {@code ?cart=open} and the drawer renders over the page). While that
     * drawer is open the header's cart button is hidden behind the overlay
     * (its wrapper is marked {@code aria-hidden="true"}), so a blind wait for
     * the button to become visible can never succeed. Check for the already
     * open drawer first and only click the button when the cart is closed.
     *
     * @return "OK" on success, otherwise "FAILED. &lt;reason&gt;".
     */
    public String openCart() {
        try {
            if (isCartDrawerOpen()) {
                LOG.info("Cart drawer already open; no need to click the cart button");
                return "OK";
            }
            Locator cartButton = page.getByTestId("cart-btn");
            cartButton.waitFor(new Locator.WaitForOptions()
                    .setTimeout(STEP_TIMEOUT_MS)
                    .setState(WaitForSelectorState.VISIBLE));
            clickLikeHuman(cartButton, "cart button");
            LOG.info("Clicked cart button; waiting for cart modal");
            return "OK";
        } catch (TimeoutError e) {
            String reason = "cart button did not appear within timeout";
            LOG.error("{}: {}", reason, ZeptoAutomation.reasonOf(e));
            LOG.debug("Cart button timeout details", e);
            dumpFailureDiagnostics("open-cart-failed");
            return "FAILED. " + reason;
        } catch (Exception e) {
            String reason = ZeptoAutomation.reasonOf(e);
            LOG.error("Failed to open cart: {}", reason);
            LOG.debug("Open-cart failure details", e);
            dumpFailureDiagnostics("open-cart-failed");
            return "FAILED. " + reason;
        }
    }

    /**
     * Returns {@code true} when the cart drawer (vaul dialog holding
     * {@code data-testid="cart-screen"}) is mounted AND actually on screen.
     * A closed drawer is either unmounted or translated off the right edge,
     * so the bounding-box check tells the two states apart.
     */
    private boolean isCartDrawerOpen() {
        try {
            return Boolean.TRUE.equals(page.evaluate(
                    "() => { const el = document.querySelector('[data-testid=\"cart-screen\"]');"
                            + " if (!el) return false;"
                            + " const r = el.getBoundingClientRect();"
                            + " return r.width > 0 && r.height > 0 && r.left < window.innerWidth; }"));
        } catch (Exception e) {
            // page gone or evaluating failed — treat the cart as closed
            return false;
        }
    }

    /** Logs where we are and saves a screenshot + HTML snapshot on failure. */
    private void dumpFailureDiagnostics(String label) {
        try {
            LOG.info("Failure context: url={} title='{}'", page.url(), page.title());
        } catch (Exception ignored) {
            // page may be gone; the dump below degrades gracefully
        }
        ZeptoAutomation.dumpDiagnostics(page, label, true);
    }

    /**
     * Reads the "Bill Summary" section of the open cart modal.
     *
     * @return a map with the parsed fields (Item Total, Delivery Fee,
     *     Handling Fee, To Pay), or an empty map when the section cannot
     *     be located.
     */
    public Map<String, String> readBillSummary() {
        Map<String, String> summary = new LinkedHashMap<>();
        try {
            Locator summarySection = page.getByText("Bill Summary",
                    new Page.GetByTextOptions().setExact(true)).first();
            summarySection.waitFor(new Locator.WaitForOptions()
                    .setTimeout(BADGE_TIMEOUT_MS)
                    .setState(WaitForSelectorState.VISIBLE));

            Map<?, ?> parsed = (Map<?, ?>) summarySection.evaluate(BILL_SUMMARY_EVALUATE);
            // Re-insert in label order so the printed summary stays stable
            // regardless of how the map was deserialized.
            for (String label : BILL_SUMMARY_LABELS) {
                Object value = parsed.get(label);
                if (value != null && !String.valueOf(value).isBlank()) {
                    summary.put(label, String.valueOf(value));
                }
            }
            LOG.info("Parsed bill summary: {}", summary);
        } catch (TimeoutError e) {
            LOG.warn("Bill Summary section not found: {}", e.getMessage());
        } catch (Exception e) {
            LOG.warn("Could not read bill summary: {}", e.getMessage());
        }
        return summary;
    }

    /** Labels of the fee rows inside the "Bill Summary" card, in print order. */
    private static final String[] BILL_SUMMARY_LABELS = {
        "Item Total", "Delivery Fee", "Handling Fee", "To Pay"
    };

    /**
     * Extracts the fee rows from the open Bill Summary card.
     *
     * <p>Each row shows its label plus one or two amounts: a struck-through
     * MRP followed by the amount actually charged (e.g. "Item Total ₹349
     * ₹280", "Delivery Fee ₹35 FREE"). The charged amount is the LAST value
     * of the row, so take the last non-label value inside each row's
     * container — reading the first value would report the MRP column.
     * Class names are hashed by the site, hence the structural (not class
     * based) lookup: find the innermost element whose text is exactly the
     * label, walk up to the row container, and read its last amount.
     */
    private static final String BILL_SUMMARY_EVALUATE =
            "el => {"
            + "  const labels = ['Item Total', 'Delivery Fee', 'Handling Fee', 'To Pay'];"
            + "  let section = el;"
            + "  while (section && !/To Pay/.test(section.textContent)) section = section.parentElement;"
            + "  const root = section || el;"
            + "  const out = {};"
            + "  for (const label of labels) {"
            + "    const lab = Array.from(root.querySelectorAll('span,div,button,p'))"
            + "        .filter(e => e.textContent.trim() === label).pop();"
            + "    if (!lab) continue;"
            + "    let row = lab;"
            + "    while (row && row.textContent.trim() === label) row = row.parentElement;"
            + "    if (!row) continue;"
            + "    const values = Array.from(row.querySelectorAll('span,div'))"
            + "        .map(e => e.textContent.trim())"
            + "        .filter(t => t !== '' && t !== label);"
            + "    if (values.length) out[label] = values[values.length - 1];"
            + "  }"
            + "  return out;"
            + "}";

    /**
     * Reads the current cart badge count. Returns 0 when the badge is not
     * present within a short grace period (empty cart).
     */
    private int readBadgeCount() {
        try {
            page.waitForFunction(
                    "() => document.querySelector('[data-testid=\"cart-items-number\"]') !== null",
                    null,
                    new Page.WaitForFunctionOptions().setTimeout(5_000));
        } catch (TimeoutError e) {
            return 0;
        }
        Object value = page.evaluate(
                "() => { const el = document.querySelector('[data-testid=\"cart-items-number\"]');"
                        + " return el ? el.textContent.trim() : '0'; }");
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            LOG.warn("Could not parse cart badge value '{}'; assuming empty cart", value);
            return 0;
        }
    }

    private void waitForBadge(Locator badge, int expected) {
        try {
            page.waitForFunction(
                    "expected => { const el = document.querySelector('[data-testid=\"cart-items-number\"]'); return el && el.textContent.trim() === String(expected); }",
                    expected,
                    new Page.WaitForFunctionOptions().setTimeout(BADGE_TIMEOUT_MS));
        } catch (TimeoutError e) {
            throw new TimeoutError("cart badge never reached " + expected + " item(s)");
        }
    }

    /**
     * XPath predicate excluding controls inside the floating mini-card widget.
     *
     * <p>The page renders a SECOND copy of the PDP's add-to-cart/stepper
     * controls inside {@code *__floating-widget} at the top of the layout, and
     * that copy comes FIRST in DOM order. It is hidden only with
     * {@code opacity:0; transform:translateY(-100%)} — the element keeps a
     * non-empty bounding box, so Playwright's {@code :visible} does NOT filter
     * it out and {@code .first()} used to lock onto the clone, whose click
     * then timed out ("outside of the viewport"). Ancestor exclusion is
     * therefore the only reliable filter.
     */
    private static final String NOT_IN_FLOATING_WIDGET =
            "[not(ancestor::*[contains(@class,'floating-widget')"
                    + " or contains(@class,'floating-product-card-widget')])]";

    /**
     * XPath predicate excluding elements the site hides via its
     * {@code data-hidden="true"} attribute (CSS: {@code display:none}), e.g.
     * the stepper container before the first unit is added.
     */
    private static final String NOT_DATA_HIDDEN =
            "[not(@data-hidden='true')][not(ancestor::*[@data-hidden='true'])]";

    /**
     * Locates the "Add to Cart" button.
     *
     * <p>NOTE: a role/name lookup cannot be used here — per the site markup
     * the button carries {@code aria-label="Increase quantity by one"} (the
     * same label as the "+" stepper control it turns into after being
     * clicked), and the accessible name wins over the visible text, so
     * {@code getByRole(BUTTON, name="Add to Cart")} never matches anything.
     * Match on the stable class suffix instead, with the visible text as a
     * fallback in case the CSS-module hash prefix changes. Both candidates
     * exclude the floating-widget clone and any {@code data-hidden} state
     * (see {@link #NOT_IN_FLOATING_WIDGET}).
     */
    private Locator addToCartButton() {
        Locator byClass = page.locator("xpath=//button[contains(@class,'add-to-cart-notify__add-button')]"
                + NOT_IN_FLOATING_WIDGET + NOT_DATA_HIDDEN);
        Locator byText = page.locator("xpath=//button[normalize-space()='Add to Cart']"
                + NOT_IN_FLOATING_WIDGET + NOT_DATA_HIDDEN);
        return byClass.or(byText).first();
    }

    /**
     * Locates the "+" quantity stepper button. The minus/plus pair shares the
     * stepper class, so pick the plus by its icon: the inline mask-image URL
     * contains "atc-add". Falls back to the aria-label, which only the plus
     * button keeps once the "Add to Cart" button has transformed into the
     * stepper. As with {@link #addToCartButton()}, the floating mini-card
     * widget holds a duplicate of the whole stepper, so candidates exclude
     * widget ancestors and {@code data-hidden="true"} containers.
     */
    private Locator plusButton() {
        Locator byIcon = page.locator("xpath=//button[.//i[contains(@style,'atc-add')]]"
                + NOT_IN_FLOATING_WIDGET + NOT_DATA_HIDDEN);
        Locator byRole = page.locator("xpath=//button[@aria-label='Increase quantity by one']"
                + NOT_IN_FLOATING_WIDGET + NOT_DATA_HIDDEN);
        return byIcon.or(byRole).first();
    }

    /**
     * Opens the product page, retrying a few times when the server answers with
     * an HTTP error status (e.g. a transient WAF block page), which makes
     * Playwright's navigate() throw ERR_HTTP_RESPONSE_CODE_FAILURE.
     */
    private void navigateToProductPage(String fullUrl) {
        for (int attempt = 1; ; attempt++) {
            try {
                page.navigate(fullUrl);
                return;
            } catch (PlaywrightException e) {
                String msg = String.valueOf(e.getMessage());
                if (attempt >= 3 || !msg.contains("ERR_HTTP_RESPONSE_CODE_FAILURE")) {
                    throw e;
                }
                LOG.warn("HTTP error status opening product page (attempt {}/3); retrying", attempt);
                waitForWafToPass();
                sleep(2_000 * attempt);
            }
        }
    }

    private void waitForWafToPass() {
        try {
            page.waitForFunction(
                    "() => !document.body.innerText.includes(\"We're having trouble verifying you\")",
                    null,
                    new Page.WaitForFunctionOptions().setTimeout(60_000));
        } catch (TimeoutError e) {
            LOG.warn("WAF interstitial may still be present after 60s");
        }
    }

    /** Scrolls the element into view, waits briefly, then clicks it. */
    private void clickLikeHuman(Locator locator, String what) {
        locator.scrollIntoViewIfNeeded();
        sleep(250 + (int) (Math.random() * 500));
        locator.click(new Locator.ClickOptions().setForce(false));
    }

    private void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}