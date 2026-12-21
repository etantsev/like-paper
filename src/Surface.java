package ru.tantsev.likepaper;

/** Stable preference IDs, also the display order in both surfaces arrays. */
final class Surface {
    static final int ORIGINAL = 0, OFFSET = 1, BOOK = 2, NEWS = 3, WATERCOLOR = 4,
        E_INK = 5, MATTE = 6, COUNT = 7;

    private Surface() {}

    // Sample by absolute coordinates: no repeating tiles or seams at render block edges.
    private static int dot(int x, int y, int seed) {
        int h = x * 0x1f123bb5 + y * 0x5f356495 + seed;
        h = (h ^ (h >>> 16)) * 0x7feb352d;
        h = (h ^ (h >>> 15)) * 0x846ca68b;
        return (h >>> 24) - 128;
    }

    // Smooth interpolation of signed noise, with independent fibre length and width.
    private static int noise(int x, int y, int w, int h, int seed) {
        if (w == 1 && h == 1) return dot(x, y, seed);
        int i = x / w, j = y / h;
        float u = (x % w) / (float) w, v = (y % h) / (float) h;
        u *= u * (3 - 2 * u);
        v *= v * (3 - 2 * v);
        int a = dot(i, j, seed), b = dot(i, j + 1, seed);
        float top = a + u * (dot(i + 1, j, seed) - a);
        float bottom = b + u * (dot(i + 1, j + 1, seed) - b);
        return (int) (top + v * (bottom - top));
    }

    static int sample(int type, int x, int y, int s) {
        int fine = dot(x, y, 11);
        int n;
        switch (type) {
            case OFFSET: // Fine, even stock with a little tooth at the selected scale.
                n = (fine * 2 + noise(x, y, s, s, 23)) / 3;
                break;
            case BOOK: // Diffuse pulp clouds under short horizontal fibres.
                n = fine / 4 + noise(x, y, 4*s, s, 31) / 2 + noise(x, y, 11*s, 9*s, 43) * 2 / 3;
                break;
            case NEWS: // Two crossing, slanted fibre fields, with darker stray strands.
                int bend = noise(x, y, 13*s, 11*s, 47) * s / 40;
                int strand = noise(x, y + (x + 16*s) / 4 + bend, 8*s, s, 53);
                int cross = noise(x + (y + 16*s) / 3 - bend, y, s, 5*s, 67);
                n = fine / 2 + (strand + cross) / 2 + Math.min(0, strand + 55) * 2 + 12;
                break;
            case WATERCOLOR: // Side lighting: height difference across a rough sheet.
                int d = 2*s;
                int relief = noise(x + d, y + d, 6*s, 6*s, 71) - noise(x, y, 6*s, 6*s, 71);
                n = fine / 5 + relief + noise(x, y, d, d, 83) / 2;
                break;
            case E_INK: // Mostly pale pigment, with scattered darker microcapsules.
                int pigment = noise(x, y, s + 1, s + 1, 97);
                n = fine / 3 + 32 + Math.min(0, pigment) * 3 / 2;
                break;
            case MATTE: // Suppress low frequencies, leaving a faint micro-grain.
                n = (2 * fine - dot(x + s, y, 11) - dot(x, y + s, 11)) / 6
                    + noise(x, y, s, s, 101) / 5;
                break;
            default: throw new IllegalArgumentException("Unknown surface " + type);
        }
        return Math.max(0, Math.min(255, 128 + n));
    }
}
