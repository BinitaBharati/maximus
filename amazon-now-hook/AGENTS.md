# Objective
- You are the headless chrome browser to the web page at https://www.amazon.in/tez/browse.
- You must do everything to pretend to be a human browsing the website.
- If WAF is presented to you in any form, you must pass it.
- Also, print on the console about any WAF you are presented with, so that, I can help you to understand how to pass through.
- The first time you access the website, you will be led to a login page. 
- You must wait for the login page to appear. The url will change to https://www.amazon.in/ap/signin/...
- Login to the website:
    - In the login page, you will see a h1 element titled "Sign in or create account".
    - Find the text box where you can copy the email id taken from the user as input.
    - The text box is represented by element `<input type="text" id="ap_email_login" autocomplete="username webauthn" name="email"...>`
    - In this text box, you must fill the email id of the user. (email id will be provided by the user as input).
    - Click on "Continue" represented by `<input class="a-button-input" type="submit" aria-labelledby="continue-announce">`.
    - A new page will load where you have to fill the password given by the user.
    - This new page url will be like https://www.amazon.in/ax/claim?....
    - You must wait for the above password page to appear.
    - In the password page, fill the password that you received from the user in the html element given by `<input type="password" maxlength="1024" id="ap_password"....>`
    - Click on "Sign in" button represented by `<input id="signInSubmit" class="a-button-input" type="submit"...>`
    - After sign in is successful, you will be led to the home page represented by url https://www.amazon.in/tez/browse.
    - Wait for the home page to appear.
    - Once the home page appears, you will see another pop up regarding location.
    - This location pp up contains a p element titled "We are unable to load your saved addresses".
      `<p color="primary" weight="bold" lineheight="small" class="sc-2a1d3b03-0 inQEuJ">We are unable to load your saved addresses</p>`
    - Click on the "Add new address" button given by: `<button role="button" aria-label="Add new address" data-csa-c-type="button" data-csa-c-slot-id="AddressBottomsheet" data-csa-c-content-id="AddressSelectionBottomsheet" data-csa-c-address-id="560049" data-csa-c-servicability="false" data-csa-c-location-status="UNABLE_TO_LOAD_SAVED_ADDRESSES" data-csa-c-interaction-events="click" class="sc-ff70bf4a-0 sc-e76c0c7c-3 cYbTCw ggtIWj" data-csa-c-id="3f0hqk-6u98rh-jixjr4-qlraf1"><span>+</span>Add new address</button>`.
    - A new dialogue appears containing <p>. `<button role="button" aria-label="Add new address" data-csa-c-type="button" data-csa-c-slot-id="AddressBottomsheet" data-csa-c-content-id="AddressSelectionBottomsheet" data-csa-c-address-id="560049" data-csa-c-servicability="false" data-csa-c-location-status="UNABLE_TO_LOAD_SAVED_ADDRESSES" data-csa-c-interaction-events="click" class="sc-ff70bf4a-0 sc-e76c0c7c-3 cYbTCw ggtIWj" data-csa-c-id="3f0hqk-6u98rh-jixjr4-qlraf1"><span>+</span>Add new address</button>`.
    - Fill the "House, Flat, Block Number" given by the user in the element represented by `<input id="addressLine1" maxlength="60" required="" aria-invalid="false" aria-required="true" class="sc-f4b1ec8e-4 kDvwei" type="text" value="no 83" name="addressLine1">`.
    - Fill the "Area, Street, Sector" given by the user in the element represented by `<input id="addressLine1" maxlength="60" required="" aria-invalid="false" aria-required="true" class="sc-f4b1ec8e-4 kDvwei" type="text" value="no 83" name="addressLine1">`.
    - Fill the "Pincode" value given by the user in the element given by : <input id="postalCode" maxlength="6" placeholder="6 digits [0-9] PIN code" required="" aria-invalid="true" aria-required="true" class="sc-f4b1ec8e-4 bGVDd" type="number" value="" name="postalCode" aria-describedby="postalCode-error">
    - Fill the "Town/City" given by the user in the element given by `<input id="city" maxlength="50" required="" aria-invalid="false" aria-required="true" class="sc-f4b1ec8e-4 kDvwei" type="text" value="BENGALURU" name="city">`.
    - Fill the "State" given by the user in the element given by `<input id="stateOrRegion" maxlength="50" required="" aria-invalid="true" aria-required="true" class="sc-f4b1ec8e-4 bGVDd" type="text" value="" name="stateOrRegion" aria-describedby="stateOrRegion-error">`
    - Fill the "Full name" given by the user in the element given by `<input id="fullName" maxlength="50" required="" aria-invalid="true" aria-required="true" class="sc-f4b1ec8e-4 bGVDd" type="text" value="" name="fullName" aria-describedby="fullName-error">`.
    - Fill the "Mobile number" given by the user in the element given by `<input id="phoneNumber" maxlength="10" required="" aria-describedby="phoneNumber-error" aria-invalid="true" aria-required="true" class="sc-f4b1ec8e-4 bGVDd" type="tel" value="" name="phoneNumber">`.
    - Once all the mandatory details are filled, the "Save Address" button will be enabled. It is represented by `<button role="button" aria-label="Save Address" aria-busy="false" type="submit" live="polite" data-csa-c-type="button" data-csa-c-slot-id="AddressForm" data-csa-c-content-id="AddressFormSaveUpdate" data-csa-c-interaction-events="click" data-csa-c-addressflow="ADD_ADDRESS" class="sc-ff70bf4a-0 sc-1f20f77e-0 sc-e45f9df8-0 sc-1a8775f3-3 cYbTCw livTBq ipkYSX gHywOx" data-csa-c-id="6o2ntw-l3ulec-toaqb8-7xltkk" disabled="" aria-disabled="true" tabindex="-1">Save Address</button>`.
    - When the "Save Address" button is enabled, `aria-disabled` attribute will become false.
    - Click on "Save Address" button.
    - A new popup appears. This pop will contain the p element given by `<p color="tertiary" class="sc-2a1d3b03-0 idRrox">Suggested Address:</p>`
    - Click on the button element titled "Accept Changes". It is represented by : `<button role="button" data-csa-c-type="button" data-csa-c-slot-id="AddressValidationSuggestionModal" data-csa-c-content-id="AcceptChanges" data-csa-c-interaction-events="click" class="sc-ff70bf4a-0 sc-1f20f77e-0 sc-e45f9df8-0 cYbTCw dSBsK ipkYSX" data-csa-c-id="cayf7-mpudlj-m9orvx-4tp1u8"><p weight="bold" class="sc-2a1d3b03-0 fNuGyr">Accept Changes</p></button>`.
    - Wait till the search element appears on the same page. It is given by `<input type="search" placeholder="" role="searchbox" aria-label="Search" data-testid="search-input"...>`
    - This completes our login flow. You must save this session across all other operations that user wants to perform on the website.
- Search for products. In the logged in web site, copy the product given by the user in the search text represented by 
    - look for the search element identified by: `<input placeholder="" role="searchbox" aria-label="Search" data-testid="search-input"...>`.
    - click on the search element.
    - on click, the search element gets updated to `<input placeholder="" maxlength="30" role="searchbox" aria-label="Search" data-testid="search-input" autocomplete="off" autocorrect="off" tabindex="-1" enterkeyhint="search" inputmode="search">`
    - copy the product name user gave into the search element, and press enter.
    - Wait till search results appear. How will you identify search results appeared?
    - On successful search, you will see a <p> element labeled "Showing results for '<search string>'".
    - If you do not see any <p> element labeled "Showing results for..", then the search text was invalid, and no products exists for the search.
    - You need to double check that teh web site really took your input search text to execute the search.
    - You can verify this by checking "Showing results for '<search string>'". The <search string> should be same as what user entered.
    - If the search string is not the same, you will find another button appearing right below the "Showing results for..".
    - The button is represented by "<button role="button" class="sc-ff70bf4a-0 sc-cbea0eb3-5 cYbTCw iLZQqn">Search instead for '<exact search text provided by user>'</button>".
    - You can click on this "Search instead for " button to do exact search as user gave.
    - In case, when search has already been invoked with the exact search text, you will not see the "Search instead for..".
    - Return the entire list of matching products that are visible in the search results.
    - Each search result contains the product description, weight and price.
    - you may see two values for price, the original that will be struck out and the discounted price.
    - you must only return teh discounted price which is the current price.
- 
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
 
