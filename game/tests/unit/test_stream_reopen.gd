extends GutTest
## A stream closed by the server is opened again after REOPEN_DELAY; one closed by `close()` stays closed.
## No server: the socket is never polled, the close is simulated with `on_closed()`.

var stream: Node
var live_events: Array = []


func before_each() -> void:
	stream = load("res://scripts/market_stream.gd").new()
	stream.url = "ws://127.0.0.1:9/ws"
	live_events = []
	stream.connection_changed.connect(func(v: bool) -> void: live_events.append(v))


func after_each() -> void:
	stream.close()
	stream.free()


func test_decision_function() -> void:
	assert_true(stream.should_reopen(false), "closed by the server → reopen")
	assert_false(stream.should_reopen(true), "closed by close() → stay closed")


func test_server_close_reopens_after_a_second_with_same_token_and_channels() -> void:
	var channels: Array[String] = ["market.SILK-SPARK.book", "account.acc-1"]
	stream.open("tok-1", channels)
	stream._set_live(true)
	stream._sent.assign(channels)  # as if both subscribes went out
	var first: WebSocketPeer = stream._ws

	stream.on_closed()
	assert_null(stream._ws)
	assert_false(stream.is_live())

	stream._process(0.5)
	assert_null(stream._ws, "not yet: half a second")
	stream._process(0.5)
	assert_not_null(stream._ws, "opened again after a second")
	assert_ne(stream._ws, first)
	assert_eq(stream._token, "tok-1")
	assert_eq(stream._channels, channels)
	assert_eq(stream._sent.size(), 0, "every channel will be subscribed again")
	assert_eq(live_events, [true, false], "connection_changed(false) emitted once")

	stream._process(5.0)
	assert_eq(live_events, [true, false], "no further reopen once open")


func test_close_on_purpose_stays_closed() -> void:
	var channels: Array[String] = ["market.SILK-SPARK.book"]
	stream.open("tok-1", channels)
	stream._set_live(true)
	stream.close()
	stream.on_closed()  # a late close event after close() must not reopen
	assert_false(stream.advance_reopen(1.0), "no reopen a second after close()")
	assert_null(stream._ws)
	assert_false(stream.advance_reopen(10.0), "nor later")
	assert_null(stream._ws)
	assert_eq(live_events, [true, false])


func test_close_during_a_pending_reopen_cancels_it() -> void:
	var channels: Array[String] = ["market.SILK-SPARK.book"]
	stream.open("tok-1", channels)
	stream.on_closed()  # the server closed it: a reopen is counting down
	stream.close()  # the scene leaves before the second is up
	assert_false(stream.advance_reopen(1.0), "the pending reopen is cancelled")
	assert_null(stream._ws)
	assert_false(stream.advance_reopen(10.0))
	assert_null(stream._ws)


func test_reopen_resends_subscribes_on_the_new_socket() -> void:
	var channels: Array[String] = ["market.SILK-SPARK.trades"]
	stream.open("", channels)
	stream._sent.assign(channels)
	stream.on_closed()
	assert_true(stream.advance_reopen(1.0))
	assert_eq(stream._sent, [] as Array[String])
	assert_eq(stream._channels, channels)
