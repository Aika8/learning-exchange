## Pure view model of the order book: turns a contract `BookSnapshot` into rows the Ladder draws.
## JSON numbers arrive as floats in Godot; they are converted to int at this boundary (exact below 2^53).
## Prices and quantities are integer minor units (BookLevel in api/openapi.yaml): a fractional number is never
## truncated — the level (or lastPrice/ts) is treated as malformed instead, like MarketStream.valid_trades does.
class_name BookModel
extends RefCounted

var instrument: String = ""
var bids: Array[Dictionary] = []  ## {price:int, qty:int, orders:int}, highest first
var asks: Array[Dictionary] = []  ## lowest first
var last_price: int = -1  ## -1 = no trades yet
var ts: int = 0


static func from_snapshot(data: Dictionary) -> BookModel:
	var m := BookModel.new()
	m.instrument = str(data.get("instrument", ""))
	m.bids = _levels(data.get("bids", []))
	m.asks = _levels(data.get("asks", []))
	m.last_price = _number(data.get("lastPrice"), -1, "lastPrice")
	m.ts = _number(data.get("ts"), 0, "ts")
	return m


## A JSON number as int; null/absent gives the fallback, any other type or a float that is not a whole int64
## (fractional, inf, ≥ 2^63; MarketStream.whole_int) too (with a warning) instead of an error or a truncation.
static func _number(v: Variant, fallback: int, field: String) -> int:
	if MarketStream.whole_int(v):
		return int(v)
	if v is float:
		push_warning("BookModel: %s is not a whole number (%s), treated as absent" % [field, str(v)])
	elif v != null:
		push_warning("BookModel: %s is not a number (%s), treated as absent" % [field, type_string(typeof(v))])
	return fallback


static func _levels(raw: Variant) -> Array[Dictionary]:
	var out: Array[Dictionary] = []
	if raw is Array:
		for l: Variant in raw:
			if _is_level(l):
				out.append({"price": int(l["price"]), "qty": int(l["qty"]), "orders": int(l["orders"])})
			else:
				push_warning("book: malformed level dropped: %s" % str(l))
	return out


## A level is a Dictionary whose `price`, `qty` and `orders` are all whole numbers (MarketStream.whole_int: an int, or a
## finite JSON float without a fractional part that fits an int64), with `price` and `qty` above 0: an empty level is not shown (intent 01, invariant 6).
static func _is_level(l: Variant) -> bool:
	if not l is Dictionary:
		return false
	for key: String in ["price", "qty", "orders"]:
		var v: Variant = l.get(key)
		if not MarketStream.whole_int(v):
			return false
	return l["price"] > 0 and l["qty"] > 0


func best_bid() -> int:
	return bids[0]["price"] if not bids.is_empty() else -1


func best_ask() -> int:
	return asks[0]["price"] if not asks.is_empty() else -1


## Spread in minor units, -1 when one side is empty.
func spread() -> int:
	if bids.is_empty() or asks.is_empty():
		return -1
	return best_ask() - best_bid()


## Asks top-down as the Ladder shows them: highest of the shown levels first, best ask right above the spread.
func asks_top_down(depth: int) -> Array[Dictionary]:
	var shown := asks.slice(0, depth)
	shown.reverse()
	return shown


## Applies one level change: quantity 0 (or less) removes the level, anything else sets it, keeping the side sorted
## (bids highest first, asks lowest first). side is "BUY" for bids, "SELL" for asks.
func apply_level(side: String, price: int, qty: int, orders: int = 1) -> void:
	var levels := bids if side == "BUY" else asks
	for i in levels.size():
		if levels[i]["price"] == price:
			if qty <= 0:
				levels.remove_at(i)
			else:
				levels[i] = {"price": price, "qty": qty, "orders": orders}
			return
	if qty <= 0:
		return
	var at := 0
	while at < levels.size() and (levels[at]["price"] > price if side == "BUY" else levels[at]["price"] < price):
		at += 1
	levels.insert(at, {"price": price, "qty": qty, "orders": orders})


## The Ladder's rows as data: {asks: [...], bids: [...]}, each exactly `depth` long, top-down as drawn.
## Asks: empty slots padded at the top, then the shown asks highest first, best ask last (next to the spread).
## Bids: best bid first, the lowest shown last, then empty slots. A row is {price, qty, orders, share} or {} for an
## empty slot; `share` is the depth-bar length 0..1 (qty / max_qty over the shown levels; a float, not money).
func rows(depth: int) -> Dictionary:
	var n := maxi(depth, 0)
	var mx := max_qty(n)
	var ask_rows: Array[Dictionary] = []
	var shown_asks := asks_top_down(n)
	for i in n - shown_asks.size():
		ask_rows.append({})
	for l in shown_asks:
		ask_rows.append(_row(l, mx))
	var bid_rows: Array[Dictionary] = []
	for l in bids.slice(0, n):
		bid_rows.append(_row(l, mx))
	while bid_rows.size() < n:
		bid_rows.append({})
	return {"asks": ask_rows, "bids": bid_rows}


static func _row(l: Dictionary, mx: int) -> Dictionary:
	return {"price": l["price"], "qty": l["qty"], "orders": l["orders"], "share": clampf(float(l["qty"]) / mx, 0.0, 1.0)}


## Largest quantity among shown levels, for depth bars (at least 1, so a side of zero quantities never divides by 0).
func max_qty(depth: int) -> int:
	var m := 1
	for l in bids.slice(0, depth) + asks.slice(0, depth):
		m = maxi(m, l["qty"])
	return m
