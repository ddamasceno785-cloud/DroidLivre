package dev.davi.lojalivre;

/**
 * Contas puras de imagem (sem Android), testaveis na JVM.
 *
 * 0.8.1: o decode de capturas/arte precisa de teto de pixels, nao so de
 * "lado alvo": uma captura 1080x2400 decodificada inteira ocupa ~10 MB
 * em ARGB_8888 e, somada a icones e ao catalogo, derruba aparelho de
 * pouca RAM (Moto e22). O sample e potencia de 2 (exigencia do
 * BitmapFactory) e cresce ate caber no lado alvo E no teto de pixels.
 */
public final class ImageMath {
    private ImageMath() { }

    /** Teto de pixels de uma imagem decodificada (~1,8 MP). */
    public static final int MAX_PIXELS = 1_800_000;

    public static int computeSampleSize(int width, int height, int targetPx) {
        return computeSampleSize(width, height, targetPx, MAX_PIXELS);
    }

    public static int computeSampleSize(int width, int height, int targetPx,
                                        int maxPixels) {
        if (width <= 0 || height <= 0) return 1;
        int target = Math.max(16, targetPx);
        int sample = 1;
        // metade ainda maior que o alvo nos dois lados relevantes:
        // continua reduzindo (mesma regra da 0.7.1, agora com teto)
        while (width / (sample * 2) >= target || height / (sample * 2) >= target) {
            sample *= 2;
            if (sample >= 64) break;
        }
        // teto de pixels: captura alta/estreita ou arte gigante nao
        // pode virar bitmap de dezenas de MB
        while (sample < 64
                && (long) (width / sample) * (height / sample) > maxPixels) {
            sample *= 2;
        }
        return sample;
    }

    /** Bytes estimados do bitmap decodificado (ARGB_8888 = 4 B/px). */
    public static long estimatedBytes(int width, int height, int sample,
                                      int bytesPerPixel) {
        if (width <= 0 || height <= 0 || sample <= 0) return 0;
        long w = Math.max(1, width / sample);
        long h = Math.max(1, height / sample);
        return w * h * Math.max(1, bytesPerPixel);
    }
}
