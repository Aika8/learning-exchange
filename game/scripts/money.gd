## Money is integer minor units underneath (CLAUDE.md); only formatting and parsing touch decimals, never with floats.
class_name Money
extends RefCounted


## 1234567 with scale 2 → "12 345,67" (ru) or "12,345.67" (en).
static func format(minor: int, scale: int, locale: String) -> String:
	var negative := minor < 0
	var digits := str(absi(minor)).lpad(scale + 1, "0")
	var whole := digits.substr(0, digits.length() - scale)
	var frac := digits.substr(digits.length() - scale) if scale > 0 else ""
	var group := " " if locale == "ru" else ","
	var decimal := "," if locale == "ru" else "."
	var grouped := ""
	for i in whole.length():
		if i > 0 and (whole.length() - i) % 3 == 0:
			grouped += group
		grouped += whole[i]
	return ("−" if negative else "") + grouped + ((decimal + frac) if scale > 0 else "")


## "100.5" or "100,50" with scale 2 → 10050. Returns -1 for anything that is not a positive amount.
## locale "en" reads what format(…, "en") writes: "," groups by three (strictly), "." is the decimal point, so
## "12,345.67" → 1234567 and "1,5" → -1. Any other locale ("ru", "") keeps the old reading: spaces group,
## "," or "." is the decimal point. See DECISIONS.md (LE-231).
static func parse(text: String, scale: int, locale := "") -> int:
	var t := text.strip_edges()
	var pattern := "^(\\d+)(?:\\.(\\d*))?$"
	if locale == "en":
		pattern = "^(\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.(\\d*))?$"
	else:
		t = t.replace(" ", "").replace(",", ".")
	var re := RegEx.create_from_string(pattern)
	var m := re.search(t)
	if m == null:
		return -1
	var frac := m.get_string(2)
	if frac.length() > scale:
		return -1
	var all := m.get_string(1).replace(",", "") + frac.rpad(scale, "0")
	if all.length() > 18:
		return -1
	var minor := all.to_int()
	return minor if minor > 0 else -1


## Fee in minor units, rounded down like the engine (Instrument.fee): notional × bps / 10 000.
## Split as (notional / 10 000) × bps + (notional % 10 000) × bps / 10 000 — the same number, but it does not wrap
## int64 for a notional near the limit (engine fee_bps < 10 000, so the result never exceeds the notional).
static func fee(notional: int, fee_bps: int) -> int:
	@warning_ignore("integer_division")
	return notional / 10000 * fee_bps + notional % 10000 * fee_bps / 10000
