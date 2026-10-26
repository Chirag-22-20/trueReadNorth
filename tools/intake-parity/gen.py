import json, copy, importlib.util, sys
spec = importlib.util.spec_from_file_location("v", "validate_app_payload.py")
v = importlib.util.module_from_spec(spec); spec.loader.exec_module(v)
C = v.CONTRACT; F = C["fields"]

def base():
    r = {k: None for k in F}
    r.update({
      "record_id": "SBPDCL#12523#5301#2026-10-01", "status": "PENDING",
      "pending_at": "2026-10-23T13:02:30+05:30", "reading_date": "2026-10-23", "discom": "SBPDCL",
      "section_code": "5301", "consumer_account_no": "12523", "read_at": "2026-10-23T13:02:30+05:30",
      "billing_month": "2026-10-01", "source": "android-app", "attempts": 0, "status_discom": "PENDING#SBPDCL",
      "received_at": "2026-10-23T13:02:31+05:30",
      "raw_record": {"cons_ac_no": "12523", "prsnt_rdng": "6350", "is_spoofed": False, "prev_md": ""},
      "office": {"zone_name": "Patna", "circle_name": "Patna East", "division_name": "Kankarbagh", "subdivision_name": "Kankarbagh 1", "subdivision_code": "5301"},
      "reader": {"phone_no": "9876543210"}, "agency": {"agency_name": "Sujanix", "agency_type": "MR"},
      "agency_code": "AG01", "reader_code": "MR123", "meter_status_code": "Ok", "meter_phase_code": "1",
      "abnormality_code": "Everything is Ok", "kwh_ocr_status_code": "Passed",
      "billing_area_code": "A1", "consumer_name": "Test Consumer", "tariff_category": "DS-II",
      "meter_serial_no": "MTR0001", "meter_type": "digital", "previous_read_date": "2026-08-20",
      "previous_reading": "6000", "kwh_reading": "6350", "kwh_ocr_reading": "6350",
      "kwh_img_key": "https://sujanix.s3.amazonaws.com/meter-images/October-2026/5301/kwh_12523.jpg",
      "reader_remark": "rmk", "latitude": "25.594095", "longitude": "85.137566", "is_spoofed": False,
      "md_reading": "7.04", "md_ocr_reading": "7.04", "md_ocr_status": "Passed",
      "pf_reading": "0.95", "pf_ocr_reading": "0.95", "pf_ocr_status": "Passed",
      "kvah_reading": "3827", "kvah_ocr_reading": "3827", "kvah_ocr_status": "Passed",
      "calculated_kva": "7.41", "calculated_kvah": "3830",
    })
    return r

def wire_val(x):
    if x is None: return {"NULL": True}
    if isinstance(x, bool): return {"BOOL": x}
    if isinstance(x, str): return {"S": x}
    if isinstance(x, (int, float)): return {"N": str(x)}
    if isinstance(x, dict): return {"M": {k: wire_val(y) for k, y in x.items()}}
    if isinstance(x, list): return {"L": [wire_val(y) for y in x]}
    return {"S": str(x)}

def wire(r):
    out = {}
    for k, x in r.items():
        t = F.get(k, {}).get("ddb_type")
        if x is None: out[k] = {"NULL": True}
        elif t == "S": out[k] = {"S": x if isinstance(x, str) else ("True" if x is True else "False" if x is False else str(x))}
        elif t == "N": out[k] = {"N": str(x)}
        elif t == "BOOL" and isinstance(x, bool): out[k] = {"BOOL": x}
        elif t == "M" and isinstance(x, dict): out[k] = wire_val(x)
        else: out[k] = wire_val(x)
    return out

cases = []
def case(name, **changes):
    r = base()
    for k, x in changes.items():
        if x == "__DEL__": r.pop(k, None)
        else: r[k] = x
    cases.append((name, wire(r)))
def raw_case(name, item): cases.append((name, item))

case("valid_digital")
case("valid_analog_defaults", meter_type="analog", kwh_reading="09759", kwh_ocr_reading="09759", md_reading="5.0", md_ocr_reading="5.0", pf_reading="0.9", pf_ocr_reading="0.9", kvah_reading="09759", kvah_ocr_reading="09759")
case("valid_door_locked", meter_status_code="Door Locked", kwh_reading=None, kwh_ocr_reading=None, md_reading=None, md_ocr_reading=None, pf_reading=None, pf_ocr_reading=None, kvah_reading=None, kvah_ocr_reading=None, calculated_kva=None, calculated_kvah=None)
case("valid_ekwh", ekwh_reading="12", ekwh_ocr_reading="11", ekvah_reading="13", ekvah_ocr_reading="13")
case("valid_all_null_optionals", **{k: None for k, s in F.items() if s["required"] != "REQUIRED" and k not in ("raw_record","office","agency_code")})
case("today_style_kwh_not_found", kwh_ocr_reading="Not Found")
case("sentinel_na", consumer_name="N/A")
case("sentinel_dash", meter_type="-")
case("sentinel_null_text", reader_remark="null")
case("sentinel_spaces", tariff_category="  none ")
case("empty_string_optional", consumer_name="")
case("missing_record_id", record_id=None)
case("blank_section", section_code="  ")
case("missing_discom", discom=None)
case("missing_read_at", read_at=None)
case("deleted_status", status="__DEL__")
case("status_wrong", status="pending")
case("discom_lower", discom="sbpdcl", record_id="sbpdcl#12523#5301#2026-10-01")
case("discom_unknown", discom="XYZ", record_id="XYZ#12523#5301#2026-10-01")
case("discom_north", discom="NBPDCL", record_id="NBPDCL#12523#5301#2026-10-01", status_discom="PENDING#NBPDCL")
case("record_id_wrong_month", record_id="SBPDCL#12523#5301#2026-09-01")
case("record_id_order", record_id="12523#SBPDCL#5301#2026-10-01")
case("read_at_no_offset", read_at="2026-10-23 13:02:30", pending_at="2026-10-23 13:02:30")
case("read_at_utc", read_at="2026-10-23T07:32:30Z", pending_at="2026-10-23T07:32:30Z")
case("read_at_millis", read_at="2026-10-23T13:02:30.123+05:30", pending_at="2026-10-23T13:02:30.123+05:30")
case("pending_differs", pending_at="2026-10-23T13:02:31+05:30")
case("received_bad", received_at="1792745994914")
case("synced_at_bad", synced_at="2026-10-23")
case("prev_date_ddmmyyyy", previous_read_date="20-08-2026")
case("prev_date_slash", previous_read_date="2026/08/20")
case("billing_month_not_first", billing_month="2026-10-23", record_id="SBPDCL#12523#5301#2026-10-23")
case("billing_month_other_month", billing_month="2026-09-01", record_id="SBPDCL#12523#5301#2026-09-01")
case("reading_date_mismatch", reading_date="2026-10-22")
case("reading_date_bad", reading_date="23-10-2026")
case("pf_kwh_on_pf_screen", pf_reading="6507")
case("pf_15", pf_ocr_reading="15.2")
case("pf_10", pf_reading="10")
case("pf_9999", pf_reading="9.999")
case("pf_negative", pf_reading="-0.95")
case("kwh_not_number", kwh_reading="63S0")
case("kwh_comma", kwh_reading="6,350")
case("kwh_huge", kwh_reading="12345678901")
case("kwh_ok_big", kwh_reading="9999999999.99")
case("kwh_spaces", kwh_reading=" 6350 ")
case("kwh_plus", kwh_reading="+6350")
case("kwh_leading_dot", kwh_reading=".5")
case("md_too_big", md_reading="12345678")
case("lat_1000", latitude="1000.5")
case("lat_many_decimals", latitude="25.59409512345")
case("long_negative", longitude="-85.137566")
case("calc_kva_decimal", calculated_kva="5.555")
case("name_101", consumer_name="x" * 101)
case("name_100", consumer_name="x" * 100)
case("name_unicode", consumer_name="राम कुमार")
case("remark_256", reader_remark="r" * 256)
case("acno_21", consumer_account_no="1" * 21, record_id="SBPDCL#" + "1"*21 + "#5301#2026-10-01")
case("section_21", section_code="5"*21, record_id="SBPDCL#12523#" + "5"*21 + "#2026-10-01")
case("abnormality_101", abnormality_code="a" * 101)
case("phase_11", meter_phase_code="p" * 11)
case("pf_status_21", pf_ocr_status="s" * 21)
case("spoof_string", is_spoofed="false")
case("spoof_true", is_spoofed=True)
case("img_quoted", kwh_img_key='"https://x/y.jpg"')
case("img_quote_end", md_img_key='https://x/y.jpg"')
case("img_long", pf_img_key="https://" + "a" * 200)
case("unknown_field", ocr_kvah_status="Passed")
case("no_raw_record", raw_record="__DEL__")
case("no_office", office="__DEL__")
case("no_agency_code", agency_code=None)
case("many_errors", kwh_ocr_reading="Not Found", pf_reading="6507", is_spoofed="false", previous_read_date="20-08-2026", read_at="2026-10-23 13:02:30", ocr_kvah_status="Passed")
# raw wire variations the mapper may emit
item = wire(base()); item["kwh_reading"] = {"N": "6350"}; raw_case("numeric_as_N", item)
item = wire(base()); item["attempts"] = {"S": "0"}; raw_case("attempts_as_S", item)

out = []
for name, item in cases:
    v.ERRORS.clear(); v.WARNINGS.clear()
    p, typed = v.unwrap(copy.deepcopy(item))
    v.check_intake(p, typed)
    out.append({"name": name, "item": item, "errors": [f for f, _ in v.ERRORS], "warnings": [f for f, _ in v.WARNINGS]})

# failed-table fixtures
fcases = []
good_failed = {"record_id": {"S": "FAILED#0123456789abcdef01234567"}, "failed_at": {"S": "2026-10-23T13:05:00+05:30"},
  "failed_date": {"S": "2026-10-23"}, "error_code": {"S": "VALUE_OUT_OF_RANGE"}, "error_message": {"S": "pf_reading: does not fit"},
  "error_field": {"S": "pf_reading"}, "discom": {"S": "SBPDCL"}, "source": {"S": "android-app"},
  "payload": {"M": {"kwh_reading": {"S": "6350"}}}, "payload_json": {"S": "{\"kwh_reading\":\"6350\"}"},
  "consumer_account_no": {"S": "12523"}, "section_code": {"S": "5301"}, "reader_code": {"S": "MR123"},
  "app_version": {"S": "7.2.14"}, "device_id": {"NULL": True}, "attempt_count": {"N": "1"}}
def fcase(name, **ch):
    it = copy.deepcopy(good_failed)
    for k, x in ch.items():
        if x == "__DEL__": it.pop(k, None)
        else: it[k] = x
    fcases.append((name, it))
fcase("failed_valid")
fcase("failed_with_status", status={"S": "PENDING"})
fcase("failed_bad_id", record_id={"S": "FAILED#XYZ"})
fcase("failed_date_mismatch", failed_date={"S": "2026-10-22"})
fcase("failed_code_lower", error_code={"S": "bad_code"})
fcase("failed_missing_payload", payload="__DEL__")
fcase("failed_extra", foo={"S": "bar"})
fout = []
for name, item in fcases:
    v.ERRORS.clear(); v.WARNINGS.clear()
    p, typed = v.unwrap(copy.deepcopy(item))
    v.check_failed(p)
    fout.append({"name": name, "item": item, "errors": [f for f, _ in v.ERRORS], "warnings": [f for f, _ in v.WARNINGS]})

json.dump({"generated_by": "validate_app_payload.py (contract with latitude/longitude numeric(9,6))",
           "intake": out, "failed": fout}, open("fixtures.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(len(out), "intake +", len(fout), "failed fixtures")
for o in out:
    print(f'{o["name"]:28} E={o["errors"]} W={o["warnings"]}')
