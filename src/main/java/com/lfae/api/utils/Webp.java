package com.lfae.api.utils;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Reads what the API needs from a WebP file without decoding its pixels: whether it is a well-formed
 * WebP, its width and height, and whether it is animated or carries metadata. The rules (sizes,
 * what is refused) belong to whoever calls it.
 */
public final class Webp {

    /**
     * What a WebP file says about itself.
     *
     * @param animated    several frames: not a photo
     * @param hasMetadata it carries EXIF or XMP, which may hold where the photo was taken
     */
    public record Info(int width, int height, boolean animated, boolean hasMetadata) {
    }

    private record Size(int width, int height) {
    }

    private Webp() {
    }

    /**
     * Reads the file's chunks. Empty when the bytes aren't a well-formed still or animated WebP: another
     * format (JPG, PNG, SVG…), a file cut short, or sizes that don't add up.
     */
    public static Optional<Info> read(byte[] bytes) {
        // "RIFF", the size of the rest, "WEBP", then at least one chunk header
        if (bytes == null || bytes.length < 20 || !isFourCc(bytes, 0, "RIFF") || !isFourCc(bytes, 8, "WEBP")) {
            return Optional.empty();
        }
        // The RIFF size counts every byte after its first 8: a file cut short or with extra bytes doesn't match
        if (uint32(bytes, 4) + 8 != bytes.length) {
            return Optional.empty();
        }

        Size canvas = null;
        Size frame = null;
        int frames = 0;
        boolean animated = false;
        boolean hasMetadata = false;

        // Each chunk: a 4-letter type, its size, its data, and one padding byte when the size is odd
        long offset = 12;
        while (offset < bytes.length) {
            if (offset + 8 > bytes.length) {
                return Optional.empty();
            }
            int start = (int) offset;
            String type = new String(bytes, start, 4, StandardCharsets.ISO_8859_1);
            long size = uint32(bytes, start + 4);
            int data = start + 8;
            if (data + size > bytes.length) {
                return Optional.empty();
            }

            switch (type) {
                case "VP8X" -> {
                    // The extended header: only valid as the first chunk. It holds the canvas size and flags
                    if (start != 12 || size < 10) {
                        return Optional.empty();
                    }
                    animated |= (bytes[data] & 0x02) != 0;
                    canvas = new Size(uint24(bytes, data + 4) + 1, uint24(bytes, data + 7) + 1);
                }
                case "VP8 " -> {
                    frame = lossyFrameSize(bytes, data, size);
                    frames++;
                }
                case "VP8L" -> {
                    frame = losslessFrameSize(bytes, data, size);
                    frames++;
                }
                case "ANIM", "ANMF" -> animated = true;
                case "EXIF", "XMP " -> hasMetadata = true;
                default -> {
                    // ICCP (the colour profile Chrome adds), ALPH (transparency) and unknown chunks are harmless
                }
            }
            if ((type.equals("VP8 ") || type.equals("VP8L")) && frame == null) {
                return Optional.empty();
            }
            offset = data + size + (size & 1);
        }
        // The last chunk's padding byte must be there too
        if (offset != bytes.length) {
            return Optional.empty();
        }

        if (animated) {
            // Its frames are inside ANMF chunks; the canvas gives the size
            if (canvas == null) {
                return Optional.empty();
            }
            return Optional.of(new Info(canvas.width(), canvas.height(), true, hasMetadata));
        }
        if (frames != 1) {
            return Optional.empty();
        }
        // A canvas that doesn't match its only image means a broken or tampered file
        if (canvas != null && !canvas.equals(frame)) {
            return Optional.empty();
        }
        return Optional.of(new Info(frame.width(), frame.height(), false, hasMetadata));
    }

    // Lossy (VP8): a 3-byte frame tag, the start code 9D 01 2A, then 14-bit width and height
    private static Size lossyFrameSize(byte[] bytes, int data, long size) {
        if (size < 10) {
            return null;
        }
        boolean keyFrame = (bytes[data] & 0x01) == 0;
        boolean startCode = (bytes[data + 3] & 0xFF) == 0x9D
                && (bytes[data + 4] & 0xFF) == 0x01
                && (bytes[data + 5] & 0xFF) == 0x2A;
        if (!keyFrame || !startCode) {
            return null;
        }
        int width = uint16(bytes, data + 6) & 0x3FFF;
        int height = uint16(bytes, data + 8) & 0x3FFF;
        if (width == 0 || height == 0) {
            return null;
        }
        return new Size(width, height);
    }

    // Lossless (VP8L): the signature 0x2F, then width - 1 and height - 1 in 14 bits each
    private static Size losslessFrameSize(byte[] bytes, int data, long size) {
        if (size < 5 || (bytes[data] & 0xFF) != 0x2F) {
            return null;
        }
        long bits = uint32(bytes, data + 1);
        int width = (int) (bits & 0x3FFF) + 1;
        int height = (int) ((bits >> 14) & 0x3FFF) + 1;
        return new Size(width, height);
    }

    private static boolean isFourCc(byte[] bytes, int offset, String expected) {
        return new String(bytes, offset, 4, StandardCharsets.ISO_8859_1).equals(expected);
    }

    // WebP numbers are little-endian: the lowest byte comes first
    private static int uint16(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | (bytes[offset + 1] & 0xFF) << 8;
    }

    private static int uint24(byte[] bytes, int offset) {
        return uint16(bytes, offset) | (bytes[offset + 2] & 0xFF) << 16;
    }

    // A long: the top bit of a 4-byte size would make an int negative
    private static long uint32(byte[] bytes, int offset) {
        return uint24(bytes, offset) | (long) (bytes[offset + 3] & 0xFF) << 24;
    }
}
