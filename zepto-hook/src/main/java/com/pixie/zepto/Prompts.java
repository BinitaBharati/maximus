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

    /** Waits for the user to confirm something (e.g. OTP sent). */
    public void waitForEnter(String message) throws IOException {
        System.out.print(message);
        System.out.flush();
        reader.readLine();
    }
}