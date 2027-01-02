package com.pixie.zepto;

import com.microsoft.playwright.PlaywrightException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Programmatic facade over the Zepto flows: each public tool method is one
 * spec'd capability with a plain-data contract, so they can be bound 1:1 to
 * LLM tool calls (name, arguments, result) without any stdin interaction
 * beyond the OTP prompt during login.
 *
 * <ul>
 *   <li>{@link #login(String)} — {@code "OK"} or {@code "FAILED. <reason>"}</li>
 *   <li>{@link #searchProducts(String)} — {@code List<Product>} with id, url,
 *       description, price, weight, rating</li>
 *   <li>{@link #addToCart(String, int)} — {@code "OK"} or {@code "FAILED. <reason>"}</li>
 *   <li>{@link #getBillSummary()} — map with {@code Item Total}, {@code Delivery
 *       Fee}, {@code Handling Fee}, {@code To Pay}; empty when unavailable</li>
 * </ul>
 *
 * <p>The browser (and thus the authenticated session) lives for the lifetime
 * of the facade: the session storage state is saved after login and restored
 * on the next {@link ZeptoAutomation#open}, so all four methods share one
 * logged-in context. {@link #close()} releases the browser.</p>
 *
 * <p>The interactive orchestration lives in {@link ZeptoAutomation#main},
 * which drives this facade; the stdin prompting itself stays in {@link Prompts}.</p>
 */
public final class ZeptoTools implements AutoCloseable {

    private static final Logger LOG = LogManager.getLogger(ZeptoTools.class);

    private final ZeptoAutomation automation;
    private final Prompts prompts;

    // Lazily built once the browser page exists.
    private LoginFlow loginFlow;
    private SearchFlow searchFlow;
    private CartFlow cartFlow;

    public ZeptoTools() {
        this(new ZeptoAutomation(), new Prompts());
    }

    /** Test seam: inject a pre-configured automation and prompter. */
    public ZeptoTools(ZeptoAutomation automation, Prompts prompts) {
        this.automation = automation;
        this.prompts = prompts;
    }

    // --------------------------------------------------------------- tool API

    /**
     * Logs in with the given mobile number and prepares a usable session:
     * reuses a still-valid saved session when present, otherwise runs the
     * phone + OTP login (the OTP itself is prompted), persists the session,
     * and sets the delivery location.
     *
     * @param mobileNumber the 10-digit mobile number, or {@code null} to ask
     *                     for it interactively via {@link Prompts#readPhone()}
     * @return {@code "OK"} on success, {@code "FAILED. <reason>"} otherwise
     */
    public String login(String mobileNumber) {
        LOG.info("TOOL login(mobileNumber={}): starting", mobileNumber);
        ensureOpen();
        loginFlow = new LoginFlow(automation, prompts);

        try {
            String failure = null;
            if (ZeptoAutomation.hasSavedSession()) {
                System.out.println("Found saved session — verifying login status...");
                // navigate() retries through HTTP error statuses (e.g. a WAF
                // block page) instead of throwing like reload() would.
                if (!automation.navigate(ZeptoAutomation.HOME_URL, 3)) {
                    return "FAILED. Could not reopen the Zepto homepage with the saved session.";
                }
                LoginFlow.Result check = loginFlow.checkLogin();
                if (check.success) {
                    System.out.println("Session is still valid.");
                } else {
                    System.out.println("Saved session expired (" + check.reason
                            + ") — logging in...");
                    failure = attemptLogin(mobileNumber);
                }
            } else {
                System.out.println("No saved session — logging in...");
                failure = attemptLogin(mobileNumber);
            }
            if (failure != null) {
                String out = "FAILED. " + failure;
                LOG.error("TOOL login -> {}", out);
                return out;
            }
            automation.saveSession();
        } catch (Exception e) {
            automation.dumpDiagnostics("login-error");
            String out = "FAILED. " + ZeptoAutomation.reasonOf(e);
            LOG.error("TOOL login -> {}", out);
            return out;
        }

        // The delivery location is part of a usable session (search results and
        // prices depend on it), but failing to set it is warning-only, exactly
        // like the interactive flow.
        if (!loginFlow.setLocation()) {
            System.err.println();
            System.err.println("################################################################");
            System.err.println("# WARNING: LOCATION COULD NOT BE ENABLED!                       ");
            System.err.println("#                                                                ");
            System.err.println("# The delivery location was not applied — search results and     ");
            System.err.println("# prices may reflect a different/default area. See the logs and  ");
            System.err.println("# the 'location-*' diagnostic dumps above for details.          ");
            System.err.println("################################################################");
            System.err.println();
        }

        String out = "OK";
        LOG.info("TOOL login -> {}", out);
        return out;
    }

    /**
     * Searches for products.
     *
     * @return list of matching products (id, url, description, price, weight,
     *         rating), or an empty list when the search failed
     */
    public List<Product> searchProducts(String query) {
        LOG.info("TOOL searchProducts(query={})", query);
        List<Product> products = searchFlow().search(query);
        LOG.info("TOOL searchProducts -> {} product(s)", products.size());
        return products;
    }

    /**
     * Adds a product to the cart.
     *
     * @param productUrl product page URL, or a site-relative {@code /pn/...}
     *                   href as returned by {@link #searchProducts(String)}
     * @param quantity   number of units to add
     * @return {@code "OK"} on success, {@code "FAILED. <reason>"} otherwise
     */
    public String addToCart(String productUrl, int quantity) {
        LOG.info("TOOL addToCart(url={}, quantity={})", productUrl, quantity);
        String out = cartFlow().addProduct(productUrl, quantity);
        LOG.info("TOOL addToCart -> {}", out);
        return out;
    }

    /**
     * Opens the cart and reads the bill summary for everything in it.
     *
     * @return map with keys {@code Item Total}, {@code Delivery Fee},
     *         {@code Handling Fee}, {@code To Pay}; empty when the cart could
     *         not be opened or the section could not be read
     */
    public Map<String, String> getBillSummary() {
        LOG.info("TOOL getBillSummary()");
        String opened = cartFlow().openCart();
        if (!"OK".equals(opened)) {
            LOG.warn("TOOL getBillSummary -> {}", opened);
            return new LinkedHashMap<>();
        }
        Map<String, String> summary = cartFlow().readBillSummary();
        LOG.info("TOOL getBillSummary -> {}", summary);
        return summary;
    }

    /** Releases the browser (the session storage state is already persisted). */
    @Override
    public void close() {
        automation.close();
    }

    // ------------------------------------------------- accessors for main()

    /** The underlying browser lifecycle wrapper (used by the interactive main). */
    ZeptoAutomation automation() {
        return automation;
    }

    /** The stdin prompter (used by the interactive main). */
    Prompts prompts() {
        return prompts;
    }

    // -------------------------------------------------------------- internals

    /** Runs the interactive login flow, returning the failure reason or null. */
    private String attemptLogin(String mobileNumber) {
        LoginFlow.Result result = loginFlow.login(mobileNumber);
        return result.success ? null : result.reason;
    }

    /**
     * Launches the browser at the Zepto homepage (once) and waits out the WAF
     * challenge. Subsequent calls are no-ops.
     */
    private void ensureOpen() {
        if (automation.page() != null) {
            return;
        }
        System.out.println("Opening Zepto...");
        automation.open(ZeptoAutomation.HOME_URL);
        if (!automation.waitForRealPage(60_000)) {
            automation.dumpDiagnostics("waf-timeout");
            throw new PlaywrightException(
                    "Could not get past the WAF challenge after 60 seconds.");
        }
        System.out.println("Reached the real Zepto page.");
    }

    private SearchFlow searchFlow() {
        if (searchFlow == null) {
            searchFlow = new SearchFlow(automation.page());
        }
        return searchFlow;
    }

    private CartFlow cartFlow() {
        if (cartFlow == null) {
            cartFlow = new CartFlow(automation.page());
        }
        return cartFlow;
    }
}