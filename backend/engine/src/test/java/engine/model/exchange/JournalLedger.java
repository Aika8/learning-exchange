package engine.model.exchange;

import engine.Accounts;
import engine.Event;
import engine.Instrument;
import engine.Ledger;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * A reference ledger built from the journal alone: account → asset → total (available + reserved), changed only by
 * {@link #apply(Event)}. Intent 02, invariant 1 says balances change only by journalled fees, deposits, withdrawals
 * and interest; if this ledger matches the real one after every step, every balance is explained by the events.
 * Deliberately plain: one {@code case} per event that moves money, no engine logic reused.
 */
final class JournalLedger {

    /** The loans of an open margin position, remembered from its open event. */
    private record Loan(String instrument, long quote, long base) {}

    private final Map<String, Map<String, Long>> balances = new TreeMap<>();
    private final Map<Long, Loan> loans = new HashMap<>();
    private final Map<Long, String> savingsAsset = new HashMap<>();
    private final Map<String, Event.PayoutStarted> payouts = new HashMap<>();
    private final Map<String, Event.DividendPaymentStarted> dividends = new HashMap<>();

    void apply(Event e) {
        switch (e) {
            case Event.FundsDeposited d -> add(d.account(), d.asset(), d.amount());
            case Event.TradeExecuted t -> {
                Instrument i = instrument(t.instrument());
                long notional = Math.multiplyExact(t.price(), t.qty());
                add(t.buyer(), i.quote(), -(notional + t.buyerFee()));
                add(t.buyer(), i.base(), t.qty());
                add(t.seller(), i.quote(), notional - t.sellerFee());
                add(t.seller(), i.base(), -t.qty());
                add(Ledger.FEES_ACCOUNT, i.quote(), t.buyerFee() + t.sellerFee());
            }
            case Event.MarginPositionOpened o -> {
                Instrument i = instrument(o.instrument());
                String sub = Accounts.marginAccount(o.account(), o.positionId());
                add(o.account(), i.quote(), -o.collateral());
                add(sub, i.quote(), o.collateral() + o.loanQuote());
                add(sub, i.base(), o.loanBase());
                add(Ledger.BANK_ACCOUNT, i.quote(), -o.loanQuote());
                add(Ledger.BANK_ACCOUNT, i.base(), -o.loanBase());
                loans.put(o.positionId(), new Loan(o.instrument(), o.loanQuote(), o.loanBase()));
            }
            case Event.MarginPositionClosed c -> {
                Loan loan = loans.remove(c.positionId());
                if (loan == null) {
                    throw new IllegalStateException("close without open: " + c);
                }
                Instrument i = instrument(loan.instrument());
                String sub = Accounts.marginAccount(c.account(), c.positionId());
                long repaidQuote = loan.quote() - c.badDebtQuote();
                long repaidBase = loan.base() - c.badDebtBase();
                add(sub, i.quote(), -(c.returnedQuote() + repaidQuote));
                add(sub, i.base(), -(c.returnedBase() + repaidBase));
                add(c.account(), i.quote(), c.returnedQuote());
                add(c.account(), i.base(), c.returnedBase());
                add(Ledger.BANK_ACCOUNT, i.quote(), repaidQuote);
                add(Ledger.BANK_ACCOUNT, i.base(), repaidBase);
            }
            case Event.SavingsOpened s -> {
                add(s.account(), s.asset(), -s.amount());
                add(Accounts.savingsAccount(s.account(), s.depositId()), s.asset(), s.amount());
                savingsAsset.put(s.depositId(), s.asset());
            }
            case Event.InterestAccrued a -> {
                String asset = savingsAsset(a.depositId());
                add(Ledger.BANK_ACCOUNT, asset, -a.amount());
                add(Accounts.savingsAccount(a.account(), a.depositId()), asset, a.amount());
            }
            case Event.SavingsClosed s -> {
                String asset = savingsAsset(s.depositId());
                add(Accounts.savingsAccount(s.account(), s.depositId()), asset, -s.payout());
                add(s.account(), asset, s.payout());
            }
            case Event.PayoutStarted p -> payouts.put(p.instrument(), p);
            case Event.PayoutPaid p -> {
                Event.PayoutStarted start = payouts.get(p.instrument());
                if (start == null) {
                    throw new IllegalStateException("payout without start: " + p);
                }
                Instrument i = instrument(p.instrument());
                add(start.issuer(), i.quote(), -p.amount());
                add(p.holder(), i.quote(), p.amount());
                if (p.kind() == Event.PayoutKind.REDEMPTION) {
                    add(p.holder(), i.base(), -p.units());
                    add(start.issuer(), i.base(), p.units());
                }
            }
            case Event.DividendPaymentStarted d -> dividends.put(d.instrument(), d);
            case Event.DividendPaid d -> {
                Event.DividendPaymentStarted start = dividends.get(d.instrument());
                if (start == null) {
                    throw new IllegalStateException("dividend without start: " + d);
                }
                String quote = instrument(d.instrument()).quote();
                add(start.issuer(), quote, -d.gross());
                add(d.holder(), quote, d.gross() - d.tax());
                add(Ledger.TAX_ACCOUNT, quote, d.tax());
            }
            case Event.FundFeeCharged f -> {
                add(f.custody(), f.asset(), -f.amount());
                add(f.manager(), f.asset(), f.amount());
            }
            default -> { } // moves nothing
        }
    }

    private String savingsAsset(long depositId) {
        String asset = savingsAsset.get(depositId);
        if (asset == null) {
            throw new IllegalStateException("unknown deposit: " + depositId);
        }
        return asset;
    }

    /** The total of {@code asset} the journal explains for {@code account}; 0 if it never moved. */
    long total(String account, String asset) {
        return balances.getOrDefault(account, Map.of()).getOrDefault(asset, 0L);
    }

    /** Every account the journal ever moved money for. */
    java.util.Set<String> accounts() {
        return balances.keySet();
    }

    /** Every asset the journal ever moved for {@code account}. */
    java.util.Set<String> assets(String account) {
        return balances.getOrDefault(account, Map.of()).keySet();
    }

    private void add(String account, String asset, long delta) {
        balances.computeIfAbsent(account, a -> new TreeMap<>()).merge(asset, delta, Math::addExact);
    }

    private static Instrument instrument(String id) {
        return Instrument.ALL.stream().filter(i -> i.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalStateException("unknown instrument: " + id));
    }
}
