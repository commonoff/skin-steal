package local.skinexport;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class SkinFiles {
    @FunctionalInterface
    interface OpenResource {
        InputStream open() throws IOException;
    }

    static Path savePixels(Path folder, String name, int width, int height, int[] argb) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, argb, 0, width);
        return save(folder, name, image);
    }

    static Path saveResource(Path folder, String name, OpenResource open) {
        try (var stream = open.open()) {
            var image = ImageIO.read(stream);
            if (image == null) throw new IOException("Invalid skin image");
            return save(folder, name, image);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static Path save(Path folder, String name, BufferedImage image) {
        String safeName = name.replaceAll("[^a-zA-Z0-9_-]", "_");
        String stem = safeName.substring(0, Math.min(48, safeName.length()));
        if (stem.isEmpty() || stem.matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) stem = "_" + stem;
        try (var png = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", png)) throw new IOException("PNG writer unavailable");
            byte[] contents = png.toByteArray();
            Files.createDirectories(folder);
            for (int i = 1; ; i++) {
                Path path = folder.resolve(stem + (i == 1 ? "" : "_" + i) + ".png");
                try {
                    return Files.write(path, contents, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException ignored) {
                    // Keep previously exported skins.
                }
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
