package com.wakandacompass;

/** Calculos de direcao (norte = -Z, leste = +X). */
public final class DirectionUtil {
    private static final String[] NAMES = {
            "Norte", "Nordeste", "Leste", "Sudeste", "Sul", "Sudoeste", "Oeste", "Noroeste"
    };
    // ↑ ↗ → ↘ ↓ ↙ ← ↖
    private static final String[] ARROWS = {
            "\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"
    };

    private DirectionUtil() {
    }

    /** Angulo da bussola (0 = norte, 90 = leste) para um deslocamento dx/dz. */
    public static double compassAngle(double dx, double dz) {
        double deg = Math.toDegrees(Math.atan2(dx, -dz));
        return (deg % 360.0 + 360.0) % 360.0;
    }

    /** Direcao do jogador (0 = norte) a partir do yaw do Minecraft. */
    public static double headingFromYaw(float yaw) {
        return ((yaw + 180.0) % 360.0 + 360.0) % 360.0;
    }

    private static int sector(double degrees) {
        return Math.floorMod(Math.round(degrees / 45.0), 8);
    }

    public static String cardinalName(double compassAngle) {
        return NAMES[sector(compassAngle)];
    }

    /** Seta relativa a para onde o jogador esta olhando (↑ = a frente). */
    public static String relativeArrow(double compassAngle, double playerHeading) {
        return ARROWS[sector(compassAngle - playerHeading)];
    }
}
