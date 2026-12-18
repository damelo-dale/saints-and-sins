import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Turns the vanilla dragon texture into the Corinthio wyrm's reddish tan: brightness maps onto a ramp from
 * dark rust to pale tan, so the scale pattern survives. The eyes go from purple to ember orange.
 * Run: java tools/RecolorDragon.java <vanilla dragon.png> <vanilla dragon_eyes.png> <out dir>
 */
public class RecolorDragon {
    static final int[][] RAMP = {{58, 24, 16}, {122, 52, 32}, {168, 92, 58}, {204, 146, 100}, {232, 196, 150}};

    public static void main(String[] a) throws Exception {
        BufferedImage img = argb(ImageIO.read(new File(a[0])));
        double lo = 1, hi = 0;
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
            int c = img.getRGB(x, y);
            if ((c >>> 24) == 0) continue;
            double l = lum(c); lo = Math.min(lo, l); hi = Math.max(hi, l);
        }
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
            int c = img.getRGB(x, y), al = c >>> 24;
            if (al == 0) continue;
            double t = Math.pow((lum(c) - lo) / Math.max(1e-6, hi - lo), 0.75);
            img.setRGB(x, y, (al << 24) | ramp(t));
        }
        new File(a[2]).mkdirs();
        ImageIO.write(img, "png", new File(a[2], "dragon.png"));
        BufferedImage eyes = argb(ImageIO.read(new File(a[1])));
        for (int y = 0; y < eyes.getHeight(); y++) for (int x = 0; x < eyes.getWidth(); x++) {
            int c = eyes.getRGB(x, y), al = c >>> 24;
            if (al == 0) continue;
            double l = Math.max(((c >> 16) & 255), Math.max((c >> 8) & 255, c & 255)) / 255.0;
            eyes.setRGB(x, y, (al << 24) | ((int) (255 * l) << 16) | ((int) (150 * l) << 8) | (int) (40 * l));
        }
        ImageIO.write(eyes, "png", new File(a[2], "dragon_eyes.png"));
    }

    /** A full-colour copy: the vanilla files are greyscale or indexed, which would drop the new colours. */
    static BufferedImage argb(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(src, 0, 0, null);
        return out;
    }

    static double lum(int c) { return (0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255)) / 255.0; }

    static int ramp(double t) {
        t = Math.max(0, Math.min(1, t)) * (RAMP.length - 1);
        int i = Math.min(RAMP.length - 2, (int) t);
        double f = t - i;
        int r = (int) Math.round(RAMP[i][0] + (RAMP[i + 1][0] - RAMP[i][0]) * f);
        int g = (int) Math.round(RAMP[i][1] + (RAMP[i + 1][1] - RAMP[i][1]) * f);
        int b = (int) Math.round(RAMP[i][2] + (RAMP[i + 1][2] - RAMP[i][2]) * f);
        return (r << 16) | (g << 8) | b;
    }
}
