package engine.model.exchange;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import engine.Command;
import engine.Event;
import engine.Exchange;
import engine.Instrument;
import engine.MarginView;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * LE-134, after LE-121: every way into a halted book is refused. Over random flows, an instrument that was halted
 * before a command sees no {@code TradeExecuted}, {@code ConditionalTriggered}, {@code MarginStopOut} or
 * {@code OrderAccepted} in that command's events (cancels are fine), and a redeemed bond never opens again.
 */
class HaltedMarketPropertyTest {

    private static final int SEEDS = 100;
    private static final int STEPS = 300;
    private static final String FX = "AMBER-SPARK";

    @Test
    void nothingTradesOnAHaltedInstrument() {
        int[] haltedAmberWithPosition = {0};
        int[] haltedCommands = {0};
        int[] redemptions = {0};
        for (long seed = 1; seed <= SEEDS; seed++) {
            long sd = seed;
            Set<String> halted = new HashSet<>();
            Set<String> redeemed = new HashSet<>();
            Map<Long, String> conditionalInstrument = new HashMap<>();
            Map<Long, String> positionInstrument = new HashMap<>();
            FlowGen.run(seed, STEPS, false, new FlowGen.Hook() {
                @Override
                public void before(Exchange ex, Command c) {
                    halted.clear();
                    for (Instrument i : Instrument.ALL) {
                        if (!ex.isOpen(i.id())) {
                            halted.add(i.id());
                        }
                    }
                    if (!halted.isEmpty()) {
                        haltedCommands[0]++;
                    }
                    if (halted.contains(FX) && targets(c, FX) && anyOpenPosition(ex)) {
                        haltedAmberWithPosition[0]++;
                    }
                }

                @Override
                public void after(Exchange ex, FlowGen.Step s) {
                    String where = "seed " + sd + ", step " + s.index() + ", " + s.command();
                    for (Event e : s.outcome().events()) {
                        if (e instanceof Event.ConditionalPlaced p) {
                            conditionalInstrument.put(p.conditionalId(), p.instrument());
                        }
                        if (e instanceof Event.MarginPositionOpened m) {
                            positionInstrument.put(m.positionId(), m.instrument());
                        }
                        String on = instrumentOf(e, conditionalInstrument, positionInstrument);
                        if (on != null && halted.contains(on)) {
                            fail(e.getClass().getSimpleName() + " on halted " + on + ": " + where + ", event " + e);
                        }
                    }
                    if (s.command() instanceof Command.Payout p && p.kind() == Event.PayoutKind.REDEMPTION
                            && s.outcome().accepted() && redeemed.add(p.instrument())) {
                        redemptions[0]++;
                    }
                    for (String bond : redeemed) {
                        assertFalse(ex.isOpen(bond), "redeemed " + bond + " is open again: " + where);
                    }
                }
            });
        }
        System.out.println("HaltedMarketPropertyTest over " + SEEDS + " seeds x " + STEPS + " steps: "
                + haltedCommands[0] + " commands with a halted instrument, " + haltedAmberWithPosition[0]
                + " sent to a halted AMBER with a position open, " + redemptions[0] + " redemptions");
        assertTrue(haltedAmberWithPosition[0] > 0,
                "no command reached a halted AMBER while a position was open: the margin path is not exercised");
        assertTrue(redemptions[0] > 0, "no bond was redeemed: the redeemed-stays-halted check is vacuous");
    }

    /** The instrument an event acts on, for the four kinds a halted book must not produce; otherwise null. */
    private static String instrumentOf(Event e, Map<Long, String> conditionals, Map<Long, String> positions) {
        return switch (e) {
            case Event.TradeExecuted t -> t.instrument();
            case Event.OrderAccepted o -> o.instrument();
            case Event.ConditionalTriggered t -> conditionals.get(t.conditionalId());
            case Event.MarginStopOut m -> positions.get(m.positionId());
            default -> null;
        };
    }

    private static boolean targets(Command c, String instrument) {
        return switch (c) {
            case Command.PlaceOrder p -> p.instrument().equals(instrument);
            case Command.PlaceConditional p -> p.instrument().equals(instrument);
            case Command.OpenMargin p -> p.instrument().equals(instrument);
            case Command.CloseMargin p -> true; // FlowGen opens margin positions on AMBER only
            default -> false;
        };
    }

    private static boolean anyOpenPosition(Exchange ex) {
        for (String person : FlowGen.PEOPLE) {
            for (MarginView v : ex.positionsOf(person, Integer.MAX_VALUE)) {
                if (v.status() == MarginView.Status.OPEN) {
                    return true;
                }
            }
        }
        return false;
    }
}
