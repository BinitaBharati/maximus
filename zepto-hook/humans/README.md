# Objective
- This file is intended for human consumption, agents stay away!!

# Prerequisite: Google Chrome
- The app launches the SYSTEM-installed Google Chrome (Playwright channel "chrome"), not the bundled Chromium.
- This is required for real geolocation: macOS does not grant location access to Playwright's bundled Chromium, so "Use My Current Location" would time out. System Chrome resolves the real device location in both headless and headful mode.

# Build
- mvn -q -pl zepto-hook package -DskipTests

# Run
- java -jar zepto-hook/target/zepto-hook-1.0-SNAPSHOT-jar-with-dependencies.jar
- The JSON array of products is printed on stdout; logs go to stderr.
- On the first run you will be asked (on the terminal) for your phone number and the 6-digit OTP from Zepto. The authenticated session is saved under ~/.zepto-hook so later runs skip login.
- To capture the results to a file: java -jar zepto-hook/target/zepto-hook-1.0-SNAPSHOT-jar-with-dependencies.jar > results.json
- JVM options (-D...) must come BEFORE -jar, e.g. java -Dzepto.log.level=debug -jar zepto-hook/target/zepto-hook-1.0-SNAPSHOT-jar-with-dependencies.jar
- For verbose troubleshooting: -Dzepto.log.level=debug (before -jar)
- To watch the browser in a visible window: --debug as a program argument (works in any position), or -Ddebug=true before -jar.

