## Pure view model of the order book: turns a contract `BookSnapshot` into rows the Ladder draws.
## JSON numbers arrive as floats in Godot; they are converted to int at this boundary (exact below 2^53).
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


## A JSON number as int; null/absent gives the fallback, any other type too (with a warning) instead of an error.
static func _number(v: Variant, fallback: int, field: String) -> int:
	if v is int or v is float:
		return int(v)
	if v != null:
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


## A level is a Dictionary whose `price`, `qty` and `orders` are all numbers (int or JSON float).
static func _is_level(l: Variant) -> bool:
	if not l is Dictionary:
		return false
	for key: String in ["price", "qty", "orders"]:
		var v: Variant = l.get(key)
		if typeof(v) != TYPE_INT and typeof(v) != TYPE_FLOAT:
			return false
	return true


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


## Largest quantity among shown levels, for depth bars.
func max_qty(depth: int) -> int:
	var m := 1
	for l in bids.slice(0, depth) + asks.slice(0, depth):
		m = maxi(m, l["qty"])
	return m
