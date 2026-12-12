package dev.thenu.mbp.core.math;

public final class ColorMath {

    private static final double[] LINEAR_SRGB_LUT = new double[256];
    private static final double POW_25_TO_7 = Math.pow(25.0, 7.0);

    static {
        for (int channel = 0; channel < 256; channel++) {
            double normalized = channel / 255.0;
            LINEAR_SRGB_LUT[channel] = normalized <= 0.04045
                    ? normalized / 12.92
                    : Math.pow((normalized + 0.055) / 1.055, 2.4);
        }
    }

    private ColorMath() {}

    public static double[] srgbToLab(int red8, int green8, int blue8) {
        double linearRed = LINEAR_SRGB_LUT[red8];
        double linearGreen = LINEAR_SRGB_LUT[green8];
        double linearBlue = LINEAR_SRGB_LUT[blue8];

        double xyzX = (0.4124564 * linearRed + 0.3575761 * linearGreen + 0.1804375 * linearBlue) / 0.95047;
        double xyzY = (0.2126729 * linearRed + 0.7151522 * linearGreen + 0.0721750 * linearBlue);
        double xyzZ = (0.0193339 * linearRed + 0.1191920 * linearGreen + 0.9503041 * linearBlue) / 1.08883;

        double compandedX = compandXyz(xyzX);
        double compandedY = compandXyz(xyzY);
        double compandedZ = compandXyz(xyzZ);

        double lightness = 116.0 * compandedY - 16.0;
        double greenRedAxis = 500.0 * (compandedX - compandedY);
        double blueYellowAxis = 200.0 * (compandedY - compandedZ);

        return new double[]{lightness, greenRedAxis, blueYellowAxis};
    }

    public static double[] labToLch(double[] lab) {
        double lightness = lab[0];
        double chroma = Math.hypot(lab[1], lab[2]);
        double hue = hueDeg(lab[1], lab[2]);
        return new double[]{lightness, chroma, hue};
    }

    private static double compandXyz(double value) {
        return value > 0.008856
                ? Math.cbrt(value)
                : 7.787 * value + 16.0 / 116.0;
    }

    private static double hueDeg(double a, double b) {
        if (a == 0.0 && b == 0.0) {
            return 0.0;
        }
        double angleDeg = Math.toDegrees(Math.atan2(b, a));
        return angleDeg < 0.0 ? angleDeg + 360.0 : angleDeg;
    }

    private static double rad(double deg) {
        return Math.toRadians(deg);
    }

    public static double deltaE2000(double[] lab1, double[] lab2) {
        double lightness1 = lab1[0];
        double a1 = lab1[1];
        double b1 = lab1[2];

        double lightness2 = lab2[0];
        double a2 = lab2[1];
        double b2 = lab2[2];

        double chroma1 = Math.hypot(a1, b1);
        double chroma2 = Math.hypot(a2, b2);
        double avgChromaPow7 = Math.pow((chroma1 + chroma2) / 2.0, 7.0);
        double chromaAdjustmentFactor = 0.5 * (1.0 - Math.sqrt(avgChromaPow7 / (avgChromaPow7 + POW_25_TO_7)));

        double adjA1 = (1.0 + chromaAdjustmentFactor) * a1;
        double adjA2 = (1.0 + chromaAdjustmentFactor) * a2;

        double adjChroma1 = Math.hypot(adjA1, b1);
        double adjChroma2 = Math.hypot(adjA2, b2);

        double adjHueDeg1 = hueDeg(adjA1, b1);
        double adjHueDeg2 = hueDeg(adjA2, b2);

        double deltaLightness = lightness2 - lightness1;
        double deltaChroma = adjChroma2 - adjChroma1;

        double deltaHueDeg = 0.0;
        if (adjChroma1 * adjChroma2 != 0.0) {
            deltaHueDeg = adjHueDeg2 - adjHueDeg1;
            if (deltaHueDeg > 180.0) {
                deltaHueDeg -= 360.0;
            } else if (deltaHueDeg < -180.0) {
                deltaHueDeg += 360.0;
            }
        }
        double deltaHue = 2.0 * Math.sqrt(adjChroma1 * adjChroma2) * Math.sin(rad(deltaHueDeg / 2.0));

        double avgLightness = (lightness1 + lightness2) / 2.0;
        double avgAdjChroma = (adjChroma1 + adjChroma2) / 2.0;

        double avgAdjHueDeg;
        if (adjChroma1 * adjChroma2 == 0.0) {
            avgAdjHueDeg = adjHueDeg1 + adjHueDeg2;
        } else if (Math.abs(adjHueDeg1 - adjHueDeg2) <= 180.0) {
            avgAdjHueDeg = (adjHueDeg1 + adjHueDeg2) / 2.0;
        } else {
            avgAdjHueDeg = (adjHueDeg1 + adjHueDeg2 < 360.0)
                    ? (adjHueDeg1 + adjHueDeg2 + 360.0) / 2.0
                    : (adjHueDeg1 + adjHueDeg2 - 360.0) / 2.0;
        }

        double hueWeightFactor = 1.0
                - 0.17 * Math.cos(rad(avgAdjHueDeg - 30.0))
                + 0.24 * Math.cos(rad(2.0 * avgAdjHueDeg))
                + 0.32 * Math.cos(rad(3.0 * avgAdjHueDeg + 6.0))
                - 0.20 * Math.cos(rad(4.0 * avgAdjHueDeg - 63.0));

        double hueRotationDeg = 30.0 * Math.exp(-Math.pow((avgAdjHueDeg - 275.0) / 25.0, 2.0));
        double avgAdjChromaPow7 = Math.pow(avgAdjChroma, 7.0);
        double chromaRotationFactor = 2.0 * Math.sqrt(avgAdjChromaPow7 / (avgAdjChromaPow7 + POW_25_TO_7));

        double lightnessOffset = avgLightness - 50.0;
        double lightnessWeight = 1.0 + (0.015 * lightnessOffset * lightnessOffset)
                / Math.sqrt(20.0 + lightnessOffset * lightnessOffset);
        double chromaWeight = 1.0 + 0.045 * avgAdjChroma;
        double hueWeight = 1.0 + 0.015 * avgAdjChroma * hueWeightFactor;
        double rotationTerm = -Math.sin(rad(2.0 * hueRotationDeg)) * chromaRotationFactor;

        double weightedLightness = deltaLightness / lightnessWeight;
        double weightedChroma = deltaChroma / chromaWeight;
        double weightedHue = deltaHue / hueWeight;

        double squaredDifference = weightedLightness * weightedLightness
                + weightedChroma * weightedChroma
                + weightedHue * weightedHue
                + rotationTerm * weightedChroma * weightedHue;

        return Math.sqrt(Math.max(0.0, squaredDifference));
    }
}
