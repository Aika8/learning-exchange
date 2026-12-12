## After a losing day, the way back is a day on Amber Cliff, not revenge trading (intent 03, the loop of a life;
## revenge trading is mistake LE-056 of the field guide). Pure: a function of the day's SessionFacts and the guard
## facts of GameFlow.refusal, like Goals.
## A losing day is `f.pnl < 0`: the day's P&L in minor units (closed and marked voyages, after fees) is below zero.
## A flat day (pnl 0) and a day without trades are not losing.
## The side job on Amber Cliff is not paid yet, so the goal promises a day without trading, not pay.
class_name AfterLoss
extends RefCounted

const ID := "REST_ON_AMBER"
const AMBER := "amber"
## Spark Harbour's island id (ports.gd ORDER); a ctx without `island` counts as the harbour, where the day starts.
const HARBOUR := "harbour"


## ctx: the guard facts of GameFlow.refusal (holding, anchored; read through GameFlow.exposed) plus `island`, the id of the island the captain is on.
## Returns {} when there is nothing to do; otherwise {id, hint_key, island, place, action, to}: `place` is the packet
## boat ("ferry") in Spark Harbour and the ship elsewhere, `action` GameFlow SAILING, `to` the island to sail to.
static func goal(f: SessionFacts, ctx: Dictionary) -> Dictionary:
	if f == null or f.pnl >= 0:
		return {}
	# Cargo without an Anchor comes first (GameFlow.exposed): GameFlow refuses SAILING, and Goals names SET_ANCHOR.
	if GameFlow.exposed(ctx):
		return {}
	var island: String = ctx.get("island", HARBOUR)
	if island == AMBER:
		return {}
	return {
		"id": ID,
		"hint_key": "GOAL_" + ID,
		"island": island,
		"place": "ferry" if island == HARBOUR else "ship",
		"action": GameFlow.State.SAILING,
		"to": AMBER,
	}
