package local.skinexport;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;

public final class SkinFilesTest {
    public static void main(String[] args) throws Exception {
        var root = Files.createTempDirectory("skin-export-test-");
        try {
            var folder = root.resolve("saved-skins");
            int[] pixels = new int[64 * 64];
            pixels[0] = 0xff1234cd;
            pixels[1] = 0x8054bc18;
            var first = SkinFiles.savePixels(folder, "Alex", 64, 64, pixels);
            require(first.getParent().equals(folder), "Unsafe output path");
            require(first.getFileName().toString().equals("Alex.png"), "Wrong filename");
            var image = ImageIO.read(first.toFile());
            require(Arrays.equals(image.getRGB(0, 0, 64, 64, null, 0, 64), pixels), "Pixel data changed");
            var second = SkinFiles.saveResource(folder, "Alex", () -> Files.newInputStream(first));
            require(second.getFileName().toString().equals("Alex_2.png"), "Repeated export overwrote a file");
            require(SkinFiles.savePixels(folder, "../Test", 64, 64, pixels).equals(folder.resolve("___Test.png")), "Unsafe name");
            require(SkinFiles.savePixels(folder, "CON", 64, 64, pixels).equals(folder.resolve("_CON.png")), "Reserved filename");
            var copy = ImageIO.read(second.toFile());
            require(Arrays.equals(copy.getRGB(0, 0, 64, 64, null, 0, 64), pixels), "Resource pixels changed");
            try {
                SkinFiles.saveResource(folder, "Invalid", () -> new ByteArrayInputStream(new byte[8]));
                throw new AssertionError("Invalid resource accepted");
            } catch (UncheckedIOException expected) {
                require(!Files.exists(folder.resolve("Invalid.png")), "Invalid resource left a file");
            }
        } finally {
            try (var paths = Files.walk(root)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        System.out.println("SkinFiles tests passed");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
