## Pure order-form logic: validates what the player typed and builds a contract `PlaceOrderRequest`.
class_name OrderDraft
extends RefCounted

var instrument: String = "SILK-SPARK"
var side: String = "BUY"  ## BUY | SELL
var type: String = "LIMIT"  ## LIMIT | MARKET
var price_text: String = ""
var qty_text: String = ""
var price_scale: int = 2
var qty_scale: int = 0
## What the order may spend, in minor units of the asset it reserves (base for SELL, quote for BUY); -1 = unknown, no check.
var available: int = -1
var fee_bps: int = 0  ## added to a limit buy's notional, like the engine's reserve
## How price_text and qty_text are read (Money.parse): "en" reads "1,234.50"; "" (default) keeps the old reading.
var locale: String = ""

const INT64_MAX := 9223372036854775807


## Empty string when the draft can be sent, else why not: "qty", "price", "too_large" or "balance".
func invalid_reason() -> String:
	if qty() <= 0:
		return "qty"
	if type == "LIMIT" and price_minor() <= 0:
		return "price"
	if type == "LIMIT" and not _fits_int64():
		return "too_large"
	if available >= 0 and _spend() > available:
		return "balance"
	return ""


## What the engine reserves for this draft (Exchange.place): qty for a sell, notional + fee for a limit buy,
## -1 when it is unknown before matching (market buy).
func _spend() -> int:
	if side == "SELL":
		return qty()
	if type == "LIMIT":
		var n := price_minor() * qty()
		return n + Money.fee(n, fee_bps)
	return -1


## The engine rejects a limit order whose price × qty, notional × fee_bps or notional + fee leaves int64
## (Math.multiplyExact / addExact → INVALID_ORDER); the form must not compute those numbers wrapped.
func _fits_int64() -> bool:
	var p := price_minor()
	var q := qty()
	@warning_ignore("integer_division")
	if p > INT64_MAX / q:
		return false
	var n := p * q
	@warning_ignore("integer_division")
	if fee_bps > 0 and n > INT64_MAX / fee_bps:
		return false
	return n <= INT64_MAX - Money.fee(n, fee_bps)


func price_minor() -> int:
	return Money.parse(price_text, price_scale, locale)


func qty() -> int:
	return Money.parse(qty_text, qty_scale, locale)


func is_valid() -> bool:
	return invalid_reason().is_empty()


## Empty dictionary when invalid.
func to_request() -> Dictionary:
	if not is_valid():
		return {}
	var body := {"instrument": instrument, "side": side, "type": type, "qty": qty()}
	if type == "LIMIT":
		body["price"] = price_minor()
	return body


## Notional of a limit order in quote minor units (-1 for market or invalid).
func notional() -> int:
	if type != "LIMIT" or not is_valid():
		return -1
	return price_minor() * qty()
