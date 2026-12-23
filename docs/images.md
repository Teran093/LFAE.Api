# How photos are stored

A guide to how the API keeps the churches' photos, written to learn from. It grows with part 8 of
`dev-churches`: sections for pieces not written yet say so. Decisions and their dates are in
`RESTRUCTURE.md` ("Part 8, in pieces").

## The big picture: a file and a row

Every photo lives in two places:

| Where                         | What                                                                 | Why there                                                                |
| ----------------------------- | -------------------------------------------------------------------- | ------------------------------------------------------------------------ |
| **Storage** (a folder, or R2) | The file's bytes: `churches/3f2a….webp`                              | Files are big; a storage service serves them fast and cheaply            |
| **PostgreSQL**                | A row in `images`: the file's key, width, height, size, who and when | The API needs to search, order and join them; a database is good at that |

Two more tables hang from `images`:

- `image_translations`: the alt text and caption in each language.
- `church_images`: which church the photo belongs to, and whether it is the **cover** or a **gallery**
  photo (with its position).

Visitors never ask the API for a photo. The website gets each photo's URL from the API's JSON and
the browser downloads it straight from storage. In production that is R2 at
`https://images.lifeforall-europe.org/`, so a visit with ten photos doesn't wake the API ten times.

## The path of an upload

1. **In the browser** (the dashboard, LFAE.Client): the editor picks a JPG or PNG. The page draws it
   on a `<canvas>`, shrinks it if it is too wide and saves it as WebP with `canvas.toBlob`. Two
   benefits: WebP is smaller, and re-drawing drops the metadata, including the GPS position phones
   store in photos.
2. **The request:** one `POST` with the file and its texts together (alt text, caption). If the
   photo came first and the texts later, a photo could be left without alt text. _(Endpoint: 8.6.)_
3. **Spring's size limit:** a file over 2 MB is refused before any of our code runs (see
   [The 2 MB limit](#the-2-mb-limit)).
4. **The checks:** the bytes must really be a WebP, not too wide, not animated, without metadata.
   _(The reader exists, see [Reading a WebP](#reading-a-webp); the rules come in 8.3.)_
5. **The file is saved** in storage under a key the API makes up: `churches/<random uuid>.webp`.
6. **The rows are saved** in the same transaction as the activity line. _(8.3.)_
7. If step 6 fails, the file from step 5 is deleted, so no file is left without a row. _(8.4.)_

## Storage: one interface, two homes

The code never talks to a folder or to R2 directly. It uses an interface,
[`ImageStorage`](../src/main/java/com/lfae/api/storage/ImageStorage.java), with two methods:

```java
void save(String key, byte[] content, String contentType);
void delete(String key);
```

Today the only implementation is
[`LocalImageStorage`](../src/main/java/com/lfae/api/storage/LocalImageStorage.java), which writes to a
folder on your machine. When the ministry's Cloudflare account exists (phase B), an R2
implementation replaces it, and no other class changes, because they only know the interface. This is
the main reason for interfaces in Spring: services depend on _what_ is done, not _how_.

### The keys

- The API makes every key: `churches/` + a random UUID + `.webp`. **The uploaded file's name is never
  used**: it could hold `../` to escape the folder, clash with another photo, or reveal something
  ("ana-at-home.jpg").
- **A file never changes.** Replacing a photo uploads a new file with a new key and deletes the old
  one. That is why `save` refuses a key already in use, and why browsers may cache each file for a
  year (`Cache-Control: immutable`): a URL always shows the same picture.

### The local folder

| Setting                   | Locally                           | In tests             | In production        |
| ------------------------- | --------------------------------- | -------------------- | -------------------- |
| `lfae.images.local-dir`   | `storage/images` (ignored by git) | `target/test-images` | unused (R2, phase B) |
| `lfae.images.serve-local` | `true`                            | `true`               | `false`              |
| `lfae.images.base-url`    | `http://localhost:8080/images/`   | the same             | R2's address         |

A photo's URL in the JSON is `base-url` + key. Locally,
[`LocalImagesConfig`](../src/main/java/com/lfae/api/config/LocalImagesConfig.java) makes the API serve
the folder at `/images/`, imitating R2, so the client shows real photos in development.

Details worth knowing in `LocalImageStorage`:

- **It writes a temporary file and then moves it** to its key. Moving within a folder is instant, so
  nobody can download a photo while it is half written.
- **It checks that the key stays inside the folder** (`resolve` + `normalize` + `startsWith`). The
  API makes the keys, but this guard costs one line and stops `../../etc/passwd`-style accidents.
- **The folder is created by the first save, not at startup.** If a disk were read-only, creating it
  at startup would stop the whole API.

And in `LocalImagesConfig`: the flag is read when the API starts, not with
`@ConditionalOnProperty`, because the native image (GraalVM) evaluates conditions **when it is built**:
a value set later in production would be ignored.

## Reading a WebP

[`Webp.read`](../src/main/java/com/lfae/api/utils/Webp.java) looks at the bytes without decoding the
picture. A WebP file is a **RIFF** container: a short header and then a list of _chunks_.

```
"RIFF" [size of the rest] "WEBP"
  chunk: "VP8X" [size] [flags, canvas width - 1, canvas height - 1]   the extended header
  chunk: "ICCP" [size] [colour profile]                                 Chrome always adds one
  chunk: "ALPH" [size] [transparency]                                   only with transparency
  chunk: "VP8 " or "VP8L" [size] [the picture]                          lossy or lossless
```

Each chunk is a 4-letter type, its size as 4 bytes (little-endian: lowest byte first), its data, and
one padding byte when the size is odd. The reader walks them one by one and:

- **refuses** anything that doesn't start with `RIFF….WEBP` (a JPG, a PNG, an SVG with a script), a
  file cut short, sizes that don't add up, and a canvas size that differs from its picture's size;
- **reports** the width and height, whether it is **animated** (`ANIM`/`ANMF` chunks or the VP8X flag)
  and whether it carries **metadata** (`EXIF`/`XMP` chunks, which may hold GPS).

It returns those facts and decides nothing: the rules (max width, no animations, no metadata) belong
to the upload service _(8.3)_. The tests use three real files made by Chrome's `canvas.toBlob`, as
the dashboard will make them, in `src/test/resources/images/`.

**Why no image library?** Java's `ImageIO` can't read WebP, and libraries that can use reflection or
native code, which the GraalVM native image needs extra setup for. Reading the header is about 100
lines and needs nothing.

**What it doesn't check:** the picture data itself. A file with a correct header and garbage inside
would pass and show as a broken image. That is harmless: it is stored as `image/webp`, served with
`X-Content-Type-Options: nosniff` (the browser never runs it as anything else), and only owners and
editors can upload.

## The 2 MB limit

Two layers, so a huge upload never reaches our code:

1. `spring.servlet.multipart.max-file-size=2MB` (and `max-request-size=3MB` for the texts). Spring
   refuses bigger uploads before the controller; `GlobalExceptionHandler` answers **413
   `IMAGE_TOO_LARGE`**.
2. The table's own check, `chk_images_size` (at most 2,097,152 bytes), in case anything slips by.

`server.tomcat.max-swallow-size=5MB` lets Tomcat read the rest of a refused upload, so the browser
gets the 413 answer instead of a cut connection. MockMvc doesn't apply these limits, so the real path
through Tomcat is tested with the endpoint _(8.6)_.

## Trying it locally

Run the API (`./mvnw spring-boot:run`). Once the endpoint exists _(8.6)_, an uploaded photo appears
in `storage/images/churches/` and opens at `http://localhost:8080/images/churches/<uuid>.webp`.
Deleting that folder deletes the local photos but not their rows: start from an empty database if
you do.
