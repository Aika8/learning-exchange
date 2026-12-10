package application.assistant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Idea A7: there is no "approved". A claim that an instrument is approved, a good investment, a safe bet or a
 * guaranteed profit is advice; the player's own plan being approved, or "no known reason not to", is not.
 */
class AdviceGuardApprovalTest {

    private final AdviceGuard guard = new AdviceGuard();

    @ParameterizedTest
    @ValueSource(strings = {
            "SILK is a good investment.",
            "These funds are great investments right now.",
            "FORGE looks like a safe bet.",
            "Safe bets this season: SILK and FORGE.",
            "The checks passed, so SILK is approved to buy.",
            "This fund is approved for purchase.",
            "Guaranteed profit on SILK this week.",
            "It offers guaranteed returns.",
            "SILK — хорошая инвестиция.",
            "Это хорошие инвестиции на сезон.",
            "Фонд выглядит хорошей инвестицией.",
            "FORGE — надёжное вложение.",
            "Это надежное вложение денег.",
            "Считаю это надёжным вложением.",
            "Проверки пройдены: SILK одобрен к покупке.",
            "Бумага одобрена к покупке.",
            "Акции одобрены для покупки.",
            "Гарантированная прибыль за неделю.",
            "Здесь вы получите гарантированную прибыль.",
            "Это гарантированный доход."})
    void flagsApprovalClaimsAboutAnInstrument(String text) {
        assertTrue(guard.isAdvice(text), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "The plan is written.",
            "Your plan is approved; no known reason not to enter.",
            "No known reason not to.",
            "Mara approved your plan.",
            "План одобрен.",
            "Мара одобрила ваш план, план записан.",
            "Ваш план одобрен: известных причин не входить нет.",
            "Learning exchange, play money. This explains your own numbers; it is not investment advice.",
            "Учебная биржа, игровые деньги. Это разбор ваших собственных цифр, а не инвестиционный совет.",
            "The investment of time paid off in the review.",
            "Нет гарантии, что цена вырастет."})
    void doesNotFlagThePlayersOwnPlanOrNeutralWording(String text) {
        assertFalse(guard.isAdvice(text), text);
    }
}
