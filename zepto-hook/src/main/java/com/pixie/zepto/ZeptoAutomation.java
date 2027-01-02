package com.pixie.zepto;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Lifecycle wrapper around a headless Chrome instance pointed at zepto.com.
 *
 * <p>Launches the system-installed Google Chrome (channel "chrome") so that
 * navigator.geolocation returns the real device location; Playwright's
 * bundled Chromium is not granted macOS Core Location access. See
 * {@link #open(String)}.
 *
 * <p>Usage:
 * <pre>{@code
 *   ZeptoAutomation app = new ZeptoAutomation();
 *   app.open("https://www.zepto.com/");
 *   // ... interact with app.page() ...
 *   app.close();
 * }</pre>
 */
public final class ZeptoAutomation implements AutoCloseable {

    private static final Logger LOG = LogManager.getLogger(ZeptoAutomation.class);

    /** The Zepto homepage; also used to re-enter the site between searches. */
    static final String HOME_URL = "https://www.zepto.com/";

    /** Where the saved session (storage state) is kept between runs. */
    private static final Path SESSION_DIR
            = Path.of(System.getProperty("user.home"), ".zepto-hook");
    static final Path SESSION_FILE = SESSION_DIR.resolve("storage-state.json");
    static final Path DIAGNOSTICS_DIR = SESSION_DIR.resolve("diagnostics");

    /**
     * When debugging is enabled the browser runs headful and slower so a human
     * can watch what is happening. Enabled by either:
     * <ul>
     *   <li>the JVM property {@code -Ddebug=true} — note it must appear
     *       <em>before</em> {@code -jar} on the command line, or</li>
     *   <li>the program argument {@code --debug} (or {@code -Ddebug=true}
     *       placed after the jar, which main() also accepts).</li>
     * </ul>
     * Not final because main() may flip it on after seeing the program
     * argument; it is only read later, in {@link #open(String)}.
     */
    public static boolean DEBUG = Boolean.getBoolean("debug");

    private static final String[] BROWSER_ARGS = {
        "--disable-blink-features=AutomationControlled",
        "--start-maximized",
    };

    private final Playwright playwright;
    private Browser browser;
    private BrowserContext context;
    private Page page;

    public ZeptoAutomation() {
        playwright = Playwright.create();
    }

    /**
     * Launches the browser, applies stealth settings, and opens a new page.
     *
     * @param url the URL to navigate to after the browser is ready
     */
    public void open(String url) {
        // NOTE: channel "chrome" launches the SYSTEM-installed Google Chrome.
        // Playwright's bundled Chromium is not granted macOS Core Location
        // access, so navigator.geolocation times out ("Timeout expired") in
        // both headless and headful mode. System Chrome resolves the real
        // device location, which is what the Zepto "Use My Current Location"
        // flow needs.
        var launchOptions = new BrowserType.LaunchOptions()
                .setChannel("chrome")
                .setArgs(List.of(BROWSER_ARGS));

        if (DEBUG) {
            System.out.println("=".repeat(70));
            System.out.println("DEBUG MODE: browser is running headful (visible window).");
            System.out.println("=".repeat(70));
            launchOptions.setHeadless(false);
            launchOptions.setSlowMo(300);
        } else {
            launchOptions.setHeadless(true);
        }

        browser = playwright.chromium().launch(launchOptions);

        // NOTE: No setGeolocation() override here on purpose. The browser reports the
        // real device location, exactly like the Zepto website does when you click
        // "Use My Current Location". We only grant the geolocation permission so no
        // browser prompt appears.
        // NOTE: No setUserAgent() override on purpose — system Chrome reports
        // its own genuine UA and matching client hints; a hardcoded UA would
        // mismatch them and look more automated.
        var contextOptions = new Browser.NewContextOptions()
                .setIgnoreHTTPSErrors(true)
                .setBypassCSP(true)
                .setLocale("en-IN")
                .setTimezoneId("Asia/Kolkata")
                .setPermissions(List.of("geolocation"));

        // Restore a previously saved session if one exists. This MUST be set
        // before newContext() or it has no effect.
        if (Files.exists(SESSION_FILE)) {
            LOG.info("Restoring saved session from {}", SESSION_FILE);
            contextOptions.setStorageStatePath(SESSION_FILE);
        }

        context = browser.newContext(contextOptions);

        // Hide webdriver flag before any page script executes.
        context.addInitScript(
                "Object.defineProperty(navigator, 'webdriver', { get: () => undefined });");

        page = context.newPage();
        // Remember the status of the most recent main-document response so a
        // failed navigation can report WHAT the server actually answered
        // (e.g. 403 from the WAF) instead of just Playwright's generic
        // ERR_HTTP_RESPONSE_CODE_FAILURE.
        page.onResponse(response -> {
            if ("document".equals(response.request().resourceType())) {
                lastDocumentStatus = response.status();
                if (lastDocumentStatus == 429) {
                    // The server may tell us exactly how long to wait.
                    String retryAfter = response.headers().getOrDefault("retry-after", "?");
                    LOG.warn("Rate limited (HTTP 429) on {} — Retry-After: {}",
                            response.url(), retryAfter);
                }
            }
        });
        LOG.info("Navigating to {}", url);
        if (!navigate(url, 4)) {
            throw new PlaywrightException("Could not reach " + url
                    + " after 4 attempts (repeated HTTP errors or an unresolved WAF challenge).");
        }
        LOG.info("Page loaded: {}", page.title());
    }

    /** Status of the last main-document response; -1 when never seen. */
    private volatile int lastDocumentStatus = -1;

    /**
     * Navigates to {@code url}, tolerating HTTP error statuses such as the WAF
     * block page. When the server replies with a non-success status,
     * Playwright's {@code navigate()} throws {@code ERR_HTTP_RESPONSE_CODE_FAILURE}
     * even though the challenge body is usually still rendered — so instead of
     * failing immediately we wait for the challenge to resolve and retry.
     *
     * @param url         the URL to open
     * @param maxAttempts how many navigation attempts to make before giving up
     * @return {@code true} when real Zepto content is on the page, {@code false}
     *         after {@code maxAttempts} failed attempts
     */
    public boolean navigate(String url, int maxAttempts) {
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                page.navigate(url);
            } catch (PlaywrightException e) {
                String msg = String.valueOf(e.getMessage());
                if (!msg.contains("ERR_HTTP_RESPONSE_CODE_FAILURE")) {
                    throw e; // DNS failure, timeout, etc. — retrying will not help
                }
                // The server answered with an error status (often the WAF block
                // page); the response body may still have been rendered, so
                // give the challenge a chance to resolve on its own first.
                LOG.warn("HTTP error status while opening {} (attempt {}/{}): server replied HTTP {} — {}",
                        url, attempt, maxAttempts, lastDocumentStatus, reasonOf(e));
            }
            if (waitForRealPage(30_000)) {
                return true;
            }
            if (attempt < maxAttempts) {
                long backoffMs;
                if (lastDocumentStatus == 429) {
                    // Rate limited (HTTP 429): short retries only deepen the
                    // throttle, so back off substantially and tell the human
                    // what is happening.
                    backoffMs = 30_000L * attempt;
                    System.out.println("  Site is rate-limiting us (HTTP 429). Waiting "
                            + (backoffMs / 1000) + "s before retry "
                            + (attempt + 1) + "/" + maxAttempts + " ...");
                    System.out.println();
                } else {
                    backoffMs = 3_000L * attempt;
                }
                LOG.info("Retrying navigation to {} in {} ms", url, backoffMs);
                sleep((int) backoffMs, (int) backoffMs + 1_500);
            }
        }
        // All attempts failed: make the blocking page visible to the human —
        // console banner plus screenshot/HTML snapshot for inspection.
        System.out.println();
        System.out.println("=".repeat(70));
        System.out.println("  COULD NOT OPEN " + url);
        System.out.println("  Last HTTP status seen: " + lastDocumentStatus
                + " (a 403 usually means the WAF hard-blocked this browser,");
        System.out.println("   often because the saved aws-waf-token cookie is stale).");
        System.out.println("  Saving screenshot + HTML snapshot to " + DIAGNOSTICS_DIR);
        System.out.println("=".repeat(70));
        System.out.println();
        dumpDiagnostics("navigate-failed");
        return false;
    }

    /**
     * Extracts a concise one-line reason from an exception for the
     * "FAILED. &lt;reason&gt;" output contract. Unwraps Playwright's
     * {@code Error { message='...' }} wrapper when present.
     */
    static String reasonOf(Throwable t) {
        String msg = t.getMessage();
        if (msg == null || msg.isBlank()) {
            return t.getClass().getSimpleName();
        }
        int start = msg.indexOf("message='");
        if (start >= 0) {
            msg = msg.substring(start + "message='".length());
            int end = msg.indexOf('\'');
            if (end > 0) {
                msg = msg.substring(0, end);
            }
        }
        String first = msg.lines().findFirst().orElse(msg).trim();
        return first.isEmpty() ? t.getClass().getSimpleName() : first;
    }

    /** Returns the active page. */
    public Page page() {
        return page;
    }

    /** Returns the active browser context. */
    public BrowserContext context() {
        return context;
    }

    /**
     * Saves the current browser state (cookies + localStorage) so the next run can skip login.
     */
    public void saveSession() {
        try {
            Files.createDirectories(SESSION_DIR);
            context.storageState(new BrowserContext.StorageStateOptions()
                    .setPath(SESSION_FILE));
            LOG.info("Session saved to {}", SESSION_FILE);
        } catch (Exception e) {
            LOG.warn("Could not save session: {}", e.getMessage());
        }
    }

    /** Returns whether a saved session exists from a previous run. */
    public static boolean hasSavedSession() {
        return Files.exists(SESSION_FILE);
    }

    /**
     * Detects the AWS WAF challenge / CAPTCHA interstitial page.
     *
     * @return {@code true} if the page looks like a WAF challenge page.
     */
    public boolean checkWaf() {
        String html;
        try {
            html = page.content();
        } catch (Exception e) {
            return false;
        }
        String title = safeTitle();
        String url = page.url();
        boolean marker = html.contains("window.awsWafCookieDomainList")
                || html.contains("gokuProps")
                || html.contains("challenge.js")
                || title.toLowerCase().contains("verify you are human");
        boolean looksReal = html.contains("zepto-logo") || html.contains("product-card");
        return marker && !looksReal;
    }

    /**
     * Returns the page title, or an empty string if unavailable.
     */
    public String safeTitle() {
        try {
            return page.title();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Sleeps for a random duration between the given bounds (milliseconds).
     */
    public static void sleep(int minMs, int maxMs) {
        long ms = minMs + (long) (Math.random() * (maxMs - minMs));
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Waits until the page contains real Zepto content (not the WAF challenge).
     *
     * <p>Returns {@code true} when real content is detected, {@code false} after the timeout.
     */
    public boolean waitForRealPage(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        boolean wafReported = false;
        while (System.currentTimeMillis() < deadline) {
            if (checkWaf()) {
                if (!wafReported) {
                    // One-shot per challenge episode: banner + diagnostics once
                    // instead of on every 2-3s poll iteration.
                    wafReported = true;
                    LOG.info("WAF challenge detected — waiting for it to resolve...");
                    System.out.println();
                    System.out.println("=".repeat(70));
                    System.out.println("  WAF CHALLENGE DETECTED — waiting for the challenge to resolve.");
                    System.out.println("  (This is expected; the AWS WAF JS challenge usually");
                    System.out.println("   completes on its own after a few seconds.)");
                    System.out.println("=".repeat(70));
                    System.out.println();
                    dumpDiagnostics("waf");
                }
            } else {
                wafReported = false; // challenge cleared; report again if it reappears
                String html;
                try {
                    html = page.content();
                } catch (Exception e) {
                    sleep(1000, 2000);
                    continue;
                }
                if (html.contains("zepto-logo") || html.contains("product-card")) {
                    return true;
                }
            }
            sleep(2000, 3000);
        }
        return false;
    }

    /**
     * Saves a screenshot and HTML snapshot of the current page for debugging,
     * treating the dump as a failure indicator (logged at WARN level).
     *
     * @param label a short identifier for the dump (e.g. "waf", "search-failed")
     */
    public void dumpDiagnostics(String label) {
        dumpDiagnostics(label, true);
    }

    /**
     * Saves a screenshot and HTML snapshot of the current page for debugging.
     *
     * @param label     a short identifier for the dump (e.g. "waf", "search-failed")
     * @param isFailure true when the dump follows a failure (logged at WARN),
     *                  false for informational success-path snapshots (logged at INFO)
     */
    public void dumpDiagnostics(String label, boolean isFailure) {
        dumpDiagnostics(page, label, isFailure);
    }

    /**
     * Saves a screenshot and HTML snapshot of {@code target} for debugging.
     * Static so flows that only hold a {@link Page} (e.g. CartFlow) can use
     * it too.
     *
     * @param target    the page to snapshot
     * @param label     a short identifier for the dump (e.g. "waf", "search-failed")
     * @param isFailure true when the dump follows a failure (logged at WARN),
     *                  false for informational success-path snapshots (logged at INFO)
     */
    static void dumpDiagnostics(Page target, String label, boolean isFailure) {
        try {
            Files.createDirectories(DIAGNOSTICS_DIR);
            String ts = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path shot = DIAGNOSTICS_DIR.resolve(label + "-" + ts + ".png");
            Path html = DIAGNOSTICS_DIR.resolve(label + "-" + ts + ".html");
            target.screenshot(new Page.ScreenshotOptions().setPath(shot).setFullPage(true));
            Files.writeString(html, target.content());
            if (isFailure) {
                LOG.warn("Diagnostics saved: {} and {}", shot, html);
            } else {
                LOG.info("Diagnostics saved: {} and {}", shot, html);
            }
            System.out.println("  Diagnostics saved: " + shot + " and " + html);
        } catch (Exception e) {
            LOG.warn("Could not save diagnostics: {}", e.getMessage());
        }
    }

    /**
     * Finds the first visible element matching any of the given selectors.
     *
     * @param selectors CSS selectors to try in order
     * @return the first matching visible locator, or {@code null} if none are visible
     */
    public Locator firstVisible(String... selectors) {
        for (String selector : selectors) {
            Locator locator = page.locator(selector);
            if (locator.first().isVisible()) {
                return locator.first();
            }
        }
        return null;
    }

    /**
     * Returns the first locator from {@code selectors} that is currently visible on
     * {@code target}, or {@code null} if none is.
     */
    public static Locator firstVisible(Page target, String... selectors) {
        for (String selector : selectors) {
            Locator locator = target.locator(selector);
            try {
                if (locator.first().isVisible()) {
                    return locator.first();
                }
            } catch (Exception ignored) {
                // selector not on this page yet
            }
        }
        return null;
    }

    /**
     * Waits up to {@code timeoutMs} for the first of {@code selectors} to become visible
     * on {@code target}; returns {@code null} if none shows up in time.
     */
    public static Locator firstVisible(Page target, int timeoutMs, String... selectors) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            Locator hit = firstVisible(target, selectors);
            if (hit != null) {
                return hit;
            }
            target.waitForTimeout(200);
        }
        return null;
    }

    /** Closes the browser and Playwright instance. */
    @Override
    public void close() {
        if (browser != null) {
            browser.close();
        }
        if (playwright != null) {
            playwright.close();
        }
    }

    /**
     * Main entry point — launches a headless browser, navigates to Zepto, logs in if needed
     * and sets the location, then runs the search / add-to-cart / checkout loop: ask for a
     * search query, show the results, offer to add a product to the cart, and either show
     * the bill summary or repeat with another search.
     */
    public static void main(String[] args) {
        // Also accept the debug flag as a program argument, so that even
        // `java -jar app.jar -Ddebug=true` works (JVM options placed after
        // -jar arrive here as main() args instead of system properties).
        for (String arg : args) {
            if (arg.equals("--debug") || arg.equals("-Ddebug=true") || arg.equals("-Ddebug")) {
                DEBUG = true;
            }
        }
        try (ZeptoAutomation app = new ZeptoAutomation()) {
            app.open(HOME_URL);
            Page page = app.page();

            // --- Wait for the WAF challenge to resolve / real page to appear ---
            System.out.println("Opening Zepto...");
            if (!app.waitForRealPage(60_000)) {
                System.err.println("Could not get past the WAF challenge after 60 seconds.");
                app.dumpDiagnostics("waf-timeout");
                System.exit(1);
            }
            System.out.println("Reached the real Zepto page.");

            Prompts prompts = new Prompts();
            LoginFlow loginFlow = new LoginFlow(app, prompts);

            // --- Login ---
            if (app.hasSavedSession()) {
                System.out.println("Found saved session — verifying login status...");
                // Re-navigate instead of reload(): reload() throws on HTTP error
                // statuses (e.g. a WAF block page), while navigate() retries
                // through them and waits for the real page itself.
                if (!app.navigate(HOME_URL, 3)) {
                    System.err.println("FAILED. Could not reopen the Zepto homepage with the saved session.");
                    System.exit(1);
                }
                var result = loginFlow.checkLogin();
                if (!result.success) {
                    System.out.println("Saved session expired (" + result.reason + ") — logging in...");
                    var loginResult = loginFlow.login();
                    if (!loginResult.success) {
                        System.err.println("Login failed: " + loginResult.reason);
                        System.exit(1);
                    }
                    app.saveSession();
                } else {
                    System.out.println("Session is still valid.");
                }
            } else {
                System.out.println("No saved session — logging in...");
                var loginResult = loginFlow.login();
                if (!loginResult.success) {
                    System.err.println("Login failed: " + loginResult.reason);
                    System.exit(1);
                }
                app.saveSession();
            }
            System.out.println("Login verified.");

            // --- Location ---
            if (!loginFlow.setLocation()) {
                // Prominent warning on stderr so it stands out in the console
                // output without polluting the stdout JSON results.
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

            // --- Steps 2-7: search, add to cart, then check out or browse more ---
            SearchFlow searchFlow = new SearchFlow(page);
            CartFlow cartFlow = new CartFlow(page);

            while (true) {
                // Step 2: ask the user for the product to search for.
                String query = prompts.readSearchQuery();
                System.out.println("Searching for \"" + query + "\"...");
                List<Product> products = searchFlow.search(query);

                if (products.isEmpty()) {
                    System.err.println("Search returned no products; ask for a new query.");
                    continue;
                }

                // Step 3: show the results as JSON on stdout.
                System.out.println("\n" + "=".repeat(70));
                System.out.println("RESULTS: " + products.size() + " products found for \"" + query + "\"");
                System.out.println("=".repeat(70));

                StringBuilder json = new StringBuilder("[\n");
                for (int i = 0; i < products.size(); i++) {
                    Product p = products.get(i);
                    json.append("  {\n");
                    json.append("    \"id\": ").append(p.getId()).append(",\n");
                    json.append("    \"url\": \"").append(escape(p.getUrl())).append("\",\n");
                    json.append("    \"description\": \"").append(escape(p.getDescription())).append("\",\n");
                    json.append("    \"price\": \"").append(escape(p.getPrice())).append("\",\n");
                    json.append("    \"weight\": \"").append(escape(p.getWeight())).append("\",\n");
                    json.append("    \"rating\": \"").append(escape(p.getRating())).append("\"\n");
                    json.append("  }");
                    if (i < products.size() - 1) {
                        json.append(",");
                    }
                    json.append("\n");
                }
                json.append("]");
                System.out.println(json);

                // Step 4: ask whether to add one of the listed products to the cart.
                if (prompts.readYesNo("Add any of the listed products to your cart?")) {
                    // Step 5: ask for the product url and the desired quantity.
                    String productUrl = prompts.readProductUrl();
                    int quantity = prompts.readQuantity();

                    // Step 6: add the product to the cart ("OK" / "FAILED. <reason>").
                    System.out.println(cartFlow.addProduct(productUrl, quantity));
                }

                // Step 7: check out, or go back and search for something else.
                if (prompts.readCheckoutOrBrowse()) {
                    break;
                }
                // Browse more: the search icon only lives in the site header, so
                // return to the homepage before the next search.
                if (!app.navigate(HOME_URL, 3)) {
                    System.err.println("FAILED. Could not return to the Zepto homepage to browse more.");
                    System.exit(1);
                }
            }

            // --- Bill summary for everything in the cart ---
            String cartResult = cartFlow.openCart();
            if (!"OK".equals(cartResult)) {
                System.err.println(cartResult);
                System.exit(1);
            }
            var summary = cartFlow.readBillSummary();
            if (summary.isEmpty()) {
                System.err.println("FAILED. Could not read the Bill Summary from the cart.");
                System.exit(1);
            }
            System.out.println();
            System.out.println("=".repeat(70));
            System.out.println("BILL SUMMARY");
            System.out.println("=".repeat(70));
            for (var entry : summary.entrySet()) {
                System.out.println("  " + entry.getKey() + ": " + entry.getValue());
            }

        } catch (Exception e) {
            // Spec output contract: print "FAILED. <reason>" on failure. The
            // full stack trace stays available via debug logging instead of
            // being dumped on every run.
            System.err.println("FAILED. " + reasonOf(e));
            LOG.debug("Unexpected error details", e);
            System.exit(1);
        }
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }
}