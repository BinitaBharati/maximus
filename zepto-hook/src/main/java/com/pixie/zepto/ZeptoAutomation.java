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
 * Lifecycle wrapper around a headless Chromium instance pointed at zepto.com.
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
    private static final Path SESSION_DIR = Path.of(System.getProperty("user.home"), ".zepto-hook");
    private static final Path SESSION_FILE = SESSION_DIR.resolve("storage-state.json");
    private static final Path BROWSER_PROFILE = SESSION_DIR.resolve("browser-profile");

    private final Playwright playwright;
    private final Browser browser;
    private Page page;

    public ZeptoAutomation() {
        this.playwright = Playwright.create();
        this.browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                // Channel "chromium" uses the full browser binary in its new headless
                // mode instead of the bare headless shell — harder for the AWS WAF
                // challenge to fingerprint.
                .setChannel("chromium")
                .setHeadless(true)
                .setArgs(List.of(
                        // Reduce the chance the AWS WAF challenge flags the browser as automated.
                        "--disable-blink-features=AutomationControlled",
                        "--no-first-run",
                        "--no-default-browser-check")));
    }

    /** Opens a context with geolocation + saved session restored, then navigates to {@code url}. */
    public void open(String url) {
        Browser.NewContextOptions ctxOptions = new Browser.NewContextOptions()
                .setGeolocation(12.9716, 77.5946) // Bengaluru — within zepto's delivery region.
                .setPermissions(List.of("geolocation"))
                .setLocale("en-IN")
                .setTimezoneId("Asia/Kolkata")
                .setViewportSize(1440, 900)
                .setUserAgent("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
        if (Files.exists(SESSION_FILE)) {
            ctxOptions.setStorageStatePath(SESSION_FILE);
            LOG.info("Restoring saved session from {}", SESSION_FILE);
        }
        BrowserContext context = browser.newContext(ctxOptions);
        // Hide the webdriver flag Playwright leaves on navigator — a common WAF tell.
        context.addInitScript(
                "Object.defineProperty(navigator, 'webdriver', { get: () => undefined });");
        this.page = context.newPage();
        this.page.navigate(url);
        LOG.info("Opened {} — title: '{}', url: {}", url, this.page.title(), this.page.url());
    }

    /** Persists cookies/localStorage so the next run can skip login. */
    public void saveSession() {
        try {
            Files.createDirectories(SESSION_DIR);
            page.context().storageState(new BrowserContext.StorageStateOptions().setPath(SESSION_FILE));
            LOG.info("Saved session to {}", SESSION_FILE);
        } catch (Exception e) {
            LOG.warn("Could not save session: {}", e.getMessage());
        }
    }

    /** True when a previously saved session exists (caller may skip login). */
    public static boolean hasSavedSession() {
        return Files.exists(SESSION_FILE);
    }

    public Page page() {
        if (page == null) {
            throw new IllegalStateException("No page open — call open(url) first.");
        }
        return page;
    }

    /**
     * Returns the first locator from {@code selectors} that matches a visible element.
     * Defensive helper: zepto.com's DOM is minified and changes often, so callers
     * should pass a list of candidate selectors rather than a single one.
     *
     * <p>Each candidate is tried individually — CSS and {@code text=}/{@code placeholder=}
     * engine syntax cannot be mixed in one comma-separated Playwright selector, so we
     * poll them one at a time until the overall timeout expires.
     */
    public static Locator firstVisible(Page page, String... selectors) {
        return firstVisible(page, 15_000, selectors);
    }

    /**
     * Same as {@link #firstVisible(Page, String...)} but with an explicit polling
     * budget in milliseconds — useful when the AWS WAF challenge can delay the
     * real page for a while.
     */
    public static Locator firstVisible(Page page, long timeoutMs, String... selectors) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (String selector : selectors) {
                try {
                    Locator locator = page.locator(selector).first();
                    if (locator.isVisible()) {
                        return locator;
                    }
                } catch (Exception ignored) {
                    // Malformed or unsupported selector — skip to the next candidate.
                }
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        // Nothing became visible in time; hand back the first candidate so the
        // caller's action fails with a meaningful error rather than a silent no-op.
        return page.locator(selectors[0]).first();
    }

    /**
     * Writes a full-page screenshot and the rendered HTML to
     * {@code ~/.zepto-hook/diagnostics/} so failures can be diagnosed — e.g. to
     * tell the AWS WAF challenge page apart from the real zepto.com DOM.
     */
    public void dumpDiagnostics(String label) {
        if (page == null) {
            return;
        }
        try {
            Path dir = SESSION_DIR.resolve("diagnostics");
            Files.createDirectories(dir);
            String stamp = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path shot = dir.resolve(label + "-" + stamp + ".png");
            Path html = dir.resolve(label + "-" + stamp + ".html");
            page.screenshot(new Page.ScreenshotOptions().setPath(shot).setFullPage(true));
            Files.writeString(html, page.content());
            LOG.warn("Diagnostics for [{}]: {} and {}", label, shot, html);
        } catch (Exception e) {
            LOG.warn("Could not write diagnostics for [{}]: {}", label, e.getMessage());
        }
    }

    @Override
    public void close() {
        if (browser != null) {
            browser.close();
        }
        if (playwright != null) {
            playwright.close();
        }
    }

    public static void main(String[] args) {
        final String baseUrl = "https://www.zepto.com/";
        final String query = "mosur dal";

        ZeptoAutomation app = new ZeptoAutomation();
        int exitCode;
        try {
            app.open(baseUrl);

            if (!ZeptoAutomation.hasSavedSession()) {
                LoginFlow.Result login = new LoginFlow(app, new Prompts()).login();
                if (!login.success) {
                    System.err.println("LOGIN FAILED: " + login.reason);
                    exitCode = 1;
                    System.out.println("[]");
                    return;
                }
                app.saveSession();
            } else {
                LOG.info("Saved session found — skipping login.");
            }

            List<Product> products;
            try {
                products = new SearchFlow(app.page()).search(query);
            } catch (Exception e) {
                LOG.error("Search threw an exception", e);
                products = List.of();
            }
            if (products.isEmpty()) {
                app.dumpDiagnostics("search-failed");
                System.err.println("SEARCH FAILED: could not complete search for '" + query + "'.");
                exitCode = 1;
                System.out.println("[]");
                return;
            }

            StringBuilder json = new StringBuilder("[\n");
            for (int i = 0; i < products.size(); i++) {
                Map<String, Object> map = products.get(i).toJsonMap();
                json.append("  {");
                json.append("\"description\": ").append(jsonString(map.get("description"))).append(", ");
                json.append("\"price\": ").append(jsonValue(map.get("price"))).append(", ");
                json.append("\"weight\": ").append(jsonString(map.get("weight"))).append(", ");
                json.append("\"rating\": ").append(jsonString(map.get("rating")));
                json.append("}");
                if (i < products.size() - 1) {
                    json.append(",");
                }
                json.append("\n");
            }
            json.append("]");
            System.out.println(json);
            exitCode = 0;
        } catch (Exception e) {
            LOG.error("Unexpected failure", e);
            app.dumpDiagnostics("unexpected");
            System.err.println("ERROR: " + e.getMessage());
            System.out.println("[]");
            exitCode = 1;
        } finally {
            app.close();
        }
        System.exit(exitCode);
    }

    private static String jsonString(Object value) {
        if (value == null) {
            return "null";
        }
        String s = value.toString();
        StringBuilder out = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append("\"").toString();
    }

    private static String jsonValue(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Number) {
            return value.toString();
        }
        return jsonString(value);
    }
}