# Adding or fixing a source

Sources live in `scraper/src/main/java/my/noveldokusha/scraper/sources/` and are
registered in `Scraper.kt`. Every source is a plain HTML scraper on top of
`NetworkClient`; there is no JavaScript engine, so a site must be server
rendered (or have a JSON API) to be a good fit.

## Audit log

Last live audit: 2026-12-24. Catalogs, book pages and chapters were probed from
this machine (and cross-checked with public HTTP checks when the local network
was the suspect). What changed:

- **Removed in 2.4.2 — Light Novel World (`lightnovelworld.com`) migrated:** the
  domain now serves a notice that it has migrated entirely to
  `novelcodex.com`, which states it is a tracking site and does not host novel
  chapters. There is no readable catalog left, so the source file, string,
  fixture tests and Android catalog test were removed.
- **Cloudflare note (2026-12-24):** Novel Updates, NovelHall, Scribble Hub and
  Re:Library are live but Cloudflare-challenged from some networks. When
  Cloudflare returns an explicit "Sorry, you have been blocked" WAF page the
  verification window now closes immediately with a network/VPN hint instead
  of waiting 45 seconds. Cancelling a request (for example Stop in source
  health) also closes its verification window.
- **Removed in 2.3.8 — domains parked at ParkLogic (no content):** 1stKissNovel
  (`1stkissnovel.org`), BestLightNovel (`bestlightnovel.com`), Box Novel
  (`boxnovel.com`) and Korean Novels MTL (`koreanmtl.online`) all serve the
  same JS redirect page to `router.parklogic.com`. **Wuxia** (`wuxia.blog`)
  redirects to a dead `ww38.wuxia.blog` host. Their source files, strings and
  fixtures were removed.
- **Cloudflare-protected catalogs in 2.3.8:** Royal Road, Novel Updates,
  Light Novel World, NovelHall, Scribble Hub and WuxiaSpot are live but
  challenged (managed or interactive challenge). The invisible WebView used
  before timed out, so challenges now open an interactive verification screen
  that closes once `cf_clearance` is present. The catalogs reported OK from
  the device (Light Novel Translations, Read Novel Full, Wuxia World,
  WuxiaWorld EU) and WuxiaSpot's live markup are unchanged.

- **Added in 2.4.0 — English sources:** **Free Web Novel**
  (`freewebnovel.com`, `/sort/latest-release/{page}` catalog, AJAX chapter
  list, `#article` reader), **Novel Phoenix** (`novelphoenix.com`, `rel=next`
  search pagination, `<option>` chapter pages), **Re:Library**
  (`re-library.com`, WordPress search restricted to `/translations|originals/`
  hubs) and **Dragonholic** (`dragonholictranslations.com`, `/api/search` and
  `/api/chapters` JSON endpoints, `.chapter-content` reader). Each has offline
  fixtures in `SourceParsingTest` and a `SourcesCatalogTest` entry.

- **Wuxia World** was rebuilt on Next.js. Rewritten for `/novels-list`
  (`?search=` for search), `/novel/<slug>`, `/novel/<slug>/chapters` for the
  table of contents (paginated, 50 chapters per page) and
  `article.chapter-content .content-rendered` for text. Covered by fixtures.
- **WuxiaWorld EU** needed no changes: `#synopsis-text`,
  `ol[aria-label="Chapters of <title>"]`, `h1.reader-title` and
  `#chapter-content` all still match the live pages.
- **Light Novels Translations** uses a new catalog card
  (`.wrap_item_content h3 a`), a `.text_story` reader, and volume-paginated
  chapter lists. The source now walks `section.lnt-volume` and
  `lnt_volume`/`lnt_page` so the TOC is complete instead of stopping after the
  first inline volume.
- **Removed in 2.3.7 — English-only catalogs:** Indo Webnovel, Baca Lightnovel,
  Sakura Novel and Meio Novel were dropped because their content is Indonesian.
  This fork only ships English-language novel sources; new sources must declare
  `LanguageCode.ENGLISH` (or no language for the local source).
- **Removed** because the site is gone or unreachable everywhere:
  Novelku, Saikai, MoreNovel, Read Light Novel (parked domain), WbNovel (HTTP
  500 on every page), NovelBin (HTTP 503) and MTLNovel (connection timeout).
  The unregistered `AT` stub was deleted too.

Sites that answer with Cloudflare/JS challenges were not dropped: the app's
Cloudflare interceptor can solve those in a WebView. They stay listed but their
selectors cannot be re-verified from this network; keep that in mind when they
fail.

## Checklist

1. **Pick a source that is actually reachable without JS.** Open the catalog,
   a series page and a chapter in a normal browser with JS disabled. If the
   content is not there, skip it (or use the site's API).
2. **Extend `SourceInterface.Catalog`.** `getCatalogList`, `getCatalogSearch`
   and `getChapterList` are mandatory; cover and description have defaults.
3. **Always wrap network work in `tryConnect { }`** and switch to
   `Dispatchers.Default`. That converts exceptions into `Response.Error`
   instead of crashing the screen.
4. **Never use `!!` on a selector.** A site change should produce an empty
   result or a clear error, not a `NullPointerException`.
5. **Prefer `AdaptiveSelectors`** over `doc.selectFirst` for content that is
   likely to change. It keeps a per-key fallback list and remembers which
   selector worked, so a redesign degrades to the next selector instead of
   breaking the source:

   ```kotlin
   AdaptiveSelectors.text(
       doc,
       "example.chapter.title",
       "h1.reader-title",
       ".chapter-title",
       "h1",
   )
   ```

6. **Add a fixture test.** Put a trimmed copy of the real HTML in
   `scraper/src/test/resources/fixtures/` and assert on the parsed result in
   `SourceParsingTest`. Fixtures must not contain the whole page, only the
   markup the parser needs.
7. **Register the source** in `Scraper.sourcesList`, add its name to
   `strings/src/main/res/values/strings-no-translatable.xml`
   (`source_name_<site>`), and add a `source__<site>` case to
   `app/src/androidTest/java/my/noveldokusha/SourcesCatalogTest.kt`.
8. **Run it from Settings → Sources → Check sources.** The health screen calls
   the catalog, TOC and chapter parser without touching your library, so a
   selector change is visible before a reader hits it. Turn on *Deep check* to
   download the first chapter of the first result as well.

## Source health

`SourceHealthChecker` (`scraper/.../health/`) runs the public source API in
three stages, each with its own timeout: catalog → chapter list → chapter text.
A result is `OK`, `EMPTY` (selectors returned nothing) or `FAILED` (network,
HTTP or parser error). The settings screen shows one row per remote catalog
source, a progress counter, and a copyable report that users can attach to a bug
report. Add the same staged detail to new sources instead of swallowing errors.

## Anti-bot pages

Cloudflare (and friends) sometimes answer with a `200`/`403` HTML page instead
of the content. `NetworkClient.toDocument()` runs `AntiBotPage.check`, so such a
page becomes a `ScraperBlockedException` with an actionable message. The
`CloudFareVerificationInterceptor` opens the challenge in a WebView first, so
most sources work after the user passes the check once. Do not add per-source
workarounds for it.

## Politeness

`RetryInterceptor` retries requests on `429`/`5xx`/IO errors with exponential
backoff and jitter, honouring `Retry-After`. It retries `POST` too when the body
is replayable (a `FormBody` is), which covers the search endpoints that use POST.
`AutoThrottleInterceptor` limits concurrency per host and slows down a host that
starts rejecting requests. Scrapers should therefore just issue requests; they
do not need their own sleep/retry loops.

## Pagination

Keep pagination logic inside the source. Two common shapes:

- query parameter (`?page=N`, `?pg=N`) — derive `isLastPage` from the presence
  of a next-page link, or from a page shorter than the usual item count;
- AJAX fragment endpoints (e.g. `/e/extend/fy.php?page=N&wjm=slug`) — fetch the
  first page normally, then every extra page in a loop.
- "give me everything" AJAX actions (Scribble Hub's
  `wi_getreleases_pagination` with `pagenum=-1`) — prefer one request over one
  per page, and keep the paged loop as a fallback for when the action changes.

When the list is rendered newest-first, make sure the final result is oldest
first: `SourceInterface` expects the chapter list in reading order, and the
downloader relies on it.
