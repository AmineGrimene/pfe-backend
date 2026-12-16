package com.esprit.demopfe.user;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfilePhotoService {
    private static final Logger log = LoggerFactory.getLogger(ProfilePhotoService.class);
    private static final Pattern FILENAME = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]jpg");
    private final UserService users;
    private final Path directory;

    public ProfilePhotoService(UserService users, @Value("${app.storage.profile-photos-dir}") String location) {
        this.users = users;
        this.directory = Path.of(location).normalize();
        if (!directory.isAbsolute()) {
            throw new IllegalArgumentException("Absolute photo directory required");
        }
    }

    public User upload(long actorId, MultipartFile file) {
        byte[] jpeg = normalize(file);
        String name = UUID.randomUUID() + ".jpg";
        boolean created = false;
        try {
            Files.createDirectories(directory);
            try (var output = Files.newOutputStream(directory.resolve(name), StandardOpenOption.CREATE_NEW)) {
                created = true;
                output.write(jpeg);
            }
        } catch (IOException ex) {
            if (created) removeFile(name);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }

        UserService.PhotoChange change;
        try {
            change = users.replaceMyPhoto(actorId, name);
        } catch (RuntimeException ex) {
            removeFile(name);
            throw ex;
        }
        // The transactional service has committed before the old file is removed.
        removeFile(change.previous());
        return change.account();
    }

    public void delete(long actorId) {
        removeFile(users.replaceMyPhoto(actorId, null).previous());
    }

    public byte[] read(long actorId, long targetId) {
        String name = users.visiblePhoto(actorId, targetId);
        if (!FILENAME.matcher(name).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        try (var input = Files.newInputStream(directory.resolve(name), LinkOption.NOFOLLOW_LINKS)) {
            return input.readAllBytes();
        } catch (NoSuchFileException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void removeFile(String name) {
        if (name == null || !FILENAME.matcher(name).matches()) return;
        try {
            Files.deleteIfExists(directory.resolve(name));
        } catch (IOException ex) {
            log.warn("Could not remove an unused profile photo");
        }
    }

    private byte[] normalize(MultipartFile file) {
        if (file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (file.getSize() > 2 * 1024 * 1024) throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE);

        BufferedImage image;
        try (var stream = file.getInputStream(); var input = new MemoryCacheImageInputStream(stream)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("JPEG") && !format.equalsIgnoreCase("PNG")) {
                    throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 4096 || height > 4096 || (long) width * height > 12_000_000) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
                }
                // Some readers recover truncated data and only emit a warning.
                reader.addIIOReadWarningListener((source, warning) -> {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
                });
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        double scale = Math.min(1.0, 512.0 / Math.max(image.getWidth(), image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        var rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = rgb.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(image, 0, 0, width, height, Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        var output = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(rgb, "JPEG", output)) throw new IOException();
            return output.toByteArray();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
