package com.lfae.api.utils;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The WebP reader. The three files in src/test/resources/images/ were made by Chrome's
 * canvas.toBlob, as the dashboard will make them; the broken ones are those files edited here.
 */
class WebpTest {

    @Test
    void readsALossyPhoto() throws IOException {
        assertThat(Webp.read(fixture("lossy-40x30.webp")))
                .contains(new Webp.Info(40, 30, false, false));
    }

    @Test
    void readsALosslessPhoto() throws IOException {
        assertThat(Webp.read(fixture("lossless-24x18.webp")))
                .contains(new Webp.Info(24, 18, false, false));
    }

    @Test
    void readsAPhotoWithTransparency() throws IOException {
        assertThat(Webp.read(fixture("alpha-36x20.webp")))
                .contains(new Webp.Info(36, 20, false, false));
    }

    @Test
    void refusesOtherFormats() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8);

        assertThat(Webp.read(png)).isEmpty();
        assertThat(Webp.read(svg)).isEmpty();
        assertThat(Webp.read(new byte[0])).isEmpty();
        assertThat(Webp.read(null)).isEmpty();
    }

    @Test
    void refusesAFileCutShort() throws IOException {
        byte[] photo = fixture("lossy-40x30.webp");
        byte[] cut = Arrays.copyOf(photo, photo.length - 10);

        // As uploaded, and with the RIFF size fixed to hide the cut: the last chunk no longer fits
        assertThat(Webp.read(cut)).isEmpty();
        assertThat(Webp.read(withRiffSize(cut))).isEmpty();
    }

    @Test
    void refusesACanvasThatDoesNotMatchItsImage() throws IOException {
        byte[] photo = fixture("lossy-40x30.webp");
        // VP8X's canvas width - 1 is at byte 24
        photo[24] = 99;

        assertThat(Webp.read(photo)).isEmpty();
    }

    @Test
    void tellsAnAnimationApart() throws IOException {
        byte[] photo = fixture("lossy-40x30.webp");
        // VP8X's flags are at byte 20; 0x02 means animated
        photo[20] |= 0x02;

        assertThat(Webp.read(photo)).hasValueSatisfying(info -> assertThat(info.animated()).isTrue());
    }

    @Test
    void tellsMetadataApart() throws IOException {
        byte[] photo = fixture("lossy-40x30.webp");
        // An odd-sized chunk, so its padding byte is checked too
        byte[] exif = chunk("EXIF", new byte[]{'M', 'M', 0, 42, 0});

        assertThat(Webp.read(withRiffSize(concat(photo, exif))))
                .hasValueSatisfying(info -> assertThat(info.hasMetadata()).isTrue());
    }

    @Test
    void refusesAChunkWithoutItsPaddingByte() throws IOException {
        byte[] photo = fixture("lossy-40x30.webp");
        byte[] exif = chunk("EXIF", new byte[]{'M', 'M', 0, 42, 0});
        byte[] withoutPadding = Arrays.copyOf(exif, exif.length - 1);

        assertThat(Webp.read(withRiffSize(concat(photo, withoutPadding)))).isEmpty();
    }

    private static byte[] fixture(String name) throws IOException {
        try (InputStream in = WebpTest.class.getResourceAsStream("/images/" + name)) {
            assertThat(in).as(name).isNotNull();
            return in.readAllBytes();
        }
    }

    // A chunk as WebP writes it: type, little-endian size, data, padding to an even size
    private static byte[] chunk(String type, byte[] data) {
        ByteBuffer buffer = ByteBuffer.allocate(8 + data.length + (data.length & 1)).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put(type.getBytes(StandardCharsets.ISO_8859_1)).putInt(data.length).put(data);
        return buffer.array();
    }

    private static byte[] withRiffSize(byte[] file) {
        byte[] copy = file.clone();
        ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN).putInt(4, copy.length - 8);
        return copy;
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] both = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        return both;
    }
}
