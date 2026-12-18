package ru.tantsev.vivobook;

import java.util.Random;

final class Grain {
    static int[] pixels(int width, int height) {
        int[] data = new int[Math.multiplyExact(width, height)];
        Random random = new Random(255);
        for (int i = 0; i < data.length; i++) {
            data[i] = 0xff000000 | random.nextInt(255) * 0x010101;
        }
        return data;
    }
}
