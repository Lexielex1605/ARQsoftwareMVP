package app.rules.classic;

import java.util.List;

/**
 * Evaluador de cierre Clásica: cuarta de 4 cartas + dos ternas de 3 cartas (-10 pts).
 */
public final class FourThreeThreeEvaluator extends AbstractPatternCloseEvaluator {

    public static final String CLOSE_TYPE = "FOUR_THREE_THREE";
    public static final int BONUS_POINTS = -10;
    private static final List<Integer> PATTERN = List.of(4, 3, 3);

    public FourThreeThreeEvaluator() {
        super(CLOSE_TYPE, BONUS_POINTS);
    }

    @Override
    protected List<Integer> targetPattern() {
        return PATTERN;
    }
}
