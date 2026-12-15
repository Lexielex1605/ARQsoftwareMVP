package app.rules.classic;

import java.util.List;

/**
 * Evaluador de cierre Clásica: escalera completa de 10 cartas (-25 pts).
 */
public final class FullStraightEvaluator extends AbstractPatternCloseEvaluator {

    public static final String CLOSE_TYPE = "FULL_STRAIGHT";
    public static final int BONUS_POINTS = -25;
    private static final List<Integer> PATTERN = List.of(10);

    public FullStraightEvaluator() {
        super(CLOSE_TYPE, BONUS_POINTS);
    }

    @Override
    protected List<Integer> targetPattern() {
        return PATTERN;
    }
}
