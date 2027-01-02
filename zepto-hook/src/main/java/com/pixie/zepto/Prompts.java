package com.pixie.zepto;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Reads the phone number and OTP interactively from stdin.
 */
public final class Prompts {

    private static final Logger LOG = LogManager.getLogger(Prompts.class);

    private final BufferedReader reader;

    public Prompts() {
        this.reader = new BufferedReader(new InputStreamReader(System.in));
    }

    /**
     * Prompts until the user enters a 10-digit Indian phone number.
     */
    public String readPhone() throws IOException {
        while (true) {
            System.out.print("Enter your phone number (10 digits): ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("stdin closed while reading phone number");
            }
            String digits = line.trim().replaceAll("[^0-9]", "");
            if (digits.matches("[6-9]\\d{9}")) {
                return digits;
            }
            System.out.println("  -> Please enter a valid 10-digit Indian mobile number.");
        }
    }

    /**
     * Prompts until the user enters a 6-digit OTP.
     */
    public String readOtp() throws IOException {
        while (true) {
            System.out.print("Enter the 6-digit OTP: ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("stdin closed while reading OTP");
            }
            String digits = line.trim().replaceAll("[^0-9]", "");
            if (digits.length() == 6) {
                return digits;
            }
            System.out.println("  -> Please enter the 6-digit OTP.");
        }
    }

    /**
     * Prompts the user for the product search query text.
     */
    public String readSearchQuery() throws IOException {
        while (true) {
            System.out.print("Enter the search query (e.g. mosur dal): ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("stdin closed while reading search query");
            }
            String query = line.trim();
            if (!query.isEmpty()) {
                return query;
            }
            System.out.println("  -> Please enter a non-empty search query.");
        }
    }

    /**
     * Asks a yes/no question; returns true for an affirmative reply.
     */
    public boolean readYesNo(String question) throws IOException {
        while (true) {
            System.out.print(question + " (y/n): ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("stdin closed while reading yes/no answer");
            }
            String answer = line.trim().toLowerCase();
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no")) {
                return false;
            }
            System.out.println("  -> Please answer 'y' or 'n'.");
        }
    }

    /**
     * Prompts for the product URL (the href of a product from the search
     * results). Relative hrefs such as "/pn/..." are accepted as-is.
     */
    public String readProductUrl() throws IOException {
        while (true) {
            System.out.print("Enter the product url (href from the search results): ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("stdin closed while reading product url");
            }
            String url = line.trim();
            if (!url.isEmpty()) {
                return url;
            }
            System.out.println("  -> Please enter a non-empty product url.");
        }
    }

    /**
     * Prompts until the user enters a quantity of at least 1.
     */
    public int readQuantity() throws IOException {
        while (true) {
            System.out.print("Enter the quantity (1 or more): ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("stdin closed while reading quantity");
            }
            try {
                int quantity = Integer.parseInt(line.trim());
                if (quantity >= 1) {
                    return quantity;
                }
            } catch (NumberFormatException ignored) {
                // fall through to the re-prompt below
            }
            System.out.println("  -> Please enter a whole number greater than zero.");
        }
    }

    /**
     * Asks whether to check out or browse for more products.
     *
     * @return true to check out (show the bill summary), false to browse more.
     */
    public boolean readCheckoutOrBrowse() throws IOException {
        while (true) {
            System.out.print("Check out the cart, or browse more products? (c)heckout / (b)rowse: ");
            System.out.flush();
            String line = reader.readLine();
            if (line == null) {
                throw new IOException("stdin closed while reading checkout/browse choice");
            }
            String answer = line.trim().toLowerCase();
            if (answer.equals("c") || answer.equals("checkout") || answer.equals("check out")) {
                return true;
            }
            if (answer.equals("b") || answer.equals("browse")) {
                return false;
            }
            System.out.println("  -> Please answer 'c' (checkout) or 'b' (browse more).");
        }
    }

    /** Waits for the user to confirm something (e.g. OTP sent). */
    public void waitForEnter(String message) throws IOException {
        System.out.print(message);
        System.out.flush();
        reader.readLine();
    }
}