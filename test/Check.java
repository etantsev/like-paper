package ru.tantsev.vivobook;

public class Check {
    public static void main(String[] args) {
        int[] reference = {159,248,226,6,34,54,81,14};
        int[] pixels = Grain.pixels(1216,2640);
        if (pixels.length != 3210240) throw new AssertionError();
        for (int i=0; i<reference.length; i++) {
            if (pixels[i] != (0xff000000 | reference[i]*65793)) throw new AssertionError(i);
        }
        System.out.println("X300 grain OK");
    }
}
