#!/usr/bin/env python3
"""
Check a reading the app is about to write into TrueReadIntakeSouth/North.

    python3 validate_app_payload.py reading.json
    python3 validate_app_payload.py reading.json --failed     # a failed-table item
    cat reading.json | python3 validate_app_payload.py -

Accepts either plain JSON ({"kwh_reading": "1250.5"}) or DynamoDB wire format
({"kwh_reading": {"S": "1250.5"}}) and tells them apart automatically.

WHY THIS EXISTS
---------------
The validator Lambda used to coerce and range-check every value before it
reached DynamoDB. With it removed, nothing between the app and Postgres does:
the consumer's own docstring says "the validator already coerced every value
against its column type". A value that does not fit its column is not caught
until the INSERT, and the reading ends up in a failed table instead of
meter_reading.

So run this in the backend's test suite, or port the same checks into the
Android client. Exit code 0 = would land, 1 = would be rejected.
"""
import json
import re
import sys
from decimal import Decimal, InvalidOperation
from pathlib import Path

CONTRACT = json.loads(
    (Path(__file__).with_name("app_payload_contract.json")).read_text(encoding="utf-8")
)

ERRORS, WARNINGS = [], []
def err(f, m):  ERRORS.append((f, m))
def warn(f, m): WARNINGS.append((f, m))

ISO_DATE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
ISO_TS   = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?([+-]\d{2}:\d{2}|Z)$")


def unwrap(payload):
    """DynamoDB wire format -> plain values, if that is what we were given."""
    def one(v):
        if not isinstance(v, dict) or len(v) != 1:
            return v
        (t, val), = v.items()
        if t not in {"S", "N", "BOOL", "M", "L", "NULL", "SS", "NS", "B"}:
            return v
        if t == "N":    return val            # keep the text; that is the point
        if t == "BOOL": return bool(val)
        if t == "NULL": return None
        if t == "M":    return {k: one(x) for k, x in val.items()}
        if t == "L":    return [one(x) for x in val]
        return val
    looks_typed = any(
        isinstance(v, dict) and len(v) == 1 and next(iter(v)) in {"S","N","BOOL","M","L","NULL"}
        for v in payload.values()
    )
    return ({k: one(v) for k, v in payload.items()}, True) if looks_typed else (payload, False)


def check_intake(p, typed):
    rules  = CONTRACT["validation_rules"]
    fields = CONTRACT["fields"]
    sentinels = set(rules["null_sentinels"])

    # 1. unknown names -- the single most common failure, because nothing
    #    complains: the consumer just reads None and the column lands NULL.
    for k in p:
        if k not in fields:
            err(k, "not a field the consumer reads -- it will be silently ignored")

    # 2. required
    for name, spec in fields.items():
        if spec["required"] == "REQUIRED":
            v = p.get(name)
            if v is None or (isinstance(v, str) and not v.strip()):
                err(name, "REQUIRED and missing/blank")

    # 3. sentinels sent as text instead of omitted
    for k, v in p.items():
        if isinstance(v, str) and v.strip().lower() in sentinels and v != "":
            err(k, f"{v!r} is a null sentinel -- OMIT the attribute instead of sending the text")

    # 4. the literals the index depends on
    if p.get("status") not in (None, "PENDING"):
        err("status", f'must be exactly "PENDING", got {p["status"]!r} -- '
                      "the consumer queries status-index for that literal")
    d = p.get("discom")
    if d and d not in ("SBPDCL", "NBPDCL"):
        err("discom", f"{d!r} is not SBPDCL or NBPDCL (upper case)")

    # 5. record_id shape
    rid = p.get("record_id")
    if rid:
        want = "#".join(str(p.get(k, "")) for k in
                        ("discom", "consumer_account_no", "section_code", "billing_month"))
        if rid != want:
            err("record_id", f"must be discom#consumer_account_no#section_code#billing_month\n"
                             f"          expected {want!r}\n"
                             f"          got      {rid!r}")

    # 6. timestamps
    for f in rules["timestamp_fields"]:
        v = p.get(f)
        if v is None:
            continue
        if not ISO_TS.match(str(v)):
            err(f, f"{v!r} is not ISO 8601 with an offset (e.g. 2026-10-23T10:30:00+05:30). "
                   "Without an offset Postgres reads it as UTC and the billing month can shift")
        elif str(v).endswith("Z") or str(v).endswith("+00:00"):
            warn(f, "is UTC; everything else in this pipeline is +05:30. Consistent zones "
                    "make the staging tables readable without mental conversion")

    # 7. dates
    for f in rules["date_fields"] + ["billing_month", "reading_date"]:
        v = p.get(f)
        if v is not None and not ISO_DATE.match(str(v)):
            err(f, f"{v!r} must be YYYY-MM-DD. Nothing converts dd-mm-yyyy any more")
    bm = p.get("billing_month")
    if bm and ISO_DATE.match(str(bm)) and not str(bm).endswith("-01"):
        err("billing_month", f"{bm!r} must be the FIRST of the month (YYYY-MM-01)")

    # 8. the derived keys must agree with read_at
    ra = p.get("read_at")
    if ra and ISO_TS.match(str(ra)):
        if p.get("reading_date") and p["reading_date"] != str(ra)[:10]:
            err("reading_date", f"must be read_at[:10] = {str(ra)[:10]!r}, got {p['reading_date']!r}")
        if p.get("pending_at") and p["pending_at"] != ra:
            warn("pending_at", "normally identical to read_at")
        if bm and str(bm)[:7] != str(ra)[:7]:
            err("billing_month", f"{bm!r} does not match read_at month {str(ra)[:7]!r}")

    # 9. numerics against the real column
    for f, (prec, scale) in rules["numeric_limits"].items():
        if f not in p or p[f] is None:
            continue
        raw = p[f]
        if isinstance(raw, bool):
            err(f, "is a boolean but the column is numeric"); continue
        try:
            dec = Decimal(str(raw))
        except (InvalidOperation, ValueError):
            err(f, f"{raw!r} is not a number (column numeric({prec},{scale}))"); continue
        if abs(dec) >= Decimal(10) ** (prec - scale):
            err(f, f"{raw!r} does not fit numeric({prec},{scale}) -- "
                   f"at most {prec - scale} digits before the decimal point")
        if typed and isinstance(p[f], str) and str(dec) != str(raw).strip():
            warn(f, f"{raw!r} is stored as the number {dec} -- send it as S, not N, "
                    "if the exact text matters ('000' becomes 0 in an N attribute)")

    # 10. text lengths
    for f, lim in {**rules["varchar_limits"], **rules["code_limits"]}.items():
        v = p.get(f)
        if isinstance(v, str) and len(v) > lim:
            err(f, f"{len(v)} chars exceeds the {lim}-char column")

    # 11. booleans
    v = p.get("is_spoofed")
    if v is not None and not isinstance(v, bool):
        err("is_spoofed", f"must be a DynamoDB BOOL, got {type(v).__name__} {v!r}. "
                          'The consumer does `if row.get("is_spoofed")` and the STRING "false" '
                          "is truthy in Python, so it would tag a clean reading as spoofed")

    # 12. image keys
    for f in rules["image_key_fields"]:
        v = p.get(f)
        if isinstance(v, str) and (v.startswith('"') or v.endswith('"')):
            err(f, "has surrounding double quotes. The validator used to strip them; "
                   "nothing does now, so the quotes are stored and the link breaks")

    # 13. the things that are legal but cost you later
    if "raw_record" not in p:
        warn("raw_record", "absent. If this reading is ever rejected, the failed table "
                           "holds only the mapped fields -- not what the device actually produced")
    if "office" not in p:
        warn("office", "absent. A section the database has not seen is still created, but with "
                       "zone/circle/division blank, permanently")
    if not p.get("agency_code"):
        warn("agency_code", "absent -- every reading from this app carries a NULL agency_id")


def check_failed(p):
    spec = CONTRACT["failed_table"]["fields"]
    for k in p:
        if k not in spec:
            warn(k, "not a field the tooling reads (harmless, but unused)")
    for name, s in spec.items():
        if s["required"] == "REQUIRED" and not p.get(name):
            err(name, "REQUIRED on a failed item and missing")
    if "status" in p or "pending_at" in p:
        err("status", "a failed item must NOT carry status/pending_at. The failed tables have no "
                      "status-index, and adding it would let a failed record be retried into "
                      "Postgres by accident")
    rid = p.get("record_id", "")
    if rid and not re.fullmatch(r"FAILED#[0-9a-f]{24}", str(rid)):
        err("record_id", f"{rid!r} must be FAILED#<24 lowercase hex> (sha256 of the record, "
                         "truncated) so the same bad record resent replaces itself")
    fa, fd = p.get("failed_at"), p.get("failed_date")
    if fa and fd and fd != str(fa)[:10]:
        err("failed_date", f"must be failed_at[:10] = {str(fa)[:10]!r}")
    code = p.get("error_code")
    if code and not re.fullmatch(r"[A-Z][A-Z0-9_]*", str(code)):
        err("error_code", f"{code!r} should be SCREAMING_SNAKE_CASE -- it is the hash key of "
                          "error-index and is grouped on in triage")


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    failed_mode = "--failed" in sys.argv
    if not args:
        print(__doc__); sys.exit(2)
    text = sys.stdin.read() if args[0] == "-" else Path(args[0]).read_text(encoding="utf-8")
    try:
        payload = json.loads(text)
    except json.JSONDecodeError as e:
        print(f"not valid JSON: {e}"); sys.exit(1)
    if isinstance(payload, list):
        print(f"got a list of {len(payload)} -- checking each\n")
        bad = 0
        for i, rec in enumerate(payload):
            ERRORS.clear(); WARNINGS.clear()
            p, typed = unwrap(rec)
            check_failed(p) if failed_mode else check_intake(p, typed)
            if ERRORS:
                bad += 1
                print(f"record {i} ({p.get('consumer_account_no','?')}): {len(ERRORS)} error(s)")
                for f, m in ERRORS:
                    print(f"   {f}: {m}")
        print(f"\n{len(payload) - bad} of {len(payload)} would land")
        sys.exit(1 if bad else 0)

    p, typed = unwrap(payload)
    print(f"format: {'DynamoDB wire' if typed else 'plain JSON'}   "
          f"{'FAILED item' if failed_mode else 'intake item'}   {len(p)} attributes\n")
    check_failed(p) if failed_mode else check_intake(p, typed)

    for f, m in ERRORS:
        print(f"  ERROR  {f}: {m}")
    for f, m in WARNINGS:
        print(f"  warn   {f}: {m}")
    print()
    if ERRORS:
        print(f"{len(ERRORS)} error(s), {len(WARNINGS)} warning(s) -- this reading would NOT land")
        sys.exit(1)
    print(f"0 errors, {len(WARNINGS)} warning(s) -- this reading would land")
    sys.exit(0)


if __name__ == "__main__":
    main()
