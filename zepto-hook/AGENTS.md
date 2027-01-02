# Objective
- You are the headless chrome browser to the web page at http://www.zepto.com/.
- You must do everything to pretend to be a human browsing the website.
- If WAF is presented to ypu in any form, you must pass it.
- Also, print on the console about any WAF you are presented with, so that, I can help you to understand how to pass through.
- You must enable location services on the headless Chrome browser.
- Configure the headless browser to use the same geographical location as my regular (headed) Chrome browser, including latitude, longitude and timezone. 
- Grant the website permission to access the browser's geolocation.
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
- Once login is successful, check if location is set within Zepto.
    - If "Select Location" drop down is visible, click it.
    - "Your Location" pop up appears.
    - In the popup, under "Use My Current Location", click Enable. Enable button is given by `<button class="cpG2SV cVzWKq cimLEg">Enable</button>`
    - You may get a browser popup asking permission about allowing zepto.com to know the user's location.
    - Select "Allow while visiting the site".
- look for the search element identified by:
    - <input class="flex-1 outline-none" autofocus="" aria-autocomplete="both" aria-expanded="false" autocomplete="off" id="_R_dav5ubsnnl3etb_--input" placeholder="Search for over 70,000 products" role="combobox" spellcheck="false" type="text" value="">
    - expect the search query text from the user. 
    - once user sends the search query text, copy that input text in the search field press enter.
    - the results should be an array of matching products.
    - each matching product is under an anchor tag with the attribute `data-testid=product-card` and also a very important `href` attribute pointing to the link of the matched product. 
      Sample : `<a data-testid="product-card" href="/pn/mysore-sandal-bathing-soap/pvid/8779f256-2131-482c-bd15-91646c733952"></a>`
    - all the matching products shown in the page should be returned in the result.
    - vertical scroll bar appears on the page in headful mode. To see entire product list, I use the scroll bars. Do something similar in headless mode.
    - right after the end of the matching product list, you may have a "Few items are out of stock" section and a "More to Explore" section.
    - products have an id, url, description, price, weight, and rating. 
    - id should be a simple application related unique number, it can be simple numbers like 1,2,3 etc
    - url should be picked from the href attribute value of the product anchor discussed above.
    - weight is like 250g, 500g, 1 kg etc.
    - rating can be `4.2*`, `3.5*` etc.
    - you will see two values for price. Sample html entries given below:
        - `<span class="cx3iWL">₹79</span>` -> Ignore this, as it's not the current price.
        - `<span class="cptQT7">₹63</span>` -> Consider this, as this is the current discounted price.
- build the user's cart by adding a searched item to user's cart.
  - Expect the searched product's url and the quantity as input.
  - The product url is a href to the product within zepto, so construct the full url from the href and navigate to the constructed url in headless chrome.
  - Once you are in the product page, there would be a button named "Add to Cart". 
    Sample button html : `<button aria-label="Increase quantity by one" class="_7-_xuW_add-to-cart-notify__add-button" data-hidden="false">Add to Cart</button>`
  - Click the "Add to Cart" button to add item to the logged-in user's cart.
  - Once, one quantity of the product is added to the cart, the "Add to Cart" text in button disappears, and changes to below:
    - A "-" which can be clicked to remove one quantity of the added product.
      Represented by html element: `<button aria-label="Decrease quantity by one" class="_7-_xuW_add-to-cart-notify__quantity-button"><i class="caoewY" role="presentation" tabindex="0" style="width: 16px; height: 16px; background-color: rgb(255, 255, 255); mask-image: url(&quot;https://cdn.zeptonow.com/web-static-assets-prod/logan-icons/atc-minus.svg&quot;);"></i></button>`
    - A "+" which can be clicked to add one quantity of the added product.
      Represented by html element: `<button aria-label="Increase quantity by one" class="_7-_xuW_add-to-cart-notify__quantity-button"><i class="caoewY" role="presentation" tabindex="0" style="width: 16px; height: 16px; background-color: rgb(255, 255, 255); mask-image: url(&quot;https://cdn.zeptonow.com/web-static-assets-prod/logan-icons/atc-add.svg&quot;);"></i></button>`
    - You can click the `+` and `-` button to add/remove required quantities of the product. 
- Get bill summary for all added items in cart.
  - The cart is represented by the html element: `<button aria-label="Cart" class="relative flex flex-col items-center gap-y-1" data-testid="cart-btn"><svg color="#000000" fill="none" height="24" viewBox="0 0 24 24" width="24" xmlns="http://www.w3.org/2000/svg"><path d="M10.5586 22C11.387 22 12.0586 21.317 12.0586 20.4746C12.0586 19.6321 11.387 18.9492 10.5586 18.9492C9.73017 18.9492 9.05859 19.6321 9.05859 20.4746C9.05859 21.317 9.73017 22 10.5586 22Z" fill="#000000"></path><path d="M17.6177 22C18.4461 22 19.1177 21.317 19.1177 20.4746C19.1177 19.6321 18.4461 18.9492 17.6177 18.9492C16.7892 18.9492 16.1177 19.6321 16.1177 20.4746C16.1177 21.317 16.7892 22 17.6177 22Z" fill="#000000"></path><path d="M2 2.06277C3.76471 2.0629 4.94118 1.4978 6.11765 3.75768M6.11765 3.75768H19.2461C20.6051 3.75768 21.5684 5.0841 21.1479 6.37649L19.5082 11.416C19.2402 12.2397 18.4725 12.7972 17.6064 12.7972H9.05882M6.11765 3.75768L9.05882 12.7972M20.8235 16.752H9.27151C8.17943 16.752 7.29412 15.8667 7.29412 14.7746V14.5619C7.29412 13.5873 8.0842 12.7972 9.05882 12.7972V12.7972" stroke="#000000" stroke-linecap="round" stroke-width="1.8"></path></svg><span class="text-sm" style="color: rgb(0, 0, 0);">Cart</span><span class="absolute -top-2 -right-2"><span class="relative flex h-4 w-4"><span class="absolute inline-flex h-full w-full rounded-full p-2.5 opacity-75 bg-skin-primary-violet animate-ping-short"></span><span class="relative inline-flex h-4 w-4 items-center justify-center rounded-full p-2.5 text-[10px] text-white bg-skin-primary-violet" data-testid="cart-items-number">2</span></span></span></button>`
  - On clicking the cart, Cart modal dialogue opens.
  - Go to the section titled "Bill Summary". The summary has details like `Item Total`, `Delivery Fee`, `Handling Fee` and `To Pay`
  - Return the bill summary details as output.

# Methods
- login
  - input: 
    - mobile number
  - output: 
    - in case of success return "OK"
    - in case of success return "FAILED. <reason for failure>".
  - functionality:
    - user will be asked to provide the OTP received in the input mobile number while the login method executes.
    - once login is successful, the logged-in session should be maintained across all subsequent methods.
- search for products
  - input:
    - search text relevant to a product zepto is selling. search text can be like "mosur dal", "toothpaste" etc.
    - user can search for only one type of product at a time. ie search for "mosur dal" and "toothpaste" has to be 2 separate method calls.
  - output: a list of products matching the search text. Each product has the below attributes:
    - id
    - url
    - description
    - price
    - weight
    - rating
- build cart -> adds product to cart. only one product can be added to cart at a time.
  - input: 
    - product url
    - product quantity 
  - output:
    - in case of success return "OK"
    - in case of success return "FAILED. <reason for failure>".
- get bill summary
  - input: N/A. No specific input required.
  - output: returns the bill summary for all the products added to the cart. Bill summary contains below fields:
    - `Item Total`
    - `Delivery Fee`
    - `Handling Fee`
    - `To Pay`
- All the above methods should be exposed in a common class. Later this class will be used to expose tools to LLM.

# Tech Stack
- Use JDK 21.
- Launch headless Chrome using Playwright.
- Keep only minimal dependencies. Do not add any unwanted dependencies.
- Use log4j2 for logging.
- Do not write any test cases.
- Only generate code, and give me command to run the application.
- When I run the application, the headless browser should be launched.
- The below flow should be orchestrated to test the application.
  1) Login to zepto.
  2) Ask user for the product he wants to search on zepto. The input can be a text like "mosur dal".
  3) Show the search results for the search text. 
  4) Ask user if he would like to add any of the listed product in search results to his cart.
  5) If user replies in affirmation, ask user to input the product url and the desired quantity of the product. 
  6) Add the input product and quantity to the user's cart.
  7) Ask user if he would like to check out the cart or if he wants to browse for more products.
    - If user wants to browse more products, repeat steps 2 to 7.
    - If user wants to check out, then return the bill summary.
 
