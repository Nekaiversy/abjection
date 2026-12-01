package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.function.Predicate;

/** Minecraft front-view T-pose: native proportions, with arms rotated out at the shoulders. */
public final class MinecraftBodyLayout {
    public record Box(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }
    public record Face(int u, int v, int width, int height, int outerU, int outerV) {}
    private MinecraftBodyLayout() {}

    public static Box box(BodyPart part, boolean slim) {
        return switch (part) {
            case HEAD -> new Box(94, 20, 32, 32);
            case TORSO -> new Box(94, 52, 32, 48);
            case LEFT_ARM -> new Box(126, 52, 48, slim ? 12 : 16);
            case RIGHT_ARM -> new Box(46, 52, 48, slim ? 12 : 16);
            case LEFT_LEG -> new Box(110, 100, 16, 48);
            case RIGHT_LEG -> new Box(94, 100, 16, 48);
        };
    }
    public static BodyPart partAt(double x, double y, boolean slim) {
        return partAt(x, y, slim, part -> false);
    }
    public static Box visibleBox(BodyPart part, boolean slim, boolean amputated) {
        Box full = box(part, slim);
        if (!amputated) return full;
        int stumpLength = 14;
        return switch (part) {
            case RIGHT_ARM -> new Box(full.x() + full.width() - stumpLength, full.y(), stumpLength, full.height());
            case LEFT_ARM -> new Box(full.x(), full.y(), stumpLength, full.height());
            case RIGHT_LEG, LEFT_LEG -> new Box(full.x(), full.y(), full.width(), stumpLength);
            default -> full;
        };
    }
    public static BodyPart partAt(double x, double y, boolean slim, Predicate<BodyPart> amputated) {
        for (BodyPart part : BodyPart.values()) {
            if (visibleBox(part, slim, amputated.test(part)).contains(x, y)) return part;
        }
        return null;
    }
    public static Face face(BodyPart part, boolean slim) {
        return switch (part) {
            case HEAD -> new Face(8, 8, 8, 8, 40, 8);
            case TORSO -> new Face(20, 20, 8, 12, 20, 36);
            case LEFT_ARM -> new Face(36, 52, slim ? 3 : 4, 12, 52, 52);
            case RIGHT_ARM -> new Face(44, 20, slim ? 3 : 4, 12, 44, 36);
            case LEFT_LEG -> new Face(20, 52, 4, 12, 4, 52);
            case RIGHT_LEG -> new Face(4, 20, 4, 12, 4, 36);
        };
    }
}
