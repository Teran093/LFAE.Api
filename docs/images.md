# How photos are stored

A guide to how the API keeps the photos of churches and events, written to learn from. It grows with part 8 of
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

An event's photo has its own link table, `event_images`: only a cover, no gallery. This guide follows a
church's photo; [Events](#events) says what changes.

Visitors never ask the API for a photo. The website gets each photo's URL from the API's JSON and
the browser downloads it straight from storage. In production that is R2 at
`https://images.lifeforall-europe.org/`, so a visit with ten photos doesn't wake the API ten times.

## The path of an upload

1. **In the browser** (the dashboard, LFAE.Client): the editor picks a JPG or PNG. The page draws it
   on a `<canvas>`, shrinks it if it is too wide and saves it as WebP with `canvas.toBlob`. Two
   benefits: WebP is smaller, and re-drawing drops the metadata, including the GPS position phones
   store in photos.
2. **The request:** one `POST` with the file and its texts together (alt text, caption). If the
   photo came first and the texts later, a photo could be left without alt text. See [The endpoints](#the-endpoints).
3. **Spring's size limit:** a file over 2 MB is refused before any of our code runs (see
   [The 2 MB limit](#the-2-mb-limit)).
4. **The checks**, in
   [`ChurchImageService.upload`](../src/main/java/com/lfae/api/services/ChurchImageService.java) with
   [`ImageService`](../src/main/java/com/lfae/api/services/ImageService.java): see
   [The rules](#the-rules). **All of them run before anything is saved**, so a refused upload leaves
   nothing behind.
5. **The file is saved** in storage under a key the API makes up: `churches/<random uuid>.webp`.
   It goes before any change in the database: if storage refuses it (`503`),
   nothing has changed, not even the old cover.
6. **The rows are saved** (an old cover's rows are deleted first; then `images`,
   `image_translations`, `church_images`), the church's
   `updated_at` moves, and one "edited the church" line goes to the activity log, all in one
   transaction.
7. If the transaction fails after step 5, the file is deleted again, so no file is left without a
   row (see [Files and the transaction](#files-and-the-transaction)).

## The rules

| Rule                                                        | Error code                  |
| ----------------------------------------------------------- | --------------------------- |
| The church exists and isn't in the trash                    | `404 RESOURCE_NOT_FOUND`    |
| An alt text in the default language (English)               | `IMAGE_ALT_REQUIRED`        |
| A cover has no caption: the website never shows one         | `COVER_CAPTION_NOT_ALLOWED` |
| A gallery photo has no framing: the website centres it      | `GALLERY_FRAMING_NOT_ALLOWED` |
| At most 2 MB                                                | `IMAGE_TOO_LARGE`           |
| Really a WebP                                               | `IMAGE_NOT_WEBP`            |
| A still photo, not an animation                             | `IMAGE_ANIMATED`            |
| No EXIF or XMP metadata (they may hold the GPS position)    | `IMAGE_HAS_METADATA`        |
| At most 1920 px wide for a cover, 1200 px for the gallery   | `IMAGE_TOO_WIDE`            |
| At most 20 gallery photos (a `409`: it depends on the data) | `GALLERY_FULL`              |

The alt text follows the same rule as a church's name: every other language falls back to the
default one, so it must exist. Its language list is read with `Translations.sentByLanguage`, shared
with the church and meeting type forms.

**Where the photo goes:** a gallery photo goes after the last one. A **cover replaces** the church's
cover: the old cover's rows are deleted and its file is deleted after the commit. One detail there:
the table allows one cover per church, and Hibernate runs the inserts of a transaction *before* its
deletes. Without a `flush()` after deleting the old cover, the new cover's insert would clash with
it. The flush sends the delete to the database first.

## After the upload: texts, order, deleting

Each of these is one "edited the church" line in the activity log, and saving without a change logs
nothing, as with every form in the dashboard.

- **Editing a photo** (`PUT …/images/{imageId}`) saves its texts and, on a cover, its
  [framing](#the-covers-framing). It sends the whole list of texts, so a language left out is deleted. The rules are the
  upload's (alt text in the default language, no caption on a cover). The rows are **edited in place**,
  not deleted and re-created: Hibernate inserts before it deletes, so a new "en" row would clash with
  the old one (one row per photo and language).
- **Reordering** sends every gallery id in the new order. If the list isn't exactly the gallery
  (another editor added or deleted a photo meanwhile), the answer is `409 GALLERY_CHANGED` and the
  dashboard reloads. While the positions are rewritten, two photos may hold the same number for a
  moment: the table checks positions **at the commit** (`DEFERRABLE INITIALLY DEFERRED`), not row by row.
- **Deleting** removes the rows now and the file after the commit (see
  [Files and the transaction](#files-and-the-transaction)). The gallery photos after it move up one
  place, so positions stay 0, 1, 2… with no gap.

A photo id from another church is answered as "not found", so a request can never act on a church
through someone else's photo.

## The cover's framing

A cover is shown in boxes of very different shapes: wide on a computer, tall on a phone, small in the
churches list. Each one hides part of the photo, and by default it keeps the middle, which may cut
someone's head off. So an editor can choose what stays in view.

**The file is never cropped.** Cropping would fit one box and spoil the others, and changing it would
need the original again. The API stores three numbers in `images` instead (`V4_7`), and the website uses them
as CSS in every box:

| In the JSON (`framing`) | Column    | Range    | Default | CSS                                                   |
| ----------------------- | --------- | -------- | ------- | ----------------------------------------------------- |
| `focusX`                | `focus_x` | 0 to 100 | 50      | `object-position` and `transform-origin`, from the left |
| `focusY`                | `focus_y` | 0 to 100 | 50      | the same, from the top                                |
| `zoom`                  | `zoom`    | 1 to 2   | 1       | `transform: scale()`                                  |

```css
/* {"focusX": 30, "focusY": 20, "zoom": 1.4} */
object-fit: cover;
object-position: 30% 20%;
transform-origin: 30% 20%;
transform: scale(1.4);
```

- **Plain CSS**, so the server can write it into the page and nothing jumps when the page loads.
- **At most 2×:** photos are up to 1920 px wide, so getting closer would look blurred.
- **Up to two decimals**, or a `400`: the columns keep no more.
- **When uploading**, no `framing` means the middle. **When editing**, it means "leave it as it is", so
  a form that only knows about texts can't undo it.
- **Only covers:** a gallery photo is always answered with the middle. The columns are in `images` and
  not in `church_images` so the events' photos can use them too.
- A new cover is a new photo: it starts in the middle, not with the old one's framing.

## Reading the photos, and deleting a church for good

- **The dashboard's church** (`GET /api/dashboard/churches/{id}`) comes with `cover` (or `null`) and
  `gallery` (in order), each photo with every text as stored, so the form can edit them. The website's
  answers keep their own shape: one text per photo, in the visitor's language.
- **Deleting a church for good** (from the trash, or the 90-day housekeeping) deletes its photos
  first: `ChurchImageService.deleteAllOf` removes their rows, flushes, and leaves their files for
  after the commit. The flush matters: `church_images` is `ON DELETE RESTRICT`, so the database refuses
  to delete a church while a photo row still points to it. That rule is on purpose: it guarantees the
  API went through its own code, which also deletes the files, instead of letting the database
  delete rows silently and leave the files behind.

## Storage: one interface, two homes

The code never talks to a folder or to R2 directly. It uses an interface,
[`ImageStorage`](../src/main/java/com/lfae/api/storage/ImageStorage.java), with four methods:

```java
void save(String key, byte[] content, String contentType);
Optional<byte[]> read(String key); // only to copy a photo: visitors never read through the API
void delete(String key);
List<StoredFile> list();
```

Today there are two implementations, and `lfae.images.storage` picks one when the API starts
([`ImageStorageConfig`](../src/main/java/com/lfae/api/config/ImageStorageConfig.java)):

- `local`: [`LocalImageStorage`](../src/main/java/com/lfae/api/storage/LocalImageStorage.java) writes
  to a folder on your machine. Used in development and tests.
- `r2`: [`R2ImageStorage`](../src/main/java/com/lfae/api/storage/R2ImageStorage.java) keeps them in a
  Cloudflare R2 bucket. Used in production, where the container's disk is thrown away on every restart.

No other class knows which one is in use, because they only know the interface. This is the main reason
for interfaces in Spring: services depend on _what_ is done, not _how_.

The choice is a plain `switch` in a `@Bean` method, not `@ConditionalOnProperty`: the native image
fixes conditions when it is built, and production's value only arrives when it starts.

### The keys

- The API makes every key: `churches/` or `events/` + a random UUID + `.webp`. **The uploaded file's name is never
  used**: it could hold `../` to escape the folder, clash with another photo, or reveal something
  ("ana-at-home.jpg").
- **A file never changes.** Replacing a photo uploads a new file with a new key and deletes the old
  one. That is why `save` refuses a key already in use, and why browsers may cache each file for a
  year (`Cache-Control: immutable`): a URL always shows the same picture.

### The local folder

| Setting                   | Locally                           | In tests             | In production        |
| ------------------------- | --------------------------------- | -------------------- | -------------------- |
| `lfae.images.storage`     | `local`                           | `local`              | `r2`                 |
| `lfae.images.local-dir`   | `storage/images` (ignored by git) | `target/test-images` | unused               |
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

### The R2 bucket

R2 speaks the same protocol as Amazon S3, so `R2ImageStorage` uses Amazon's Java client
(`software.amazon.awssdk:s3`) pointed at Cloudflare's address. What isn't obvious:

- **No chunked uploads nor automatic checksums.** Amazon's client sends both by default; Cloudflare's
  guide says to turn chunks off, or R2 answers 403.
- **`If-None-Match: *`** makes R2 refuse a key already in use, as the local folder does.
- **`Cache-Control` is saved with each file:** a year for browsers (`max-age`), a day for Cloudflare's
  own copy (`s-maxage`). So a deleted photo stops being served within a day.
- **If R2 fails while saving**, the answer is `503 IMAGE_STORAGE_UNAVAILABLE` and the cause goes to the
  log. The transaction rolls back, so nothing changes.
- **`url-connection-client`** is the HTTP client built into Java. Amazon's usual ones are bigger, and
  every library makes the native image grow.

### The weekly sweep

[`ImageSweepService`](../src/main/java/com/lfae/api/services/ImageSweepService.java) runs with the weekly
housekeeping. It reads every key in `images`, lists every file, and compares:

- **A file with no row, older than a day**, is deleted. The day matters: an upload saves its file a
  moment before its row.
- **A row with no file** is counted and logged, never deleted: its texts and place are still good, and
  an editor can upload the photo again.
- **More than 50 orphans**: nothing is deleted and the job fails. Normally there are none, so that many
  means the API is looking at an empty or older database, and photos have no backup.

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
to the upload service ([The rules](#the-rules)). The tests use three real files made by Chrome's `canvas.toBlob`, as
the dashboard will make them, in `src/test/resources/images/`.

**Why no image library?** Java's `ImageIO` can't read WebP, and libraries that can use reflection or
native code, which the GraalVM native image needs extra setup for. Reading the header is about 100
lines and needs nothing.

**What it doesn't check:** the picture data itself. A file with a correct header and garbage inside
would pass and show as a broken image. That is harmless: it is stored as `image/webp`, served with
`X-Content-Type-Options: nosniff` (the browser never runs it as anything else), and only people
signed in to the dashboard can upload.

## Files and the transaction

A database transaction is all or nothing: if anything fails, every row goes back as it was. **Storage
can't take part in it.** A file written to a folder or to R2 stays written, whatever the database
does. So without care:

- an upload whose rows fail would leave a file nobody points to;
- a deletion whose transaction rolls back would bring the row back, pointing to a deleted file.

[`ImageFiles`](../src/main/java/com/lfae/api/storage/ImageFiles.java) solves both with Spring's
**transaction synchronizations**: small pieces of code a transaction runs when it ends.

| Method              | Now                | If the transaction commits | If it rolls back      |
| ------------------- | ------------------ | -------------------------- | --------------------- |
| `saveInTransaction` | saves the file     | nothing more               | deletes the file      |
| `copyInTransaction` | copies the file    | nothing more               | deletes the copy      |
| `deleteAfterCommit` | nothing            | deletes the file           | nothing (row is back) |

Two choices worth noticing:

- **Saving happens at once, deleting waits.** A file that exists without its row for a moment is
  harmless (nobody has its URL yet); a row that points to a missing file is a broken photo on the
  website.
- **A file that can't be deleted after the commit is only logged.** The database has already
  decided; failing the request then would tell the editor "it didn't work" when it did. The file is
  left behind, which costs a little space and nothing else.

They all refuse to run outside a transaction: nobody would run the steps they register. The
tests in `ImageFilesTest` use a transaction manager with no database, to watch exactly what happens
on commit and on rollback.

## The 2 MB limit

Three layers; the first stops a huge upload before it reaches our code:

1. `spring.servlet.multipart.max-file-size=2MB` (and `max-request-size=3MB` for the texts). Spring
   refuses bigger uploads before the controller; `GlobalExceptionHandler` answers **413
   `IMAGE_TOO_LARGE`**.
2. `ImageService` checks the size again (`400 IMAGE_TOO_LARGE`), for any caller that skips Spring.
3. The table's own check, `chk_images_size` (at most 2,097,152 bytes), in case anything slips by.

`server.tomcat.max-swallow-size=5MB` lets Tomcat read the rest of a refused upload, so the browser
gets the 413 answer instead of a cut connection. MockMvc doesn't apply these limits, so the real path
through Tomcat is tested in `ChurchImageServerTest` (see [How it is tested](#how-it-is-tested)).

## The endpoints

[`ChurchImageController`](../src/main/java/com/lfae/api/controllers/ChurchImageController.java), under
`/api/dashboard/churches/{id}`, for owners and editors only:

| Request                     | Body                                  | Answer                         |
| --------------------------- | ------------------------------------- | ------------------------------ |
| `POST /images`              | multipart: `file` + `data` (see below) | `201` with the photo            |
| `PUT /images/{imageId}`     | `{"translations": [...]}`             | `200` with the photo            |
| `PUT /gallery`              | `{"imageIds": [...]}`                 | `200` with the gallery in order |
| `DELETE /images/{imageId}`  | none                                  | `204`                          |

The upload is a **multipart** request, the kind a browser form with a file sends. It has two parts:
`file` (the WebP bytes) and `data` (the JSON with `kind` and `translations`). The `data` part must
say it is JSON, or Spring can't read it. In the dashboard that looks like this:

```ts
const form = new FormData();
form.append('file', webpBlob, 'photo.webp');
form.append('data', new Blob([JSON.stringify({ kind: 'gallery', translations })], { type: 'application/json' }));
this.http.post(`/api/dashboard/churches/${id}/images`, form); // no Content-Type header: the browser sets it
```

Reading the photos needs no endpoint of its own: they come with the church (see above).

## Events

[`ImageService`](../src/main/java/com/lfae/api/services/ImageService.java) holds what every photo has in
common: the checks, the file and its rows, the texts and the framing.
[`ChurchImageService`](../src/main/java/com/lfae/api/services/ChurchImageService.java) and
[`EventImageService`](../src/main/java/com/lfae/api/services/EventImageService.java) only link a photo to
its owner. An event has one optional cover, with a church cover's rules, and contributors manage it too:

| Request (under `/api/dashboard/events/{id}`) | Body                                            | Answer               |
| -------------------------------------------- | ----------------------------------------------- | -------------------- |
| `POST /cover`                                | multipart: `file` + `data`, without a `kind`    | `201` with the photo |
| `PUT /cover/{imageId}`                       | `{"translations": [...], "framing": {...}}`     | `200` with the photo |
| `DELETE /cover/{imageId}`                    | none                                            | `204`                |

- **The photo's id is in the address** though there is only one: if someone replaced the cover while you
  were writing its texts, the answer is a `404`, and they don't end up describing another photo.
- **Duplicating an event copies the file too.** A photo belongs to one event only, so deleting the cover of
  one never leaves the other without it. If the original's file is missing, the duplicate has no cover.
- **Deleting an event for good** deletes its cover first (`EventImageService.deleteCoverOf`), as with a church.

## How it is tested

| Test                       | What it shows                                                                 |
| -------------------------- | ----------------------------------------------------------------------------- |
| `WebpTest`                 | The reader, with three files encoded by Chrome and broken copies of them      |
| `LocalImageStorageTest`    | Saving, a used key, deleting, never leaving the folder                        |
| `R2ImageStorageTest`       | The requests R2 receives, against a small HTTP server that plays R2            |
| `ImageSweepServiceTest`    | Which files the sweep deletes, and when it refuses                            |
| `ImageFilesTest`           | Files on commit and on rollback, with a transaction manager and no database   |
| `ChurchImageServiceTest`   | Every rule, where photos go, edits, order, deletion, activity lines           |
| `EventImageServiceTest`    | An event's cover: replacing, editing, deleting, activity lines                 |
| `ChurchImageControllerTest` | The HTTP requests as the dashboard sends them, and the file served at its URL |
| `ChurchImageServerTest`    | The real server: the 413 through Tomcat, and files deleted after real commits |

Most tests run inside a transaction that is rolled back at the end, so they never see a commit. That
is why the last one exists: it starts Tomcat on a random port, signs in with a real session, and
checks the files on disk after each request has committed.

## Uploading a photo locally

Locally everything works end to end, with a folder on your disk playing R2's part.

### What happens

1. **The file** is saved in `storage/images/churches/<uuid>.webp`, inside the API's folder
   (`LFAE_IMAGES_LOCAL_DIR`, ignored by git). The first upload creates the folder.
2. **The row** goes to your development database, `lfae`. The tests use `lfae_test`, so the two
   never mix.
3. **The URL** in the JSON is `http://localhost:8080/images/churches/<uuid>.webp`
   (`LFAE_IMAGES_BASE_URL` + the key), and the API serves the folder there.
4. **With the client on `localhost:4200`:** its dev proxy only forwards `/api/**`, but that doesn't
   matter. The photo's URL is absolute, so the browser asks port 8080 for it directly, and an
   `<img>` needs no CORS.
5. **Deleting** a photo, replacing the cover or deleting the church for good removes the file from
   the disk after the commit, exactly as it will with R2.

### Worth knowing

- **The files survive restarts**, because they are on your disk. In production the container's disk
  is thrown away on every restart, which is why production uses R2.
- **Emptying the database** (for example, deleting the Docker volume) leaves the files without rows.
  Delete the `storage/` folder by hand. The reverse is also true: deleting the folder leaves rows
  pointing to missing files, so start from an empty database if you do.
- **A photo's URL never shows another picture**, so browsers may keep it for a year (`immutable`):
  replacing a photo gives the new one a new URL. Nothing can show a stale photo from the cache.
- **Orphans** (files whose row is gone) are deleted by [the weekly sweep](#the-weekly-sweep). It also
  works on the local folder if you call the housekeeping endpoint.

### Trying it without the client

Until the dashboard has a churches page, upload with curl or Postman. You need:

- the `SESSION` cookie of a signed-in session: sign in through the client
  (`http://localhost:4200/dashboard/login`) and copy it from the browser's developer tools
  (Application, Cookies). Cookies belong to the host, not the port, so it works on 8080 too;
- the `XSRF-TOKEN` cookie, sent back in the `X-XSRF-TOKEN` header (any write needs it);
- a WebP with no EXIF or XMP, at most 2 MB and 1920 px wide for a cover (1200 px for the gallery).
  Chrome's "Save image as" on a WebP, or `cwebp -metadata none`, gives one;
- the church's id, from `GET /api/dashboard/churches`.

```bash
curl -i http://localhost:8080/api/dashboard/churches/<church-id>/images \
  -b "SESSION=<session>; XSRF-TOKEN=<token>" -H "X-XSRF-TOKEN: <token>" \
  -F "file=@photo.webp;type=image/webp" \
  -F 'data={"kind":"cover","translations":[{"languageCode":"en","altText":"The church hall"}]};type=application/json'
```

A `201` answer has the photo's `url`: open it in the browser. A `400` names the rule it broke
(`IMAGE_HAS_METADATA`, `IMAGE_TOO_WIDE`…), and a `403` usually means the XSRF token is missing or
stale.
