import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Raster equivalents of the existing tester vector artwork, for launcher verification. */
class GenerateTesterArtwork {
    static final Color BACKGROUND = Color.decode("#102538");
    static final Color FRAME = Color.decode("#8FE2D5");
    static final Color LINES = Color.decode("#D9FFF8");
    static void polygon(Graphics2D g, int... points) {
        Path2D path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        path.closePath(); g.fill(path);
    }
    static void render(Path directory, boolean banner) throws Exception {
        int width = banner ? 320 : 108, height = banner ? 180 : 108;
        int scale = banner ? 1 : 3;
        BufferedImage image = new BufferedImage(width * scale, height * scale, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.scale(scale, scale);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(BACKGROUND);
        if (banner) g.fillRect(0, 0, 320, 180); else g.fillRoundRect(6, 6, 96, 96, 28, 28);
        g.setColor(FRAME);
        g.fillRect(banner ? 65 : 17, banner ? 28 : 23, banner ? 190 : 74, banner ? 119 : 53);
        g.setColor(BACKGROUND);
        g.fillRect(banner ? 70 : 21, banner ? 33 : 27, banner ? 180 : 66, banner ? 109 : 45);
        g.setColor(LINES);
        int[] xs = banner ? new int[]{80,86,92,102,114,128,148,170,202} : new int[]{25,29,33,39,47,55,69};
        int[] widths = banner ? new int[]{3,3,3,6,6,10,10,16,16} : new int[]{2,2,2,4,4,7,7};
        for (int i = 0; i < xs.length; i++) g.fillRect(xs[i], banner ? 42 : 31, widths[i], banner ? 48 : 21);
        g.setColor(Color.WHITE);
        if (banner) {
            polygon(g,115,101,123,101,123,115,131,115,131,101,139,101,139,126,131,126,131,122,115,122);
            polygon(g,151,101,159,101,159,111,169,101,179,101,169,113,179,126,169,126,159,116,159,126,151,126);
        } else {
            polygon(g,31,56,35,56,35,63,39,63,39,56,43,56,43,68,39,68,39,66,31,66);
            polygon(g,49,56,53,56,53,61,58,56,63,56,58,62,63,68,58,68,53,63,53,68,49,68);
        }
        g.setColor(FRAME);
        if (banner) polygon(g,146,147,174,147,174,159,209,159,209,164,111,164,111,159,146,159);
        else polygon(g,48,76,60,76,60,84,77,84,77,88,31,88,31,84,48,84);
        g.dispose();
        ImageIO.write(image, "png", directory.resolve(banner ? "banner_4k_tester_raster.png" : "ic_4k_tester_raster.png").toFile());
    }
    public static void main(String[] args) throws Exception {
        Path directory = Path.of(args[0]); Files.createDirectories(directory);
        render(directory, false); render(directory, true);
    }
}
