package com.pixie.zepto;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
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

    /** Where the saved session (storage state) is kept between runs. */
    private static final Path SESSION_DIR
            = Path.of(System.getProperty("user.home"), ".zepto-hook");
    static final Path SESSION_FILE = SESSION_DIR.resolve("storage-state.json");
    static final Path DIAGNOSTICS_DIR = SESSION_DIR.resolve("diagnostics");

    /**
     * When the JVM is started with -Ddebug=true the browser runs headful and slower so a
     * human can watch what is happening.
     */
    public static final boolean DEBUG = Boolean.getBoolean("debug");

    private static final String[] BROWSER_ARGS = {
        "--disable-blink-features=AutomationControlled",
        "--start-maximized",
    };

    private static final String USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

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
        var contextOptions = new Browser.NewContextOptions()
                .setUserAgent(USER_AGENT)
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
        LOG.info("Navigating to {}", url);
        page.navigate(url);
        LOG.info("Page loaded: {}", page.title());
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
        while (System.currentTimeMillis() < deadline) {
            if (checkWaf()) {
                LOG.info("WAF challenge detected — waiting for it to resolve...");
                System.out.println();
                System.out.println("=".repeat(70));
                System.out.println("  WAF CHALLENGE DETECTED — waiting for the challenge to resolve.");
                System.out.println("  (This is expected; the AWS WAF JS challenge usually");
                System.out.println("   completes on its own after a few seconds.)");
                System.out.println("=".repeat(70));
                System.out.println();
                dumpDiagnostics("waf");
            } else {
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
        try {
            Files.createDirectories(DIAGNOSTICS_DIR);
            String ts = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path shot = DIAGNOSTICS_DIR.resolve(label + "-" + ts + ".png");
            Path html = DIAGNOSTICS_DIR.resolve(label + "-" + ts + ".html");
            page.screenshot(new Page.ScreenshotOptions().setPath(shot).setFullPage(true));
            Files.writeString(html, page.content());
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
     * Main entry point — launches a headless browser, navigates to Zepto, logs in if needed,
     * sets the location, asks the user for a search query, and searches for it.
     */
    public static void main(String[] args) {
        try (ZeptoAutomation app = new ZeptoAutomation()) {
            app.open("https://www.zepto.com/");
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
                page.reload();
                app.waitForRealPage(30_000);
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

            // --- Search ---
            String query = prompts.readSearchQuery();
            System.out.println("Searching for \"" + query + "\"...");
            SearchFlow searchFlow = new SearchFlow(page);
            List<Product> products = searchFlow.search(query);

            if (products.isEmpty()) {
                System.err.println("Search returned no products.");
                System.exit(1);
            }

            // --- Output results as JSON ---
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

        } catch (Exception e) {
            System.err.println("Unexpected error: " + e.getMessage());
            e.printStackTrace();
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