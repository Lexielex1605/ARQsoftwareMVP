package app.rules.classic;

import java.util.List;

/**
 * Evaluador de cierre Clásica: escalera de 7 cartas + terna de 3 cartas (-20 pts).
 */
public final class SevenThreeEvaluator extends AbstractPatternCloseEvaluator {

    public static final String CLOSE_TYPE = "SEVEN_THREE";
    public static final int BONUS_POINTS = -20;
    private static final List<Integer> PATTERN = List.of(7, 3);

    public SevenThreeEvaluator() {
        super(CLOSE_TYPE, BONUS_POINTS);
    }

    @Override
    protected List<Integer> targetPattern() {
        return PATTERN;
    }
}
