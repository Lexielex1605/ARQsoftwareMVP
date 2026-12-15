package app.rules.classic;

import app.core.Card;
import app.core.GameConfig;
import app.rules.engine.CloseEvaluation;
import app.rules.engine.HandPartition;
import app.rules.engine.HandPartitioner;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Clase base abstracta que aplica el patrón Template Method para los evaluadores
 * de cierre por tamaños de combinación en la modalidad Clásica.
 * Fija el esqueleto inmutable en {@link #evaluate(List, GameConfig, HandPartitioner)}
 * y delega en las subclases la definición del patrón requerido ({@link #targetPattern()}).
 */
public abstract class AbstractPatternCloseEvaluator implements IClassicCloseEvaluator {

    private final String closeType;
    private final int bonusPoints;

    protected AbstractPatternCloseEvaluator(String closeType, int bonusPoints) {
        Objects.requireNonNull(closeType, "El tipo de cierre no puede ser nulo");
        if (closeType.isBlank()) {
            throw new IllegalArgumentException("El tipo de cierre no puede estar vacío");
        }
        if (bonusPoints >= 0) {
            throw new IllegalArgumentException(
                    "La bonificación de cierre Clásico debe ser negativa, recibido: " + bonusPoints);
        }
        this.closeType = closeType;
        this.bonusPoints = bonusPoints;
    }

    @Override
    public final String getCloseType() {
        return closeType;
    }

    @Override
    public final int getBonusPoints() {
        return bonusPoints;
    }

    /**
     * Método plantilla (Template Method): fija el orden invariable de validación
     * (verificar tamaño de mano -> buscar partición exacta con el patrón de la subclase -> construir resultado).
     */
    @Override
    public final Optional<CloseEvaluation> evaluate(
            List<Card> hand,
            GameConfig config,
            HandPartitioner partitioner
    ) {
        Objects.requireNonNull(hand, "La mano no puede ser nula");
        Objects.requireNonNull(config, "La configuración no puede ser nula");
        Objects.requireNonNull(partitioner, "El particionador no puede ser nulo");
        if (!hasRequiredHandSize(hand)) {
            return Optional.empty();
        }
        return partitioner.findExactPartition(hand, targetPattern(), config.getCyclePolicy())
                .map(this::buildValidEvaluation);
    }

    /**
     * Paso abstracto implementado por cada subclase concreta (ej. [10], [7, 3], [6, 4], [4, 3, 3]).
     */
    protected abstract List<Integer> targetPattern();

    private boolean hasRequiredHandSize(List<Card> hand) {
        return hand.size() == GameConfig.HAND_SIZE;
    }

    private CloseEvaluation buildValidEvaluation(HandPartition partition) {
        return CloseEvaluation.valid(getCloseType(), getBonusPoints(), partition);
    }
}
