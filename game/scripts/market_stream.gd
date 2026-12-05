## Pattern: Observer over a WebSocket (autoload service) — scenes subscribe to signals, never to the socket.
## Channels and messages: api/asyncapi.yaml. See docs/adr/0011-game-engine-godot.md
extends Node

signal book_received(book: BookModel)
signal trades_received(trades: Array)
signal account_changed(reasons: Array)
signal connection_changed(live: bool)

## A stream the server closes (it drops a slow client «so it reconnects») is opened again after this many seconds,
## with the same token and channels; one closed by `close()` stays closed. Same fixed delay as web and mobile.
const REOPEN_DELAY := 1.0

var url: String = "ws://localhost:8080/ws"
var _ws: WebSocketPeer = null
var _token := ""
var _channels: Array[String] = []
var _sent: Array[String] = []
var _live := false
var _closed_on_purpose := true
var _reopen_in := -1.0


func open(token: String, channels: Array[String]) -> void:
	close()
	_closed_on_purpose = false
	_token = token
	_channels = channels.duplicate()
	_sent.clear()
	_ws = WebSocketPeer.new()
	_ws.inbound_buffer_size = 1 << 20
	var err := _ws.connect_to_url(url + ("?token=" + token if not token.is_empty() else ""))
	if err != OK:
		on_closed()


func close() -> void:
	_closed_on_purpose = true
	_reopen_in = -1.0
	if _ws != null:
		_ws.close()
	_ws = null
	_set_live(false)


func _process(delta: float) -> void:
	if _ws == null:
		advance_reopen(delta)
		return
	_ws.poll()
	match _ws.get_ready_state():
		WebSocketPeer.STATE_OPEN:
			_set_live(true)
			for ch in _channels:
				if ch not in _sent:
					_ws.send_text(JSON.stringify({"op": "subscribe", "channel": ch}))
					_sent.append(ch)
			while _ws.get_available_packet_count() > 0:
				dispatch(parse_message(_ws.get_packet().get_string_from_utf8()))
		WebSocketPeer.STATE_CLOSED:
			on_closed()


## The socket closed without `close()`: drop it and, unless closed on purpose, count down to a reopen.
func on_closed() -> void:
	_ws = null
	_set_live(false)
	if should_reopen(_closed_on_purpose):
		_reopen_in = REOPEN_DELAY


static func should_reopen(closed_on_purpose: bool) -> bool:
	return not closed_on_purpose


## Advances the reopen countdown by `delta` seconds; returns true when it opened the stream again. `open` clears
## `_sent`, so every channel is subscribed again once the new socket is open.
func advance_reopen(delta: float) -> bool:
	if _reopen_in < 0.0:
		return false
	_reopen_in -= delta
	if _reopen_in > 0.0:
		return false
	_reopen_in = -1.0
	open(_token, _channels)
	return true


func _set_live(v: bool) -> void:
	if v != _live:
		_live = v
		connection_changed.emit(v)


func is_live() -> bool:
	return _live


## Classifies a server message: {kind: book|trades|account|clock|error|unknown, data}.
static func parse_message(text: String) -> Dictionary:
	var json := JSON.new()
	var msg: Variant = json.data if json.parse(text) == OK else null
	if not (msg is Dictionary) or not (msg.get("channel") is String):
		return {"kind": "unknown", "data": null}
	var ch: String = msg["channel"]
	if msg.has("error"):
		return {"kind": "error", "data": msg["error"]}
	var kind := "unknown"
	if ch.begins_with("market.") and ch.ends_with(".book"):
		kind = "book"
	elif ch.begins_with("market.") and ch.ends_with(".trades"):
		kind = "trades"
	elif ch.begins_with("account."):
		kind = "account"
	elif ch == "clock":
		kind = "clock"
	return {"kind": kind, "data": msg.get("data")}


## A message whose data has the wrong shape is logged and dropped: a bad frame must not stop the stream.
func dispatch(m: Dictionary) -> void:
	var data: Variant = m.get("data")
	match m.get("kind"):
		"book":
			if data is Dictionary:
				book_received.emit(BookModel.from_snapshot(data))
			else:
				push_warning("stream: book without a snapshot dropped")
		"trades":
			var trades := valid_trades(data)
			if not trades.is_empty():
				trades_received.emit(trades)
		"account":
			if data is Dictionary and data.get("reasons") is Array:
				account_changed.emit(data["reasons"])
			else:
				push_warning("stream: account message without reasons dropped")
		"error":
			push_warning("stream error: %s" % str(data))


## Trades from a `market.*.trades` message (Trade in api/openapi.yaml), numbers as int (JSON gives floats; exact
## below 2^53). A trade without a positive price and quantity, or without aggressorSide BUY/SELL (the tape reads it),
## is impossible from the engine: logged and dropped. Prices and quantities are integer minor units, so a price or qty
## that is a float with a fractional part (10150.5) is a broken frame: dropped, not truncated; so is inf or a float too large for an int (whole_int); a whole
## float (10150.0) passes as int.
static func valid_trades(raw: Variant) -> Array:
	var out: Array = []
	if not (raw is Array):
		push_warning("stream: trades message without a list dropped")
		return out
	for t: Variant in raw:
		if not (t is Dictionary) or not _is_number(t.get("price")) or not _is_number(t.get("qty")):
			push_warning("stream: malformed trade dropped: %s" % str(t))
			continue
		if t.get("aggressorSide") not in ["BUY", "SELL"]:
			push_warning("stream: trade without aggressorSide BUY/SELL dropped: %s" % str(t))
			continue
		if not whole_int(t["price"]) or not whole_int(t["qty"]):
			push_warning("stream: trade with a fractional price or qty dropped: %s" % str(t))
			continue
		var price := int(t["price"])
		var qty := int(t["qty"])
		if price <= 0 or qty <= 0:
			push_warning("stream: trade with price %d, qty %d dropped" % [price, qty])
			continue
		var trade: Dictionary = t.duplicate()
		trade["price"] = price
		trade["qty"] = qty
		for k: String in ["tradeId", "ts"]:
			if _is_number(trade.get(k)):
				trade[k] = int(trade[k])
		out.append(trade)
	return out


## The one rule for an integer field of a frame (minor units, counts): an int, or a JSON float that is finite, has
## no fractional part and fits an int64 (|v| < 9.2e18), so `int(v)` is exact. inf, NaN and floats ≥ 2^63 fail:
## `int()` would turn them into INT64_MIN. Used by valid_trades and BookModel alike, so book and tape agree.
static func whole_int(v: Variant) -> bool:
	if v is int:
		return true
	return v is float and is_finite(v) and v == floor(v) and absf(v) < 9.2e18


static func _is_number(v: Variant) -> bool:
	return v is int or v is float
