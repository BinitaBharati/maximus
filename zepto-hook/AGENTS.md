# Objective
- You are the headless chrome browser to the web page at http://www.zepto.com/
- You must enable location services on the headless chrome browser.
- You must login to the web application at this site.
- To login, find the element:
    - `<button aria-label="login" type="button">....</button>`
    - You must click this button. A login popup appears.
      - In the popup select country as India. 
      - In the field for "Enter Phone Number" in the same popup, ask the user for his mobile number.
      - Take the input mobile number and pass the value into the field for "Enter Phone Number".
      - Press "Continue".
    - OTP verification screen opens.
      - Ask the user for the OTP sms from Zepto.
      - Take the 6 digit OTP from the user, and fill the OTP digits on the OTP verification screen.
      - You should be successfully logged into zepto if provided OTP is correct.
      - Once successfully logged in, retain the authenticated browser session for further calls.
      - Inform the user about the status of login. ie if login succeeded or failed. If failed, try to give reason for failure.
- Once login is successful, look for the search element identified by:
    - <input class="flex-1 outline-none" autofocus="" aria-autocomplete="both" aria-expanded="false" autocomplete="off" id="_R_dav5ubsnnl3etb_--input" placeholder="Search for over 70,000 products" role="combobox" spellcheck="false" type="text" value="">
    - type "mosur dal" in the search field and return the results.
    - the results should be an array of matching products.
    - products have a description, price, weight, and rating. 
    - weight is like 250g, 500g, 1 kg etc.
    - rating can be `4.2*`, `3.5*` etc.


# Tech Stack
- Use JDK 21.
- Launch headless Chrome using Playwright.
- Keep only minimal dependencies. Do not add any unwanted dependencies.
- Use log4j2 for logging.
- Do not write any test cases.
- Only generate code, and give me command to run the application.
- When I run the application, the headless browser should be launched.
- Login to zepto and search for "mosur dal" and return the results.
