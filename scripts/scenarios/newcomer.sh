#!/usr/bin/env bash
# A newcomer's first visit, over the API only (curl + jq), for the daily «user» run that has no screen.
#   scripts/scenarios/newcomer.sh BASE_URL        e.g. http://localhost:8091
# log in → balances → glossary entry "spread" (mobile BFF) → a too-large order and its rejection → deposit → buy →
# statement → ask the assistant "what is a stop order?". Each step prints the text a user would read, not raw JSON:
# error codes go through the mobile app's own i18n file, money through the instrument's scales.
# Ends with "scenario: newcomer ok", exit 0; a step that cannot be shown at all: "scenario: FAIL — …", exit 1.
#   SCENARIO_LANG=ru|en (default en), SCENARIO_INSTRUMENT (default SILK-SPARK),
#   HTTP_TIMEOUT — seconds before one HTTP call gives up (default 30), so a server that hangs is a failed step.
set -uo pipefail

base="${1:?usage: $0 BASE_URL (e.g. http://localhost:8091)}"
api="${base%/}/api/v1"
lang="${SCENARIO_LANG:-en}"
instrument="${SCENARIO_INSTRUMENT:-SILK-SPARK}"
root="$(cd "$(dirname "$0")/../.." && pwd)"
i18n="$root/clients/mobile/src/i18n/$lang.json"

fail() { echo "scenario: FAIL — $*" >&2; exit 1; }
for tool in curl jq; do command -v "$tool" >/dev/null || fail "$tool is not installed"; done
[[ -f "$i18n" ]] || fail "no mobile i18n file for language '$lang' ($i18n)"

# call METHOD PATH [TOKEN] [JSON] — sets $body and $code; curl failure → status 1.
call() {
  local method="$1" path="$2" token="${3:-}" data="${4:-}"
  local args=(-sS --connect-timeout 5 --max-time "${HTTP_TIMEOUT:-30}" -X "$method" -w '\n%{http_code}')
  [[ -n "$token" ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n "$data" ]] && args+=(-H 'Content-Type: application/json' --data "$data")
  local out
  out="$(curl "${args[@]}" "$api$path")" || return 1
  code="${out##*$'\n'}"; body="${out%$'\n'*}"
}
ok() { [[ "${code:-}" == 2* ]]; }
# What the mobile app shows for an error body: its translation of the code (OrderTicket.tsx does the same).
shown_error() {
  local c; c="$(jq -r '.code // "NETWORK"' <<<"$body" 2>/dev/null)"; [[ -n "$c" ]] || c=NETWORK
  jq -r --arg c "$c" '.errors[$c] // $c' "$i18n"
}
step() { printf '\n— %s\n' "$*"; }
say()  { printf '  %s\n' "$*"; }

# Money on screen: minor units with the asset's decimals (from the instruments: base → qtyScale, quote → priceScale).
call GET /instruments && ok || fail "instruments did not answer (HTTP ${code:-none})"
scales="$(jq -c 'reduce .[] as $i ({}; .[$i.base] = $i.qtyScale | .[$i.quote] = $i.priceScale)' <<<"$body")"
quote="$(jq -r --arg i "$instrument" '.[] | select(.id == $i) | .quote' <<<"$body")"
[[ -n "$quote" ]] || fail "no instrument $instrument"
money() { # minor asset → "1 000.00 SPARK"
  jq -rn --argjson m "$1" --arg a "$2" --argjson s "$scales" '
    ($s[$a] // 2) as $d | (if $m < 0 then "-" else "" end) as $sign | ($m | fabs) as $v
    | (if $d == 0 then ($v | tostring) else
        (pow(10; $d)) as $p | (($v / $p) | floor | tostring) + "." + ((($v % $p) + $p) | tostring | .[1:])
      end) as $n | "\($sign)\($n) \($a)"'
}
balances() { jq -r '.balances[] | "\(.asset) \(.available) \(.reserved)"' <<<"$1" | while read -r a av rs; do
  if [[ "$rs" == 0 ]]; then say "$(money "$av" "$a")"; else say "$(money "$av" "$a") (+ $(money "$rs" "$a") held by orders)"; fi
done; }

echo "scenario: newcomer at $base (lang $lang)"

step "I log in"
name="newcomer-$(date +%s)-$RANDOM"
call POST /auth/dev-login "" "$(jq -nc --arg n "$name" '{name:$n}')" && ok || fail "login: $(shown_error)"
token="$(jq -r .token <<<"$body")"
say "Logged in as $name"

step "I look at my balances"
call GET /me "$token" && ok || fail "balances: $(shown_error)"
me="$body"
balances "$me"
[[ "$(jq '.balances | length' <<<"$me")" != 0 ]] || say "(no balances at all)"

step "I read what \"spread\" means (mobile glossary)"
call GET /bff/mobile/glossary && ok || fail "glossary: $(shown_error)"
term="$(jq -r --arg l "$lang" '.[] | select(.id == "spread") | "\(.real[$l]) — \(.definition[$l])"' <<<"$body")"
[[ -n "$term" ]] || fail "the glossary has no entry 'spread'"
say "$term"

step "I try to buy far more $instrument than I can pay for"
call GET "/instruments/$instrument/book?depth=1" && ok || fail "book: $(shown_error)"
price="$(jq -r '.asks[0].price // .bids[0].price // 100' <<<"$body")"
have="$(jq -r --arg q "$quote" '[.balances[] | select(.asset == $q) | .available] | first // 0' <<<"$me")"
big=$(( have / price * 2 + 1000 ))
call POST /orders "$token" "$(jq -nc --arg i "$instrument" --argjson p "$price" --argjson q "$big" \
  '{instrument:$i, side:"BUY", type:"LIMIT", price:$p, qty:$q}')" || fail "the order did not reach the server"
if ok; then
  fail "a buy of $big at $(money "$price" "$quote") was accepted with $(money "$have" "$quote"): $body"
fi
say "BUY $big $instrument at $(money "$price" "$quote") → rejected: $(shown_error)"

step "I deposit practice money"
call POST /me/deposits "$token" "$(jq -nc --arg a "$quote" '{asset:$a, amount:100000}')" && ok \
  || fail "deposit: $(shown_error)"
say "Deposited $(money 100000 "$quote"). Now I have:"
balances "$body"

step "I buy 1 $instrument at the market price"
bought=""
for _ in 1 2 3 4 5; do
  call POST /orders "$token" "$(jq -nc --arg i "$instrument" '{instrument:$i, side:"BUY", type:"MARKET", qty:1}')" \
    || fail "the order did not reach the server"
  if ok; then bought="$body"; break; fi
  say "rejected: $(shown_error) — trying again in 2 s"
  sleep 2
done
[[ -n "$bought" ]] || fail "could not buy 1 $instrument: $(shown_error)"
say "Order #$(jq -r .orderId <<<"$bought"): BUY $(jq -r '"\(.filledQty) of \(.qty)"' <<<"$bought") $instrument — $(jq -r .status <<<"$bought")"

step "I read my statement"
call GET /statement "$token" && ok || fail "statement: $(shown_error)"
statement="$body"
cur="$(jq -r .currency <<<"$statement")"
jq -c '.lines[]' <<<"$statement" | while read -r line; do
  kind="$(jq -r .kind <<<"$line")"
  if [[ "$kind" == TRADE ]]; then
    say "$kind $(jq -r '"\(.side) \(.qty) \(.instrument)"' <<<"$line") at $(money "$(jq .price <<<"$line")" "$cur"):" \
      "money $(money "$(jq .amount <<<"$line")" "$(jq -r .asset <<<"$line")"), fee $(money "$(jq .fee <<<"$line")" "$cur")," \
      "spread paid $(money "$(jq .spreadPaid <<<"$line")" "$cur")"
  else
    say "$kind $(money "$(jq .amount <<<"$line")" "$(jq -r .asset <<<"$line")")"
  fi
done
say "Totals: fees $(money "$(jq .totals.fees <<<"$statement")" "$cur"), spread paid $(money "$(jq .totals.spreadPaid <<<"$statement")" "$cur")," \
  "realised profit $(money "$(jq .totals.realisedPnl <<<"$statement")" "$cur"), tax to pay $(money "$(jq .totals.tax <<<"$statement")" "$cur")"
jq -e '[.lines[] | select(.kind == "TRADE")] | length > 0' <<<"$statement" >/dev/null \
  || fail "the statement shows no trade after the buy"

step "I ask the assistant: what is a stop order?"
q="what is a stop order?"; [[ "$lang" == ru ]] && q="что такое стоп-заявка?"
call POST /assistant/ask "$token" "$(jq -nc --arg q "$q" --arg l "$lang" '{question:$q, lang:$l, persona:"HELPER"}')" && ok \
  || fail "assistant: $(shown_error)"
answer="$(jq -r .answer <<<"$body")"
[[ -n "$answer" ]] || fail "the assistant gave an empty answer"
say "Answer ($(jq -r .source <<<"$body")): $answer"
say "Note shown under it: $(jq -r .disclaimer <<<"$body")"

echo
echo "scenario: newcomer ok"
