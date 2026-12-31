#!/usr/bin/env python3
"""
ONCE Automated IPTV & EPG Health Sentinel.

Probes all configured IPTV playlist servers, EPG servers, and a prioritized +
rotating batch of live TV streams, then writes structured telemetry to:
  - data/health/status.json
  - data/health/STATUS.md

Uses Python 3 standard library only (zero external dependencies) for fast,
reliable execution inside GitHub Actions or local testing.
"""

from __future__ import annotations

import concurrent.futures
import datetime
import json
import os
import re
import ssl
import sys
import time
import hashlib
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "data" / "health"
STATUS_JSON = OUT_DIR / "status.json"
STATUS_MD = OUT_DIR / "STATUS.md"
CHANNELS_JSON = OUT_DIR / "channels.json"  # one state per channel over all its sources (the admin's Channels page)
# Phase I, one server: the merged playlist the apps fetch first (served from GitHub Pages / server-once.kousozo.tech)
ONCE_DIR = ROOT / "data" / "once"
LIVE_M3U = ONCE_DIR / "live.m3u"
SERVERS_JSON = ONCE_DIR / "servers.json"
PROBES_JSON = ONCE_DIR / "probes.json"  # last probe result per stream (keyed by a hash of its URL), kept across runs
DEAD_FOR_S = 48 * 3600  # a stream probed dead is left out of live.m3u for two days, then gets another chance

DEFAULT_UA = "TiviMate/4.7.0"
BROWSER_UA = "TahoeTV-Sentinel/1.0"

SERVERS = [
    {"id": "ott-plsemar", "name": "OTT Semar (Primary)", "kind": "ott", "url": "https://plsemar.pages.dev", "ua": DEFAULT_UA},
    {"id": "iptv-org-id", "name": "iptv-org Indonesia", "kind": "m3u", "url": "https://iptv-org.github.io/iptv/countries/id.m3u", "ua": BROWSER_UA},
    {"id": "dhanytv", "name": "DhanyTV Free", "kind": "m3u", "url": "https://raw.githubusercontent.com/dhasap/dhanytv/main/dhanytv.m3u", "ua": BROWSER_UA},
    {"id": "dhanytv-ott", "name": "DhanyTV OTT", "kind": "m3u", "url": "https://raw.githubusercontent.com/dhasap/dhanytv/main/dhanytv-ott.m3u", "ua": BROWSER_UA},
    {"id": "windozalmi", "name": "Windo Zalmi", "kind": "m3u", "url": "https://raw.githubusercontent.com/windozalmi/Playlist_IPTV_Pribadi/m3u-ipvt/IPTV%20Indonesia%20by%20WINDO%20ZALMI", "ua": BROWSER_UA},
    {"id": "yositapjani", "name": "Yositapjani ID", "kind": "m3u", "url": "https://raw.githubusercontent.com/yositapjani/iptv-indonesia/main/indonesia.m3u", "ua": BROWSER_UA},
    {"id": "epg-aqfad", "name": "EPG AqFad2811 (Primary)", "kind": "epg", "url": "https://raw.githubusercontent.com/AqFad2811/epg/refs/heads/main/indonesia.xml", "ua": BROWSER_UA},
    {"id": "epg-dhanytv", "name": "EPG DhanyTV", "kind": "epg", "url": "https://raw.githubusercontent.com/dhasap/dhanytv/main/epg.xml", "ua": BROWSER_UA},
    {"id": "epg-pw-id", "name": "EPG.pw Indonesia", "kind": "epg", "url": "https://epg.pw/xmltv/epg_ID.xml", "ua": BROWSER_UA},
]

PRIORITY_NAMES = [
    "trans tv", "transtv", "trans7", "trans 7", "rcti", "mnctv", "mnc tv",
    "gtv", "global tv", "sctv", "antv", "indosiar", "tvone", "tv one",
    "btv", "rtv", "cnn indonesia", "cnbc indonesia", "tvri", "inews",
    "metro tv", "kompas tv", "moji", "mdtv", "nusantara tv", "garuda tv",
    "beritasatu", "jak tv",
]

FILE_EXT_RE = re.compile(r"\.(mp4|mkv|avi|mov|webm|mp3|m4a)(\?|$)", re.IGNORECASE)
SSL_CTX = ssl.create_default_context()


def http_fetch(url: str, headers: dict[str, str] | None = None, timeout: float = 8.0, max_bytes: int = 2 * 1024 * 1024) -> tuple[int, int, str, str]:
    """Returns (http_code, latency_ms, final_url, body_text)."""
    req_headers = {"User-Agent": BROWSER_UA}
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(url, headers=req_headers)
    t0 = time.monotonic()
    try:
        with urllib.request.urlopen(req, timeout=timeout, context=SSL_CTX) as resp:
            code = getattr(resp, "status", 200)
            data = resp.read(max_bytes)
            ms = max(1, int((time.monotonic() - t0) * 1000))
            return code, ms, resp.geturl(), data.decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        ms = max(1, int((time.monotonic() - t0) * 1000))
        return e.code, ms, url, ""
    except Exception:
        ms = max(1, int((time.monotonic() - t0) * 1000))
        return 0, ms, url, ""


def parse_m3u(text: str, source_id: str) -> list[dict]:
    channels: list[dict] = []
    cur_name = ""
    cur_group = ""
    cur_headers: dict[str, str] = {}
    cur_extinf = ""
    cur_opts: list[str] = []
    for raw in text.splitlines():
        line = raw.strip()
        if not line:
            continue
        if line.startswith("#EXTINF:"):
            m_grp = re.search(r'group-title="([^"]*)"', line)
            cur_group = m_grp.group(1).strip() if m_grp else ""
            cur_name = line.rsplit(",", 1)[-1].strip() if "," in line else ""
            if cur_extinf:  # an unfinished entry is replaced: drop its options and headers; ones before the first #EXTINF stay
                cur_opts = []
                cur_headers = {}
            cur_extinf = line
        elif line.startswith("#EXTHTTP:"):
            cur_opts.append(line)  # per-channel headers as JSON
            try:
                cur_headers.update({k: str(v) for k, v in json.loads(line.split(":", 1)[1]).items()})
            except Exception:
                pass
            continue
        elif line.startswith("#EXTVLCOPT:") or line.startswith("#KODIPROP:"):
            cur_opts.append(line)
            if line.startswith("#KODIPROP:"):
                prop = line.split(":", 1)[1].strip()
                if prop.lower().startswith("inputstream.adaptive.stream_headers="):  # probe with the stream's own headers
                    for kv in prop.split("=", 1)[1].split("&"):
                        k, _, v = kv.partition("=")
                        if k and v:
                            cur_headers[urllib.parse.unquote(k.strip())] = urllib.parse.unquote(v.strip())
                continue
            opt = line.split(":", 1)[1].strip()
            low = opt.lower()
            if low.startswith("http-user-agent="):
                cur_headers["User-Agent"] = opt.split("=", 1)[1].strip()
            elif low.startswith("http-referrer=") or low.startswith("http-referer="):
                cur_headers["Referer"] = opt.split("=", 1)[1].strip()
            elif low.startswith("http-origin="):
                cur_headers["Origin"] = opt.split("=", 1)[1].strip()
        elif line.startswith("#"):
            continue
        elif line.startswith("http://") or line.startswith("https://"):
            if not FILE_EXT_RE.search(line):
                channels.append({
                    "name": cur_name or line.rsplit("/", 1)[-1],
                    "group": cur_group,
                    "url": line,
                    "source": source_id,
                    "headers": dict(cur_headers),
                    "extinf": cur_extinf,
                    "opts": list(cur_opts),
                })
            cur_name = ""
            cur_group = ""
            cur_headers = {}
            cur_extinf = ""
            cur_opts = []
    return channels


def check_server(srv: dict) -> tuple[dict, list[dict]]:
    kind = srv["kind"]
    max_bytes = 64 * 1024 if kind == "epg" else 3 * 1024 * 1024
    code, ms, final_url, body = http_fetch(srv["url"], headers={"User-Agent": srv["ua"]}, timeout=12.0, max_bytes=max_bytes)

    channels: list[dict] = []
    status = "offline"
    note = ""

    if 200 <= code < 300:
        if kind == "epg":
            if "<tv" in body.lower() or "<?xml" in body.lower():
                status = "online"
                note = "valid XMLTV"
            else:
                status = "degraded"
                note = "unexpected payload"
        else:
            if "#EXTM3U" in body[:512]:
                channels = parse_m3u(body, srv["id"])
                status = "online" if channels else "degraded"
                note = f"{len(channels)} channels"
            elif body.lstrip().startswith("{") and '"channels"' in body[:4096]:
                status = "online"
                note = "OTT JSON payload"
            else:
                status = "degraded"
                note = "non-playlist response (e.g. WAF/redirect)"
    elif code in (403, 451, 503):
        status = "blocked"
        note = f"HTTP {code} (WAF/geo)"
    else:
        status = "offline"
        note = f"HTTP {code}" if code else "timeout/unreachable"

    result = {
        "id": srv["id"],
        "name": srv["name"],
        "kind": kind,
        "url": srv["url"],
        "status": status,
        "http_code": code,
        "latency_ms": ms,
        "channels_found": len(channels),
        "note": note,
    }
    return result, channels


def probe_stream(ch: dict) -> dict:
    headers = dict(ch.get("headers") or {})
    if "User-Agent" not in headers:
        headers["User-Agent"] = DEFAULT_UA
    code, ms, final_url, body = http_fetch(ch["url"], headers=headers, timeout=5.0, max_bytes=64 * 1024)

    status = "dead"
    trimmed = body.lstrip()
    low_url = ch["url"].lower()

    if 200 <= code < 300:
        if ".m3u8" in low_url or trimmed.startswith("#EXTM3U"):
            if trimmed.startswith("#EXTM3U"):
                if "#EXT-X-ENDLIST" in trimmed and "#EXT-X-STREAM-INF" not in trimmed:
                    status = "replay"
                else:
                    status = "live"
            else:
                status = "dead"
        elif ".mpd" in low_url or "<mpd" in trimmed[:512].lower():
            status = "live" if ("<mpd" in trimmed[:512].lower() or "<?xml" in trimmed[:64].lower()) else "dead"
        else:
            status = "live"
    elif code in (401, 403, 451):
        status = "blocked"
    else:
        status = "dead"

    return {
        "name": ch["name"],
        "source": ch["source"],
        "url": ch["url"],  # redacted before status.json is written
        "status": status,
        "http_code": code,
        "latency_ms": ms,
    }


def redact_url(url: str) -> str:
    """URL as written to the committed snapshots: no user:password, no "|key=value" player options and every query value
    replaced, so stream tokens and license keys from upstream playlists never land in git (secret scanners flag them on
    every PR that pulls main)."""
    try:
        u = urllib.parse.urlsplit(url.split("|", 1)[0])
        host = u.hostname or ""
        netloc = f"[{host}]" if ":" in host else host
        if u.port:
            netloc += f":{u.port}"
        query = "&".join(f"{k}=x" if v else k for k, v in urllib.parse.parse_qsl(u.query, keep_blank_values=True))
        return urllib.parse.urlunsplit((u.scheme, netloc, u.path, query, ""))
    except ValueError:  # bad port or address: keep nothing rather than stop the snapshot
        return "redacted"


def probe_key(url: str) -> str:
    """probes.json key for a stream: a hash, so the full (possibly tokenized) URL is not stored."""
    return hashlib.sha256(url.encode("utf-8")).hexdigest()[:24]


def is_priority_channel(name: str) -> bool:
    low = re.sub(r"[^a-z0-9\s]", " ", name.lower())
    low = re.sub(r"\s+", " ", low).strip()
    return any(p == low or low.startswith(p + " ") for p in PRIORITY_NAMES)


def select_probe_batch(all_channels: list[dict], slot: int, max_total: int = 600) -> list[dict]:
    # Deduplicate by URL
    seen: set[str] = set()
    unique: list[dict] = []
    for ch in all_channels:
        if ch["url"] not in seen:
            seen.add(ch["url"])
            unique.append(ch)

    priority = [c for c in unique if is_priority_channel(c["name"])]
    others = [c for c in unique if not is_priority_channel(c["name"])]

    # Every national stream each time (about 100), plus a rotating batch: the whole list takes about three hours
    selected = list(priority)
    rem = max(0, max_total - len(selected))
    if others and rem > 0:
        start = (slot * rem) % len(others)
        rot = others[start : start + rem]
        if len(rot) < rem:
            rot += others[: rem - len(rot)]
        selected.extend(rot)
    return selected


def render_markdown(payload: dict) -> str:
    s = payload["summary"]
    lines = [
        "# ONCE — Live Server & Stream Health Status",
        "",
        f"- **Last Checked (UTC):** `{payload['checked_at_utc']}`",
        f"- **Last Checked (WIB):** `{payload['checked_at_wib']}`",
        f"- **Batch Slot:** `{payload['batch_slot']}`",
        f"- **Servers Online:** `{s['servers_online']}/{s['servers_total']}`",
        f"- **Channels Probed:** `{s['channels_probed']}` (🟢 Live: `{s['channels_live']}` · 🟡 Blocked/Geo: `{s['channels_blocked']}` · 🟠 Replay: `{s['channels_replay']}` · 🔴 Dead: `{s['channels_dead']}`)",
        f"- **Average Live Latency:** `{s['avg_live_latency_ms']} ms`",
        "",
        "## Source & EPG Servers",
        "",
        "| Server | Type | Status | HTTP | Latency | Notes |",
        "|---|---|---|---:|---:|---|",
    ]
    icon_map = {
        "online": "🟢 online",
        "degraded": "🟡 degraded",
        "blocked": "🟡 blocked",
        "offline": "🔴 offline",
        "live": "🟢 live",
        "replay": "🟠 replay",
        "dead": "🔴 dead",
    }
    for srv in payload["servers"]:
        st = icon_map.get(srv["status"], srv["status"])
        lines.append(f"| {srv['name']} | `{srv['kind']}` | {st} | {srv['http_code']} | {srv['latency_ms']} ms | {srv['note']} |")

    lines.extend([
        "",
        "## Probed Channels (Fastest Live First)",
        "",
        "| Channel | Source | Status | HTTP | Latency |",
        "|---|---|---|---:|---:|",
    ])
    rank_order = {"live": 0, "replay": 1, "blocked": 2, "dead": 3}
    sorted_ch = sorted(payload["channels"], key=lambda c: (rank_order.get(c["status"], 9), c["latency_ms"]))
    for ch in sorted_ch[:50]:
        st = icon_map.get(ch["status"], ch["status"])
        safe_name = ch["name"].replace("|", "/")
        lines.append(f"| {safe_name} | `{ch['source']}` | {st} | {ch['http_code']} | {ch['latency_ms']} ms |")

    lines.append("")
    return "\n".join(lines)


# Trans TV and Trans7 in the station's own web player: apps from 4.1.0 on open these pages in it (OfficialPlayer.kt), so an
# installed app needs no update to get them. Not probed: a web page answers 200 whether or not the station plays.
OFFICIAL_PAGES = [
    ("TransTV.id", "Trans TV", "https://20.detik.com/watch/livestreaming-transtv?smartautoplay=true"),
    ("Trans7.id", "Trans7", "https://20.detik.com/watch/livestreaming-trans7?smartautoplay=true"),
]


def write_one_server(servers: list[dict], channels: list[dict], probed: list[dict], now: datetime.datetime) -> None:
    """Phase I: one merged playlist from every online M3U server, de-duplicated by stream URL, leaving out streams
    probed dead in the last two days. Only ~80 streams are probed per run, so liveness is remembered in probes.json."""
    ONCE_DIR.mkdir(parents=True, exist_ok=True)
    ts = int(now.timestamp())
    try:
        probes = json.loads(PROBES_JSON.read_text(encoding="utf-8"))
    except Exception:
        probes = {}
    probes = {(probe_key(k) if "://" in k else k): v for k, v in probes.items()}  # older files were keyed by URL
    for c in probed:
        key = probe_key(c["url"])
        prev = probes.get(key, {})
        n = prev.get("n", 1) + 1 if prev.get("status") == c["status"] else 1
        probes[key] = {"status": c["status"], "at": ts, "n": n, "code": c.get("http_code", 0)}
    probes = {u: p for u, p in probes.items() if ts - p.get("at", 0) < 7 * 86400}  # forget week-old results

    online = {s["id"] for s in servers if s["status"] == "online" and s["kind"] == "m3u"}
    order = [s["id"] for s in SERVERS if s["id"] in online]  # SERVERS order = preference
    seen: set[str] = set()
    lines = ["#EXTM3U"]
    kept = dropped = 0
    for sid in order:
        for ch in (c for c in channels if c["source"] == sid):
            url = ch["url"]
            if url in seen:
                continue
            seen.add(url)
            p = probes.get(probe_key(url))
            # live-only, without punishing one flaky probe: replay-only at once, dead after two runs in a row or a 404/410
            if p and ts - p["at"] < DEAD_FOR_S and (p["status"] == "replay" or (p["status"] == "dead" and (p.get("n", 1) >= 2 or p.get("code") in (404, 410)))):
                dropped += 1
                continue
            lines.append(ch.get("extinf") or f'#EXTINF:-1 group-title="{ch["group"]}",{ch["name"]}')
            lines.extend(ch.get("opts") or [])
            lines.append(url)
            kept += 1
    if seen:
        for tvg_id, name, url in OFFICIAL_PAGES:
            if url not in seen:
                lines += [f'#EXTINF:-1 tvg-id="{tvg_id}" group-title="Indonesia Channels",{name}', url]
                kept += 1
    PROBES_JSON.write_text(json.dumps(probes, indent=0, sort_keys=True) + "\n", encoding="utf-8")  # kept even if nothing is published
    if not seen:  # every source failed this run: keep the last good playlist (an all-dead result is still written)
        print("[sentinel] one-server: no channels collected, keeping the previous live.m3u")
        return
    LIVE_M3U.write_text("\n".join(lines) + "\n", encoding="utf-8")
    SERVERS_JSON.write_text(json.dumps({
        "schema_version": 1,
        "updated_at_utc": now.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "playlist": "live.m3u",
        "channels": kept,
        "left_out_not_live": dropped,
        "sources": [{"id": s["id"], "name": s["name"], "url": s["url"], "status": s["status"]} for s in servers if s["kind"] == "m3u"],
        "guides": [s["url"] for s in SERVERS if s["kind"] == "epg" and any(r["id"] == s["id"] and r["status"] == "online" for r in servers)],
    }, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"[sentinel] one-server: live.m3u {kept} channels ({dropped} recently dead or replay-only left out)")


CLEAN_RE = re.compile(r"\[[^\]]*\]|\([^)]*\)|\b(?:hd|fhd|uhd|sd|4k)\b", re.IGNORECASE)


def channel_name(name: str) -> str:
    return re.sub(r"\s+", " ", CLEAN_RE.sub(" ", name)).strip(" -|.")


def channel_id(name: str) -> str:
    """The same channel in different lists: "Trans TV HD (720p)" and "TransTV" are one. "" when nothing is left."""
    return re.sub(r"[^a-z0-9]", "", channel_name(name).lower())


def channel_states(channels: list[dict], probes: dict) -> list[dict]:
    """One state per channel. up: a source plays. limited: none plays from here, but one answers "not in your country" (this
    check runs abroad). down: every source failed twice in a row or is gone. unknown: not checked yet, or not sure yet."""
    groups: dict[str, dict] = {}
    seen: set[tuple[str, str]] = set()
    for ch in channels:
        cid = channel_id(ch["name"])
        if not cid or "://" in ch["name"] or (len(cid) > 30 and " " not in ch["name"]) or (cid, ch["url"]) in seen:
            continue
        seen.add((cid, ch["url"]))
        g = groups.setdefault(cid, {"id": cid, "name": channel_name(ch["name"]), "national": False, "up": 0, "limited": 0, "down": 0, "unsure": 0})
        g["national"] = g["national"] or is_priority_channel(channel_name(ch["name"]))
        p = probes.get(probe_key(ch["url"]))
        status = p["status"] if p else ""
        if status == "live":
            g["up"] += 1
        elif status == "blocked" or (status == "dead" and "geo-blocked" in ch["name"].lower()):
            g["limited"] += 1
        elif status == "replay" or (status == "dead" and (p.get("n", 1) >= 2 or p.get("code") in (404, 410))):
            g["down"] += 1
        else:
            g["unsure"] += 1
    out = []
    for cid in sorted(groups):
        g = groups[cid]
        unsure = g.pop("unsure")
        g["state"] = "up" if g["up"] else "limited" if g["limited"] else "unknown" if unsure else "down"
        out.append({k: v for k, v in g.items() if v})  # zeros and false are left out
    return out


def write_channels(channels: list[dict], now: datetime.datetime) -> None:
    if not channels:  # every list failed this run: keep the last report
        return
    states = channel_states(channels, json.loads(PROBES_JSON.read_text(encoding="utf-8")))
    # one line per channel, without times: a commit only holds what changed
    rows = ",\n".join(json.dumps(c, ensure_ascii=False, sort_keys=True, separators=(",", ":")) for c in states)
    CHANNELS_JSON.write_text('{"schema_version": 1, "checked_at_utc": "%s", "channels": [\n%s\n]}\n' % (now.strftime("%Y-%m-%dT%H:%M:%SZ"), rows), encoding="utf-8")


def main() -> int:
    now_utc = datetime.datetime.now(datetime.timezone.utc)
    wib = datetime.timezone(datetime.timedelta(hours=7))
    now_wib = now_utc.astimezone(wib)
    # 48 half-hour slots per day
    batch_slot = now_utc.hour * 2 + (1 if now_utc.minute >= 30 else 0)

    server_results: list[dict] = []
    collected_channels: list[dict] = []

    with concurrent.futures.ThreadPoolExecutor(max_workers=len(SERVERS)) as pool:
        futs = [pool.submit(check_server, srv) for srv in SERVERS]
        for fut in futs:
            res, chs = fut.result()
            server_results.append(res)
            collected_channels.extend(chs)

    batch = select_probe_batch(collected_channels, batch_slot)
    channel_results: list[dict] = []
    if batch:
        with concurrent.futures.ThreadPoolExecutor(max_workers=40) as pool:
            channel_results = list(pool.map(probe_stream, batch))
            again = [i for i, r in enumerate(channel_results) if r["status"] == "dead" and r["http_code"] not in (404, 410)]
            for i, r in zip(again, pool.map(probe_stream, [batch[i] for i in again])):  # one slow answer is not a dead stream
                if r["status"] != "dead":
                    channel_results[i] = r

    live_latencies = [c["latency_ms"] for c in channel_results if c["status"] == "live"]
    avg_latency = int(sum(live_latencies) / len(live_latencies)) if live_latencies else 0

    payload = {
        "schema_version": 1,
        "checked_at_utc": now_utc.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "checked_at_wib": now_wib.strftime("%Y-%m-%d %H:%M:%S WIB"),
        "batch_slot": batch_slot,
        "summary": {
            "servers_total": len(server_results),
            "servers_online": sum(1 for r in server_results if r["status"] == "online"),
            "servers_degraded_or_blocked": sum(1 for r in server_results if r["status"] in ("degraded", "blocked")),
            "servers_offline": sum(1 for r in server_results if r["status"] == "offline"),
            "channels_discovered": len(collected_channels),
            "channels_probed": len(channel_results),
            "channels_live": sum(1 for c in channel_results if c["status"] == "live"),
            "channels_replay": sum(1 for c in channel_results if c["status"] == "replay"),
            "channels_blocked": sum(1 for c in channel_results if c["status"] == "blocked"),
            "channels_dead": sum(1 for c in channel_results if c["status"] == "dead"),
            "avg_live_latency_ms": avg_latency,
        },
        "servers": server_results,
        "channels": [{**c, "url": redact_url(c["url"])} for c in channel_results if is_priority_channel(c["name"])],
    }

    try:  # the playlist step must never stop status.json from being written
        write_one_server(server_results, collected_channels, channel_results, now_utc)
    except Exception as e:
        print(f"[sentinel] one-server failed: {e!r}")
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    try:
        write_channels(collected_channels, now_utc)
    except Exception as e:
        print(f"[sentinel] channels failed: {e!r}")
    STATUS_JSON.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    STATUS_MD.write_text(render_markdown(payload), encoding="utf-8")

    s = payload["summary"]
    print(
        f"[sentinel] servers {s['servers_online']}/{s['servers_total']} online | "
        f"channels {s['channels_live']}/{s['channels_probed']} live "
        f"(avg {s['avg_live_latency_ms']} ms)"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
