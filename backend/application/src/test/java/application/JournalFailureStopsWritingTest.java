package application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import engine.Event;
import engine.Instrument;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A failed journal append stops all further journalling, so the journal stays a prefix a restart can replay. */
class JournalFailureStopsWritingTest {

    private static final List<Instrument> I = List.of(Instrument.SILK_SPARK);
    private static final Map<String, Long> START = Map.of("SPARK", 10_000_000L, "SILK", 1_000L);

    /** Delegates to an in-memory journal; once armed, its second append throws instead of writing. */
    private static final class FailingJournal implements Journal {
        final InMemoryJournal delegate = new InMemoryJournal();
        boolean armed;
        int armedAppends;

        @Override
        public void append(List<Event> events) {
            if (armed && ++armedAppends == 2) {
                throw new UncheckedIOException(new IOException("disk full"));
            }
            delegate.append(events);
        }

        @Override
        public List<Event> readAll() {
            return delegate.readAll();
        }
    }

    private static long spark(ExchangeService s, String account) {
        return s.balances(account).stream().filter(b -> b.asset().equals("SPARK")).findFirst().orElseThrow().available();
    }

    @Test
    void afterAFailedAppendNothingMoreIsJournalledAndARestartSeesOnlyWhatWasWritten() throws Exception {
        FailingJournal journal = new FailingJournal();
        String a;
        try (ExchangeService s = new ExchangeService(I, journal, new ManualClock(0), START)) {
            a = s.login("a").accountId();
            journal.armed = true;

            s.deposit(a, "SPARK", 100);
            UncheckedIOException failed = assertThrows(UncheckedIOException.class, () -> s.deposit(a, "SPARK", 200));
            int written = journal.delegate.readAll().size();
            IllegalStateException stopped = assertThrows(IllegalStateException.class,
                    () -> s.deposit(a, "SPARK", 400));

            assertSame(failed, stopped.getCause());
            assertEquals(2, journal.armedAppends, "append is not called again after the failure");
            assertEquals(written, journal.delegate.readAll().size());
        }

        try (ExchangeService restarted = new ExchangeService(I, journal.delegate, new ManualClock(0), START)) {
            assertEquals(10_000_000L + 100, spark(restarted, a));
        }
    }

    @Test
    void afterAFailedAppendALaterWriteIsRefusedBeforeTheEngineAppliesIt() throws Exception {
        FailingJournal journal = new FailingJournal();
        try (ExchangeService s = new ExchangeService(I, journal, new ManualClock(0), START)) {
            String a = s.login("a").accountId();
            journal.armed = true;

            s.deposit(a, "SPARK", 100);
            assertThrows(UncheckedIOException.class, () -> s.deposit(a, "SPARK", 200));
            long before = spark(s, a);
            assertThrows(IllegalStateException.class, () -> s.deposit(a, "SPARK", 400));

            assertEquals(before, spark(s, a), "the refused deposit does not reach the live balance");
        }
    }
}
