# Provider catalog research

Researched: 2026-12-03. Investigation only; no application code, configuration,
commit, or deployment changes.

## Conclusion

TMDB supports Netflix/HBO-style catalog rows for both movies and TV using
`with_watch_providers` together with `watch_region`. A row meaning "available on
this streaming service" should use these filters, not a TV network or production
company filter. These are availability catalogs, not playback sources.
[Movie discovery](https://developer.themoviedb.org/reference/discover-movie),
[TV discovery](https://developer.themoviedb.org/reference/discover-tv),
[watch-provider scope](https://developer.themoviedb.org/reference/movie-watch-providers).

## Pick the intended meaning of a branded row

| Intended meaning | Relevant TMDB data/filter | Important limitation |
| --- | --- | --- |
| Available on Netflix/HBO Max in a country | `with_watch_providers` and `watch_region`, for movie and TV discovery | Availability metadata does not establish in-app playback. |
| TV associated with a network | TV discovery's `with_networks` | Network association is not current regional streaming availability. |
| Titles associated with a production company | `with_companies`, supported by movie and TV discovery | Production credit is not a service's licensed catalog. |

The distinction follows TMDB's separate discovery parameters and detail schemas:
TV details have `networks` and `production_companies`, whereas movie details have
`production_companies`. Network/company IDs and watch-provider IDs are separate
entities. For example, the official TV schema uses HBO network ID 49; that is not
the current proxy-observed HBO Max watch-provider ID below. Treat "originals" as a
separate editorial claim, not a synonym for everything on a network or service.
[TV discovery](https://developer.themoviedb.org/reference/discover-tv),
[movie discovery](https://developer.themoviedb.org/reference/discover-movie),
[official OpenAPI schemas](https://developer.themoviedb.org/openapi/tmdb-api.json).

## Provider discovery and region

Use these documented endpoints to populate provider selection, rather than
assuming a fixed global list:

- `GET /3/watch/providers/movie?watch_region=US&language=en-US`
- `GET /3/watch/providers/tv?watch_region=US&language=en-US`
- `GET /3/watch/providers/regions?language=en-US`

The first two return providers supported for that media type and optionally
filter by country. The third returns countries with watch-provider coverage.
[Movie providers](https://developer.themoviedb.org/reference/watch-providers-movie-list),
[TV providers](https://developer.themoviedb.org/reference/watch-provider-tv-list),
[available regions](https://developer.themoviedb.org/reference/watch-providers-available-regions).

Provider records expose `provider_id`, `provider_name`, `logo_path`,
`display_priority`, and `display_priorities`; region records use `iso_3166_1`
country codes such as `US`. Read these from the response rather than inventing
provider constants or treating a brand's variants as interchangeable.
[Official OpenAPI schemas](https://developer.themoviedb.org/openapi/tmdb-api.json).

`watch_region` is the country for watch-provider filtering. Both discovery
references explicitly instruct using it together with provider/monetization
filters, even though it is not a globally required parameter for every discovery
request. Always send it for a service catalog. Do not substitute `language=en-US`
or the movie `region` parameter: `region` concerns release-date filtering and
presentation, not streaming-service availability.
[Movie discovery](https://developer.themoviedb.org/reference/discover-movie),
[TV discovery](https://developer.themoviedb.org/reference/discover-tv),
[region support](https://developer.themoviedb.org/docs/region-support).

## Subscription, rental, and purchase modes

Both discovery APIs accept `with_watch_monetization_types` with values
`flatrate`, `free`, `ads`, `rent`, and `buy`. Use `flatrate` for the intended
subscription catalog, and keep rental/purchase modes separate unless deliberately
included. Provider and monetization filters support comma for AND and pipe for
OR. A pipe joining provider IDs selects either provider, not their intersection.
[Movie discovery](https://developer.themoviedb.org/reference/discover-movie),
[TV discovery](https://developer.themoviedb.org/reference/discover-tv).

Suggested request shape, with `PROVIDER_ID` taken from the selected region's
provider-list result:

```text
GET /3/discover/movie?watch_region=US&with_watch_providers=PROVIDER_ID&with_watch_monetization_types=flatrate&sort_by=vote_average.desc&vote_count.gte=80&include_adult=false&page=1
GET /3/discover/tv?watch_region=US&with_watch_providers=PROVIDER_ID&with_watch_monetization_types=flatrate&sort_by=vote_average.desc&vote_count.gte=80&include_adult=false&page=1
```

The suggested ranking preserves Darkflix v0.1.36's Highest rated default. The
live spot checks below used popularity sorting only as a research probe; they
are not a proposal to restore the removed Most popular UI option.

Implementation inference: do not classify a plan solely by the word "Ads" in its
provider name. Keep its provider ID and observed monetization category separate.
Likewise, a direct service and an Amazon/Apple/Roku channel may require different
subscriptions. A parent-brand grouping should be an explicit product decision,
not a loose substring match. Verify representative titles before promising that
a grouped row represents a user's exact plan.

## Current provider labels: observed through the existing app proxy

Two bounded, read-only requests succeeded with HTTP 200 JSON on 2026-12-03:

- [Movie provider response, US](https://pantyflix.com/api/tmdb/watch/providers/movie?watch_region=US&language=en-US): 295 records.
- [TV provider response, US](https://pantyflix.com/api/tmdb/watch/providers/tv?watch_region=US&language=en-US): 279 records.

The following selected labels and IDs appeared in both responses. These are
direct observations of the project's existing proxy, not independently
authenticated responses from `api.themoviedb.org`, and not permanent constants.
The proxy's upstream freshness/cache policy was not established.

| Observed provider label | Observed ID |
| --- | ---: |
| Netflix | 8 |
| Netflix Standard with Ads | 1796 |
| HBO Max | 1899 |
| HBO Max Amazon Channel | 1825 |
| Disney Plus | 337 |
| Hulu | 15 |
| Amazon Prime Video | 9 |
| Amazon Prime Video with Ads | 2100 |
| Apple TV | 350 |
| Apple TV Store | 2 |
| Paramount Plus Premium | 2303 |
| Paramount Plus Essential | 2616 |

Source: the two linked proxy responses above. This table is a selected subset,
not a complete list or recommendation to include every variant.

TMDB's published OpenAPI examples still contain HBO Max 384, Apple TV Plus 350,
and Apple TV 2. Those examples are useful for response structure, not proof of
current regional naming or IDs. Resolve the actual selected provider at runtime
or refresh a maintained registry from current provider-list responses.
[Official OpenAPI examples](https://developer.themoviedb.org/openapi/tmdb-api.json).

## Bounded discovery checks through the proxy

Four additional read-only requests were made on 2026-12-03: two discovery
requests and one per-title availability request for the first item in each.
All four returned HTTP 200 JSON. Both discovery requests used `watch_region=US`,
`with_watch_monetization_types=flatrate`, `sort_by=popularity.desc`, and `page=1`.

| Requested catalog | Discovery response | First result | Matching per-title US flatrate provider |
| --- | --- | --- | --- |
| Netflix movies, provider 8 | 20 first-page records; 4,868 reported total; 244 pages | The Mosquito Bowl, movie 1458300 | Netflix, ID 8 |
| HBO Max TV, provider 1899 | 20 first-page records; 1,876 reported total; 94 pages | The Gilded Age, TV 81723 | HBO Max, ID 1899 |

Sources: [Netflix movie discovery](https://pantyflix.com/api/tmdb/discover/movie?watch_region=US&with_watch_providers=8&with_watch_monetization_types=flatrate&sort_by=popularity.desc&page=1),
[its first title's providers](https://pantyflix.com/api/tmdb/movie/1458300/watch/providers),
[HBO Max TV discovery](https://pantyflix.com/api/tmdb/discover/tv?watch_region=US&with_watch_providers=1899&with_watch_monetization_types=flatrate&sort_by=popularity.desc&page=1),
[its first title's providers](https://pantyflix.com/api/tmdb/tv/81723/watch/providers).

These two spot checks are consistent with the proxy honoring the requested
provider, region, and monetization filters. They do not prove that every result
matches, that each query parameter is independently forwarded, or that all
reported titles remain available at playback time. Totals are the proxy's
reported counts, not an independently audited catalog.

The Netflix title also listed Netflix Standard with Ads, ID 1796, under
`US.flatrate`. This is observed evidence that a paid ad-supported provider name
must not automatically be mapped to the separate `ads` monetization category.
[Observed title provider response](https://pantyflix.com/api/tmdb/movie/1458300/watch/providers).

The site's menu/interface was not accessible in the main investigation, and no
browser inspection was performed by this research agent. Matching the site's
exact card arrangement or filter behavior has not been verified.

## Availability is not playback

Per-title checks use `GET /3/movie/{movie_id}/watch/providers` and
`GET /3/tv/{series_id}/watch/providers`. TMDB describes the data as country-level
streaming/rental/purchase availability powered by JustWatch. It explicitly says
these endpoints do not return full deep links; the supplied TMDB link leads to a
page with the actual service links.
[Movie watch providers](https://developer.themoviedb.org/reference/movie-watch-providers),
[TV watch providers](https://developer.themoviedb.org/reference/tv-series-watch-providers).

Implementation consequence: selecting Netflix or HBO Max can change discovery
results, but cannot supply a video file, HLS/DASH manifest, DRM authorization,
subscription entitlement, or playback license. An availability badge must not
be treated as evidence that Flipflix's separate player can resolve that title.
No title playback was attempted in this documentation investigation.

Suggested separation: provider catalogs answer where a title is offered; the
existing playback-resolution flow answers whether this app currently has an
authorized playable source. Preserve distinct unavailable/unsupported/error
states instead of converting catalog membership into a playable flag. This is a
design recommendation, not a claim about the existing implementation.

## Attribution requirements

TMDB requires JustWatch attribution when using its watch-provider data; its
endpoint documentation warns that noncompliance can lead to API access being
revoked. The pages checked do not prescribe exact JustWatch copy or logo
placement. A visible "Streaming availability data provided by JustWatch" credit
is a proposed implementation, not a claim that this wording alone satisfies
every applicable agreement.
[Movie watch-provider terms](https://developer.themoviedb.org/reference/movie-watch-providers),
[TV watch-provider terms](https://developer.themoviedb.org/reference/tv-series-watch-providers).

TMDB separately requires its approved logo, attribution in an About/Credits-type
section, and this notice:

> This product uses the TMDB API but is not endorsed or certified by TMDB.

The TMDB branding should be less prominent than the application's branding and
must not imply endorsement. Its FAQ says free use is for non-commercial
purposes with attribution; commercial use requires contacting TMDB about a
license. Provider availability metadata does not itself grant content rights.
[TMDB FAQ](https://developer.themoviedb.org/docs/faq).

## Evidence boundaries and next verification

- Official TMDB references and its public OpenAPI document were opened and
  checked. Search results were discovery leads; secondary API wrappers were not
  used as authority.
- Two provider-list responses and two discovery/first-title pairs were tested
  live through the proxy. Broader result accuracy, complete plan/season coverage,
  cache freshness, catalog completeness, and regional changes were not tested.
- US was the explicit test country, not an inferred location or a decision to
  remove region selection from the product.
- Before implementation, compare a small sample of Netflix/HBO movie and TV
  discovery results with their per-title provider data in the same country and
  mode. Confirm how missing provider data and empty rows should be presented.
- Browser behavior, current cards, and the app's existing network filters are
  outside this focused documentation section and can be recorded separately.

## Darkflix portrait-card and Home-row audit

Mode: read-only audit/specification for native Android TV / Fire TV. The user
wants all cards narrow and upright like the supplied Spotlight photo, and
service-based Home rows in place of genre-based Home rows. Success means the
viewer can browse posters with the remote, enter a service's full collection,
and retain the existing hero/details/playback flow. No application changes or
deployment were authorized in this investigation.

### Current implementation evidence

- Home, Library and History use `DiscoveryView`. Normal cards are 16:9;
  Spotlight is mixed-size: its first card is 16:9 and subsequent cards are 2:3.
  Thus applying Spotlight's existing flag everywhere would still leave wide
  first cards, rather than producing the uniform upright design requested.
  [DiscoveryView.java](app/src/main/java/com/okonu/flipflix/DiscoveryView.java)
- Home loading normally chooses backdrop artwork, and only later Spotlight
  items prefer `poster_path`. History also prefers a backdrop. Library persists
  the chosen thumbnail along with raw catalog data. A portrait conversion must
  select actual posters at all these entry points, including existing saved
  items; merely narrowing the views would heavily crop landscape images.
  [MainActivity.java](app/src/main/java/com/okonu/flipflix/MainActivity.java),
  [DiscoveryItem.java](app/src/main/java/com/okonu/flipflix/DiscoveryItem.java)
- Collection and Search cards use the separate `MainActivity.card` builder,
  which calculates a 16:9 image height and normally prefers backdrops. Updating
  Home alone would leave these grids inconsistent.
  [MainActivity.java](app/src/main/java/com/okonu/flipflix/MainActivity.java)
- Current genre-based Home rows are Crime TV, Comedy TV, Comedy movies and
  Anime. Anime currently combines animation genre 16 and Japanese original
  language, so it is not itself a streaming-service row. Trending, Movies,
  TV Shows, Spotlight, New releases and Live Sports are separate categories.
  [MainActivity.java](app/src/main/java/com/okonu/flipflix/MainActivity.java)
- Existing movie/TV collection filters are Genre, Year, Minimum rating,
  Country and Sort by. Country currently means `with_origin_country`, not
  streaming-availability country. It cannot be reused as `watch_region` without
  an explicit UI/meaning change.
  [CatalogFilters.java](app/src/main/java/com/okonu/flipflix/CatalogFilters.java)

### Recommended bounded implementation, not yet performed

1. Use one 2:3 poster policy across movie/TV Home cards (including Spotlight's
   first card), collections, Search, Library and History. Keep the hero artwork
   wide and separate. For sports or missing posters, use a consistent portrait
   frame with a contained image/title fallback, not a stretched landscape image.
2. Retain the current focus outline, smooth movement and saved selection.
   Recalculate row height, card spacing, visible-image preloading and grid
   columns for narrow cards. Reserve room for labels and all focus-outline
   edges; do not clip the last/bottom card or cut title text off vertically.
3. Replace the four genre-based Home rows with a curated set of service rows,
   for example Netflix, HBO Max, Disney Plus, Amazon Prime Video, Hulu and Apple
   TV, resolving current IDs/labels from provider lists. This is a suggested
   initial set, not a verified reproduction of Pantyflix's current selector.
4. Clicking a service heading should retain that service when entering a full
   collection. Movies and TV require separate discovery requests and pagination;
   a provider page can expose Movies/TV choices. If a Home row combines both,
   retain media type and independent pagination, deduplicate by type plus ID,
   and define the combined ordering rather than pretending TMDB has one mixed
   watch-provider discover endpoint.
5. Keep existing movie/TV Genre, Year and Rating filters unless the user also
   requests their removal. Removing genre-based Home lists is not the same as
   removing useful filters from full catalog pages. Preserve Highest rated as
   the default and keep service/region fixed during pagination and filtering.
6. Use an explicit availability region (US was tested) and subscription mode.
   Distinguish a service's catalog from its originals, storefront rental titles,
   and Darkflix playback sources. Keep empty/unavailable rows honest; do not
   silently populate a failed provider row with unfiltered titles.

### Required focused verification before a later release

- Portrait geometry and correct poster art across Home, collection, Search,
  existing Library saves and History; sports/missing-poster fallback.
- Complete white focus outline, readable labels, D-pad row/grid navigation,
  clickable provider headings, last-card visibility and Back restoration.
- Provider, availability region, media type and user filters survive pagination,
  details and return navigation; reject stale callbacks after provider changes.
- Netflix/HBO sample results checked against matching per-title availability;
  empty/failed provider lists and expired cache do not show unrelated content.
- No changes to playback engines, source selection, shared resume, previews or
  startup updates; these are outside the requested change.

### Verification limits

The supplied photo and current Java source were inspected; no modified app was
built or visually tested. Local browser inventory returned no browser and
"Local browser access is unavailable for this chat." The web tool could not
open `https://pantyflix.com/`, and an ordinary HTTPS request to the homepage
returned HTTP 403 with a Cloudflare block page. No challenge or network block
was bypassed. Existing project notes confirm only that older website browsing
showed filterable movie/TV grids, not their precise provider semantics. The
current website's exact dropdown options, selected region, sorting and layout
therefore remain unverified despite the working catalog API spot checks.

Only this research note was added. Existing research files and all app code,
version numbers, APKs, Git branches and releases were left unchanged.

## Subsequent approved implementation

The owner subsequently approved implementation and clarified the desired rows
as "Popular on Netflix" and other services, while retaining Bolt, Rift and Fast
as playback sources. This supersedes the suggested Highest rated ranking for
service rows only; ordinary Movies/TV collections keep their existing filters.
Version 0.1.37 implements six US subscription catalogs with independently
paginated movie/TV feeds and uniform portrait cards. See README.md for the
implementation and TV verification record. The investigation observations and
verification limits above describe the earlier read-only phase.
