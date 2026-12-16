package engine.ledger;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Reference model of {@link engine.Ledger}, written from its Javadoc alone and never calling it: one
 * {@code long[]{available, reserved}} per "account|asset". Deliberately plain, so a difference from {@code Ledger} in
 * {@link LedgerDifferentialTest} points at one of the two.
 *
 * <p>Checks run in {@code Ledger}'s order: zero amount (a no-op for release/settle/transfer), non-positive amount
 * ({@link IllegalArgumentException}), unknown source account, short balance ({@link IllegalStateException}), and the
 * receiving account last. Unlike {@code Ledger} today, every check runs before anything moves.
 */
final class RefLedger {

    private final Set<String> accounts = new HashSet<>();
    private final Map<String, long[]> slots = new HashMap<>();

    void open(String account) {
        if (!accounts.add(account)) {
            throw new IllegalStateException("account exists: " + account);
        }
    }

    void deposit(String account, String asset, long amount) {
        requirePositive(amount);
        slot(account, asset)[0] += amount;
    }

    boolean reserve(String account, String asset, long amount) {
        requirePositive(amount);
        long[] s = slot(account, asset);
        if (s[0] < amount) {
            return false;
        }
        s[0] -= amount;
        s[1] += amount;
        return true;
    }

    void release(String account, String asset, long amount) {
        if (amount == 0) {
            return;
        }
        requirePositive(amount);
        long[] s = slot(account, asset);
        if (s[1] < amount) {
            throw new IllegalStateException("release more than reserved");
        }
        s[1] -= amount;
        s[0] += amount;
    }

    void settleFromReserved(String from, String to, String asset, long amount) {
        if (amount == 0) {
            return;
        }
        requirePositive(amount);
        long[] src = slot(from, asset);
        if (src[1] < amount) {
            throw new IllegalStateException("settle more than reserved");
        }
        long[] dst = slot(to, asset);
        src[1] -= amount;
        dst[0] += amount;
    }

    void transferAvailable(String from, String to, String asset, long amount) {
        if (amount == 0) {
            return;
        }
        requirePositive(amount);
        long[] src = slot(from, asset);
        if (src[0] < amount) {
            throw new IllegalStateException("transfer more than available");
        }
        long[] dst = slot(to, asset);
        src[0] -= amount;
        dst[0] += amount;
    }

    long available(String account, String asset) {
        long[] s = slots.get(key(account, asset));
        return s == null ? 0 : s[0];
    }

    long reserved(String account, String asset) {
        long[] s = slots.get(key(account, asset));
        return s == null ? 0 : s[1];
    }

    long totalOf(String asset) {
        long sum = 0;
        for (Map.Entry<String, long[]> e : slots.entrySet()) {
            if (e.getKey().endsWith("|" + asset)) {
                sum += e.getValue()[0] + e.getValue()[1];
            }
        }
        return sum;
    }

    private long[] slot(String account, String asset) {
        if (!accounts.contains(account)) {
            throw new IllegalStateException("unknown account: " + account);
        }
        return slots.computeIfAbsent(key(account, asset), k -> new long[2]);
    }

    private static String key(String account, String asset) {
        return account + "|" + asset;
    }

    private static void requirePositive(long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be positive: " + amount);
        }
    }
}
