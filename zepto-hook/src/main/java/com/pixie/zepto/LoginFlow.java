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
     * Runs the login flow. Assumes {@code app.open(BASE_URL)} has already been called.
     */
    public Result login() {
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
            String phone = prompts.readPhone();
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

    /** Short description of where the browser currently is, for failure reports. */
    private String pageContext(Page page) {
        try {
            return "url=" + page.url() + ", title='" + page.title() + "'";
        } catch (Exception e) {
            return "page state unavailable";
        }
    }
}