#!/usr/bin/env python3
"""
Wikidata Telugu-original film catalog — measured dry run (stdlib only).

Fetches all film items (P31/P279* = Q11424) whose original language
(P364) is Telugu (Q8097) from Wikidata SPARQL (CC0), fetches the existing
MOPO catalog from the public API, dedupes, classifies net-new records into
context_only / hidden, and writes measured counts as JSON.

Dedupe order: TMDB ID -> IMDb ID -> normalized fuzzy title+year+director
(never title alone). NOTE: the public MOPO MovieDto does not expose
tmdbId/imdbId, so ID matching is reported as unavailable for the API path
and only the fuzzy method can actually run against production data. The
Java import service (WikidataCatalogImportService) does full ID matching
against the DB.

No writes anywhere except the output JSON and /tmp caches. No production
DB access, no import — measurement only.
"""

import argparse
import json
import os
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone

USER_AGENT = "MOPO-catalog-dryrun/1.0 (https://github.com/SravanMahanti/MOPO; catalog research dry-run)"
SPARQL_ENDPOINT = "https://query.wikidata.org/sparql"
MOPO_API = "https://mopo-backend-us.onrender.com/api/v1/movies"
CAST_CAP = 10

WIKIDATA_CACHE = "/tmp/wikidata_telugu_films_cache.json"
MOPO_CACHE = "/tmp/mopo_catalog_cache.json"

FILM_SUBQUERY = """
  { SELECT DISTINCT ?film WHERE {
      ?film wdt:P364 wd:Q8097 .
      ?film wdt:P31/wdt:P279* wd:Q11424 .
  } }
"""

SINGLE_QUERY = """
SELECT ?film ?filmLabel ?teLabel
  (GROUP_CONCAT(DISTINCT ?alias; separator="|") AS ?aliases)
  (MIN(?date) AS ?releaseDate)
  (GROUP_CONCAT(DISTINCT ?directorLabel; separator="|") AS ?directors)
  (GROUP_CONCAT(DISTINCT ?castLabel; separator="|") AS ?castMembers)
  (GROUP_CONCAT(DISTINCT ?genreLabel; separator="|") AS ?genres)
  (SAMPLE(?tmdb) AS ?tmdbId)
  (SAMPLE(?imdb) AS ?imdbId)
WHERE {
""" + FILM_SUBQUERY + """
  OPTIONAL { ?film rdfs:label ?filmLabel FILTER(LANG(?filmLabel) = "en") }
  OPTIONAL { ?film rdfs:label ?teLabel FILTER(LANG(?teLabel) = "te") }
  OPTIONAL { ?film skos:altLabel ?alias FILTER(LANG(?alias) IN ("en", "te")) }
  OPTIONAL { ?film wdt:P577 ?date }
  OPTIONAL { ?film wdt:P57 ?director .
             ?director rdfs:label ?directorLabel FILTER(LANG(?directorLabel) = "en") }
  OPTIONAL { ?film wdt:P161 ?castMember .
             ?castMember rdfs:label ?castLabel FILTER(LANG(?castLabel) = "en") }
  OPTIONAL { ?film wdt:P136 ?genre .
             ?genre rdfs:label ?genreLabel FILTER(LANG(?genreLabel) = "en") }
  OPTIONAL { ?film wdt:P4947 ?tmdb }
  OPTIONAL { ?film wdt:P345 ?imdb }
}
GROUP BY ?film ?filmLabel ?teLabel
"""

# Fallback split queries if the single query times out / errors.
BASE_QUERY = """
SELECT ?film ?filmLabel ?teLabel
  (GROUP_CONCAT(DISTINCT ?alias; separator="|") AS ?aliases)
  (MIN(?date) AS ?releaseDate)
  (GROUP_CONCAT(DISTINCT ?genreLabel; separator="|") AS ?genres)
  (SAMPLE(?tmdb) AS ?tmdbId)
  (SAMPLE(?imdb) AS ?imdbId)
WHERE {
""" + FILM_SUBQUERY + """
  OPTIONAL { ?film rdfs:label ?filmLabel FILTER(LANG(?filmLabel) = "en") }
  OPTIONAL { ?film rdfs:label ?teLabel FILTER(LANG(?teLabel) = "te") }
  OPTIONAL { ?film skos:altLabel ?alias FILTER(LANG(?alias) IN ("en", "te")) }
  OPTIONAL { ?film wdt:P577 ?date }
  OPTIONAL { ?film wdt:P136 ?genre .
             ?genre rdfs:label ?genreLabel FILTER(LANG(?genreLabel) = "en") }
  OPTIONAL { ?film wdt:P4947 ?tmdb }
  OPTIONAL { ?film wdt:P345 ?imdb }
}
GROUP BY ?film ?filmLabel ?teLabel
"""

PEOPLE_QUERY_TEMPLATE = """
SELECT ?film (GROUP_CONCAT(DISTINCT ?personLabel; separator="|") AS ?people)
WHERE {
""" + FILM_SUBQUERY + """
  ?film wdt:%s ?person .
  ?person rdfs:label ?personLabel FILTER(LANG(?personLabel) = "en")
}
GROUP BY ?film
"""


def log(msg):
    print(f"[{datetime.now().strftime('%H:%M:%S')}] {msg}", flush=True)


def http_get_json(url, timeout=120, max_retries=5, headers=None):
    """GET JSON with bounded retries; honors Retry-After on 429/503."""
    hdrs = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    if headers:
        hdrs.update(headers)
    delay = 5
    last_err = None
    for attempt in range(1, max_retries + 1):
        try:
            req = urllib.request.Request(url, headers=hdrs)
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            last_err = e
            if e.code in (429, 503) and attempt < max_retries:
                retry_after = e.headers.get("Retry-After") if e.headers else None
                wait = int(retry_after) if retry_after and retry_after.isdigit() else delay
                log(f"  HTTP {e.code}; waiting {wait}s (attempt {attempt}/{max_retries})")
                time.sleep(wait)
                delay = min(delay * 2, 120)
                continue
            raise
        except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
            last_err = e
            if attempt < max_retries:
                log(f"  network error {e}; waiting {delay}s (attempt {attempt}/{max_retries})")
                time.sleep(delay)
                delay = min(delay * 2, 120)
                continue
            raise
    raise last_err


def sparql(query, timeout=180):
    url = SPARQL_ENDPOINT + "?" + urllib.parse.urlencode({"query": query, "format": "json"})
    data = http_get_json(url, timeout=timeout, max_retries=4,
                         headers={"Accept": "application/sparql-results+json"})
    return data["results"]["bindings"]


def val(binding, key):
    item = binding.get(key)
    return item["value"] if item and item.get("value") else None


def split_concat(s):
    if not s:
        return []
    return [p.strip() for p in s.split("|") if p.strip()]


def parse_film_row(b):
    qid = val(b, "film").rsplit("/", 1)[-1]
    label = val(b, "filmLabel")
    # A label that is just the QID means no English label exists.
    if label == qid:
        label = None
    date = val(b, "releaseDate")
    year = None
    if date:
        m = re.match(r"(-?\d{1,4})-", date)
        if m:
            year = int(m.group(1))
    tmdb = val(b, "tmdbId")
    return {
        "qid": qid,
        "title": label,
        "teluguTitle": val(b, "teLabel"),
        "aliases": split_concat(val(b, "aliases")),
        "releaseDate": date,
        "year": year,
        "directors": split_concat(val(b, "directors")),
        "cast": split_concat(val(b, "castMembers"))[:CAST_CAP],
        "genres": split_concat(val(b, "genres")),
        "tmdbId": int(tmdb) if tmdb and tmdb.isdigit() else None,
        "imdbId": val(b, "imdbId"),
    }


def fetch_wikidata(use_cache=True):
    if use_cache and os.path.exists(WIKIDATA_CACHE):
        with open(WIKIDATA_CACHE) as f:
            films = json.load(f)
        log(f"Wikidata: loaded {len(films)} films from cache {WIKIDATA_CACHE}")
        return films, "cache"
    films = None
    method = "single_query"
    try:
        log("Wikidata: running single SPARQL query (may take a while)...")
        rows = sparql(SINGLE_QUERY)
        films = [parse_film_row(b) for b in rows]
        log(f"Wikidata: single query returned {len(films)} films")
    except Exception as e:
        log(f"Wikidata: single query failed ({e}); falling back to split queries")
        method = "split_queries"
        rows = sparql(BASE_QUERY)
        by_qid = {}
        for b in rows:
            film = parse_film_row(b)
            by_qid[film["qid"]] = film
        log(f"Wikidata: base query returned {len(by_qid)} films")
        for prop, field in (("P57", "directors"), ("P161", "cast")):
            people_rows = sparql(PEOPLE_QUERY_TEMPLATE % prop)
            for b in people_rows:
                qid = val(b, "film").rsplit("/", 1)[-1]
                if qid in by_qid:
                    names = split_concat(val(b, "people"))
                    by_qid[qid][field] = names[:CAST_CAP] if field == "cast" else names
            log(f"Wikidata: {field} query merged ({len(people_rows)} films with {field})")
        films = list(by_qid.values())
    # Dedupe by QID (multiple en labels can duplicate a row).
    seen = {}
    for film in films:
        seen.setdefault(film["qid"], film)
    films = list(seen.values())
    with open(WIKIDATA_CACHE, "w") as f:
        json.dump(films, f)
    log(f"Wikidata: {len(films)} unique films cached to {WIKIDATA_CACHE}")
    return films, method


def fetch_mopo_catalog(use_cache=True):
    """Paginate the public movies API (size capped at 36 server-side)."""
    if use_cache and os.path.exists(MOPO_CACHE):
        with open(MOPO_CACHE) as f:
            cached = json.load(f)
        if cached.get("complete"):
            log(f"MOPO API: loaded {len(cached['movies'])} movies from cache {MOPO_CACHE}")
            return cached["movies"], {"source": "cache", "totalItems": cached.get("totalItems")}
    movies = []
    page = 0
    total_pages = None
    total_items = None
    while total_pages is None or page < total_pages:
        url = f"{MOPO_API}?size=36&page={page}&sort=title"
        # First page may cold-start the free Render backend (~minutes).
        timeout = 300 if page == 0 else 120
        data = http_get_json(url, timeout=timeout, max_retries=6)
        payload = data.get("data") or {}
        items = payload.get("items") or []
        total_pages = payload.get("totalPages")
        total_items = payload.get("totalItems")
        movies.extend(items)
        if page == 0 or page % 20 == 0 or page == (total_pages or 1) - 1:
            log(f"MOPO API: page {page + 1}/{total_pages}, {len(movies)} movies so far "
                f"(totalItems={total_items})")
        page += 1
        if not items:
            break
        time.sleep(0.2)  # be gentle with the free-tier backend
    with open(MOPO_CACHE, "w") as f:
        json.dump({"complete": True, "totalItems": total_items, "movies": movies}, f)
    log(f"MOPO API: fetched {len(movies)} movies across {page} pages")
    return movies, {"source": "live_api", "totalItems": total_items, "pages": page}


# --- Normalization / matching (mirrored in WikidataCatalogImportService) ---

_DIGRAPHS = [
    ("aa", "a"), ("ee", "i"), ("ii", "i"), ("oo", "u"), ("uu", "u"),
    ("th", "t"), ("dh", "d"), ("bh", "b"), ("gh", "g"), ("kh", "k"),
    ("ph", "f"), ("zh", "z"), ("sh", "s"), ("ch", "c"),
]


def normalize(text):
    if not text:
        return ""
    text = unicodedata.normalize("NFKD", text)
    text = "".join(c for c in text if not unicodedata.combining(c))
    text = text.lower()
    text = re.sub(r"[^a-z0-9 ]+", " ", text)
    text = re.sub(r"\s+", " ", text).strip()
    if text.startswith("the "):
        text = text[4:]
    for src, dst in _DIGRAPHS:
        text = text.replace(src, dst)
    text = text.replace("w", "v")
    text = re.sub(r"\s+", " ", text).strip()
    return text


def person_key(name):
    """Normalized full name plus a surname+first-initial fallback key."""
    norm = normalize(name)
    if not norm:
        return set()
    parts = norm.split()
    keys = {norm}
    if len(parts) >= 2:
        keys.add(f"{parts[-1]} {parts[0][0]}")
        keys.add(f"{parts[0]} {parts[-1][0]}")
    return keys


def directors_overlap(wikidata_directors, mopo_director_str):
    if not wikidata_directors or not mopo_director_str:
        return None  # unknown — missing on one side
    mopo_names = [n.strip() for n in re.split(r"[,/&]", mopo_director_str) if n.strip()]
    wiki_keys = set()
    for d in wikidata_directors:
        wiki_keys |= person_key(d)
    for name in mopo_names:
        if person_key(name) & wiki_keys:
            return True
    return False


def mopo_year(movie):
    rd = movie.get("releaseDate")
    if rd and isinstance(rd, str) and len(rd) >= 4 and rd[:4].isdigit():
        return int(rd[:4])
    return None


def classify(film):
    """context_only minimum: title + variant/alias + year + director-or-cast."""
    has_title = bool(film["title"])
    has_variant = bool(film["teluguTitle"]) or bool(film["aliases"])
    has_year = film["year"] is not None
    has_people = bool(film["directors"]) or bool(film["cast"])
    if has_title and has_variant and has_year and has_people:
        return "context_only"
    return "hidden"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, help="path for the counts JSON")
    parser.add_argument("--refresh", action="store_true",
                        help="ignore /tmp caches and refetch everything")
    parser.add_argument("--skip-mopo", action="store_true",
                        help="skip MOPO API fetch (Wikidata-only stats)")
    args = parser.parse_args()

    started = datetime.now(timezone.utc).isoformat()
    films, wd_method = fetch_wikidata(use_cache=not args.refresh)

    stats = {
        "wikidata_total_fetched": len(films),
        "with_english_title": sum(1 for f in films if f["title"]),
        "with_telugu_title": sum(1 for f in films if f["teluguTitle"]),
        "with_alias": sum(1 for f in films if f["aliases"]),
        "with_year": sum(1 for f in films if f["year"] is not None),
        "with_director": sum(1 for f in films if f["directors"]),
        "with_cast": sum(1 for f in films if f["cast"]),
        "with_genre": sum(1 for f in films if f["genres"]),
        "with_tmdb_id": sum(1 for f in films if f["tmdbId"] is not None),
        "with_imdb_id": sum(1 for f in films if f["imdbId"]),
        "without_tmdb_id": sum(1 for f in films if f["tmdbId"] is None),
        "without_tmdb_id_meeting_context_minimum": sum(
            1 for f in films if f["tmdbId"] is None and classify(f) == "context_only"),
    }

    mopo_movies = []
    mopo_meta = {"source": "skipped"}
    api_error = None
    if not args.skip_mopo:
        try:
            mopo_movies, mopo_meta = fetch_mopo_catalog(use_cache=not args.refresh)
        except Exception as e:
            api_error = str(e)
            log(f"MOPO API unreachable: {e}")

    # Index MOPO catalog by normalized title.
    by_title = {}
    for movie in mopo_movies:
        key = normalize(movie.get("title"))
        if key:
            by_title.setdefault(key, []).append(movie)

    matched_strong = []   # title + year + director
    matched_medium = []   # title + year, director unknown on one side
    title_year_director_mismatch = []  # likely remakes — NOT matched
    title_director_year_mismatch = []  # candidates — NOT matched
    net_new = []
    matched_films = []

    for film in films:
        title_keys = {normalize(film["title"])}
        title_keys |= {normalize(a) for a in film["aliases"]}
        title_keys.discard("")
        candidates = []
        seen_ids = set()
        for key in title_keys:
            for movie in by_title.get(key, []):
                if movie.get("id") not in seen_ids:
                    seen_ids.add(movie.get("id"))
                    candidates.append(movie)
        verdict = None
        evidence = None
        for movie in candidates:
            year_match = (film["year"] is not None and mopo_year(movie) is not None
                          and film["year"] == mopo_year(movie))
            director_match = directors_overlap(film["directors"], movie.get("director"))
            if year_match and director_match is True:
                verdict, evidence = "strong", movie
                break
            if year_match and director_match is None and verdict is None:
                verdict, evidence = "medium", movie
            elif year_match and director_match is False and verdict is None:
                verdict, evidence = "director_mismatch", movie
            elif not year_match and director_match is True and verdict is None:
                verdict, evidence = "year_mismatch", movie
        sample = {
            "qid": film["qid"], "wikidata_title": film["title"],
            "wikidata_year": film["year"], "wikidata_directors": film["directors"],
            "mopo_title": evidence.get("title") if evidence else None,
            "mopo_year": mopo_year(evidence) if evidence else None,
            "mopo_director": evidence.get("director") if evidence else None,
            "mopo_id": evidence.get("id") if evidence else None,
        }
        if verdict == "strong":
            matched_strong.append(sample)
            matched_films.append(film)
        elif verdict == "medium":
            matched_medium.append(sample)
            matched_films.append(film)
        else:
            if verdict == "director_mismatch":
                title_year_director_mismatch.append(sample)
            elif verdict == "year_mismatch":
                title_director_year_mismatch.append(sample)
            net_new.append(film)

    context_only = [f for f in net_new if classify(f) == "context_only"]
    hidden = [f for f in net_new if classify(f) == "hidden"]

    def completeness(film_list):
        n = len(film_list)
        def pct(count):
            return round(100.0 * count / n, 1) if n else None
        return {
            "count": n,
            "director_pct": pct(sum(1 for f in film_list if f["directors"])),
            "cast_pct": pct(sum(1 for f in film_list if f["cast"])),
            "year_pct": pct(sum(1 for f in film_list if f["year"] is not None)),
            "genre_pct": pct(sum(1 for f in film_list if f["genres"])),
            "telugu_title_pct": pct(sum(1 for f in film_list if f["teluguTitle"])),
            "alias_pct": pct(sum(1 for f in film_list if f["aliases"])),
            "tmdb_id_pct": pct(sum(1 for f in film_list if f["tmdbId"] is not None)),
            "imdb_id_pct": pct(sum(1 for f in film_list if f["imdbId"])),
        }

    def film_sample(f):
        return {"qid": f["qid"], "title": f["title"], "teluguTitle": f["teluguTitle"],
                "aliases": f["aliases"][:3], "year": f["year"],
                "directors": f["directors"], "cast": f["cast"][:3],
                "genres": f["genres"], "tmdbId": f["tmdbId"], "imdbId": f["imdbId"]}

    result = {
        "generated_at": started,
        "wikidata_fetch_method": wd_method,
        "mopo_catalog": {**mopo_meta, "fetched": len(mopo_movies),
                         "api_error": api_error},
        "wikidata_field_completeness": stats,
        "dedupe": {
            "matched_by_tmdb_id": None,
            "matched_by_imdb_id": None,
            "id_matching_note": (
                "Public MOPO MovieDto does not expose tmdbId/imdbId, so ID "
                "matching cannot run against the API; only fuzzy "
                "title+year+director ran here. The Java import service does "
                "TMDB ID -> QID -> fuzzy against the DB. "
                f"{stats['with_tmdb_id']} Wikidata films carry a TMDB ID and "
                "are the upper bound of ID-matchable overlap."),
            "matched_fuzzy_strong_title_year_director": len(matched_strong),
            "matched_fuzzy_medium_title_year_director_unknown": len(matched_medium),
            "matched_total": len(matched_strong) + len(matched_medium),
            "not_matched_title_year_director_mismatch_likely_remake":
                len(title_year_director_mismatch),
            "not_matched_title_director_year_mismatch_candidate":
                len(title_director_year_mismatch),
        },
        "net_new": {
            "total": len(net_new),
            "context_only": len(context_only),
            "hidden": len(hidden),
            "context_only_with_tmdb_id": sum(1 for f in context_only if f["tmdbId"]),
            "hidden_with_tmdb_id": sum(1 for f in hidden if f["tmdbId"]),
            "classification_rule": ("context_only iff English title + "
                                    "(Telugu title or alias) + year + "
                                    "(director or cast); else hidden"),
        },
        "field_completeness_by_tier": {
            "all_wikidata": completeness(films),
            "matched_existing": completeness(matched_films),
            "net_new_context_only": completeness(context_only),
            "net_new_hidden": completeness(hidden),
        },
        "samples": {
            "fuzzy_strong_matches": matched_strong[:20],
            "fuzzy_medium_matches": matched_medium[:20],
            "director_mismatch_not_matched": title_year_director_mismatch[:10],
            "year_mismatch_candidates_not_matched": title_director_year_mismatch[:10],
            "net_new_context_only": [film_sample(f) for f in context_only[:20]],
            "net_new_hidden": [film_sample(f) for f in hidden[:20]],
        },
        "limitations": [
            "Fuzzy-only dedupe vs public API (no tmdbId/imdbId exposed); "
            "net-new counts are therefore an upper bound — the DB-side import "
            "will match more via TMDB ID and create fewer records.",
            "MOPO catalog includes non-Telugu movies; title collisions across "
            "languages are guarded by year+director requirements.",
            "Cast capped at 10 names per film.",
            "Wikidata release date = earliest P577 value.",
        ],
    }

    os.makedirs(os.path.dirname(os.path.abspath(args.output)), exist_ok=True)
    with open(args.output, "w") as f:
        json.dump(result, f, indent=2, ensure_ascii=False)
    log(f"Wrote {args.output}")
    print(json.dumps({k: result[k] for k in
                      ("wikidata_field_completeness", "dedupe", "net_new")},
                     indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
