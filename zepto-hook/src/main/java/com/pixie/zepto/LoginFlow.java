package com.pixie.zepto;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import java.io.IOException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Interactive phone + OTP login for zepto.com.
 *
 * <p>Flow per spec:
 * <ol>
 *   <li>Click {@code button[aria-label="login"]}.</li>
 *   <li>Select country India (if a country picker appears).</li>
 *   <li>Fill the "Enter Phone Number" input.</li>
 *   <li>Press Continue.</li>
 *   <li>Fill the 6-digit OTP.</li>
 *   <li>Report success/failure with a reason.</li>
 * </ol>
 */
public class LoginFlow {

    private static final Logger LOG = LogManager.getLogger(LoginFlow.class);

    /**
     * Max time to wait for real device geolocation to resolve after clicking
     * "Use My Current Location". macOS Core Location cold start has been
     * measured at ~31s, so the budget is generous.
     */
    private static final int GEOLOCATION_TIMEOUT_MS = 90_000;

    /**
     * Max time to poll for login/account header markers in {@link #checkLogin()}.
     * The header hydrates after {@code waitForRealPage()} returns, so the check
     * must poll rather than probe once.
     */
    private static final int LOGIN_CHECK_TIMEOUT_MS = 30_000;

    private final ZeptoAutomation app;
    private final Prompts prompts;

    public LoginFlow(ZeptoAutomation app, Prompts prompts) {
        this.app = app;
        this.prompts = prompts;
    }

    /** Outcome of a login attempt. */
    public static class Result {
        public final boolean success;
        public final String reason;

        Result(boolean success, String reason) {
            this.success = success;
            this.reason = reason;
        }
    }

    /**
     * Runs the login flow, prompting for the phone number interactively.
     */
    public Result login() {
        return login(null);
    }

    /**
     * Runs the login flow. Assumes {@code app.open(BASE_URL)} has already been called.
     *
     * @param mobileNumber the 10-digit mobile number to log in with, or
     *                     {@code null} to ask for it interactively via
     *                     {@link Prompts#readPhone()}
     */
    public Result login(String mobileNumber) {
        Page page = app.page();
        try {
            // 1. Open the login dialog / page.
            // The AWS WAF challenge can delay the real page, so give the login
            // button a generous polling budget before declaring failure.
            Locator loginButton = ZeptoAutomation.firstVisible(page, 45_000,
                    "button[aria-label=\"login\"]",
                    "button[aria-label='Login']",
                    "a[aria-label=\"login\"]",
                    "text=Log in",
                    "text=Login",
                    "text=Sign in");
            loginButton.click();
            LOG.info("Clicked the login button.");

            // 2. Country selection: pick India if a picker is shown.
            selectCountryIndia(page);

            // 3. Phone number.
            String phone = mobileNumber != null ? mobileNumber : prompts.readPhone();
            Locator phoneInput = ZeptoAutomation.firstVisible(page,
                    "input[placeholder=\"Enter Phone Number\"]",
                    "input[placeholder*=\"Phone Number\" i]",
                    "input[type=\"tel\"]",
                    "input[name*=\"phone\" i]",
                    "input[autocomplete=\"tel\"]");
            phoneInput.click();
            phoneInput.fill(phone);
            LOG.info("Entered phone number.");

            // 4. Continue.
            Locator continueButton = ZeptoAutomation.firstVisible(page,
                    "button:has-text(\"Continue\")",
                    "button[type=\"submit\"]",
                    "button:has-text(\"Send OTP\")",
                    "button:has-text(\"Get OTP\")");
            continueButton.click();
            LOG.info("Pressed Continue; waiting for the OTP screen.");

            // 5. OTP.
            page.waitForTimeout(2_000);
            String otp = prompts.readOtp();
            enterOtp(page, otp);

            // 6. Verify.
            return verifyLogin(page);
        } catch (TimeoutError e) {
            app.dumpDiagnostics("login-timeout");
            String reason = "Timed out waiting for a login element on " + pageContext(page)
                    + " — " + e.getMessage();
            LOG.error("Login failed: {}", reason);
            return new Result(false, reason);
        } catch (IOException e) {
            String reason = "Could not read input from stdin: " + e.getMessage();
            LOG.error("Login failed: {}", reason);
            return new Result(false, reason);
        } catch (Exception e) {
            app.dumpDiagnostics("login-error");
            String reason = e.getClass().getSimpleName() + ": " + e.getMessage()
                    + " (on " + pageContext(page) + ")";
            LOG.error("Login failed: {}", reason);
            return new Result(false, reason);
        }
    }

    private void selectCountryIndia(Page page) {
        // The dialog may pre-select India; try to pick it explicitly when a
        // country/ISD-code selector is visible.
        String[] selectors = {
                "select[name*=\"country\" i]",
                "select[id*=\"country\" i]",
                "[role=\"combobox\"]:has-text(\"India\")",
                "button:has-text(\"Select country\")",
                "text=Country"
        };
        for (String selector : selectors) {
            try {
                Locator el = page.locator(selector).first();
                if (!el.isVisible()) {
                    continue;
                }
                if (selector.startsWith("select")) {
                    for (String value : new String[]{"IN", "India", "+91"}) {
                        try {
                            el.selectOption(value);
                            break;
                        } catch (Exception ignored) {
                            // try the next candidate value
                        }
                    }
                } else {
                    el.click();
                    Locator india = page.locator(
                            "text=India, [role=\"option\"]:has-text(\"India\"), "
                                    + "li:has-text(\"India\")").first();
                    if (india.isVisible()) {
                        india.click();
                    }
                }
                LOG.info("Selected country India via {}", selector);
                return;
            } catch (TimeoutError ignored) {
                // no country picker with this selector; keep trying
            }
        }
        LOG.info("No country picker detected; assuming India is pre-selected.");
    }

    private void enterOtp(Page page, String otp) {
        // Zepto may render six single-digit boxes or one combined input.
        Locator single = null;
        try {
            single = page.locator("input[autocomplete=\"one-time-code\"], "
                    + "input[inputmode=\"numeric\"][maxlength], "
                    + "input[placeholder*=\"OTP\" i]").first();
            single.waitFor(new Locator.WaitForOptions()
                    .setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE)
                    .setTimeout(8_000));
        } catch (TimeoutError ignored) {
            // fall through to per-box handling
        }

        if (single != null && single.isVisible()) {
            single.click();
            single.fill(otp);
            LOG.info("Filled OTP into a single input.");
            return;
        }

        Locator boxes = page.locator("input[inputmode=\"numeric\"], "
                + "input[type=\"tel\"][maxlength=\"1\"], "
                + "input[maxlength=\"1\"]");
        int count = boxes.count();
        if (count >= 6) {
            for (int i = 0; i < 6; i++) {
                boxes.nth(i).click();
                boxes.nth(i).pressSequentially(String.valueOf(otp.charAt(i)),
                        new Locator.PressSequentiallyOptions().setDelay(80));
            }
            LOG.info("Filled OTP into {} single-digit boxes.", count);
            return;
        }

        // Last resort: type the OTP wherever focus currently is.
        page.keyboard().type(otp);
        LOG.warn("No dedicated OTP input found; typed OTP into the focused element.");
    }

    /**
     * Checks whether the current page already shows an authenticated session.
     * The header login button ({@code button[aria-label="login"]}) is only
     * visible while logged out; an account/profile indicator means logged in.
     *
     * <p>The React header hydrates a few seconds after {@code waitForRealPage()}
     * returns, so both marker sets are polled (500ms cadence) until one renders.
     * Only a visible login button counts as "expired"; if neither marker shows
     * up within the budget the state is indeterminate and the caller falls back
     * to {@link #login()}, which probes the login button itself.
     */
    public Result checkLogin() {
        Page page = app.page();
        Locator loginButton = page.locator("button[aria-label=\"login\"]");
        Locator account = page.locator(
                "[data-testid*=\"account\" i], [data-testid*=\"profile\" i], "
                        + "button[aria-label*=\"account\" i], button[aria-label*=\"profile\" i], "
                        + "[aria-label=\"profile\"]");
        long deadline = System.currentTimeMillis() + LOGIN_CHECK_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            if (account.first().isVisible()) {
                return new Result(true, "Session is authenticated (account marker found).");
            }
            if (loginButton.first().isVisible()) {
                return new Result(false, "Login button is visible — session is not authenticated.");
            }
            page.waitForTimeout(500);
        }
        return new Result(false, "Neither login nor account marker appeared within "
                + (LOGIN_CHECK_TIMEOUT_MS / 1000) + "s (header may still be hydrating).");
    }

    private Result verifyLogin(Page page) {
        try {
            // A logged-in session usually shows an account menu or hides the login button.
            page.waitForFunction("() => !document.body.innerText.toLowerCase()"
                    + ".includes('enter phone number')",
                    null,
                    new Page.WaitForFunctionOptions().setTimeout(20_000));
            LOG.info("Login successful.");
            return new Result(true, "Logged in successfully.");
        } catch (TimeoutError e) {
            // Fall back: check whether an error message is visible.
            try {
                Locator error = page.locator(
                        "[class*=\"error\" i], [role=\"alert\"], text=/invalid|expired|incorrect/i")
                        .first();
                if (error.isVisible()) {
                    return new Result(false,
                            "Login rejected: " + error.innerText().trim());
                }
            } catch (TimeoutError ignored) {
            }
            return new Result(false,
                    "Login could not be confirmed (phone screen still visible after OTP).");
        }
    }

    /**
     * Sets the delivery location inside zepto after login:
     * <ol>
     *   <li>Clicks the header location button ("Select Location").</li>
     *   <li>In the "Your Location" popup, clicks the "Use My Current Location"
     *       row. There is no separate "Enable" button on the live page: the row
     *       itself (icon + text) is the click target.</li>
     *   <li>Geolocation permission ("Allow while visiting the site") is already
     *       granted at the browser-context level in {@link ZeptoAutomation#open},
     *       so no browser prompt should appear; we dismiss one defensively if it
     *       does.</li>
     *   <li>After the click, polls the header location until it shows a real
     *       address (up to {@value #GEOLOCATION_TIMEOUT_MS} ms) instead of using
     *       a fixed sleep, because the browser geolocation lookup plus
     *       reverse-geocode can take tens of seconds on a cold start.</li>
     * </ol>
     *
     * @return {@code true} if the header location updated to a real address,
     *         {@code false} if the location could not be applied.
     */
    public boolean setLocation() {
        Page page = app.page();
        try {
            // 1. Open the location picker via the header button. Once a location
            //    is set the button shows the address (e.g. "Shantala Nagar")
            //    instead of "Select Location", so target the button element
            //    itself rather than its text.
            Locator locationButton = ZeptoAutomation.firstVisible(
                    page,
                    10_000,
                    "[data-testid=\"user-address\"]",
                    ".VqOIQW_location-eta__button",
                    "header button[aria-haspopup=\"dialog\"]",
                    "button:has-text(\"Select Location\")");
            if (locationButton != null) {
                LOG.info("Clicked header location button (text: '{}').",
                        locationButton.innerText().replace('\n', ' ').trim());
                locationButton.click();
            } else {
                LOG.warn("No visible location control found in header.");
                app.dumpDiagnostics("location-no-button");
                return false;
            }

            // 2. Wait for the "Your Location" popup, then click the
            //    "Use My Current Location" row itself. There is no separate
            //    "Enable" button: the whole row (icon + text) is the click
            //    target that triggers the browser geolocation request.
            Locator popup = ZeptoAutomation.firstVisible(
                    page,
                    15_000,
                    "[data-testid=\"current-location-section\"]",
                    "[data-testid=\"address-modal\"]",
                    "text=Use My Current Location");
            if (popup == null) {
                LOG.warn("'Your Location' popup did not open after clicking the header button.");
                app.dumpDiagnostics("location-no-popup");
                return false;
            }
            Locator row = ZeptoAutomation.firstVisible(
                    page,
                    5_000,
                    "[data-testid=\"current-location-section\"]",
                    "[data-testid=\"current-location-section\"] .cGWaaV",
                    "text=Use My Current Location");
            if (row == null) {
                LOG.warn("'Use My Current Location' row not found inside the popup.");
                app.dumpDiagnostics("location-no-row");
                return false;
            }
            row.click();
            LOG.info("Clicked the 'Use My Current Location' row; waiting for geolocation "
                    + "to resolve (permission is pre-granted at the context level).");
            // A fixed sleep is not enough: the browser geolocation lookup plus
            // Zepto's reverse-geocode can take tens of seconds (macOS Core
            // Location cold start measured ~31s). Poll the header instead and
            // proceed as soon as it shows a real address.
            String resolved = waitForLocationInHeader(page, GEOLOCATION_TIMEOUT_MS);
            if (resolved != null) {
                LOG.info("Geolocation resolved; header now shows '{}'.", resolved);
            } else {
                LOG.warn("Header location did not update within {}s; geolocation may not "
                        + "have resolved.", GEOLOCATION_TIMEOUT_MS / 1000);
            }

            // 3. If the popup is still open, click a confirmation control if one
            //    appears; otherwise close it so it cannot block the next step.
            Locator modal = page.locator("[data-testid=\"address-modal\"][aria-modal=\"true\"]");
            if (modal.count() > 0 && modal.first().isVisible()) {
                Locator confirm = ZeptoAutomation.firstVisible(
                        page,
                        3_000,
                        "[data-testid=\"address-modal\"] button:has-text(\"Confirm\")",
                        "[data-testid=\"address-modal\"] button:has-text(\"Use this location\")",
                        "[data-testid=\"address-modal\"] button:has-text(\"Save\")",
                        "[data-testid=\"address-modal\"] button:has-text(\"Done\")");
                if (confirm != null) {
                    confirm.click();
                    LOG.info("Clicked the location confirmation button.");
                    page.waitForTimeout(2_000);
                } else {
                    LOG.info("Location popup still open with no confirm button; closing it.");
                    page.keyboard().press("Escape");
                    page.waitForTimeout(500);
                    if (modal.first().isVisible()) {
                        page.evaluate("() => document.querySelectorAll("
                                + "'[data-testid=\"address-modal\"]').forEach(el => el.remove())");
                    }
                }
            }

            // 4. Report the location shown in the header after the update.
            page.waitForTimeout(1_000);
            Locator header = ZeptoAutomation.firstVisible(
                    page, 5_000, "[data-testid=\"user-address\"]", "button:has-text(\"Select Location\")");
            if (header != null) {
                String text = header.innerText().replace('\n', ' ').trim();
                LOG.info("Header now shows location: '{}'.", text);
                if (text.equalsIgnoreCase("Select Location") || text.contains("Fetching")) {
                    LOG.warn("Header does not show a resolved address ('{}'); the location "
                            + "may not have been applied. Browser geolocation might have "
                            + "been denied.", text);
                    app.dumpDiagnostics("location-not-applied");
                    return false;
                }
            }

            // Success-path snapshot for reference; logged at INFO, not WARN.
            app.dumpDiagnostics("location", false);
            System.out.println("Location flow complete.");
            return true;
        } catch (TimeoutError e) {
            LOG.warn("Location flow timed out: {}", e.getMessage());
            app.dumpDiagnostics("location-timeout");
            return false;
        } catch (Exception e) {
            LOG.warn("Location flow issue: {}", e.getMessage());
            app.dumpDiagnostics("location-error");
            return false;
        }
    }

    /**
     * Polls the header location control until it shows a real address (anything
     * other than the "Select Location" placeholder and the transient
     * "Fetching..." state shown while the reverse-geocode is still running).
     * Returns the header text as soon as it updates; a fixed sleep cannot work
     * because the browser geolocation lookup plus reverse-geocode can take tens
     * of seconds on a cold Core Location start.
     *
     * @param page      the page whose header shows the location
     * @param timeoutMs maximum time to keep polling, in milliseconds
     * @return the header location text once it changed, or {@code null} if it
     *         never changed within the timeout
     */
    private String waitForLocationInHeader(Page page, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            try {
                Locator header = page.locator("[data-testid=\"user-address\"]").first();
                if (header.isVisible()) {
                    String text = header.innerText().replace('\n', ' ').trim();
                    if (!text.isEmpty()
                            && !text.contains("Select Location")
                            && !text.contains("Fetching")
                            && !text.contains("Loading")) {
                        return text;
                    }
                }
            } catch (Exception ignored) {
                // Page may be mid-render or navigating; keep polling.
            }
            page.waitForTimeout(500);
        }
        return null;
    }

    /** Short description of where the browser currently is, for failure reports. */
    private String pageContext(Page page) {
        try {
            return "url=" + page.url() + ", title='" + page.title() + "'";
        } catch (Exception e) {
            return "page state unavailable";
        }
    }
}