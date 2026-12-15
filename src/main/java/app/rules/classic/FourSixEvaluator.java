package app.rules.classic;

import java.util.List;

/**
 * Evaluador de cierre Clásica: escalera de 6 cartas + cuarta de 4 cartas (-15 pts).
 */
public final class FourSixEvaluator extends AbstractPatternCloseEvaluator {

    public static final String CLOSE_TYPE = "FOUR_SIX";
    public static final int BONUS_POINTS = -15;
    private static final List<Integer> PATTERN = List.of(6, 4);

    public FourSixEvaluator() {
        super(CLOSE_TYPE, BONUS_POINTS);
    }

    @Override
    protected List<Integer> targetPattern() {
        return PATTERN;
    }
}
