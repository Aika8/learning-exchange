package engine.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import engine.Ledger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * Differential test: random operations go to {@link Ledger} and to {@link RefLedger}; after each one both must return
 * the same value or throw the same exception class, hold the same balances everywhere, and the total of each asset
 * must have moved only by successful deposits (intent 02, invariant 1).
 *
 * <p>The receiving account of a settle or transfer is always an opened one: {@code Ledger} takes the money from the
 * source before it finds out the receiver does not exist (docs/backlog/tech-debt/2026-12-15-LE-129-1.md).
 */
class LedgerDifferentialTest {

    private static final int SEEDS = 500;
    private static final int OPS = 500;
    private static final String[] ACCOUNTS = {"alice", "bob", "carol", "dave"};
    private static final String[] ASSETS = {"SPARK", "AMBER", "SILK"};

    @Test
    void ledgerBehavesLikeThePlainMap() {
        for (int seed = 0; seed < SEEDS; seed++) {
            run(seed);
        }
    }

    private static void run(long seed) {
        Random rnd = new Random(seed);
        Ledger real = new Ledger();
        RefLedger ref = new RefLedger();
        List<String> opened = new ArrayList<>();
        Map<String, Long> deposited = new HashMap<>();
        for (String asset : ASSETS) {
            deposited.put(asset, 0L);
        }

        for (int i = 0; i < OPS; i++) {
            String account = pick(rnd, ACCOUNTS);
            String asset = pick(rnd, ASSETS);
            long amount = rnd.nextInt(10) == 0 ? 0 : rnd.nextInt(53) - 2;
            String where = "seed " + seed + " op " + i + ": ";
            int kind = rnd.nextInt(opened.isEmpty() ? 5 : 7);
            String op;
            Outcome a;
            Outcome b;
            switch (kind) {
                case 0 -> {
                    op = "open " + account;
                    a = Outcome.of(() -> {
                        real.open(account);
                        return null;
                    });
                    b = Outcome.of(() -> {
                        ref.open(account);
                        return null;
                    });
                    if (a.error == null) {
                        opened.add(account);
                    }
                }
                case 1 -> {
                    op = "deposit " + account + " " + asset + " " + amount;
                    a = Outcome.of(() -> {
                        real.deposit(account, asset, amount);
                        return null;
                    });
                    b = Outcome.of(() -> {
                        ref.deposit(account, asset, amount);
                        return null;
                    });
                    if (a.error == null) {
                        deposited.merge(asset, amount, Long::sum);
                    }
                }
                case 2 -> {
                    op = "reserve " + account + " " + asset + " " + amount;
                    a = Outcome.of(() -> real.reserve(account, asset, amount));
                    b = Outcome.of(() -> ref.reserve(account, asset, amount));
                }
                case 3, 4 -> {
                    op = "release " + account + " " + asset + " " + amount;
                    a = Outcome.of(() -> {
                        real.release(account, asset, amount);
                        return null;
                    });
                    b = Outcome.of(() -> {
                        ref.release(account, asset, amount);
                        return null;
                    });
                }
                default -> {
                    String to = opened.get(rnd.nextInt(opened.size()));
                    boolean settle = kind == 5;
                    op = (settle ? "settle " : "transfer ") + account + "->" + to + " " + asset + " " + amount;
                    a = Outcome.of(() -> {
                        if (settle) {
                            real.settleFromReserved(account, to, asset, amount);
                        } else {
                            real.transferAvailable(account, to, asset, amount);
                        }
                        return null;
                    });
                    b = Outcome.of(() -> {
                        if (settle) {
                            ref.settleFromReserved(account, to, asset, amount);
                        } else {
                            ref.transferAvailable(account, to, asset, amount);
                        }
                        return null;
                    });
                }
            }
            assertEquals(b.value, a.value, where + op + " returned");
            assertEquals(b.error, a.error, where + op + " threw");
            for (String acc : ACCOUNTS) {
                for (String as : ASSETS) {
                    assertEquals(ref.available(acc, as), real.available(acc, as),
                            where + op + " available " + acc + " " + as);
                    assertEquals(ref.reserved(acc, as), real.reserved(acc, as),
                            where + op + " reserved " + acc + " " + as);
                }
            }
            for (String as : ASSETS) {
                assertEquals(deposited.get(as), real.totalOf(as), where + op + " Ledger total of " + as);
                assertEquals(deposited.get(as), ref.totalOf(as), where + op + " RefLedger total of " + as);
            }
        }
    }

    private static String pick(Random rnd, String[] from) {
        return from[rnd.nextInt(from.length)];
    }

    /** What one call did: its return value, or the class of what it threw. */
    private record Outcome(Object value, Class<?> error) {
        static Outcome of(Supplier<Object> call) {
            try {
                return new Outcome(call.get(), null);
            } catch (RuntimeException e) {
                return new Outcome(null, e.getClass());
            }
        }
    }
}
