package com.pixie.zepto;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Drives the zepto.com product search.
 *
 * <p>The homepage header carries a search-bar icon ({@code a[data-testid="search-bar-icon"]}
 * with href {@code /search}) instead of an inline input. Clicking it opens the search page
 * whose input has the placeholder "Search for over 70,000 products". Product cards are
 * anchors with {@code data-testid="product-card"}; the name, price and pack size live in
 * slot elements tagged with {@code data-slot-id}. The list is virtualized and rendered
 * inside an inner scroll container, so products are collected incrementally while that
 * container scrolls, merged by product URL.
 */
public class SearchFlow {

  private static final Logger LOG = LogManager.getLogger(SearchFlow.class);

  /** Placeholder of the search input on the search page. */
  private static final String SEARCH_PLACEHOLDER = "Search for over 70,000 products";

  /** Section headers that appear after the matching-products list. */
  private static final String OUT_OF_STOCK_MARKER = "Few items are out of stock";
  private static final String MORE_TO_EXPLORE_MARKER = "More to Explore";

  private final Page page;

  public SearchFlow(Page page) {
    this.page = page;
  }

  /** True when the homepage already carries the search input (header variant). */
  public boolean isSearchInputPresent() {
    Locator input = page.locator("input[placeholder='" + SEARCH_PLACEHOLDER + "']");
    return input.count() > 0 && input.first().isVisible();
  }

  /**
   * Runs a search for the given query and returns every matching product.
   *
   * <p>If the current page does not already carry the search input, the search icon in the
   * header is clicked to open the dedicated search page first. The query is then typed into
   * the combobox input and Enter is pressed.
   */
  public List<Product> search(String query) {
    if (!isSearchInputPresent()) {
      openSearchPage();
    }
    typeQuery(query);
    pressEnter();

    return collectProducts(query);
  }

  /** Clicks the header search icon and waits for the search page input. */
  private void openSearchPage() {
    dismissOverlays();
    Locator searchIcon = page.locator("a[data-testid='search-bar-icon']");
    try {
      searchIcon.first().click(new Locator.ClickOptions().setTimeout(10_000));
    } catch (com.microsoft.playwright.TimeoutError e) {
      // A stray overlay may still intercept pointer events; a force click skips the
      // actionability checks, and the anchor's href still drives the navigation.
      LOG.warn("Click on the search icon was blocked; retrying with a force click.");
      searchIcon.first()
          .click(new Locator.ClickOptions().setTimeout(10_000).setForce(true));
    }
    Locator input = page.locator("input[placeholder='" + SEARCH_PLACEHOLDER + "']");
    try {
      input.first().waitFor(new Locator.WaitForOptions().setTimeout(15_000));
    } catch (com.microsoft.playwright.TimeoutError e) {
      // The search page never appeared — most likely a stale popup (e.g. the location
      // modal from a previous run) is covering the page. Dump the scene, strip every
      // overlay, and retry the icon click once before giving up.
      dumpDiagnostics("search-page-missing");
      dismissOverlays();
      searchIcon.first()
          .click(new Locator.ClickOptions().setTimeout(10_000).setForce(true));
      input.first().waitFor(new Locator.WaitForOptions().setTimeout(15_000));
    }
    LOG.info("Opened the search page.");
  }

  /**
   * Saves a screenshot and HTML snapshot of the current page into the diagnostics
   * directory for debugging, mirroring {@code ZeptoAutomation.dumpDiagnostics}.
   */
  private void dumpDiagnostics(String label) {
    try {
      java.nio.file.Files.createDirectories(ZeptoAutomation.DIAGNOSTICS_DIR);
      String ts = java.time.LocalDateTime.now()
          .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
      java.nio.file.Path shot = ZeptoAutomation.DIAGNOSTICS_DIR.resolve(label + "-" + ts + ".png");
      java.nio.file.Path html = ZeptoAutomation.DIAGNOSTICS_DIR.resolve(label + "-" + ts + ".html");
      page.screenshot(new Page.ScreenshotOptions().setPath(shot).setFullPage(true));
      java.nio.file.Files.writeString(html, page.content());
      LOG.warn("Diagnostics saved: {} and {}", shot, html);
      System.out.println("  Diagnostics saved: " + shot + " and " + html);
    } catch (Exception ex) {
      LOG.warn("Could not save diagnostics: {}", ex.getMessage());
    }
  }

  /**
   * Dismisses any modal overlay that would intercept pointer events.
   *
   * <p>Zepto intermittently renders a modal shell ({@code div#zui-modal-undefined}) that
   * covers the page. This method is defensive and idempotent: when no visible modal is
   * present it does nothing. It tries Escape first, then a close button inside the modal,
   * and finally removes the overlay from the DOM as a last resort.
   */
  private void dismissOverlays() {
    try {
      Locator modal = page.locator("#zui-modal-undefined, div[role='dialog']");
      if (modal.count() == 0 || !modal.first().isVisible()) {
        return; // No modal to close.
      }
      LOG.info("Dismissing a modal overlay that covers the page.");
      page.keyboard().press("Escape");
      ZeptoAutomation.sleep(200, 400);

      if (modal.first().isVisible()) {
        Locator close = modal.first().locator(
            "button[aria-label*='close'], button[aria-label*='Close'], [data-testid*='close']");
        if (close.count() > 0 && close.first().isVisible()) {
          close.first().click(new Locator.ClickOptions().setTimeout(3_000));
        }
      }
      // Last resort: strip the modal shells from the DOM. The location popup
      // (address-modal) is rendered inside #zui-modal-undefined, so both are removed.
      page.evaluate("() => document.querySelectorAll('#zui-modal-undefined, "
          + "[data-testid=\"address-modal\"]').forEach(el => el.remove())");
    } catch (Exception e) {
      LOG.debug("Overlay dismissal found nothing to close.", e);
    }
  }

  /**
   * Types the query into the search input.
   *
   * <p>Uses {@link Locator#fill(String)} after focusing the field, which clears any existing
   * value and dispatches proper input events the React combobox listens to, leaving it in a
   * state where pressing Enter submits the search.
   */
  private void typeQuery(String query) {
    Locator input = page.locator("input[placeholder='" + SEARCH_PLACEHOLDER + "']").first();
    input.click();
    input.fill(query);
    LOG.info("Typed \"{}\" into the search input.", query);
  }

  /** Presses Enter in the search input to submit the query. */
  private void pressEnter() {
    Locator input = page.locator("input[placeholder='" + SEARCH_PLACEHOLDER + "']").first();
    input.press("Enter");
    LOG.info("Pressed Enter to submit the search.");
  }

  /**
   * Scrolls the virtualized list and merges the product cards seen along the way.
   *
   * <p>Zepto renders the results inside an inner scroll container (the window itself barely
   * scrolls), so scrolling is delegated to the largest scrollable element. After each scroll
   * step the visible cards are harvested and merged into a URL-keyed map; the loop ends when
   * the container reports the bottom and no new cards appear for several consecutive rounds,
   * when the "Few items are out of stock" marker section shows up, or when a safety cap is
   * reached.
   */
  private List<Product> collectProducts(String query) {
    Locator cards = page.locator("a[data-testid='product-card']");
    // URL -> card, in first-seen order. Merging keeps duplicates from repeated harvests out.
    Map<String, Product> byUrl = new LinkedHashMap<>();
    int stableRounds = 0;
    final int maxRounds = 200;
    final int stableRoundsNeeded = 3;
    boolean reachedBottom = false;
    boolean hitMarker = false;

    for (int round = 0; round < maxRounds; round++) {
      // Scroll before harvesting so the first screenful is always included even when the
      // container starts at the top.
      reachedBottom = !humanScroll();
      if (reachedBottom) {
        settle();
      }

      int before = byUrl.size();
      harvest(byUrl, cards);
      int added = byUrl.size() - before;
      LOG.debug("Round {}: +{} cards (total {}).", round, added, byUrl.size());

      if (added == 0) {
        stableRounds++;
      } else {
        stableRounds = 0;
      }

      // Only treat a marker section as "reached" when it is actually visible in the
      // viewport. The trailing sections are rendered in the DOM from the start (below
      // the fold), so checking mere presence would abort the loop after the first round.
      if (!hitMarker && markerVisible()) {
        hitMarker = true;
        LOG.info("Reached the '{}' section; the matching-product list is complete.",
            OUT_OF_STOCK_MARKER);
        break;
      }
      if (reachedBottom && stableRounds >= stableRoundsNeeded) {
        LOG.info("Reached the bottom of the list; no new cards for {} rounds.", stableRounds);
        break;
      }
    }

    List<Product> results = new ArrayList<>(byUrl.values());
    // Assign the application-related ids (1, 2, 3, ...) in final output order, after
    // de-duplication and boundary filtering have settled the list.
    int id = 1;
    for (Product p : results) {
      p.setId(id++);
    }
    LOG.info("Search \"{}\" yielded {} products{}.",
        query, results.size(), hitMarker ? " (marker sections excluded)" : "");
    // Capture the finished search page so the marker-section DOM can be inspected
    // whenever the boundary filter misbehaves.
    dumpDiagnostics("search-complete");
    return results;
  }

  /**
   * Scrolls the list's scroll container by roughly one viewport.
   *
   * @return {@code true} if the container moved (more content may follow), {@code false} if it
   *     is already at the bottom.
   */
  private boolean humanScroll() {
    String scrollStep = """
        (() => {
          // Find the largest scrollable element; on the search page this is the results
          // list's inner container, not the window.
          let best = null;
          let bestArea = 0;
          const candidates = [document.scrollingElement, document.documentElement,
                              document.body, ...document.querySelectorAll('*')];
          for (const el of candidates) {
            if (!el) continue;
            const overflowY = getComputedStyle(el).overflowY;
            if (overflowY !== 'auto' && overflowY !== 'scroll') continue;
            if (el.scrollHeight <= el.clientHeight + 1) continue;
            const area = el.clientWidth * el.clientHeight;
            if (area > bestArea) {
              best = el;
              bestArea = area;
            }
          }
          const target = best || document.scrollingElement;
          const before = target.scrollTop;
          target.scrollBy({ top: Math.max(200, Math.floor(target.clientHeight * 0.85)),
                            behavior: 'auto' });
          return target.scrollTop > before + 1;
        })()
        """;
    Object moved = page.evaluate(scrollStep);
    // Randomized pause so the scroll pattern is less robotic.
    ZeptoAutomation.sleep(150, 450);
    return Boolean.TRUE.equals(moved);
  }

  /** Waits until the page stops changing, with a short settle delay. */
  private void settle() {
    try {
      page.waitForLoadState(com.microsoft.playwright.options.LoadState.NETWORKIDLE);
    } catch (Exception ignored) {
      // A busy network is not fatal; the harvest still reflects the current DOM.
    }
    ZeptoAutomation.sleep(300, 700);
  }

  /**
   * Reads the currently visible cards into {@code byUrl}, keyed by product URL.
   *
   * <p>Cards that appear after the first trailing marker heading ("Few items are out of stock"
   * or "More to Explore") in document order are skipped; those belong to the out-of-stock or
   * "More to Explore" sections and are not part of the matching-product list.
   *
   * <p>The marker sections render late in the scroll, so an earlier harvest round may already
   * have stored trailing cards. Once the cut set is known, stored entries that sit after the
   * marker are evicted from {@code byUrl} as well.
   */
  private void harvest(Map<String, Product> byUrl, Locator cards) {
    java.util.Set<String> afterMarker = urlsAfterFirstMarker();
    if (!afterMarker.isEmpty()) {
      int evicted = 0;
      var keys = byUrl.keySet().iterator();
      while (keys.hasNext()) {
        if (afterMarker.contains(keys.next())) {
          keys.remove();
          evicted++;
        }
      }
      if (evicted > 0) {
        LOG.debug(
            "Harvest: evicted {} previously stored card(s) that sit after the first marker heading.",
            evicted);
      }
    }
    int count = cards.count();
    int skipped = 0;
    for (int i = 0; i < count; i++) {
      Locator card = cards.nth(i);
      String url = card.getAttribute("href");
      if (url == null || url.isBlank()) {
        continue;
      }
      if (byUrl.containsKey(url)) {
        continue;
      }
      if (afterMarker.contains(url)) {
        skipped++;
        continue;
      }
      byUrl.put(url, readCard(card, url));
    }
    if (skipped > 0) {
      LOG.debug("Harvest: skipped {} card(s) after the first marker heading.", skipped);
    }
  }

  /**
   * Extracts url, name, price, pack size (weight) and rating from a product card.
   *
   * <p>The url is the {@code href} of the {@code data-testid="product-card"} anchor (e.g.
   * "/pn/mysore-sandal-bathing-soap/pvid/..."), passed in from the harvest loop. The name,
   * price, pack size and rating come from slot elements tagged with their {@code data-slot-id}.
   * The rating slot renders an SVG star (no text) followed by the numeric rating and the rating
   * count in parentheses (e.g. {@code 4.5(320)}); cards without a rating simply carry
   * {@code null}.
   */
  private Product readCard(Locator card, String url) {
    String name = slotText(card, "ProductName");
    String price = currentPrice(card);
    String weight = slotText(card, "PackSize");

    String rating = extractRating(slotText(card, "RatingInformation"));

    return new Product(url, name, price, weight, rating);
  }

  /** Returns the trimmed text of the slot with the given {@code data-slot-id}, or null. */
  private static String slotText(Locator card, String slotId) {
    Locator slot = card.locator("[data-slot-id='" + slotId + "']");
    if (slot.count() == 0) {
      return null;
    }
    String text = slot.first().innerText();
    return text == null || text.isBlank() ? null : text.trim();
  }

  /**
   * Returns the current (discounted) price of a product card.
   *
   * <p>The {@code EdlpPrice} slot renders two spans for discounted items: the current price
   * first, then the strikethrough original price (e.g. {@code ₹63} and {@code ₹79}). The
   * obfuscated span class names are unreliable, so the first span is taken by position, which
   * is always the current price. Items without a discount render a single span. Falls back to
   * the first line of the slot text when no spans are present.
   */
  private static String currentPrice(Locator card) {
    Locator slot = card.locator("[data-slot-id='EdlpPrice']");
    if (slot.count() == 0) {
      return null;
    }
    Locator first = slot.first();
    Locator span = first.locator("span").first();
    String text;
    if (span.count() > 0) {
      text = span.innerText();
    } else {
      String slotText = first.innerText();
      if (slotText == null) {
        return null;
      }
      // No spans: take the first line so a stray second value never leaks in.
      int newline = slotText.indexOf('\n');
      text = newline >= 0 ? slotText.substring(0, newline) : slotText;
    }
    return text == null || text.isBlank() ? null : text.trim();
  }

  /**
   * Pulls the numeric rating out of the {@code RatingInformation} slot text.
   *
   * <p>The slot text looks like {@code 4.5(320)} or {@code 5(23.2k)}: the leading number is the
   * rating (integer or one decimal place) and the trailing parenthesized value is the rating
   * count, which is ignored. Optional trailing star glyphs are accepted for leniency. Returns
   * {@code null} when the slot is missing or carries no leading number.
   */
  private static String extractRating(String ratingText) {
    if (ratingText == null) {
      return null;
    }
    java.util.regex.Matcher m =
        java.util.regex.Pattern.compile("^\\s*(\\d+(?:\\.\\d+)?)\\s*[*★⭐]?").matcher(ratingText);
    return m.find() ? m.group(1) : null;
  }

  /**
   * Collects the hrefs of every product card that sits AFTER the first trailing marker heading
   * ("Few items are out of stock" or "More to Explore") in document order.
   *
   * <p>The marker sections are not nested inside the results list: the out-of-stock cards are
   * siblings of their heading widget, and the "More to Explore" grid is the next sibling widget
   * after its heading widget. Ancestor/sibling walking therefore cannot tell them apart, but a
   * document-position comparison can: everything after the earliest marker in document order
   * belongs to a trailing section and must be excluded.
   *
   * @return the set of card hrefs to skip; empty when no marker heading is present yet.
   */
  private java.util.Set<String> urlsAfterFirstMarker() {
    try {
      // The marker texts are compile-time constants without quotes, so inlining them is safe.
      String script =
          """
          () => {
            const markers = ['%s', '%s'];
            // First marker text node in document order.
            const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
            let firstMarker = null;
            while (walker.nextNode()) {
              const t = walker.currentNode.textContent.trim();
              if (markers.some((m) => t === m || t.startsWith(m))) {
                firstMarker = walker.currentNode;
                break;
              }
            }
            if (!firstMarker) return null;
            const hrefs = [];
            for (const card of document.querySelectorAll("a[data-testid='product-card']")) {
              // FOLLOWING bit set => the card comes after the marker.
              if (firstMarker.compareDocumentPosition(card) & Node.DOCUMENT_POSITION_FOLLOWING) {
                const href = card.getAttribute("href");
                if (href) hrefs.push(href);
              }
            }
            return hrefs;
          }
          """
              .formatted(OUT_OF_STOCK_MARKER, MORE_TO_EXPLORE_MARKER);
      Object result = page.evaluate(script);
      if (result == null) {
        LOG.debug("Marker cut: no marker heading in the DOM yet; keeping all cards.");
        return java.util.Collections.emptySet();
      }
      @SuppressWarnings("unchecked")
      List<String> after = (List<String>) result;
      LOG.debug("Marker cut: {} card href(s) sit after the first marker heading.", after.size());
      return new java.util.HashSet<>(after);
    } catch (Exception e) {
      LOG.debug("Marker-position check failed; treating all cards as matches.", e);
      return java.util.Collections.emptySet();
    }
  }

  /**
   * True when a trailing marker section is inside the scroll container's visible region.
   *
   * <p>Playwright's {@code isVisible()} is not enough here: the marker sections are rendered
   * in the DOM from the start, below the fold of the inner scroll container, and still count
   * as "visible" to Playwright. This check compares the marker's bounding rect against the
   * visible rect of the largest scrollable element (the results list), so it only reports
   * true once the user has actually scrolled down to the end of the matching list.
   */
  private boolean markerVisible() {
    String check = """
        (() => {
          const markers = ['Few items are out of stock', 'More to Explore'];
          // Visible region = largest scrollable element's rect, else the window viewport.
          let region = null;
          let bestArea = 0;
          const candidates = [document.scrollingElement, document.documentElement,
                              document.body, ...document.querySelectorAll('*')];
          for (const el of candidates) {
            if (!el) continue;
            const overflowY = getComputedStyle(el).overflowY;
            if (overflowY !== 'auto' && overflowY !== 'scroll') continue;
            if (el.scrollHeight <= el.clientHeight + 1) continue;
            const area = el.clientWidth * el.clientHeight;
            if (area > bestArea) {
              region = el.getBoundingClientRect();
              bestArea = area;
            }
          }
          if (!region) {
            region = { top: 0, bottom: window.innerHeight };
          }
          const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
          let node;
          while ((node = walker.nextNode())) {
            const t = (node.textContent || '').trim();
            if (!markers.some(m => t.includes(m))) continue;
            const parent = node.parentElement;
            if (!parent) continue;
            const rect = parent.getBoundingClientRect();
            if (rect.width === 0 && rect.height === 0) continue;
            // Intersect with the visible region?
            if (rect.top < region.bottom && rect.bottom > region.top) {
              return true;
            }
          }
          return false;
        })()
        """;
    try {
      return Boolean.TRUE.equals(page.evaluate(check));
    } catch (Exception e) {
      LOG.debug("Marker visibility check failed; continuing the scroll loop.", e);
      return false;
    }
  }
}