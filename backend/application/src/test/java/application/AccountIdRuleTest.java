package application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.realworld.RealMarketData;
import engine.Event;
import engine.Instrument;
import engine.Rejection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The application relies on the engine's account-id rule ({@code Exchange.openAccount}) and keeps INVALID_NAME as
 * the code the API answers with.
 */
class AccountIdRuleTest {

    private static final List<Instrument> I = List.of(Instrument.SILK_SPARK);
    private static final Map<String, Long> START = Map.of("SPARK", 10_000_000L);

    @Test
    void anIdTheServiceDoesNotCheckItselfIsRefusedByTheEngineAsInvalidName() {
        ExchangeService.Options seededWithSeparator = new ExchangeService.Options(Map.of(),
                new TradingService.SavingsProduct("SPARK", 1_400, 60_000), 42, Map.of("issuer~m1", 1_000L), RealMarketData.NONE, false);

        CommandRejected e = assertThrows(CommandRejected.class, () ->
                new ExchangeService(I, new InMemoryJournal(), new ManualClock(0), START, seededWithSeparator).close());

        assertEquals(Rejection.INVALID_NAME, e.reason());
    }

    @Test
    void badLoginNamesAreInvalidNameAndOpenNothing() throws Exception {
        InMemoryJournal journal = new InMemoryJournal();
        try (ExchangeService s = new ExchangeService(I, journal, new ManualClock(0), START)) {
            for (String name : new String[] {null, "", "   ", "x~m1", "aika~s1"}) {
                CommandRejected e = assertThrows(CommandRejected.class, () -> s.login(name), "name " + name);
                assertEquals(Rejection.INVALID_NAME, e.reason());
            }
            assertTrue(journal.readAll().stream().noneMatch(ev -> ev instanceof Event.AccountOpened),
                    "a refused login journals nothing");
        }
    }

    @Test
    void anOrdinaryLoginStillOpensItsAccount() throws Exception {
        try (ExchangeService s = new ExchangeService(I, new InMemoryJournal(), new ManualClock(0), START)) {
            assertEquals("acc-aika", s.login("Aika").accountId());
        }
    }
}
